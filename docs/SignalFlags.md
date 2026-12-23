# Hand signals for the signal flags in RealTrainMod:Reborn

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

---

## 繁體中文

### 概要

拿著手旗時按住選取方塊鍵（預設為滑鼠中鍵），會出現手旗輪盤。追加包和資源包可以在輪盤中加入自己的手勢，動作用 Blockbench 製作。需要 RTMR 0.3.7-beta 以上的版本。

一個手勢由兩個檔案組成：

- 動作檔：決定輪盤上的名稱、需要的旗子、旗子要展開還是收起，以及播放哪一段動畫。
- 動畫檔：Blockbench 匯出的基岩版動畫（`.animation.json`）。一個檔案可以放很多段動畫。

RTMR 內建的「連掛通告」、「微量靠近」、「停車」也是同樣的格式，可以參考 [signal_flag_actions](../common/src/main/resources/assets/rtm/signal_flag_actions) 和 [signal_flags.animation.json](../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json)。

### 檔案的位置

下面的例子是命名空間為 `abc_rail` 的追加包，加入一個舉起綠旗的「發車」手勢：

```
assets/abc_rail/
├─ signal_flag_actions/depart.json
├─ animations/flags.animation.json
└─ lang/
   ├─ en_us.json
   └─ zh_tw.json
```

動作檔一定要放在 `assets/<命名空間>/signal_flag_actions/`，動畫檔可以放在 `assets/` 底下的任何位置。資料夾和檔案名稱請使用小寫英文字母、數字和底線。

手勢的 ID 由動作檔的位置決定，這個例子是 `abc_rail:depart`。請使用自己的命名空間，避免和其他追加包重複。資源包如果放入相同位置的檔案，就會取代原本的手勢，因此也能用來替換內建的動作。

### 動作檔

`signal_flag_actions/depart.json`：

```json
{
  "name": "abc_rail.signal_flag.depart",
  "order": 100,
  "needs": ["green"],
  "red": "furled",
  "green": "unfurled",
  "animation": {
    "file": "abc_rail:animations/flags.animation.json",
    "name": "animation.abc_rail.depart"
  }
}
```

| 欄位 | 說明 |
|---|---|
| `name` | 輪盤上顯示的名稱。可以是語言檔中的翻譯鍵，也可以直接寫文字。 |
| `order` | 輪盤上的順序，數字小的在前面。內建動作是 10、20、30，追加包建議從 100 開始。省略時為 1000。 |
| `needs` | 必須拿在手上的旗子：`"red"`、`"green"`，可以兩者都寫。手上沒有時，輪盤不會顯示這個手勢。 |
| `red`、`green` | 選擇後該顏色旗子的狀態：`"unfurled"`（展開）、`"furled"`（收起）、`"keep"`（維持原樣）。省略時為 `"keep"`。 |
| `animation` | `file` 是動畫檔的位置，寫成 `命名空間:路徑`；`name` 是檔案中動畫的名稱。 |
| `icon` | 可省略。名稱下方的小圖示，可以寫圖片（`命名空間:textures/….png`，會縮放成 16×16）或物品 ID（例如 `minecraft:bell`）。省略時顯示這個手勢使用的旗子。 |

名稱使用翻譯鍵時，請在 `lang/` 中加入各語言的檔案，例如 `lang/zh_tw.json`：

```json
{
  "abc_rail.signal_flag.depart": "發車"
}
```

### 製作動畫

範本 [signal_flag_poses.geo.json](signal_flag_poses.geo.json) 是拿著兩面手旗的玩家。在 Blockbench 中開啟後，到動畫（Animate）分頁製作，再匯出成基岩版動畫檔。可以活動的骨骼有四個：

| 骨骼 | 內容 |
|---|---|
| `rightArm` | 拿紅旗的手臂 |
| `leftArm` | 拿綠旗的手臂 |
| `rightItem` | 手中的紅旗 |
| `leftItem` | 手中的綠旗 |

- 請一律以「紅旗在右手、綠旗在左手」製作。玩家左右手相反時，遊戲會自動把動作左右對調。
- 動畫沒有用到的骨骼會維持平常的姿勢。
- 請不要移動 `rightItem` 和 `leftItem` 的旋轉中心（pivot），也不要更改骨骼的名稱。
- 只會讀取旋轉（rotation），位置和縮放沒有作用。
- 關鍵影格支援線性和平滑（catmullrom）插值。數值只能是數字，Molang 運算式會被當成 0。

