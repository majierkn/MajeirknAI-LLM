#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
version=b13267
archive="llama-$version-bin-android-arm64.tar.gz"
sha=000a6f6d9ba5a5c43dee3e0f0735960118b1fe55918c91cb92456cc51509cbb9
mkdir -p build
tmp=$(mktemp -d build/runtime.XXXXXX)
trap 'rm -rf "$tmp"' EXIT
curl -fLSs --retry 3 "https://github.com/ggml-org/llama.cpp/releases/download/$version/$archive" -o "$tmp/$archive"
echo "$sha  $tmp/$archive" | sha256sum -c -
tar -xzf "$tmp/$archive" -C "$tmp" --strip-components=1
jni=build/runtime/arm64-v8a
mkdir -p "$jni"
cp "$tmp"/lib{ggml-base,ggml,ggml-cpu-*,llama-server-impl,llama-common,llama,mtmd}.so "$jni/"
install -m755 "$tmp/llama-server" "$jni/libllama-server.so"
for lib in "$jni"/*.so; do
    readelf -h "$lib" | grep -q 'Machine:.*AArch64'
    for dep in $(readelf -d "$lib" | awk '/NEEDED/ {gsub(/[][]/,"",$5); print $5}'); do
        case "$dep" in libc.so|libm.so|libdl.so) continue;; esac
        test -f "$jni/$dep" || { echo "Falta $dep"; exit 1; }
    done
done
