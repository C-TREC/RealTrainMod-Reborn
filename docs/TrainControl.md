# Train Control API (TrainControl) in RealTrainMod:Reborn

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

---

## 繁體中文

以前的 ATS、ATC、ATO 要控制列車，只能直接去扳司機的把手。\
結果就是把手自己動來動去，好幾個系統同時裝在一列車上時還會互相搶。

所以從 RTMR 0.3.6 開始，自動系統可以送出自己的指令，司機的把手留在原本的位置，最後由 RTMR 綜合決定列車該怎麼動。

附屬模組請使用 `tw.com.c_trec.rtmr.api.train.TrainControl`。追加包的腳本則是呼叫列車實體上的方法，背後是同一套機制。

至於沒有使用這項功能的列車，行為和以前完全相同，不用擔心。

### 先認識三個名詞

- 把手：RTM 原本的段位，也就是 `getNotch()` 的值。只有司機、NPC、指令和 `setNotch` 會改變它。ATO 運轉的時候，把手還是停在司機放的位置。
- 要求：自動系統在某個通道上提出的指令。可以用 `TrainControl.request` 主動送出並設定期限，也可以註冊 `TrainControl.Channel`，讓伺服器每 tick 來詢問。
- 實際指令：伺服器每 tick 把把手和所有要求合併之後的結果。列車照著它加速或減速，編成內的其他車輛也沿用控制車的結果。

### 通道種類與合併規則

| 種類 | 用途 | 可以做的事 |
|---|---|---|
| `PROTECTION` | ATS、ATC | 追加煞車、限制牽引、施加緊急煞車 |
| `AUTOMATIC` | ATO、TASC | 運作中由它決定牽引與煞車，取代司機 |
| `ASSIST` | 其他輔助 | 只能限制牽引 |

合併的原則其實很單純，安全優先：

1. 任何一方要求緊急煞車，就是緊急煞車。
2. 沒有緊急煞車的話，取最強的煞車。強弱以這輛車自己的煞車表比較，司機煞得比較重就以司機為準。
3. 只要有煞車，就沒有牽引。
4. 牽引由運作中的 `AUTOMATIC` 通道決定，同時有好幾個時取最後啟動的那一個。都沒有的話就看司機的把手。最後再套用各通道的牽引上限。

另外有幾點要留意：

- `PROTECTION` 和 `ASSIST` 送出的牽引指令，只會當成上限使用。
- `ASSIST` 的煞車指令會被忽略。
- `AUTOMATIC` 沒有辦法解除保安系統的煞車。

#### 司機可以接手嗎

`AUTOMATIC` 運作時，司機的煞車一樣有效，牽引則不會生效。

想讓司機用把手接手的話，把設定檔 `Train` 分類的 `driverOverridesAuto` 設為 `true`。司機把把手扳到牽引段位，該自動系統就會退出。

退出之後要重新啟動才會再次生效。主動送出的要求必須先放開或過期，註冊的通道則必須有一次 `poll` 回傳 `null`。\
退出時會通知 `TrainControl.onDriverOverride` 註冊的處理器，以及該通道的 `Channel.onDriverOverride`。

### 自動系統的段數

每種列車的段數都不一樣，要自動系統一一配合實在太麻煩。\
所以自動系統有自己的一套段數，RTMR 會按照比例換算成每輛車的段位。

預設是牽引 35 段、煞車 35 段，從 -35 到 +35：

- `+1` 到 `+35`：牽引，`+k` 相當於該車最高牽引段的 k/35
- `0`：惰行
- `-1` 到 `-34`：常用煞車，`-k` 相當於該車最高常用煞車的 k/34
- `-35`：緊急煞車

車輛的 JSON 可以改變段數，或是改成無段控制：

```json
"autoControlSteps": [5, 9],
"autoControlStepless": true
```

`autoControlSteps` 依序是牽引段數，以及包含緊急煞車的煞車段數。牽引至少 1 段，煞車至少 2 段，最多各 1000 段。\
`autoControlStepless` 設為 `true` 時，比例指令不會再四捨五入到段數上。只要比例不是零，至少會保留一段。

