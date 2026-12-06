#!/bin/sh
# GPU backend seam (tw.com.c_trec.rtmr.render.gpu): lists code outside the backend package that refers to OpenGL
# directly (org.lwjgl.opengl, or the raw _gl* / _bindTexture ... functions of Mojang's platform.GlStateManager).
# Allowed: the backend package, mixins into Mojang's GL layer, comments, names inside string literals (script class
# aliases) and, in the pack script stand-in compat/GL11.java (extends LWJGL's GL11), LWJGL's GL11 constants.
# Exit 1 when anything else is found.
cd "$(dirname "$0")/.." || exit 2
hits=$(grep -rnE 'org\.lwjgl\.opengl|GlStateManager.(_[a-zA-Z]|gl[A-Z])' --include=*.java common/src/main/java \
  | grep -v '/tw/com/c_trec/rtmr/render/gpu/' \
  | grep -v '/tw/com/c_trec/rtmr/mixin/' \
  | grep -vE ':[0-9]+:\s*(\*|//|/\*)' \
  | grep -vE '"org\.lwjgl\.opengl\.[A-Za-z0-9]+"' \
  | grep -vE '/ngtlib/renderer/compat/GL11\.java:[0-9]+:' ; \
  grep -nE 'org\.lwjgl\.opengl\.[A-Za-z0-9]+\.gl[A-Z]|GlStateManager.(_[a-zA-Z]|gl[A-Z])' common/src/main/java/tw/com/c_trec/rtmr/ngtlib/renderer/compat/GL11.java \
  | grep -vE ':[0-9]+:\s*(\*|//|/\*)' | sed 's#^#common/src/main/java/tw/com/c_trec/rtmr/ngtlib/renderer/compat/GL11.java:#')
if [ -n "$hits" ]; then
  echo "$hits"
  echo "gpu seam: $(echo "$hits" | cut -d: -f1 | sort -u | wc -l) files refer to OpenGL outside the backend"
  exit 1
fi
echo "gpu seam: clean"
