# 物品扁平化（Item Flattening）與配方資料化：調查與計畫

> 狀態：**調查／計畫，尚未改任何程式碼**（基準 commit `6365c6bf`，master）。
> 目標（使用者已決定）：
> 1. 物品改用現代方式註冊：**一種物品一個 id**，不再用 1.12 的 metadata 分種類（現在移植版把 1.12 meta 放在 1.20 的 `tag.Damage`，見 `ItemUtil.create / getMetadata`、`ItemWithModel` 註解）。
> 2. 既有世界（含 1.12.2 轉換來的世界）裡的舊物品**載入時自動換成新 id**；1.12.2 世界轉換器直接輸出新 id。
> 3. RTM 的配方從程式碼（`RTMRecipe.java`，89 個 `RecipeManager.addRecipe` 呼叫）改成資料包 JSON `data/rtm/recipes/*.json`，讓其他模組／資料包能用同 id 取代或停用。

最後面「待使用者決定的問題」一節列出需要你回答的事項。

---

## 1. 盤點：種類取決於 meta（Damage）的物品

### 1.1 總覽

| 舊 id | 類別 | meta 意義 | 種類數 | 創造模式分頁 | 判定 |
|---|---|---|---|---|---|
| `rtm:installed_object` | `ItemInstalledObject` (ItemWithModel) | `IstlObjType.id` | 23 | RAILWAY（`getSubItems` 跳過 NONE） | **種類** |
| `rtm:item_train` | `ItemTrain` | 0 DC / 1 EC / 2 CC / 3 TC / 127 Test | 5 | RAILWAY | **種類** |
| `rtm:item_vehicle` | `ItemVehicle` | `VehicleType.id` 0–4 | 5 | RAILWAY | **種類** |
| `rtm:item_cargo` | `ItemCargo` | 0 貨櫃 / 1 砲台 / 2 Tie（無模型） | 3 | RAILWAY | **種類** |
| `rtm:item_motorman` | `ItemNPC` | 0 司機 / 1 NPC | 2 | RAILWAY | **種類** |
| `rtm:material` | `ItemMultiIcon(MaterialType)` | 0,1,2,3,4,8 | 6 | RAILWAY | **種類** |
| `rtm:money` | `ItemMultiIcon(MoneyType)` | 0–8（面額） | 9 | TOOLS | **種類** |
| `rtm:item_mirror` | `ItemMirror(MirrorType)` | 0, 21,23,…,35 | 9 | 無（tab = null） | **種類** |
| `rtm:bullet` | `ItemAmmunition` | `type*4 + {0 彈藥,1 彈頭,2 彈殼}` | 7×3 = 21（創造模式 18，跳過 rifle_5_56mm） | TOOLS | **種類** |
| `rtm:train_workbench`（方塊物品） | `ItemBlockCustom` | 0 RTM 工作台 / 1 鐵軌工作台 | 2 | RAILWAY（`getSubBlocks`） | **種類** |
| `rtm:signal_converter`（方塊物品） | `ItemBlockCustom` | `SignalConverterType` 0–4 | 5 | RAILWAY | **種類** |
| `rtm:moving_machine`（方塊物品） | `ItemBlockCustom` | 0 移動機械 / 1 車輛產生器 | 2 | RAILWAY | **種類** |
| `rtm:marker`（方塊物品） | `ItemBlockMarker`(`ItemColoredBlock`) | 0 一般 / 4 斜向 / 8 fixRTM 合併（`mergeMarker` 時只列 8） | 3 | RAILWAY | **種類** |
| `rtm:marker_switch`（方塊物品） | 同上 | 同上 | 3 | RAILWAY | **種類** |

**合計：14 個舊 id → 98 個新種類 id**（installed_object 23 + item_train 5 + item_vehicle 5 + item_cargo 3 + item_motorman 2 + material 6 + money 9 + item_mirror 9 + bullet 21 + train_workbench 2 + signal_converter 5 + moving_machine 2 + marker 3 + marker_switch 3）。

> 目前（2026-11-28 起）：鏡子功能連同 `rtm:item_mirror` 的 9 個種類已移除，程式的表是 **13 個舊 id（非方塊 8、方塊 5）→ 89 個種類**（`ItemFlattening` 的 `family(...)` 共 13 筆）。本文件以下的 14／98／9 是當時的數字。
這 14 個舊 id 正好就是 `assets/rtm/models/item/*.json` 裡有 `rtm:meta` overrides 的 14 個檔案（`installed_object.json` 23 個 override、`bullet.json` 18、`money.json` 9 …），可以拿來自動產生新物品模型。

### 1.2 各物品明細

**`rtm:installed_object`**（`ItemInstalledObject.IstlObjType`）：0 FLUORESCENT、1 PLANT、3 INSULATOR、4 PIPE、5 CROSSING、6 RAILLOAD_SIGN、7 SIGNAL、8 CONNECTOR_IN、9 CONNECTOR_OUT、10 ATC、11 TRAIN_DETECTOR、12 TURNSTILE、13 BUMPING_POST、14 LINEPOLE、16 POINT、17 SIGNBOARD、18 TICKET_VENDOR、19 LIGHT、20 FLAG、21 STAIR、22 SCAFFOLD、23 SPEAKER、24 MECHANISM。
未定義：2（lang「Broken Fluorescent」）、15（空）→ `getType` 回傳 NONE（放置時什麼都不做）。
建立位置：`getSubItems`、各方塊 `getItem(meta)`／pick block（`BlockFluorescent, BlockLight, BlockLinePole, BlockPipe, BlockSignBoard, BlockTurnstile, BlockSignal, BlockInsulator(3), BlockConnector, BlockSpeaker, BlockCrossingGate, BlockTicketVendor`）、實體掉落（`EntityATC, EntityBumpingPost, EntityTrainDetector`）、`RTMRecipe`、`HighlightItemChecker`（讀 meta）、`RTMTooltip` Usage（item+meta）、多個 self test。

**`rtm:item_train`**：`ItemTrain.getModelType` 0→TRAIN_DC、1→EC、2→CC、3→TC、127→TRAIN_TEST、其他→DC。建立：`getSubItems`、`ItemTrain.getItem(ResourceType)`、`EntityTrainBase:773`（拆車時依 subType 掉落）、`RenderBench`、self tests、RealityCatenary／MTR_Compat 測試。

