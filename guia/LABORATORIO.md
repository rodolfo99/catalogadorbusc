# Recomendaciones a partir de préstamos y búsquedas

En esta práctica seguirás al perfil de Rodolfo. El objetivo es reproducir las tres primeras selecciones y comprobar cuál puede cambiar cuando otra persona pide un libro. Los resultados de referencia corresponden a los 143 movimientos iniciales con Qwen3 Embedding en CPU. Si ya usaste la biblioteca, conserva tus datos y compara las fórmulas con tus propios resultados.

[Inicio](inicio.jpg) · [Vista móvil](movil.png) · [Explicación en la ficha](detalle.png) · [Búsqueda semántica](busqueda.png)

## 1. Calcular el perfil con Python

Los títulos iniciales de Rodolfo son *Python para todos* (10), *Bosque adentro* (16), *El umbral del tiempo* (17) y *Un mar de estrellas* (20). Cada uno tiene un vector de 1,024 coordenadas. Para formar el perfil, promedia los cuatro valores de la primera posición, luego los cuatro de la segunda y así sucesivamente. El resultado sigue teniendo 1,024 coordenadas.

Ejecuta estos comandos en la carpeta del proyecto con Python 3. El archivo `guia/vectores.csv` conserva una muestra de los vectores reales de los 32 títulos. Los comandos funcionan sin Docker ni conexión. La aplicación obtiene sus propios vectores de Ollama y los guarda en PostgreSQL.

~~~bash
python3 guia/coseno.py 10 16 17 20
python3 guia/coseno.py 10 16 17 20 20
python3 guia/coseno.py 1
~~~

Los dos primeros comandos producen el mismo perfil porque los títulos repetidos cuentan una sola vez. El tercero simula a un lector que solo pidió *Atlas de la noche*.

## 2. Reproducir «Para ti»

Para cada libro que el lector aún no pidió, divide el producto punto de su vector y el perfil entre el producto de sus magnitudes. Ese coseno ordena las sugerencias de mayor a menor. Con los cuatro títulos de Rodolfo obtendrás aproximadamente los siguientes resultados.

| Libro | Similitud con el perfil |
| --- | ---: |
| Atlas de la noche | 0.5883 |
| El viaje de la luz | 0.5390 |
| Cosmos en miniatura | 0.5373 |

En `Recomendaciones.java`, el método `consultarPerfil` usa `avg(embedding)` y `1 - (embedding <=> centro.v)` con pgvector. PostgreSQL excluye lo que ya pediste, descarta similitudes no positivas y desempata por ID antes de recortar la página. Un valor más alto indica mayor parecido con el perfil. La ruta completa conserva el cálculo de referencia en `Motor.java`.

Si los vectores se están preparando o el modelo está desconectado, se usan las palabras de título, género, temas y resumen. La vista `pesos_actuales` de `schema.sql` aplica la misma fórmula de `Tfidf.java`. Pondera la frecuencia de cada palabra con `1 + ln((1 + N) / (1 + DF))`, donde N es el total de fichas y DF el número de fichas con esa palabra. Normaliza los vectores y calcula el coseno con el promedio del historial personal. La respuesta indica el método `tfidf` o `embeddings`.

## 3. Reconstruir «Lectores con gustos similares»

Cada lector se representa con un vector binario. Un 1 significa que pidió ese título al menos una vez. El coseno entre dos lectores es el número de títulos en común dividido entre la raíz del producto de los tamaños de sus historiales distintos.

Imagina que otro lector pidió los libros 10, 20 y 6. Comparte dos de los cuatro títulos de Rodolfo. Su aporte al libro 6 es `2 / √(4 × 3) = 0.5774`. Los libros 10 y 20 se excluyen porque Rodolfo ya los conoce. Si esa persona pide el 6 de nuevo, su voto sigue valiendo lo mismo.

La consulta `consultarComunidad` de `Recomendaciones.java` localiza primero a quienes comparten algún libro con el usuario activo. Suma sus aportes por título y envía al cliente solo los resultados agregados. En el conjunto inicial, *Ecos del mañana* recibe 2.5178 puntos de ocho lectores y *La memoria del agua* recibe 2.3469 de siete. La tarjeta muestra cuántos votaron. La ficha explica la suma ponderada, que determina el orden.

