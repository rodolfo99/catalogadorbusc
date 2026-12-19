@echo off
setlocal EnableExtensions DisableDelayedExpansion
if not "%~2"=="" goto argumentos
if /i "%~1"=="--help" goto ayuda
if /i "%~1"=="-h" goto ayuda
if "%~1"=="/?" goto ayuda
if not "%~1"=="" if /i not "%~1"=="--validar" goto argumentos

pushd "%~dp0" || exit /b 1
if /i "%~1"=="--validar" goto buscar
if not exist "%LOCALAPPDATA%\Lumina\ollama-amd.json" goto buscar
powershell.exe -NoProfile -NonInteractive -ExecutionPolicy RemoteSigned -File ".\amd-windows.ps1" detener
if not errorlevel 1 goto buscar
popd
exit /b 1

:buscar
set "comando=docker compose"
docker compose version >nul 2>&1
if not errorlevel 1 goto ejecutar
set "comando=docker-compose"
docker-compose version >nul 2>&1
if not errorlevel 1 goto ejecutar
echo Instala Docker con Compose v2 para detener Lumina. 1>&2
popd
exit /b 1

:ejecutar
if /i "%~1"=="--validar" goto validar
%comando% -f compose.yaml stop
set "resultado=%errorlevel%"
if "%resultado%"=="0" echo Lumina detenida. Se conservan los prestamos y los modelos.
goto terminar

:validar
%comando% -f compose.yaml config --quiet
set "resultado=%errorlevel%"
if "%resultado%"=="0" echo Configuracion valida. No se detuvieron servicios.

:terminar
popd
exit /b %resultado%

:argumentos
echo Argumentos incorrectos. Ejecuta detener.bat --help para ver las opciones. 1>&2
exit /b 2

:ayuda
echo Uso: detener.bat [--validar]
echo Detiene Lumina y conserva los contenedores, los prestamos y los modelos.
echo Con --validar solo se revisa la configuracion de Compose.
exit /b 0
