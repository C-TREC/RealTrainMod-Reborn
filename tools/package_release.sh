#!/bin/sh
# Builds the production jar and collects it with its runtime dependencies into release/<version>/
cd "$(dirname "$0")/.."
VER=$(grep '^version=' gradle.properties | cut -d= -f2 | tr -d '\r')
JAVA_HOME="/c/Program Files/Java/jdk-17.0.18" ./gradlew build -x test -q || exit 1
OUT="release/$VER"
rm -rf "$OUT" && mkdir -p "$OUT/mods"
cp "build/libs/rtm-fabric-1204-$VER.jar" "$OUT/mods/"
G=~/.gradle/caches/modules-2/files-2.1
cp $G/net.fabricmc.fabric-api/fabric-api/0.97.3+1.20.4/*/fabric-api-0.97.3+1.20.4.jar "$OUT/mods/"
cp $G/net.fabricmc/fabric-language-kotlin/1.10.17+kotlin.1.9.22/*/fabric-language-kotlin-1.10.17+kotlin.1.9.22.jar "$OUT/mods/"
# optional: ATSAssistMod (separate mod, needs this RTM build)
ATS=$(ls ../ATSAssistMod_Fabric1204/build/libs/ATSAssistMod-*-fabric1204.jar 2>/dev/null | grep -v sources | sort -V | tail -1)
if [ -n "$ATS" ]; then mkdir -p "$OUT/optional"; cp "$ATS" "$OUT/optional/"; fi
# optional: RTMR MTR Compat (RTM trains on Minecraft Transit Railway 4.0.5 rails; separate mod, needs this RTM build and MTR)
MTRC=$(ls ../RTMR_MTR_Compat/build/libs/RTMR-MTR-Compat-*-fabric1204.jar 2>/dev/null | grep -v sources | sort -V | tail -1)
if [ -n "$MTRC" ]; then mkdir -p "$OUT/optional"; cp "$MTRC" "$OUT/optional/"; fi
cp "docs/RELEASE_$VER.md" "$OUT/README.md"
ls -la "$OUT/mods"
