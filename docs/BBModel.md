# Blockbench Models (.bbmodel) in RealTrainMod:Reborn

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

---

## 繁體中文

### 概要

以前用 Blockbench 做好模型，要先匯出成 OBJ 或 MQO 才能放進 RTM，每改一次就要再匯出一次。

現在 RTMR 可以直接讀取 `.bbmodel`，在設定檔的 `modelFile` 填入檔案就好，其他寫法和 OBJ 模型相同，繪製上的優化也一樣會套用。

另外也可以在腳本中照著群組的旋轉中心轉動部件，或是播放在 Blockbench 裡做好的動畫。

### 設定檔的寫法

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

`.bbmodel` 請放在 `assets/minecraft/models/` 底下，路徑的寫法和 OBJ 相同。\
列車、轉向架、號誌、軌道、裝置，只要設定檔裡有 `modelFile` 就能使用。

### 群組就是部件

Blockbench 的群組名稱就是 RTM 的部件名稱，腳本裡的 `new Parts("door_L")` 會對應到同名的群組。

群組裡還有群組的時候，方塊和網格屬於最內層的那一個。例如 `body > door_L > handle` 裡的方塊屬於 `handle`，不屬於 `door_L`。

其他規則：

- 不在任何群組裡的方塊或網格，會用自己的名稱成為一個部件
- 名稱相同的群組會合併成同一個部件，不管在哪一層
- 取消「匯出」（Export）的群組和元素不會讀取
- 定位點（Locator）和空物件（Null Object）沒有形狀，也會略過

在 Blockbench 裡設定的旋轉會直接反映在形狀上，看到什麼樣子，遊戲裡就是什麼樣子。

### 支援的元素

方塊（Cube）支援逐面 UV、方塊 UV（Box UV，包含鏡像）、UV 旋轉、元素旋轉和膨脹（Inflate）。貼圖設為「無」的面不會繪製。

網格（Mesh）支援三角形和四邊形，四邊形會依照 Blockbench 的頂點順序分成兩個三角形。五個頂點以上的面會略過，請先切開。\
網格設為平滑著色（Smooth Shading）時，所屬的群組會使用平滑法線。

### 方向與比例

Blockbench 的 16 像素等於 RTM 的 1 格。

Blockbench 的北方（−Z）是模型的正面，載入時會自動轉成 RTM 的正面（+Z），也就是繞 Y 軸轉 180 度。\
用 Java 方塊（Java Block/Item）格式製作的模型，會先在水平方向移到以原點為中心。

如果方向不是你要的，可以用 `bbmodelRotation` 指定繞 X、Y、Z 軸的角度，套用順序和 Blockbench 元素的旋轉相同：

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbmodelRotation": [0, 90, 0]
}
```

寫了這個欄位之後就不會再自動轉 180 度，例如 `[0, 0, 0]` 會維持 Blockbench 的方向。

### 貼圖

貼圖內嵌在 `.bbmodel` 裡的話（Blockbench 預設就是這樣），什麼都不用設定。相同的圖片用在好幾個模型上，也只會載入一次。

想改用資源包裡的貼圖，請在 `textures` 填入 Blockbench 裡的貼圖名稱和路徑：

```json
"textures": [
  ["body.png", "textures/mypack/body_red.png"],
  ["glass", "", "AlphaBlend"]
]
```

- 名稱有沒有寫 `.png` 都可以
- 名稱寫 `default`，會套用到所有沒有個別指定的貼圖
- 第三個欄位之後的選項（`Light`、`AlphaBlend`、發光貼圖等）和 OBJ 模型相同
- 路徑留空就是繼續使用內嵌的圖片，只套用選項

至於 Modded Entity、Bedrock 這類只能使用一張貼圖的格式，所有的面都會使用預設貼圖，檔案裡的其他貼圖不會用到。

如果看到黑紫色的格子，代表那張貼圖沒有內嵌，也沒有在 `textures` 裡指定，記錄檔會有一行 `[bbmodel]` 的警告。

### 在腳本中轉動部件

以前要轉動車門之類的部件，得自己量出旋轉中心的座標。\
現在直接寫群組的名稱就好，不用額外宣告或匯入：

```js
function init(par1, par2) {
    door = renderer.registerParts(new Parts("door_L"));
}

