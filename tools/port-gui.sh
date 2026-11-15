#!/bin/sh
# usage: tools/port-gui.sh <path under port-wip/main> ...  -> port.sh (remap.sed) + remap-gui.sed + compat imports
cd "$(dirname "$0")/.."
for p in "$@"; do
  files=$(find "port-wip/main/$p" -name "*.java" 2>/dev/null)
  [ -z "$files" ] && { echo "nothing under $p"; continue; }
  sh tools/port.sh "$p"
  for f in $files; do
    out="src/main/java/${f#port-wip/main/}"
    [ -s "$out" ] || { echo "EMPTY $out"; continue; }
    sed -i -f tools/remap-gui.sed "$out"
    pkgline=$(grep -n '^package ' "$out" | head -1 | cut -d: -f1)
    for cls in LegacyGui FontRenderer RenderItem; do
      if grep -q "\b$cls\.\|\b$cls\b" "$out" && ! grep -q "import jp.ngt.rtm.compat.gui.$cls;" "$out" && ! grep -q "^package jp.ngt.rtm.compat.gui;" "$out"; then
        sed -i "${pkgline}a import jp.ngt.rtm.compat.gui.$cls;" "$out"
      fi
    done
  done
done
