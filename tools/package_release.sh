#!/bin/sh
# Builds the production jar and collects it with its runtime dependencies into release/<version>/
# (Minecraft 1.20.1, Fabric build of the Architectury layout: fabric/build/libs/rtmr-fabric-1201-<version>.jar)
cd "$(dirname "$0")/.."
VER=$(grep '^version=' gradle.properties | cut -d= -f2 | tr -d '\r')
prop() { grep "^$1=" gradle.properties | cut -d= -f2 | tr -d '\r'; }
FAPI=$(prop fabric_api_version)
ARCH=$(prop architectury_version)
FLK=$(prop fabric_kotlin_version)
JAVA_HOME="/c/Program Files/Java/jdk-17.0.18" ./gradlew build -x test -q || exit 1
OUT="release/$VER"
rm -rf "$OUT" && mkdir -p "$OUT/mods"
cp "fabric/build/libs/rtmr-fabric-1201-$VER.jar" "$OUT/mods/"
G=~/.gradle/caches/modules-2/files-2.1
cp $G/net.fabricmc.fabric-api/fabric-api/$FAPI/*/fabric-api-$FAPI.jar "$OUT/mods/"
cp $G/dev.architectury/architectury-fabric/$ARCH/*/architectury-fabric-$ARCH.jar "$OUT/mods/"
cp $G/net.fabricmc/fabric-language-kotlin/$FLK/*/fabric-language-kotlin-$FLK.jar "$OUT/mods/"
# optional: ATSAssistMod (separate mod, needs this RTM build; a 1.20.1 build of it is needed)
ATS=$(ls ../ATSAssistMod_Fabric1201/build/libs/ATSAssistMod-*-fabric1201.jar 2>/dev/null | grep -v sources | sort -V | tail -1)
if [ -n "$ATS" ]; then mkdir -p "$OUT/optional"; cp "$ATS" "$OUT/optional/"; fi
[ -f "docs/RELEASE_$VER.md" ] && cp "docs/RELEASE_$VER.md" "$OUT/README.md"
ls -la "$OUT/mods"
