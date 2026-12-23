# Train Control API (TrainControl) in RealTrainMod:Reborn

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

---

## 繁體中文

RTM:Reborn 0.3.6 起，ATS、ATC、ATO、TASC 這類自動系統可以用自己的指令控制列車，不必再去扳司機的把手。API 位於 `tw.com.c_trec.rtmr.api.train.TrainControl`，給附屬模組使用；車輛包的腳本則透過列車實體上的幾個方法使用同一套機制。

沒有任何自動系統發出要求時，RTM 的行為與 0.3.5 完全相同。

### 把手、要求與實際指令

本 API 區分三樣東西。

把手是 RTM 原本的段位，`getNotch()` 回傳的值。只有司機、NPC、指令與 `setNotch` 會改變把手，自動系統不會動它。因此在 ATO 運轉中，駕駛台上的把手仍停在司機放的位置。

要求是自動系統在某個通道上提出的指令。通道有兩種提法。一種是用 `TrainControl.request` 主動送出，附有效期限。另一種是註冊 `TrainControl.Channel`，由伺服器每 tick 詢問。

實際指令是伺服器每 tick 由編成的控制車把把手與所有要求合併後得出的結果。列車依實際指令加速或減速，結果同步到用戶端。編成內的其他車輛沿用控制車的結果。

### 通道種類與合併規則

| 種類 | 用途 | 可以做的事 |
|---|---|---|
| `PROTECTION` | ATS、ATC | 追加煞車、限制牽引、施加緊急煞車 |
| `AUTOMATIC` | ATO、TASC | 運作中由它決定牽引與煞車，取代司機 |
| `ASSIST` | 其他輔助 | 只能限制牽引 |

合併的順序如下。

1. 任何一方要求緊急煞車，就是緊急煞車。
2. 否則取最強的煞車。強弱以該車自己的煞車表比較；司機把手煞得比較重時，以司機為準。
3. 只要有煞車，就沒有牽引。
4. 牽引在有 `AUTOMATIC` 通道運作時由它決定（同時有多個時，取最後啟動的那一個），否則由司機的把手決定，最後再套用所有通道的牽引上限。

`PROTECTION` 與 `ASSIST` 通道送出的牽引指令只當作上限使用；`ASSIST` 通道的煞車指令會被忽略。`AUTOMATIC` 通道無法解除保安系統施加的煞車。

`AUTOMATIC` 通道運作時，司機的牽引段位不會生效，煞車段位則照常有效。設定檔 `Train` 分類的 `driverOverridesAuto` 設為 `true` 時，司機把手扳到牽引段位會讓該自動系統退出。退出的通道要重新啟動後才會再度生效：主動送出的要求須先放開或過期，註冊的通道則須有一次 `poll` 回傳 `null`。退出時會通知 `TrainControl.onDriverOverride` 註冊的處理器與該通道的 `Channel.onDriverOverride`。

### 自動系統的段數

自動系統使用自己的段數，再依比例對應到每輛車自己的段位。預設是牽引 35 段、煞車 35 段，合計 71 段（-35 到 +35）：

- `+1` 到 `+35`：牽引，`+k` 相當於該車最高牽引段的 k/35；
- `0`：惰行；
- `-1` 到 `-34`：常用煞車，`-k` 相當於該車最高常用煞車的 k/34；
- `-35`：緊急煞車。

車輛的 JSON 可以改變段數，或改為無段控制：

```json
"autoControlSteps": [5, 9],
"autoControlStepless": true
```

`autoControlSteps` 是 [牽引段數, 含緊急煞車的煞車段數]，牽引至少 1 段，煞車至少 2 段，各自最多 1000 段。`autoControlStepless` 為 `true` 時，比例指令不再四捨五入到段數上。比例不是零的指令至少會保留一段。

列車的加速度在兩個相鄰段位之間依比例內插。兩端各自用原本的計算方式求值，包括段位的速度上限與車輛腳本，所以有自訂加速度腳本的車輛也能平順地跟著指令。

