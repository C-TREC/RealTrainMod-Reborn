#!/bin/sh
# Generates the 1.20.4 block/item assets of the registry skeleton from the 1.12 RTM built-in assets
# (src/main/resources/rtm_builtin/assets/rtm, served by the resource bridge), see docs/block-meta-map.md:
#   assets/rtm/blockstates, assets/rtm/models/{block,item}, assets/minecraft/atlases/blocks.json
# Textures stay where they are (rtm_builtin, sanitized paths); the atlas lists them because the bridge
# does not list directories.
set -e
cd "$(dirname "$0")/../src/main/resources"
B=rtm_builtin/assets/rtm
A=assets/rtm
ATLAS=assets/minecraft/atlases/blocks.json
mkdir -p $A/blockstates $A/models/block $A/models/item assets/minecraft/atlases

fixref() { # 1.12 model refs -> 1.20 (rtm:X -> rtm:block/X), renamed / misspelled textures
  sed -e 's/"model" *: *"rtm:\([a-z0-9_]*\)"/"model":"rtm:block\/\1"/g' \
      -e 's/rtm:items\/itemMirrorBlock/rtm:items\/item_mirror_block/g' \
      -e 's/rtm:items\/itemMirror"/rtm:items\/item_mirror"/g' \
      -e 's/"items\/bucket_lava"/"minecraft:item\/lava_bucket"/g'
}