## 4. Comprobar «Los más prestados»

Agrupa todos los movimientos por libro y cuenta las filas con `COUNT(*)`. Se conservan los diez primeros, con el ID como desempate. *El umbral del tiempo* (17) y *Un mar de estrellas* (20) empatan con nueve préstamos. El 17 aparece primero. Rodolfo ya pidió ambos, así que en la pantalla de inicio solo aparecerán en la clasificación global.

En el menú de perfil comprueba que el motor esté **listo** y ejecuta la práctica desde Bash. Las consultas son de lectura. Cambia el valor de `lector` al principio de `guia/practica.sql` para repetirlas con otro perfil.

~~~bash
docker compose exec -T db psql -U lumina -d lumina -v ON_ERROR_STOP=1 < guia/practica.sql
~~~

También puedes usar PowerShell.

~~~powershell
Get-Content -Raw -Encoding UTF8 guia/practica.sql | docker compose exec -T db psql -U lumina -d lumina -v ON_ERROR_STOP=1
~~~

## 5. Hacer un experimento en la pantalla

1. Abre **Inicio** con el modelo listo. Cambia de usuario y compara las tres primeras filas con la tabla. Las pequeñas variaciones de los vectores dependen del modelo y del dispositivo.
2. Elige **Invitado**. Si sus historiales están vacíos, verá las dos clasificaciones globales. Pide *Un mar de estrellas* y después *Ecos del mañana* en este perfil. Esto deja movimientos en la demo.
3. Regresa a **Rodolfo**. Verifica que sus afinidades personales son idénticas. Invitado ahora comparte el libro 20 y aporta un voto al 6. El libro 20 pasa a diez préstamos y queda primero en la clasificación global.
4. Devuelve ambos con **Invitado**. La devolución conserva la historia. Si pides el 20 de nuevo, observa qué conteo aumenta. Busca por palabras o guarda un título y vuelve a comparar.

| Perfil inicial | Para ti | Lectores con gustos similares | Los más prestados |
| --- | --- | --- | --- |
| Rodolfo | Atlas de la noche | Ecos del mañana | El umbral del tiempo |
| Sofía | El color del tiempo | El archivo de las sombras | El umbral del tiempo |
| Mateo | Ética y algoritmos | Ética y algoritmos | El umbral del tiempo |
| Invitado | Sin historial | Sin coincidencias | El umbral del tiempo |

## 6. Desplegar una fila por préstamo

Elige **Sofía** con los datos iniciales. En **Inicio**, baja hasta el final de las filas **Porque viste…**. Pulsa **Mostrar más** una vez y comprueba que siguen las dos primeras filas y se añaden otras dos. El contador indica [4 de 5 filas](mostrar-mas.jpg). Vuelve a pulsar **Mostrar más** para ver la quinta. El botón cambia a **Mostrar menos** y permite volver a las dos primeras.

Cambia a **Rodolfo**. Cada perfil comienza con dos filas como máximo. Pulsa **Mostrar más** y compara el orden de los cuatro préstamos con la tabla y [la captura del resultado](mas-recomendaciones.jpg).

| Orden del préstamo | Encabezado | Primera sugerencia con el modelo listo |
| --- | --- | --- |
| 1 | Porque viste «Un mar de estrellas» | Los días del sol |
| 2 | Porque viste «Bosque adentro» | La ruta del jaguar |
| 3 | Porque viste «El umbral del tiempo» | El viaje de la luz |
| 4 | Porque viste «Python para todos» | Datos que cuentan |

La aplicación ordena por inicio del préstamo descendente y desempata por ID de movimiento descendente. Para cada libro del historial compara sus temas y su descripción con los candidatos. La puntuación combina 65 % de coseno semántico con mínimo cero y 35 % de coseno TF-IDF. Cuando falta el vector se usa TF-IDF. **Libros similares** en la ficha utiliza la misma fórmula. Las filas por préstamo excluyen todos los títulos prestados al lector antes de elegir hasta doce resultados positivos por fila.

