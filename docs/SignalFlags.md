# Hand signals for the signal flags in RealTrainMod:Reborn

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

---

## 繁體中文

### 概要

拿著手旗時按住選取方塊鍵（預設是滑鼠中鍵），就會出現手旗輪盤。

RTMR 內建了「連掛通告」、「微量靠近」和「停車」三個手勢，不過各家鐵路的手勢都不太一樣，我們不可能全部做完。\
所以追加包和資源包也可以加入自己的手勢，動作用 Blockbench 製作。需要 RTMR 0.3.7-beta 以上的版本。

一個手勢由兩個檔案組成：

- 動作檔：輪盤上的名稱、需要哪些旗子、旗子展開還是收起，以及播放哪一段動畫
- 動畫檔：Blockbench 匯出的基岩版動畫（`.animation.json`），一個檔案可以放很多段動畫

內建的手勢也是同樣的格式，想參考的話請看 [signal_flag_actions](../common/src/main/resources/assets/rtm/signal_flag_actions) 和 [signal_flags.animation.json](../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json)。

### 檔案的位置

下面以命名空間為 `abc_rail` 的追加包為例，加入一個舉起綠旗的「發車」手勢：

```
assets/abc_rail/
├─ signal_flag_actions/depart.json
├─ animations/flags.animation.json
└─ lang/
   ├─ en_us.json
   └─ zh_tw.json
```

動作檔一定要放在 `assets/<命名空間>/signal_flag_actions/`，動畫檔放在 `assets/` 底下的哪裡都可以。\
資料夾和檔案名稱請使用小寫英文字母、數字和底線。

手勢的 ID 由動作檔的位置決定，這個例子是 `abc_rail:depart`。\
請使用自己的命名空間，才不會和別人的追加包重複。

另外，資源包在相同的位置放入檔案，就會取代原本的手勢，所以也能用來替換內建的動作。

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

名稱使用翻譯鍵的話，請在 `lang/` 加入各語言的檔案，例如 `lang/zh_tw.json`：

```json
{
  "abc_rail.signal_flag.depart": "發車"
}
```

### 製作動畫

我們準備了一個範本 [signal_flag_poses.geo.json](signal_flag_poses.geo.json)，是拿著兩面手旗的玩家。

用 Blockbench 開啟，到動畫（Animate）分頁製作，再匯出成基岩版動畫檔就可以了。能夠活動的骨骼有四個：

| 骨骼 | 內容 |
|---|---|
| `rightArm` | 拿紅旗的手臂 |
| `leftArm` | 拿綠旗的手臂 |
| `rightItem` | 手中的紅旗 |
| `leftItem` | 手中的綠旗 |

製作時請留意：

- 一律以「紅旗在右手、綠旗在左手」製作，玩家拿反的時候，遊戲會自動把動作左右對調。
- 不要移動 `rightItem` 和 `leftItem` 的旋轉中心（pivot），也不要更改骨骼的名稱。
- 只會讀取旋轉（rotation），位置和縮放沒有作用。
- 關鍵影格支援線性和平滑（catmullrom）。數值只能是數字，Molang 運算式會當成 0。
- 沒有用到的骨骼會維持平常的姿勢，不用特別處理。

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

### 動作怎麼結束

由 Blockbench 動畫的循環模式決定：

| 循環模式 | 檔案中的 `loop` | 動作 |
|---|---|---|
| 循環（Loop） | `true` | 一直重複，直到選擇別的手勢。 |
| 停留在最後一格（Hold） | `"hold_on_last_frame"` | 播放一次後停在最後的姿勢，直到選擇別的手勢。 |
| 播放一次（Once） | `false` 或省略 | 播放一次後自動回到待機。 |

### 在遊戲中確認

做成資源包的話，修改後按 F3+T 就會重新讀取。放在 RTM 追加包裡的話，請在追加包管理器重新載入。

輪盤上沒有出現，或是動作不對的時候，請看 `logs/latest.log` 裡以 `[RTM] signal flag` 開頭的訊息。

動畫是由每位玩家自己的遊戲播放，伺服器不需要安裝。\
不過其他玩家也要裝同一個追加包或資源包，才看得到新的動作。沒有安裝的人會看到平常的姿勢，旗子的展開和收起仍然正確。

期待看到各位做出自己家鄉鐵路的手勢！

---

## 日本語

### 概要

手旗を持ってブロック選択キー（初期設定ではマウスの中ボタン）を押し続けると、手旗のホイールが表示されます。

RTMR には「連結通告」「少し前へ」「止まれ」の 3 つの合図が入っています。ただ、合図は鉄道会社ごとに少しずつ違い、私たちだけですべてを用意することはできません。\
そこで、追加パックやリソースパックからも独自の合図を追加できるようにしました。動作は Blockbench で作ります。RTMR 0.3.7-beta 以降が必要です。