**`rtm:item_vehicle`**：0 CAR、1 SHIP、2 PLANE、3 TROLLEY、4 LIFT，其他→CAR。建立：`getSubItems`、`EntityLift/Plane/Ship/Trolley/Car` 掉落、port 配方。

**`rtm:item_cargo`**：0 CONTAINER、1 FIREARM（砲台）、2 null（Tie，沒有模型），其他→CONTAINER。`EntityArtillery:425` 掉 meta 1；`EntityContainer:135`、`EntityFreightCar:135` 讀 meta。

**`rtm:item_motorman`**：0 `EntityMotorman`、1 `EntityNPC`（只有 1 有模型）。`EntityTrainBase:793` 用 `getItem()==itemMotorman`。

**`rtm:material`**（`RTMItem.MaterialType`）：0 SHAFT、1 WHEEL、2 DE（柴油引擎）、3 MOTOR、4 POWDER（小火藥）、8 STEEL_SHEET。lang 另有 5 Wire、6 Overhead Wiring、7/9 空（無 enum，舊版殘留）。大量用於配方。

**`rtm:money`**（`MoneyType`）：0 Y1 … 8 Y10000。`GuiSalesperson` 用 item+meta 比對、`MoneyType.getPrice(meta)` 算錢、`ItemUtil.create(money, count, id)` 找零。

**`rtm:item_mirror`**（`MirrorType`）：0 PANE、21 CUBE_A6、23 A20、25 A33、27 A46、29 A60、31 A73、33 A86、35 A100。不在創造模式（tab null，1.12 相同）。

**`rtm:bullet`**（`BulletType` × 部位）：類型 0 cannon_40cm、1 handgun_9mm、2 rifle_5_56mm、3 rifle_7_62mm、4 rifle_12_7mm、5 cannon_Atomic、6 rocket；部位 +0 彈藥、+1 彈頭、+2 彈殼（+3 未使用）。`ItemGun:165` 掉彈殼、`EntityArtillery` 讀 meta、`RepairRecipe` 補彈用 meta 4/12/16。

**方塊物品**（方塊本身的 1.12 meta 已經是 blockstate `meta` 屬性，見 `BlockContainerCustomWithMeta.META`，**方塊不需改**）：
- `train_workbench`：`ItemUtil.getPlacementMetadata` → 放置 meta；`getItem(meta)` 掉落／pick。
- `signal_converter`：同上，0 RSIn、1 RSOut、2 Increment、3 Decrement、4 Wireless。
- `moving_machine`：0 移動機械、1 車輛產生器（lang `tile.rtm:moving_machine.1.name`）。
- `marker`／`marker_switch`：`setPlacedBy` 用 meta：8（`fixRTM BlockMarker.MERGED_DAMAGE`）= 合併標記，否則 `meta>=4` 斜向；`getItem(damage & 4)`（或 mergeMarker 時 8）。meta 1–3／5–7 只可能來自 `/give`，換算時歸到 0／4。
- `effect`：只有 meta 0，不是種類，不動。

### 1.3 Damage 是「耐久／計數」的物品（**保持 Damage，不扁平化**）

| id | Damage 意義 |
|---|---|
| `rtm:handgun` … `rtm:razer_gun`（7 種槍） | 已用彈數（`getMaxDamage`，真正的耐久條） |
| `rtm:magazine_*`（6 種） | 已用彈數；配方產出空彈匣 = `maxSize`；`RepairRecipe` 每次 -1 |
| `rtm:ticket` / `rtm:ticketbook` | 剩餘次數（`consumeTicket`），創造模式 1 / 11 |
| `rtm:ic_card` | 0（未使用；保持原狀） |
| `rtm:bucket_liquid` | 已用量（`MAX_COUNT - amount - 1`），液體種類在 NBT `type` |

其他：`rtm:item_large_rail` 種類在 NBT `State`；1.12 配方產出 meta 5 是殘留值（工作台會換掉輸出），不是種類。`rtm:bogie` meta 只出現在翻譯鍵，恆為 0。`scaffold / scaffold_stairs / framework` 的 `getItem(damage)` 實際都是 0。MCTE 物品沒有 meta 種類（`mcte:*` 的 meta 都是方塊 meta）。

---

## 2. 新 id 提案

原則：全小寫、`種類名` 為主；**有方塊的方塊物品，meta 0 保留原 id**（`Block.asItem()` 仍指向它）；非方塊的家族舊 id（`material`、`installed_object` …）**不再當物品使用**（見 Q2）。翻譯鍵沿用 1.12 的 `item.rtm:<舊名>.<meta>.name`（註冊時 unlocalizedName 設成 `rtm:installed_object.7` 之類），內建 `.lang` 與模型包 lang **不用改**。

### 2.1 `rtm:installed_object` → 23 個

建議方案 A：**有一對一方塊的種類直接用方塊 id**（取代目前那些不在創造模式、放下去沒有模型的隱藏方塊物品；pick block / 掉落本來就給 installed_object，等於讓 `Block.asItem()` 也一致）。

| meta | 新 id（方案 A） | 備註 |
|---|---|---|
| 0 | `rtm:fluorescent` | 方塊 id 相同 |
| 1 | `rtm:plant_ornament` | 方塊 id 相同 |
| 3 | `rtm:insulator` | 方塊 |
| 4 | `rtm:pipe` | 方塊 |
| 5 | `rtm:crossing` | 方塊 |
| 6 | `rtm:rrs` | 方塊（railroad sign） |
| 7 | `rtm:signal` | 方塊 |
| 8 | `rtm:connector_in` | 方塊 `rtm:connector` 共用，新 id |
| 9 | `rtm:connector_out` | 同上 |
| 10 | `rtm:atc` | 實體，無方塊 |
| 11 | `rtm:train_detector` | 實體 |
| 12 | `rtm:turnstile` | 方塊 |
| 13 | `rtm:bumping_post` | 實體 |
| 14 | `rtm:linepole` | 方塊 |
| 16 | `rtm:point` | 方塊 |
| 17 | `rtm:signboard` | 方塊 |
| 18 | `rtm:ticket_vendor` | 方塊 |
| 19 | `rtm:light_block` | 方塊 id（不好看，可改 `rtm:light`，見 Q1） |
| 20 | `rtm:flag` | 方塊 |
| 21 | `rtm:scaffold_stairs` | 方塊（目前方塊有自己的 BlockItem，見 Q1） |
| 22 | `rtm:scaffold` | 同上 |
| 23 | `rtm:speaker` | 方塊 |
| 24 | `rtm:mechanism` | 方塊 |

