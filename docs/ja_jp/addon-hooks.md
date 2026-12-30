# アドオン Mod 用フック

[アドオン Mod の開発](addon-dev.md) ｜ [ホームに戻る](../../README.ja.md)

このドキュメントは、Java や Kotlin でアドオン Mod を作りたい方に向けたものです。

台車を車両から外す、車体を持ち上げる、プログラムから車両を 1 両置く。こうしたことは、外部の Mod だけではなかなか実現できません。\
そこで RTMR にフックを用意しました。アドオン Mod の側で RTM のコードを書き換える必要はありません。

列車の加速とブレーキは別の仕組みです。[TrainControl](train-control.md) をご覧ください。

| クラス | できること |
|---|---|
| [`TrainSpawner`](#trainspawner列車を置く) | 列車の一覧の取得、列車の設置 |
| [`BogieMaintenance`](#bogiemaintenance台車の着脱) | 台車の分離、移動、取り付け、車体のジャッキアップ |
| [`TrainPowerHooks`](#trainpowerhooks電源と力の強さ) | 電源の制御、力行とブレーキの強さの調整 |
| [`TrainEvents`](#trainevents列車のイベント) | 列車の設置、撤去、クリックなどのイベント |
| [`RtmSteelmaking`](#rtmsteelmaking製鋼を無効にする) | RTM の製鋼の無効化 |
| [`RailLayer`](#raillayerレールを敷く) | 直線レールの敷設と撤去 |

最初の 4 つは `tw.com.c_trec.rtmr.api.train`、`RtmSteelmaking` は `tw.com.c_trec.rtmr.api`、`RailLayer` は `tw.com.c_trec.rtmr.api.rail` にあります。

## 使う前に

- これらのフックを使うアドオン Mod がなければ、RTM の動作はまったく変わらず、セーブデータにも何も増えません。
- 状態を変えるメソッドは、サーバー側でだけ有効です。クライアント側で呼ぶと、`false` か `null` を返すか、何もしません。
- 状態は自動でクライアントに同期され、車両と一緒にセーブされます。
- 登録したハンドラーが例外を投げたときは、一度だけ記録し、それ以降は飛ばします。ゲームがクラッシュすることはありません。
- 車両に自分のデータを保存したいときは、`tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData` を使ってください。名前空間には自分の Mod の id を指定します。

---

## TrainSpawner：列車を置く

### 列車の一覧を取得する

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

### 車両を 1 両置く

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

## BogieMaintenance：台車の着脱

どの車両にも、必ず 2 つの台車があります。スロット 0 とスロット 1 で、位置は設定ファイルで決まります。\
分離も取り付けも、この「スロット」単位で行います。

### 分離する

```java
boolean detach(EntityTrainBase car, int slot)
```

列車は先に止まっている必要があります（速度が `STOPPED_SPEED` 以下）。

分離した台車はその場に残り、車両と一緒には動かなくなります。ほかの台車と連結したり、ぶつかったりもしません。\
プレイヤーが歩いて押すと、線路に沿ってゆっくり動かせます。1 tick に最大 0.04 ブロックです。

すでに分離している場合も `true` を返します。列車が動いているときや、台車のあるチャンクが読み込まれていないときは `false` を返します。

### 分離した台車を動かす

```java
boolean moveAlongRail(EntityBogie bogie, double distance)   // 足元の線路に沿って動かす。正の値 = 線路自体の向き。次の線路にも続けて進む
boolean moveDetachedBogie(EntityBogie bogie, double x, double y, double z, float yaw)   // 任意の位置に置く。線路は不要
```

分離した台車にだけ有効です。`moveAlongRail` は、足元か行き先に線路がないと `false` を返し、台車は動きません。

### 取り付ける

```java
boolean attach(EntityTrainBase car, int slot, EntityBogie bogie)
```

そのスロットが空いていて、取り付ける台車も分離した状態でなければなりません。取り付けると、位置は自動で合います。

台車は別の車両のものでもかまいません。その場合、2 つの台車の所属が入れ替わります。もともとこのスロットのものだった台車は、もう一方の車両のものになり、分離したままその場に残ります。台車のデータも台車と一緒に移ります。

特に注意してほしいのは、その台車がこの車両に合うかどうかも、位置が合っているかどうかも、RTMR は確認しないことです。\
取り付けてよいかどうかは、アドオン Mod の側で決めてください。距離を調べるには、下の `getSlotPosition` を使えます。

### 調べる

```java
Vec3 getSlotPosition(EntityTrainBase car, int slot)   // そのスロットの台車があるべき位置（線路の高さ。ジャッキアップの高さは含まない）
boolean isDetached(EntityTrainBase car, int slot)
boolean isDetached(EntityBogie bogie)
EntityTrainBase getCar(EntityBogie bogie)
int getSlot(EntityBogie bogie)
EntityBogie getBogie(EntityTrainBase car, int slot)
```

### 台車のデータ

```java
CompoundTag getBogieData(EntityTrainBase car, int slot, String namespace)
void setBogieData(EntityTrainBase car, int slot, String namespace, CompoundTag tag)
```

使い方は `TrainAddonData` と同じです。違うのはデータが台車に付いて回ることで、車輪の摩耗のような記録に向いています。\
`null` か空の tag を渡すと、その名前空間のデータを削除します。

### 車体をジャッキアップする

```java
float getLift(EntityTrainBase car)
void setLift(EntityTrainBase car, float lift)   // サーバー側。[0, EntityTrainBase.MAX_LIFT = 8] の範囲に制限
```

車体が `lift` ブロック上がります。見た目、当たり判定、座席、車両の上に立っているプレイヤー、パンタグラフも一緒に上がります。\
取り付けたままの台車は線路に残るので、先に持ち上げてから台車を押し出すこともできます。

ゆっくり上がっていくように見せたいときは、毎 tick 新しい高さを設定するだけです。間の動きはクライアントが自動で補います。

### 検修中の列車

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

### セーブと制限

- 分離の状態、位置、ジャッキアップの高さ、台車のデータは、すべて車両と一緒にセーブされます。読み込み直すと元の位置に戻ります。
- 分離した台車をプレイヤーが壊すと、普通の台車と同じく、車両ごと撤去されます。そうしたくない場合は、`TrainEvents.onBreak` で止めてください。
- 支えがなくても車体は落ちません。設定した高さにとどまり続けます。

---

## TrainPowerHooks：電源と力の強さ

### 電源を制御する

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

### 力行とブレーキの強さ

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

## TrainEvents：列車のイベント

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

## RtmSteelmaking：製鋼を無効にする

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

## RailLayer：レールを敷く

```java
RailLayer.LaidRail layStraight(Level level, BlockPos start, BlockPos end, RailLayer.Options options)
boolean remove(Level level, RailLayer.LaidRail rail)
boolean isPresent(Level level, RailLayer.LaidRail rail)
```

### 敷設する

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

### 撤去する

敷設すると `LaidRail(start, end, cores, blocks)` が返ります。あとで撤去するときに必要なので、`save()` と `LaidRail.load(tag)` を使って自分のデータに保存しておいてください。

`remove` はその 1 本をまるごと撤去します。アイテムは落ちません。\
その場所が別のレールに置き換わっていれば何もしないので、間違えて壊す心配はありません。プレイヤーがあとからつないだレールにも影響しません。