介於兩段之間的加速度會按照比例計算。兩端都使用車輛原本的算法，包含段位的速度上限和加速度腳本，所以自己寫加速度腳本的車輛也能平順地跟上。

### 附屬模組的使用方式

會改變狀態的方法只在伺服器端有效，在用戶端呼叫不會有任何效果。\
要求也不會存檔，伺服器重新啟動之後要再送一次。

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

`car` 可以是編成中的任何一輛車。

同一個編成裡，同一個通道只會有一筆要求，再送一次就會取代前一筆。啟動的時刻會保留，所以不會因此搶走其他 `AUTOMATIC` 通道的主導權。

可以使用的 `Command`：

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

如果每 tick 都要依照路線狀況計算，註冊通道讓伺服器來詢問會比較方便：

```java
TrainControl.registerChannel(new TrainControl.Channel() {
    public String id() { return "mymod:atc"; }
    public TrainControl.Kind kind() { return TrainControl.Kind.PROTECTION; }
    public TrainControl.Command poll(EntityTrainBase controlCar) {
        return overSpeed(controlCar) ? TrainControl.Command.steps(-20) : null;
    }
});
```

回傳 `null` 表示這一 tick 沒有要求。

`poll` 每 tick 會對每個編成的控制車各呼叫一次，列車一多次數就很可觀，請盡量保持輕量。\
丟出例外時只會記錄一次，之後略過，不會讓遊戲崩潰。

#### 讀取狀態

這些方法在伺服器和用戶端都能使用：

| 方法 | 內容 |
|---|---|
| `effectiveNotch(car)` | 實際段位。沒有自動系統時等於把手；介於兩段之間時，煞車取較強的一段，牽引取較弱的一段（至少 P1） |
| `powerRatio(car)` | 實際牽引比例 0–1 |
| `brakeRatio(car)` | 實際常用煞車比例 0–1，緊急煞車時為 1 |
| `isEmergencyBrake(car)` | 是否處於緊急煞車 |
| `activeChannel(car)` | 決定實際指令的通道 id，空字串表示司機的把手 |
| `isControlled(car)` | 是否有自動系統參與（實際指令仍可能與把手相同） |

想知道車輛有幾段，可以使用 `powerSteps`、`serviceBrakeSteps`、`emergencyNotch`、`maxServiceBrake`、`autoSteps` 和 `isStepless`。

### 追加包腳本的使用方式

不寫 Java 也沒關係，伺服器端的腳本可以直接對自己所屬的編成提出要求：

```javascript
// 種類為 "PROTECTION"、"AUTOMATIC" 或 "ASSIST"；ttl 小於等於 0 表示直到放開為止
entity.requestControl("atc", "PROTECTION", -17, 10);        // 自動系統的段數
entity.requestControlRatio("ato", "AUTOMATIC", 0.6, 0, 10); // brake 大於 0 時為煞車比例，否則為牽引比例
entity.requestControlNotch("tasc", "AUTOMATIC", -3, 10);    // 該車本身的段位
entity.requestControlEmergency("ats", 0);                   // 緊急煞車
entity.releaseControl("ats");
```

通道 id 會自動加上追加包的名稱，變成 `pack:<追加包>/<通道>`，所以取名時不用擔心和別人撞名。\
寫錯或是在用戶端呼叫時，只會在記錄檔警告一次，並忽略那次要求。

順帶一提，讀取段位時請留意讀到的是哪一種：

- 音效腳本的 `su.getNotch()` 是實際段位，自動運轉時也會有加速和煞車的聲音。需要把手位置的話，請用 `su.getLeverNotch()`。
- 列車實體的 `getNotch()` 還是把手的位置。自己計算物理的腳本要跟著自動系統走，請改用 `getEffectiveNotch()`。

### RTM 內建的 ATS