方案 B：全部另取不撞名的 id（例：`rtm:istl_signal` 或 `rtm:signal_item`），方塊物品維持現狀。

### 2.2 其他家族

| 舊 id:meta | 新 id |
|---|---|
| `item_train`:0/1/2/3/127 | `rtm:train_diesel` / `train_electric` / `train_freight` / `train_tanker` / `train_test` |
| `item_vehicle`:0–4 | `rtm:vehicle_car` / `vehicle_ship` / `vehicle_plane` / `vehicle_trolley` / `vehicle_lift` |
| `item_cargo`:0/1/2 | `rtm:cargo_container` / `cargo_artillery` / `cargo_tie` |
| `item_motorman`:0/1 | `rtm:motorman` / `rtm:npc` |
| `material`:0/1/2/3/4/8 | `rtm:shaft` / `wheel` / `diesel_engine` / `motor` / `small_gunpowder` / `steel_sheet` |
| `money`:0–8 | `rtm:money_1` / `money_5` / `money_10` / `money_50` / `money_100` / `money_500` / `money_1000` / `money_5000` / `money_10000` |
| `item_mirror`:0/21…35 | `rtm:mirror_pane` / `mirror_cube_a6` / `_a20` / `_a33` / `_a46` / `_a60` / `_a73` / `_a86` / `_a100`（`rtm:mirror` 已是方塊 id） |
| `bullet`:t*4+p | `rtm:ammo_<type>` / `rtm:bullet_<type>` / `rtm:case_<type>`，type = `cannon_40cm, handgun_9mm, rifle_5_56mm, rifle_7_62mm, rifle_12_7mm, cannon_atomic, rocket`（例：`rtm:ammo_handgun_9mm`） |
| `train_workbench`:0/1 | **`rtm:train_workbench`（保留）** / `rtm:rail_workbench` |
| `signal_converter`:0–4 | **`rtm:signal_converter`（保留，RS→訊號）** / `signal_converter_rs_out` / `_increment` / `_decrement` / `_wireless` |
| `moving_machine`:0/1 | **`rtm:moving_machine`（保留）** / `rtm:vehicle_generator` |
| `marker`:0/4/8 | **`rtm:marker`（保留）** / `marker_diagonal` / `marker_merged` |
| `marker_switch`:0/4/8 | **`rtm:marker_switch`（保留）** / `marker_switch_diagonal` / `marker_switch_merged` |

保留 id 的只有上面 5 個方塊物品（meta 0 種類）。

### 2.3 程式結構

- 每個家族類別改成「每個實例一個種類」：`new ItemInstalledObject(IstlObjType.SIGNAL)`、`new ItemTrain(TrainKind.EC)`、`new ItemAmmunition(BulletType, Part)` …；`getModelType` 改讀實例欄位。
- 新介面 `tw.com.c_trec.rtmr.item.flattening.IFlattenedItem { Item family(); int legacyMeta(); }` 與表 `ItemFlattening`（舊 id + meta ↔ 新 Item，雙向），放在 `tw.com.c_trec.rtmr.*`。
- **過渡用相容層**（讓 190 個 `ItemUtil.create(家族, n, meta)` 呼叫、71 個檔案不必一次改完）：
  - `ItemUtil.create(item, count, meta)`：若 `item` 是家族代表 → 回傳該 meta 的種類物品（無 Damage）；否則照舊（SignalControllerMod 的 `itemPosSettingTool` 等其他模組 meta 物品不受影響）。
  - `ItemUtil.getMetadata(stack)`：若物品是 `IFlattenedItem` → 回傳 `legacyMeta()`；否則 Damage。現有 `switch (getMetadata)` 邏輯、`Usage`、`GuiSalesperson`、腳本 `func_77960_j` 都照常。
  - `RTMItem.installedObject` 等欄位保留，指向家族「代表」（meta 0／最小 meta 的種類）。
  - 必須逐一改的是**身分比較**：`getItem() == RTMItem.installedObject` 類共 21 處（`BlockMechanism:48`、`EntityTrainBase:793`、`EntityArtillery:256`、`GuiSalesperson:469`、`ProtectionManager:81`、測試若干）→ 改成 `ItemFlattening.isFamily(stack, RTMItem.installedObject)`。
- 方塊物品：第二個以後的種類用 `BlockItem` 子類但**不寫入 `Item.BY_BLOCK`**（覆寫 `registerBlocks`），放置時給固定 placement meta；`BlockContainerCustomWithMeta.getItem(meta)` 經 `ItemUtil.create` 自然得到正確物品。
- 創造模式順序：`NGTRegHandler.getTabContents` 依註冊順序 → 在原位置依舊 meta 順序註冊，分頁順序不變；`getSubItems` 的 meta 迴圈刪除。`mergeMarker` 的條件顯示保留在 `ItemBlockMarker` 端。
- 模型：14 個 overrides JSON 換成 98 個 `models/item/<新id>.json`（parent = 原 override 的目標，例如 `rtm:item/istl_obj_7`），用小工具從舊 overrides 產生；`RTMItem.initClient` 的 `rtm:meta` 屬性留給計數類（目前沒有 overrides 用它，可移除）。
- JEI/REI：`RTMRecipeViews.forEachMetaItem` 目前對所有不可損耗的 rtm 物品註冊「依 Damage 分子類」；扁平化後只需留給 ticket/ticketbook/bucket（或拿掉）。
- `ItemWithModel.getModelState` 的「tag 只有 Damage 視為無 tag」特例可刪（新物品沒有 Damage）。

---

## 3. 轉換設計（舊 id + Damage → 新 id）

### 3.1 物品進入遊戲的路徑

| 路徑 | 載入方式 |
|---|---|
| 玩家背包／終界箱、容器方塊（`ContainerHelper.loadAllItems`）、掉落物實體、展示框、盔甲座、村民交易、結構 .nbt、創造模式快捷列 `hotbar.nbt` | `ItemStack.of(CompoundTag)` |
| RTM：`TileEntityTrainWorkBench`、`InventoryNPC`、`EntityMotorman`、`MenuEntry` | `ItemStack.of` |
| RTM：`EntityFreightCar`（cargoSlots）、`EntityContainer`、`EntityCargo`（ContainerItem）、`ItemCargo` 內的巢狀 `Items` | **`ItemUtil.readFromNBT`**（RTM 自己的格式：int Count、stack 層級 short Damage、字串 id） |
| `ItemWithModel` 的 `State` NBT | 不含物品 id（模型名稱、DataMap），不受影響；`ResourceStateWithBlock` 存的是方塊＋meta，也不受影響 |
| 網路（`FriendlyByteBuf.readItem`） | 數字 id，伺服器送出的一定是已轉好的 stack，**不需處理** |
| `ItemStack.CODEC`（1.20.1 少數地方：部分模組資料、顯示實體） | 先用 registry codec 解析 id，舊 id 若已不註冊會失敗 → 見 Q2 |

