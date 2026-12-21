CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE IF NOT EXISTS libros (
  id integer PRIMARY KEY,
  titulo text NOT NULL,
  autor text NOT NULL,
  genero text NOT NULL,
  anio integer NOT NULL,
  paginas integer NOT NULL CHECK(paginas>0),
  temas text NOT NULL,
  resumen text NOT NULL,
  embedding vector,
  modelo text,
  firma text
);
CREATE TABLE IF NOT EXISTS lectores (
  id integer PRIMARY KEY, nombre text NOT NULL, visible boolean NOT NULL DEFAULT false
);
CREATE TABLE IF NOT EXISTS prestamos (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  lector integer NOT NULL REFERENCES lectores,
  libro integer NOT NULL REFERENCES libros,
  inicio timestamptz NOT NULL DEFAULT now(),
  devolucion timestamptz,
  semilla text UNIQUE,
  CHECK (devolucion IS NULL OR devolucion >= inicio)
);
CREATE UNIQUE INDEX IF NOT EXISTS activo_por_lector ON prestamos(lector,libro) WHERE devolucion IS NULL;
CREATE INDEX IF NOT EXISTS historial ON prestamos(lector, inicio DESC);
-- Buscar vecinos por libro y recuperar sus títulos sin recorrer todos los lectores en Java.
CREATE INDEX IF NOT EXISTS prestamos_libro_lector ON prestamos(libro, lector);
CREATE INDEX IF NOT EXISTS prestamos_lector_libro ON prestamos(lector, libro);
CREATE TABLE IF NOT EXISTS guardados (
  lector integer NOT NULL REFERENCES lectores,
  libro integer NOT NULL REFERENCES libros,
  fecha timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(lector,libro)
);

-- Una operación confirmada cuenta como máximo para un título del ranking.
CREATE TABLE IF NOT EXISTS busquedas (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  lector integer NOT NULL REFERENCES lectores,
  texto varchar(200) NOT NULL CHECK (btrim(texto) <> ''),
  semantica boolean NOT NULL,
  fecha timestamptz NOT NULL DEFAULT now(),
  resultados integer[] NOT NULL,
  libro integer REFERENCES libros,
  CHECK (libro IS NULL OR libro = ANY(resultados))
);
CREATE INDEX IF NOT EXISTS busquedas_recientes ON busquedas(lector, id DESC);
CREATE INDEX IF NOT EXISTS busquedas_libro ON busquedas(libro) WHERE libro IS NOT NULL;

-- Al salir del historial solo se conserva el total por libro, sin lector ni consulta.
CREATE TABLE IF NOT EXISTS busquedas_acumuladas (
  libro integer PRIMARY KEY REFERENCES libros,
  cantidad bigint NOT NULL CHECK (cantidad > 0)
);
CREATE OR REPLACE VIEW totales_busquedas AS
SELECT libro, sum(cantidad)::bigint AS cantidad FROM (
  SELECT libro, count(*) AS cantidad FROM busquedas WHERE libro IS NOT NULL GROUP BY libro
  UNION ALL
  SELECT libro, cantidad FROM busquedas_acumuladas
) conteos GROUP BY libro;

-- El orden de los movimientos sigue siendo determinista con fechas idénticas.
CREATE INDEX IF NOT EXISTS prestamos_pagina ON prestamos(lector, inicio DESC, id DESC) INCLUDE (libro);
CREATE INDEX IF NOT EXISTS libros_genero_id ON libros(genero, id);
CREATE INDEX IF NOT EXISTS guardados_pagina ON guardados(lector, fecha DESC, libro);

-- Misma búsqueda parcial por palabras, incluidas las consultas sin tildes.
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE OR REPLACE FUNCTION lumina_limpio(text) RETURNS text
LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
RETURN btrim(regexp_replace(
  regexp_replace(lower(normalize($1, NFD) COLLATE "C"), '[' || chr(768) || '-' || chr(879) || ']', '', 'g'),
  '[^a-z0-9]+', ' ', 'g'));

