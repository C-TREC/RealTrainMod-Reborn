#!/bin/sh
# Generates the 1.20.4 MCTE block/item assets from the 1.12 MCTE built-in assets
# (src/main/resources/rtm_builtin/assets/mcte, served by the resource bridge):
#   assets/mcte/blockstates, assets/mcte/models/{block,item}, and adds the mcte textures to
#   assets/minecraft/atlases/blocks.json (written by gen-builtin-assets.sh; entries already present are kept).
set -e
cd "$(dirname "$0")/../src/main/resources"
B=rtm_builtin/assets/mcte
A=assets/mcte
ATLAS=assets/minecraft/atlases/blocks.json
mkdir -p $A/blockstates $A/models/block $A/models/item

fixref() { # 1.12 model refs -> 1.20 (mcte:X -> mcte:block/X)
  sed -e 's/"model" *: *"mcte:\([a-z0-9_]*\)"/"model":"mcte:block\/\1"/g'
}

for f in $B/models/block/*.json; do
  fixref < $f > $A/models/block/$(basename $f)
done

# MODEL-rendered blocks (1.12 EnumBlockRenderType.MODEL); port_in / port_out keep their "meta" variants
for b in minesweeper port_in port_out; do
  fixref < $B/blockstates/$b.json > $A/blockstates/$b.json
done
# miniature: TESR only (RenderMiniature), no block model
printf '%s\n' '{' '  "variants": {' '    "": { "model": "rtm:block/invisible" }' '  }' '}' > $A/blockstates/miniature.json

# item models: the 1.12 ones (ModelLoader names: editor, generator, painter, item_miniature, port_in, port_out,
# minesweeper_<type>); the minesweeper block item (plain ItemBlock, damage 0) uses minesweeper_num0
for f in $B/models/item/*.json; do
  fixref < $f > $A/models/item/$(basename $f)
done
printf '{\n  "parent": "mcte:item/minesweeper_num0"\n}\n' > $A/models/item/minesweeper.json
# block item of the miniature: 1.12 NGTUtilClient.registerBuildinModel(MCTE.miniature, true) (no item model)
printf '%s\n' '{' '  "parent": "builtin/entity"' '}' > $A/models/item/miniature.json

# atlas: every mcte texture referenced by the models
for t in $(grep -hoE '"mcte:(blocks|items)/[A-Za-z0-9_]*"' $A/models/block/*.json $A/models/item/*.json | tr -d '"' | sort -u); do
  grep -q "\"$t\"" $ATLAS && continue
  [ -f $B/textures/${t#mcte:}.png ] || echo "missing texture $t" >&2
  # insert before the closing "  ]" of the sources list
  sed -i "s#^  \]#    , { \"type\": \"single\", \"resource\": \"$t\" }\n  ]#" $ATLAS
done
# the inserted lines start with ", {": move the comma to the end of the previous line
awk 'NR>1 && /^    , \{/ { sub(/^    , /, "    "); prev = prev "," } NR>1 { print prev } { prev = $0 } END { print prev }' $ATLAS > $ATLAS.tmp && mv $ATLAS.tmp $ATLAS
echo "mcte blockstates: $(ls $A/blockstates | wc -l), block models: $(ls $A/models/block | wc -l), item models: $(ls $A/models/item | wc -l), atlas mcte: $(grep -c '"mcte:' $ATLAS)"
