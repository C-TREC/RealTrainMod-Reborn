# -*- coding: utf-8 -*-
ID = "items"
TITLE = "物品、方塊與扁平化"
LEAD = ("1.20 的方塊沒有 metadata、沒有 Material，屬性要在建構前決定；物品以損傷值區分種類的做法也與扁平化後的系統衝突。"
        "本章說明 RTMR 如何在保留 1.12 程式碼的前提下重現方塊屬性、光照與破壞行為，並把以 meta 區分種類的 RTM 物品扁平化。")

C = "common/src/main/java/tw/com/c_trec/rtmr/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="it-flat">物品扁平化</h2>')
    P.append(h.why("<p>使用者決定（2026-11-23）：以損傷值（1.12 metadata）區分種類的 RTM 物品改為每種一個物品 ID。損傷值在 1.20 是耐久，帶耐久的物品不能堆疊，也與其他模組、配方檢視、資料包衝突。</p>"))
    P.append(h.how("<p>" + c("ItemFlattening") + " 是共用的對照表：家族（舊 ID）＋meta ↔ 種類物品。" + c("ItemUtil.create") + "／" + c("getMetadata") + " 用它在兩者之間互換，所以 1.12 依 meta 分支的程式碼不必改；"
                   "讀取物品堆疊時（" + c("ItemStackFlatteningMixin") + "：" + c("ItemStack#of(CompoundTag)") + "，涵蓋玩家背包、容器、掉落物、物品展示框、hotbar.nbt）把舊 ID＋Damage 轉成新 ID；世界轉換器與腳本層也用同一張表。"
                   "表格只含字串，所以物品註冊前讀到的資料也能轉換。" + c("ItemLegacyFlattened") + " 是舊 ID 下仍註冊的隱藏物品，作為漏網舊堆疊的保險：放進玩家背包時變成對應的新物品。</p>"))
    P.append(h.code(C + "item/flattening/ItemFlattening.java", r"public static CompoundTag convertStackTag\(CompoundTag stack\)", r"^        return out;", notes={
        r"if \(f == null\) return stack;": "不是舊 ID：原樣回傳（只多一次 map 查詢）。",
        r"if \(f.block && damage == 0\) return stack;": "方塊家族的 meta 0 沿用舊 ID。",
        r'rest.remove\("Damage"\);': "移除 Damage；tag 變空就整個移除。",
        r'out.putString\("id", PLACEHOLDER_ID\);': "沒有對應種類：改成 rtm:legacy_placeholder，原資料放進 placeholder tag。",
        r'out.putString\("id", f.id\(m\)\);': "換成新種類 ID；Count 與其他 NBT 不變。"}, title="ItemFlattening#convertStackTag"))
    P.append(h.note("<p>家族表有 13 個家族、89 個種類（非方塊 8 個：installed_object、item_train、item_vehicle、item_cargo、item_motorman、material、money、bullet；方塊 5 個：train_workbench、signal_converter、moving_machine、marker、marker_switch）。"
                    "2026-11-23 扁平化時是 14 個家族、98 個種類；其中的鏡子物品（item_mirror，9 種）已在 2026-11-28 隨鏡子功能移除。8 個非方塊舊 ID 仍註冊為隱藏的保險物品。</p>"))
    P.append(h.test("<p>" + c("FlatteningServerSelfTest") + "（" + c("-PrtmFlattentest") + "，專用伺服器）：對照表與註冊的種類、ItemUtil、箱子／掉落物／玩家物品欄中的舊物品轉換、保險用舊物品、創造分頁順序、RTM 配方、腳本層與世界轉換器；"
                    + c("FlatteningClientSelfTest") + "：每個新舊物品都有烘焙好的模型與翻譯。</p>"))

    P.append('<h2 id="it-blocks">方塊屬性、光照與破壞</h2>')
    P.append(h.table(["類別", "替代的 1.12 API", "說明"], [
        [c("LegacyBlockProps"), c("setHardness") + "、" + c("setResistance") + "、" + c("setLightLevel") + "…", "1.20 要在建構前放進 BlockBehaviour.Properties：以相同算式重現；也宣告 1.12 的 isOpaqueCube／isFullCube，決定遮擋、預設光透度、紅石傳導與窒息；採集工具改以 mineable/pickaxe 標籤表達"],
        [c("LegacyMaterial"), c("Material"), "RTM 方塊依賴的 1.12 Material（數值與 1.12 常數相同）"],
        [c("LegacyLight"), "依方塊實體決定的亮度", "1.20 光照只看方塊狀態：加 LIGHT 屬性，每次方塊實體更新後由伺服器同步成 1.12 的值"],
        [c("LegacyLiquidFluid"), "RTM 液體（鐵水、爐渣）", "本身不擴散（仍由 RTM 方塊邏輯處理），存在是為了讓原版流體渲染器畫出它、液體射線命中、以 minecraft:lava 標籤給熔岩效果；Forge 另需 FluidType（" + c("ForgeFluids") + "）"],
        [c("ILegacyMetaBlock"), c("getStateFromMeta") + "／" + c("getMetaFromState"), "用過 meta 的方塊以 BlockState 屬性精確重現 meta 值，供舊世界轉換與腳本使用"],
        [c("IRemovedByPlayer"), "Forge " + c("Block#removedByPlayer"), "玩家破壞方塊時取代移除動作；Fabric 換掉 removeBlock、Forge 換掉 onDestroyedByPlayer（各自的 ServerPlayerGameModeMixin／MultiPlayerGameModeMixin）"],
        [c("ITickableTileEntity") + "、" + c("ISubBlocks") + "、" + c("ICreativeSubItems") + "、" + c("IItemBlockMeta"), "1.12 介面", "ticker、創造分頁子項目、方塊物品 meta"],
        [c("LegacyBlockMaterial"), c("IBlockState#getMaterial()"), "給 EntityBullet：NGT／RTM 方塊用其 1.12 材質，1.12 已有的原版方塊依當時的建構子對照，新方塊依標籤推測"],
    ], cls="small", widths=["22%", "22%", "56%"]))
    P.append(h.code(C + "ngtlib/block/LegacyBlockProps.java", 127, 147, notes={128: "地圖顏色、硬度、爆炸抗性（＝1.12 blockResistance／5）、聲音、推動反應。", 134: "非 opaque：noOcclusion＋dynamicShape（1.12 每次重新查詢 AABB，1.20 預設會快取形狀）。", 141: "紅石傳導＝1.12 isNormalCube。", 145: "窒息與視線阻擋＝blocksMovement && fullCube。"}))

    P.append('<h2 id="it-recipes">配方：資料包 JSON 與 5×5 工作台</h2>')
    P.append("<p>" + c("LegacyIngredient") + " 是 1.12 " + c("ShapedRecipes55") + " 的一格：重現物品＋meta（32767＝任意）、礦物辭典、染料比對，也可列 1.20 標籤（" + c("#minecraft:planks") + "、" + c("#rtm:steel_ingots") +
             "）與資料包 JSON 的 " + c("damage") + "。RTM 自己的配方改為資料包 JSON（" + c("rtm:shaped55") + "／" + c("rtm:repair") + "，2026-11-23，可由資料包以同 ID 覆寫）；其他模組以 " + c("RecipeManager#addRecipe") +
             " 加入的由 " + c("RecipeManagerMixin") + " 在資料包載入後加入原版配方管理器，兩者都經配方同步封包到客戶端。" + c("RtmSteelmaking") + "（第 12 章）讓自帶煉鋼的附加模組關閉內建煉鋼。</p>")
    P.append(h.code(C + "mixin/RecipeManagerMixin.java", r"@Inject", r"^    }", notes={r"@Inject": "RecipeManager#apply 結尾：每次資料包（重新）載入後。"}))
    return "\n".join(P)
