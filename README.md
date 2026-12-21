# Lúmina 1.5.0 · Recomendador de libros

Aplicación didáctica en español con 32 libros ficticios, 22 lectores simulados, 143 préstamos y 34 búsquedas de ejemplo. Cuatro perfiles están disponibles en la interfaz. Incluye portadas e ilustraciones originales, fuentes locales y una práctica con los vectores reales del catálogo.

[Iniciar Lúmina](#iniciar-y-detener-lúmina) · [Indexar las fichas](#indexar-las-fichas) · [Generar portadas](#generar-portadas-en-tu-equipo) · [Prueba con 200,000 fichas](guia/LABORATORIO.md#10-prueba-con-200000-fichas)

## Carga bajo demanda

Al entrar, Angular solicita los tres destacados, el selector de lector, los conteos y los identificadores que necesita para marcar préstamos activos y favoritos. Cuando te acercas a un carrusel, pide sus tarjetas con título, autor y género. Al abrir una ficha obtiene su resumen, los motivos y los libros similares.

| Acción | Qué consulta la interfaz |
| --- | --- |
| **Para ti** y **Lectores con gustos similares** | Hasta 12 sugerencias por fila. **Ver todo** permite continuar con **Mostrar más libros** |
| **Porque viste…** | Dos filas por petición. Cada pulsación continúa desde el último préstamo mostrado |
| **Explorar**, búsqueda por palabras y **Mis préstamos** | Páginas de 24 elementos. El filtro de género se aplica en PostgreSQL antes de paginar |
| **Mi lista** | Hasta 24 tarjetas por página. Guardar o quitar un favorito actualiza la marca local tras confirmar la escritura |
| **Búsquedas recientes** | Hasta diez entradas del lector al abrir el historial. Las filas de inicio solo usan las referencias necesarias |
| **Por significado** | Hasta 12 resultados con pgvector. La indexación opcional acelera la selección de candidatos |

PostgreSQL mantiene los pesos TF-IDF y un índice de texto para coincidencias parciales sin tildes. Spring conserva páginas pequeñas de recomendaciones en memoria y comprueba las revisiones de los datos antes de reutilizarlas. Si se modifica una ficha, Ollama procesa solo el contenido pendiente. La GPU sigue siendo opcional.

## Recomendaciones de inicio

| Fila de inicio | Cómo se ordena | Qué aparece en cada tarjeta |
| --- | --- | --- |
| **Para ti** | Solo los préstamos del usuario activo definen su perfil. Se promedian los vectores de los títulos distintos y se compara cada candidato con el promedio mediante la similitud del coseno. | Afinidad de contenido |
| **Lectores con gustos similares** | Cada lector con préstamos en común aporta un voto por título, ponderado por la similitud del coseno entre ambos historiales. Se ordena por la suma de los votos. | Cantidad de lectores que aportaron un voto |
| **Los más prestados** | Los diez títulos con más operaciones de préstamo en toda la biblioteca, incluidas las repeticiones. | Posición y número de préstamos |
| **Según tus búsquedas** | Se calcula la afinidad con los títulos encontrados en las últimas diez búsquedas del perfil. Se excluyen los libros de referencia y los que ya pediste. | Afinidad de contenido |
| **Los más buscados** | Los diez títulos que más veces identificaron o eligieron los lectores al buscar. Cada consulta se atribuye como máximo a un título. | Posición y número de búsquedas |
| **Porque viste «título»** | Una fila por préstamo. Compara el contenido de ese libro con los títulos que aún no pediste. | Similitud con el libro que encabeza la fila |

Las dos primeras filas cuentan una sola vez cada título, conservan los devueltos en el perfil y excluyen de las sugerencias lo que ya pediste. La tercera es idéntica para todos y puede incluir libros que conoces. Los empates se resuelven por ID ascendente. Un mismo libro puede destacar en varias filas. Abre su ficha y despliega **¿Por qué este libro?** para ver cada motivo.

En una instalación nueva, **Invitado** ve **Los más prestados** y **Los más buscados**. Las filas personalizadas aparecen cuando hay sugerencias. Las búsquedas y los guardados dejan intactas las recomendaciones basadas en préstamos.

### Consultar y borrar las últimas diez búsquedas

1. En el buscador, escribe un título, autor o tema. Mientras escribes, obtienes una vista previa. Pulsa **Enter**, la lupa o un resultado para guardar la búsqueda. Elegir **Por significado** o **Por palabras** también confirma la consulta.
2. Vuelve a **Inicio**. En **Según tus búsquedas** aparecen hasta doce libros afines. Si buscas un tema con muchas coincidencias, abre el resultado que te interesa. Si no eliges uno, se usa el primero como referencia personal.
3. Con el buscador vacío, pulsa el **reloj** para revisar el historial, repetir una consulta o borrarlas todas con confirmación. El contador indica cuántas de las diez posiciones están ocupadas.

El historial se guarda por perfil en PostgreSQL. Al confirmar la búsqueda 11, se elimina la más antigua. Las repeticiones ocupan una posición cada vez, aunque un mismo título solo participa una vez en el promedio personal. Una búsqueda sin resultados se puede repetir desde el historial y se omite al calcular afinidades y conteos.

**Los más buscados** suma una búsqueda cuando hay un título exacto, un único resultado o un libro elegido. Abrir el resultado tras pulsar Enter cuenta una sola vez. Cuando la búsqueda sale del historial por antigüedad, solo se conserva su aportación al total por libro, sin texto ni lector. Al borrar el historial se descuentan las búsquedas visibles del perfil. Los totales anónimos anteriores permanecen.

Rodolfo, Sofía y Mateo comienzan con dos consultas de ejemplo cada uno. Los demás datos de ejemplo proceden de lectores simulados. Invitado empieza con el historial de búsquedas vacío.

![Historial del buscador con el límite de diez consultas](guia/historial.jpg)

### Mostrar más recomendaciones por préstamo

Al final de **Inicio** se muestran dos filas **Porque viste…**, una por cada préstamo reciente con sugerencias. Pulsa **Mostrar más** para añadir las dos siguientes sin perder las anteriores. La pantalla se sitúa en la primera fila nueva. El contador indica cuántas filas llevas y el botón permanece al final mientras queden más.

Con los cinco préstamos de ejemplo de **Sofía**, verás primero **2 de 5 filas**, después **4 de 5** y finalmente **5 de 5**. En ese punto, **Mostrar menos** vuelve a las dos primeras. Con dos filas o menos, el botón se oculta.

La referencia de cada fila es un préstamo del lector seleccionado, activo o devuelto. Se muestra su fecha. Si pediste dos veces un libro, verás una fila por movimiento con los mismos títulos sugeridos. Al cambiar de perfil se vuelve a la vista inicial. La aplicación no registra visitas a las fichas.

![Inicio con dos filas por préstamo y el botón de expansión](guia/inicio.jpg)

[Ver el paso intermedio de Sofía](guia/mostrar-mas.jpg) · [Ver las filas adicionales de Rodolfo](guia/mas-recomendaciones.jpg)

## Iniciar y detener Lúmina

Ejecuta los comandos desde la carpeta que contiene `compose.yaml`. En Windows usa Docker Desktop con contenedores Linux. En PowerShell y en el símbolo del sistema puedes usar los comandos de la misma columna.

| Acción | Ubuntu | Windows |
| --- | --- | --- |
| Iniciar con CPU | `bash iniciar.sh` | `.\iniciar.bat` |
| Iniciar con la GPU AMD | `bash iniciar.sh amd` | `.\iniciar.bat amd` |
| Iniciar con NVIDIA | `bash iniciar.sh nvidia` | `.\iniciar.bat nvidia` |
| Comprobar la configuración de CPU | `bash iniciar.sh cpu --validar` | `.\iniciar.bat cpu --validar` |
| Detener todos los servicios de Lúmina | `bash detener.sh` | `.\detener.bat` |

Los scripts de parada usan [`docker compose stop`](https://docs.docker.com/reference/cli/docker/compose/stop/) para este proyecto. Conservan los contenedores, las listas, los préstamos, las búsquedas y los modelos. No necesitas indicar la GPU para detener Lúmina. En Windows, `.\detener.bat` también cierra la instancia de Ollama que abrió Lúmina en modo AMD. Para volver a usar la aplicación, repite el comando de arranque elegido.

**El modo `amd` exige la GPU AMD.** Antes de iniciar la web se genera un vector de prueba y se verifica el uso de la GPU. Si la comprobación falla, el comando devuelve un error. El modo de CPU se elige con `cpu` o ejecutando el script sin argumentos. La GPU acelera la generación de vectores. Spring y PostgreSQL calculan las demás puntuaciones.

### Actualizar desde Lúmina 1.4.0 o una versión anterior

1. Descomprime la versión 1.5.0 en otra carpeta. Si personalizaste `.env`, copia tu archivo a la nueva carpeta.
2. En la nueva carpeta ejecuta el arranque habitual, por ejemplo `bash iniciar.sh amd` o `bash iniciar.sh cpu`. El script reconstruye el cliente y el servidor juntos. Vuelve a cargar la página al terminar.
3. Comprueba **Mis préstamos**. Con el mismo servidor Docker y proyecto Compose `lumina`, se reutilizan los volúmenes de la biblioteca y del modelo. Al arrancar, Spring actualiza las tablas de búsqueda, sustituye la vista materializada de la versión anterior y conserva los vectores de las fichas sin cambios. La primera preparación del texto puede tardar en catálogos grandes.
4. Ejecuta `bash indexar.sh` o `.\indexar.bat` para activar el índice vectorial y el precálculo.

Las versiones comparten el mismo proyecto por defecto. Conserva los volúmenes para mantener tu historial. El cliente 1.5.0 utiliza rutas específicas. La ruta completa de la versión anterior sigue disponible para integraciones y para comparar los resultados en la demo. Consulta la [guía de integración](guia/LABORATORIO.md) si tienes otro cliente.

## Indexar las fichas

En Ubuntu, desde la carpeta del proyecto y con Lúmina en ejecución, usa el siguiente comando.

~~~bash
bash indexar.sh
~~~

El proceso sigue en segundo plano al cerrar la terminal. El comando sirve también para reanudar. Se aplica a los libros que ya están en PostgreSQL. La descarga incluye 32 fichas de demostración. La indexación no importa archivos ni se conecta a SIABUC.

| Acción | Ubuntu | Windows |
| --- | --- | --- |
| Activar o reanudar | `bash indexar.sh` | `.\indexar.bat` |
| Consultar el avance | `bash indexar.sh estado` | `.\indexar.bat estado` |
| Pausar tareas en segundo plano | `bash indexar.sh pausar` | `.\indexar.bat pausar` |
| Comparar 10 consultas con el cálculo exacto | `bash indexar.sh evaluar` | `.\indexar.bat evaluar` |
| Volver a la búsqueda exacta | `bash indexar.sh exacto` | `.\indexar.bat exacto` |

### Cómo leer el avance

`vectores_preparados` muestra el último recuento de Ollama. `pendientes_tfidf` cuenta las fichas cuyo texto está pendiente. Cuando `hnsw_valido` vale `t`, el índice vectorial está disponible. `fichas_con_similares` indica cuántas fichas tienen ya su lista para la revisión vigente. Con `indexacion` en `completa`, este último valor debe coincidir con `fichas`.

1. Spring inicia la preparación del texto y Ollama genera automáticamente los vectores pendientes. Se conserva cada vector válido para el contenido y la versión del modelo.
2. Con la indexación activada, desde 1,000 fichas y con vectores de 1,024 dimensiones, Spring construye el índice HNSW en PostgreSQL. La búsqueda aproxima los vecinos y recalcula sus puntuaciones con los vectores originales. Puede cambiar el orden de las sugerencias. La opción `evaluar` requiere que el índice esté disponible. Ejecútala fuera de las horas de mayor uso.
3. El servidor guarda hasta 50 similares por libro. Al mostrar una fila, descarta los títulos ya prestados al lector y devuelve hasta 12 sugerencias. Mientras avanza el proceso puede preparar la lista solicitada bajo demanda. Con menos de 1,000 fichas genera las listas mediante el cálculo exacto y es normal ver `hnsw_valido = f`. En catálogos grandes con otras dimensiones conserva la búsqueda exacta sin precalcular las listas.

La pausa permite terminar el lote, la descarga o la construcción HNSW en curso. La búsqueda y la actualización del texto siguen disponibles. Tras reiniciar se reutilizan los vectores y las listas completadas de la misma revisión. Una construcción HNSW interrumpida se vuelve a iniciar. La opción `exacto` conserva los datos y desactiva la aceleración y el precálculo en segundo plano. Para reactivarlos ejecuta `bash indexar.sh`. Si el avance se detiene, revisa `docker compose logs --tail=100 servidor` y el estado de Ollama.

## Generar portadas en tu equipo

Una vez iniciada Lúmina, ejecuta `bash portadas.sh 100` para crear hasta cien portadas pendientes o `bash portadas.sh` para recorrer todas las fichas adicionales. El generador usa CPU en el contenedor de Spring y escribe archivos JPEG de 400 × 600 píxeles. La terminal muestra el avance cada cien portadas. Puedes consultar el estado o solicitar una pausa desde otra terminal.

| Acción | Ubuntu | Windows |
| --- | --- | --- |
| Probar con una ficha de la demo | `bash portadas.sh ficha 1` | `.\portadas.bat ficha 1` |
| Crear hasta 100 pendientes | `bash portadas.sh 100` | `.\portadas.bat 100` |
| Generar todas las pendientes o reanudar | `bash portadas.sh` | `.\portadas.bat` |
| Consultar el recuento | `bash portadas.sh estado` | `.\portadas.bat estado` |
| Pausar al terminar el lote | `bash portadas.sh pausar` | `.\portadas.bat pausar` |

Los lotes respetan las 32 portadas de la demo. Si aún solo tienes esas fichas, verás cero pendientes. Con `ficha 1` se muestra una alternativa generada para ese ID sin borrar el archivo original. Recarga la página para ver los cambios. Las fichas nuevas muestran su título sobre un fondo de color mientras esperan una imagen.

El diseño se calcula a partir del ID, título, autor y género. Java 2D combina tipografía, paletas, formas y paisajes generativos con nueve ilustraciones base. Varios libros pueden compartir ilustración. Cada ficha tiene su propio archivo y composición reproducible. El proceso funciona sin conexión a un servicio de imágenes y es independiente del modelo de Ollama. Si cambia el autor, el título o el género, vuelve a ejecutar el comando para actualizar las portadas pendientes.

Los archivos quedan en el volumen `portadas`, distribuido en 256 carpetas. PostgreSQL guarda la referencia y Nginx sirve el archivo. Para sacar una copia a tu equipo usa `docker compose cp servidor:/var/lib/lumina/portadas ./portadas-locales`. La prueba de 1,068 fichas adicionales produjo 44,151,762 bytes en archivos distintos. A ese promedio, 200,000 imágenes ocuparían unos 8.3 GB, más el espacio del sistema de archivos. Reserva espacio adicional para PostgreSQL, los índices y Ollama.


## Abrir Lúmina desde otro equipo o celular

El servicio `cliente` publica la web y las rutas `/api` en todas las interfaces IPv4 del equipo (`IP_WEB=0.0.0.0`, puerto `8088`). Desde el mismo equipo abre [Lúmina](http://127.0.0.1:8088). Desde otro dispositivo de la misma red, usa la IP de la computadora que ejecuta Docker. Por ejemplo, si su IPv4 es `192.168.1.25`, abre `http://192.168.1.25:8088`. Si cambia esa dirección, basta con actualizar la URL en el navegador.

**Usa una red de confianza.** La demo carece de autenticación. Quien pueda acceder al puerto web puede cambiar de perfil, ver o borrar búsquedas y registrar préstamos. Para limitar el acceso al equipo local, añade `IP_WEB=127.0.0.1` a tu archivo `.env`. También puedes indicar la IPv4 de una sola interfaz. PostgreSQL y Spring siguen sin puertos publicados directamente. Ollama mantiene su puerto local.

Si solo cambiaste la IP o el puerto web de una instalación de la misma versión, aplica el cambio al cliente desde la carpeta del proyecto.

~~~bash
docker compose up -d --no-deps cliente
docker compose port cliente 80
~~~

Con los valores predeterminados, el último comando debe mostrar `0.0.0.0:8088`. Si la web abre en el servidor pero falla desde el celular, comprueba que ambos estén en la misma red, que el Wi-Fi permita comunicación entre dispositivos y que el firewall permita el puerto web desde tu red de confianza.

### Dónde se ejecuta Ollama

Ollama se ejecuta en el mismo equipo, en el puerto `11435` de forma predeterminada. No necesitas un servidor externo para las consultas. La primera ejecución requiere Internet para descargar las imágenes, las dependencias y el modelo.

- **Ubuntu en todos los modos y Windows con CPU o NVIDIA** usan el contenedor de Ollama. Docker descarga su imagen si hace falta. El modelo se guarda en el volumen `modelos`. La opción NVIDIA en Windows requiere [Docker Desktop con WSL 2 y una GPU compatible](https://docs.docker.com/desktop/features/gpu/).
- **Windows con AMD** usa [Ollama para Windows](https://ollama.com/download/windows) con controladores Radeon que admitan Vulkan o ROCm. Instálalo una vez si falta y abre otra terminal. El script no instala programas ni controladores. Angular, Spring y PostgreSQL siguen en Docker Desktop. Usa Compose v2.26 o posterior para esta variante.

En Windows, `.\iniciar.bat amd` ejecuta `amd-windows.ps1`. Inicia un proceso local de Ollama en `127.0.0.1:11435` y comprueba que el modelo use memoria de GPU, que el registro identifique una GPU AMD y que el contenedor de Spring llegue al mismo modelo mediante [host.docker.internal](https://docs.docker.com/desktop/features/networking/networking-how-tos/). Si hay varias marcas de GPU y el registro es ambiguo, selecciona el índice Vulkan de la Radeon con `GGML_VK_VISIBLE_DEVICES` según la [guía de Ollama para Windows](https://docs.ollama.com/windows). No hay que abrir el puerto a la red local.

Esta instancia guarda su modelo en `%LOCALAPPDATA%\Lumina\modelos`, separado del volumen Docker. La primera vez puede descargar otra copia. El registro está en `%LOCALAPPDATA%\Lumina\ollama-amd.log`. Al detenerla o cambiar a otro modo, el script comprueba el identificador, la hora de inicio y la ruta del proceso. El Ollama habitual del puerto `11434` permanece independiente.

## Arranque en Ubuntu con solo CPU

Necesitas Docker con el complemento Compose v2, conexión a Internet para la primera compilación y espacio para las imágenes y el modelo. Entra en la carpeta descomprimida que contiene `compose.yaml` y ejecuta este comando.

~~~bash
bash iniciar.sh cpu
~~~

La configuración predeterminada usa solo el procesador, incluido Ollama. Funciona sin tarjeta gráfica dedicada, sin ROCm y sin NVIDIA Container Toolkit. También puedes usar `docker compose up -d --build` desde esta carpeta.

Abre [la biblioteca](http://127.0.0.1:8088). El servidor solicita al contenedor de Ollama la descarga de **qwen3-embedding:0.6b** (unos 639 MB) y calcula los vectores por lotes de cuatro. Mientras se prepara el modelo puedes usar el buscador por palabras, los préstamos y las filas de recomendaciones. Durante ese tiempo las filas de contenido usan el vocabulario de los libros (TF-IDF). El navegador actualiza el estado. En el menú del perfil, **Cómo se recomienda** muestra el avance.

| Servicio | Implementación | Acceso predeterminado |
| --- | --- | --- |
| cliente | Angular 22, Nginx | Puerto 8088 en todas las interfaces IPv4, incluido [localhost](http://127.0.0.1:8088) |
| servidor | Spring Boot 3.5.16, Java 21 | [Estado de la API](http://127.0.0.1:8088/api/estado) a través de Nginx |
| db | PostgreSQL 17 y pgvector | Solo en la red privada de Compose, db:5432 |
| ollama | Ollama 0.40.25, volumen propio de modelos | [127.0.0.1:11435/api/tags](http://127.0.0.1:11435/api/tags) |

La instancia del proyecto usa el **puerto 11435** tanto dentro del contenedor como en el equipo. Spring llama a http://ollama:11435. Se conserva el Ollama local del puerto 11434 y su directorio de modelos. No necesitas instalar Java, Python, Angular, PostgreSQL ni un segundo Ollama en el sistema anfitrión para ejecutar la aplicación.

## Cambiar de usuario

Abre el menú del perfil en la esquina superior derecha de la barra de navegación. En una pantalla pequeña, pulsa el círculo con la inicial del lector. Elige **Rodolfo**, **Sofía**, **Mateo** o **Invitado**.

Se muestra un lector a la vez. Al elegir otro, las filas empiezan desde su primer libro y se actualizan las búsquedas, **Mi lista** y **Mis préstamos**. El navegador recuerda la selección al recargar. Cambiar de usuario conserva los historiales. El libro destacado de la parte superior es común a todos los perfiles.

## Usar la Radeon de la ROG Flow Z13

Para probar la GPU en Ubuntu con Docker Engine local, ejecuta desde la misma carpeta lo siguiente.

~~~bash
bash iniciar.sh amd
~~~

El script busca el identificador PCI de AMD (`0x1002`) en Linux. Comparte con el contenedor el primer nodo de renderizado de AMD que encuentra. Con `/dev/kfd` selecciona ROCm. En su ausencia prueba Vulkan con la misma GPU. Si falta una Radeon o el modelo solo se carga en CPU, el comando termina con error. La prueba se realiza incluso si los vectores ya existen en PostgreSQL.

Para el Ryzen AI Max+ 395 con Radeon 8060S (gfx1151), la [guía de GPU de Ollama](https://docs.ollama.com/gpu) indica los requisitos de ROCm en Linux. El script no instala controladores ni modifica permisos del equipo. Si falla la aceleración o prefieres usar el procesador, vuelve a ejecutar `bash iniciar.sh cpu`.

| Comando | Configuración para Ollama |
| --- | --- |
| `bash iniciar.sh cpu` | Solo CPU, opción predeterminada |
| `bash iniciar.sh amd` | GPU AMD con comprobación del modelo |
| `bash iniciar.sh rocm` | Imagen de ROCm con /dev/kfd y /dev/dri |
| `bash iniciar.sh vulkan` | Imagen estándar con Vulkan y /dev/dri |
| `bash iniciar.sh nvidia` | Una GPU NVIDIA, por ejemplo una RTX 3090 con NVIDIA Container Toolkit |

Los modos manuales `rocm` y `vulkan` están disponibles en ambos scripts para motores Docker de Linux con acceso a los dispositivos indicados. Para exigir una comprobación de la Radeon usa `amd`. El modo manual ROCm equivale a `docker compose -f compose.yaml -f compose.amd.yaml up -d --build`. Puedes verificar la configuración sin iniciar contenedores agregando `--validar` al comando elegido, por ejemplo `bash iniciar.sh amd --validar` o `.\iniciar.bat amd --validar`. Esta operación solo valida la configuración de Compose. Para comprobar el hardware hace falta ejecutar el comando sin `--validar`.

## Comprobar dónde se ejecuta el modelo

Cuando **Cómo se recomienda** indique **listo**, busca **machine learning** y pulsa **Por significado**. Si usas Ollama dentro de Docker, ejecuta enseguida esta orden.

~~~bash
docker compose exec -T -e OLLAMA_HOST=127.0.0.1:11435 ollama ollama ps
~~~

En Windows con `amd`, ejecuta en PowerShell lo siguiente para consultar directamente la instancia de Lúmina.

~~~powershell
(Invoke-RestMethod http://127.0.0.1:11435/api/ps).models | Select-Object name, size_vram
~~~

El campo `size_vram` debe ser mayor que cero. En la salida de `ollama ps`, la columna **PROCESSOR** indica el uso de CPU y GPU. En el modo de solo procesador debes ver **100% CPU**. Si no aparece el modelo, repite la búsqueda por significado. Cuando los vectores ya existen en PostgreSQL, consultar las recomendaciones puede hacerse sin cargar el modelo en memoria.

## Recorrido de cinco minutos

1. Con los datos iniciales y el modelo listo, busca **Ecos del mañana** en la fila de lectores similares de Rodolfo. Abre **¿Por qué este libro?** para ver su afinidad, los votos de ocho lectores y su posición entre los más prestados.
2. Pulsa la tecla de barra diagonal para enfocar el buscador. Prueba **Colima**, **Vera Montes** y **aprendizaje automatico**. Explorar admite filtros de género.
3. Cuando el estado indique **listo**, escribe **machine learning** y pulsa **Por significado**. El modelo busca hasta 12 títulos cercanos, aunque la consulta esté en otro idioma. Compara con **Por palabras**.
4. Regresa a **Inicio**. Desde el menú del perfil de la barra superior, elige primero **Sofía**, luego **Mateo** y finalmente **Invitado**. En un perfil vacío se ven los títulos más prestados y los más buscados. El botón + guarda un título en Mi lista y no modifica las recomendaciones.
5. Con Invitado, pide **Atlas de la noche** y compara las dos filas personalizadas. Devuélvelo en **Mis préstamos** y consulta el historial. Si vuelves a pedirlo, aumentará su conteo global y se añadirá otra fila por préstamo. En el perfil de afinidad el título seguirá contando una sola vez. El destacado de la cabecera se mantiene porque es una selección editorial.
6. Vuelve a Rodolfo. Con los datos iniciales verás **Porque viste «Un mar de estrellas»** y **Porque viste «Bosque adentro»**. Pulsa **Mostrar más** para añadir las filas de **El umbral del tiempo** y **Python para todos** sin salir de Inicio.

El botón de préstamo registra una operación de prueba. Cada lector puede tener un préstamo activo por título. Se admiten copias digitales simultáneas entre lectores. El catálogo contiene fichas y portadas, sin textos completos, inventario físico, pagos ni vencimientos.

## Configuración y diagnóstico

Las opciones de .env.example son voluntarias. Para personalizar la instalación copia ese archivo a .env antes del primer arranque. PUERTO_WEB y PUERTO_OLLAMA cambian solamente los puertos publicados. Si se personaliza DB_PASSWORD, debe coincidir con la clave que se usó al crear el volumen. MODELO debe señalar un modelo de embeddings compatible con /api/embed. AUTO_DESCARGA=false permite gestionar manualmente la descarga.

~~~bash
docker compose logs --tail=80 servidor ollama
curl -s http://127.0.0.1:8088/api/estado
curl -s http://127.0.0.1:11435/api/tags
docker compose exec ollama ollama pull qwen3-embedding:0.6b
~~~

La última orden solo hace falta para una descarga manual si usas Ollama dentro de Docker. En Windows con AMD deja `AUTO_DESCARGA=true` en el primer arranque para que el script descargue el modelo. Si Ollama falla, Spring vuelve a comprobarlo cada 30 segundos. El modelo puede tardar varios minutos según la red y el equipo. El estado de salud del contenedor indica que el servicio responde. La indexación termina cuando la API indica **listo** y 32 de 32 libros.

Usa los scripts de parada y arranque de la primera sección para incluir las comprobaciones de GPU y el manejo de Ollama en Windows.

Para quitar los contenedores sin borrar los volúmenes usa la siguiente orden. Conserva el historial, las listas y los modelos. Vuelve a usar la orden de arranque para recrear los contenedores.

~~~bash
docker compose down
~~~

## Pruebas

El Dockerfile de Spring ejecuta las pruebas de `MotorTest` e `IndicesTest`. El programa `pruebas/verificar.py` requiere Python 3 sin paquetes adicionales. Cambia el destino con `--url` si modificaste el puerto web.

~~~bash
python3 pruebas/verificar.py
python3 pruebas/verificar.py --ollama
python3 pruebas/paginas.py
~~~

Ejecuta `paginas.py` con el motor estable, ya sea con el índice listo o sin conexión a Ollama. Contrasta las páginas con el cálculo completo de la demo, incluidos el orden, las puntuaciones y los títulos excluidos. Esta comparación solicita expresamente el catálogo completo. Para medir la interfaz, usa la pestaña Red del navegador con el perfil de Sofía y observa las peticiones antes y después de pulsar **Mostrar más**.

Si elegiste CPU, el siguiente comando hace una búsqueda semántica y confirma que Ollama informa cero bytes de memoria de GPU para el modelo. Si cambiaste el puerto de Ollama, añade `--url-ollama` con su dirección completa.

~~~bash
python3 pruebas/verificar.py --cpu
~~~

La prueba siguiente modifica el perfil Invitado. Guarda y quita un título, comprueba que no pueda duplicarse el préstamo, verifica el rechazo de una devolución desde otro perfil y finalmente lo devuelve. Comprueba que el préstamo conserva la fila personal de Rodolfo y que ambas cuentas ven el mismo conteo global. Queda un movimiento en el historial.

~~~bash
python3 pruebas/verificar.py --ollama --prestamo
~~~

Para probar el historial y el conteo global, usa la siguiente opción. Confirma una búsqueda en **Invitado**. Si ya tiene diez, reemplaza la más antigua.

~~~bash
python3 pruebas/verificar.py --busqueda
~~~

En una base de pruebas con **Invitado** sin búsquedas, `python3 pruebas/verificar.py --limite-busquedas` comprueba el recorte al confirmar la búsqueda número once. Deja diez consultas de prueba y suma una búsqueda al título más popular.

La prueba opcional de interfaz usa Playwright y Chromium con Lúmina en ejecución. En un entorno virtual de Python y con los perfiles de ejemplo, ejecuta estas órdenes. La prueba recorre las filas de Sofía en escritorio y móvil, comprueba el foco y cambia de lector sin modificar los préstamos.

~~~bash
python3 -m pip install playwright
python3 -m playwright install chromium
python3 pruebas/filas.py
~~~

También puedes [reproducir las recomendaciones con Python y SQL](guia/LABORATORIO.md).

## Dónde está el código

| Ruta | Función |
| --- | --- |
| servidor/src/main/resources/schema.sql | Tablas, extensión vector y restricción de préstamo activo |
| servidor/src/main/resources/data.sql | Catálogo, lectores y movimientos iniciales, con inserciones idempotentes |
| servidor/src/main/java/mx/atlas/Api.java | Escrituras, buscador y página completa de referencia |
| servidor/src/main/java/mx/atlas/Secciones.java | Rutas que Angular solicita bajo demanda |
| servidor/src/main/java/mx/atlas/Catalogo.java | Proyecciones de tarjetas, fichas, filtros y búsqueda por palabras |
| servidor/src/main/java/mx/atlas/Recomendaciones.java | Selección en SQL, paginación de filas y motivos de la ficha |
| servidor/src/main/java/mx/atlas/Indices.java | Actualización incremental de TF-IDF y cachés acotadas |
| servidor/src/main/java/mx/atlas/Indexador.java | Creación de HNSW y avance del trabajo por lotes |
| servidor/src/main/java/mx/atlas/Afines.java | Selección, puntuación y reutilización de similares por libro |
| indexar.sh, indexar.bat e indexar.sql | Control de la indexación a través del contenedor de PostgreSQL |
| portadas.sh, portadas.bat | Ejecución local del generador en el contenedor de Spring |
| servidor/src/main/java/mx/atlas/Portadas.java e Ilustrador.java | Selección por lotes, diseño y publicación del JPEG |
| servidor/src/main/java/mx/atlas/Biblioteca.java | Préstamos por lector, promedio con pgvector, votos y conteo global |
| servidor/src/main/java/mx/atlas/Busquedas.java | Historial de diez consultas por lector, recomendaciones por contenido y conteos por título |
| servidor/src/main/java/mx/atlas/Tfidf.java | Vocabulario, IDF suavizado y normalización |
| servidor/src/main/java/mx/atlas/Ollama.java | Descarga, generación de vectores y reintentos |
| servidor/src/main/java/mx/atlas/Motor.java | Títulos distintos, afinidad personal y sugerencias de cada préstamo |
| cliente/src/app.ts | Estado de Angular, búsqueda, préstamos y cambios de perfil |
| cliente/src/app.html y estilos.css | Componentes visuales, carruseles y diálogos |
| cliente/public/arte | 32 portadas y 3 imágenes panorámicas locales |

## Alcance y verificación

Este ejemplo independiente trabaja con datos ficticios. No se conecta a SIABUC. Los perfiles son intercambiables y carecen de autenticación. El usuario de base de datos y la clave de demostración son locales. Usa datos sintéticos y evita exponer la demo a Internet. Una instalación con usuarios reales requiere autorización por perfil, minimización del historial y gestión de credenciales y de permisos.

En la versión 1.3.0 se validaron las configuraciones de Compose para CPU, AMD ROCm, Vulkan, NVIDIA y Windows con AMD. Se probaron juntos Angular, Nginx, Spring, PostgreSQL 17 con pgvector y Ollama en CPU, ejecutando los procesos directamente. Se comprobaron las tres selecciones originales con cálculos independientes y se contrastaron las filas por préstamo con la similitud de cada libro. Se probó el cambio de perfil, la expansión y la contracción en escritorio y móvil, y la alternativa TF-IDF sin Ollama. Se verificó el límite de diez consultas al registrar la undécima, al confirmar 32 búsquedas concurrentes y al reiniciar los servicios. Quedan por verificar el arranque con el motor Docker, la ejecución en Windows y la aceleración física por GPU.

En la versión 1.3.1 se probó **Mostrar más** en Chromium con vistas de escritorio y móvil. Se verificaron el orden de las filas, el foco en la primera fila añadida, el último grupo de una sola fila y el reinicio al cambiar de lector. También se comprobó un historial de 13 préstamos con títulos repetidos y la conservación de préstamos, búsquedas y guardados al actualizar una base de prueba de la 1.3.0.

En la versión 1.4.0 se compararon los cuatro perfiles con el cálculo completo, tanto con Qwen3 Embedding en CPU como con TF-IDF. Se probaron los carruseles a 1440 y 390 píxeles de ancho y la actualización desde una base 1.3.1 con movimientos, búsquedas y favoritos. En la prueba de Sofía a 850 píxeles de alto, las tres respuestas JSON iniciales sumaron 4,536 bytes frente a 16,846 de la ruta completa, antes de desplazarse. La cifra excluye las cabeceras, imágenes y demás recursos. No mide el tiempo de carga.

En una base temporal de 10,000 libros sintéticos y 200 préstamos del mismo lector se probaron la paginación, las consultas simultáneas de un perfil y la elección de resultados de una página posterior con TF-IDF. La prueba de [HNSW](guia/evaluar-hnsw.sql) se limita a una tabla temporal. En 1.4.0 la aplicación conservaba la búsqueda vectorial exacta. Las pruebas de esa versión ejecutaron los servicios directamente en Linux, sin validar Docker Engine, Windows ni una GPU física.

En la versión 1.5.0 se probó la [indexación con datos sintéticos](guia/LABORATORIO.md#10-prueba-con-200000-fichas), la reanudación de vectores y listas de similares y la generación local de portadas. Los procesos se ejecutaron directamente en Linux. Se validaron las configuraciones de Compose para CPU, ROCm, Vulkan, NVIDIA y AMD en Windows. Queda por probar la ejecución en Docker Engine, Windows y una GPU física.

Las portadas y escenas se crearon para este ejemplo. Las licencias de Manrope y DM Serif Display están en guia. Los pesos del modelo se descargan desde Ollama al iniciar. Consulta la documentación de [Ollama en Docker](https://docs.ollama.com/docker), [embeddings](https://docs.ollama.com/capabilities/embeddings), [Qwen3 Embedding](https://ollama.com/library/qwen3-embedding:0.6b) y [pgvector](https://github.com/pgvector/pgvector).
