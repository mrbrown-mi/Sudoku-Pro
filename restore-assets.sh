#!/bin/bash
# Decode base64-stored binary assets (tunes, sfx, launcher icons).
set -euo pipefail
cd "$(dirname "$0")"
find assets res -name '*.b64' | while read -r f; do
  out="${f%.b64}"
  mkdir -p "$(dirname "$out")"
  base64 -d "$f" > "$out"
  echo "restored $out"
done
