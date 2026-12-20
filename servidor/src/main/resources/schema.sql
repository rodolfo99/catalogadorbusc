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
