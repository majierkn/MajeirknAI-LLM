#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MODEL_DIR="$ROOT/models"
MODEL_FILE="$MODEL_DIR/Qwen3.5-2B-Q4_K_M.gguf"
MODEL_URL="https://huggingface.co/SoAIHQ/Qwen3.5-2B-GGUF/resolve/377fa65bb36aa83414de1ab3b40f6f15b0324cdc/Qwen3.5-2B-Q4_K_M.gguf"

# Um arquivo interrompido nunca deve ocupar o caminho usado pelo launcher.
PART="${MODEL_FILE}.part"
MODEL_SHA256="a8b50de00b780c0f3c16f07cb041a1ecd678b6e22fd8cde91e57fe4b5031523b"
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

echo "Baixando Qwen3.5-2B Q4_K_M (aprox. 1,31 GB)."
echo "Use Wi-Fi e mantenha espaço livre suficiente no armazenamento."
curl --fail --location --retry 5 --retry-delay 3 --continue-at - \
  "$MODEL_URL" --output "$PART"

if ! valid_model "$PART"; then
  echo "Falha na verificação SHA-256. Renomeie $PART e baixe novamente."
  exit 1
fi

mv "$PART" "$MODEL_FILE"
echo "Download concluído: $MODEL_FILE"