### 3.2 建議的掛點（不用 DataFixer）

1. **Mixin `ItemStack.of(CompoundTag)` HEAD**（`@ModifyVariable(argsOnly)`）：
   `id` 在舊 id 表（14 筆 HashMap）裡才動作 → 依 `tag.Damage` 查表 → 回傳**複本**：`id` 換新、移除 `tag.Damage`（tag 變空就移除 `tag`）、`Count` 與其餘 NBT（`State`、`MarkerHeight`、`display`、附魔…）原樣保留。其他 id 只多一次字串查表，成本可忽略。
   - `of()` 是 1.20.1 唯一呼叫私有建構子 `ItemStack(CompoundTag)` 的入口，Fabric／Forge 共用。
   - **Forge 注意**：上一個 commit（6365c6bf）就是 mixin 目標缺 SRG 對應造成正式環境崩潰；`of` 的 SRG 名稱（`m_41712_`）要進 refmap，並在 Forge 正式 jar 上驗證。
2. **`ItemUtil.readFromNBT`** 內呼叫同一個 `ItemFlattening.convert(id, damage, tag)`（這條路不經過 `ItemStack.of`）。
3. **保險**：保留下來的 5 個方塊物品 id，若帶非 0 Damage（例如繞過掛點的路徑），在 `inventoryTick` 換成正確種類。
4. 世界資料會在區塊／玩家下次存檔時被改寫成新 id；沒載入過的區塊永遠保持舊 id，所以**掛點永久保留**（成本極低），不需要 DataVersion／DataFixer schema。

### 3.3 邊界情況

- **數量**：原樣保留；新種類的最大堆疊與家族相同（money 64、installed_object 64 …），不會超量。
- **NBT**：除 `Damage` 外全部保留。計數類物品（ticket、彈匣、槍、桶）不在表內，Damage 不動。
- **未知 meta**（`installed_object` 2/15、`material` 5/6/7/9、`bullet` t*4+3、`item_train` 4–126/128+、`item_vehicle` >4、`item_cargo` >2）：建議「現在程式行為等同哪一種就換成哪一種」（train→`train_diesel`、vehicle→`vehicle_car`、cargo→`cargo_container`；marker 1–3→`marker`、5–7→`marker_diagonal`），**現在什麼都做不了的**（installed_object 2/15、material 未知、bullet +3）換成既有的 `rtm:legacy_placeholder`（`tag.Legacy = {Name, Meta, Source, Tag}`，`LegacyPlaceholders` 已支援顯示與之後還原）。見 Q4。
- **統計**：`stats/*.json` 的 `minecraft:used/crafted … rtm:installed_object` 以 item 為鍵、本來就不分 meta，舊 id 不註冊時原版會丟棄並記 log（見 Q10）。
- **指令**：`/give @p rtm:material{Damage:8}` 之類會失效（改用 `/give @p rtm:steel_sheet`）；指令方塊內文字不改寫。
- **Registry 缺項提示**：Forge 1.20.1 載入含已移除 id 的世界時可能出現缺項警告／`MissingMappingsEvent`，需實測；Fabric 只記 log。若 Q2 選「保留隱藏舊 id」則無此問題。
- **伺服器／客戶端**：新物品都要註冊，兩端版本必須一致（本來就是 registry sync 的要求）。轉換只在載入 NBT 時發生（伺服器端，加上客戶端的 `hotbar.nbt`），網路上看不到舊 id。

---

## 4. 1.12.2（與 1.7.10）世界轉換器

位置：`tw/com/c_trec/rtmr/compat/world/convert/`（`LegacyConverter`、`LegacyNbt`、`LegacyRestore`、`LegacyIds` …，共約 8000 行）。

所有 RTM 物品都經過**單一入口** `LegacyNbt.rtmItem(legacyName, damage, tag, w)`，回傳 `RtmItem(id, meta, tag)`；呼叫者：
- `LegacyNbt.preFixStack`（原版容器／實體／玩家背包，原版 fixer 之前；meta 寫進 `tag.Damage`）
- `LegacyNbt.modernStack`（RTM 自己資料裡的 stack，含 `itemUtil` 格式 `Count` int + `Damage` short；巢狀 `Items`）
- `LegacyRestore`（佔位物品還原，478–488 行）

要改的地方：
1. `rtmItem` 最後一步：`(target, meta)` 交給 `ItemFlattening.lookup` → `RtmItem(新id, 0 或計數 Damage, tag)`。1.7.10 分支（`K_ITEM_TO_INSTALLED` → installed_object meta、marker 0→8、`signal_converter`／`train_workbench` 保留 meta）自然得到新 id；未知 meta 依 3.3 的規則（placeholder 由 `rtmItem` 回傳 null 即可，既有機制）。
2. `preFixStack`／`modernStack` 結構不變（`it.meta()` 對扁平化物品變成 0，不再寫 `Damage`）。
3. 測試：`WorldConversionSelfTest`、`WorldConversionFullTest`、`LegacyRestoreSelfTest` 的預期 id 更新；新增「1.12 `rtm:material:8` → `rtm:steel_sheet`」「1.7.10 `itemSignal` → `rtm:signal`」等案例。
4. 對照表（`ItemFlattening`）建議做成 Java 靜態表（由各 enum 產生），讓執行期掛點與轉換器共用；不放資料包，因為 `hotbar.nbt` 等在資料包載入前就會讀。可另外輸出一份 JSON 給文件／測試對照。

---

## 5. 配方遷移計畫

### 5.1 現況