### 附屬模組的使用方式

會改變狀態的方法只在伺服器端有效，在用戶端呼叫不會有任何效果。要求不會存檔，伺服器重新啟動後須重新送出。

#### 主動送出要求

```java
// ATC：以 -17 段煞車，有效 10 tick
TrainControl.request(car, "mymod:atc", TrainControl.Kind.PROTECTION,
        TrainControl.Command.steps(-17), 10);

// 不設期限，直到放開為止
TrainControl.request(car, "mymod:ato", TrainControl.Kind.AUTOMATIC,
        TrainControl.Command.power(0.6F), TrainControl.UNTIL_RELEASED);

TrainControl.release(car, "mymod:ato");
```

`car` 可以是編成中的任何一輛車。同一個通道在同一個編成裡只會有一筆要求，再次送出會取代前一筆，啟動時刻則保留，不會因此搶走其他 `AUTOMATIC` 通道的主導權。

`Command` 的種類：

| 方法 | 內容 |
|---|---|
| `steps(int)` | 自動系統的段數，見上一節 |
| `power(float)` | 牽引比例 0–1，以該車最高牽引段為 1 |
| `coast()` | 惰行，等同 `power(0)` |
| `brake(float)` | 常用煞車比例 0–1，1 是最高常用煞車，不是緊急煞車 |
| `deceleration(float)` | 以 km/h/s 指定減速度，依該車的減速表換算，最多到最高常用煞車 |
| `carNotch(int)` | 該車本身的段位；該車的緊急煞車段即為緊急煞車 |
| `emergency()` | 緊急煞車 |
| `powerLimit(float)` | 牽引上限，比例 0–1 |
| `powerLimitSteps(int)` | 牽引上限，以自動系統的牽引段數表示 |

#### 註冊通道

需要每 tick 依路線狀況計算的系統，可以註冊通道，由伺服器詢問：

```java
TrainControl.registerChannel(new TrainControl.Channel() {
    public String id() { return "mymod:atc"; }
    public TrainControl.Kind kind() { return TrainControl.Kind.PROTECTION; }
    public TrainControl.Command poll(EntityTrainBase controlCar) {
        return overSpeed(controlCar) ? TrainControl.Command.steps(-20) : null;
    }
});
```

`poll` 每 tick 對每個編成的控制車呼叫一次，請保持輕量。回傳 `null` 表示這一 tick 沒有要求。處理器丟出的例外只記錄一次，之後略過，不會讓遊戲當掉。

#### 讀取狀態

下列方法在伺服器與用戶端都能使用：

| 方法 | 內容 |
|---|---|
| `effectiveNotch(car)` | 實際段位。沒有自動系統時等於把手；介於兩段之間時，煞車取較強的一段，牽引取較弱的一段（至少 P1） |
| `powerRatio(car)` | 實際牽引比例 0–1 |
| `brakeRatio(car)` | 實際常用煞車比例 0–1，緊急煞車時為 1 |
| `isEmergencyBrake(car)` | 是否處於緊急煞車 |
| `activeChannel(car)` | 決定實際指令的通道 id，空字串表示司機的把手 |
| `isControlled(car)` | 是否有自動系統參與（實際指令仍可能與把手相同） |

另外 `powerSteps`、`serviceBrakeSteps`、`emergencyNotch`、`maxServiceBrake`、`autoSteps`、`isStepless` 可以查詢該車的段位構成。

### 車輛包腳本的使用方式

伺服器端腳本可以對自己所屬的編成提出要求：

