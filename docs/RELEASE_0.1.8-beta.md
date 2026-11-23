# RealTrainMod:Reborn（RTM 1.20.1 Fabric／Forge 移植版）0.1.8-beta

以 1.12.2 AppleExtended 為主體、補上 KaizPatchX（1.7.10）行為的 RealTrainMod 移植版。
**這是 beta 版：用在正式伺服器前請先備份，舊世界請一律先複製再轉換。**
**伺服器與用戶端都要換成 0.1.8**（配方的網路格式改變，0.1.7 的用戶端連不上 0.1.8 的伺服器，反之亦然）。

## 0.1.8-beta 的變更

### 每一種物品都有自己的 id（物品扁平化）

- 以前同一個 id 靠「耐久值（Damage）」分成很多種的 14 個物品，現在每一種都有自己的 id。例如：
  鋼板 `rtm:material`（Damage 8）→ `rtm:steel_sheet`、電車 `rtm:item_train`（Damage 1）→ `rtm:train_electric`、
  ATC `rtm:installed_object`（Damage 10）→ `rtm:istl_atc`、軌道工作台 `rtm:train_workbench`（Damage 1）→ `rtm:rail_workbench`。
  完整對照見下方「新 id 對照表」。
- **舊物品會自動轉換**：世界裡的玩家背包、箱子、掉落物、貨車與貨櫃裡的物品、工作台、NPC 背包、創造模式快捷欄（hotbar）在讀取時直接換成新物品，
  數量與其他資料（選好的模型、DataMap 等）保留。1.12.2／1.7.10 的舊世界轉換也直接轉成新 id。
- 物品名稱、圖示、創造模式分頁的順序都和以前相同。
- 舊 id（例如 `rtm:material`、`rtm:installed_object`）仍然存在但不顯示在創造模式與 JEI／REI：萬一有舊物品沒被轉到，放進玩家背包時會自動換成新物品。
  用指令給舊物品（`/give @s rtm:installed_object{Damage:10}`）也一樣會在背包裡變成 `rtm:istl_atc`；新指令請直接用新 id，例如 `/give @s rtm:steel_sheet 16`。
- 舊 Damage 沒有對應功能的物品（例如 1.12 也做不了任何事的 `rtm:material` Damage 5）會變成「舊版 RTM 物品」佔位物品（`rtm:legacy_placeholder`），原始資料保留在物品裡。
- 鏡子的名稱現在正確翻譯（以前顯示翻譯鍵）。

### 配方

- **RTM 工作台的配方改為 8 個鋼錠圍住 1 個工作台**。1.12.2 與 1.7.10 的配方原意如此，但鋼錠的代號打錯，結果只要一個工作台就能合成；這版照原意修正。
- **新物品 `rtm:ammo_handgun_9mm`（9mm 彈藥）可以合成了**：1.12 的 9mm 彈藥配方被另一個配方（`ammo_4`，火箭彈）蓋掉，1.12 與之前的移植版都做不出來。
- 其他配方的內容不變。
- **配方改成資料包 JSON**：全部 103 個 RTM 配方在 `data/rtm/recipes/<id>.json`（RTM 工作台 5x5 的 `rtm:shaped55`、補彈的 `rtm:repair`）。
  - 伺服器或整合包可以用資料包放同 id 的檔案**覆蓋**配方；要**停用**某個配方，放一個同 id、但用載入條件讓它不載入的檔案（Fabric 的 `fabric:load_conditions`、Forge 的 `forge:conditions`）。
  - RTM 工作台的配方清單頁會列出世界目前的配方（含資料包改過或新增的 `rtm:shaped55` 配方）。
  - 格式說明見 `docs/ItemFlattening.md` 第 12 節。和原版 `crafting_shaped` 一樣，`pattern` 裡沒定義的字元、`key` 裡沒用到的鍵都會被當成錯誤。

### 追加包

- **追加包腳本照常運作**：腳本拿到的物品仍是舊的物品物件，`getItemDamage()` 仍回傳舊的 Damage，所以比對 `RTMItem.installedObject`、讀取種類的 1.12／1.7.10 腳本不用修改。

### 新 id 對照表