- `RTMRecipe.init()`：89 個 `addRecipe` 呼叫（含迴圈）→ **96 個 `rtm:shaped55` 配方 id + 6 個 `rtm:repair`** = 102 個 id（鏡子迴圈 8 個；彈藥迴圈 5 次但兩次用同名 `ammo_4`，見 Q8）。
- `RecipeManagerMixin` 在每次資料包載入結尾呼叫 `RecipeManager.addToVanilla`：同 id 的資料包配方優先 → 目前只能「取代」，不能乾淨地「停用」。
- 序列化器 `rtm:shaped55`、`rtm:repair` 已註冊，但 `fromJson` 丟 `codeOnly`。
- 已有 JSON：`data/rtm/recipes/coke.json`（熔爐）、`guide_book.json`（Patchouli）；標籤 `#rtm:steel_ingots`、`#rtm:coke`、`#rtm:smeltable_iron`。

### 5.2 JSON 格式

**保留 `rtm:shaped55` 給全部 96 個**（建議，見 Q7）：它的比對規則（5×5 內任意位移＋左右鏡像、空格必須為空、不在配方書）與 1.12 一致；原版 `crafting_shaped` 最大 3×3、會 shrink 圖樣、會進配方書，行為不同。

```json
{
  "type": "rtm:shaped55",
  "pattern": ["SSSSS", "SWWWS", "SRIRS", "SWWWS", "SSSSS"],
  "key": {
    "S": {"item": "rtm:steel_sheet"},
    "W": {"item": "rtm:item_wire"},
    "R": {"item": "minecraft:redstone"},
    "I": {"item": "rtm:shaft"}
  },
  "result": {"item": "rtm:signal_converter"}
}
```

- 圖樣**不修剪**（`"   ", " C ", "   "` 與修剪後的 `"C"` 在 5×5 裡可放的位置不同）；新的 `fromJson` 照原寬高建 `ShapedRecipes55`，未定義字元＝空格（重現 1.12 行為）。
- `key` 值用原版 `Ingredient.fromJson`（物品、標籤、陣列）：
  - 鋼錠：`[{"item":"rtm:ingot_steel"},{"tag":"rtm:steel_ingots"}]`（物品放前面＝顯示順序同 `LegacyIngredient.of(tag, stack)`）。
  - `STONE_ANY`／`DIRT_ANY`／`SANDSTONE_ORE`／`GLASS_ORE`／`GLASS_PANE_ORE`：**明確的物品陣列**（`#minecraft:dirt` 等標籤成員比 1.12 多，不等價）；`PLANKS_ORE` = `{"tag":"minecraft:planks"}`。
  - 染料：`[{"item":"minecraft:ink_sac"},{"item":"minecraft:black_dye"}]`、`[lapis_lazuli, blue_dye]`。
  - `Block` 參數（1.12 meta 32767）＝該方塊物品。
- `result`：`{"item", "count", "nbt"?}`；1.20.1 原版不讀 `nbt`，由我們的序列化器讀。扁平化後**只剩計數類需要 nbt**：彈匣 6 個（`{"Damage": maxSize}`＝空彈匣）、`ticket`（`{"Damage":1}`，×9）。`item_large_rail` 的 meta 5 可省（Q8）。
- **扁平化後 `LegacyIngredient` 的 item+meta 規則就不需要了**：所有格子都是原版 `Ingredient`（只比物品，不比 NBT；舊規則也不比 NBT）。`ShapedRecipes55` 內部可改用 `Ingredient`，網路格式改寫 `Ingredient.toNetwork`。
- `rtm:repair`：
  ```json
  {"type": "rtm:repair", "tool": "rtm:magazine_handgun", "material": {"item": "rtm:ammo_handgun_9mm"}}
  ```
  `material` 讀成 `Ingredient`（現在是 item+meta 比對，扁平化後等價）。
- 停用：資料包放同路徑檔案並用 `fabric:load_conditions` / Forge `conditions` 讓它不載入，或覆蓋成其他配方；`addToVanilla` 與 `RecipeManagerMixin` 可移除（見 Q9）。

### 5.3 怎麼「精確」匯出

**建議：一次性匯出器 + 等價檢查，不手寫。**
1. 先完成扁平化（第 6 步前），`RTMRecipe` 透過相容層已經產出新 id 的 stack。
2. 加 dev 旗標（例：`-PrtmRecipeExport`，比照現有 `-PrtmRecipeviewtest` self test 機制）在測試環境啟動時走訪 `RecipeManager.INSTANCE.getRegisteredRecipes()`，把每個 `ShapedRecipes55`／`RepairRecipe` 寫成 `common/src/main/resources/data/rtm/recipes/<id>.json`（`LegacyIngredient` → `of(stack)` = item、`anyOf` = 陣列、`of(tag)` = tag、`of(tag, stack)` = [item, tag]）。輸出排序固定、可 diff。
3. **等價 self test**（同一次執行、刪程式碼前）：把 JSON 經新的 `fromJson` 解析，和記憶體中的程式碼配方逐 id 比較：寬高、每格可接受物品集合（`getMatchingStacks` 展開 vs `Ingredient.getItems`）、輸出物品／數量／NBT、配方 id 集合（102 個，`ammo_4` 只有一個）。
4. 比對通過後刪除 `RTMRecipe` 的 addRecipe 內容（保留 `registerSerializers`）、移除 mixin（或依 Q9 保留給外部 API）。
5. 現有 `RecipeViewSelfTest` 再跑一次：它已從**伺服器／客戶端的原版 RecipeManager** 收集（`RTMRecipeViews.collect`），所以 JSON 配方會自動被看到；它驗證：
   - 每個 RTM 配方在 5×5 工作台都匹配到自己（`craftAll`，「every RTM recipe (N) is the match…」），3×3 可放的也在工作檯／合成台匹配；
   - 彈匣製作與補彈分開 id、`rail` 只在鐵軌工作台、`connector_in` 接受青金石與藍染料、`iron_pillor` 不給 3×3、8 個 port 配方存在；
   - JEI/REI 註冊數、查詢、點擊區、配方轉移（樣本 = 3 根 shaft）。
   需要更新的只有預期 stack（`ItemUtil.create(RTMItem.material, 3, 0)` → `rtm:shaft`；相容層下其實不改也能過）與 `NEW_RECIPES` 表。建議把配方數量（102）寫成斷言。

---

## 6. 影響

### 6.1 模型包（1.7.10／1.12.2 相容為硬性要求）