```javascript
// 種類為 "PROTECTION"、"AUTOMATIC" 或 "ASSIST"；ttl 小於等於 0 表示直到放開為止
entity.requestControl("atc", "PROTECTION", -17, 10);        // 自動系統的段數
entity.requestControlRatio("ato", "AUTOMATIC", 0.6, 0, 10); // brake 大於 0 時為煞車比例，否則為牽引比例
entity.requestControlNotch("tasc", "AUTOMATIC", -3, 10);    // 該車本身的段位
entity.requestControlEmergency("ats", 0);                   // 緊急煞車
entity.releaseControl("ats");
```

通道 id 會自動加上車輛包的名稱，成為 `pack:<車輛包>/<通道>`，因此不同車輛包之間不會互相干擾。用法錯誤或在用戶端呼叫時，只會在記錄檔警告一次並忽略該次要求。

音效腳本的 `su.getNotch()` 回傳實際段位，因此在自動系統控制時也會發出加速與煞車的聲音；需要司機把手位置時，請使用 `su.getLeverNotch()`。列車實體的 `getNotch()` 則仍然回傳把手位置，自行計算物理的腳本若要跟著自動系統的指令，請改讀 `getEffectiveNotch()`。

### RTM 內建 ATS

RTM 內建的 ATS 不再直接把把手扳到緊急煞車。ATS 動作後，會在 `rtm:ats` 通道施加緊急煞車並保持，直到列車停止且司機把把手扳到緊急煞車段為止。這個狀態會隨車輛存檔。

### 畫面顯示

自動系統參與且實際指令與把手不同時，駕駛畫面會顯示「P5 → B4 [ATC]」這樣的文字，依序為把手、實際指令與通道。可以用設定檔 `Train` 分類的 `showControlSource` 關閉。實際指令落在兩段之間時，顯示方式由同一分類的 `controlSourceDetail` 決定：`decimal`（預設）以該車段位的小數表示，例如「P3.1」；`steps` 在整數段位後加上自動系統的步數，例如「P3 (22/35)」，無段控制的車改顯示百分比；`percent` 加上佔最大出力或最大常用煞車的百分比，例如「P3 63%」；`none` 只顯示整數段位。這只影響畫面上的文字，音效腳本與儀表讀到的段位仍是整數。

### 一併修正的段位相關問題

- `maxSpeed` 少於 5 格的車輛，依 KaizPatchX 的規則改用預設表，駕駛台車輛不再因此出錯。
- 牽引段位上限改以 `maxSpeed` 與 `accelerateions` 中較短的一方為準，不會在最高段重複響起扳把手的聲音。
- 緊急煞車鍵與切換前進、後退時，改用該車自己的緊急煞車段，不再固定為 -8。
- 以 `setVehicleState` 設定段位時，超出範圍的值會夾在該車的段位範圍內，不再繞回另一端。
- 行駛音的加速判定改用實際段位與該車自己的速度表。

---

## 日本語

RTM:Reborn 0.3.6 から、ATS・ATC・ATO・TASC などの自動システムは、運転士のマスコンを動かさずに自分の指令で列車を制御できます。API は `tw.com.c_trec.rtmr.api.train.TrainControl` にあり、アドオン Mod から使います。車両パックのスクリプトは、列車エンティティのいくつかのメソッドから同じ仕組みを使えます。

自動システムからの要求が一つもないとき、RTM の動作は 0.3.5 と完全に同じです。

### マスコン、要求、実際の指令

この API では三つのものを区別します。

マスコンは RTM 本来のノッチで、`getNotch()` が返す値です。マスコンを動かすのは運転士、NPC、コマンドと `setNotch` だけで、自動システムは動かしません。そのため ATO 運転中も、運転台のマスコンは運転士が置いた位置のままです。

要求は、自動システムがチャンネル上で出す指令です。出し方は二つあります。一つは `TrainControl.request` で有効期限付きの要求を送る方法、もう一つは `TrainControl.Channel` を登録し、サーバーから毎 tick 問い合わせを受ける方法です。

実際の指令は、編成の制御車がマスコンとすべての要求を毎 tick まとめた結果です。列車は実際の指令に従って加速・減速し、結果はクライアントへ同期されます。編成内のほかの車両は制御車の結果をそのまま使います。

