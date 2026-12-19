#!/bin/sh
# Se ejecuta dentro de la imagen de Ollama. El único nodo de render es de AMD.
set -eu
if ! ollama show "$MODELO" >/dev/null 2>&1; then
  case "$AUTO_DESCARGA" in
    true|TRUE|True) ollama pull "$MODELO" ;;
    *) echo "El modelo $MODELO no está descargado y AUTO_DESCARGA está desactivada." >&2; exit 1 ;;
  esac
fi
ollama run --keepalive 10m "$MODELO" "Prueba de GPU de Lumina" >/dev/null
estado=$(ollama ps)
printf '%s\n' "$estado"
# Solo acepta el modelo solicitado y un porcentaje de GPU mayor que cero.
# En modo mixto, la columna PROCESSOR indica primero CPU y después GPU.
while read -r nombre resto; do
  case "$nombre" in
    "$MODELO"|"$MODELO:latest")
      case "$resto" in
        *"/0% CPU/GPU"*|*" 0% GPU"*) exit 1 ;;
        *"% GPU"*|*"% CPU/GPU"*) echo 'GPU AMD verificada.'; exit 0 ;;
      esac
      ;;
  esac
done <<DATOS
$estado
DATOS
echo "Ollama no indicó uso de GPU para $MODELO." >&2
exit 1
