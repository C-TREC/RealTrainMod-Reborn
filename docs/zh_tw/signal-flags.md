# 手旗的手勢

[追加包製作](pack-making.md) ｜ [回到首頁](../../README.md)

## 概要

拿著手旗時按住選取方塊鍵（預設是滑鼠中鍵），就會出現手旗輪盤。

RTMR 內建了「連掛通告」、「微量靠近」和「停車」三個手勢，不過各家鐵路的手勢都不太一樣，我們不可能全部做完。\
所以追加包和資源包也可以加入自己的手勢，動作用 Blockbench 製作。需要 RTMR 0.3.7-beta 以上的版本。

一個手勢由兩個檔案組成：

- 動作檔：輪盤上的名稱、需要哪些旗子、旗子展開還是收起，以及播放哪一段動畫
- 動畫檔：Blockbench 匯出的基岩版動畫（`.animation.json`），一個檔案可以放很多段動畫

內建的手勢也是同樣的格式，想參考的話請看 [signal_flag_actions](../../common/src/main/resources/assets/rtm/signal_flag_actions) 和 [signal_flags.animation.json](../../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json)。

## 檔案的位置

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

## 動作檔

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

## 製作動畫

我們準備了一個範本 [signal_flag_poses.geo.json](../templates/signal_flag_poses.geo.json)，是拿著兩面手旗的玩家。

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

## 動作怎麼結束

由 Blockbench 動畫的循環模式決定：

| 循環模式 | 檔案中的 `loop` | 動作 |
|---|---|---|
| 循環（Loop） | `true` | 一直重複，直到選擇別的手勢。 |
| 停留在最後一格（Hold） | `"hold_on_last_frame"` | 播放一次後停在最後的姿勢，直到選擇別的手勢。 |
| 播放一次（Once） | `false` 或省略 | 播放一次後自動回到待機。 |

## 在遊戲中確認

做成資源包的話，修改後按 F3+T 就會重新讀取。放在 RTM 追加包裡的話，請在追加包管理器重新載入。

輪盤上沒有出現，或是動作不對的時候，請看 `logs/latest.log` 裡以 `[RTM] signal flag` 開頭的訊息。

動畫是由每位玩家自己的遊戲播放，伺服器不需要安裝。\
不過其他玩家也要裝同一個追加包或資源包，才看得到新的動作。沒有安裝的人會看到平常的姿勢，旗子的展開和收起仍然正確。

期待看到各位做出自己家鄉鐵路的手勢！