RTM 內建的 ATS 也改用這套機制，不再直接把把手扳到緊急煞車。

ATS 動作後，會在 `rtm:ats` 通道施加緊急煞車，直到列車停下，而且司機把把手扳到緊急煞車段為止。這個狀態會跟著車輛存檔。

### 畫面上的顯示

自動系統介入，而且實際指令和把手不同時，駕駛畫面會顯示「P5 → B4 [ATC]」，依序是把手、實際指令和通道。\
這樣司機才知道現在是誰在開車。

不需要的話，可以關閉 `Train` 分類的 `showControlSource`。

介於兩段之間的顯示方式由 `controlSourceDetail` 決定：

| 值 | 顯示 | 例子 |
|---|---|---|
| `decimal`（預設） | 該車段位的小數 | P3.1 |
| `steps` | 整數段位加上自動系統的步數，無段控制的車改為百分比 | P3 (22/35) |
| `percent` | 整數段位加上佔最大出力或最大常用煞車的百分比 | P3 63% |
| `none` | 只有整數段位 | P3 |

這只影響畫面上的文字，音效腳本和儀表讀到的仍然是整數段位。

### 順帶修正的段位問題

做這項功能的時候，也順手修掉了一些舊問題：

- `maxSpeed` 少於 5 格的車輛會改用預設表（和 KaizPatchX 相同），駕駛台車輛不會再因此出錯。
- 牽引段位的上限以 `maxSpeed` 和 `accelerateions` 中較短的為準，在最高段不會一直重複扳把手的聲音。
- 緊急煞車鍵，以及切換前進、後退時，會使用該車自己的緊急煞車段，不再固定為 -8。
- 用 `setVehicleState` 設定超出範圍的段位，會停在該車的範圍內，不會繞回另一端。
- 行駛音依實際段位和該車自己的速度表判斷是否正在加速。

---

## 日本語

以前の ATS、ATC、ATO が列車を制御するには、運転士のマスコンを直接動かすしかありませんでした。\
そのため、マスコンがひとりでに動いたり、1 本の列車に複数のシステムを載せると互いに奪い合ったりしていました。

そこで RTMR 0.3.6 からは、自動システムが独自の指令を出せるようにしました。運転士のマスコンは元の位置のままで、列車がどう動くかは、最後に RTMR がまとめて決めます。

アドオン Mod からは `tw.com.c_trec.rtmr.api.train.TrainControl` を使ってください。追加パックのスクリプトでは、列車エンティティのメソッドを呼びます。裏側の仕組みは同じです。

この機能を使っていない列車の動作は、以前とまったく同じです。ご安心ください。

### 最初に覚えておきたい 3 つの言葉

- マスコン：RTM 本来のノッチ、つまり `getNotch()` の値です。これを変えるのは運転士、NPC、コマンド、`setNotch` だけです。ATO の運転中も、マスコンは運転士が置いた位置のままです。
- 要求：自動システムが、あるチャンネル上で出す指令です。`TrainControl.request` で有効期限を付けて自分から送る方法と、`TrainControl.Channel` を登録し、サーバーから毎 tick 問い合わせてもらう方法があります。
- 実際の指令：サーバーが毎 tick、マスコンとすべての要求をまとめた結果です。列車はこれに従って加速や減速をし、編成内のほかの車両も制御車の結果をそのまま使います。

### チャンネルの種類とまとめ方

| 種類 | 用途 | できること |
|---|---|---|
| `PROTECTION` | ATS、ATC | ブレーキの追加、力行の制限、非常ブレーキ |
| `AUTOMATIC` | ATO、TASC | 動作中は、運転士に代わって力行とブレーキを決める |
| `ASSIST` | その他の補助 | 力行の制限のみ |

まとめ方の原則は単純で、安全が第一です。

