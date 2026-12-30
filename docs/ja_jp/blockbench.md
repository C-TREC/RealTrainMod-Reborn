# Blockbench モデル（.bbmodel）

[追加パックの制作](pack-making.md) ｜ [ホームに戻る](../../README.ja.md)

## 概要

これまでは、Blockbench でモデルを作っても、OBJ か MQO に書き出さないと RTM で使えませんでした。直すたびに、また書き出しです。

RTMR では `.bbmodel` を直接読み込めます。設定ファイルの `modelFile` にファイルを指定するだけで、ほかの書き方は OBJ モデルと同じです。描画の最適化も同じように働きます。

スクリプトからグループの回転の中心を軸にパーツを動かしたり、Blockbench で作ったアニメーションを再生したりもできます。

## 設定ファイルの書き方

```json
{
  "name": "MyMachine",
  "model": {
    "modelFile": "mypack/my_model.bbmodel"
  },
  "machineType": "Light",
  "buttonTexture": "textures/mypack/button.png"
}
```

`.bbmodel` は `assets/minecraft/models/` の下に置いてください。パスの書き方は OBJ と同じです。\
列車、台車、信号、レール、機械など、設定ファイルに `modelFile` があるものなら何でも使えます。

## グループがそのままパーツになる

Blockbench のグループ名が、そのまま RTM のパーツ名になります。スクリプトの `new Parts("door_L")` は、同じ名前のグループに対応します。

グループの中にさらにグループがある場合、キューブとメッシュはいちばん内側のグループに属します。たとえば `body > door_L > handle` の中のキューブは `handle` のもので、`door_L` には含まれません。

そのほかの決まり：

- どのグループにも入っていないキューブやメッシュは、それ自身の名前で 1 つのパーツになります
- 同じ名前のグループは、どの階層にあっても 1 つのパーツにまとめられます
- 「エクスポート」（Export）をオフにしたグループと要素は読み込みません
- ロケーター（Locator）とヌルオブジェクト（Null Object）は形がないので、これも読み飛ばします

Blockbench で設定した回転は、そのまま形に反映されます。Blockbench で見えているとおりの形が、ゲームにも出てきます。

## 対応している要素

キューブ（Cube）は、面ごとの UV、ボックス UV（Box UV、ミラーを含む）、UV の回転、要素の回転、膨張（Inflate）に対応しています。テクスチャが「なし」の面は描画しません。

メッシュ（Mesh）は三角形と四角形に対応しています。四角形は、Blockbench の頂点の順番に従って 2 つの三角形に分けます。頂点が 5 つ以上の面は読み飛ばすので、先に分割しておいてください。\
メッシュをスムーズシェーディング（Smooth Shading）にすると、それが属するグループには滑らかな法線が使われます。

## 向きと縮尺

Blockbench の 16 ピクセルが、RTM の 1 ブロックに当たります。

モデルの正面は、Blockbench の北（−Z）です。読み込むときに RTM の正面（+Z）へ自動で向きを変えます。つまり、Y 軸まわりに 180 度回します。\
Java ブロック（Java Block/Item）形式で作ったモデルは、その前に、原点が中心になるよう水平方向へ移動します。

思った向きにならないときは、`bbmodelRotation` で X、Y、Z 軸まわりの角度を指定できます。適用の順序は、Blockbench の要素の回転と同じです。

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbmodelRotation": [0, 90, 0]
}
```

この項目を書くと、180 度の自動回転は行われません。たとえば `[0, 0, 0]` なら、Blockbench の向きのままになります。

## テクスチャ

テクスチャが `.bbmodel` に埋め込まれていれば（Blockbench の初期設定ではそうなります）、何も設定する必要はありません。同じ画像を複数のモデルで使っていても、読み込みは一度だけです。

リソースパックのテクスチャに替えたいときは、`textures` に Blockbench でのテクスチャ名とパスを書きます。

```json
"textures": [
  ["body.png", "textures/mypack/body_red.png"],
  ["glass", "", "AlphaBlend"]
]
```

- 名前の `.png` は、あってもなくてもかまいません
- 名前を `default` にすると、個別に指定していないすべてのテクスチャに適用されます
- 3 番目以降のオプション（`Light`、`AlphaBlend`、発光テクスチャなど）は OBJ モデルと同じです
- パスを空にすると、埋め込みの画像を使ったまま、オプションだけを適用します

Modded Entity や Bedrock のように、テクスチャを 1 枚しか使えない形式では、すべての面に既定のテクスチャが使われます。ファイルの中のほかのテクスチャは使われません。

黒と紫の市松模様が見えたら、そのテクスチャは埋め込まれておらず、`textures` にも指定がないということです。ログに `[bbmodel]` の警告が 1 行出ます。

## スクリプトでパーツを回す

これまでは、ドアなどのパーツを回すのに、回転の中心の座標を自分で測る必要がありました。\
今はグループの名前を書くだけで済みます。追加の宣言やインポートはいりません。

```js
function init(par1, par2) {
    door = renderer.registerParts(new Parts("door_L"));
}