function render(entity, pass, par3) {
    GL11.glPushMatrix();
    renderer.rotate(angle, 'Y', "door_L"); // 以 door_L 群組的旋轉中心為軸旋轉
    door.render(renderer);
    GL11.glPopMatrix();
}
```

`renderer.rotate(角度, 軸, 群組名稱)` 和原本的 `renderer.rotate(角度, 軸, x, y, z)` 效果相同，只是旋轉中心改用 Blockbench 裡的設定。原本的寫法一樣可以使用。

需要座標本身的話，`renderer.getPivot(群組名稱)` 會傳回 `[x, y, z]`，單位是格。

座標已經換算成遊戲裡的位置，包含前面提到的方向轉換和 `bbmodelRotation`。所以之後在 Blockbench 裡移動旋轉中心，腳本不用跟著改。

有幾個小地方要留意：

- 有好幾個同名的群組時，使用第一個群組的旋轉中心
- 模型不是 `.bbmodel` 或找不到群組時，`getPivot` 傳回 `null`，`rotate` 不會旋轉，記錄檔會有一行警告，遊戲會照常執行

#### 想自己寫座標

也可以像 OBJ 模型那樣自己指定座標，不過 Blockbench 裡的數值要先換算：

- 預設方向：x 和 z 加上負號，再全部除以 16。例如 (12, 0, 33.6) 會變成 (-0.75, 0, -2.1)
- 寫了 `bbmodelRotation: [0, 0, 0]`：只要除以 16
- Java 方塊格式：先把 x 和 z 各減去 8

### 播放 Blockbench 動畫

在 Blockbench 裡做好的動畫（Animations），可以在繪製腳本中播放。

`.bbmodel` 裡面的動畫會自動讀取。基岩版格式的動畫檔（`.animation.json`）則寫在 `bbAnimations`，路徑的寫法和 `modelFile` 相同：

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbAnimations": ["mypack/my_model.animation.json"],
  "rendererPath": "scripts/mypack/RenderMyModel.js"
}
```

動畫需要有骨架的格式，像是通用模型、Modded Entity、基岩版實體等。Java 方塊格式沒有可以活動的骨骼，所以不能使用。

接著在繪製每個部件之前，呼叫 `renderer.pose(entity, 群組名稱, 動畫名稱, 時間)`：

```js
function render(entity, pass, par3) {
    var t = (renderer.getSystemTimeMillis() % 100000) / 1000.0; // 例：以時鐘換算的秒數
    GL11.glPushMatrix();
    renderer.pose(entity, "door_L", "animation.door.open", t);
    door.render(renderer);
    GL11.glPopMatrix();
}
```

時間的單位是秒，和 Blockbench 時間軸上的時間相同，要播到哪裡由腳本決定。\
父群組的動作會帶動子群組，例如 `door_L` 在 `body` 裡面，`body` 動的時候 `door_L` 也會跟著動。

#### 同時播放好幾個動畫

用陣列寫出動畫和各自的時間，例如 `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])`。

動畫會照順序疊加。設定為「覆蓋」（Override）的動畫，會先把部件恢復成原本的姿勢再套用。混合權重（Blend Weight）也有效。

#### 循環模式

和 Blockbench 相同：

- 循環（Loop）：超過長度後從頭重複
- 停留在最後一格（Hold）：停在最後的姿勢
- 播放一次（Once）：超過長度後不再套用，部件回到原本的姿勢

`renderer.getAnimationLength(動畫名稱)` 可以取得動畫的長度（秒），`renderer.hasAnimation(動畫名稱)` 可以確認動畫是否存在。

#### Molang

關鍵影格可以使用 Molang 運算式，計算方式和 Blockbench 的預覽相同，包含 `math.` 函式（三角函數的單位是度）、條件式、`loop` 和變數。

可以使用的 `query.`：

- `query.anim_time`：動畫時間
- `query.life_time`：腳本指定的時間
- `query.delta_time`、`query.time_of_day`、`query.moon_phase`、`query.ground_speed`、`query.distance_from_camera`、`query.get_default_bone_pivot` 等