1. どれか 1 つでも非常ブレーキを要求していれば、非常ブレーキになります。
2. 非常ブレーキがなければ、最も強いブレーキを採ります。強さはその車両自身のブレーキ表で比べ、運転士のほうが強くかけていれば運転士に従います。
3. ブレーキがかかっている限り、力行はしません。
4. 力行は動作中の `AUTOMATIC` チャンネルが決めます。複数あるときは最後に起動したもの、1 つもなければ運転士のマスコンです。最後に、各チャンネルの力行の上限を適用します。

ほかに、次の点に注意してください。

- `PROTECTION` と `ASSIST` が送った力行の指令は、上限としてだけ使われます。
- `ASSIST` のブレーキ指令は無視されます。
- `AUTOMATIC` は、保安装置のブレーキを解除できません。

#### 運転士は運転を引き継げるか

`AUTOMATIC` の動作中も、運転士のブレーキはいつもどおり効きます。力行は効きません。

運転士がマスコンで引き継げるようにしたい場合は、設定ファイルの `Train` カテゴリにある `driverOverridesAuto` を `true` にしてください。運転士がマスコンを力行ノッチに入れると、その自動システムは制御から外れます。

いったん外れると、もう一度起動するまで効きません。自分から送った要求は、一度解放するか期限が切れる必要があります。登録したチャンネルは、`poll` が一度 `null` を返す必要があります。\
外れたときは、`TrainControl.onDriverOverride` で登録したハンドラーと、そのチャンネルの `Channel.onDriverOverride` に通知されます。

### 自動システムの段数

列車の段数は形式ごとに違い、自動システムが一つ一つに合わせるのはとても大変です。\
そこで自動システムには専用の段数を用意し、RTMR が各車両のノッチに比率で換算します。

初期設定は力行 35 段、ブレーキ 35 段で、-35 から +35 までです。

- `+1` ～ `+35`：力行。`+k` は、その車両の最高力行ノッチの k/35 に当たります
- `0`：惰行
- `-1` ～ `-34`：常用ブレーキ。`-k` は、その車両の最高常用ブレーキの k/34 に当たります
- `-35`：非常ブレーキ

車両の JSON で段数を変えたり、無段制御にしたりできます。

```json
"autoControlSteps": [5, 9],
"autoControlStepless": true
```

`autoControlSteps` には、力行の段数、非常ブレーキを含むブレーキの段数の順に書きます。力行は 1 段以上、ブレーキは 2 段以上で、それぞれ最大 1000 段です。\
`autoControlStepless` を `true` にすると、比率の指令は段数に丸められなくなります。比率がゼロでない限り、少なくとも 1 段は残ります。

2 つのノッチの間の加速度は、比率に応じて計算します。両端は車両本来の計算方法で求め、ノッチごとの速度上限や加速度スクリプトも反映されます。そのため、独自の加速度スクリプトを持つ車両も滑らかに追従します。

### アドオン Mod からの使い方

状態を変えるメソッドは、サーバー側でだけ有効です。クライアント側で呼んでも何も起きません。\
要求はセーブされないので、サーバーを再起動したあとはもう一度送ってください。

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

`car` は編成内のどの車両でもかまいません。

同じ編成の同じチャンネルに置ける要求は 1 つだけで、もう一度送ると前の要求と置き換わります。起動した時刻は引き継がれるので、送り直してもほかの `AUTOMATIC` チャンネルから主導権を奪うことはありません。

使える `Command`：

| メソッド | 内容 |
|---|---|
| `steps(int)` | 自動システムの段数。前の節を参照 |
| `power(float)` | 力行の比率 0～1。その車両の最高力行ノッチを 1 とします |
| `coast()` | 惰行。`power(0)` と同じ |
| `brake(float)` | 常用ブレーキの比率 0～1。1 は最高常用ブレーキで、非常ブレーキではありません |
| `deceleration(float)` | 減速度を km/h/s で指定。その車両の減速度表で換算し、上限は最高常用ブレーキ |
| `carNotch(int)` | その車両自身のノッチ。その車両の非常ブレーキノッチを指定すると非常ブレーキになります |
| `emergency()` | 非常ブレーキ |
| `powerLimit(float)` | 力行の上限。比率 0～1 |
| `powerLimitSteps(int)` | 力行の上限。自動システムの力行段数で指定 |