CREATE INDEX IF NOT EXISTS libros_texto ON libros USING gin
  (lumina_limpio(titulo || ' ' || genero || ' ' || temas || ' ' || resumen || ' ' || autor) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS libros_titulo ON libros(lumina_limpio(titulo));

-- Las revisiones se actualizan en la misma transacción que los datos, incluso
-- cuando los cambios llegan por SQL desde fuera de Spring.
CREATE TABLE IF NOT EXISTS revisiones(clave text PRIMARY KEY, valor bigint NOT NULL);
INSERT INTO revisiones VALUES ('catalogo',1), ('tfidf',0), ('vectores',1), ('prestamos',1), ('busquedas',1)
ON CONFLICT DO NOTHING;

CREATE OR REPLACE FUNCTION lumina_cambio() RETURNS trigger LANGUAGE plpgsql AS '
BEGIN
  UPDATE revisiones SET valor=valor+1 WHERE clave=TG_ARGV[0];
  RETURN NULL;
END';
CREATE OR REPLACE TRIGGER cambio_catalogo
  AFTER INSERT OR DELETE OR UPDATE OF titulo,genero,temas,resumen ON libros
  FOR EACH ROW EXECUTE FUNCTION lumina_cambio('catalogo');
CREATE OR REPLACE TRIGGER cambio_vectores
  AFTER UPDATE OF embedding,modelo,firma ON libros
  FOR EACH STATEMENT EXECUTE FUNCTION lumina_cambio('vectores');
CREATE OR REPLACE TRIGGER cambio_prestamos
  AFTER INSERT OR DELETE OR UPDATE OF lector,libro,inicio OR TRUNCATE ON prestamos
  FOR EACH STATEMENT EXECUTE FUNCTION lumina_cambio('prestamos');
CREATE OR REPLACE TRIGGER cambio_busquedas
  AFTER INSERT OR DELETE OR UPDATE OR TRUNCATE ON busquedas
  FOR EACH STATEMENT EXECUTE FUNCTION lumina_cambio('busquedas');
CREATE OR REPLACE TRIGGER cambio_acumuladas
  AFTER INSERT OR DELETE OR UPDATE OR TRUNCATE ON busquedas_acumuladas
  FOR EACH STATEMENT EXECUTE FUNCTION lumina_cambio('busquedas');

-- Un peso normalizado por par (libro, término). Se reutiliza entre lectores.
-- Solo se reconstruye al cambiar el contenido que participa en el TF-IDF.
CREATE MATERIALIZED VIEW IF NOT EXISTS pesos_tfidf AS
WITH frecuencia AS (
  SELECT l.id AS libro, termino, count(*)::float8 AS tf
  FROM libros l CROSS JOIN LATERAL string_to_table(
    lumina_limpio(l.titulo || ' ' || l.genero || ' ' || l.temas || ' ' || l.resumen), ' '
  ) AS t(termino)
  WHERE length(termino)>1 AND termino <> ALL(string_to_array(
    'un una unos unas en con como de del la las el los que y por lo se es son o su a al entre sus para tras desde le cada donde ha sobre mas sin hasta quien vez muy hay', ' '))
  GROUP BY l.id, termino
), bruto AS (
  SELECT libro, termino, tf * (1 + ln((1.0::float8 + (SELECT count(*) FROM libros)) /
    (1 + count(*) OVER (PARTITION BY termino)))) AS valor
  FROM frecuencia
)
SELECT libro, termino, valor / sqrt(sum(valor*valor) OVER (PARTITION BY libro)) AS peso
FROM bruto WITH NO DATA;
CREATE UNIQUE INDEX IF NOT EXISTS pesos_libro ON pesos_tfidf(libro, termino) INCLUDE (peso);
CREATE INDEX IF NOT EXISTS pesos_termino ON pesos_tfidf(termino, libro) INCLUDE (peso);