# --- block models: every 1.12 block model except the unregistered brick slab ones
for f in $B/models/block/*.json; do
  n=$(basename $f)
  case $n in *brick_slab*) continue ;; esac
  fixref < $f > $A/models/block/$n
done
printf '%s\n' '{' '  "textures": {' '    "particle": "minecraft:missingno"' '  }' '}' > $A/models/block/invisible.json

# --- blockstates: MODEL-rendered blocks from 1.12 ("normal" -> ""), everything else invisible (TESR blocks)
MODEL_BLOCKS="iron_pillar fire_brick hot_stove_brick steel_slab steel_material station_core marker marker_switch signal_converter train_workbench slot moving_machine"
for b in $MODEL_BLOCKS; do
  fixref < $B/blockstates/$b.json | sed 's/"normal"/""/' > $A/blockstates/$b.json
done
INVISIBLE_BLOCKS="insulator signal crossing connector rrs turnstile point signboard ticket_vendor light_block flag fluorescent linepole scaffold scaffold_stairs framework pipe plant_ornament speaker mechanism converter_core converter_base paint effect mirror mirror_cube decoration large_rail_base large_rail_core large_rail_switch_base large_rail_switch_core turntable_core"
for b in $INVISIBLE_BLOCKS; do
  printf '%s\n' '{' '  "variants": {' '    "": { "model": "rtm:block/invisible" }' '  }' '}' > $A/blockstates/$b.json
done

# --- item models: copy the 1.12 item models (same names), then per-registry-name models with overrides
for f in $B/models/item/*.json; do
  n=$(basename $f)
  case $n in *brick_slab*) continue ;; esac
  fixref < $f > $A/models/item/$n
done

# overrides <regname> "<meta>:<1.12 model> ..."  (item property rtm:meta = meta / 1024, RTMItem.META_PROPERTY)
overrides() {
  reg=$1; shift
  first=""; body=""
  for pair in $*; do
    m=${pair%%:*}; model=${pair#*:}
    [ -f $A/models/item/$model.json ] || { echo "missing 1.12 item model $model for $reg" >&2; continue; }
    [ -z "$first" ] && first=$model
    v=$(awk "BEGIN{printf \"%.10f\", $m/1024}")
    [ -n "$body" ] && body="$body,"
    body="$body
    { \"predicate\": { \"rtm:meta\": $v }, \"model\": \"rtm:item/$model\" }"
  done
  if [ "$reg" = "$first" ]; then echo "name clash $reg" >&2; exit 1; fi
  printf '{\n  "parent": "rtm:item/%s",\n  "overrides": [%s\n  ]\n}\n' "$first" "$body" > $A/models/item/$reg.json
}
alias_model() { # <regname> <1.12 model>
  printf '{\n  "parent": "rtm:item/%s"\n}\n' "$2" > $A/models/item/$1.json
}

# 1.12 RTMItem.initClient / RTMBlock.initClient (meta -> model name)
overrides installed_object "0:istl_obj_0 1:istl_obj_1 3:istl_obj_3 4:istl_obj_4 5:istl_obj_5 6:istl_obj_6 7:istl_obj_7 8:istl_obj_8 9:istl_obj_9 10:istl_obj_10 11:istl_obj_11 12:istl_obj_12 13:istl_obj_13 14:istl_obj_14 16:istl_obj_16 17:istl_obj_17 18:istl_obj_18 19:istl_obj_19 20:istl_obj_20 21:istl_obj_21 22:istl_obj_22 23:istl_obj_23 24:istl_obj_24"
overrides item_train "0:item_train_0 1:item_train_1 2:item_train_2 3:item_train_3 127:item_train_fixrtm_test"
overrides item_motorman "0:item_npc_0 1:item_npc_1"
overrides item_cargo "0:cargo_0 1:cargo_1 2:cargo_2"
overrides item_vehicle "0:vehicle_0 1:vehicle_1 2:vehicle_2 3:vehicle_3 4:vehicle_4"
alias_model item_decoration decoration_block
overrides material "0:material_0 1:material_1 2:material_2 3:material_3 4:material_4 8:material_8"
alias_model ticketbook ticket_book
overrides money "0:money_0 1:money_1 2:money_2 3:money_3 4:money_4 5:money_5 6:money_6 7:money_7 8:money_8"
overrides item_mirror "0:mirror_0 21:mirror_21 23:mirror_23 25:mirror_25 27:mirror_27 29:mirror_29 31:mirror_31 33:mirror_33 35:mirror_35"
# bullet: BulletType id*4 + 0 ammo / 1 bullet / 2 case; icon CANNON(0,5) HANDGUN(1) RIFLE(3,4) ROCKET(6: "cannonball")
overrides bullet "0:ammo_cannonball 1:bullet_cannonball 2:case_cannonball 4:ammo_handgun 5:bullet_handgun 6:case_handgun 12:ammo_rifle 13:bullet_rifle 14:case_rifle 16:ammo_rifle 17:bullet_rifle 18:case_rifle 20:ammo_cannonball 21:bullet_cannonball 22:case_cannonball 24:ammo_cannonball 25:bullet_cannonball 26:case_cannonball"
M="0:marker0 1:marker1 2:marker2 3:marker3 4:marker20 5:marker21 6:marker22 7:marker23 8:marker_fixrtm_merged"
overrides marker "$M"
overrides marker_switch "$M"
overrides signal_converter "0:signal_converter0 1:signal_converter1 2:signal_converter2 3:signal_converter3 4:signal_converter4"
overrides train_workbench "0:train_workbench0 1:train_workbench1"
# moving_machine: the 1.12 meta-0 item model has the registry name; copy it to moving_machine_0 first
fixref < $B/models/item/moving_machine.json > $A/models/item/moving_machine_0.json
overrides moving_machine "0:moving_machine_0 1:vehicle_generator"

# block items of TESR / invisible blocks: 1.12 registered no item model (NGTUtilClient.registerBuildinModel(noItem))
for b in $INVISIBLE_BLOCKS; do
  printf '%s\n' '{' '  "parent": "builtin/entity"' '}' > $A/models/item/$b.json
done

# --- block atlas (minecraft:blocks reads assets/minecraft/atlases/blocks.json of every pack): every rtm /
#     fix-rtm texture referenced by the models. fix-rtm:generated/* is created at runtime by fixRTM (not ported).
{
  echo '{'
  echo '  "sources": ['
  { grep -hoE '"(rtm|fix-rtm):[a-z0-9_/]*"' $A/models/block/*.json $A/models/item/*.json | tr -d '"'
    # fluid textures (RTMFluidClient, Forge fluid model: not referenced by a block model)
    printf '%s\n' rtm:blocks/exhaust_gas rtm:blocks/furnace_fire rtm:blocks/pig_iron_l rtm:blocks/slag; } \
    | grep -v -e '^rtm:block/' -e '^rtm:item/' -e '^rtm:meta$' -e '^fix-rtm:generated/' | sort -u | \
    awk 'BEGIN{n=0} {if (n++) printf ",\n"; printf "    { \"type\": \"single\", \"resource\": \"%s\" }", $0} END{printf "\n"}'
  echo '  ]'
  echo '}'
} > $ATLAS

# report textures that the bridge cannot serve
grep -oE '"resource": "[a-z-]+:[^"]*"' $ATLAS | sed -E 's/"resource": "([a-z-]+):(.*)"/\1 \2/' | while read ns t; do
  [ -f rtm_builtin/assets/$ns/textures/$t.png ] || echo "missing texture $ns:$t" >&2
done
echo "blockstates: $(ls $A/blockstates | wc -l), block models: $(ls $A/models/block | wc -l), item models: $(ls $A/models/item | wc -l), atlas: $(grep -c single $ATLAS)"