其他沒有值的 `query.` 會當成 0，並在記錄檔留下一行警告。

腳本想把數值交給動畫，請用 `renderer.setMolang(entity, "v.speed", 數值)`，讀取則是 `renderer.getMolang(entity, "v.speed")`。變數屬於各個實體，換動畫時也會保留。

Blockbench「變數預覽」（Variable Placeholders）裡寫成 `v.speed = 2` 的數值，會在腳本沒有設定時當成預設值。滑桿之類預覽用的控制項則當成 0。

### 音效、粒子與時間軸

動畫裡的音效、粒子和時間軸，由腳本呼叫 `renderer.playAnimationEffects(entity, 動畫名稱, 時間)` 觸發。

通常在 `render` 裡每次繪製時呼叫就好，它會執行上次呼叫之後經過的關鍵影格，同一個時間呼叫好幾次也不會重複觸發。\
第一次呼叫只會執行剛好在那個時間的關鍵影格。循環的動畫從頭重複時，會再觸發一次。

「效果」這一欄要填的是 Minecraft 的 ID：

- 音效：例如 `minecraft:block.note_block.bell`，也可以是資源包裡的音效
- 粒子：例如 `minecraft:flame`

有指定定位點（Locator）時，會出現在定位點目前的位置，沒有指定就是模型的原點。\
粒子的「效果前腳本」和時間軸的腳本會以 Molang 執行，可以用來設定變數。\
找不到音效或粒子時會略過，並在記錄檔留下一行警告。

### 目前還不支援的

- 動畫控制器（Animation Controllers）
- 空物件的 IK，以及骨架（Armature）的骨骼
- `anim_time_update`、`start_delay`、`loop_delay` 等和時間有關的設定，時間一律由腳本決定
- 基岩版的粒子效果檔（Snowstorm）

---

## 日本語

### 概要

これまでは、Blockbench でモデルを作っても、OBJ か MQO に書き出さないと RTM で使えませんでした。直すたびに、また書き出しです。

RTMR では `.bbmodel` を直接読み込めます。設定ファイルの `modelFile` にファイルを指定するだけで、ほかの書き方は OBJ モデルと同じです。描画の最適化も同じように働きます。

スクリプトからグループの回転の中心を軸にパーツを動かしたり、Blockbench で作ったアニメーションを再生したりもできます。

### 設定ファイルの書き方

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

### グループがそのままパーツになる

Blockbench のグループ名が、そのまま RTM のパーツ名になります。スクリプトの `new Parts("door_L")` は、同じ名前のグループに対応します。

グループの中にさらにグループがある場合、キューブとメッシュはいちばん内側のグループに属します。たとえば `body > door_L > handle` の中のキューブは `handle` のもので、`door_L` には含まれません。

そのほかの決まり：

- どのグループにも入っていないキューブやメッシュは、それ自身の名前で 1 つのパーツになります
- 同じ名前のグループは、どの階層にあっても 1 つのパーツにまとめられます
- 「エクスポート」（Export）をオフにしたグループと要素は読み込みません
- ロケーター（Locator）とヌルオブジェクト（Null Object）は形がないので、これも読み飛ばします

Blockbench で設定した回転は、そのまま形に反映されます。Blockbench で見えているとおりの形が、ゲームにも出てきます。

### 対応している要素

キューブ（Cube）は、面ごとの UV、ボックス UV（Box UV、ミラーを含む）、UV の回転、要素の回転、膨張（Inflate）に対応しています。テクスチャが「なし」の面は描画しません。

メッシュ（Mesh）は三角形と四角形に対応しています。四角形は、Blockbench の頂点の順番に従って 2 つの三角形に分けます。頂点が 5 つ以上の面は読み飛ばすので、先に分割しておいてください。\
メッシュをスムーズシェーディング（Smooth Shading）にすると、それが属するグループには滑らかな法線が使われます。

### 向きと縮尺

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

### テクスチャ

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

### スクリプトでパーツを回す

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

#### 自分で座標を書きたい場合

