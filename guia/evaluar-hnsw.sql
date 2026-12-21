-- Prueba opcional y aislada para el modelo de 1024 dimensiones de la demo.
-- Usa una copia temporal de los vectores y nunca modifica el índice de libros.
-- Ejecutar cuando /api/estado indique listo. Ajustar el límite a la memoria disponible.
BEGIN;
CREATE TEMP TABLE muestra_hnsw ON COMMIT DROP AS
  SELECT id,embedding::vector(1024) AS v FROM libros
  WHERE modelo='qwen3-embedding:0.6b' AND vector_dims(embedding)=1024
  ORDER BY id LIMIT 10000;
ANALYZE muestra_hnsw;
CREATE TEMP TABLE exactos ON COMMIT DROP AS
  SELECT q.id AS origen,r.id AS vecino
  FROM (SELECT * FROM muestra_hnsw ORDER BY id LIMIT 32) q
  CROSS JOIN LATERAL (
    SELECT id FROM muestra_hnsw WHERE id<>q.id ORDER BY v <=> q.v,id LIMIT 12
  ) r;
CREATE INDEX prueba_hnsw ON muestra_hnsw USING hnsw(v vector_cosine_ops);
-- En una muestra pequeña el planificador suele preferir la búsqueda exacta.
SET LOCAL enable_seqscan=off;
SET LOCAL jit=off;
SET LOCAL hnsw.ef_search=80;
EXPLAIN (ANALYZE, COSTS OFF)
  SELECT id FROM muestra_hnsw
  ORDER BY v <=> (SELECT v FROM muestra_hnsw WHERE id=1) LIMIT 12;
WITH aproximados AS (
  SELECT q.id AS origen,r.id AS vecino
  FROM (SELECT * FROM muestra_hnsw ORDER BY id LIMIT 32) q
  CROSS JOIN LATERAL (
    SELECT id FROM muestra_hnsw WHERE id<>q.id ORDER BY v <=> q.v LIMIT 12
  ) r
)
SELECT (SELECT count(*) FROM muestra_hnsw) AS libros,
       count(*) AS vecinos_exactos, count(a.vecino) AS recuperados,
       round(count(a.vecino)::numeric/nullif(count(*),0),4) AS recall_12
FROM exactos e LEFT JOIN aproximados a USING(origen,vecino);
ROLLBACK;
