#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MODEL_DIR="$ROOT/models"
read -r NAME MODEL_URL MODEL_SHA256 SIZE < <(python3 - "$ROOT/majeirkn/ui/catalog.json" "${1:-0}" <<'PYTHON'
import json,sys
items=json.load(open(sys.argv[1]))["models"]
idx=int(sys.argv[2])
if not 0<=idx<len(items): sys.exit("Modelo desconhecido")
m=items[idx]
print(m["name"],m["source"]+"/resolve/"+m["revision"]+"/"+m["name"],m["sha256"],m["size"])
PYTHON
)
MODEL_FILE="$MODEL_DIR/$NAME"
PART="${MODEL_FILE}.part"
valid_model() {
  [[ -f "$1" ]] && printf '%s  %s\n' "$MODEL_SHA256" "$1" | sha256sum -c -
}

mkdir -p "$MODEL_DIR"
if [[ -e "$MODEL_FILE" ]]; then
  if ! valid_model "$MODEL_FILE"; then
    echo "Modelo existente inválido ou incompleto. Renomeie-o para $PART antes de retomar, se for um download parcial do mesmo modelo."
    exit 1
  fi
  echo "O arquivo do modelo já existe: $MODEL_FILE"
  echo "Apague-o manualmente para baixar novamente."
  exit 0
fi

command -v curl >/dev/null 2>&1 || {
  echo "curl não encontrado. Instale com: pkg install curl"
  exit 1
}

echo "Baixando $NAME ($SIZE bytes)."
echo "Use Wi-Fi e mantenha espaço livre suficiente no armazenamento."
curl --proto "=https" --fail --location --retry 5 --retry-delay 3 --continue-at - \
  "$MODEL_URL" --output "$PART"

if ! valid_model "$PART"; then
  echo "Falha na verificação SHA-256. Renomeie $PART e baixe novamente."
  exit 1
fi

mv "$PART" "$MODEL_FILE"
echo "Download concluído: $MODEL_FILE"
