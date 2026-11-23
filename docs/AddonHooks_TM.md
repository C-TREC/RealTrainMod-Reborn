# RTM:Reborn 附屬模組掛鉤（給 RTMR:TrainMaintenance）

RTM:Reborn 為 TrainMaintenance（TM）加的擴充點。放在 `tw.com.c_trec.rtmr.api.train`（`RailLayer` 在 `tw.com.c_trec.rtmr.api.rail`）。

**原則：只是擴充點。** 沒有任何附屬模組呼叫或註冊時，RTM 的行為和以前完全一樣：

- 不會有轉向架被分離、車體不會被頂升；
- 每節車都有控制電源；
- 牽引／煞車倍率都是 1，RTM 算出來的值原封不動；
- 存檔裡不會多出任何欄位。

## 共通規則

- 會改變狀態的方法都**只在伺服器端**有效。在用戶端呼叫會回傳 `false`，或什麼都不做。
- 狀態會同步到用戶端，也會跟著車輛存檔。
- 附屬模組註冊的處理器如果丟出例外，每個處理器只記錄一次錯誤，之後就跳過它，不會讓遊戲當掉。
- 每節車本來就有的附屬資料仍然用 `tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData`（以模組 id 當命名空間）。

---

## 1. `TrainSpawner`：列車模型清單與用程式放車

### 模型清單

```java
List<TrainSpawner.TrainModelInfo> listModels(String subType)   // "EC" / "DC" / "CC" / "TC" / "Test"，null = 全部
TrainSpawner.TrainModelInfo getModel(String name)
```

- 依名稱排序。伺服器與用戶端都能用；多人遊戲時，用戶端看到的是伺服器的模型。
- 只讀設定檔，不會為了列清單去建構模型。

`TrainModelInfo` 的欄位：

| 欄位 | 內容 |
|---|---|
| `name` | 模型名稱，也就是車輛 ResourceState 用的名稱 |
| `subType` | `EC`、`DC`、`CC`、`TC`、`Test`（設定檔的 trainType） |
| `carLength` | 兩端連結器面之間的車長，等於 `2 × trainDistance`（格） |
| `trainDistance` | 車中心到連結器面的距離（設定檔原值） |
| `bogiePos` | 兩個轉向架相對車中心的位置 `{x, y, z}`（副本）。z 是沿車身方向，第 0 格是前方、z 為正 |
| `bogieModelFile` | 第 0／1 格轉向架的模型檔（bogieModel3 的 modelFile，可能是 null） |

TM 的成型頁面用 `carLength` 過濾「車長不超過車殼排長度」的車型。「轉向架名稱與模型路徑一致」的判斷可以用 `bogieModelFile`。

### 放一節車

```java
EntityTrainBase spawnCar(Level level, String modelName, double x, double y, double z, float yaw,
                         Consumer<EntityTrainBase> beforeSpawn)
```

- 伺服器端。會在 (x, y, z) 下方找軌道，放在離 (x, z) 最近的軌道點上，方向取沿軌道、最接近 `yaw` 的那一邊。
- 效果和列車物品放車一樣：一節車自成一個編組，轉向架在第一個 tick 生成。
- 不做障礙物檢查，也不消耗物品。
- 位置取點比列車物品細：每條軌道至少 128 點，或每公尺 32 點，取較多的那個。
- `yaw` 用 RTM 的 yaw（車頭、也就是第 0 格那一側的方向）。要和玩家拿物品放車的方向一致，就傳 `-player.getYRot()`。
- `beforeSpawn`：模型、位置、方向都設好之後，加進世界之前呼叫。在這裡寫 `TrainAddonData`（例如「只有殼」的標記），第一次同步就會帶著它。可以傳 null。
- 以下情況回傳 null：在用戶端呼叫、模型不存在、那裡沒有軌道。
- 車輛實體種類依模型決定：EC → 電車，DC → 柴油車，CC → 貨車，TC → 罐車，Test → 測試車。

---

