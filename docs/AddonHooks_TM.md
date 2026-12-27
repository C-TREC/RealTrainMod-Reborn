# Add-on Hooks in RealTrainMod:Reborn

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

---

## 繁體中文

這份文件給想用 Java 或 Kotlin 製作附屬模組的人。

有些事情光靠外部的模組很難做到，例如把轉向架從車上拆下來、把車體頂起來，或是用程式放一節車。\
所以 RTMR 準備了這些掛鉤，讓附屬模組不用自己去改 RTM 的程式碼。

列車的加速和煞車是另外一套，請見 [TrainControl](TrainControl.md#繁體中文)。

| 類別 | 可以做的事 |
|---|---|
| [`TrainSpawner`](#trainspawner放置列車) | 取得列車清單、放置列車 |
| [`BogieMaintenance`](#bogiemaintenance拆裝轉向架) | 分離、移動、裝回轉向架，頂升車體 |
| [`TrainPowerHooks`](#trainpowerhooks電源與力道) | 控制電源、調整牽引與煞車的力道 |
| [`TrainEvents`](#trainevents列車事件) | 列車放置、拆除、點擊等事件 |
| [`RtmSteelmaking`](#rtmsteelmaking停用煉鋼) | 停用 RTM 的煉鋼 |
| [`RailLayer`](#raillayer鋪設軌道) | 鋪設與移除直線軌道 |

前四個在 `tw.com.c_trec.rtmr.api.train`，`RtmSteelmaking` 在 `tw.com.c_trec.rtmr.api`，`RailLayer` 在 `tw.com.c_trec.rtmr.api.rail`。

### 使用之前

- 沒有附屬模組使用這些掛鉤時，RTM 的行為完全不變，存檔也不會多出任何東西。
- 會改變狀態的方法只在伺服器端有效。在用戶端呼叫的話，會回傳 `false`、`null`，或什麼都不做。
- 狀態會自動同步到用戶端，也會跟著車輛存檔。
- 你註冊的處理器丟出例外時，只會記錄一次，之後就略過它，不會讓遊戲崩潰。
- 想在車上存自己的資料，請用 `tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData`，命名空間填自己的模組 id。

---

### TrainSpawner：放置列車

#### 取得列車清單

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

#### 放置一節車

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

### BogieMaintenance：拆裝轉向架

每節車永遠有兩個轉向架，也就是第 0 格和第 1 格，位置來自設定檔。\
分離和裝回都是以「格」為單位。

#### 分離

```java
boolean detach(EntityTrainBase car, int slot)
```

列車必須先停下來（速度不超過 `STOPPED_SPEED`）。

分離之後，轉向架會留在原地，不再跟著車移動，也不會和其他轉向架連結或碰撞。\
玩家走過去可以沿著軌道慢慢推動它，每 tick 最多 0.04 格。

本來就已經分離的話，也會回傳 `true`。列車還在動，或是轉向架所在的區塊沒有載入時，回傳 `false`。

#### 移動分離的轉向架

```java
boolean moveAlongRail(EntityBogie bogie, double distance)   // 沿腳下的軌道移動；正值 = 軌道本身的方向，會接到下一條軌道
boolean moveDetachedBogie(EntityBogie bogie, double x, double y, double z, float yaw)   // 放到任意位置，不需要軌道
```

只對分離的轉向架有效。`moveAlongRail` 在腳下或目的地沒有軌道時會回傳 `false`，轉向架不動。

#### 裝回

```java
boolean attach(EntityTrainBase car, int slot, EntityBogie bogie)
```

那一格必須是空出來的，要裝上去的轉向架也必須是分離狀態。裝上後會自動對齊位置。

轉向架可以來自別節車。這時候兩個轉向架會交換所屬，原本屬於這一格的那個，會改屬於另一節車，仍然留在原地維持分離。轉向架資料也會一起跟著走。

要特別留意的是，RTMR 不會檢查這個轉向架適不適合這節車，也不會檢查有沒有對準。\
能不能裝由你的模組決定，要判斷距離的話可以使用下面的 `getSlotPosition`。

#### 查詢

```java
Vec3 getSlotPosition(EntityTrainBase car, int slot)   // 該格轉向架應在的位置（軌道高度，不含頂升高度）
boolean isDetached(EntityTrainBase car, int slot)
boolean isDetached(EntityBogie bogie)
EntityTrainBase getCar(EntityBogie bogie)
int getSlot(EntityBogie bogie)
EntityBogie getBogie(EntityTrainBase car, int slot)
```

#### 轉向架資料

```java
CompoundTag getBogieData(EntityTrainBase car, int slot, String namespace)
void setBogieData(EntityTrainBase car, int slot, String namespace, CompoundTag tag)
```

用法和 `TrainAddonData` 一樣，差別是資料跟著轉向架走，適合用來記錄輪子磨損之類的事。\
傳入 `null` 或空的 tag，會刪除那個命名空間的資料。

#### 頂升車體

```java
float getLift(EntityTrainBase car)
void setLift(EntityTrainBase car, float lift)   // 伺服器端；限制在 [0, EntityTrainBase.MAX_LIFT = 8]
```

車體會升高 `lift` 格，畫面、碰撞、座位、站在車上的玩家和集電弓都會一起上去。\
已經裝著的轉向架會留在軌道上，所以可以先頂升，再把轉向架推出來。

想做出慢慢升起的效果，每 tick 設定一次新的高度就好，用戶端會自動補上中間的畫面。

#### 檢修中的列車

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

#### 存檔與限制

- 分離的狀態、位置、頂升高度和轉向架資料都會跟著車輛存檔，重新載入後會回到原本的位置。
- 玩家打掉分離的轉向架時，會拆掉整節車，和一般的轉向架相同。不希望這樣的話，請用 `TrainEvents.onBreak` 擋下來。
- 車體不會因為沒有支撐而掉下來，會一直停在你設定的高度。

---

### TrainPowerHooks：電源與力道

#### 控制電源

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

#### 牽引與煞車的力道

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

### TrainEvents：列車事件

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

### RtmSteelmaking：停用煉鋼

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

### RailLayer：鋪設軌道

```java
RailLayer.LaidRail layStraight(Level level, BlockPos start, BlockPos end, RailLayer.Options options)
boolean remove(Level level, RailLayer.LaidRail rail)
boolean isPresent(Level level, RailLayer.LaidRail rail)
```

#### 鋪設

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

#### 移除

鋪好之後會得到 `LaidRail(start, end, cores, blocks)`，之後要移除就靠它，請用 `save()` 和 `LaidRail.load(tag)` 存進自己的資料。

`remove` 會把整條拆掉，不會掉落物品。\
那裡已經換成別的軌道時，它什麼都不會做，所以不用擔心拆錯。玩家另外接上去的軌道也不受影響。

---

## 日本語

このドキュメントは、Java や Kotlin でアドオン Mod を作りたい方に向けたものです。

台車を車両から外す、車体を持ち上げる、プログラムから車両を 1 両置く。こうしたことは、外部の Mod だけではなかなか実現できません。\
そこで RTMR にフックを用意しました。アドオン Mod の側で RTM のコードを書き換える必要はありません。

列車の加速とブレーキは別の仕組みです。[TrainControl](TrainControl.md#日本語) をご覧ください。

| クラス | できること |
|---|---|
| [`TrainSpawner`](#trainspawner列車を置く) | 列車の一覧の取得、列車の設置 |
| [`BogieMaintenance`](#bogiemaintenance台車の着脱) | 台車の分離、移動、取り付け、車体のジャッキアップ |
| [`TrainPowerHooks`](#trainpowerhooks電源と力の強さ) | 電源の制御、力行とブレーキの強さの調整 |
| [`TrainEvents`](#trainevents列車のイベント) | 列車の設置、撤去、クリックなどのイベント |
| [`RtmSteelmaking`](#rtmsteelmaking製鋼を無効にする) | RTM の製鋼の無効化 |
| [`RailLayer`](#raillayerレールを敷く) | 直線レールの敷設と撤去 |

最初の 4 つは `tw.com.c_trec.rtmr.api.train`、`RtmSteelmaking` は `tw.com.c_trec.rtmr.api`、`RailLayer` は `tw.com.c_trec.rtmr.api.rail` にあります。

### 使う前に

- これらのフックを使うアドオン Mod がなければ、RTM の動作はまったく変わらず、セーブデータにも何も増えません。
- 状態を変えるメソッドは、サーバー側でだけ有効です。クライアント側で呼ぶと、`false` か `null` を返すか、何もしません。
- 状態は自動でクライアントに同期され、車両と一緒にセーブされます。
- 登録したハンドラーが例外を投げたときは、一度だけ記録し、それ以降は飛ばします。ゲームがクラッシュすることはありません。
- 車両に自分のデータを保存したいときは、`tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData` を使ってください。名前空間には自分の Mod の id を指定します。

---

### TrainSpawner：列車を置く

#### 列車の一覧を取得する

```java
List<TrainSpawner.TrainModelInfo> listModels(String subType)   // "EC" / "DC" / "CC" / "TC" / "Test"、null = すべて
TrainSpawner.TrainModelInfo getModel(String name)
```

名前順に並び、サーバーとクライアントの両方で使えます。マルチプレイでは、クライアントから見えるのはサーバーのモデルです。\
設定ファイルを読むだけで、一覧のためにモデルを作ることはないので、気軽に呼べます。

`TrainModelInfo` の内容：

| フィールド | 内容 |
|---|---|
| `name` | モデル名。車両の ResourceState で使う名前です |
| `subType` | `EC`、`DC`、`CC`、`TC`、`Test`（設定ファイルの trainType） |
| `carLength` | 両端の連結面の間の車両長。`2 × trainDistance` に等しい（ブロック） |
| `trainDistance` | 車両の中心から連結面までの距離（設定ファイルの値のまま） |
| `bogiePos` | 車両の中心から見た 2 つの台車の位置 `{x, y, z}`（コピー）。z は車体に沿った方向で、スロット 0 が前側、z は正 |
| `bogieModelFile` | スロット 0／1 の台車のモデルファイル（bogieModel3 の modelFile。null のこともあります） |

#### 車両を 1 両置く

```java
EntityTrainBase spawnCar(Level level, String modelName, double x, double y, double z, float yaw,
                         Consumer<EntityTrainBase> beforeSpawn)
```

プレイヤーが列車アイテムで置いたときと同じ結果になります。(x, y, z) の下にある線路を探して最も近い位置に置き、その 1 両で 1 つの編成になります。

- `yaw` は車両の前側の向きです。線路に沿った 2 つの向きのうち、近いほうになります。プレイヤーが置いたときと同じ向きにするには、`-player.getYRot()` を渡してください。
- `beforeSpawn` は、車両がワールドに加わる前に呼ばれます。ここで `TrainAddonData` に書き込むと、最初の同期からそのデータが含まれます。不要なら null を渡してください。
- 車両の種類（電車、気動車など）はモデルで決まります。
- 障害物の確認も、アイテムの消費もしません。先に自分で確認してください。

モデルが存在しないときや、そこに線路がないときは、`null` を返します。

---

### BogieMaintenance：台車の着脱

どの車両にも、必ず 2 つの台車があります。スロット 0 とスロット 1 で、位置は設定ファイルで決まります。\
分離も取り付けも、この「スロット」単位で行います。

#### 分離する

```java
boolean detach(EntityTrainBase car, int slot)
```

列車は先に止まっている必要があります（速度が `STOPPED_SPEED` 以下）。

分離した台車はその場に残り、車両と一緒には動かなくなります。ほかの台車と連結したり、ぶつかったりもしません。\
プレイヤーが歩いて押すと、線路に沿ってゆっくり動かせます。1 tick に最大 0.04 ブロックです。

すでに分離している場合も `true` を返します。列車が動いているときや、台車のあるチャンクが読み込まれていないときは `false` を返します。

#### 分離した台車を動かす

```java
boolean moveAlongRail(EntityBogie bogie, double distance)   // 足元の線路に沿って動かす。正の値 = 線路自体の向き。次の線路にも続けて進む
boolean moveDetachedBogie(EntityBogie bogie, double x, double y, double z, float yaw)   // 任意の位置に置く。線路は不要
```

分離した台車にだけ有効です。`moveAlongRail` は、足元か行き先に線路がないと `false` を返し、台車は動きません。

#### 取り付ける

```java
boolean attach(EntityTrainBase car, int slot, EntityBogie bogie)
```

そのスロットが空いていて、取り付ける台車も分離した状態でなければなりません。取り付けると、位置は自動で合います。

台車は別の車両のものでもかまいません。その場合、2 つの台車の所属が入れ替わります。もともとこのスロットのものだった台車は、もう一方の車両のものになり、分離したままその場に残ります。台車のデータも台車と一緒に移ります。

特に注意してほしいのは、その台車がこの車両に合うかどうかも、位置が合っているかどうかも、RTMR は確認しないことです。\
取り付けてよいかどうかは、アドオン Mod の側で決めてください。距離を調べるには、下の `getSlotPosition` を使えます。

#### 調べる

```java
Vec3 getSlotPosition(EntityTrainBase car, int slot)   // そのスロットの台車があるべき位置（線路の高さ。ジャッキアップの高さは含まない）
boolean isDetached(EntityTrainBase car, int slot)
boolean isDetached(EntityBogie bogie)
EntityTrainBase getCar(EntityBogie bogie)
int getSlot(EntityBogie bogie)
EntityBogie getBogie(EntityTrainBase car, int slot)
```

#### 台車のデータ

```java
CompoundTag getBogieData(EntityTrainBase car, int slot, String namespace)
void setBogieData(EntityTrainBase car, int slot, String namespace, CompoundTag tag)
```

使い方は `TrainAddonData` と同じです。違うのはデータが台車に付いて回ることで、車輪の摩耗のような記録に向いています。\
`null` か空の tag を渡すと、その名前空間のデータを削除します。

#### 車体をジャッキアップする

```java
float getLift(EntityTrainBase car)
void setLift(EntityTrainBase car, float lift)   // サーバー側。[0, EntityTrainBase.MAX_LIFT = 8] の範囲に制限
```

車体が `lift` ブロック上がります。見た目、当たり判定、座席、車両の上に立っているプレイヤー、パンタグラフも一緒に上がります。\
取り付けたままの台車は線路に残るので、先に持ち上げてから台車を押し出すこともできます。

ゆっくり上がっていくように見せたいときは、毎 tick 新しい高さを設定するだけです。間の動きはクライアントが自動で補います。

#### 検修中の列車

```java
boolean isImmobilized(EntityTrainBase car)
boolean isImmobilized(Formation formation)
boolean isMountBlocked(EntityTrainBase car)   // 両側で使える
```

台車が 1 つでも分離しているか、車体が持ち上がっている間は、次のようになります。

- 編成全体が動けず、惰行もしません
- その車両には乗れません。プレイヤーがクリックするとメッセージが出ます

すでに座っている人が降ろされることはありません。必要であれば、アドオン Mod の側で処理してください。

分離した台車をクリックしても、RTM は何もしません。何をするかは [`TrainEvents.onInteract`](#trainevents列車のイベント) で決めてください。

#### セーブと制限

- 分離の状態、位置、ジャッキアップの高さ、台車のデータは、すべて車両と一緒にセーブされます。読み込み直すと元の位置に戻ります。
- 分離した台車をプレイヤーが壊すと、普通の台車と同じく、車両ごと撤去されます。そうしたくない場合は、`TrainEvents.onBreak` で止めてください。
- 支えがなくても車体は落ちません。設定した高さにとどまり続けます。

---

### TrainPowerHooks：電源と力の強さ

#### 電源を制御する

```java
boolean hasControlPower(EntityTrainBase car)                    // 既定は true。両側で使える
void setControlPower(EntityTrainBase car, boolean powered)      // サーバー側。編成全体
void setCarControlPower(EntityTrainBase car, boolean powered)   // サーバー側。この車両だけ
```

制御電源を切ると、次のようになります。

- 車両のライトと車内灯が消え、コントロールパネルでもオフの表示になります。スイッチの位置は残るので、電源を戻すとまた点きます。
- ドアは開閉できず、そのままの状態になります。
- RTM 内蔵の ATS は動きません。

列車を連結したり切り離したりしても、RTMR がこの状態を自動でそろえることはありません。アドオン Mod の側で設定し直してください。\
バッテリー残量のような値は、自分で `TrainAddonData` に保存してください。

#### 力行とブレーキの強さ

```java
interface ForceFactor { float traction(EntityTrainBase controlCar); float brake(EntityTrainBase controlCar); }   // 既定は 1
void registerForceFactor(ForceFactor f) / unregisterForceFactor(ForceFactor f)
float tractionFactor(EntityTrainBase controlCar)   // すべての倍率の積。[0, MAX_TRACTION_FACTOR = 2.0] の範囲に制限
float brakeFactor(EntityTrainBase controlCar)      // すべての倍率の積。[0, MAX_BRAKE_FACTOR = 2.0] の範囲に制限
```

RTM が計算した加速度に、ここの倍率を掛けます。たとえば、車輪が摩耗してブレーキが 8 割しか効かないようにするには、`brake` で 0.8 を返します。

- 複数の Mod が登録しているときは、すべてを掛け合わせ、最後に 0 から 2.0 の範囲に収めます。
- 惰行の抵抗、勾配、内蔵 ATS のブレーキ、各ノッチの速度上限には影響しません。
- この 2 つのメソッドは、毎 tick、すべての制御車に対して呼ばれます。値は先に計算しておき、ここでは読むだけにしてください。

---

### TrainEvents：列車のイベント

```java
void onPlace(PlaceHandler h)        // InteractionResult onPlace(Player, ItemStack, Level, BlockPos)
void onBreak(BreakHandler h)        // boolean onBreak(Player, EntityTrainBase)
void onInteract(InteractHandler h)  // InteractionResult onInteract(Player, InteractionHand, EntityTrainBase car, EntityBogie bogie)
void onSpawned(Consumer<EntityTrainBase> c)
void onRemoved(Consumer<EntityTrainBase> c)
void unregister(Object handler)
```

| イベント | いつ | 戻り値 |
|---|---|---|
| `onPlace` | サーバー側。プレイヤーが列車アイテムでブロックをクリックし、RTM が線路を探す前 | `PASS` ならいつもどおり設置。それ以外なら設置せず、その結果で終わります |
| `onBreak` | サーバー側。プレイヤーが車両を撤去するとき。車両を編集する権限は確認済みです | `true` なら撤去しません |
| `onInteract` | 両側。プレイヤーが車体か台車を右クリックし、RTM が処理する前 | `PASS` ならいつもどおり処理。それ以外なら、その結果で終わります。両側で同じ種類の結果を返してください |
| `onSpawned` | サーバー側。列車アイテムか `TrainSpawner` で車両を置いたあと | なし |
| `onRemoved` | サーバー側。車両が撤去されるとき。チャンクのアンロードは含みません | なし |

`onInteract` の `bogie` はクリックされた台車で、車体をクリックしたときは `null` です。どの車両かがクライアントでまだ分かっていないときは `car` も `null` になるので、先に確認してください。

ちなみに、プレイヤーが使用キーを押し続けている間、バニラは 4 tick ごとに操作を送り直します。これを利用すれば、長押しの操作も作れます。

---

### RtmSteelmaking：製鋼を無効にする

```java
void disable(String modId)   // Mod の初期化時に一度呼ぶ（両側で呼ぶ）。modId はメッセージとログに表示される
void enable(String modId)    // このアドオン Mod による無効化を取り消す
boolean isEnabled()          // 既定は true
String disabledBy()          // 無効にしているアドオン Mod。カンマ区切り
```

製鋼の流れを自分で作りたい Mod のためのものです。RTM の製鋼はプログラムに書かれていて、データパックでは止められないため、このメソッドを用意しました。

無効の間は、次のようになります。

- 熱い銑鉄をかき混ぜても鋼になりません。温度は上がります
- 新しい転炉は作れません。すでにある転炉も、鋼を作らなくなります
- できあがっている鋼は取り出せます。転炉を壊したときも、これまでどおり鋼のインゴットが戻ります

銑鉄、コークス、そのほかの機械には影響しません。耐火レンガやふいごなどのレシピはデータパックなので、自分のデータパックで無効にしてください。

---

### RailLayer：レールを敷く

```java
RailLayer.LaidRail layStraight(Level level, BlockPos start, BlockPos end, RailLayer.Options options)
boolean remove(Level level, RailLayer.LaidRail rail)
boolean isPresent(Level level, RailLayer.LaidRail rail)
```

#### 敷設する

両端にマーカーを 1 つずつ置き、レールアイテムで敷いたのと同じ結果になります。今のところ直線だけです。

- `start` と `end` のブロックもレールに含まれます。同じ高さで、X か Z が同じでなければならず、長さは最低 2 ブロックです。
- レールが通るブロックは、すべて空気かマーカーである必要があります。1 つでもふさがっていると何も置かず、`null` を返します。レールには幅があり、既定の `1067mm_Wood` は 3 ブロック幅です。
- アイテムは消費せず、チャットのメッセージも出しません。

`Options(model, ballast, ballastHeight, autoSplit)`：

| フィールド | 内容 |
|---|---|
| `model` | レールモデルの名前。`null` なら RTM の既定（`1067mm_Wood`） |
| `ballast` | 道床のブロック。`null` なら既定（砂利）、`Blocks.AIR` なら道床なし |
| `ballastHeight` | 道床の高さ。0 以下なら既定の 0.0625 |
| `autoSplit` | チャンクをまたぐときに分割するかどうか。レールアイテムの機能と同じです |

1 つずつ書くのが面倒なら、`Options.defaults()` が既定のレール、`Options.noBallast()` が道床なしの既定のレールです。

#### 撤去する

敷設すると `LaidRail(start, end, cores, blocks)` が返ります。あとで撤去するときに必要なので、`save()` と `LaidRail.load(tag)` を使って自分のデータに保存しておいてください。

`remove` はその 1 本をまるごと撤去します。アイテムは落ちません。\
その場所が別のレールに置き換わっていれば何もしないので、間違えて壊す心配はありません。プレイヤーがあとからつないだレールにも影響しません。

---

## English

This document is for people who want to make an add-on mod in Java or Kotlin.

Some things are hard to do from another mod alone, such as taking a bogie off a car, jacking up a car body, or placing a car from code.\
So RTMR provides these hooks, and add-on mods don't have to change RTM's code themselves.

Accelerating and braking a train is a separate system; see [TrainControl](TrainControl.md#english).

| Class | What it can do |
|---|---|
| [`TrainSpawner`](#trainspawner-placing-trains) | Get the list of trains, place trains |
| [`BogieMaintenance`](#bogiemaintenance-removing-and-refitting-bogies) | Detach, move and reattach bogies, jack up the car body |
| [`TrainPowerHooks`](#trainpowerhooks-power-and-force) | Control the power, adjust the force of traction and braking |
| [`TrainEvents`](#trainevents-train-events) | Events for trains being placed, broken, clicked and so on |
| [`RtmSteelmaking`](#rtmsteelmaking-disabling-steelmaking) | Disable RTM's steelmaking |
| [`RailLayer`](#raillayer-laying-track) | Lay and remove straight track |

The first four are in `tw.com.c_trec.rtmr.api.train`, `RtmSteelmaking` is in `tw.com.c_trec.rtmr.api`, and `RailLayer` is in `tw.com.c_trec.rtmr.api.rail`.

### Before you use them

- When no add-on mod uses these hooks, RTM behaves exactly as before, and nothing extra goes into the save.
- Methods that change the state only work on the server. Called on the client, they return `false` or `null`, or do nothing.
- The state is synced to clients automatically and saved with the vehicle.
- If a handler you registered throws an exception, it's logged once and the handler is skipped from then on. It won't crash the game.
- To store your own data on a car, use `tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData`, with your mod id as the namespace.

---

### TrainSpawner: placing trains

#### Getting the list of trains

```java
List<TrainSpawner.TrainModelInfo> listModels(String subType)   // "EC" / "DC" / "CC" / "TC" / "Test", null = all
TrainSpawner.TrainModelInfo getModel(String name)
```

The list is sorted by name and works on both the server and the client. In multiplayer, the client sees the models of the server.\
It only reads the configs and doesn't build any models to make the list, so you can call it without worry.

What's in `TrainModelInfo`:

| Field | Contents |
|---|---|
| `name` | The model name, which is the name used by the vehicle's ResourceState |
| `subType` | `EC`, `DC`, `CC`, `TC`, `Test` (trainType in the config) |
| `carLength` | The length of the car between the coupler faces at both ends, equal to `2 × trainDistance` (blocks) |
| `trainDistance` | The distance from the center of the car to the coupler face (the value from the config) |
| `bogiePos` | The positions of the two bogies relative to the center of the car, `{x, y, z}` (a copy). z runs along the car body; slot 0 is the front, where z is positive |
| `bogieModelFile` | The model files of the bogies in slots 0 and 1 (modelFile of bogieModel3, may be null) |

#### Placing a car

```java
EntityTrainBase spawnCar(Level level, String modelName, double x, double y, double z, float yaw,
                         Consumer<EntityTrainBase> beforeSpawn)
```

This does the same as a player placing a car with a train item. It looks for track below (x, y, z), puts the car at the nearest position on it, and the car becomes a formation of its own.

- `yaw` is the direction the front of the car faces. The closer of the two directions along the track is used. To match the direction of a car placed by a player, pass `-player.getYRot()`.
- `beforeSpawn` is called before the car is added to the world. Write your `TrainAddonData` here and it's included in the very first sync. Pass null if you don't need it.
- The kind of vehicle (electric car, diesel car and so on) is decided by the model.
- It doesn't check for obstacles and doesn't use up an item. Please check those yourself first.

If the model doesn't exist or there's no track there, it returns `null`.

---

### BogieMaintenance: removing and refitting bogies

Every car always has two bogies, in slot 0 and slot 1. Their positions come from the config.\
Detaching and reattaching both work by slot.

#### Detaching

```java
boolean detach(EntityTrainBase car, int slot)
```

The train must have stopped first (its speed must not be above `STOPPED_SPEED`).

Once detached, the bogie stays where it is. It no longer moves with the car, and no longer couples or collides with other bogies.\
Players can walk up to it and slowly push it along the track, at most 0.04 blocks per tick.

If the bogie was already detached, this also returns `true`. If the train is still moving or the chunk the bogie is in isn't loaded, it returns `false`.

#### Moving a detached bogie

```java
boolean moveAlongRail(EntityBogie bogie, double distance)   // moves along the track under it; positive = the direction of the track itself, continuing onto the next track
boolean moveDetachedBogie(EntityBogie bogie, double x, double y, double z, float yaw)   // puts it anywhere, no track needed
```

These only work on detached bogies. If there's no track under the bogie or at the destination, `moveAlongRail` returns `false` and the bogie doesn't move.

#### Reattaching

```java
boolean attach(EntityTrainBase car, int slot, EntityBogie bogie)
```

The slot must be empty, and the bogie you're fitting must be detached. Once fitted, it's lined up automatically.

The bogie can come from another car. In that case the two bogies swap owners: the one that belonged to this slot now belongs to the other car, and stays where it is, still detached. The bogie data goes along with each bogie.

Please note that RTMR doesn't check whether the bogie suits the car, or whether it's lined up.\
Whether it can be fitted is for your mod to decide. If you want to check the distance, use `getSlotPosition` below.

#### Looking things up

```java
Vec3 getSlotPosition(EntityTrainBase car, int slot)   // where the bogie of this slot belongs (at track height, without the lift)
boolean isDetached(EntityTrainBase car, int slot)
boolean isDetached(EntityBogie bogie)
EntityTrainBase getCar(EntityBogie bogie)
int getSlot(EntityBogie bogie)
EntityBogie getBogie(EntityTrainBase car, int slot)
```

#### Bogie data

```java
CompoundTag getBogieData(EntityTrainBase car, int slot, String namespace)
void setBogieData(EntityTrainBase car, int slot, String namespace, CompoundTag tag)
```

This is used just like `TrainAddonData`, except that the data goes with the bogie. It's a good place to record things like wheel wear.\
Passing `null` or an empty tag deletes the data of that namespace.

#### Jacking up the car body

```java
float getLift(EntityTrainBase car)
void setLift(EntityTrainBase car, float lift)   // server side; limited to [0, EntityTrainBase.MAX_LIFT = 8]
```

The car body rises by `lift` blocks. What you see, the collision, the seats, players standing on the car and the pantographs all go up with it.\
Bogies that are still attached stay on the track, so you can jack up the car first and then push the bogies out.

If you want it to rise slowly, just set a new height every tick. The client fills in the motion in between.

#### Trains under maintenance

```java
boolean isImmobilized(EntityTrainBase car)
boolean isImmobilized(Formation formation)
boolean isMountBlocked(EntityTrainBase car)   // works on both sides
```

As soon as a bogie is detached or a car body is jacked up:

- The whole formation can't move, and doesn't coast either
- Nobody can get on that car, and players who click it see a message

People who are already sitting in the car aren't made to get off. If you need that, please handle it yourself.

When a detached bogie is clicked, RTM does nothing. Use [`TrainEvents.onInteract`](#trainevents-train-events) to decide what should happen.

#### Saving and limits

- Whether a bogie is detached, its position, the lift height and the bogie data are all saved with the vehicle. After loading, everything is back where it was.
- If a player breaks a detached bogie, the whole car is removed, the same as with a normal bogie. If you don't want that, block it with `TrainEvents.onBreak`.
- A car body doesn't fall when nothing is holding it up. It stays at the height you set.

---

### TrainPowerHooks: power and force

#### Control power

```java
boolean hasControlPower(EntityTrainBase car)                    // true by default; works on both sides
void setControlPower(EntityTrainBase car, boolean powered)      // server side; the whole formation
void setCarControlPower(EntityTrainBase car, boolean powered)   // server side; only this car
```

After control power is turned off:

- The train's lights and interior lights go out, and the control panel shows them as off too. The original switch positions are kept, so they come back on when power returns.
- The doors can't be opened or closed and stay as they are.
- RTM's built-in ATS doesn't work.

RTMR doesn't merge this state automatically after trains are coupled or separated. Please set it again from your mod.\
Keep values such as the battery charge in `TrainAddonData` yourself.

#### Force of traction and braking

```java
interface ForceFactor { float traction(EntityTrainBase controlCar); float brake(EntityTrainBase controlCar); }   // 1 by default
void registerForceFactor(ForceFactor f) / unregisterForceFactor(ForceFactor f)
float tractionFactor(EntityTrainBase controlCar)   // all factors multiplied together, limited to [0, MAX_TRACTION_FACTOR = 2.0]
float brakeFactor(EntityTrainBase controlCar)      // all factors multiplied together, limited to [0, MAX_BRAKE_FACTOR = 2.0]
```

After RTM has worked out the acceleration, it's multiplied by the factor given here. For example, if worn wheels leave only 80% of the braking force, have `brake` return 0.8.

- If several mods register at the same time, all their factors are multiplied together, and the result is limited to between 0 and 2.0.
- Coasting resistance, gradients, the braking of the built-in ATS and the speed limit of each notch aren't affected.
- Both methods are called every tick for every control car. Please work out the values beforehand and only read them here.

---

### TrainEvents: train events

```java
void onPlace(PlaceHandler h)        // InteractionResult onPlace(Player, ItemStack, Level, BlockPos)
void onBreak(BreakHandler h)        // boolean onBreak(Player, EntityTrainBase)
void onInteract(InteractHandler h)  // InteractionResult onInteract(Player, InteractionHand, EntityTrainBase car, EntityBogie bogie)
void onSpawned(Consumer<EntityTrainBase> c)
void onRemoved(Consumer<EntityTrainBase> c)
void unregister(Object handler)
```

| Event | When | Return value |
|---|---|---|
| `onPlace` | Server side, when a player clicks a block with a train item, before RTM looks for track | `PASS` places the car as usual. Any other value doesn't place it and ends with that result |
| `onBreak` | Server side, when a player breaks a car and has already been confirmed to have permission to edit vehicles | `true` keeps the car |
| `onInteract` | Both sides, when a player right-clicks a car body or a bogie, before RTM handles it | `PASS` carries on as usual. Any other value ends with that result. Please return the same kind of result on both sides |
| `onSpawned` | Server side, after a car is placed with a train item or `TrainSpawner` | None |
| `onRemoved` | Server side, when a car is broken. Unloading a chunk doesn't count | None |

In `onInteract`, `bogie` is the bogie that was clicked, or `null` if it was the car body. If the client doesn't know yet which car it is, `car` is `null` too, so please check first.

By the way, while a player holds the use key, vanilla sends another interaction every 4 ticks. You can use that to make something that reacts to a long press.

---

### RtmSteelmaking: disabling steelmaking

```java
void disable(String modId)   // call once when your mod initializes (on both sides); modId is shown in messages and the log
void enable(String modId)    // undoes disable() for this add-on mod
boolean isEnabled()          // true by default
String disabledBy()          // the add-on mods that disabled it, separated by commas
```

This is for mods that want to design their own steelmaking process. RTM's steelmaking is written in code and can't be turned off with a data pack, which is why this method exists.

While it's disabled:

- Stirring hot pig iron doesn't turn it into steel. The temperature still rises
- New converters can't be built, and existing ones don't make any more steel
- Steel that's already made can still be poured out, and breaking a converter still gives the steel ingots back

Pig iron, coke and other machines aren't affected. The recipes for fire bricks, bellows and so on are in the data pack, so disable them with your own data pack.

---

### RailLayer: laying track

```java
RailLayer.LaidRail layStraight(Level level, BlockPos start, BlockPos end, RailLayer.Options options)
boolean remove(Level level, RailLayer.LaidRail rail)
boolean isPresent(Level level, RailLayer.LaidRail rail)
```

#### Laying

This is the same as putting a marker at each end and building with a rail item. For now, it can only lay straight track.

- `start` and `end` are both part of the track. They must be at the same height and have the same X or Z, with a length of at least 2 blocks.
- Every block the track passes through must be air or a marker. If even one is blocked, nothing is placed and `null` is returned. Track has a width: the default `1067mm_Wood` is 3 blocks wide.
- No items are used up, and no chat messages are sent.

`Options(model, ballast, ballastHeight, autoSplit)`:

| Field | Contents |
|---|---|
| `model` | The name of the rail model. `null` is RTM's default (`1067mm_Wood`) |
| `ballast` | The block for the roadbed. `null` is the default (gravel), and `Blocks.AIR` means no roadbed |
| `ballastHeight` | The height of the roadbed. 0 or less is the default, 0.0625 |
| `autoSplit` | Whether to split the track into sections across chunks, the same as the rail item's option |

If you'd rather not fill them in one by one, `Options.defaults()` is the default track, and `Options.noBallast()` is the default track without a roadbed.

#### Removing

After laying track you get a `LaidRail(start, end, cores, blocks)`. You need it to remove the track later, so save it in your own data with `save()` and `LaidRail.load(tag)`.

`remove` takes out the whole piece of track and drops no items.\
If different track is there by now, it does nothing, so you don't have to worry about removing the wrong one. Track that players connected to it isn't affected either.