La API paginada consulta las sugerencias de los préstamos del lote solicitado y aprovecha las listas que ya están preparadas. Para contar las filas comprueba la existencia de al menos un candidato válido por título y conserva el conteo en caché. Si se repite el título, reutiliza los resultados y conserva cada movimiento con su fecha. Las filas sin candidatos se omiten. El botón aparece si existen más de dos filas con resultados. Abrir una ficha por sí solo no genera una fila.

## 7. Comparar el historial personal con los títulos más buscados

1. En **Invitado**, escribe *Inteligencia artificial* sin pulsar Enter. Comprueba que el reloj conserva el mismo número de búsquedas cuando limpias el campo.
2. Vuelve a escribir el título y pulsa Enter. Abre su ficha. En **Inicio**, observa el aumento de una unidad en **Los más buscados**. El título se usa como referencia y queda fuera de **Según tus búsquedas**.
3. Busca *ciencia*. Si devuelve varios libros y ninguno tiene ese título exacto, el primer resultado sirve como referencia personal provisional. Al elegir uno, se usa ese título y el total global aumenta solo para él.
4. Cambia de perfil. Los conteos globales son los mismos para todos. Cada perfil conserva su historial. Las consultas 4 y 5 de [practica.sql](practica.sql) permiten comparar ambas filas con los datos de PostgreSQL.

El servidor guarda las diez últimas confirmaciones de cada perfil, incluidas las repeticiones y las consultas sin resultados. El reloj permite repetirlas y borrarlas. En una base de prueba, confirma once búsquedas y comprueba que la más antigua ha desaparecido. El alta y el recorte se ejecutan en una sola transacción, con un bloqueo por lector. `busquedas_acumuladas` guarda únicamente el ID de libro y la cantidad que salió del historial. La vista `totales_busquedas` combina estos conteos con las consultas vigentes que identificaron un libro. Al borrar el historial se descuentan las aportaciones de las entradas borradas.

Para reproducir la fila personal, usa las referencias distintas de la consulta 4 y omite las nulas. Promedia los vectores de esos títulos como en la sección 2. Ordena por coseno y excluye los títulos de referencia y los que el lector ya pidió. Conserva hasta doce afinidades positivas. Cuando Ollama no está disponible se usa TF-IDF.

## 8. Consultar la API de la versión 1.5.0

Abre la pestaña Red de tu navegador, selecciona **Sofía** y filtra por `/api/`. Desplázate hasta **Porque viste…**. Anota el valor de `cursor` y comprueba que la siguiente petición lo envía al pulsar **Mostrar más**.

~~~bash
curl -s http://127.0.0.1:8088/api/lectores/2/inicio
curl -s 'http://127.0.0.1:8088/api/lectores/2/por-prestamo?limite=2'
curl -s 'http://127.0.0.1:8088/api/lectores/2/para-ti/pagina?desde=12'
~~~

| Ruta GET precedida por `/api` | Resultado |
| --- | --- |
| `/lectores/{id}/inicio` | Destacados, lectores, conteos, pares de IDs de préstamos activos, IDs guardados y estado del modelo |
| `/lectores/{id}/movimientos` | Conteos e identificadores de movimientos activos después de un préstamo o devolución |
| `/lectores/{id}/prestamos?activos=true&desde=0` | Hasta 24 movimientos y sus tarjetas. Omite `activos` para incluir los devueltos |
| `/lectores/{id}/para-ti/pagina?desde=0` y `/lectores/{id}/comunidad?desde=0` | Hasta 12 sugerencias con tarjetas y el indicador `hayMas` |
| `/populares` y `/mas-buscados` | Los dos conteos globales, hasta diez títulos cada uno |
| `/lectores/{id}/por-busquedas` | Hasta 12 sugerencias y referencias, sin el texto de las consultas |
| `/lectores/{id}/historial` | Las diez consultas más recientes de ese perfil |
| `/lectores/{id}/por-prestamo?limite=2` | `filas`, `total`, `cursor` y tarjetas. El límite admite uno o dos |
| `/libros?desde=0&genero=Novela`, `/generos` | Página de hasta 24 tarjetas, con género opcional, y lista de filtros disponibles |
| `/libros/{id}`, `/tarjetas?ids=1,3` | Ficha individual o tarjetas de hasta 24 IDs |
| `/lectores/{id}/motivos/{libro}` | Explicaciones del título, incluso si sus filas siguen fuera de pantalla |

