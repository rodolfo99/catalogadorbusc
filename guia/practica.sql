-- Ejecutar en PostgreSQL de Lúmina una vez que el motor indique "listo".
-- Todas las consultas son de lectura.
SELECT modelo, vector_dims(embedding) AS dimensiones, count(*) AS libros
FROM libros GROUP BY modelo, vector_dims(embedding);

-- Los cinco libros más próximos a Atlas de la noche por significado.
-- En la interfaz se combina además el parecido de vocabulario.
SELECT c.id, c.titulo, round((1 - (c.embedding <=> r.embedding))::numeric, 4) AS coseno
FROM libros r JOIN libros c ON r.modelo = c.modelo AND r.id <> c.id
WHERE r.id = 1 AND c.embedding IS NOT NULL AND r.embedding IS NOT NULL
ORDER BY c.embedding <=> r.embedding, c.id
LIMIT 5;

-- Historial de Rodolfo (id 1). La matriz binaria conserva los devueltos.
SELECT l.titulo, p.inicio, p.devolucion
FROM prestamos p JOIN libros l ON l.id = p.libro
WHERE p.lector = 1 ORDER BY p.inicio DESC;

-- Votos de lectores similares para candidatos que Rodolfo nunca ha pedido.
WITH m AS (SELECT DISTINCT lector, libro FROM prestamos),
mios AS (SELECT libro FROM m WHERE lector=1),
pesos AS (
  SELECT lector, count(mios.libro)::float8 /
       sqrt(count(*)::float8 * NULLIF((SELECT count(*) FROM mios),0)) AS peso
  FROM m LEFT JOIN mios USING(libro) WHERE lector<>1
  GROUP BY lector HAVING count(mios.libro)>0
)
SELECT l.titulo, count(*) AS vecinos, round(sum(p.peso)::numeric,4) AS votos
FROM pesos p JOIN m USING(lector) JOIN libros l ON m.libro=l.id
WHERE m.libro NOT IN (SELECT libro FROM mios)
GROUP BY l.id,l.titulo ORDER BY sum(p.peso) DESC,l.id LIMIT 8;