「發車」的動畫檔 `animations/flags.animation.json`：

```json
{
  "format_version": "1.8.0",
  "animations": {
    "animation.abc_rail.depart": {
      "loop": "hold_on_last_frame",
      "animation_length": 0.5,
      "bones": {
        "leftArm": {
          "rotation": {
            "0.0": [-20, 0, 0],
            "0.5": [-170, 0, 0]
          }
        },
        "leftItem": {
          "rotation": [90, 0, 0]
        }
      }
    }
  }
}
```

### 動作結束的方式

由 Blockbench 動畫的循環模式決定：

| 循環模式 | 檔案中的 `loop` | 動作 |
|---|---|---|
| 循環（Loop） | `true` | 一直重複，直到選擇別的手勢。 |
| 停留在最後一格（Hold） | `"hold_on_last_frame"` | 播放一次後停在最後的姿勢，直到選擇別的手勢。 |
| 播放一次（Once） | `false` 或省略 | 播放一次後自動回到待機。 |

### 在遊戲中確認

使用資源包時，修改後按 F3+T 就會重新讀取。使用 RTM 追加包時，請在追加包管理畫面重新載入。讀不到檔案或找不到動畫時，記錄檔（`logs/latest.log`）中會出現以 `[RTM] signal flag` 開頭的訊息。

動畫由每位玩家的遊戲自己播放，伺服器不需要安裝。其他玩家也要安裝同一個追加包或資源包，才看得到新增的動作；沒有安裝的玩家看到的是平常的姿勢，但旗子的展開和收起仍然正確。

---

## 日本語

### 概要

手旗を持ってブロック選択キー（初期設定は中クリック）を押し続けると、手旗のホイールが表示されます。追加パックやリソースパックは、Blockbench で作成した動作を使って、このホイールに独自の合図を追加できます。RTMR 0.3.7-beta 以降が必要です。

1 つの合図は次の 2 つのファイルで構成されます。

- 動作ファイル：ホイールに表示する名前、必要な旗、旗を広げるか巻くか、再生するアニメーションを指定します。
- アニメーションファイル：Blockbench から書き出した統合版のアニメーション（`.animation.json`）です。1 つのファイルに複数のアニメーションを入れられます。

RTMR 内蔵の「連結通告」「少し前へ」「止まれ」も同じ形式です。[signal_flag_actions](../common/src/main/resources/assets/rtm/signal_flag_actions) と [signal_flags.animation.json](../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json) を参考にしてください。

### ファイルの配置

次の例は、名前空間 `abc_rail` の追加パックに、緑旗を上げる「発車」の合図を追加するものです。

```
assets/abc_rail/
├─ signal_flag_actions/depart.json
├─ animations/flags.animation.json
└─ lang/
   ├─ en_us.json
   └─ zh_tw.json
```

動作ファイルは必ず `assets/<名前空間>/signal_flag_actions/` に置いてください。アニメーションファイルは `assets/` の中であればどこに置いてもかまいません。フォルダー名とファイル名には、小文字の英字、数字、アンダースコアを使ってください。

合図の ID は動作ファイルの場所で決まり、この例では `abc_rail:depart` になります。他のパックと重ならないように、独自の名前空間を使ってください。リソースパックの同じ場所にファイルを置くと元の合図が置き換わるため、内蔵の動作を差し替えることもできます。

### 動作ファイル

`signal_flag_actions/depart.json`：

```json
{
  "name": "abc_rail.signal_flag.depart",
  "order": 100,
  "needs": ["green"],
  "red": "furled",
  "green": "unfurled",
  "animation": {
    "file": "abc_rail:animations/flags.animation.json",
    "name": "animation.abc_rail.depart"
  }
}
```