1 つの合図は、2 つのファイルでできています。

- 動作ファイル：ホイールに出す名前、必要な旗、旗を広げるか巻くか、どのアニメーションを再生するか
- アニメーションファイル：Blockbench から書き出した統合版のアニメーション（`.animation.json`）。1 つのファイルに複数入れられます

内蔵の合図も同じ形式です。参考にしたい方は [signal_flag_actions](../common/src/main/resources/assets/rtm/signal_flag_actions) と [signal_flags.animation.json](../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json) をご覧ください。

### ファイルの場所

ここでは、名前空間が `abc_rail` の追加パックに、緑旗を上げる「発車」の合図を追加する例で説明します。

```
assets/abc_rail/
├─ signal_flag_actions/depart.json
├─ animations/flags.animation.json
└─ lang/
   ├─ en_us.json
   └─ ja_jp.json
```

動作ファイルは必ず `assets/<名前空間>/signal_flag_actions/` に置いてください。アニメーションファイルは、`assets/` の下ならどこでもかまいません。\
フォルダー名とファイル名には、英小文字、数字、アンダースコアを使ってください。

合図の ID は動作ファイルの場所で決まり、この例では `abc_rail:depart` になります。\
ほかの人の追加パックと重ならないように、自分の名前空間を使ってください。

また、リソースパックの同じ場所にファイルを置くと、元の合図と置き換わります。内蔵の動作を差し替えることもできます。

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
| `name` | ホイールに表示する名前。言語ファイルの翻訳キーでも、文字をそのまま書いてもかまいません。 |
| `order` | ホイールでの順番。小さいほど前になります。内蔵の動作は 10、20、30 なので、追加パックは 100 から始めるのがおすすめです。省略すると 1000 です。 |
| `needs` | 手に持っていなければならない旗。`"red"`、`"green"` で、両方書いてもかまいません。持っていないときは、この合図はホイールに出ません。 |
| `red`、`green` | 選んだあとの、その色の旗の状態。`"unfurled"`（広げる）、`"furled"`（巻く）、`"keep"`（そのまま）。省略すると `"keep"` です。 |
| `animation` | `file` はアニメーションファイルの場所で、`名前空間:パス` の形で書きます。`name` はファイルの中のアニメーションの名前です。 |
| `icon` | 省略できます。名前の下に出る小さなアイコンで、画像（`名前空間:textures/….png`、16×16 に拡大縮小されます）かアイテム ID（`minecraft:bell` など）を書けます。省略すると、この合図で使う旗が表示されます。 |

名前に翻訳キーを使う場合は、`lang/` に各言語のファイルを加えてください。`lang/ja_jp.json` の例：

```json
{
  "abc_rail.signal_flag.depart": "発車"
}
```

### アニメーションを作る

手旗を 2 本持ったプレイヤーのテンプレート [signal_flag_poses.geo.json](signal_flag_poses.geo.json) を用意しました。

Blockbench で開き、アニメーション（Animate）タブで動きを作って、統合版のアニメーションファイルとして書き出せば完成です。動かせるボーンは 4 つあります。

| ボーン | 内容 |
|---|---|
| `rightArm` | 赤旗を持つ腕 |
| `leftArm` | 緑旗を持つ腕 |
| `rightItem` | 手に持った赤旗 |
| `leftItem` | 手に持った緑旗 |

作るときは、次の点に注意してください。

- 必ず「赤旗は右手、緑旗は左手」で作ってください。プレイヤーが逆に持っているときは、ゲームが自動で動きを左右反転します。
- `rightItem` と `leftItem` の回転の中心（pivot）は動かさないでください。ボーンの名前も変えないでください。
- 読み込むのは回転（rotation）だけです。位置と拡大縮小は効きません。
- キーフレームは、直線と滑らか（catmullrom）に対応しています。値に使えるのは数値だけで、Molang の式は 0 として扱います。
- 使わないボーンは普段の姿勢のままなので、特に何もしなくて大丈夫です。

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

Blockbench のアニメーションのループモードで決まります。

| ループモード | ファイルの `loop` | 動作 |
|---|---|---|
| ループ（Loop） | `true` | 別の合図を選ぶまで繰り返します。 |
| 最後のフレームで停止（Hold） | `"hold_on_last_frame"` | 一度再生したあと、別の合図を選ぶまで最後の姿勢で止まります。 |
| 一回再生（Once） | `false` または省略 | 一度再生すると、自動で待機に戻ります。 |

### ゲームで確かめる

リソースパックとして作った場合は、変更したあと F3+T を押すと読み込み直されます。RTM の追加パックに入れた場合は、パック管理で再読み込みしてください。

ホイールに出てこないときや動きがおかしいときは、`logs/latest.log` の中の `[RTM] signal flag` で始まるメッセージを確認してください。