### チャンネルの種類とまとめ方

| 種類 | 用途 | できること |
|---|---|---|
| `PROTECTION` | ATS、ATC | ブレーキの追加、力行の制限、非常ブレーキ |
| `AUTOMATIC` | ATO、TASC | 動作中は運転士に代わって力行とブレーキを決める |
| `ASSIST` | その他の補助 | 力行の制限のみ |

まとめる順序は次のとおりです。

1. どれか一つでも非常ブレーキを要求していれば、非常ブレーキです。
2. そうでなければ、最も強いブレーキを採ります。強さはその車両自身のブレーキ表で比べ、運転士のマスコンのほうが強く掛けているときは運転士に従います。
3. ブレーキが掛かっていれば力行はしません。
4. 力行は、`AUTOMATIC` チャンネルが動作中ならそれが決め（複数あるときは最後に起動したもの）、そうでなければ運転士のマスコンが決めます。最後にすべてのチャンネルの力行制限を適用します。

`PROTECTION` と `ASSIST` チャンネルが送った力行の指令は上限としてだけ使われます。`ASSIST` チャンネルのブレーキ指令は無視されます。`AUTOMATIC` チャンネルは保安装置のブレーキを解除できません。

`AUTOMATIC` チャンネルの動作中、運転士の力行ノッチは効かず、ブレーキノッチは通常どおり効きます。設定ファイルの `Train` カテゴリで `driverOverridesAuto` を `true` にすると、運転士が力行ノッチに入れたとき、その自動システムが解除されます。解除されたチャンネルが再び有効になるのは、もう一度起動したときです。送った要求の場合はいったん解放するか期限切れになる必要があり、登録したチャンネルの場合は `poll` が一度 `null` を返す必要があります。解除の際には、`TrainControl.onDriverOverride` で登録した処理と、そのチャンネルの `Channel.onDriverOverride` に通知されます。

### 自動システムの段数

自動システムは独自の段数を使い、それを各車両自身のノッチへ比率で対応させます。既定値は力行 35 段・ブレーキ 35 段の計 71 段（-35～+35）です。

- `+1`～`+35`：力行。`+k` はその車両の最高力行ノッチの k/35 に当たります。
- `0`：惰行。
- `-1`～`-34`：常用ブレーキ。`-k` はその車両の最高常用ブレーキの k/34 に当たります。
- `-35`：非常ブレーキ。

車両の JSON で段数を変えたり、無段制御にしたりできます。

```json
"autoControlSteps": [5, 9],
"autoControlStepless": true
```

`autoControlSteps` は [力行の段数, 非常ブレーキを含むブレーキの段数] です。力行は 1 段以上、ブレーキは 2 段以上で、それぞれ最大 1000 段です。`autoControlStepless` が `true` のとき、比率の指令は段数に丸められません。ゼロでない指令は少なくとも 1 段が残ります。

列車の加速度は、隣り合う二つのノッチの間を比率で補間します。両端はそれぞれ本来の計算方法で求めるので、ノッチごとの速度上限や車両スクリプトも含まれます。独自の加速度スクリプトを持つ車両も、指令になめらかに従います。

### アドオン Mod からの使い方

状態を変えるメソッドはサーバー側でだけ有効で、クライアント側で呼んでも何も起きません。要求はセーブされないので、サーバーの再起動後にもう一度送ってください。

#### 要求を送る

```java
// ATC：-17 段のブレーキ、10 tick 有効
TrainControl.request(car, "mymod:atc", TrainControl.Kind.PROTECTION,
        TrainControl.Command.steps(-17), 10);

// 期限なし、解放するまで
TrainControl.request(car, "mymod:ato", TrainControl.Kind.AUTOMATIC,
        TrainControl.Command.power(0.6F), TrainControl.UNTIL_RELEASED);

TrainControl.release(car, "mymod:ato");
```

