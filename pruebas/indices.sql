-- Comprobar el catálogo completo después de que la opción estado indique
-- "completa". Esta prueba es de solo lectura y puede tardar con 200,000 fichas.
\set ON_ERROR_STOP on
BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
DO $$
DECLARE
  cat bigint := (SELECT valor FROM revisiones WHERE clave='catalogo');
  vec bigint := (SELECT valor FROM revisiones WHERE clave='vectores');
  n bigint := (SELECT count(*) FROM libros);
BEGIN
  IF (SELECT valor FROM revisiones WHERE clave='tfidf')<>cat
     OR (SELECT valor FROM revisiones WHERE clave='documentos')<>n
     OR EXISTS(SELECT FROM pendientes_tfidf) THEN
    RAISE EXCEPTION 'TF-IDF pendiente';
  END IF;
  IF EXISTS (SELECT FROM libros l LEFT JOIN texto_catalogo t USING(id)
    WHERE t.contenido IS DISTINCT FROM lumina_limpio(concat_ws(' ',l.titulo,l.genero,l.temas,l.resumen,l.autor))
      OR t.titulo IS DISTINCT FROM lumina_limpio(l.titulo) OR t.genero IS DISTINCT FROM l.genero) THEN
    RAISE EXCEPTION 'Texto de búsqueda desactualizado';
  END IF;
  IF EXISTS (SELECT FROM (SELECT termino,count(*) AS cantidad FROM terminos_tfidf GROUP BY termino) t
    FULL JOIN documentos_tfidf d USING(termino) WHERE cantidad IS DISTINCT FROM df)
    OR EXISTS(SELECT FROM terminos_tfidf t LEFT JOIN normas_tfidf s USING(libro) WHERE s.libro IS NULL)
    OR EXISTS(SELECT FROM pesos_actuales GROUP BY libro HAVING abs(1-sum(peso*peso))>1e-9) THEN
    RAISE EXCEPTION 'Frecuencias o normas inconsistentes';
  END IF;
  IF NOT EXISTS(SELECT FROM indexacion WHERE activa AND fase='completa' AND catalogo=cat
     AND vectores=vec AND listos=n AND ollama='listo') THEN
    RAISE EXCEPTION 'La indexación no ha terminado para la revisión vigente';
  END IF;
  IF n>=1000 AND NOT EXISTS(SELECT FROM pg_index
    WHERE indexrelid=to_regclass('lumina_semantico_1024') AND indisvalid) THEN
    RAISE EXCEPTION 'Falta HNSW';
  END IF;
  IF (SELECT count(*) FROM afines WHERE catalogo=cat AND vectores=vec)<>n
    OR EXISTS(SELECT FROM afines a WHERE origen=ANY(ids)
      OR cardinality(ids)<>(SELECT count(DISTINCT id) FROM libros WHERE id=ANY(a.ids)))
    OR EXISTS(SELECT FROM afines a CROSS JOIN LATERAL generate_subscripts(a.ids,1) AS s(i)
      WHERE a.puntajes[i]<=0 OR a.puntajes[i]>1 OR a.puntajes[i]>a.puntajes[i-1]
      OR (a.puntajes[i]=a.puntajes[i-1] AND a.ids[i]<a.ids[i-1])) THEN
    RAISE EXCEPTION 'Listas de similares incompletas, repetidas o desordenadas';
  END IF;
  RAISE NOTICE 'OK, % fichas con texto, TF-IDF y listas de similares coherentes',n;
END $$;
COMMIT;