| 項目 | 説明 |
|---|---|
| `name` | ホイールに表示する名前です。言語ファイルの翻訳キーのほか、文字をそのまま書くこともできます。 |
| `order` | ホイールでの順番です。小さいほど前になります。内蔵の動作は 10、20、30 なので、追加パックでは 100 以上をおすすめします。省略すると 1000 です。 |
| `needs` | 手に持っている必要がある旗です。`"red"` と `"green"` を指定でき、両方書くこともできます。持っていないときは、ホイールに表示されません。 |
| `red`、`green` | 選んだ後の各色の旗の状態です。`"unfurled"`（広げる）、`"furled"`（巻く）、`"keep"`（そのまま）から選びます。省略すると `"keep"` です。 |
| `animation` | `file` はアニメーションファイルの場所で、`名前空間:パス` の形で書きます。`name` はファイル内のアニメーションの名前です。 |
| `icon` | 省略できます。名前の下に表示する小さなアイコンで、画像（`名前空間:textures/….png`、16×16 に縮小・拡大されます）またはアイテム ID（`minecraft:bell` など）を指定します。省略すると、その合図で使う旗が表示されます。 |

名前に翻訳キーを使う場合は、`lang/` に各言語のファイルを追加してください。`lang/ja_jp.json` の例：

```json
{
  "abc_rail.signal_flag.depart": "発車"
}
```

### アニメーションの作成

テンプレート [signal_flag_poses.geo.json](signal_flag_poses.geo.json) は、両手に手旗を持ったプレイヤーです。Blockbench で開き、アニメーション（Animate）タブで動作を作成して、統合版のアニメーションファイルとして書き出してください。動かせるボーンは次の 4 つです。

| ボーン | 内容 |
|---|---|
| `rightArm` | 赤旗を持つ腕 |
| `leftArm` | 緑旗を持つ腕 |
| `rightItem` | 手に持った赤旗 |
| `leftItem` | 手に持った緑旗 |

- 必ず「赤旗が右手、緑旗が左手」の状態で作成してください。プレイヤーが逆の手に持っているときは、ゲームが動作を左右反転します。
- アニメーションで使っていないボーンは、通常の姿勢のままです。
- `rightItem` と `leftItem` の回転の中心（pivot）は動かさず、ボーンの名前も変えないでください。
- 読み込まれるのは回転（rotation）だけです。位置と拡大縮小は反映されません。
- キーフレームの補間は、直線と滑らか（catmullrom）に対応しています。値に使えるのは数値だけで、Molang の式は 0 として扱われます。

「発車」のアニメーションファイル `animations/flags.animation.json`：

```json
{
  "format_version": "1.8.0",
  "animations": {
    "animation.abc_rail.depart": {
      "loop": "hold_on_last_frame",
      "animation_length": 0.5,
      "bones": {
        "leftArm": {
          "rotation": {
            "0.0": [-20, 0, 0],
            "0.5": [-170, 0, 0]
          }
        },
        "leftItem": {
          "rotation": [90, 0, 0]
        }
      }
    }
  }
}
```

### 動作の終わり方

Blockbench のアニメーションのループ設定で決まります。

| ループ設定 | ファイル内の `loop` | 動作 |
|---|---|---|
| ループ（Loop） | `true` | 別の合図を選ぶまで繰り返します。 |
| 最後のフレームで停止（Hold） | `"hold_on_last_frame"` | 1 回再生し、別の合図を選ぶまで最後の姿勢を保ちます。 |
| 1 回再生（Once） | `false` または省略 | 1 回再生すると、自動で待機に戻ります。 |

### ゲーム内での確認

リソースパックの場合は、変更後に F3+T を押すと読み込み直されます。RTM の追加パックの場合は、パック管理画面で再読み込みしてください。ファイルを読み込めないときやアニメーションが見つからないときは、ログ（`logs/latest.log`）に `[RTM] signal flag` で始まるメッセージが出ます。

アニメーションは各プレイヤーのゲームで再生されるため、サーバーに入れる必要はありません。追加した動作を他のプレイヤーに見せるには、相手も同じ追加パックまたはリソースパックを入れている必要があります。入れていないプレイヤーには通常の姿勢で表示されますが、旗を広げたり巻いたりした状態は正しく表示されます。

---

## English

### Overview

Holding the pick block key (middle mouse button by default) with a signal flag in hand opens the flag wheel. Add-on packs and resource packs can add their own hand signals to it, with movements made in Blockbench. RTMR 0.3.7-beta or later is required.

A signal consists of two files:

- An action file, which sets the name on the wheel, the flags it needs, whether they are unfurled or furled, and the animation to play.
- An animation file, exported from Blockbench as a Bedrock animation (`.animation.json`). One file can hold several animations.

The built-in signals "Coupling notice", "Inch forward" and "Stop" use the same format. See [signal_flag_actions](../common/src/main/resources/assets/rtm/signal_flag_actions) and [signal_flags.animation.json](../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json) for reference.

