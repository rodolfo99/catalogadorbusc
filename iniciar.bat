@echo off
setlocal EnableExtensions DisableDelayedExpansion
if not "%~3"=="" goto argumentos
if /i "%~1"=="--help" goto ayuda
if /i "%~1"=="-h" goto ayuda
if "%~1"=="/?" goto ayuda

set "validar=0"
if /i "%~2"=="--validar" set "validar=1"
if not "%~2"=="" if "%validar%"=="0" goto argumentos
set "modo=cpu"
set "archivos=-f compose.yaml"
if "%~1"=="" goto preparar
if /i "%~1"=="cpu" goto preparar
if /i "%~1"=="--validar" goto validar_cpu
if /i "%~1"=="amd" goto amd
if /i "%~1"=="nvidia" goto nvidia
if /i "%~1"=="rocm" goto rocm
if /i "%~1"=="vulkan" goto vulkan
goto argumentos

:validar_cpu
if not "%~2"=="" goto argumentos
set "validar=1"
goto preparar

:amd
set "modo=amd"
set "archivos=-f compose.yaml -f compose.windows-amd.yaml"
goto preparar

:nvidia
set "modo=nvidia"
set "archivos=-f compose.yaml -f compose.gpu.yaml"
goto preparar

:rocm
set "modo=rocm"
set "archivos=-f compose.yaml -f compose.amd.yaml"
echo ROCm requiere un motor Docker Linux con /dev/kfd y /dev/dri.
goto preparar

:vulkan
set "modo=vulkan"
set "archivos=-f compose.yaml -f compose.vulkan.yaml"
echo Vulkan requiere un motor Docker Linux con /dev/dri.

:preparar
pushd "%~dp0" || exit /b 1
set "comando=docker compose"
docker compose version >nul 2>&1
if not errorlevel 1 goto ejecutar
set "comando=docker-compose"
docker-compose version >nul 2>&1
if not errorlevel 1 goto ejecutar
echo Instala Docker con Compose v2 para ejecutar Lumina. 1>&2
popd
exit /b 1

:ejecutar
echo Lumina - modo %modo%
if "%validar%"=="1" goto validar
if "%modo%"=="amd" goto iniciar_amd
if not exist "%LOCALAPPDATA%\Lumina\ollama-amd.json" goto contenedores
powershell.exe -NoProfile -NonInteractive -ExecutionPolicy RemoteSigned -File ".\amd-windows.ps1" detener
if errorlevel 1 goto error_amd

:contenedores
%comando% %archivos% up -d --build
set "resultado=%errorlevel%"
goto direccion

:iniciar_amd
powershell.exe -NoProfile -NonInteractive -ExecutionPolicy RemoteSigned -File ".\amd-windows.ps1" iniciar
set "resultado=%errorlevel%"

:direccion
if "%resultado%"=="0" echo Abre http://127.0.0.1:8088 si conservaste el puerto predeterminado.
goto terminar

:validar
%comando% %archivos% config --quiet
set "resultado=%errorlevel%"
if "%resultado%"=="0" echo Configuracion valida. No se iniciaron servicios.
goto terminar

:error_amd
set "resultado=1"

:terminar
popd
exit /b %resultado%

:argumentos
echo Argumentos incorrectos. Ejecuta iniciar.bat --help para ver las opciones. 1>&2
exit /b 2

:ayuda
echo Uso: iniciar.bat [cpu^|amd^|nvidia^|rocm^|vulkan] [--validar]
echo Sin argumentos usa CPU. El modo amd requiere Ollama para Windows y una GPU Radeon.
echo Los modos rocm y vulkan requieren los dispositivos del motor Linux.
echo Con --validar solo se revisa la configuracion de Compose.
exit /b 0