`car` は編成内のどの車両でもかまいません。同じ編成の同じチャンネルの要求は常に一つだけで、送り直すと前の要求を置き換えます。起動した時刻は保たれるので、送り直しでほかの `AUTOMATIC` チャンネルから主導権を奪うことはありません。

`Command` の種類：

| メソッド | 内容 |
|---|---|
| `steps(int)` | 自動システムの段数（前節を参照） |
| `power(float)` | 力行の比率 0～1。その車両の最高力行ノッチが 1 |
| `coast()` | 惰行。`power(0)` と同じ |
| `brake(float)` | 常用ブレーキの比率 0～1。1 は最高常用ブレーキで、非常ブレーキではありません |
| `deceleration(float)` | 減速度を km/h/s で指定。その車両の減速度表で換算し、最高常用ブレーキまで |
| `carNotch(int)` | その車両自身のノッチ。その車両の非常ブレーキノッチは非常ブレーキ |
| `emergency()` | 非常ブレーキ |
| `powerLimit(float)` | 力行の上限、比率 0～1 |
| `powerLimitSteps(int)` | 力行の上限、自動システムの力行段数で指定 |

#### チャンネルを登録する

路線の状況に応じて毎 tick 計算するシステムは、チャンネルを登録してサーバーからの問い合わせを受けられます。

```java
TrainControl.registerChannel(new TrainControl.Channel() {
    public String id() { return "mymod:atc"; }
    public TrainControl.Kind kind() { return TrainControl.Kind.PROTECTION; }
    public TrainControl.Command poll(EntityTrainBase controlCar) {
        return overSpeed(controlCar) ? TrainControl.Command.steps(-20) : null;
    }
});
```

`poll` は各編成の制御車に対して毎 tick 一回呼ばれるので、軽い処理にしてください。`null` を返すと、その tick は要求なしです。処理が例外を投げた場合は一度だけ記録して以後は飛ばし、ゲームを落とすことはありません。

#### 状態を読む

次のメソッドはサーバーとクライアントの両方で使えます。

| メソッド | 内容 |
|---|---|
| `effectiveNotch(car)` | 実際のノッチ。自動システムがなければマスコンと同じ。二つのノッチの間にあるときは、ブレーキは強いほう、力行は弱いほう（最低 P1） |
| `powerRatio(car)` | 実際の力行の比率 0～1 |
| `brakeRatio(car)` | 実際の常用ブレーキの比率 0～1。非常ブレーキ中は 1 |
| `isEmergencyBrake(car)` | 非常ブレーキ中かどうか |
| `activeChannel(car)` | 実際の指令を決めたチャンネルの id。空文字列は運転士のマスコン |
| `isControlled(car)` | 自動システムが関わっているかどうか（実際の指令がマスコンと同じこともあります） |

ほかに `powerSteps`、`serviceBrakeSteps`、`emergencyNotch`、`maxServiceBrake`、`autoSteps`、`isStepless` で、その車両のノッチ構成を調べられます。

### 車両パックのスクリプトからの使い方

サーバー側のスクリプトは、自分の属する編成に対して要求を出せます。

```javascript
// 種類は "PROTECTION"、"AUTOMATIC"、"ASSIST"。ttl が 0 以下なら解放するまで
entity.requestControl("atc", "PROTECTION", -17, 10);        // 自動システムの段数
entity.requestControlRatio("ato", "AUTOMATIC", 0.6, 0, 10); // brake が 0 より大きければブレーキの比率、そうでなければ力行の比率
entity.requestControlNotch("tasc", "AUTOMATIC", -3, 10);    // その車両自身のノッチ
entity.requestControlEmergency("ats", 0);                   // 非常ブレーキ
entity.releaseControl("ats");
```