### Where the files go

This example is an add-on pack with the namespace `abc_rail` that adds a "Depart" signal, raising the green flag:

```
assets/abc_rail/
├─ signal_flag_actions/depart.json
├─ animations/flags.animation.json
└─ lang/
   ├─ en_us.json
   └─ zh_tw.json
```

Action files must be in `assets/<namespace>/signal_flag_actions/`. Animation files can be anywhere under `assets/`. Use lower-case letters, digits and underscores in folder and file names.

The ID of a signal comes from the location of its action file, here `abc_rail:depart`. Use a namespace of your own so that it does not clash with other packs. A resource pack with a file at the same location replaces the original signal, which can also be used to change the built-in ones.

### Action file

`signal_flag_actions/depart.json`:

```json
{
  "name": "abc_rail.signal_flag.depart",
  "order": 100,
  "needs": ["green"],
  "red": "furled",
  "green": "unfurled",
  "animation": {
    "file": "abc_rail:animations/flags.animation.json",
    "name": "animation.abc_rail.depart"
  }
}
```

| Entry | Description |
|---|---|
| `name` | The name on the wheel: a translation key from a language file, or plain text. |
| `order` | The position on the wheel, smaller numbers first. The built-in signals use 10, 20 and 30; 100 and up is recommended for packs. The default is 1000. |
| `needs` | The flags that must be held: `"red"`, `"green"` or both. The signal is not shown on the wheel without them. |
| `red`, `green` | What choosing the signal does to the flag of that colour: `"unfurled"`, `"furled"` or `"keep"` (no change). The default is `"keep"`. |
| `animation` | `file` is the location of the animation file, written as `namespace:path`, and `name` is the name of the animation in it. |
| `icon` | Optional. A small icon below the name: an image (`namespace:textures/….png`, scaled to 16×16) or an item ID such as `minecraft:bell`. Without it, the flags used by the signal are shown. |

If the name is a translation key, add a file for each language to `lang/`, for example `lang/en_us.json`:

```json
{
  "abc_rail.signal_flag.depart": "Depart"
}
```

### Making the animation

The template [signal_flag_poses.geo.json](signal_flag_poses.geo.json) is a player holding both flags. Open it in Blockbench, make the movement in the Animate tab, and export it as a Bedrock animation file. Four bones can be moved:

| Bone | Content |
|---|---|
| `rightArm` | The arm with the red flag |
| `leftArm` | The arm with the green flag |
| `rightItem` | The red flag in the hand |
| `leftItem` | The green flag in the hand |

- Always animate with the red flag in the right hand and the green flag in the left hand. When a player holds them the other way round, the game mirrors the movement.
- Bones that the animation does not use keep their usual pose.
- Do not move the pivots of `rightItem` and `leftItem`, and do not rename the bones.
- Only rotation is read. Position and scale have no effect.
- Keyframes can use linear or smooth (catmullrom) interpolation. Values must be numbers; Molang expressions are treated as 0.

The animation file of "Depart", `animations/flags.animation.json`:

```json
{
  "format_version": "1.8.0",
  "animations": {
    "animation.abc_rail.depart": {
      "loop": "hold_on_last_frame",
      "animation_length": 0.5,
      "bones": {
        "leftArm": {
          "rotation": {
            "0.0": [-20, 0, 0],
            "0.5": [-170, 0, 0]
          }
        },
        "leftItem": {
          "rotation": [90, 0, 0]
        }
      }
    }
  }
}
```

### How a signal ends

This is set by the loop mode of the Blockbench animation:

| Loop mode | `loop` in the file | Result |
|---|---|---|
| Loop | `true` | Repeats until another signal is chosen. |
| Hold | `"hold_on_last_frame"` | Plays once and keeps the last pose until another signal is chosen. |
| Once | `false` or left out | Plays once and returns to stand by. |

### Checking it in the game

For a resource pack, press F3+T after a change to load it again. For an RTM add-on pack, reload the packs in the pack manager. When a file cannot be read or an animation is not found, the log (`logs/latest.log`) has a message starting with `[RTM] signal flag`.

The animations are played by each player's own game, so the server does not need the pack. Other players must have the same add-on pack or resource pack to see the added movements. Players without it see the usual pose, but the flags are still shown unfurled or furled correctly.