OBJ モデルと同じように、座標を自分で指定することもできます。ただし、Blockbench の数値は先に換算が必要です。

- 既定の向き：x と z にマイナスを付け、すべてを 16 で割ります。たとえば (12, 0, 33.6) は (-0.75, 0, -2.1) になります
- `bbmodelRotation: [0, 0, 0]` を書いた場合：16 で割るだけです
- Java ブロック形式：先に x と z からそれぞれ 8 を引きます

### Blockbench のアニメーションを再生する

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

#### 複数のアニメーションを同時に再生する

アニメーションとそれぞれの時間を配列で書きます。たとえば `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])` のようにします。

アニメーションは順番に重ねられます。「上書き」（Override）に設定したアニメーションは、パーツをいったん元の姿勢に戻してから適用されます。ブレンドウェイト（Blend Weight）も有効です。

#### ループモード

Blockbench と同じです。

- ループ（Loop）：長さを超えると、最初から繰り返します
- 最後のフレームで停止（Hold）：最後の姿勢で止まります
- 一回再生（Once）：長さを超えると適用されなくなり、パーツは元の姿勢に戻ります

アニメーションの長さ（秒）は `renderer.getAnimationLength(アニメーション名)` で取得でき、アニメーションがあるかどうかは `renderer.hasAnimation(アニメーション名)` で確かめられます。

#### Molang

キーフレームには Molang の式を使えます。計算方法は Blockbench のプレビューと同じで、`math.` 関数（三角関数の単位は度）、条件式、`loop`、変数に対応しています。

使える `query.`：

- `query.anim_time`：アニメーションの時間
- `query.life_time`：スクリプトが指定した時間
- `query.delta_time`、`query.time_of_day`、`query.moon_phase`、`query.ground_speed`、`query.distance_from_camera`、`query.get_default_bone_pivot` など

これ以外の、値のない `query.` は 0 として扱い、ログに警告を 1 行残します。

スクリプトからアニメーションに数値を渡すには `renderer.setMolang(entity, "v.speed", 数値)` を、読み取るには `renderer.getMolang(entity, "v.speed")` を使います。変数はエンティティごとに持ち、アニメーションを切り替えても残ります。

Blockbench の「変数プレースホルダー」（Variable Placeholders）に `v.speed = 2` のように書いた値は、スクリプトが設定していないときの既定値になります。スライダーのようなプレビュー用の部品は 0 として扱います。

### 効果音、パーティクル、タイムライン

アニメーションの中の効果音、パーティクル、タイムラインは、スクリプトが `renderer.playAnimationEffects(entity, アニメーション名, 時間)` を呼ぶと実行されます。

普段は `render` の中で、描画のたびに呼べば十分です。前回呼んでから今までに通り過ぎたキーフレームを実行します。同じ時間で何度呼んでも、重ねて実行されることはありません。\
初回は、ちょうどその時間にあるキーフレームだけを実行します。ループするアニメーションが最初に戻ると、もう一度実行します。

「エフェクト」の欄には Minecraft の ID を書きます。

- 効果音：`minecraft:block.note_block.bell` など。リソースパックのサウンドも使えます
- パーティクル：`minecraft:flame` など

ロケーター（Locator）を指定すると、そのロケーターの今の位置に出ます。指定しなければモデルの原点です。\
パーティクルの「エフェクト前スクリプト」とタイムラインのスクリプトは、Molang として実行されます。変数の設定に使えます。\
効果音やパーティクルが見つからないときは読み飛ばし、ログに警告を 1 行残します。

### まだ対応していないもの

- アニメーションコントローラー（Animation Controllers）
- ヌルオブジェクトの IK と、アーマチュア（Armature）のボーン
- `anim_time_update`、`start_delay`、`loop_delay` など、時間に関する設定。時間は常にスクリプトが決めます
- 統合版のパーティクルエフェクトファイル（Snowstorm）

---

## English

### Overview

After making a model in Blockbench, you used to have to export it to OBJ or MQO before you could put it into RTM, and export it again after every change.

Now RTMR reads `.bbmodel` files directly. Just put the file into `modelFile` in the config. Everything else is written the same way as for an OBJ model, and the drawing optimizations apply as well.

