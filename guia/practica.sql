-- Ejecutar en psql una vez que el motor indique "listo".
-- Cambia el ID para estudiar a Sofía (2), Mateo (3) o Invitado (4).
\set lector 1
SELECT modelo, vector_dims(embedding) AS dimensiones, count(*) AS libros
FROM libros GROUP BY modelo, vector_dims(embedding);

-- Historial individual con préstamos activos y devueltos.
SELECT l.id, l.titulo, p.inicio, p.devolucion
FROM prestamos p JOIN libros l ON l.id = p.libro
WHERE p.lector = :lector ORDER BY p.inicio DESC, p.id DESC;

-- 1. Para ti. Solo los títulos distintos del lector definen el promedio.
WITH mios AS (
  SELECT DISTINCT libro FROM prestamos WHERE lector = :lector
), perfil AS (
  SELECT avg(embedding) AS centro
  FROM libros WHERE id IN (SELECT libro FROM mios)
  HAVING count(embedding) = (SELECT count(*) FROM mios)
), candidatos AS (
  SELECT l.id, l.titulo, 1 - (l.embedding <=> p.centro) AS afinidad
  FROM perfil p CROSS JOIN libros l
  WHERE l.id NOT IN (SELECT libro FROM mios)
)
SELECT id, titulo, round(afinidad::numeric, 4) AS coseno
FROM candidatos WHERE afinidad > 0 ORDER BY afinidad DESC, id LIMIT 5;

-- 2. Lectores con gustos similares. Un lector aporta un voto por título.
WITH mios AS (
  SELECT DISTINCT libro FROM prestamos WHERE lector = :lector
), coincidencias AS (
  SELECT lector, count(DISTINCT libro)::float8 AS comunes
  FROM prestamos WHERE lector <> :lector AND libro IN (SELECT libro FROM mios)
  GROUP BY lector
), pares AS (
  SELECT DISTINCT p.lector, p.libro, c.comunes
  FROM coincidencias c JOIN prestamos p USING (lector)
), aportes AS (
  SELECT lector, libro, comunes / sqrt((SELECT count(*)::float8 FROM mios)
    * count(*) OVER (PARTITION BY lector)) AS peso FROM pares
)
SELECT l.titulo, count(*) AS vecinos, round(sum(a.peso ORDER BY lector)::numeric, 4) AS votos
FROM aportes a JOIN libros l ON l.id = a.libro
WHERE a.libro NOT IN (SELECT libro FROM mios)
GROUP BY l.id, l.titulo ORDER BY sum(a.peso ORDER BY lector) DESC, l.id LIMIT 5;

-- 3. Los más prestados. Cada movimiento cuenta, aunque se repita un lector.
SELECT l.id, l.titulo, count(*) AS prestamos
FROM prestamos p JOIN libros l ON l.id = p.libro
GROUP BY l.id, l.titulo ORDER BY prestamos DESC, l.id LIMIT 10;

-- 4. Las diez últimas búsquedas confirmadas del perfil y sus títulos de referencia.
-- Una búsqueda sin resultados queda en el historial con referencia nula.
SELECT b.id, b.fecha, b.texto, b.semantica, l.titulo AS referencia, b.libro IS NOT NULL AS cuenta
FROM busquedas b LEFT JOIN libros l ON l.id = coalesce(b.libro,b.resultados[1])
WHERE b.lector = :lector ORDER BY b.id DESC LIMIT 10;

-- 5. Los más buscados combina el historial vigente con los conteos por libro.
SELECT t.libro, l.titulo, t.cantidad
FROM totales_busquedas t JOIN libros l ON l.id = t.libro
ORDER BY t.cantidad DESC, t.libro LIMIT 10;