#### チャンネルを登録する

路線の状況に応じて毎 tick 計算する場合は、チャンネルを登録して、サーバーから問い合わせてもらうほうが便利です。

```java
TrainControl.registerChannel(new TrainControl.Channel() {
    public String id() { return "mymod:atc"; }
    public TrainControl.Kind kind() { return TrainControl.Kind.PROTECTION; }
    public TrainControl.Command poll(EntityTrainBase controlCar) {
        return overSpeed(controlCar) ? TrainControl.Command.steps(-20) : null;
    }
});
```

`null` を返すと、その tick は要求なしになります。

`poll` は毎 tick、各編成の制御車に対して 1 回ずつ呼ばれます。列車が多いとかなりの回数になるので、できるだけ軽い処理にしてください。\
例外を投げた場合は一度だけ記録し、それ以降は飛ばします。ゲームがクラッシュすることはありません。

#### 状態を読む

次のメソッドは、サーバーとクライアントの両方で使えます。

| メソッド | 内容 |
|---|---|
| `effectiveNotch(car)` | 実際のノッチ。自動システムがなければマスコンと同じ。2 つのノッチの間にあるときは、ブレーキなら強いほう、力行なら弱いほう（最低でも P1） |
| `powerRatio(car)` | 実際の力行の比率 0～1 |
| `brakeRatio(car)` | 実際の常用ブレーキの比率 0～1。非常ブレーキ中は 1 |
| `isEmergencyBrake(car)` | 非常ブレーキ中かどうか |
| `activeChannel(car)` | 実際の指令を決めたチャンネルの id。空文字列なら運転士のマスコン |
| `isControlled(car)` | 自動システムが関わっているかどうか（実際の指令がマスコンと同じこともあります） |

車両の段数を知りたいときは、`powerSteps`、`serviceBrakeSteps`、`emergencyNotch`、`maxServiceBrake`、`autoSteps`、`isStepless` を使えます。

### 追加パックのスクリプトからの使い方

Java を書かなくても大丈夫です。サーバー側のスクリプトから、自分が属する編成に直接要求を出せます。

```javascript
// 種類は "PROTECTION"、"AUTOMATIC"、"ASSIST"。ttl が 0 以下なら解放するまで
entity.requestControl("atc", "PROTECTION", -17, 10);        // 自動システムの段数
entity.requestControlRatio("ato", "AUTOMATIC", 0.6, 0, 10); // brake が 0 より大きければブレーキの比率、そうでなければ力行の比率
entity.requestControlNotch("tasc", "AUTOMATIC", -3, 10);    // その車両自身のノッチ
entity.requestControlEmergency("ats", 0);                   // 非常ブレーキ
entity.releaseControl("ats");
```

チャンネルの id には追加パックの名前が自動で付き、`pack:<追加パック>/<チャンネル>` になります。ほかの人と名前が重なる心配はありません。\
書き方を間違えたときやクライアント側で呼んだときは、ログに一度だけ警告を出し、その要求を無視します。

なお、ノッチを読むときは、どちらの値なのかに注意してください。

- サウンドスクリプトの `su.getNotch()` は実際のノッチです。自動運転中も加速音とブレーキ音が鳴ります。マスコンの位置が必要なときは `su.getLeverNotch()` を使ってください。
- 列車エンティティの `getNotch()` は、これまでどおりマスコンの位置です。物理を自分で計算するスクリプトを自動システムに従わせるには、`getEffectiveNotch()` に変えてください。

### RTM 内蔵の ATS

RTM 内蔵の ATS もこの仕組みに移り、マスコンを直接非常ブレーキへ動かすことはなくなりました。

ATS が作動すると、`rtm:ats` チャンネルで非常ブレーキをかけます。列車が停止し、運転士がマスコンを非常ブレーキノッチに入れるまで続きます。この状態は車両と一緒にセーブされます。

