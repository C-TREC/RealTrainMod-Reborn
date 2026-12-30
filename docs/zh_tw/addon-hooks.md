# 附屬模組掛鉤

[附屬模組開發](addon-dev.md) ｜ [回到首頁](../../README.md)

這份文件給想用 Java 或 Kotlin 製作附屬模組的人。

有些事情光靠外部的模組很難做到，例如把轉向架從車上拆下來、把車體頂起來，或是用程式放一節車。\
所以 RTMR 準備了這些掛鉤，讓附屬模組不用自己去改 RTM 的程式碼。

列車的加速和煞車是另外一套，請見 [TrainControl](train-control.md)。

| 類別 | 可以做的事 |
|---|---|
| [`TrainSpawner`](#trainspawner放置列車) | 取得列車清單、放置列車 |
| [`BogieMaintenance`](#bogiemaintenance拆裝轉向架) | 分離、移動、裝回轉向架，頂升車體 |
| [`TrainPowerHooks`](#trainpowerhooks電源與力道) | 控制電源、調整牽引與煞車的力道 |
| [`TrainEvents`](#trainevents列車事件) | 列車放置、拆除、點擊等事件 |
| [`RtmSteelmaking`](#rtmsteelmaking停用煉鋼) | 停用 RTM 的煉鋼 |
| [`RailLayer`](#raillayer鋪設軌道) | 鋪設與移除直線軌道 |

前四個在 `tw.com.c_trec.rtmr.api.train`，`RtmSteelmaking` 在 `tw.com.c_trec.rtmr.api`，`RailLayer` 在 `tw.com.c_trec.rtmr.api.rail`。

## 使用之前

- 沒有附屬模組使用這些掛鉤時，RTM 的行為完全不變，存檔也不會多出任何東西。
- 會改變狀態的方法只在伺服器端有效。在用戶端呼叫的話，會回傳 `false`、`null`，或什麼都不做。
- 狀態會自動同步到用戶端，也會跟著車輛存檔。
- 你註冊的處理器丟出例外時，只會記錄一次，之後就略過它，不會讓遊戲崩潰。
- 想在車上存自己的資料，請用 `tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData`，命名空間填自己的模組 id。

---

## TrainSpawner：放置列車

### 取得列車清單

```java
List<TrainSpawner.TrainModelInfo> listModels(String subType)   // "EC" / "DC" / "CC" / "TC" / "Test"，null = 全部
TrainSpawner.TrainModelInfo getModel(String name)
```

依名稱排序，伺服器和用戶端都能使用。多人遊戲時，用戶端看到的是伺服器的模型。\
它只讀取設定檔，不會為了列出清單去建立模型，可以放心呼叫。

`TrainModelInfo` 的內容：

| 欄位 | 內容 |
|---|---|
| `name` | 模型名稱，也就是車輛 ResourceState 用的名稱 |
| `subType` | `EC`、`DC`、`CC`、`TC`、`Test`（設定檔的 trainType） |
| `carLength` | 兩端連結器面之間的車長，等於 `2 × trainDistance`（格） |
| `trainDistance` | 車中心到連結器面的距離（設定檔原值） |
| `bogiePos` | 兩個轉向架相對車中心的位置 `{x, y, z}`（副本）。z 是沿車身方向，第 0 格是前方、z 為正 |
| `bogieModelFile` | 第 0／1 格轉向架的模型檔（bogieModel3 的 modelFile，可能是 null） |

### 放置一節車

```java
EntityTrainBase spawnCar(Level level, String modelName, double x, double y, double z, float yaw,
                         Consumer<EntityTrainBase> beforeSpawn)
```

效果和玩家拿列車物品放車一樣，會在 (x, y, z) 下方尋找軌道，放在最近的位置上，自成一個編成。

- `yaw` 是車頭的方向，會取沿著軌道最接近的那一邊。想和玩家放車的方向一致，請傳 `-player.getYRot()`。
- `beforeSpawn` 會在車輛加進世界之前呼叫，在這裡寫入 `TrainAddonData`，第一次同步就會帶著它。不需要的話傳 null。
- 車輛的種類（電車、柴油車等）由模型決定。
- 不會檢查有沒有障礙物，也不會消耗物品，請自己先確認。

模型不存在，或是那裡沒有軌道時，會回傳 `null`。

---

## BogieMaintenance：拆裝轉向架

每節車永遠有兩個轉向架，也就是第 0 格和第 1 格，位置來自設定檔。\
分離和裝回都是以「格」為單位。

### 分離

```java
boolean detach(EntityTrainBase car, int slot)
```

列車必須先停下來（速度不超過 `STOPPED_SPEED`）。

分離之後，轉向架會留在原地，不再跟著車移動，也不會和其他轉向架連結或碰撞。\
玩家走過去可以沿著軌道慢慢推動它，每 tick 最多 0.04 格。

本來就已經分離的話，也會回傳 `true`。列車還在動，或是轉向架所在的區塊沒有載入時，回傳 `false`。

### 移動分離的轉向架

```java
boolean moveAlongRail(EntityBogie bogie, double distance)   // 沿腳下的軌道移動；正值 = 軌道本身的方向，會接到下一條軌道
boolean moveDetachedBogie(EntityBogie bogie, double x, double y, double z, float yaw)   // 放到任意位置，不需要軌道
```

只對分離的轉向架有效。`moveAlongRail` 在腳下或目的地沒有軌道時會回傳 `false`，轉向架不動。

### 裝回

```java
boolean attach(EntityTrainBase car, int slot, EntityBogie bogie)
```

那一格必須是空出來的，要裝上去的轉向架也必須是分離狀態。裝上後會自動對齊位置。

轉向架可以來自別節車。這時候兩個轉向架會交換所屬，原本屬於這一格的那個，會改屬於另一節車，仍然留在原地維持分離。轉向架資料也會一起跟著走。

要特別留意的是，RTMR 不會檢查這個轉向架適不適合這節車，也不會檢查有沒有對準。\
能不能裝由你的模組決定，要判斷距離的話可以使用下面的 `getSlotPosition`。

### 查詢

```java
Vec3 getSlotPosition(EntityTrainBase car, int slot)   // 該格轉向架應在的位置（軌道高度，不含頂升高度）
boolean isDetached(EntityTrainBase car, int slot)
boolean isDetached(EntityBogie bogie)
EntityTrainBase getCar(EntityBogie bogie)
int getSlot(EntityBogie bogie)
EntityBogie getBogie(EntityTrainBase car, int slot)
```

### 轉向架資料

```java
CompoundTag getBogieData(EntityTrainBase car, int slot, String namespace)
void setBogieData(EntityTrainBase car, int slot, String namespace, CompoundTag tag)
```

用法和 `TrainAddonData` 一樣，差別是資料跟著轉向架走，適合用來記錄輪子磨損之類的事。\
傳入 `null` 或空的 tag，會刪除那個命名空間的資料。

### 頂升車體

```java
float getLift(EntityTrainBase car)
void setLift(EntityTrainBase car, float lift)   // 伺服器端；限制在 [0, EntityTrainBase.MAX_LIFT = 8]
```

車體會升高 `lift` 格，畫面、碰撞、座位、站在車上的玩家和集電弓都會一起上去。\
已經裝著的轉向架會留在軌道上，所以可以先頂升，再把轉向架推出來。

想做出慢慢升起的效果，每 tick 設定一次新的高度就好，用戶端會自動補上中間的畫面。

### 檢修中的列車

```java
boolean isImmobilized(EntityTrainBase car)
boolean isImmobilized(Formation formation)
boolean isMountBlocked(EntityTrainBase car)   // 兩端都能用
```

只要有轉向架分離，或是車體被頂起來：

- 整個編成都不能移動，也不會惰行
- 那一節車不能上車，玩家點擊時會看到提示

已經坐在車上的人不會被趕下來，這部分需要的話請自己處理。

點擊分離的轉向架時，RTM 不會有任何動作，請用 [`TrainEvents.onInteract`](#trainevents列車事件) 決定要做什麼。

### 存檔與限制

- 分離的狀態、位置、頂升高度和轉向架資料都會跟著車輛存檔，重新載入後會回到原本的位置。
- 玩家打掉分離的轉向架時，會拆掉整節車，和一般的轉向架相同。不希望這樣的話，請用 `TrainEvents.onBreak` 擋下來。
- 車體不會因為沒有支撐而掉下來，會一直停在你設定的高度。

---

## TrainPowerHooks：電源與力道

### 控制電源

```java
boolean hasControlPower(EntityTrainBase car)                    // 預設 true；兩端都能用
void setControlPower(EntityTrainBase car, boolean powered)      // 伺服器端；整個編組
void setCarControlPower(EntityTrainBase car, boolean powered)   // 伺服器端；只有這節車
```

關閉控制電源之後：

- 車燈和車內燈會熄滅，控制面板也會顯示為關閉。原本的開關位置會保留，恢復電源後就會亮回來。
- 車門不能開關，維持原狀。
- RTM 內建的 ATS 不會運作。

列車連結或分開之後，RTMR 不會自動合併這個狀態，請由你的模組重新設定。\
電池電量之類的數值，請自己存在 `TrainAddonData`。

### 牽引與煞車的力道

```java
interface ForceFactor { float traction(EntityTrainBase controlCar); float brake(EntityTrainBase controlCar); }   // 預設 1
void registerForceFactor(ForceFactor f) / unregisterForceFactor(ForceFactor f)
float tractionFactor(EntityTrainBase controlCar)   // 所有倍率相乘，限制在 [0, MAX_TRACTION_FACTOR = 2.0]
float brakeFactor(EntityTrainBase controlCar)      // 所有倍率相乘，限制在 [0, MAX_BRAKE_FACTOR = 2.0]
```

RTM 算出加速度之後，再乘上這裡的倍率。例如輪子磨損時煞車只剩八成，就讓 `brake` 回傳 0.8。

- 好幾個模組同時註冊時會全部相乘，最後限制在 0 到 2.0 之間。
- 惰行阻力、坡道、內建 ATS 的煞車，以及各段的速度上限不受影響。
- 這兩個方法每 tick 都會對每個控制車呼叫，請先把數值算好，在這裡只負責讀取。

---

## TrainEvents：列車事件

```java
void onPlace(PlaceHandler h)        // InteractionResult onPlace(Player, ItemStack, Level, BlockPos)
void onBreak(BreakHandler h)        // boolean onBreak(Player, EntityTrainBase)
void onInteract(InteractHandler h)  // InteractionResult onInteract(Player, InteractionHand, EntityTrainBase car, EntityBogie bogie)
void onSpawned(Consumer<EntityTrainBase> c)
void onRemoved(Consumer<EntityTrainBase> c)
void unregister(Object handler)
```

| 事件 | 什麼時候 | 回傳值 |
|---|---|---|
| `onPlace` | 伺服器端，玩家拿列車物品點方塊，RTM 尋找軌道之前 | `PASS` 是照常放車，其他值則不放車，並以這個結果結束 |
| `onBreak` | 伺服器端，玩家拆車時，已經確認有編輯車輛的權限 | `true` 是不拆 |
| `onInteract` | 兩端，玩家右鍵點擊車體或轉向架，RTM 處理之前 | `PASS` 是照常處理，其他值則以這個結果結束。兩端請回傳同一種結果 |
| `onSpawned` | 伺服器端，用列車物品或 `TrainSpawner` 放車之後 | 無 |
| `onRemoved` | 伺服器端，車被拆掉時。區塊卸載不算 | 無 |

`onInteract` 的 `bogie` 是被點到的轉向架，點到車體時是 `null`。用戶端還不知道是哪節車時，`car` 也會是 `null`，請先檢查。

順帶一提，玩家按住使用鍵時，原版每 4 tick 會再送出一次互動，可以利用這一點做出長按的效果。

---

## RtmSteelmaking：停用煉鋼

```java
void disable(String modId)   // 模組初始化時呼叫一次（兩端都呼叫）；modId 會顯示在訊息和日誌裡
void enable(String modId)    // 取消這個附屬模組的停用
boolean isEnabled()          // 預設 true
String disabledBy()          // 停用的附屬模組，以逗號分隔
```

給想要自己設計煉鋼流程的模組使用。RTM 的煉鋼寫在程式裡，用資料包關不掉，所以才有這個方法。

停用期間：

- 攪拌熱生鐵不會變成鋼，溫度仍然會上升
- 不能建造新的轉爐，已經蓋好的也不會再產生鋼
- 已經煉好的鋼還是倒得出來，拆掉轉爐也一樣會退還鋼錠

生鐵、焦炭和其他機械不受影響。耐火磚、風箱之類的配方是資料包，請用自己的資料包停用。

---

## RailLayer：鋪設軌道

```java
RailLayer.LaidRail layStraight(Level level, BlockPos start, BlockPos end, RailLayer.Options options)
boolean remove(Level level, RailLayer.LaidRail rail)
boolean isPresent(Level level, RailLayer.LaidRail rail)
```

### 鋪設

等於在兩端各放一個標記，再用軌道物品建造。目前只能鋪直線。

- `start` 和 `end` 兩格都算在軌道裡，要在同一個高度，並且 X 或 Z 相同，最少 2 格。
- 軌道經過的每一格都必須是空氣或標記，只要有一格被擋住就完全不放，回傳 `null`。軌道有寬度，預設的 `1067mm_Wood` 是 3 格寬。
- 不會消耗物品，也不會發出聊天訊息。

`Options(model, ballast, ballastHeight, autoSplit)`：

| 欄位 | 內容 |
|---|---|
| `model` | 軌道模型的名稱，`null` 是 RTM 的預設（`1067mm_Wood`） |
| `ballast` | 路基的方塊，`null` 是預設（礫石），`Blocks.AIR` 則沒有路基 |
| `ballastHeight` | 路基的高度，0 以下是預設的 0.0625 |
| `autoSplit` | 跨區塊時是否分段，和軌道物品的功能相同 |

懶得一個一個填的話，`Options.defaults()` 是預設軌道，`Options.noBallast()` 是沒有路基的預設軌道。

### 移除

鋪好之後會得到 `LaidRail(start, end, cores, blocks)`，之後要移除就靠它，請用 `save()` 和 `LaidRail.load(tag)` 存進自己的資料。

`remove` 會把整條拆掉，不會掉落物品。\
那裡已經換成別的軌道時，它什麼都不會做，所以不用擔心拆錯。玩家另外接上去的軌道也不受影響。