| 舊 id | Damage → 新 id |
|---|---|
| `rtm:installed_object` | 0 `istl_fluorescent`、1 `istl_plant_ornament`、3 `istl_insulator`、4 `istl_pipe`、5 `istl_crossing`、6 `istl_rrs`、7 `istl_signal`、8 `istl_connector_in`、9 `istl_connector_out`、10 `istl_atc`、11 `istl_train_detector`、12 `istl_turnstile`、13 `istl_bumping_post`、14 `istl_linepole`、16 `istl_point`、17 `istl_signboard`、18 `istl_ticket_vendor`、19 `istl_light_block`、20 `istl_flag`、21 `istl_scaffold_stairs`、22 `istl_scaffold`、23 `istl_speaker`、24 `istl_mechanism` |
| `rtm:item_train` | 0 `train_diesel`、1 `train_electric`、2 `train_freight`、3 `train_tanker`、127 `train_test` |
| `rtm:item_vehicle` | 0 `vehicle_car`、1 `vehicle_ship`、2 `vehicle_plane`、3 `vehicle_trolley`、4 `vehicle_lift` |
| `rtm:item_cargo` | 0 `cargo_container`、1 `cargo_artillery`、2 `cargo_tie` |
| `rtm:item_motorman` | 0 `motorman`、1 `npc` |
| `rtm:material` | 0 `shaft`、1 `wheel`、2 `diesel_engine`、3 `motor`、4 `small_gunpowder`、8 `steel_sheet` |
| `rtm:money` | 0 `money_1`、1 `money_5`、2 `money_10`、3 `money_50`、4 `money_100`、5 `money_500`、6 `money_1000`、7 `money_5000`、8 `money_10000` |
| `rtm:item_mirror` | 0 `mirror_pane`、21 `mirror_cube_a6`、23 `mirror_cube_a20`、25 `mirror_cube_a33`、27 `mirror_cube_a46`、29 `mirror_cube_a60`、31 `mirror_cube_a73`、33 `mirror_cube_a86`、35 `mirror_cube_a100` |
| `rtm:bullet` | 彈藥 `ammo_*`、彈頭 `bullet_*`、彈殼 `case_*`，`*` = `cannon_40cm`（0–2）、`handgun_9mm`（4–6）、`rifle_5_56mm`（8–10）、`rifle_7_62mm`（12–14）、`rifle_12_7mm`（16–18）、`cannon_atomic`（20–22）、`rocket`（24–26） |
| `rtm:train_workbench` | 0 不變、1 `rail_workbench` |
| `rtm:signal_converter` | 0 不變、1 `signal_converter_rs_out`、2 `signal_converter_increment`、3 `signal_converter_decrement`、4 `signal_converter_wireless` |
| `rtm:moving_machine` | 0 不變、1 `vehicle_generator` |
| `rtm:marker`／`rtm:marker_switch` | 0 不變、4 `marker_diagonal`／`marker_switch_diagonal`、8 `marker_merged`／`marker_switch_merged` |

新 id 都在 `rtm:` 底下。表裡沒有的 Damage：列車→柴油車、車輛→汽車、貨物→貨櫃、司機→NPC、方塊物品→Damage 0 的那一種（標記依 1.12 的放置規則），
其餘變成佔位物品（同 1.12 實際的效果）。

## 給附加模組作者

- `ItemUtil.create(家族物品, 數量, meta)` 照舊可用：例如 `ItemUtil.create(RTMItem.itemtrain, 1, 1)` 回傳 `rtm:train_electric` 的物品（不帶 Damage）。
  `ItemUtil.getMetadata(stack)` 對新物品回傳舊的 meta，所以依 meta 分支的程式不用改；`ItemUtil.setMetadata` 對新物品不做事（種類就是物品本身）。
- `RTMItem`／`RTMBlock` 的欄位型別不變，值是家族中 meta 最小的那一種（`RTMItem.itemtrain` = `rtm:train_diesel`、`RTMItem.installedObject` = `rtm:istl_fluorescent`），
  類別也相同，`(ItemTrain) RTMItem.itemtrain` 之類的轉型照常有效。
- **身分比對要改**：`stack.getItem() == RTMItem.installedObject`、`stack.is(RTMItem.itemtrain)` 現在只對那一種成立。要表達 1.12 的「任何 meta」請改用
  `tw.com.c_trec.rtmr.item.flattening.ItemFlattening.isFamily(stack, RTMItem.installedObject)` 或 `ItemFlattening.sameFamily(itemA, itemB)`。
- 物品的 Damage 不再代表種類：不要用 `getDamageValue()` 判斷種類（耐久物品如彈匣、鋼鋸照舊用 Damage）。
- `RecipeManager.addRecipe`（以及 `addRecipeToManager`、`addToVanilla`）的 API 保留，附加模組可以照舊用程式註冊 RTM 配方；RTM 自己的配方改成資料包 JSON。
  附加模組也可以改用 JSON：`rtm:shaped55`（`pattern` 1–5 列、`key`、`result`，材料可寫 `{"item": id, "damage": n}`）、`rtm:repair`。