En `por-prestamo`, el cursor es el ID del último movimiento recibido. Mientras la suma de filas recibidas sea menor que `total`, agrega `&cursor=` seguido del valor recibido. El servidor verifica el lector y continúa por la fecha y el ID del movimiento, en orden descendente. Si cambias de perfil o registras un préstamo, empieza de nuevo sin cursor. En las demás páginas, `desde` indica cuántos elementos se han mostrado.

### Rutas de escritura y compatibilidad

~~~bash
curl -s http://127.0.0.1:8088/api/lectores/1/para-ti
curl -s http://127.0.0.1:8088/api/lectores/1
curl -sG http://127.0.0.1:8088/api/buscar --data-urlencode 'q=astronomía' --data 'semantica=true'
~~~

| Método y ruta | Efecto |
| --- | --- |
| GET /api/lectores/{lector}/para-ti | Selección personal, método y número de títulos distintos. Consulta únicamente los préstamos del lector indicado |
| GET /api/lectores/{lector} | Página con catálogo, perfiles visibles, historial y lista del usuario activo, selecciones generales, filas por préstamo, búsquedas del perfil y estado |
| GET /api/estado | Estado de Ollama e indexación |
| GET /api/buscar?q=...&semantica=true | Búsqueda por significado con alternativa textual |
| POST /api/buscar | Vista previa sin guardar, con texto y modo en el cuerpo |
| POST /api/lectores/{lector}/busquedas | Confirma la consulta y devuelve `idBusqueda` junto con los resultados. Admite `libro` si se abrió un resultado desde la vista previa |
| PUT /api/lectores/{lector}/busquedas/{id}/libros/{libro} | Asocia el primer título elegido a una consulta ambigua del mismo lector. Solo admite libros presentes en sus resultados |
| DELETE /api/lectores/{lector}/busquedas | Borra las consultas actuales del perfil y sus aportaciones a la clasificación |
| GET /api/libros/{libro}/similares | IDs cercanos por contenido |
| POST /api/lectores/{lector}/prestamos/{libro} | Alta de préstamo y respuesta con su ID |
| PATCH /api/lectores/{lector}/prestamos/{prestamo}/devolucion | Devolución con el ID del movimiento |
| PUT o DELETE /api/lectores/{lector}/guardados/{libro} | Guardar o quitar de Mi lista |

En los dos POST de búsqueda el cuerpo JSON admite, por ejemplo, `{"texto":"ciencia","semantica":false}`. La vista previa y la ruta GET de búsqueda son de lectura. La búsqueda textual devuelve hasta 24 IDs, sus `tarjetas` y `hayMas`. Para continuar o filtrar, usa `POST /api/buscar` con el mismo texto, `desde` y el género opcional. Confirma una sola vez y conserva el `idBusqueda` al cambiar de página. Si el título elegido estaba en una página posterior, el servidor comprueba que coincida con el texto antes de asociarlo al historial. En la página del lector, el objeto `busquedas` incluye `limite`, `recientes`, `sugerencias`, `metodo` y `masBuscados`. Cada elemento del ranking contiene `libro` y `cantidad`. En el historial, `libro` identifica qué título suma al conteo y `referencia` indica el que se usa para calcular la afinidad personal.

Desde 1.2.1, `recomendaciones.porPrestamo` contiene las filas ya ordenadas. Cada fila lleva el ID del movimiento (`prestamo`), el ID del título prestado (`origen`), la fecha (`inicio`) y una lista `sugerencias` con `libro` y `puntaje`. La versión 1.3.1 desplegaba las filas ya recibidas. Desde la 1.4.0 Angular usa las rutas paginadas. La ruta `/para-ti` conserva la lista completa de puntuaciones personales para otros clientes.

