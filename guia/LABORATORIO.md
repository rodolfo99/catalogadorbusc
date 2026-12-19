# Del producto punto a un préstamo

Esta práctica sigue un solo caso. ¿Qué recomienda Lúmina a quien acaba de pedir *Atlas de la noche*? Trabaja desde la carpeta donde se encuentra compose.yaml.

[Vista móvil](movil.png) · [Ficha con la explicación de la sugerencia](detalle.png) · [Búsqueda semántica](busqueda.png)

## 1. Vectores y coseno sin instalar un modelo

El archivo vectores.csv contiene una captura de los 32 vectores que generó Qwen3 Embedding durante las pruebas. Cada fila incluye el ID, el título, el modelo y 1,024 números. La app genera sus propios vectores al arrancar y no lee el CSV. El archivo sirve para estudiar la fórmula incluso sin Docker ni conexión a Internet.

~~~bash
python3 guia/coseno.py 1
~~~

El script calcula el producto punto, divide entre las dos magnitudes y ordena todos los libros excepto el de referencia. Para la captura incluida, los dos primeros son *Un mar de estrellas* (0.5603) y *El primer telescopio* (0.5341). Explora también los títulos 9 y 18. Las puntuaciones expresan parecido, no probabilidades.

## 2. Comparar palabras, significado y SQL

En la app, pide una búsqueda de **aprendizaje automático** por palabras y por significado. El primer modo ignora las tildes y busca todas las partes de la consulta en el título, autor, género, temas o resumen. El segundo convierte la consulta en un vector nuevo. PostgreSQL ordena por distancia del coseno. Un título sin las palabras exactas puede aparecer entre los resultados cercanos.

Con el índice completo, ejecuta estas consultas de lectura.

~~~bash
docker compose exec -T db psql -U lumina -d lumina -v ON_ERROR_STOP=1 < guia/practica.sql
~~~

La segunda consulta usa **1 − distancia del coseno** y puede compararse con el script de Python. La instalación local puede producir pequeñas variaciones. La fila de similares en la ficha además combina el resultado con palabras de la descripción.

## 3. Leer la fórmula dentro del código

Abre Tfidf.java y Motor.java. Cada ficha se procesa con título, género, temas y resumen. La frecuencia de cada palabra se multiplica por su IDF, calculado como 1 + ln((1 + N) / (1 + DF)). Después de normalizar cada vector, el producto punto entre dos fichas corresponde al coseno.

Para cada candidato que el lector aún no ha pedido, se busca su mejor coincidencia entre los préstamos previos.

- Con el modelo listo, contenido = 0.35 × coseno TF-IDF + 0.65 × máximo(0, coseno semántico).
- Sin el modelo, contenido = coseno TF-IDF.
- Sin préstamos previos, se ordena por número de lectores distintos que pidieron cada título.

La búsqueda libre usa la consulta que escribes. La recomendación usa tu historial. Por eso las listas pueden ser diferentes.

## 4. Reconstruir los votos de lectores

El historial se convierte en un conjunto de IDs. Una devolución o una renovación no añade más votos. Para cada vecino se calcula el tamaño de la intersección dividido entre la raíz del producto de los tamaños de ambos historiales.

El ejemplo pequeño de la clase está en MotorTest.java. Rodolfo pidió dos libros. Carlos y María pidieron los mismos dos y uno adicional sobre redes neuronales. Su similitud individual con Rodolfo es 2 / √6 = 0.8165. El libro adicional recibe dos votos que suman 1.633. Pedro aporta 0.500 al libro de Java.

La última consulta de practica.sql aplica el mismo cálculo al catálogo completo. Para el perfil inicial de Rodolfo, *Ecos del mañana* recibe unos 2.5178 votos ponderados y *La memoria del agua* unos 2.3469. Los valores cambian al registrar nuevos préstamos.

## 5. Explicar la fila «Para ti»

Los votos de cada candidato se dividen entre la mayor suma de votos. La puntuación final se calcula con 55 % de este valor normalizado y 45 % de contenido. Si no hay votos se usa solo el contenido. Los pesos son decisiones didácticas ajustables en Motor.java.

En una ejecución de referencia, *La memoria del agua* tiene 0.9321 en lectores y 0.3935 en contenido. Su puntuación conjunta es aproximadamente 0.6898. Puede superar a un libro con más votos si comparte más contenido con una lectura anterior.

Abre su ficha y despliega **¿Por qué este libro?**. Cierra la ficha y, en **Cambiar usuario**, pasa de Rodolfo a Sofía y después a Mateo. Anota el primer título de cada selección. En una prueba en CPU con el modelo listo y los datos iniciales, Rodolfo recibió *La memoria del agua*, Sofía recibió *El archivo de las sombras* y Mateo recibió *Ética y algoritmos*. Comprueba el primer título de cada uno en **¿Por qué este libro?**. Los resultados pueden cambiar con otros préstamos, con otro modelo o mientras se calcula el índice.

Ahora cambia a Invitado. Si aún no tiene historial verás **Lo más prestado**. Pide *Atlas de la noche*. Comprueba que se actualizan las sugerencias, que el libro ya leído sale de las filas personalizadas y que permanece en el historial después de devolverlo. Los destacados son editoriales y pueden permanecer en pantalla.

## 6. Probar la API

~~~bash
curl -s http://127.0.0.1:8088/api/lectores/1
curl -s http://127.0.0.1:8088/api/libros/1/similares
curl -sG http://127.0.0.1:8088/api/buscar --data-urlencode 'q=astronomía' --data 'semantica=true'
~~~

| Método y ruta | Efecto |
| --- | --- |
| GET /api/estado | Estado de Ollama e indexación |
| GET /api/lectores/{lector} | Catálogo y recomendaciones del perfil |
| GET /api/buscar?q=...&semantica=true | Búsqueda por significado con alternativa textual |
| GET /api/libros/{libro}/similares | IDs cercanos por contenido |
| POST /api/lectores/{lector}/prestamos/{libro} | Alta de préstamo y respuesta con su ID |
| PATCH /api/lectores/{lector}/prestamos/{prestamo}/devolucion | Devolución con el ID del movimiento |
| PUT o DELETE /api/lectores/{lector}/guardados/{libro} | Guardar o quitar de Mi lista |

## Para profundizar

Cambia la ponderación en Motor.java, actualiza también la explicación en app.html y vuelve a ejecutar el comando de arranque que elegiste, por ejemplo `bash iniciar.sh cpu`. Compara los cinco primeros títulos con los pesos originales. Para decidir qué combinación es mejor, reserva el último préstamo de cada lector y mide cuántas veces el sistema lo encuentra entre los cinco primeros sin verlo al calcular los vecinos.

Para mantener el ejemplo legible, el cliente recibe el catálogo completo y el servidor calcula coincidencias exactas con pgvector y reconstruye la matriz TF-IDF en memoria. Con un acervo grande convendría paginar, precalcular rasgos y evaluar índices aproximados con una dimensión fija y un mismo modelo.