掃描 `run/mods` 58 個包的 .js/.json：
- **JSON 設定檔沒有以 id+meta 引用 RTM 物品**（鐵軌 `defaultBallast` 是方塊名＋meta，走方塊路徑，不受影響）。
- **腳本有**：
  - `NGTO Builder`（3 個版本）、`NPCCarsPack`：`ignoreItemList = [RTMItem.itemWire, RTMItem.installedObject, …]` 再 `indexOf(heldItem.func_77973_b())`，以及 `Item.func_150898_a(RTMBlock.marker / markerSwitch)`。
  - `NGTO Builder`：`currentItem.func_77960_j()`／`getItemDamage` 取手上方塊物品的 meta 建 `BlockSet`。
  - 平台門包等用 `RTMItem.crowbar`（不受影響）。
- 對策（**腳本層相容，不改包**）：`LegacyMappingsExtra` 已把 `func_77973_b` 對到 `getItem()`、`func_77960_j/getItemDamage` 對到 `ItemUtil.getMetadata`。改成：
  - 腳本呼叫 `getItem()` 時，扁平化物品回傳**家族代表**（= `RTMItem.installedObject` 欄位的物件；方塊物品家族 = meta 0 的那個物品，即 `Item.func_150898_a(RTMBlock.marker)` 的結果）；
  - `getItemDamage` 回傳 `legacyMeta()`（相容層已做到）；
  - 腳本的 `new ItemStack(item, n, meta)` 對應到 `ItemUtil.create`（相容層會轉成種類物品）。
  這樣 1.12 腳本的 `getItem() === RTMItem.installedObject && getItemDamage() == 7` 判斷照舊成立。Java 端不套用這個代表規則（Java 端用 `ItemFlattening.isFamily`）。
- 測試：`NGTO Builder` Measure／wire beam 與 `NPCCarsPack` guidance rail 在手持各種設置物時的表現。

### 6.2 其他 add-on

| add-on | 用到的 | 影響 |
|---|---|---|
| RTMR:RealityCatenary | `RTMItem.wrench`、`crowbar`（各 15 處）、`RTMBlock.marker`、`ItemUtil.create(RTMItem.itemtrain, 1, meta)`（測試） | wrench/crowbar 無影響；測試靠相容層可不改，建議改成新 id |
| RTMR_MTR_Compat | `ItemUtil.create(RTMItem.installedObject, 1, type.id)`、`itemtrain` meta 1（self test）、`RTMBlock.marker` | 同上 |
| SignalControllerMod | 自己的 `itemPosSettingTool` 用 `ItemUtil.create/getMetadata`；測試用 installed_object SIGNAL | 相容層只對 RTM 家族生效，自己的 meta 物品不受影響 |
| RTMR_PowerGrid | JSON 裡的 `rtm:wrench` 字串 | 無影響 |
| ATOS | 無 RTM 物品引用 | 無 |

### 6.3 其他

- **指令**：`/give` 需用新 id；不提供舊語法別名。
- **Patchouli 指南**（`assets/rtm/patchouli_books/guide/*`）：圖示 `rtm:item_train{Damage:1}`、`rtm:material{Damage:8}`、`{Damage:3}`、`rtm:installed_object{Damage:5/7/11/12}` 共 5 種要改成新 id（4 種語言 × 數處）。
- **lang**：沿用舊翻譯鍵 → 不改；`en_us.json` 的 `item.rtm:bullet.6.name` 等照舊。
- **伺服器／客戶端同步**：見 3.3；兩端同版本即可。

---

## 7. 風險

1. **繞過 `ItemStack.of` 的載入路徑**（`ItemStack.CODEC`、他模組自訂格式）→ 舊 id 不註冊時變空氣、資料遺失。對策：Q2 保留隱藏舊 id。
2. **Forge mixin 對應**：`ItemStack.of` 的 SRG 名稱必須正確（前一版的正式環境崩潰就是這類問題）；Forge 正式 jar 啟動測試必跑。
3. **行為等價**：方案 A 讓 `rtm:scaffold`／`rtm:signal` 等隱藏方塊物品變成設置物（會帶模型放置）；拆鷹架的掉落目前是方塊物品 → 改後是設置物。這是行為改變，需你確認（Q1）。
4. **腳本相容**：`getItem()` 回傳家族代表只對腳本生效；若有腳本拿 `getItem()` 再去取 registry 名稱，會拿到代表的 id（例如 `rtm:fluorescent`）而非 1.12 的 `rtm:installed_object`。掃描的 58 個包沒有這種用法。
5. **改動面大**：190 個 `ItemUtil.create` 家族呼叫／71 檔、21 處身分比較、14 個模型檔→98 個、測試大量預期值。相容層讓它可以分批。
6. **配方等價**：圖樣修剪、標籤成員差異、`ammo_4` 重名、未定義字元等 1.12 怪癖若處理不一致，會悄悄改變配方；靠 5.3 的逐格等價測試把關。

---

## 8. 待使用者決定的問題

- **Q1 命名**：
  (a) installed_object 用方案 A（與現有方塊同 id，取代那些隱藏方塊物品；鷹架等掉落會變成設置物）還是方案 B（另取不撞名 id、方塊物品不動）？
  (b) 其餘命名風格可以嗎：`train_diesel/electric/freight/tanker/test`、`vehicle_*`、`cargo_*`、`money_1…money_10000`、`mirror_pane/mirror_cube_a6…`、`ammo_/bullet_/case_<type>`、`marker_diagonal/marker_merged`、`rail_workbench`、`vehicle_generator`、`signal_converter_rs_out…`？`light_block` 要不要改 `light`？
- **Q2 舊 id**：`rtm:installed_object`、`rtm:material` 等 9 個非方塊舊 id 要**取消註冊**（乾淨，但繞過掛點的 stack 會消失、Forge 可能顯示缺項）還是**保留為隱藏的「舊版物品」**（不在創造模式；在背包裡 tick 時自動換成新物品；tooltip 標示舊版）作為保險？（建議：保留隱藏，幾個版本後再決定移除）
- **Q3** 5 個方塊物品的 meta 0 保留原 id（`rtm:marker`、`rtm:marker_switch`、`rtm:train_workbench`、`rtm:signal_converter`、`rtm:moving_machine`）可以嗎？
- **Q4 未知 meta**：依「目前程式實際表現」換（train→diesel、vehicle→car、cargo→container、marker 1–3/5–7 歸 0/4），做不了事的（installed_object 2/15、material 5/6/7/9、bullet +3）換成 `rtm:legacy_placeholder`——同意嗎？
- **Q5** `rifle_5_56mm`（meta 8/9/10，無配方、不在創造模式）也註冊 3 個新 id 但隱藏？
- **Q6 計數類**：ticket／ticketbook／bucket_liquid／彈匣／槍繼續用 Damage（目標說耐久要留 Damage）；ticket 與 bucket 不是可損耗物品，要不要日後改用自己的 NBT 鍵？（建議這次不動）
- **Q7 配方類型**：全部維持 `rtm:shaped55`（1.12 比對規則、不進配方書）？還是 3×3 能放的改原版 `crafting_shaped`（會出現在配方書、其他工具認得，但行為改變）？（建議維持）
- **Q8 1.12 配方怪癖**，匯出時保留還是修正：
  (a) `rtm_work_bench` 圖樣用了未定義的 `I` → 實際只要中間一個工作台；
  (b) 手槍 9mm 彈藥與火箭彈都叫 `ammo_4`，火箭覆蓋手槍 → 9mm 彈藥做不出來（可比照補彈匣的決定改成獨立 id）；
  (c) `magazine_rifle` 定義了沒用到的 `I`（無影響）；
  (d) 鐵軌配方輸出 meta 5 的殘留值（可省略）。
