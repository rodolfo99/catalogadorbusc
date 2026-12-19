# Lúmina 1.1.0 · Recomendador de libros

Aplicación didáctica en español con 32 libros ficticios, 22 lectores simulados y 143 préstamos de ejemplo. Cuatro perfiles están disponibles en la interfaz. Incluye portadas e ilustraciones originales, fuentes locales y una práctica con los vectores reales del catálogo.

![Inicio de Lúmina](guia/inicio.jpg)

## Arranque en Ubuntu con solo CPU

Necesitas Docker con el complemento Compose v2, conexión a Internet para la primera compilación y espacio para las imágenes y el modelo. Entra en la carpeta descomprimida que contiene `compose.yaml` y ejecuta este comando.

~~~bash
bash iniciar.sh cpu
~~~

La configuración predeterminada usa solo el procesador, incluido Ollama. Funciona sin tarjeta gráfica dedicada, sin ROCm y sin NVIDIA Container Toolkit. También puedes usar `docker compose up -d --build` desde esta carpeta.

Si ya usabas Lúmina 1.0.0, conserva tu archivo `.env` si lo personalizaste. Usa el mismo servidor de Docker y el mismo nombre de proyecto (`lumina`). Compose reutiliza los volúmenes de PostgreSQL y Ollama al cambiar de versión o de procesador. Evita borrar los volúmenes si quieres conservar tus préstamos y el modelo.