## 2. `BogieMaintenance`：轉向架分離、裝回與頂升

### 基本模型

- 每節車**永遠有兩個**轉向架實體：第 0 格和第 1 格。位置來自設定檔的 `getBogiePos()`。
- 轉向架用它所屬那節車的模型組裡、對應格子的轉向架模型來畫。

### 分離

```java
boolean detach(EntityTrainBase car, int slot)
```

- 伺服器端。車必須是停止的（|速度| ≤ `STOPPED_SPEED`）。
- 分離後，車不再帶著這個轉向架移動。轉向架實體留在原地，仍然是同一個實體，所屬的車和格子都不變，模型也不變。
- 玩家走進分離的轉向架可以沿軌道**慢慢推動**它，每 tick 最多 0.04 格。
- 分離的轉向架不會和其他轉向架連結，也不會互相碰撞。
- 已經是分離狀態時也回傳 `true`。
- 以下情況回傳 `false`：在用戶端呼叫、車還在動、轉向架實體不存在（所在的區塊沒有載入）。

### 移動分離的轉向架

```java
boolean moveAlongRail(EntityBogie bogie, double distance)   // 沿腳下的軌道移動；正值 = 軌道本身的方向，會接到下一條軌道
boolean moveDetachedBogie(EntityBogie bogie, double x, double y, double z, float yaw)   // 放到任意位置，不需要軌道
```

只對分離的轉向架有效。`moveAlongRail` 在腳下或目標點沒有軌道時回傳 `false`，轉向架不動。

### 裝回

```java
boolean attach(EntityTrainBase car, int slot, EntityBogie bogie)
```

- 伺服器端。條件：那一格是分離狀態，要裝的轉向架也是分離狀態。
- 裝上後轉向架會對齊到那一格的位置。
- 轉向架可以來自**別節車或別的格子**。這時兩個轉向架實體**交換所屬**：
  - 這一格原本那個（分離的）轉向架實體，改屬於被裝上的轉向架原本所在的那一格，仍然是分離狀態，位置不變。
  - 所以每節車永遠保持兩個轉向架實體。
  - 轉向架資料（見下）跟著實體一起換。
- **RTM 不檢查相容性**，由 TM 決定。例如 Design §11.2：型號模糊比對、動力或拖車一致、轉向架名稱與模型路徑一致。
- **RTM 也不檢查對位**。TM 先用 `getSlotPosition` 判斷 ±0.5 格。
- 以下情況回傳 `false`：那一格沒有分離、轉向架沒有分離、那一格目前的轉向架實體不存在（區塊沒有載入）。

### 查詢

```java
Vec3 getSlotPosition(EntityTrainBase car, int slot)   // 該格轉向架應在的位置（軌道高度，不含頂升高度）
boolean isDetached(EntityTrainBase car, int slot)
boolean isDetached(EntityBogie bogie)
EntityTrainBase getCar(EntityBogie bogie)
int getSlot(EntityBogie bogie)
EntityBogie getBogie(EntityTrainBase car, int slot)
```

`getSlotPosition` 是用車的邏輯位置和方向，加上設定檔的轉向架位置算出來的。

### 轉向架資料

```java
CompoundTag getBogieData(EntityTrainBase car, int slot, String namespace)
void setBogieData(EntityTrainBase car, int slot, String namespace, CompoundTag tag)
```

- 每一格各自的附屬資料，用法和 `TrainAddonData` 一樣：命名空間用模組 id，會存檔、會同步。
- 轉向架交換所屬時，資料跟著轉向架實體走。
- TM 可以把轉向架零件（主電動機、鋼輪、變速箱、煞車單元）存在這裡。
- 傳 null 或空的 tag 會刪除該命名空間的資料。

### 頂升

```java
float getLift(EntityTrainBase car)
void setLift(EntityTrainBase car, float lift)   // 伺服器端；限制在 [0, EntityTrainBase.MAX_LIFT = 8]
```

車體被畫在、碰撞在比正常位置高 `lift` 格的地方。受影響的有：