In scripts, you can also turn parts around the pivot of their group, or play the animations you made in Blockbench.

### Writing the config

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

Put the `.bbmodel` under `assets/minecraft/models/`. The path is written the same way as for OBJ.\
Trains, bogies, signals, rails, machines: anything with `modelFile` in its config can use it.

### Groups are parts

The name of a group in Blockbench is the name of the part in RTM. `new Parts("door_L")` in a script refers to the group with that name.

When there are groups inside a group, a cube or mesh belongs to the innermost one. For example, a cube inside `body > door_L > handle` belongs to `handle`, not to `door_L`.

Other rules:

- A cube or mesh that isn't in any group becomes a part under its own name
- Groups with the same name are merged into one part, whatever level they're on
- Groups and elements with Export turned off aren't read
- Locators and Null Objects have no shape, so they're skipped too

Rotations set in Blockbench go straight into the shape. What you see there is what you get in the game.

### Supported elements

Cubes support per-face UV, Box UV (including mirroring), UV rotation, element rotation and Inflate. Faces with no texture assigned aren't drawn.

Meshes support triangles and quads. A quad is split into two triangles in Blockbench's vertex order. Faces with five or more vertices are skipped, so please cut them first.\
When a mesh is set to Smooth Shading, its group uses smooth normals.

### Orientation and scale

16 pixels in Blockbench are 1 block in RTM.

North in Blockbench (−Z) is the front of the model. When it's loaded, it's automatically turned to RTM's front (+Z), which is a 180-degree rotation around the Y axis.\
Models made in the Java Block/Item format are first moved horizontally so that they're centered on the origin.

If the direction isn't what you want, use `bbmodelRotation` to set the angles around the X, Y and Z axes. They're applied in the same order as the rotation of a Blockbench element:

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbmodelRotation": [0, 90, 0]
}
```

Once this field is there, the automatic 180-degree turn no longer happens. For example, `[0, 0, 0]` keeps Blockbench's orientation.

### Textures

If the textures are embedded in the `.bbmodel` (which is Blockbench's default), you don't have to set anything. An image used by several models is loaded only once.

To use textures from a resource pack instead, put the texture's name in Blockbench and the path into `textures`:

```json
"textures": [
  ["body.png", "textures/mypack/body_red.png"],
  ["glass", "", "AlphaBlend"]
]
```

- The name works with or without `.png`
- The name `default` applies to every texture that isn't listed separately
- The options from the third field on (`Light`, `AlphaBlend`, light textures and so on) are the same as for OBJ models
- An empty path keeps the embedded image and only applies the options

In formats that can only use one texture, such as Modded Entity and Bedrock, every face uses the default texture. Other textures in the file aren't used.

If you see a black and magenta checkerboard, that texture is neither embedded nor listed in `textures`. The log will have a `[bbmodel]` warning about it.

### Turning parts in scripts

To turn a part such as a door, you used to have to measure the coordinates of the pivot yourself.\
Now you just write the name of the group. There's nothing extra to declare or import:

```js
function init(par1, par2) {
    door = renderer.registerParts(new Parts("door_L"));
}

function render(entity, pass, par3) {
    GL11.glPushMatrix();
    renderer.rotate(angle, 'Y', "door_L"); // rotate around the pivot of the door_L group
    door.render(renderer);
    GL11.glPopMatrix();
}
```

`renderer.rotate(angle, axis, group)` does the same as the original `renderer.rotate(angle, axis, x, y, z)`, except that the pivot comes from Blockbench. The original form still works.

If you need the coordinates themselves, `renderer.getPivot(group)` returns `[x, y, z]` in blocks.

The coordinates are already converted to the position in the game, including the orientation change described above and `bbmodelRotation`. So if you move the pivot in Blockbench later, the script doesn't have to change.

A few small things to watch for:

- If several groups have the same name, the pivot of the first one is used
- If the model isn't a `.bbmodel` or the group can't be found, `getPivot` returns `null` and `rotate` doesn't rotate. The log gets a warning, and the game carries on as usual

#### If you want to write the coordinates yourself

You can also give the coordinates yourself, as with an OBJ model, but the numbers from Blockbench have to be converted first:

- Default orientation: put a minus sign on x and z, then divide everything by 16. For example, (12, 0, 33.6) becomes (-0.75, 0, -2.1)
- With `bbmodelRotation: [0, 0, 0]`: just divide by 16
- Java Block/Item format: subtract 8 from x and from z first

### Playing Blockbench animations

Animations made in Blockbench can be played from the render script.

Animations inside the `.bbmodel` are read automatically. Animation files in the Bedrock format (`.animation.json`) go into `bbAnimations`, with paths written the same way as for `modelFile`:

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbAnimations": ["mypack/my_model.animation.json"],
  "rendererPath": "scripts/mypack/RenderMyModel.js"
}
```

