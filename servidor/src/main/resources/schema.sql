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