- 繪製（用戶端在兩個 tick 之間內插）；
- 碰撞框；
- 碰撞物件（collision parts）；
- 乘客與座位；
- AppleExtended 讓玩家站在車廂地板上的處理（`TrainPlatformHandler`，地板＝軌道＋`TRAIN_HEIGHT`）和它的視角判斷（`PlayerCameraTrain`）：地板加上頂升高度，頂升高度改變時站在車裡的人跟著上下（`TrainPlatformHandler.surfaceY(car)`）；
- 集電弓量架線高度。

車的邏輯位置（`getY`，也就是軌道高度）不變，**已經裝著的轉向架也留在軌道上**。所以「轉向架高度」這個階段（車體剛好離開轉向架）可以先頂升、再分離。

要做頂升動畫，TM 每 tick 設一次新的高度即可。

### 不能移動

```java
boolean isImmobilized(EntityTrainBase car)
boolean isImmobilized(Formation formation)
```

- 編組裡只要有任何一節車有分離的轉向架，或頂升高度大於 0，RTM 就把整個編組的速度固定為 0：沒有牽引，也不會惰行。
- 這兩個查詢方法用來判斷是不是這種狀態。

### 不能上車

```java
boolean isMountBlocked(EntityTrainBase car)   // 兩端都能用
```

- 一節車只要有分離的轉向架，或頂升高度大於 0，**這節車**就不能上車：
  - 點轉向架坐進駕駛座、拿司機（motorman）點轉向架放司機，都不會發生；
  - 車的座位（`EntityFloor`）點了不會坐下，也不會用拴繩把生物放上去；
  - 其他方式的 `startRiding`（不是強制的）也會被拒絕（`canAddPassenger`）。
- 玩家點的時候，快捷欄顯示「這節車正在檢修…不能上車」（`message.rtm.maintenance.no_mount`）。
- 已經坐在車上的人不會被趕下來；載入存檔時的乘客（強制騎乘）也不受影響。

### 分離的轉向架不轉給車

- 點分離的轉向架時，RTM **不再**把點擊轉給它原本的車：空手不會坐進駕駛座，鐵撬不會進入連結模式，潛行不會開車輛模型畫面。
- `TrainEvents.onInteract` 仍然先呼叫（`bogie` 是那個分離的轉向架），附屬模組在那裡決定要做什麼（TM：空手打開轉向架檢修畫面）。沒有處理器處理時，點擊就此結束（`CONSUME`），什麼都不做。

### 存檔

- 轉向架本來就不會存成實體，分離的也一樣。
- 改由車輛存這一格的狀態和最後的位置（NBT `RTMR_Maintenance`）。車輛載入時，轉向架會在那個位置重新生成。
- 如果車輛還在、但分離的轉向架所在的區塊卸載了，那個區塊再載入時也會重新生成。
- 頂升高度存成 `RTMR_Lift`，轉向架資料存成 `RTMR_BogieData`。
- 這些欄位都只在用過時才會寫進存檔。

### 技術說明

- `EntityBogie` 多了同步的旗標 `DETACHED`。
- `BogieController.updateBogiePos` 碰到分離的轉向架就直接跳過。
- 用戶端的轉向架如果是分離狀態，就不跟著車走，改用伺服器送來的位置內插；`RenderBogie` 也畫在轉向架自己的位置。
- 推動是這樣運作的：分離的轉向架 `isPushable()` 為真，玩家的 `pushEntities` 會呼叫 `push()`；`push()` 把這個 tick 的推力投影到軌道方向上，限制在 0.04 格以內，再呼叫 `moveAlongRail`。
- 頂升是同步的 `RTMR_LIFT`。它加進 `getVehicleYOffset()`（繪製、碰撞物件、集電弓、煙）、`makeBoundingBox()`、`getRiderPos()` 和 `EntityVehiclePart.updatePartPos()`。

---

## 3. `TrainPowerHooks`：控制電源與牽引／煞車倍率