Al migrar otro cliente desde la versión 1.1, lee `recomendaciones.paraTi` como una lista de objetos con `libro` y `puntaje`. Ahora `comunidad` y `populares` contienen objetos en lugar de ID sueltos. Cada elemento de `comunidad` incluye `libro`, `vecinos` y `votos`. En `populares`, cada elemento incluye `libro` y `prestamos`. En el mismo bloque se incluyen `metodo` y `titulos`. Cuando el historial está vacío, el método es `sin_historial` y ambas listas personalizadas están vacías. La página ya no incluye `similares`. Consúltalo en la ruta de cada ficha.

La demo usa un catálogo pequeño y comparaciones exactas. Los préstamos se consultan en cada actualización. El sistema calcula los vectores de los libros una vez y los reutiliza mientras se mantengan el contenido y el modelo.

## 9. Comprobar cachés y comparar índices

La tabla `revisiones` detecta cambios incluso cuando provienen de SQL. El historial de cada lector cuenta con su propia revisión. Un préstamo de otro lector invalida los votos de la comunidad y el ranking global. Las recomendaciones personales y las filas por préstamo se reutilizan mientras se mantengan las revisiones del lector, catálogo y modelo. Guardar un favorito deja las puntuaciones intactas.

### Actualización incremental del texto

El índice de trigramas de `texto_catalogo` usa el texto normalizado almacenado. Cambiar solo el autor actualiza la búsqueda y la portada. Para los campos que afectan al contenido, `pendientes_tfidf` identifica las fichas por procesar. Spring calcula las diferencias en la cantidad de documentos por término y actualiza las normas de las fichas modificadas y de aquellas que comparten términos cuya frecuencia documental cambió. Una palabra muy común puede afectar a muchos títulos.

Si la frecuencia documental se conserva y el catálogo pasa de N₀ a N fichas, el IDF aumenta en d = ln((1 + N) / (1 + N₀)). La tabla `normas_tfidf` guarda los tres coeficientes que resultan de expandir la suma de TF² × (IDF + d)². Así la vista `pesos_actuales` ajusta la normalización de las fichas restantes sin volver a separar sus palabras. Los cambios se publican en una transacción. La primera construcción procesa toda la biblioteca.

### Índice persistente y recomendaciones

Ejecuta `bash indexar.sh` y comprueba `bash indexar.sh estado`. Para 1,000 fichas o más con vectores de 1,024 dimensiones, el servidor crea HNSW en segundo plano. El índice utiliza media precisión y distancia de coseno. Spring pide hasta 144 vecinos y vuelve a calcular la distancia con los vectores originales. La búsqueda semántica devuelve hasta 12. En **Para ti** se reservan las primeras 60 posiciones para el conjunto rápido si quedan al menos 61 candidatos válidos. Al continuar, la consulta exacta excluye esos 60 para evitar repeticiones. Una consulta profunda puede tardar más. Las rutas completas de compatibilidad siguen calculando todas las afinidades y están pensadas para comparar resultados en la demo.

Para **Porque viste…** se añaden hasta 64 candidatos léxicos de dos términos poco frecuentes y se ordena por la combinación de 65 % semántica y 35 % TF-IDF. La tabla `afines` conserva hasta 50 por ficha sin datos de lectores. El historial se excluye al servir cada fila. Si quedan menos de doce, se busca en el catálogo completo. Un cambio en el contenido o los vectores invalida las listas de la revisión anterior. Se reconstruyen por lotes y las consultas pueden adelantar las que necesiten. Un cambio de préstamos no obliga a recalcularlas.

Para medir el índice existente usa `bash indexar.sh evaluar`. Compara los doce vecinos por coseno de diez fichas distribuidas por ID con los de la búsqueda exacta. El porcentaje mide coincidencia de vecinos semánticos. La utilidad para los lectores y el orden híbrido requieren evaluaciones separadas. La opción `bash indexar.sh exacto` permite volver a las consultas exactas. Recarga la web al cambiar de modo.