Abre [la biblioteca](http://127.0.0.1:8088). El servidor solicita al contenedor de Ollama la descarga de **qwen3-embedding:0.6b** (unos 639 MB) y calcula los vectores por lotes de cuatro. Mientras se prepara el modelo puedes usar el buscador por palabras, los préstamos y la recomendación mediante TF-IDF y lectores similares. El navegador actualiza el estado. En el menú del perfil, **Cómo se recomienda** muestra el avance.

| Servicio | Implementación | Acceso predeterminado |
| --- | --- | --- |
| cliente | Angular 22, Nginx | [127.0.0.1:8088](http://127.0.0.1:8088) |
| servidor | Spring Boot 3.5.16, Java 21 | [Estado de la API](http://127.0.0.1:8088/api/estado) a través de Nginx |
| db | PostgreSQL 17 y pgvector | Solo en la red privada de Compose, db:5432 |
| ollama | Ollama 0.40.25, volumen propio de modelos | [127.0.0.1:11435/api/tags](http://127.0.0.1:11435/api/tags) |

La instancia del proyecto usa el **puerto 11435** tanto dentro del contenedor como en el equipo. Spring llama a http://ollama:11435. Se conserva el Ollama local del puerto 11434 y su directorio de modelos. No necesitas instalar Java, Python, Angular, PostgreSQL ni un segundo Ollama en el sistema anfitrión para ejecutar la aplicación.

## Cambiar de usuario

En **Inicio**, pulsa **Cambiar usuario** junto al título de la primera fila. En el teléfono, pulsa el icono de dos personas con una flecha. También puedes abrir el menú del perfil en la esquina superior derecha. Elige **Rodolfo**, **Sofía**, **Mateo** o **Invitado**.

Se muestra un lector a la vez. Al elegir otro, las filas empiezan desde su primer libro y se actualizan **Mi lista** y **Mis préstamos**. El navegador recuerda la selección al recargar. Cambiar de usuario conserva los historiales. El libro destacado de la parte superior es común a todos los perfiles.

## Usar la Radeon de la ROG Flow Z13

Para probar la GPU en Ubuntu con Docker Engine local, ejecuta desde la misma carpeta lo siguiente.

~~~bash
bash iniciar.sh amd
~~~

El script comprueba los dispositivos de Linux antes de elegir la configuración de Ollama. Si encuentra un nodo `/dev/dri/renderD*` y `/dev/kfd`, selecciona la imagen ROCm. Si solo encuentra el nodo de renderizado, intenta usar Vulkan. Si falta ese nodo, avisa y elige CPU. Detectar los dispositivos no garantiza que el controlador cargue el modelo en la GPU.

Para el Ryzen AI Max+ 395 con Radeon 8060S (gfx1151), la [guía de GPU de Ollama](https://docs.ollama.com/gpu) indica los requisitos de ROCm en Linux. El script no instala controladores ni modifica permisos del equipo. Si falla la aceleración o prefieres usar el procesador, vuelve a ejecutar `bash iniciar.sh cpu`.

| Comando | Configuración para Ollama |
| --- | --- |
| `bash iniciar.sh cpu` | Solo CPU, opción predeterminada |
| `bash iniciar.sh amd` | Selección según los dispositivos de Linux |
| `bash iniciar.sh rocm` | Imagen de ROCm con /dev/kfd y /dev/dri |
| `bash iniciar.sh vulkan` | Imagen estándar con Vulkan y /dev/dri |
| `bash iniciar.sh nvidia` | Una GPU NVIDIA, por ejemplo una RTX 3090 con NVIDIA Container Toolkit |

El modo ROCm equivale a `docker compose -f compose.yaml -f compose.amd.yaml up -d --build`. Puedes verificar la configuración sin iniciar contenedores agregando `--validar` al comando elegido, por ejemplo `bash iniciar.sh cpu --validar`.

## Comprobar dónde se ejecuta el modelo

Cuando **Cómo se recomienda** indique **listo**, busca **machine learning** y pulsa **Por significado**. Enseguida ejecuta esta orden.

~~~bash
docker compose exec -T -e OLLAMA_HOST=127.0.0.1:11435 ollama ollama ps
~~~

La columna **PROCESSOR** indica el uso de CPU y GPU. En el modo de solo procesador debes ver **100% CPU**. Si no aparece el modelo, repite la búsqueda por significado. Cuando los vectores ya existen en PostgreSQL, consultar las recomendaciones puede hacerse sin cargar el modelo en memoria.

## Recorrido de cinco minutos

1. Abre la ficha de **La memoria del agua** con el perfil Rodolfo y despliega **¿Por qué este libro?**. Observa los votos de lectores y el componente de contenido.
2. Pulsa la tecla de barra diagonal para enfocar el buscador. Prueba **Colima**, **Vera Montes** y **aprendizaje automatico**. Explorar admite filtros de género.
3. Cuando el estado indique **listo**, escribe **machine learning** y pulsa **Por significado**. El modelo busca hasta 12 títulos cercanos, aunque la consulta esté en otro idioma. Compara con **Por palabras**.
4. Regresa a **Inicio**. En **Cambiar usuario**, elige primero **Sofía**, luego **Mateo** y finalmente **Invitado**. Antes de su primer préstamo muestra los títulos más prestados. El botón + guarda un título en Mi lista y no modifica las recomendaciones.
5. Pide **Atlas de la noche**, vuelve al inicio y compara **Para ti** con **Porque pediste…**. Abre **Mis préstamos**, devuelve el libro y consulta el historial. Puedes volver a pedirlo. Nunca cuenta dos veces para el mismo lector.

El botón de préstamo registra una operación de prueba. Cada lector puede tener un préstamo activo por título. Se admiten copias digitales simultáneas entre lectores. El catálogo contiene fichas y portadas, sin textos completos, inventario físico, pagos ni vencimientos.

## Configuración y diagnóstico

Las opciones de .env.example son voluntarias. Para personalizar la instalación copia ese archivo a .env antes del primer arranque. PUERTO_WEB y PUERTO_OLLAMA cambian solamente los puertos publicados. Si se personaliza DB_PASSWORD, debe coincidir con la clave que se usó al crear el volumen. MODELO debe señalar un modelo de embeddings compatible con /api/embed. AUTO_DESCARGA=false permite gestionar manualmente la descarga.

~~~bash
docker compose logs --tail=80 servidor ollama
curl -s http://127.0.0.1:8088/api/estado
curl -s http://127.0.0.1:11435/api/tags
docker compose exec ollama ollama pull qwen3-embedding:0.6b
~~~

La última orden solo hace falta para una descarga manual. Si Ollama falla, Spring vuelve a comprobarlo cada 30 segundos. El modelo puede tardar varios minutos según la red y el equipo. El estado de salud del contenedor indica que el servicio responde. La indexación termina cuando la API indica **listo** y 32 de 32 libros.

~~~bash
docker compose stop
docker compose start
~~~

Para quitar los contenedores sin borrar los volúmenes usa la siguiente orden. Conserva el historial, las listas y los modelos. Vuelve a usar la orden de arranque para recrear los contenedores.

~~~bash
docker compose down
~~~

## Pruebas

El Dockerfile de Spring ejecuta las cinco pruebas unitarias de MotorTest. Las verificaciones externas opcionales requieren Python 3, sin paquetes adicionales. Cambia el destino con --url si modificaste el puerto web.

~~~bash
python3 pruebas/verificar.py
python3 pruebas/verificar.py --ollama
~~~

Si elegiste CPU, el siguiente comando hace una búsqueda semántica y confirma que Ollama informa cero bytes de memoria de GPU para el modelo. Si cambiaste el puerto de Ollama, añade `--url-ollama` con su dirección completa.

~~~bash
python3 pruebas/verificar.py --cpu
~~~

La prueba siguiente modifica el perfil Invitado. Guarda y quita un título, comprueba que no pueda duplicarse el préstamo, verifica el rechazo de una devolución desde otro perfil y finalmente lo devuelve. Queda un movimiento en el historial.

~~~bash
python3 pruebas/verificar.py --ollama --prestamo
~~~

También puedes [seguir la práctica de las clases 1 a 10](guia/LABORATORIO.md).

## Dónde está el código

| Ruta | Función |
| --- | --- |
| servidor/src/main/resources/schema.sql | Tablas, extensión vector y restricción de préstamo activo |
| servidor/src/main/resources/data.sql | Catálogo, lectores y movimientos iniciales, con inserciones idempotentes |
| servidor/src/main/java/mx/atlas/Api.java | API REST y composición de la página |
| servidor/src/main/java/mx/atlas/Biblioteca.java | Consultas parametrizadas, pgvector y movimientos |
| servidor/src/main/java/mx/atlas/Tfidf.java | Vocabulario, IDF suavizado y normalización |
| servidor/src/main/java/mx/atlas/Ollama.java | Descarga, generación de vectores y reintentos |
| servidor/src/main/java/mx/atlas/Motor.java | Historial binario, vecinos, contenido y orden final |
| cliente/src/app.ts | Estado de Angular, búsqueda, préstamos y cambios de perfil |
| cliente/src/app.html y estilos.css | Componentes visuales, carruseles y diálogos |
| cliente/public/arte | 32 portadas y 3 imágenes panorámicas locales |

## Alcance y verificación

Este ejemplo independiente trabaja con datos ficticios. No se conecta a SIABUC. Los perfiles son intercambiables y carecen de autenticación. El usuario de base de datos y la clave de demostración son locales. Mantén los puertos limitados a la máquina y usa datos sintéticos. Una instalación con usuarios reales requiere autorización por perfil, minimización del historial y gestión de credenciales y de permisos.

Se validaron las configuraciones de Compose para CPU, AMD ROCm, Vulkan y NVIDIA. Se compilaron los proyectos y se probaron juntos Angular, Nginx, Spring, PostgreSQL 17 con pgvector y Ollama en CPU, ejecutando los procesos directamente. También se verificaron descarga automática, indexación, navegación, persistencia y operación sin Ollama. Se comprobó el cambio de los cuatro perfiles en el navegador. Tras la búsqueda semántica, Ollama indicó 100 % CPU y cero bytes de memoria de GPU para el modelo. Quedan sin comprobar el arranque de los contenedores y la ejecución en GPU.

Las portadas y escenas se crearon para este ejemplo. Las licencias de Manrope y DM Serif Display están en guia. Los pesos del modelo se descargan desde Ollama al iniciar. Consulta la documentación de [Ollama en Docker](https://docs.ollama.com/docker), [embeddings](https://docs.ollama.com/capabilities/embeddings), [Qwen3 Embedding](https://ollama.com/library/qwen3-embedding:0.6b) y [pgvector](https://github.com/pgvector/pgvector).