チャンネルの id には車両パックの名前が自動で付き、`pack:<車両パック>/<チャンネル>` になるので、車両パック同士が干渉することはありません。使い方の誤りやクライアント側での呼び出しは、ログに一度だけ警告して、その要求を無視します。

サウンドスクリプトの `su.getNotch()` は実際のノッチを返すので、自動システムが制御しているときも加速音とブレーキ音が鳴ります。運転士のマスコンの位置が必要なときは `su.getLeverNotch()` を使ってください。列車エンティティの `getNotch()` は引き続きマスコンの位置を返します。物理を自分で計算するスクリプトが自動システムの指令に従うには、`getEffectiveNotch()` を読んでください。

### RTM 内蔵の ATS

RTM 内蔵の ATS は、マスコンを直接非常ブレーキへ動かさなくなりました。ATS が動作すると `rtm:ats` チャンネルで非常ブレーキを掛けて保持し、列車が停止して運転士がマスコンを非常ブレーキに入れるまで解除しません。この状態は車両と一緒にセーブされます。

### 画面表示

自動システムが関わっていて実際の指令がマスコンと異なるとき、運転画面に「P5 → B4 [ATC]」のように、マスコン、実際の指令、チャンネルの順で表示します。設定ファイルの `Train` カテゴリの `showControlSource` で消せます。実際の指令が二つのノッチの間にあるときの表示は、同じカテゴリの `controlSourceDetail` で選べます。`decimal`（既定）はその車のノッチを小数で表し、例えば「P3.1」です。`steps` は整数のノッチに自動システムのステップを添え、例えば「P3 (22/35)」となり、無段制御の車では百分率になります。`percent` は最大力行または最大常用ブレーキに対する百分率を添え、例えば「P3 63%」です。`none` は整数のノッチだけを表示します。変わるのは画面の文字だけで、サウンドスクリプトや計器が読むノッチは整数のままです。

### あわせて修正したノッチ関連の問題

- `maxSpeed` が 5 個未満の車両は KaizPatchX の規則に従って既定の表を使い、運転台のある車両でエラーにならなくなりました。
- 力行ノッチの上限は `maxSpeed` と `accelerateions` の短いほうに合わせ、最高ノッチでマスコン音が繰り返し鳴らなくなりました。
- 非常ブレーキキーと前進・後退の切り替えでは、-8 固定ではなくその車両自身の非常ブレーキノッチを使います。
- `setVehicleState` でノッチを設定するとき、範囲外の値はその車両のノッチ範囲に収め、反対側へ回り込まなくなりました。
- 走行音の加速判定は、実際のノッチとその車両自身の速度表を使います。

---

## English

Since RTM:Reborn 0.3.6, automatic systems such as ATS, ATC, ATO and TASC can control a train with their own commands instead of moving the driver's lever. The API is `tw.com.c_trec.rtmr.api.train.TrainControl` and is meant for add-on mods; pack scripts use the same mechanism through a few methods on the train entity.

When no automatic system makes a request, RTM behaves exactly as in 0.3.5.

### Lever, requests and the effective command

The API keeps three things apart.

The lever is RTM's notch, the value `getNotch()` returns. Only the driver, NPCs, commands and `setNotch` move it; automatic systems never do. While ATO is driving, the lever in the cab therefore stays where the driver left it.

A request is a command an automatic system makes on a channel. There are two ways to make one: send it with `TrainControl.request`, with a time to live, or register a `TrainControl.Channel` that the server asks every tick.

The effective command is what the control car of a formation makes of the lever and all requests every tick. The train accelerates and brakes by the effective command, which is synchronized to the clients. The other cars of the formation take the control car's result.

### Channel kinds and how requests are combined

| Kind | For | May |
|---|---|---|
| `PROTECTION` | ATS, ATC | add braking, limit traction, apply the emergency brake |
| `AUTOMATIC` | ATO, TASC | decide traction and braking in place of the driver while active |
| `ASSIST` | other aids | limit traction only |

Requests are combined in this order:

1. If anything asks for the emergency brake, the train is in emergency braking.
2. Otherwise the strongest brake applies. Brakes are compared on the car's own brake table; if the driver's lever brakes harder, the driver's brake applies.
3. While any brake applies, there is no traction.
4. Traction is decided by the active `AUTOMATIC` channel (the most recently activated one if there are several), otherwise by the driver's lever, and is then limited by every channel's traction limit.

Traction commands from `PROTECTION` and `ASSIST` channels only act as limits, and brake commands from `ASSIST` channels are ignored. An `AUTOMATIC` channel cannot release a brake applied by a protection system.

While an `AUTOMATIC` channel is active, the driver's power notches have no effect; brake notches work as usual. If `driverOverridesAuto` in the `Train` category of the configuration file is set to `true`, moving the lever to a power notch ends that automatic system instead. A channel that was ended this way counts again only after it is activated anew: a sent request must first be released or run out, and a registered channel must return `null` from `poll` once. When this happens, the handlers registered with `TrainControl.onDriverOverride` and the channel's own `Channel.onDriverOverride` are notified.

### Automatic steps

Automatic systems work in their own steps, which are mapped proportionally onto each car's own notches. The default is 35 power steps and 35 brake steps, 71 in all (-35 to +35):

- `+1` to `+35`: traction; `+k` is k/35 of the car's highest power notch.
- `0`: coasting.
- `-1` to `-34`: service brake; `-k` is k/34 of the car's highest service brake.
- `-35`: emergency brake.

A train model's JSON can change the step counts or switch to stepless control:

```json
"autoControlSteps": [5, 9],
"autoControlStepless": true
```

`autoControlSteps` is [power steps, brake steps including the emergency brake]: at least 1 power step and 2 brake steps, at most 1000 each. With `autoControlStepless` set to `true`, ratio commands are not rounded to steps. A command that is not zero always keeps at least one step.

Between two neighbouring notches the train's acceleration is interpolated. Both ends are computed the original way, including each notch's speed cut-off and the train's scripts, so cars with their own acceleration scripts also follow the command smoothly.

### Using it from an add-on mod

Methods that change state only work on the server; called on a client, they do nothing. Requests are not saved, so send them again after the server restarts.

#### Sending requests

```java
// ATC: brake step -17 for 10 ticks
TrainControl.request(car, "mymod:atc", TrainControl.Kind.PROTECTION,
        TrainControl.Command.steps(-17), 10);

// no expiry: until released
TrainControl.request(car, "mymod:ato", TrainControl.Kind.AUTOMATIC,
        TrainControl.Command.power(0.6F), TrainControl.UNTIL_RELEASED);

TrainControl.release(car, "mymod:ato");
```

`car` may be any car of the formation. A channel has at most one request per formation; sending again replaces the previous one but keeps its activation time, so renewing a request does not take control away from other `AUTOMATIC` channels.

Kinds of `Command`:

| Method | Meaning |
|---|---|
| `steps(int)` | automatic steps, see the previous section |
| `power(float)` | traction ratio 0–1, where 1 is the car's highest power notch |
| `coast()` | coasting, the same as `power(0)` |
| `brake(float)` | service brake ratio 0–1; 1 is the highest service brake, not the emergency brake |
| `deceleration(float)` | a deceleration in km/h/s, converted on the car's deceleration table, at most the highest service brake |
| `carNotch(int)` | a notch of the car itself; the car's emergency notch means the emergency brake |
| `emergency()` | emergency brake |
| `powerLimit(float)` | traction limit as a ratio 0–1 |
| `powerLimitSteps(int)` | traction limit in automatic power steps |

#### Registering a channel

A system that computes its command every tick from the state of the line can register a channel and be asked by the server:

```java
TrainControl.registerChannel(new TrainControl.Channel() {
    public String id() { return "mymod:atc"; }
    public TrainControl.Kind kind() { return TrainControl.Kind.PROTECTION; }
    public TrainControl.Command poll(EntityTrainBase controlCar) {
        return overSpeed(controlCar) ? TrainControl.Command.steps(-20) : null;
    }
});
```

`poll` is called once per tick for the control car of every formation, so keep it light. Returning `null` means no request for that tick. If a handler throws, the error is logged once and the handler is skipped from then on; it never crashes the game.

#### Reading the state

These methods work on both the server and the client:

| Method | Meaning |
|---|---|
| `effectiveNotch(car)` | the effective notch; equal to the lever without automatic systems. Between two notches, braking reports the stronger notch and traction the weaker one (at least P1) |
| `powerRatio(car)` | effective traction ratio 0–1 |
| `brakeRatio(car)` | effective service brake ratio 0–1; 1 under the emergency brake |
| `isEmergencyBrake(car)` | whether the emergency brake is applied |
| `activeChannel(car)` | the id of the channel that decides the effective command; an empty string means the driver's lever |
| `isControlled(car)` | whether any automatic system takes part (the effective command may still equal the lever) |

`powerSteps`, `serviceBrakeSteps`, `emergencyNotch`, `maxServiceBrake`, `autoSteps` and `isStepless` describe the car's notch layout.

### Using it from pack scripts

Server-side scripts can make requests for their own formation:

```javascript
// kind is "PROTECTION", "AUTOMATIC" or "ASSIST"; a ttl of 0 or less means until released
entity.requestControl("atc", "PROTECTION", -17, 10);        // automatic steps
entity.requestControlRatio("ato", "AUTOMATIC", 0.6, 0, 10); // brake above 0 is a brake ratio, otherwise a power ratio
entity.requestControlNotch("tasc", "AUTOMATIC", -3, 10);    // a notch of the car itself
entity.requestControlEmergency("ats", 0);                   // emergency brake
entity.releaseControl("ats");
```

The pack's name is added to the channel id, which becomes `pack:<pack>/<channel>`, so packs cannot interfere with each other. Wrong use, or a call on the client, logs a warning once and ignores the request.

In sound scripts, `su.getNotch()` returns the effective notch, so acceleration and brake sounds play while an automatic system is in control; `su.getLeverNotch()` returns the driver's lever. On the train entity, `getNotch()` still returns the lever, so scripts that compute their own physics should read `getEffectiveNotch()` to follow the automatic systems.

### RTM's built-in ATS

RTM's built-in ATS no longer moves the lever to the emergency brake. When it trips, it applies and holds the emergency brake on the `rtm:ats` channel until the train has stopped and the driver has moved the lever to the emergency notch. This state is saved with the car.

### Display

While an automatic system takes part and the effective command differs from the lever, the driving screen shows the lever, the effective command and the channel, for example "P5 → B4 [ATC]". This can be turned off with `showControlSource` in the `Train` category of the configuration file. When the effective command lies between two notches, `controlSourceDetail` in the same category decides how it is shown: `decimal` (the default) gives the position on the car's own notches, for example "P3.1"; `steps` adds the automatic step to the whole notch, for example "P3 (22/35)", or a percentage on stepless cars; `percent` adds the share of the highest power or service brake, for example "P3 63%"; `none` shows the whole notch only. Only the text on the screen changes; sound scripts and gauges still read whole notches.

### Notch issues fixed along the way

- Cars with fewer than 5 `maxSpeed` entries follow the KaizPatchX rule and use the default table, so cars with a cab no longer fail.
- The number of power notches is the shorter of `maxSpeed` and `accelerateions`, so the lever sound no longer repeats at the top notch.
- The emergency brake key and switching between forward and reverse use the car's own emergency notch instead of a fixed -8.
- When a notch is set through `setVehicleState`, a value out of range is clamped to the car's range instead of wrapping around to the other end.
- The running sound decides whether the train is accelerating from the effective notch and the car's own speed table.