Cuando el estado indique `completa`, puedes verificar las frecuencias, normas, listas, orden y exclusiones internas con una prueba de solo lectura. La comprobación puede ser costosa para un catálogo grande.

~~~bash
docker compose exec -T db psql -U lumina -d lumina -v ON_ERROR_STOP=1 < pruebas/indices.sql
~~~

Si ya tienes fichas adicionales, genera una página de portadas y comprueba que Angular recibe las mismas rutas en tarjetas y fichas y que Nginx entrega JPEG distintos.

~~~bash
bash portadas.sh 24
python3 pruebas/portadas.py --desde 32
~~~

### Experimento pequeño con un índice temporal

La consulta exacta de pgvector puede evaluar muchos candidatos aunque se devuelvan solo doce. Para estudiar una alternativa en la demo con el índice listo, ejecuta este comando en Ubuntu.

~~~bash
docker compose exec -T db psql -U lumina -d lumina -v ON_ERROR_STOP=1 < guia/evaluar-hnsw.sql
~~~

El script copia hasta 10,000 vectores de Qwen3 de 1,024 dimensiones a una tabla temporal. Compara los doce vecinos exactos con los recuperados por [HNSW en pgvector](https://github.com/pgvector/pgvector#hnsw) para un máximo de 32 consultas y revierte la transacción. Comprueba que el plan use `prueba_hnsw`. El valor `recall_12` indica qué proporción de vecinos exactos recuperó. Con 32 libros se recuperaron 384 de 384. Para valorar un cambio en una biblioteca real, mide también la latencia, la memoria y la precisión con un catálogo representativo y sus filtros de préstamos.

## 10. Prueba con 200,000 fichas

El 21 de diciembre de 2026 se compararon la versión 1.4.0 y la 1.5.0 en Linux con Spring, Nginx, PostgreSQL 17, pgvector 0.8.0 y Ollama en CPU. La prueba combinó 200,000 fichas, 10,000 lectores simulados, 500,000 préstamos y 99,814 búsquedas. Para construir el catálogo se variaron los textos de los 32 ejemplos y se añadieron perturbaciones a sus vectores de 1,024 dimensiones. Se reutilizaron esos vectores en las dos versiones.

Medianas de las peticiones HTTP en milisegundos. Se usaron los mismos perfiles con 50 préstamos y se midió la primera petición de cada perfil, salvo donde se indica repetición. En 1.5.0 HNSW estaba disponible y se estaban preparando las listas de similares. Los resultados dependen del equipo, la memoria caché, la carga y el acervo.

| Petición | Muestra | 1.4.0 | 1.5.0 |
| --- | ---: | ---: | ---: |
| Búsqueda por palabras de «Python» | 3 | 1,189.7 | 59.8 |
| Para ti, primera página | 5 | 3,152.6 | 42.9 |
| Según tus búsquedas | 3 | 2,285.8 | 56.0 |
| Porque viste, dos filas | 5 | 6,417.9 | 353.0 |
| Porque viste, diez lectores simultáneos | 10 | 26,112.1 | 438.9 |
| Repetición de esos diez lectores | 10 | 22.5 | 25.1 |

En diez consultas de la opción `evaluar`, el índice recuperó 117 de los 120 vecinos exactos (97.5 %). Una primera muestra con otros diez IDs recuperó 116. El índice ocupó 516 MB según PostgreSQL. Estos datos sintéticos tienen familias de vectores muy parecidos. Repite la medición con un catálogo representativo antes de decidir qué modo utilizar.

Con 200,000 fichas se verificaron las consultas, el avance parcial, la pausa y la reanudación. Quedaron sin medir la generación de los 200,000 vectores desde cero y el tiempo de completar todas las listas. En otra prueba, al migrar 1,100 fichas desde el esquema 1.4.0, se conservaron los 143 préstamos, 34 búsquedas y un favorito. Se reinició con 24 listas guardadas, se comprobó que seguían intactas y se completaron las 1,100 listas de 50 similares. Se generaron además 1,068 JPEG distintos y se verificó su visualización en Chromium a 1,440 y 390 píxeles de ancho.
