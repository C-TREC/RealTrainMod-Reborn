# 舊世界佔位物件還原對照表（rtm_legacy_mappings）

舊世界（1.7.10 / 1.12.2）轉換時，沒有 1.20 對應的其他模組方塊／物品／實體會變成 RTM 佔位物件，原始資料（登錄名、meta、TE NBT）
存在 `<world>/rtm_legacy/placeholders/`。之後裝上該模組的 1.20 版時，依「對照表」自動換回真正的方塊。

## 對照表放哪裡（先找到的優先）

1. Java：`LegacyRestore.registerBlockRestorer(names, restorer)`、`registerEntityRestorer(...)`、`registerItemRestorer(...)`
2. `config/rtm_legacy_mappings/*.json`（使用者自訂；`/rtm legacy reload` 立即生效）
3. 任何模組或資料包的 `data/<ns>/rtm_legacy_mappings/*.json`（移植版可自帶；RTM 內建 Eki Mod、SignalControllerMod 的表；原版 `/reload` 也會重讀）
4. `config/rtm.cfg` → `legacy` → `autoRestoreSameName`（預設 false）：舊 id 與現在已註冊的 id 相同、且無 meta／TE／物品 NBT 時直接還原

目標方塊／物品／實體**未註冊**（模組沒裝）的對照會保留但不啟用，裝上後自動生效。資料永不刪除：還原後原始資料移到同一個存檔檔案的
`Restored` 清單（方塊），物品／實體寫入 `<world>/rtm_legacy/restored/items_entities.snbt`。

## 格式

```json
{
  "mappings": [
    {"from": "eki:tessera@7", "block": "eki:tessera_gray_fossil", "withItem": true},
    {"from": "eki:concrete_side_slab", "block": "eki:concrete_side_slab",
     "metaProperties": {"facing": ["north", "north", "north", "south", "west", "east"]}, "withItem": true},
    {"from": ["SignalControllerMod:ATSController", "signalcontrollermod:signalcontroller"],
     "block": "signalcontrollermod:signalcontroller", "nbt": "copy"},
    {"from": "somemod:machine@*", "source": "1.7.10", "when": {"tile": "SomeTile", "nbt": {"mode": "2"}},
     "block": "minecraft:barrel", "properties": {"facing": "up"},
     "nbt": [{"copy": "OldLock", "to": "Lock"}, {"move": "a.b", "to": "c"}, {"set": "CustomName", "value": "{\"text\":\"x\"}"},
             {"set": "Count", "snbt": "3b"}, {"remove": "junk"}],
     "hook": "somemod:fix_machine", "updateShape": true},
    {"from": "#165", "block": "minecraft:stone"},
    {"from": "oldmod:wand", "item": "newmod:wand", "nbt": "copy"},
    {"from": "OldMod.Cart", "entity": "newmod:cart", "nbt": [{"copy": "Fuel"}]}
  ]
}
```

| 欄位 | 說明 |
|---|---|
| `from` | 舊登錄名（照舊 id 表的大小寫），`@meta` 指定 meta、`@*` 或省略＝任何 meta；可用陣列；`modid:*` 整個模組；`#數字`＝沒有名稱的數字 id。精確 meta 優先於 `*` |
| `block` / `item` / `entity` | 1.20 目標（擇一） |
| `properties` | 固定方塊狀態屬性 |
| `metaProperties` | 依 meta 決定屬性：陣列（索引＝meta）或物件（`"8": "top", "*": "bottom"`） |
| `withItem` | 方塊對照同時套用到同名佔位物品：`true`＝目標方塊的物品，或指定物品 id；物品 NBT 規則用 `itemNbt` |
| `source` | 只套用到 `1.7.10` 或 `1.12.2` 的資料 |
| `when` | 條件：`tile`＝舊 TE id；`nbt`＝舊 TE／物品 tag／實體 NBT 的鍵值（字串比較，鍵可用 `a.b`） |
| `nbt` | `"copy"`＝整份複製；或規則陣列：`copy`/`move`（`to` 省略＝同路徑）、`set`（`value` JSON 或 `snbt`）、`remove`、`{"copyAll": true}` |
| `hook` | `LegacyMappings.registerHook(id, ctx -> ...)` 註冊的 Java 處理（可改 `ctx.state`/`ctx.nbt`/`ctx.stack`，回傳 false＝不還原）；hook 未註冊時不還原 |
| `updateShape` | 依鄰接方塊重算形狀（樓梯、欄杆），預設 true |

方塊 TE：有 `nbt` 時用轉換後的 NBT 載入新 BE（x/y/z 自動填）；沒有則為預設 BE。實體：以規則產生的 NBT 建立，位置／角度沿用佔位實體，UUID 重新產生。

## 何時套用

- 區塊載入（只看含佔位方塊的區塊，且先比對存檔的 palette）、容器／物品展示框／掉落物／生物裝備／玩家物品欄與終界箱、佔位實體載入。
- `/rtm legacy reload`、`/reload`、`autoRestoreSameName` 改為 true（設定畫面或改檔＋reload）：重新處理**已載入**的區塊與線上玩家；
  未載入的區塊在載入時處理，或用 `/rtm legacy restore` 立即處理。

## 指令（OP 等級 2）

- `/rtm legacy scan`：從佔位存檔統計剩餘佔位方塊（依模組／id／meta）與目前可還原者，完整清單寫到 `<world>/rtm_legacy/scan.tsv`；另列已載入區塊中的 RTM 佔位 BE／實體數。
- `/rtm legacy restore [modid]`：先把受影響的區域檔（`region/r.x.z.mca`）與佔位存檔備份到 `<world>/rtm_legacy/backup/<時間>/`，
  再逐 tick 載入有可還原佔位的區塊並還原。`modid` 只決定要載入哪些區塊；被載入的區塊照常套用所有已安裝的對照。
- `/rtm legacy reload`：重讀 `config/rtm.cfg` 與所有對照表。

## 內建 Java 還原：Chisels & Bits

裝了 Chisels & Bits for Fabric 1.20.4（1.4.157，`chiselsandbits`，含 scena）時，RTM 自動還原舊世界的 C&B 雕刻方塊
（1.12.2 `chiselsandbits:chiseled_*`、1.7.10 Retro `chiselsandbitsretro:chiseled_*`），不需要對照表：

- 方塊：解碼舊 TE 的位元資料（`X`／`v`），每個位元的舊方塊依世界 id 表與轉換器規則（原版 datafixer、RTM、內建模組對照、本頁的 json 對照）
  換成 1.20.4 狀態，寫成 `chiselsandbits:chiseled` ＋ C&B 1.20.4 的 BE 資料；C&B 載入後重算光線／碰撞並重存。全部同一狀態 → 普通方塊。
- 物品：雕刻方塊、位元（bit）、鑿子、木扳手、捲尺。
- 限制：1/16 位元（C&B 設定 `bit-size` 須為預設）；Retro 1/32～1/128 細位元取每格多數；1.20.4 沒有對應方塊的位元變成石頭（log 與
  轉換紀錄 stats 有記錄）；位元袋、印、位元鋸、位元槽維持佔位。
- 位元的舊方塊若是其他模組，先在本頁的 json 對照表加上該方塊的對照，位元也會用它（沒有對照時才變石頭）。
