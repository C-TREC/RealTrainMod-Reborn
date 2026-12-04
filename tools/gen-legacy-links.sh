#!/bin/bash
# Regenerates common/src/main/resources/rtm/legacy-srg-links.tsv and legacy-class-links.tsv (see tools/GenLegacyLinks.java).
# The inputs are the mapping files and jars Gradle already keeps in ~/.gradle/caches after the 1.20.1 build and a
# 1.7.10 / 1.12.2 Forge workspace have been set up once.
# usage: tools/gen-legacy-links.sh [docs/pack-inventory/srg-members.tsv]
set -e
cd "$(dirname "$0")/.."
C="${GRADLE_USER_HOME:-$HOME/.gradle}/caches"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
"$JAVA" tools/GenLegacyLinks.java . \
  "$C/forge_gradle/mcp_repo/de/oceanlabs/mcp/mcp_config/1.16.5/mcp_config-1.16.5-obf_to_srg.tsrg" \
  "$C/forge_gradle/minecraft_repo/versions/1.16.5/client_mappings.txt" \
  "$(ls -d "$C"/fabric-loom/1.20.1/loom.mappings.1_20_1.layered+hash.*-v2/mappings.tiny | head -1)" \
  "$C/fabric-loom/1.20.1/minecraft-merged.jar" \
  "$C/minecraft/net/minecraft/minecraft_merged/1.7.10/minecraft_merged-1.7.10.jar" \
  "$C/forge_gradle/mcp_repo/net/minecraft/joined/1.12.2/joined-1.12.2.jar" \
  "$@"