Animations need a format with bones, such as Generic Model, Modded Entity or Bedrock Entity. The Java Block/Item format has no bones that can move, so it can't be used.

Then, before drawing each part, call `renderer.pose(entity, group, animation, time)`:

```js
function render(entity, pass, par3) {
    var t = (renderer.getSystemTimeMillis() % 100000) / 1000.0; // for example: seconds taken from the clock
    GL11.glPushMatrix();
    renderer.pose(entity, "door_L", "animation.door.open", t);
    door.render(renderer);
    GL11.glPopMatrix();
}
```

The time is in seconds, the same as on the Blockbench timeline. How far to play is up to the script.\
The movement of a parent group carries its child groups along. If `door_L` is inside `body`, for example, it moves whenever `body` moves.

#### Playing several animations at once

Write the animations and their times as arrays, for example `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])`.

The animations are added on top of each other in order. An animation set to Override first returns the part to its original pose and is then applied. Blend Weight works too.

#### Loop modes

The same as in Blockbench:

- Loop: starts over from the beginning after the end
- Hold: stays in the last pose
- Once: no longer applied after the end, and the part returns to its original pose

`renderer.getAnimationLength(animation)` gives the length of an animation in seconds, and `renderer.hasAnimation(animation)` tells you whether an animation exists.

#### Molang

Keyframes can use Molang expressions. They're calculated the same way as in Blockbench's preview, including the `math.` functions (trigonometry uses degrees), conditions, `loop` and variables.

The `query.` values you can use:

- `query.anim_time`: the time of the animation
- `query.life_time`: the time given by the script
- `query.delta_time`, `query.time_of_day`, `query.moon_phase`, `query.ground_speed`, `query.distance_from_camera`, `query.get_default_bone_pivot` and so on

Any other `query.` without a value counts as 0 and leaves a warning in the log.

To pass a value from the script to an animation, use `renderer.setMolang(entity, "v.speed", value)`. To read one, use `renderer.getMolang(entity, "v.speed")`. Variables belong to each entity and are kept when you change animations.

Values written like `v.speed = 2` in Blockbench's Variable Placeholders are used as defaults when the script hasn't set them. Controls for the preview, such as sliders, count as 0.

### Sounds, particles and the timeline

The sounds, particles and timeline of an animation are triggered when the script calls `renderer.playAnimationEffects(entity, animation, time)`.

Usually it's enough to call it in `render` on every draw. It runs the keyframes that have passed since the last call, and calling it several times with the same time doesn't trigger them twice.\
The first call only runs keyframes at exactly that time. When a looping animation starts over, they're triggered again.

What goes into the Effect field is a Minecraft ID:

- Sounds: for example `minecraft:block.note_block.bell`, or a sound from a resource pack
- Particles: for example `minecraft:flame`

With a Locator set, the effect appears where the locator is at that moment. Without one, it appears at the origin of the model.\
The Pre-Effect Script of a particle and the scripts on the timeline run as Molang, so you can use them to set variables.\
A sound or particle that can't be found is skipped, with a warning in the log.

### Not supported yet

- Animation Controllers
- IK of Null Objects, and the bones of an Armature
- Settings to do with time, such as `anim_time_update`, `start_delay` and `loop_delay`. The time is always decided by the script
- Bedrock particle effect files (Snowstorm)
