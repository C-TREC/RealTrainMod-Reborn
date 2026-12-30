# 列車自動控制（TrainControl）

[附屬模組開發](addon-dev.md) ｜ [回到首頁](../../README.md)

以前的 ATS、ATC、ATO 要控制列車，只能直接去扳司機的把手。\
結果就是把手自己動來動去，好幾個系統同時裝在一列車上時還會互相搶。

所以從 RTMR 0.3.6 開始，自動系統可以送出自己的指令，司機的把手留在原本的位置，最後由 RTMR 綜合決定列車該怎麼動。

附屬模組請使用 `tw.com.c_trec.rtmr.api.train.TrainControl`。追加包的腳本則是呼叫列車實體上的方法，背後是同一套機制。

至於沒有使用這項功能的列車，行為和以前完全相同，不用擔心。

## 先認識三個名詞

- 把手：RTM 原本的段位，也就是 `getNotch()` 的值。只有司機、NPC、指令和 `setNotch` 會改變它。ATO 運轉的時候，把手還是停在司機放的位置。
- 要求：自動系統在某個通道上提出的指令。可以用 `TrainControl.request` 主動送出並設定期限，也可以註冊 `TrainControl.Channel`，讓伺服器每 tick 來詢問。
- 實際指令：伺服器每 tick 把把手和所有要求合併之後的結果。列車照著它加速或減速，編成內的其他車輛也沿用控制車的結果。

## 通道種類與合併規則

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

### 司機可以接手嗎

`AUTOMATIC` 運作時，司機的煞車一樣有效，牽引則不會生效。

想讓司機用把手接手的話，把設定檔 `Train` 分類的 `driverOverridesAuto` 設為 `true`。司機把把手扳到牽引段位，該自動系統就會退出。

退出之後要重新啟動才會再次生效。主動送出的要求必須先放開或過期，註冊的通道則必須有一次 `poll` 回傳 `null`。\
退出時會通知 `TrainControl.onDriverOverride` 註冊的處理器，以及該通道的 `Channel.onDriverOverride`。

## 自動系統的段數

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

## 附屬模組的使用方式

會改變狀態的方法只在伺服器端有效，在用戶端呼叫不會有任何效果。\
要求也不會存檔，伺服器重新啟動之後要再送一次。

### 主動送出要求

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

### 註冊通道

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

### 讀取狀態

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

## 追加包腳本的使用方式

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

## RTM 內建的 ATS

RTM 內建的 ATS 也改用這套機制，不再直接把把手扳到緊急煞車。

ATS 動作後，會在 `rtm:ats` 通道施加緊急煞車，直到列車停下，而且司機把把手扳到緊急煞車段為止。這個狀態會跟著車輛存檔。

## 畫面上的顯示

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

## 順帶修正的段位問題

做這項功能的時候，也順手修掉了一些舊問題：

- `maxSpeed` 少於 5 格的車輛會改用預設表（和 KaizPatchX 相同），駕駛台車輛不會再因此出錯。
- 牽引段位的上限以 `maxSpeed` 和 `accelerateions` 中較短的為準，在最高段不會一直重複扳把手的聲音。
- 緊急煞車鍵，以及切換前進、後退時，會使用該車自己的緊急煞車段，不再固定為 -8。
- 用 `setVehicleState` 設定超出範圍的段位，會停在該車的範圍內，不會繞回另一端。
- 行駛音依實際段位和該車自己的速度表判斷是否正在加速。