- **Q9** 配方全改 JSON 後，`RecipeManager.addRecipe` 程式 API 與 `RecipeManagerMixin` 要移除，還是保留給外部 add-on（你的 add-on 目前都沒用）？
- **Q10 統計**：舊 id 的 `minecraft:used`／`crafted` 統計無法依 meta 拆分，接受遺失，還是併到家族代表（例如全部算到 `rtm:fluorescent`）？（建議接受遺失）
- **Q11 腳本相容**：同意 6.1 的「腳本看到的 `getItem()` = 家族代表、`getItemDamage()` = 舊 meta」做法嗎？
- **Q12** 新物品的創造模式位置維持舊順序（家族原位置依 meta 展開），可以嗎？

---

## 9. 建議步驟與粗估規模

| # | 步驟 | 規模 |
|---|---|---|
| 0 | 回答第 8 節問題 | — |
| 1 | `ItemFlattening` 表（由 enum 產生）、`IFlattenedItem`、`ItemUtil.create/getMetadata` 家族感知相容層 | 小（~300 行） |
| 2 | 註冊 98 個種類物品（家族類別改成每實例一種）、方塊物品第二種類（不進 BY_BLOCK）、創造模式順序、翻譯鍵沿用、產生 98 個模型 JSON、移除 14 個 overrides | 中大 |
| 3 | 轉換掛點：`ItemStack.of` mixin（Fabric＋Forge SRG）、`ItemUtil.readFromNBT`、保留 id 的 inventoryTick 保險、（Q2）隱藏舊版物品；測試世界含玩家背包／箱子／掉落物／貨車 cargoSlots／貨櫃巢狀 Items／工作台／NPC 背包／hotbar | 小（程式）＋中（測試） |
| 4 | 呼叫點清理：21 處身分比較、`Usage`、`HighlightItemChecker`、`GuiSalesperson`、JEI/REI 子類型、`ItemWithModel` Damage 特例、Patchouli 圖示、self tests | 中 |
| 5 | 腳本相容：`LegacyMappingsExtra` 的 `getItem`／`getItemDamage`／`ItemStack` 建構子；用 NGTO Builder、NPCCarsPack 實測 | 小中 |
| 6 | 世界轉換器：`LegacyNbt.rtmItem` 套表；更新 `WorldConversionSelfTest`／`FullTest`／`LegacyRestoreSelfTest` | 小中 |
| 7 | 配方：`shaped55`／`repair` 的 `fromJson`（含 result nbt）、匯出器、等價 self test、產生 102 個 JSON、刪除程式碼配方與 mixin（Q9）、`RecipeViewSelfTest` | 中 |
| 8 | add-on 跟進（RealityCatenary、MTR_Compat、SignalControllerMod 測試改用新 id）、release notes（新 id 對照表、`/give` 用法） | 小 |
| 9 | 完整回歸一次（Fabric＋Forge、單人＋多人、1.12.2 轉換世界、舊 0.1.x 世界） | 中 |

第 1→3 步完成後舊世界就能安全升級；第 4–6 可分批；配方（第 7 步）必須在扁平化之後，否則 JSON 需要能比對 Damage 的自訂 ingredient。

---

## 10. 使用者的決定（2026-11-23）

- **Q1**：(a) 方案 B，設置物另取新 id，現有隱藏方塊物品不動；(b) 其餘命名照本文件提案（`light_block` 維持）。
- **Q2**：舊的 9 個 id 保留為隱藏的安全網（不在創造模式，在背包裡自動換成新物品）。
- **Q7**：全部維持 `rtm:shaped55`。
- **Q8**：修掉：(a) 工作台配方照原作者意圖補上 `I` 的材料；(b) 9mm 彈藥給獨立 id；(c) 拿掉沒用的鍵；(d) 拿掉 meta 5 殘留。
- 其餘照本文件建議（由 Claude 決定，使用者可再改）：Q3 方塊物品 meta 0 保留原 id；Q4 未知 meta 依目前實際表現，做不了事的換成 `rtm:legacy_placeholder`；Q5 註冊但隱藏；Q6 這次不動；Q9 保留 `RecipeManager.addRecipe` API 給外部附屬模組（RTM 自己不再用它）；Q10 舊統計接受遺失；Q11 同意腳本端「家族代表＋舊 meta」；Q12 創造模式維持舊順序。

---

## 11. 實作狀態（第 1–6 步，wip/flatten）