### 控制電源

```java
boolean hasControlPower(EntityTrainBase car)                    // 預設 true；兩端都能用
void setControlPower(EntityTrainBase car, boolean powered)      // 伺服器端；整個編組
void setCarControlPower(EntityTrainBase car, boolean powered)   // 伺服器端；只有這節車
```

- 每節車一個旗標，會同步、會存檔（`RTMR_NoControlPower`）。

沒有控制電源時：

- **照明**：`getVehicleState(Light / InteriorLight)` 回傳 0（熄燈）。RTM 的繪製和車包腳本讀到的都是 0。原本的開關位置會保留，電源恢復後就回來。注意：控制面板顯示的燈也會是「關」。
- **門**：經由這節車改變門的狀態都會被忽略（按鍵、GUI、指令、腳本），門維持原狀。
- **車上號誌**：RTM 的 ATS（號誌 1 計數、100 tick 後停車）和 AppleExtended 的 ATS（AtsAeTickHandler）都不運作。

連結或解連結後，RTM **不會**合併這個旗標。編組改變時由 TM 自己重新設定。

蓄電池電量等數值請 TM 自己存在 `TrainAddonData`。腳本要讀的 `controlPowered` 等可以從那裡取。

### 牽引／煞車倍率

```java
interface ForceFactor { float traction(EntityTrainBase controlCar); float brake(EntityTrainBase controlCar); }   // 預設 1
void registerForceFactor(ForceFactor f) / unregisterForceFactor(ForceFactor f)
float tractionFactor(EntityTrainBase controlCar)   // 所有倍率相乘，限制在 [0, MAX_TRACTION_FACTOR = 2.0]
float brakeFactor(EntityTrainBase controlCar)      // 所有倍率相乘，限制在 [0, MAX_BRAKE_FACTOR = 2.0]
```

- RTM 在伺服器端，於控制車的 `EntityTrainBase.updateSpeed` 裡，用 `EnumNotch.getAcceleration` 把級位換成整個編組的加速度。算完之後再乘上倍率：
  - 力行級位乘 `traction`；
  - 煞車級位（含緊急）乘 `brake`。
- 倍率剛好是 1 時，RTM 的值原封不動。
- 煞車只會讓車停下，不會讓車倒退。
- 不受倍率影響的有：惰行阻力、坡道、ATS 制動、各級位的速度上限。
- RealityCatenary 的 `TractionMixin` 仍然重新導向那個 `EnumNotch.getAcceleration` 呼叫（那個呼叫保持原樣），所以 RC 的供電倍率照常作用，TM 的倍率再乘在後面。
- `traction(...)` 和 `brake(...)` 每 tick 都會對每個控制車呼叫一次，請只讀快取好的值，例如 TM 先算好、存在 `TrainAddonData` 的倍率。
- 加成上限：Design §3.5 提案的「減重加成 +20 %」可以直接回傳 1.2；整體上限是 2.0。

---

## 4. `TrainEvents`：放車、拆車、點擊、生成、移除

```java
void onPlace(PlaceHandler h)        // InteractionResult onPlace(Player, ItemStack, Level, BlockPos)
void onBreak(BreakHandler h)        // boolean onBreak(Player, EntityTrainBase)
void onInteract(InteractHandler h)  // InteractionResult onInteract(Player, InteractionHand, EntityTrainBase car, EntityBogie bogie)
void onSpawned(Consumer<EntityTrainBase> c)
void onRemoved(Consumer<EntityTrainBase> c)
void unregister(Object handler)
```

