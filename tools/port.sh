#!/bin/sh
# usage: tools/port.sh <path under port-wip/main, e.g. jp/ngt/ngtlib/math> ...
# moves the sources into src/main/java and applies tools/remap.sed
cd "$(dirname "$0")/.."
for p in "$@"; do
  for f in $(find "port-wip/main/$p" -name "*.java" 2>/dev/null); do
    rel=${f#port-wip/main/}
    mkdir -p "src/main/java/$(dirname "$rel")"
    sed -f tools/remap.sed "$f" > "src/main/java/$rel" && rm "$f"
  done
done