- 表：`tw.com.c_trec.rtmr.item.flattening.ItemFlattening`（只有字串：舊 id + meta → 新 id；載入掛點、轉換器、腳本層共用）。98 種類，新增 93 個 id（5 個方塊物品 meta 0 保留原 id）；9 個舊的非方塊 id 保留為隱藏的 `ItemLegacyFlattened`。（2026-11-28 移除鏡子後：89 種類、8 個非方塊舊 id。）
- 設置物（Q1 方案 B）：`rtm:istl_` + 方案 A 的名稱：`istl_fluorescent, istl_plant_ornament, istl_insulator, istl_pipe, istl_crossing, istl_rrs, istl_signal, istl_connector_in, istl_connector_out, istl_atc, istl_train_detector, istl_turnstile, istl_bumping_post, istl_linepole, istl_point, istl_signboard, istl_ticket_vendor, istl_light_block, istl_flag, istl_scaffold_stairs, istl_scaffold, istl_speaker, istl_mechanism`。其餘照第 2.2 節。
- 未知 meta：train→diesel、vehicle→car、cargo→container、motorman 其他→npc（現行程式產生 EntityNPC）、bullet type>6→9mm、方塊物品家族→meta 0（marker 依 setPlacedBy 規則）；installed_object 2/15、material 5/6/7/9、money/mirror 未知、bullet +3 → `rtm:legacy_placeholder`（`Legacy.Source = "port"`）。
- 相容層：`ItemUtil.create(家族, n, meta)` → 種類物品（無 Damage），`ItemUtil.getMetadata(種類)` → 舊 meta；`setMetadata` 對種類不寫 Damage；`writeToNBT` 寫 stack 的 Damage。
- 載入：`ItemStackFlatteningMixin`（`ItemStack#of`，Forge refmap `m_41712_`、Fabric `method_7915`）、`ItemUtil.readFromNBT`、舊 id 物品／帶 Damage 的方塊物品在玩家背包 tick 時轉換。
- 物品模型：98 個 `models/item/<新id>.json` 由 14 個 overrides 產生；舊 id 物品的 overrides 指向新模型；`money_1/money_5` 與舊 per-meta 檔名相撞，內容直接內嵌。
- 新翻譯鍵：`tile.rtm:marker(_switch)_diagonal/_merged.name`、`tooltip.rtm.legacy_item`（en_us / ja_jp / zh_cn / zh_tw）。
- 測試：`./gradlew :fabric:runServer -PrtmFlattentest`（伺服器）、`./gradlew :fabric:runClient -PrtmFlattentest`（物品模型／名稱，可與其他用戶端測試同跑）。
- 配方：見第 12 節。

---

## 12. 實作狀態（第 7 步：配方資料化，wip/flatten）

- **103 個 JSON**：`common/src/main/resources/data/rtm/recipes/<id>.json`（97 個 `rtm:shaped55` + 6 個 `rtm:repair`；舊有 102 個 id 不變，另加 `ammo_handgun_9mm`）。`RTMRecipe.init()` 只剩註冊序列化器與工作台配方頁的清單順序（1.12 註冊順序）；`RecipeManager.addRecipe`／`addRecipeToManager`／`addToVanilla`／`RecipeManagerMixin` 保留給外部附屬模組（Q9），RTM 自己不再用。
- **格式**（`ShapedRecipes55#fromJson`、`LegacyIngredient#fromJson`、`RepairRecipe#fromJson`）：
  - `pattern` 1–5 列 × 1–5 欄、各列等寬、**不修剪**（5×5 內的位移／鏡像放置同 1.12）；`' '` = 空格。
  - 與第 5.2 節不同：**未定義的字元與沒用到的鍵都是 JSON 錯誤**（同原版 `crafting_shaped`），避免 (a)(c) 那種錯誤再出現；程式 API `addRecipe` 仍維持 1.12 行為（未定義＝空）。
  - `key` 值：物件或物件陣列；`{"item"}`（任何 damage）、`{"tag"}`、RTM 擴充 `{"item", "damage": n}`（1.12 item+meta 規則；用在槍枝配方的「滿彈匣」`damage: 0`）。鋼錠 `[{"item":"rtm:ingot_steel"},{"tag":"rtm:steel_ingots"}]`；石頭／泥土／砂岩／玻璃（鏡子）是**明確物品陣列**，與 1.12 接受集合完全相同。
  - `result`：`item`、`count`、`nbt`（SNBT 字串或 JSON 物件）。彈匣（`{Damage:N}` = 空彈匣）、`ticket`（`{Damage:1}`）、槍（`{Damage:0}`，照原樣匯出）帶 nbt。
  - `rtm:repair`：`{"tool": id, "material": {"item": id, "damage"?}}`。
  - `LegacyIngredient` 內部改為「替代項清單」（物品＋固定 meta／任何 meta／標籤），網路格式跟著改（伺服器與用戶端同版本）。
- **匯出與等價檢查**（一次性，commit 8661a8cc／f9f1e684，之後連同程式配方刪除）：dev 開關把每個程式配方（含被 `ammo_4` 覆蓋掉的 9mm 配方）照原 pattern／鍵寫成 JSON，手動套用 (a)–(d) 後，parity self test 逐 id 逐格比對（寬高、每格的替代項＋展開後的接受物品集合＋顯示物品、輸出物品／數量／NBT、repair 的工具／材料）：**99 個完全相同、4 個預期差異、0 FAIL**。比對抓到一個 bug（JSON 讀取 repair 材料時 `ItemUtil.create(種類物品, 1, 0)` 會變成家族 meta 0 的種類）並已修正。
- **(a) 工作台的決定**：1.12.2（AppleExtended）與 1.7.10（KaizPatchX）的 `rtm_work_bench` 都是 pattern `"III","ICI","III"` 但鍵寫成 `'S' = ingotSteel`，`I` 未定義 → 1.12 視為空格，等於「一個工作台就能合成 RTM 工作台」。整份 RTMRecipe 都用 `I` 表示鋼錠（隔壁的 `rail_work_bench` 就是 `'I' = ingotSteel`），鍵名 `S` 只是筆誤 → **`I` = 鋼錠**（`[rtm:ingot_steel, #rtm:steel_ingots]`），即 8 鋼錠圍一個工作台。
- (b) `ammo_handgun_9mm`：與 1.12 被覆蓋的 9mm 配方相同；`ammo_4` 仍是火箭彈。(c) `magazine_rifle` 拿掉沒用的 `I`（格子不變）。(d) `rail` 的輸出拿掉 `{Damage:5}`（鐵軌工作台只看物品）。
- **工作台配方頁**（`ContainerRecipe`）：清單改從世界的配方管理器取（`RecipeManager#getRecipeList(Level)`：RTM 依 1.12 順序，其他 id 依字母排在後面），`getRecipe` 也一樣；所以資料包覆寫／新增的 rtm:shaped55 配方也會出現。
- **JEI／REI**：物品清單隱藏舊 id 安全網物品（目前 8 個；鏡子移除前 9 個）、`rtm:legacy_placeholder`、3 個 `rifle_5_56mm` 種類（`RTMRecipeViews#isHiddenItem`；JEI `removeIngredientsAtRuntime`、REI `registerEntries`）。
- 測試：`-PrtmFlattentest`（伺服器）新增「103 個 id、程式未註冊、工作台鋼錠、9mm／ammo_4、rail 無 Damage」；`-PrtmRecipeviewtest`（用戶端，無 JEI／REI）照舊。
