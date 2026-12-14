#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail
command -v pkg >/dev/null || { echo "Use o Termux."; exit 1; }
pkg install -y git cmake clang make pkg-config curl python coreutils tar openssl libc++
build="${LLAMA_BUILD_DIR:-$HOME/majeirkn-build}"
mkdir -p "$build"
tmp=$(mktemp -d "$build/release.XXXXXXXX")
rev=fe1563f36b91a9c99b99e1a347e43edde8e5f880
if [[ -n ${MAJEIRKN_RUNTIME_URL:-} ]]; then
  [[ "$MAJEIRKN_RUNTIME_URL" == https://github.com/majierkn/MajeirknAI-LLM/releases/download/* && ${MAJEIRKN_RUNTIME_SHA256:-} =~ ^[a-f0-9]{64}$ ]] || { echo "Exija release oficial e MAJEIRKN_RUNTIME_SHA256 confiável."; exit 1; }
  curl --proto '=https' -fsSL "$MAJEIRKN_RUNTIME_URL" -o "$tmp/archive"
  echo "$MAJEIRKN_RUNTIME_SHA256  $tmp/archive" | sha256sum -c -
  tar -xzf "$tmp/archive" -C "$tmp" --strip-components=1 runtime/bin
else
  git clone --depth 1 --branch b13267 https://github.com/ggml-org/llama.cpp.git "$tmp/src"
  [[ $(git -C "$tmp/src" rev-parse HEAD) == "$rev" ]]
  cmake -S "$tmp/src" -B "$tmp" -DCMAKE_BUILD_TYPE=Release -DGGML_NATIVE=ON -DGGML_OPENMP=OFF -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_SERVER=ON -DLLAMA_BUILD_UI=OFF
  cmake --build "$tmp" -j2 --target llama-server
fi
server="$tmp/bin/llama-server"
"$server" --version
"$server" --help > "$tmp/help"
grep -q -- '--model ' "$tmp/help"
ln -s "$tmp" "$tmp/link"
mv -Tf "$tmp/link" "$build/current"
echo "Servidor validado: $server"
