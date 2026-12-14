#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail
target="${MAJEIRKN_DIR:-$HOME/MajeirknAI-LLM}"
if [[ -e "$target" || -L "$target" ]]; then
  echo "Destino preservado. Use MAJEIRKN_DIR=$target-novo para instalar ao lado."
  exit 1
fi
pkg install -y git python coreutils
mkdir -p "$(dirname "$target")"
stage=$(mktemp -d "$target.tmp.XXXXXXXX")
git clone --depth 1 --branch "${MAJEIRKN_BRANCH:-main}" https://github.com/majierkn/MajeirknAI-LLM.git "$stage"
git -C "$stage" fsck --no-dangling
(cd "$stage"; python main.py --help >/dev/null; bash scripts/install.sh)
mv -Tn "$stage" "$target"
[[ ! -d "$stage" ]]
echo "Instalado em $target. Execute bash scripts/download_model.sh se precisar do modelo."
