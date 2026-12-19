#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

uso() {
  echo 'Uso: bash detener.sh [--validar]'
  echo 'Detiene Lúmina y conserva los contenedores, los préstamos y los modelos.'
  echo 'Con --validar solo revisa la configuración de Compose.'
}

if (( $# > 1 )); then uso >&2; exit 2; fi
case ${1:-} in
  -h|--help) uso; exit 0 ;;
  ''|--validar) ;;
  *) uso >&2; exit 2 ;;
esac

if docker compose version >/dev/null 2>&1; then
  comando=(docker compose)
elif docker-compose version >/dev/null 2>&1; then
  comando=(docker-compose)
else
  echo 'Instala Docker con Compose v2 para detener Lúmina.' >&2
  exit 1
fi

# Los archivos de GPU solo cambian la configuración de Ollama.
# Los cuatro servicios pertenecen al mismo proyecto definido en compose.yaml.
if [[ ${1:-} == --validar ]]; then
  "${comando[@]}" -f compose.yaml config --quiet
  echo 'Configuración válida. No se detuvieron servicios.'
  exit 0
fi

"${comando[@]}" -f compose.yaml stop
echo 'Lúmina detenida. Se conservan los préstamos y los modelos.'