| 掛鉤 | 時機 | 回傳值的意思 |
|---|---|---|
| `onPlace` | 伺服器端，玩家拿列車物品點方塊時，在 RTM 找軌道之前 | `PASS` = 照常放車；其他值 = RTM 不放車，物品使用以這個結果結束（例如 TM 要停用一般放車，或改用自己的放法） |
| `onBreak` | 伺服器端，玩家拆車時（已經確認有 RTM 的編輯車輛權限） | `true` = 不拆：不掉物品，車留著 |
| `onInteract` | 兩端都會呼叫（和 `Entity#interact` 一樣），玩家右鍵車體或轉向架時，在 RTM 處理之前 | `PASS` = 照常；其他值 = 互動以這個結果結束。兩端請回傳同一種結果 |
| `onSpawned` | 伺服器端，`EntityTrainBase#spawnTrain` 之後（列車物品、`TrainSpawner`） | — |
| `onRemoved` | 伺服器端，車被拆掉時（`EntityTrainBase#setDead`，不是區塊卸載） | — |

`onInteract` 的參數：`bogie` 是被點到的轉向架，點到車體時是 null；`car` 在這一端還不知道是哪節車時是 null。

TM 用 `onInteract` 做檢修工具的長按：

- 按住使用鍵時，原版每 4 tick 會再送一次對實體的互動；
- 分離 5 秒、重新綁定 10 秒都可以用這個計時；
- 用戶端的進度條由 TM 自己畫。

---

## 5. `RtmSteelmaking`：停用 RTM 本身的煉鋼

類別是 `tw.com.c_trec.rtmr.api.RtmSteelmaking`。

```java
void disable(String modId)   // TM 初始化時呼叫一次（兩端都呼叫）；modId 會顯示在訊息和日誌裡
void enable(String modId)    // 取消這個附屬模組的停用
boolean isEnabled()          // 預設 true
String disabledBy()          // 停用的附屬模組，以逗號分隔
```

RTM 的煉鋼寫在程式裡，資料包關不掉，所以要用這個方法。停用期間：

- **攪鍊爐**：用攪拌棒攪拌熱生鐵，不會變成鋼。玩家會收到聊天訊息「RTM 本身的煉鋼已停用（鋼改由 TM 生產）」，取代原本「得到鋼」的訊息。溫度仍然照常上升。
- **轉爐**：
  - 用撬棍不能建成轉爐，玩家會收到同一則訊息。
  - 已經建好的轉爐不再吸收液態生鐵，也不再反應，不會產生液態鋼。
  - 已經反應完的轉爐，仍會把做好的鋼倒出來。
- **拆掉已建好的轉爐**時，仍然退還鋼材方塊的鋼錠，因為那些鋼在停用前就已經存在。
- 不受影響的有：生鐵（高爐、熱風爐）、焦炭、其他機械。
- 配方是資料包 JSON。耐火磚、熱風爐磚、風箱等配方，由 TM 用自己的資料包停用。

---

## 6. `RailLayer`：用程式鋪直線軌道

放在 `tw.com.c_trec.rtmr.api.rail`。TM 的組立區與頂升區成型時，用它自動鋪軌；拆掉區域時用它移除。

```java
RailLayer.LaidRail layStraight(Level level, BlockPos start, BlockPos end, RailLayer.Options options)
boolean remove(Level level, RailLayer.LaidRail rail)
boolean isPresent(Level level, RailLayer.LaidRail rail)
```

- 伺服器端。`start`、`end` 兩格都是軌道的一部分；要同一高度、同一 X 或同一 Z，至少 2 格。
- 效果等於在兩端放兩個面對面的標記，再用軌道物品建造：走 RTM 自己的 `BlockMarker.createRail`，長軌道跨區塊時一樣會分段（`autoSplit`）。
- 軌道需要的每一格都必須是空氣或標記（標記會被取代），否則什麼都不放，回傳 null。不消耗物品，也不發聊天訊息。
- 軌道的寬度依模型（預設的 `1067mm_Wood` 佔 3 格寬）。

`Options(model, ballast, ballastHeight, autoSplit)`：

| 欄位 | 內容 |
|---|---|
| `model` | 軌道模型名稱；null＝RTM 預設（軌道物品的預設，`1067mm_Wood`） |
| `ballast` | 路基方塊；null＝預設（礫石）；`Blocks.AIR`＝**沒有路基**（和軌道設定畫面把路基格清空一樣，軌道下面什麼都不畫） |
| `ballastHeight` | 路基高度；0 以下＝預設 0.0625 |
| `autoSplit` | 跨區塊時分段，和軌道物品預設一樣 |

