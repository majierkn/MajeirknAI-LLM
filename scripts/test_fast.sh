#!/usr/bin/env bash
set -euo pipefail
if [[ ${GITHUB_ACTIONS:-} == true ]]; then
  trap 'echo "::error file=scripts/test_fast.sh,line=$LINENO::Falha em $BASH_COMMAND ${test:-}"' ERR
fi
cd "$(dirname "$0")/.."
for f in run.sh scripts/*.sh android/prepare-runtime.sh dist/bootstrap.sh; do bash -n "$f"; done
python3 -m unittest discover -s testes -p 'test_*.py'
node testes/context.cjs
for f in majeirkn/ui/*.js; do node --check "$f"; done
python3 testes/fragmented.py
python3 -m http.server 8791 --bind 127.0.0.1 --directory majeirkn/ui >/dev/null 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for test in browser migration documents visual; do
  python3 "testes/$test.py" 2> >(while IFS= read -r line; do
    echo "$line" >&2
    if [[ ${GITHUB_ACTIONS:-} == true && "$line" == *"File "*"testes/"* ]]; then
      echo "::error::$line"
    fi
  done)
done