### 画面の表示

自動システムが介入していて、実際の指令がマスコンと違うとき、運転画面に「P5 → B4 [ATC]」のように表示します。左から順に、マスコン、実際の指令、チャンネルです。\
これで、今どれが列車を動かしているのかが運転士に分かります。

必要なければ、`Train` カテゴリの `showControlSource` をオフにしてください。

2 つのノッチの間にあるときの表示方法は、`controlSourceDetail` で決まります。

| 値 | 表示 | 例 |
|---|---|---|
| `decimal`（初期値） | その車両のノッチを小数で表示 | P3.1 |
| `steps` | 整数のノッチに自動システムの段数を添える。無段制御の車両では百分率になります | P3 (22/35) |
| `percent` | 整数のノッチに、最大出力または最大常用ブレーキに対する百分率を添える | P3 63% |
| `none` | 整数のノッチのみ | P3 |

変わるのは画面の文字だけです。サウンドスクリプトや計器が読む値は、整数のノッチのままです。

### あわせて修正したノッチの問題

この機能を作るついでに、古い問題もいくつか直しました。

- `maxSpeed` が 5 個未満の車両は、既定の表を使うようになりました（KaizPatchX と同じ）。運転台のある車両で、これが原因のエラーは起きなくなりました。
- 力行ノッチの上限は、`maxSpeed` と `accelerateions` の短いほうに合わせます。最高ノッチで、マスコンの操作音が鳴り続けることがなくなりました。
- 非常ブレーキキーと、前進・後退の切り替えでは、-8 固定ではなく、その車両自身の非常ブレーキノッチを使います。
- `setVehicleState` で範囲外のノッチを設定すると、その車両の範囲内で止まり、反対側に回り込まなくなりました。
- 走行音の加速中かどうかの判定には、実際のノッチとその車両自身の速度表を使います。

---

## English

In the past, the only way for ATS, ATC or ATO to control a train was to move the driver's lever directly.\
As a result, the lever kept moving by itself, and when several systems were installed on one train, they fought over it.

So since RTMR 0.3.6, automatic systems can send commands of their own. The driver's lever stays where it is, and RTMR takes everything together and decides what the train should do.

Add-on mods use `tw.com.c_trec.rtmr.api.train.TrainControl`. Pack scripts call methods on the train entity; behind them is the same mechanism.

Trains that don't use this feature behave exactly as before, so there's nothing to worry about.

### Three terms to know first

- Lever: RTM's own notch, the value of `getNotch()`. Only the driver, NPCs, commands and `setNotch` change it. While ATO is running, the lever still stays where the driver put it.
- Request: a command an automatic system makes on a channel. You can send one yourself with `TrainControl.request` and give it a time limit, or register a `TrainControl.Channel` and let the server ask it every tick.
- Effective command: what the server gets every tick when it combines the lever with all the requests. The train speeds up and slows down by it, and the other cars of the formation follow the result of the control car.

### Channel kinds and how requests are combined

| Kind | For | What it can do |
|---|---|---|
| `PROTECTION` | ATS, ATC | Add braking, limit traction, apply the emergency brake |
| `AUTOMATIC` | ATO, TASC | Decide traction and braking in place of the driver while active |
| `ASSIST` | Other aids | Limit traction only |

The principle is quite simple, safety first:

1. If anyone asks for the emergency brake, the emergency brake is applied.
2. Without an emergency brake, the strongest brake wins. Strength is compared on the car's own brake table, and if the driver is braking harder, the driver's brake applies.
3. While there's any braking, there's no traction.
4. Traction is decided by the active `AUTOMATIC` channel. If there are several, the one activated last decides. If there are none, the driver's lever does. Finally, the traction limits of all channels are applied.

A few more things to keep in mind:

- Traction commands from `PROTECTION` and `ASSIST` are only used as limits.
- Brake commands from `ASSIST` are ignored.
- `AUTOMATIC` can't release a brake applied by a protection system.

