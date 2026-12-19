#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

uso() {
  echo 'Uso: bash iniciar.sh [cpu|amd|rocm|vulkan|nvidia] [--validar]'
  echo 'El modo amd exige una GPU Radeon y verifica su uso antes de iniciar la web.'
  echo 'Sin argumentos usa CPU. Con --validar solo revisa la configuración de Compose.'
}

modo=${1:-cpu}
if [[ $modo == --help || $modo == -h ]]; then uso; exit 0; fi
if (( $# > 2 )) || [[ -n ${2:-} && $2 != --validar ]]; then uso >&2; exit 2; fi

# Solo se entrega al contenedor el nodo de render de una GPU AMD (PCI 1002).
# --validar comprueba el YAML sin exigir que el equipo de pruebas tenga GPU.
if [[ $modo == amd ]]; then
  modo=rocm
  if [[ ${2:-} != --validar ]]; then
    export LUMINA_RENDER=''
    for nodo in /dev/dri/renderD*; do
      fabricante="/sys/class/drm/${nodo##*/}/device/vendor"
      if [[ -c $nodo && -r $fabricante && $(<"$fabricante") == 0x1002 ]]; then
        LUMINA_RENDER=$nodo
        break
      fi
    done
    if [[ -z $LUMINA_RENDER ]]; then
      echo 'No se encontró una GPU AMD en /dev/dri. Revisa el controlador amdgpu. El modo amd requiere la Radeon.' >&2
      exit 1
    fi
    if [[ ! -c /dev/kfd ]]; then
      echo 'Sin /dev/kfd. Se comprobará la GPU AMD mediante Vulkan.'
      modo=vulkan
    fi
    echo "Radeon detectada en $LUMINA_RENDER"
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

# Los vectores previos pueden estar en PostgreSQL. Una consulta nueva permite
# comprobar el dispositivo que usa el modelo, incluso con el índice completo.
if [[ ${1:-} == amd ]]; then
  dc=("${comando[@]}" "${archivos[@]}")
  "${dc[@]}" up -d --wait --wait-timeout 120 ollama
  if ! "${dc[@]}" exec -T -e OLLAMA_HOST=127.0.0.1:11435 ollama sh -ec "$(<comprobar-amd.sh)" </dev/null; then
    echo 'No se confirmó la aceleración AMD. Se detiene Ollama del proyecto. Revisa docker compose logs ollama.' >&2
    "${dc[@]}" stop ollama
    exit 1
  fi
fi

"${comando[@]}" "${archivos[@]}" up -d --build
echo 'Abre http://127.0.0.1:8088 si conservaste el puerto predeterminado.'
