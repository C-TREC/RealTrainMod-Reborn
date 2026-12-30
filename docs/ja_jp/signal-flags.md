# 手旗の合図

[追加パックの制作](pack-making.md) ｜ [ホームに戻る](../../README.ja.md)

## 概要

手旗を持ってブロック選択キー（初期設定ではマウスの中ボタン）を押し続けると、手旗のホイールが表示されます。

RTMR には「連結通告」「少し前へ」「止まれ」の 3 つの合図が入っています。ただ、合図は鉄道会社ごとに少しずつ違い、私たちだけですべてを用意することはできません。\
そこで、追加パックやリソースパックからも独自の合図を追加できるようにしました。動作は Blockbench で作ります。RTMR 0.3.7-beta 以降が必要です。

1 つの合図は、2 つのファイルでできています。

- 動作ファイル：ホイールに出す名前、必要な旗、旗を広げるか巻くか、どのアニメーションを再生するか
- アニメーションファイル：Blockbench から書き出した統合版のアニメーション（`.animation.json`）。1 つのファイルに複数入れられます

内蔵の合図も同じ形式です。参考にしたい方は [signal_flag_actions](../../common/src/main/resources/assets/rtm/signal_flag_actions) と [signal_flags.animation.json](../../common/src/main/resources/assets/rtm/animations/signal_flags.animation.json) をご覧ください。

## ファイルの場所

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

## 動作ファイル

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

## アニメーションを作る

手旗を 2 本持ったプレイヤーのテンプレート [signal_flag_poses.geo.json](../templates/signal_flag_poses.geo.json) を用意しました。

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

## 動作の終わり方

Blockbench のアニメーションのループモードで決まります。

| ループモード | ファイルの `loop` | 動作 |
|---|---|---|
| ループ（Loop） | `true` | 別の合図を選ぶまで繰り返します。 |
| 最後のフレームで停止（Hold） | `"hold_on_last_frame"` | 一度再生したあと、別の合図を選ぶまで最後の姿勢で止まります。 |
| 一回再生（Once） | `false` または省略 | 一度再生すると、自動で待機に戻ります。 |

## ゲームで確かめる

リソースパックとして作った場合は、変更したあと F3+T を押すと読み込み直されます。RTM の追加パックに入れた場合は、パック管理で再読み込みしてください。

ホイールに出てこないときや動きがおかしいときは、`logs/latest.log` の中の `[RTM] signal flag` で始まるメッセージを確認してください。

アニメーションは各プレイヤーのゲームで再生されるので、サーバーに入れる必要はありません。\
ただし、新しい動作がほかのプレイヤーにも見えるようにするには、その人も同じ追加パックかリソースパックを入れている必要があります。入れていない人には普段の姿勢で見えますが、旗を広げた状態と巻いた状態は正しく表示されます。

みなさんの地元の鉄道の合図が見られるのを、楽しみにしています！