#### Can the driver take over?

While an `AUTOMATIC` channel is active, the driver's brake works as usual, but power has no effect.

If you want the driver to be able to take over with the lever, set `driverOverridesAuto` to `true` in the `Train` category of the config file. When the driver moves the lever to a power notch, that automatic system drops out.

After that, it has to be activated again before it takes effect. A request that was sent must first be released or expire, and a registered channel must return `null` from `poll` once.\
When a system drops out, the handlers registered with `TrainControl.onDriverOverride` and the channel's own `Channel.onDriverOverride` are notified.

### Steps for automatic systems

Every kind of train has a different number of notches, and making an automatic system fit each of them would be far too much trouble.\
So automatic systems have steps of their own, and RTMR converts them proportionally to the notches of each car.

The default is 35 power steps and 35 brake steps, from -35 to +35:

- `+1` to `+35`: traction. `+k` is k/35 of the car's highest power notch
- `0`: coasting
- `-1` to `-34`: service brake. `-k` is k/34 of the car's highest service brake
- `-35`: emergency brake

The JSON of a vehicle can change the number of steps, or switch to stepless control:

```json
"autoControlSteps": [5, 9],
"autoControlStepless": true
```

`autoControlSteps` is the number of power steps, followed by the number of brake steps including the emergency brake. There must be at least 1 power step and 2 brake steps, and at most 1000 of each.\
With `autoControlStepless` set to `true`, ratio commands are no longer rounded to steps. As long as the ratio isn't zero, at least one step is kept.

Between two notches, the acceleration is worked out proportionally. Both ends use the car's original calculation, including the speed limit of each notch and the acceleration script, so cars with their own acceleration scripts follow along smoothly too.

### Using it from an add-on mod

Methods that change the state only work on the server. Calling them on the client does nothing.\
Requests aren't saved either, so send them again after the server restarts.

#### Sending a request yourself

```java
// ATC: brake at step -17, valid for 10 ticks
TrainControl.request(car, "mymod:atc", TrainControl.Kind.PROTECTION,
        TrainControl.Command.steps(-17), 10);

// no time limit, until it is released
TrainControl.request(car, "mymod:ato", TrainControl.Kind.AUTOMATIC,
        TrainControl.Command.power(0.6F), TrainControl.UNTIL_RELEASED);

TrainControl.release(car, "mymod:ato");
```

`car` can be any car of the formation.

Within one formation, a channel has only one request, and sending another replaces it. The time it was activated is kept, so this doesn't take control away from other `AUTOMATIC` channels.

The `Command`s you can use:

| Method | Meaning |
|---|---|
| `steps(int)` | Steps for automatic systems, see the previous section |
| `power(float)` | Traction ratio 0–1, where 1 is the car's highest power notch |
| `coast()` | Coasting, the same as `power(0)` |
| `brake(float)` | Service brake ratio 0–1. 1 is the highest service brake, not the emergency brake |
| `deceleration(float)` | Deceleration in km/h/s, converted with the car's deceleration table, up to the highest service brake |
| `carNotch(int)` | A notch of the car itself. The car's emergency notch means the emergency brake |
| `emergency()` | Emergency brake |
| `powerLimit(float)` | Traction limit as a ratio 0–1 |
| `powerLimitSteps(int)` | Traction limit in power steps for automatic systems |

#### Registering a channel

If you need to calculate something from the state of the line every tick, it's easier to register a channel and let the server ask:

```java
TrainControl.registerChannel(new TrainControl.Channel() {
    public String id() { return "mymod:atc"; }
    public TrainControl.Kind kind() { return TrainControl.Kind.PROTECTION; }
    public TrainControl.Command poll(EntityTrainBase controlCar) {
        return overSpeed(controlCar) ? TrainControl.Command.steps(-20) : null;
    }
});
```

Returning `null` means there's no request for this tick.

`poll` is called every tick, once for the control car of every formation. With many trains that adds up, so please keep it as light as you can.\
If it throws an exception, that's logged once and the channel is skipped from then on. It won't crash the game.