function render(entity, pass, par3) {
    GL11.glPushMatrix();
    renderer.rotate(angle, 'Y', "door_L"); // door_L グループの回転の中心を軸に回す
    door.render(renderer);
    GL11.glPopMatrix();
}
```

`renderer.rotate(角度, 軸, グループ名)` の働きは、従来の `renderer.rotate(角度, 軸, x, y, z)` と同じです。違うのは、回転の中心に Blockbench の設定を使うことだけです。従来の書き方もそのまま使えます。

座標そのものが必要なときは、`renderer.getPivot(グループ名)` が `[x, y, z]` を返します。単位はブロックです。

この座標はゲーム内の位置に換算済みで、先ほどの向きの変換と `bbmodelRotation` も含まれています。ですから、あとから Blockbench で回転の中心を動かしても、スクリプトを直す必要はありません。

細かい注意点がいくつかあります。

- 同じ名前のグループが複数あるときは、最初のグループの回転の中心を使います
- モデルが `.bbmodel` でないときや、グループが見つからないときは、`getPivot` は `null` を返し、`rotate` は回転しません。ログに警告が 1 行出ますが、ゲームはそのまま動きます

### 自分で座標を書きたい場合

OBJ モデルと同じように、座標を自分で指定することもできます。ただし、Blockbench の数値は先に換算が必要です。

- 既定の向き：x と z にマイナスを付け、すべてを 16 で割ります。たとえば (12, 0, 33.6) は (-0.75, 0, -2.1) になります
- `bbmodelRotation: [0, 0, 0]` を書いた場合：16 で割るだけです
- Java ブロック形式：先に x と z からそれぞれ 8 を引きます

## Blockbench のアニメーションを再生する

Blockbench で作ったアニメーション（Animations）を、描画スクリプトで再生できます。

`.bbmodel` の中のアニメーションは自動で読み込まれます。統合版形式のアニメーションファイル（`.animation.json`）は `bbAnimations` に書いてください。パスの書き方は `modelFile` と同じです。

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbAnimations": ["mypack/my_model.animation.json"],
  "rendererPath": "scripts/mypack/RenderMyModel.js"
}
```

アニメーションには、汎用モデル、Modded Entity、統合版エンティティなど、ボーンのある形式が必要です。Java ブロック形式には動かせるボーンがないため、使えません。

あとは、各パーツを描画する前に `renderer.pose(entity, グループ名, アニメーション名, 時間)` を呼びます。

```js
function render(entity, pass, par3) {
    var t = (renderer.getSystemTimeMillis() % 100000) / 1000.0; // 例：時計から求めた秒数
    GL11.glPushMatrix();
    renderer.pose(entity, "door_L", "animation.door.open", t);
    door.render(renderer);
    GL11.glPopMatrix();
}
```

時間の単位は秒で、Blockbench のタイムラインの時間と同じです。どこまで再生するかはスクリプトが決めます。\
親グループの動きは子グループにも伝わります。たとえば `door_L` が `body` の中にあれば、`body` が動くと `door_L` も一緒に動きます。

### 複数のアニメーションを同時に再生する

アニメーションとそれぞれの時間を配列で書きます。たとえば `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])` のようにします。

アニメーションは順番に重ねられます。「上書き」（Override）に設定したアニメーションは、パーツをいったん元の姿勢に戻してから適用されます。ブレンドウェイト（Blend Weight）も有効です。

### ループモード

Blockbench と同じです。

- ループ（Loop）：長さを超えると、最初から繰り返します
- 最後のフレームで停止（Hold）：最後の姿勢で止まります
- 一回再生（Once）：長さを超えると適用されなくなり、パーツは元の姿勢に戻ります

アニメーションの長さ（秒）は `renderer.getAnimationLength(アニメーション名)` で取得でき、アニメーションがあるかどうかは `renderer.hasAnimation(アニメーション名)` で確かめられます。

### Molang

キーフレームには Molang の式を使えます。計算方法は Blockbench のプレビューと同じで、`math.` 関数（三角関数の単位は度）、条件式、`loop`、変数に対応しています。

使える `query.`：

- `query.anim_time`：アニメーションの時間
- `query.life_time`：スクリプトが指定した時間
- `query.delta_time`、`query.time_of_day`、`query.moon_phase`、`query.ground_speed`、`query.distance_from_camera`、`query.get_default_bone_pivot` など

これ以外の、値のない `query.` は 0 として扱い、ログに警告を 1 行残します。

スクリプトからアニメーションに数値を渡すには `renderer.setMolang(entity, "v.speed", 数値)` を、読み取るには `renderer.getMolang(entity, "v.speed")` を使います。変数はエンティティごとに持ち、アニメーションを切り替えても残ります。

Blockbench の「変数プレースホルダー」（Variable Placeholders）に `v.speed = 2` のように書いた値は、スクリプトが設定していないときの既定値になります。スライダーのようなプレビュー用の部品は 0 として扱います。

## 効果音、パーティクル、タイムライン

アニメーションの中の効果音、パーティクル、タイムラインは、スクリプトが `renderer.playAnimationEffects(entity, アニメーション名, 時間)` を呼ぶと実行されます。

普段は `render` の中で、描画のたびに呼べば十分です。前回呼んでから今までに通り過ぎたキーフレームを実行します。同じ時間で何度呼んでも、重ねて実行されることはありません。\
初回は、ちょうどその時間にあるキーフレームだけを実行します。ループするアニメーションが最初に戻ると、もう一度実行します。

「エフェクト」の欄には Minecraft の ID を書きます。

- 効果音：`minecraft:block.note_block.bell` など。リソースパックのサウンドも使えます
- パーティクル：`minecraft:flame` など

ロケーター（Locator）を指定すると、そのロケーターの今の位置に出ます。指定しなければモデルの原点です。\
パーティクルの「エフェクト前スクリプト」とタイムラインのスクリプトは、Molang として実行されます。変数の設定に使えます。\
効果音やパーティクルが見つからないときは読み飛ばし、ログに警告を 1 行残します。

## まだ対応していないもの

- アニメーションコントローラー（Animation Controllers）
- ヌルオブジェクトの IK と、アーマチュア（Armature）のボーン
- `anim_time_update`、`start_delay`、`loop_delay` など、時間に関する設定。時間は常にスクリプトが決めます
- 統合版のパーティクルエフェクトファイル（Snowstorm）
