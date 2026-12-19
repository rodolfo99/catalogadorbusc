#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

uso() {
  echo 'Uso: bash iniciar.sh [cpu|amd|rocm|vulkan|nvidia] [--validar]'
  echo 'Sin argumentos usa CPU. Con --validar solo revisa la configuración de Compose.'
}

modo=${1:-cpu}
if [[ $modo == --help || $modo == -h ]]; then uso; exit 0; fi
if (( $# > 2 )) || [[ -n ${2:-} && $2 != --validar ]]; then uso >&2; exit 2; fi

# El modo predeterminado no inspecciona ni solicita dispositivos gráficos.
if [[ $modo == amd ]]; then
  if ! compgen -G '/dev/dri/renderD*' >/dev/null; then
    echo 'No se encontró un dispositivo de renderizado. Se usará CPU.' >&2
    modo=cpu
  elif [[ -c /dev/kfd ]]; then
    modo=rocm
  else
    echo 'No se detectó /dev/kfd. Se intentará usar Vulkan.' >&2
    modo=vulkan
  fi
fi

archivos=(-f compose.yaml)
case "$modo" in
  cpu) ;;
  rocm) archivos+=(-f compose.amd.yaml) ;;
  vulkan) archivos+=(-f compose.vulkan.yaml) ;;
  nvidia) archivos+=(-f compose.gpu.yaml) ;;
  *) uso >&2; exit 2 ;;
esac

if docker compose version >/dev/null 2>&1; then
  comando=(docker compose)
elif docker-compose version >/dev/null 2>&1; then
  comando=(docker-compose)
else
  echo 'Instala Docker con Compose v2 para ejecutar Lúmina.' >&2
  exit 1
fi

echo "Lúmina · modo $modo"
if [[ ${2:-} == --validar ]]; then
  "${comando[@]}" "${archivos[@]}" config --quiet
  echo 'Configuración válida. No se iniciaron servicios.'
  exit 0
fi

"${comando[@]}" "${archivos[@]}" up -d --build
echo 'Abre http://127.0.0.1:8088 si conservaste el puerto predeterminado.'