#### Reading the state

These methods work on both the server and the client:

| Method | Meaning |
|---|---|
| `effectiveNotch(car)` | The effective notch. Without an automatic system it equals the lever. Between two notches, it's the stronger one for braking and the weaker one for traction (at least P1) |
| `powerRatio(car)` | Effective traction ratio 0–1 |
| `brakeRatio(car)` | Effective service brake ratio 0–1; 1 during emergency braking |
| `isEmergencyBrake(car)` | Whether the emergency brake is applied |
| `activeChannel(car)` | The id of the channel that decides the effective command. An empty string means the driver's lever |
| `isControlled(car)` | Whether an automatic system is involved (the effective command may still be the same as the lever) |

To find out how many notches a car has, use `powerSteps`, `serviceBrakeSteps`, `emergencyNotch`, `maxServiceBrake`, `autoSteps` and `isStepless`.

### Using it from pack scripts

You don't have to write Java. Scripts on the server side can make requests for their own formation directly:

```javascript
// kind is "PROTECTION", "AUTOMATIC" or "ASSIST"; a ttl of 0 or less means until released
entity.requestControl("atc", "PROTECTION", -17, 10);        // steps for automatic systems
entity.requestControlRatio("ato", "AUTOMATIC", 0.6, 0, 10); // brake above 0 is a brake ratio, otherwise a traction ratio
entity.requestControlNotch("tasc", "AUTOMATIC", -3, 10);    // a notch of the car itself
entity.requestControlEmergency("ats", 0);                   // emergency brake
entity.releaseControl("ats");
```

The name of the pack is added to the channel id automatically, so it becomes `pack:<pack>/<channel>`. You don't have to worry about picking a name someone else already uses.\
If a call is wrong, or is made on the client, a warning is logged once and the request is ignored.

By the way, when you read a notch, watch which one you're getting:

- `su.getNotch()` in sound scripts is the effective notch, so you also hear acceleration and braking during automatic operation. If you need the position of the lever, use `su.getLeverNotch()`.
- `getNotch()` on the train entity is still the position of the lever. If a script calculates its own physics and should follow automatic systems, use `getEffectiveNotch()` instead.

### RTM's built-in ATS

RTM's built-in ATS uses this mechanism too, and no longer moves the lever straight to the emergency brake.

Once ATS trips, it applies the emergency brake on the `rtm:ats` channel until the train has stopped and the driver has moved the lever to the emergency notch. This state is saved with the car.

### What the screen shows

When an automatic system steps in and the effective command differs from the lever, the driving screen shows something like "P5 → B4 [ATC]": the lever, the effective command and the channel, in that order.\
That way the driver knows who is driving right now.

If you don't need it, turn off `showControlSource` in the `Train` category.

How a value between two notches is shown is decided by `controlSourceDetail`:

| Value | Shows | Example |
|---|---|---|
| `decimal` (default) | A decimal of the car's notch | P3.1 |
| `steps` | The whole notch plus the step of the automatic system; a percentage on stepless cars | P3 (22/35) |
| `percent` | The whole notch plus the percentage of full power or of the highest service brake | P3 63% |
| `none` | Only the whole notch | P3 |

This only affects the text on the screen. Sound scripts and gauges still read whole notches.

### Notch problems fixed along the way

While working on this, we also fixed a few old problems:

- Vehicles with fewer than 5 entries in `maxSpeed` use the default table instead (the same as KaizPatchX), so cars with a cab no longer fail because of it.
- The highest power notch is set by the shorter of `maxSpeed` and `accelerateions`, so the lever sound no longer keeps repeating at the top notch.
- The emergency brake key, and switching between forward and reverse, use the car's own emergency notch instead of a fixed -8.
- If `setVehicleState` sets a notch that's out of range, it stops at the car's limit and doesn't wrap around to the other end.
- The running sound decides whether the train is accelerating from the effective notch and the car's own speed table.