アニメーションは各プレイヤーのゲームで再生されるので、サーバーに入れる必要はありません。\
ただし、新しい動作がほかのプレイヤーにも見えるようにするには、その人も同じ追加パックかリソースパックを入れている必要があります。入れていない人には普段の姿勢で見えますが、旗を広げた状態と巻いた状態は正しく表示されます。

みなさんの地元の鉄道の合図が見られるのを、楽しみにしています！

---

## English

### Overview

Hold the pick block key (the middle mouse button by default) with a signal flag in hand, and the flag wheel appears.

RTMR comes with three signals: "Coupling notice", "Inch forward" and "Stop". But every railroad signals a little differently, and we could never make them all.\
So packs and resource packs can add signals of their own, with movements made in Blockbench. You need RTMR 0.3.7-beta or later.

A signal is made of two files:

- An action file: the name on the wheel, which flags are needed, whether they're unfurled or furled, and which animation to play
- An animation file: a Bedrock animation exported from Blockbench (`.animation.json`). One file can hold many animations

The built-in signals use the same format. If you'd like an example, see [signal_flag_actions](../common/src/main/resources/assets/rtm/signal_flag_actions) and [signal_flags.animation.json](../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json).

### Where the files go

Here's an example: a pack with the namespace `abc_rail` that adds a "Depart" signal, raising the green flag:

```
assets/abc_rail/
├─ signal_flag_actions/depart.json
├─ animations/flags.animation.json
└─ lang/
   ├─ en_us.json
   └─ zh_tw.json
```

Action files must be in `assets/<namespace>/signal_flag_actions/`. Animation files can be anywhere under `assets/`.\
Use lowercase letters, digits and underscores for folder and file names.

The ID of a signal comes from where its action file is. In this example it's `abc_rail:depart`.\
Please use your own namespace so that it doesn't clash with someone else's pack.

Also, if a resource pack has a file in the same place, it replaces the original signal. So you can use this to replace the built-in ones too.

### The action file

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

| Field | Description |
|---|---|
| `name` | The name shown on the wheel. It can be a translation key from a language file, or just plain text. |
| `order` | The order on the wheel, smaller numbers first. The built-in signals are 10, 20 and 30; we suggest starting from 100 for packs. 1000 if left out. |
| `needs` | The flags that must be in hand: `"red"`, `"green"`, or both. If they aren't, the wheel doesn't show this signal. |
| `red`, `green` | What happens to the flag of that color when the signal is chosen: `"unfurled"`, `"furled"` or `"keep"` (stays as it is). `"keep"` if left out. |
| `animation` | `file` is where the animation file is, written as `namespace:path`. `name` is the name of the animation in that file. |
| `icon` | Optional. A small icon below the name. It can be an image (`namespace:textures/….png`, scaled to 16×16) or an item ID (such as `minecraft:bell`). If left out, the flags used by the signal are shown. |

If you use a translation key for the name, add a file for each language to `lang/`, for example `lang/en_us.json`:

```json
{
  "abc_rail.signal_flag.depart": "Depart"
}
```

### Making the animation

We've prepared a template, [signal_flag_poses.geo.json](signal_flag_poses.geo.json). It's a player holding both flags.

Open it in Blockbench, make your animation in the Animate tab, and export it as a Bedrock animation file. That's it. There are four bones you can move:

| Bone | What it is |
|---|---|
| `rightArm` | The arm holding the red flag |
| `leftArm` | The arm holding the green flag |
| `rightItem` | The red flag in the hand |
| `leftItem` | The green flag in the hand |

While you're making it, keep in mind:

- Always work with the red flag in the right hand and the green flag in the left. If a player holds them the other way around, the game mirrors the movement automatically.
- Don't move the pivots of `rightItem` and `leftItem`, and don't rename the bones.
- Only rotation is read. Position and scale have no effect.
- Keyframes support linear and smooth (catmullrom). Values must be numbers; Molang expressions count as 0.
- Bones you don't use keep their usual pose. You don't need to do anything about them.

The animation file for "Depart", `animations/flags.animation.json`:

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

This depends on the loop mode of the Blockbench animation:

| Loop mode | `loop` in the file | What happens |
|---|---|---|
| Loop | `true` | Repeats until another signal is chosen. |
| Hold | `"hold_on_last_frame"` | Plays once and stays in the last pose until another signal is chosen. |
| Once | `false` or left out | Plays once and then goes back to standby. |

### Checking it in the game

If you've made a resource pack, press F3+T after a change to load it again. If it's in an RTM add-on pack, reload it in the pack manager.

If it doesn't show up on the wheel or the movement is wrong, look in `logs/latest.log` for messages starting with `[RTM] signal flag`.

The animation is played by each player's own game, so the server doesn't need to install anything.\
Other players do need the same pack or resource pack to see the new movement, though. Those without it see the usual pose, but whether the flags are unfurled or furled is still shown correctly.

We're looking forward to seeing the signals of your own local railroad!