`Options.defaults()`＝預設軌道；`Options.noBallast()`＝預設模型、沒有路基。

`LaidRail(start, end, cores, blocks)`：

- `start` 是 X 或 Z 較小的那一端，`end` 是另一端；`cores` 是核心方塊（分段時每段一個）；`blocks` 是鋪好當下屬於它的所有軌道方塊。
- `save()`／`LaidRail.load(tag)`：存進附屬模組自己的資料。

`remove`：

- 只有那裡仍然是當初鋪的那條軌道（核心還在，而且起訖點相同）時才移除，回傳 true。已經被拆掉、或換成別的軌道時什麼都不做。
- 用 RTM 拆軌道的方式整條拆掉（分段的全部一起），**不掉落任何東西**；和它重疊的其他軌道不受影響。
- 接在它兩端、玩家用標記另外鋪的軌道不會被拆。

沒有附屬模組呼叫時，RTM 的行為不變。

同一次也修了一個小錯：`BlockMarker.createSwitchRail` 在沒有玩家（用程式建軌道）時要顯示「分岐種類不對」訊息，會對 null 玩家呼叫而當掉；現在沒有玩家就不顯示。

---

## 7. 自我測試

```
./gradlew :fabric:runServer -PrtmTmhookstest
```

- 會在出生點建一條直軌，然後依序跑：
  - `TrainSpawner`；
  - 預設值；
  - 倍率（直接計算，以及實際開車）；
  - 控制電源；
  - 分離、推動、移動、頂升，以及有分離時加力行也不會動；
  - NBT 存讀：車用 NBT 重新建立，分離的轉向架回到原位；
  - 裝回；
  - 跨車交換；
  - 不能上車與不轉給車：分離的轉向架空手點不會坐進駕駛座、拿鐵撬點不會進入連結模式；分離＋頂起的車點另一個轉向架、直接 `startRiding`、坐座位都被拒絕；AppleExtended 地板高度含頂升高度；裝回並降下後又能上車、能坐座位；
  - 拆車與點擊掛鉤；
  - 煉鋼停用（停用時轉爐核心不吸收液態生鐵，恢復後會吸收）。
- 結果印成 `[tmhookstest] PASS/FAIL` 行，跑完自動停止。
- 預設模型是內建的 `223-2000_M`，可以用 `-Drtm.tmhookstest.model=` 換成別的模型。

```
./gradlew :fabric:runServer -PrtmRaillayertest
```

- `RailLayer`：沿 Z 鋪 40 格沒有路基的軌道（跨區塊、分段）、在上面放車；沿 X 鋪 10 格預設軌道，再用標記在它的終點後面接一條軌道；有障礙物、不是直線、高度不同、只有一格時拒絕；`LaidRail` 的 NBT 存讀；移除（全部方塊消失、接上的軌道還在、沒有掉落物、第二次移除回傳 false、同一位置換成別的軌道時不會誤拆）；三個一般標記又沒有玩家時不再當掉。
- 結果印成 `[raillayertest] PASS/FAIL` 行，跑完自動停止。

## 8. 限制與尚未做的

- 不能上車只擋新上車的人；已經坐在檢修中車上的人不會被趕下來。
- 用戶端的控制面板讀到的燈光狀態，在沒有控制電源時也會是「關」。
- 分離的轉向架被拆（打它）時，和以前一樣會轉成拆整節車。要擋請用 `onBreak`。
- 分離的轉向架只能沿軌道推。離開軌道要用 `moveDetachedBogie`。
- 沒有「沒有支撐就掉下來」的模擬：車體停在 TM 設定的頂升高度。
- 控制電源只有旗標，沒有額外的查詢提供者。TM 依蓄電池狀態自己設定旗標。
