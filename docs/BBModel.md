# Blockbench Models (.bbmodel) in RealTrainMod:Reborn

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

---

## 繁體中文

### 概要

RealTrainMod:Reborn（RTMR）可以直接讀取 Blockbench 儲存的 `.bbmodel` 檔，不需要事先匯出成 OBJ 或 MQO。在模型設定檔的 `modelFile` 中指定 `.bbmodel` 檔即可，其餘的寫法與 OBJ 模型相同。繪製批次、烘焙與剔除等最佳化，也會與 OBJ 模型一樣套用。

除了靜態幾何之外，也可以在 JS 繪製腳本中以群組的旋轉中心轉動部件，或播放 Blockbench 中製作的動畫，詳見下文。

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

`.bbmodel` 檔請放在 `assets/minecraft/models/` 之下，路徑的指定方式與 OBJ 相同。列車、轉向架、號誌、軌道、裝置等所有使用 `modelFile` 的設定皆可使用。

### 群組與部件

Blockbench 的群組（Group）名稱即為 RTM 的部件名稱，JS 中 `new Parts("door_L")` 所指定的名稱會對應到同名的群組。

群組為巢狀結構時，方塊與網格屬於直接包含它的最內層群組。例如 `body > door_L > handle` 中的方塊屬於 `handle`，不屬於 `door_L`。不在任何群組內的方塊或網格，會以其本身的名稱成為一個部件。名稱相同的群組，不論位於哪一層，都會合併為同一個部件。

在 Blockbench 中取消「匯出」（Export）的群組與元素不會被讀取。定位點（Locator）與空物件（Null Object）沒有幾何形狀，同樣會略過。群組與元素在 Blockbench 中設定的旋轉會直接反映在頂點座標上，因此遊戲中的形狀與 Blockbench 中所見相同。

### 支援的元素

方塊（Cube）支援逐面 UV 與方塊 UV（Box UV，包含鏡像）、UV 旋轉、元素旋轉與膨脹（Inflate）。貼圖設為「無」的面不會繪製。

網格（Mesh）支援三角形與四邊形的面，四邊形依 Blockbench 的頂點順序分割為兩個三角形；五個頂點以上的面會略過。網格設為平滑著色（Smooth Shading）時，所屬群組會使用平滑法線。

### 方向與比例

Blockbench 的 16 像素相當於 RTM 的 1 格。Blockbench 的北方（−Z）為模型的正面，載入時會自動轉換為 RTM 的正面（+Z），亦即繞 Y 軸旋轉 180 度。以 Java 方塊（Java Block/Item）格式製作的模型，會先將 0～16 的方塊空間在水平方向移至以原點為中心。

若自動轉換的方向不符需求，可在 `model` 中以 `bbmodelRotation` 指定繞 X、Y、Z 軸的角度（單位為度，套用順序與 Blockbench 元素的旋轉相同）。指定此欄位後便不再自動旋轉 180 度，例如 `[0, 0, 0]` 會維持 Blockbench 的座標。

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbmodelRotation": [0, 90, 0]
}
```

### 貼圖

貼圖內嵌於 `.bbmodel` 檔中（Blockbench 的預設儲存方式）時，不需要另外設定，遊戲會直接使用檔案中的圖片。相同的圖片即使用於多個模型，也只會載入一次。

若要改用資源包中的貼圖，請在 `textures` 中填入 Blockbench 中的貼圖名稱與路徑。名稱可以包含或省略 `.png`；名稱為 `default` 的項目會套用到所有未個別指定的貼圖。第三個欄位之後的選項（`Light`、`AlphaBlend`、發光貼圖等）與 OBJ 模型相同。路徑留空時仍使用內嵌圖片，僅套用選項。

```json
"textures": [
  ["body.png", "textures/mypack/body_red.png"],
  ["glass", "", "AlphaBlend"]
]
```

僅能使用單一貼圖的格式（Modded Entity、Bedrock 等）中，所有面都使用預設貼圖，檔案中的其他貼圖不會被使用，也不需要指定。若實際使用的貼圖既未內嵌、也未在 `textures` 中指定，該部分會以黑紫格紋顯示，並在記錄檔中輸出一行 `[bbmodel]` 警告。

### 在腳本中以群組的旋轉中心轉動部件

`.bbmodel` 模型的繪製腳本可以直接以群組名稱指定旋轉中心，不需要額外的宣告或匯入。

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

`renderer.rotate(角度, 軸, 群組名稱)` 的作用與 RTM 原有的 `renderer.rotate(角度, 軸, x, y, z)` 相同，差別在於旋轉中心取自 Blockbench 中該群組的設定。兩者依參數的數量區分，原有的寫法不受影響。需要座標本身時，可使用 `renderer.getPivot(群組名稱)` 取得 `[x, y, z]`（單位為格）。

取得的座標已換算為遊戲中的模型座標，包含前述的方向轉換與 `bbmodelRotation`，因此在 Blockbench 中調整旋轉中心後，不需要修改腳本。有多個同名群組時，使用第一個群組的旋轉中心。模型不是 `.bbmodel` 或找不到該群組時，`getPivot` 傳回 `null`，`rotate` 不進行旋轉，並在記錄檔中輸出一行警告，遊戲不會因此停止。

也可以不使用 Blockbench 的旋轉中心，而如 OBJ 模型一般自行指定座標。此時從 Blockbench 讀取的數值需先換算：在預設方向下，將 x 與 z 取負號後除以 16，例如 Blockbench 的 (12, 0, 33.6) 在遊戲中為 (-0.75, 0, -2.1)；指定 `bbmodelRotation: [0, 0, 0]` 時則只需除以 16。Java 方塊格式的模型，需先將 x 與 z 各減去 8。

### 播放 Blockbench 動畫

Blockbench 中製作的動畫（Animations）可以在繪製腳本中播放。`.bbmodel` 檔內的動畫會自動讀取；基岩版格式的動畫檔（`.animation.json`）則在 `model` 的 `bbAnimations` 中列出，路徑的指定方式與 `modelFile` 相同。動畫依名稱指定，兩者的名稱都可以使用。動畫僅適用於有骨架的格式（通用模型、Modded Entity、基岩版實體等），Java 方塊格式的模型沒有可以活動的骨骼。

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbAnimations": ["mypack/my_model.animation.json"],
  "rendererPath": "scripts/mypack/RenderMyModel.js"
}
```

腳本在繪製每個部件之前呼叫 `renderer.pose(entity, 群組名稱, 動畫名稱, 時間)`，該部件便會以 Blockbench 中所見的姿勢繪製。時間以秒為單位，由腳本決定，與 Blockbench 時間軸上的時間相同。父群組的動作會一併反映在子群組上，因此 `door_L` 位於 `body` 之內時，`body` 的動作也會帶動 `door_L`。

```js
function render(entity, pass, par3) {
    var t = (renderer.getSystemTimeMillis() % 100000) / 1000.0; // 例：以時鐘換算的秒數
    GL11.glPushMatrix();
    renderer.pose(entity, "door_L", "animation.door.open", t);
    door.render(renderer);
    GL11.glPopMatrix();
}
```

要同時播放多個動畫時，以陣列指定動畫與各自的時間，例如 `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])`。動畫依陣列的順序疊加；設定為「覆蓋」（Override）的動畫，會先將該部件回復到原本的姿勢再套用。混合權重（Blend Weight）同樣有效。

循環模式與 Blockbench 相同：「循環」（Loop）的時間超過長度後從頭重複，「停留在最後一格」（Hold）停在最後的姿勢，「播放一次」（Once）在時間超過長度後不再套用，部件回到原本的姿勢。`renderer.getAnimationLength(動畫名稱)` 可取得動畫的長度（秒），`renderer.hasAnimation(動畫名稱)` 可確認動畫是否存在。

關鍵影格的值可以使用 Molang 運算式，計算方式與 Blockbench 的預覽相同，包含 `math.` 函式（三角函數以度為單位）、條件式、`loop`、變數等。`query.anim_time`（動畫時間）與 `query.life_time`（腳本指定的時間）會自動提供，此外也支援 `query.delta_time`、`query.time_of_day`、`query.moon_phase`、`query.ground_speed`、`query.distance_from_camera`、`query.get_default_bone_pivot` 等。其他的值可由腳本以 `renderer.setMolang(entity, "v.speed", 數值)` 設定，以 `renderer.getMolang(entity, "v.speed")` 讀取。變數屬於各個實體，在動畫之間保留。Blockbench「變數預覽」（Variable Placeholders）中寫成 `v.speed = 2` 的數值，在腳本未設定時作為預設值使用；滑桿等預覽用的控制項則視為 0。沒有值的 `query.` 會以 0 計算，並在記錄檔中輸出一行警告。

### 音效、粒子與時間軸

動畫中的音效、粒子與時間軸關鍵影格，由腳本呼叫 `renderer.playAnimationEffects(entity, 動畫名稱, 時間)` 觸發。每次呼叫時，會執行自上次呼叫以來經過的關鍵影格；第一次呼叫只執行恰好位於該時間的關鍵影格，循環的動畫從頭重複時也會再次觸發。通常在 `render` 中每次繪製時呼叫即可，同一時間重複呼叫不會重複觸發。

音效的「效果」請填入 Minecraft 的音效 ID（例如 `minecraft:block.note_block.bell` 或資源包中的音效），粒子的「效果」請填入 Minecraft 的粒子 ID（例如 `minecraft:flame`）。指定了定位點（Locator）時，音效與粒子會出現在該定位點目前的位置，未指定時則位於模型的原點。粒子的「效果前腳本」與時間軸的腳本以 Molang 執行，可以設定變數。基岩版的粒子效果檔（Snowstorm）不會被讀取。找不到的音效或粒子會在記錄檔中輸出一行警告，並略過該關鍵影格。

動畫控制器（Animation Controllers）、空物件的 IK、骨架（Armature）的骨骼，以及 `anim_time_update`、`start_delay`、`loop_delay` 等與時間進行相關的設定不會被使用，時間一律由腳本指定。

---

## 日本語

### 概要

RealTrainMod:Reborn（RTMR）は、Blockbench で保存した `.bbmodel` ファイルを直接読み込めます。OBJ や MQO への書き出しは必要ありません。モデル設定ファイルの `modelFile` に `.bbmodel` ファイルを指定するだけで、その他の書き方は OBJ モデルと同じです。描画のバッチ処理、ベイク、カリングなどの最適化も、OBJ モデルと同様に適用されます。

静的な形状に加えて、JS の描画スクリプトからグループの回転の中心を軸にパーツを回転させたり、Blockbench で作成したアニメーションを再生したりできます。詳しくは後述します。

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

`.bbmodel` ファイルは `assets/minecraft/models/` 以下に置き、パスは OBJ と同じ方法で指定します。車両、台車、信号、レール、機械など、`modelFile` を使うすべての設定で利用できます。

### グループとパーツ

Blockbench のグループ（Group）名が、そのまま RTM のパーツ名になります。JS の `new Parts("door_L")` で指定した名前は、同じ名前のグループに対応します。

グループが入れ子になっている場合、キューブやメッシュはそれを直接含む最も内側のグループに属します。たとえば `body > door_L > handle` の中のキューブは `handle` に属し、`door_L` には含まれません。どのグループにも属さないキューブやメッシュは、それ自身の名前で一つのパーツになります。同じ名前のグループは、階層に関係なく一つのパーツにまとめられます。

Blockbench で「エクスポート」（Export）をオフにしたグループや要素は読み込まれません。ロケーター（Locator）とヌルオブジェクト（Null Object）は形状を持たないため、同じく読み飛ばされます。グループや要素に Blockbench で設定した回転は頂点座標に直接反映されるため、ゲーム内の形状は Blockbench で見たものと同じになります。

### 対応する要素

キューブ（Cube）は、面ごとの UV とボックス UV（Box UV、ミラーを含む）、UV の回転、要素の回転、膨張（Inflate）に対応しています。テクスチャが「なし」の面は描画されません。

メッシュ（Mesh）は三角形と四角形の面に対応しており、四角形は Blockbench の頂点順に従って二つの三角形に分割されます。頂点が五つ以上の面は読み飛ばされます。メッシュがスムーズシェーディング（Smooth Shading）に設定されている場合、そのグループには滑らかな法線が使われます。

### 向きと縮尺

Blockbench の 16 ピクセルが RTM の 1 ブロックに相当します。Blockbench の北（−Z）をモデルの正面とみなし、読み込み時に RTM の正面（+Z）へ自動で変換します。つまり Y 軸まわりに 180 度回転させます。Java ブロック（Java Block/Item）形式のモデルは、0～16 のブロック空間を水平方向に原点中心へ移動させてから変換します。

自動変換の向きが合わない場合は、`model` の中で `bbmodelRotation` により X、Y、Z 軸まわりの角度を指定できます（単位は度、適用の順序は Blockbench の要素の回転と同じです）。この項目を指定すると 180 度の自動回転は行われず、たとえば `[0, 0, 0]` とすれば Blockbench の座標がそのまま使われます。

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbmodelRotation": [0, 90, 0]
}
```

### テクスチャ

テクスチャが `.bbmodel` ファイルに埋め込まれている場合（Blockbench の既定の保存方法）は、追加の設定は不要で、ファイル内の画像がそのまま使われます。同じ画像は、複数のモデルで使われていても一度だけ読み込まれます。

リソースパック内のテクスチャを使う場合は、`textures` に Blockbench 上のテクスチャ名とパスを記述します。名前の `.png` は付けても省いてもかまいません。名前を `default` とした項目は、個別に指定されていないすべてのテクスチャに適用されます。三番目以降の項目（`Light`、`AlphaBlend`、発光テクスチャなど）は OBJ モデルと同じです。パスを空にすると、埋め込み画像を使ったままオプションだけが適用されます。

```json
"textures": [
  ["body.png", "textures/mypack/body_red.png"],
  ["glass", "", "AlphaBlend"]
]
```

テクスチャを一枚しか使えない形式（Modded Entity、Bedrock など）では、すべての面が既定のテクスチャを使い、ファイル内のほかのテクスチャは使われないため指定も不要です。実際に使われるテクスチャが埋め込まれておらず、`textures` にも指定されていない場合、その部分は黒と紫の市松模様で表示され、ログに `[bbmodel]` の警告が一行出力されます。

### スクリプトでグループの回転の中心を軸に回転させる

`.bbmodel` モデルの描画スクリプトでは、グループ名で回転の中心を指定できます。宣言やインポートは必要ありません。

```js
function init(par1, par2) {
    door = renderer.registerParts(new Parts("door_L"));
}

function render(entity, pass, par3) {
    GL11.glPushMatrix();
    renderer.rotate(angle, 'Y', "door_L"); // door_L グループの回転の中心を軸に回転
    door.render(renderer);
    GL11.glPopMatrix();
}
```

`renderer.rotate(角度, 軸, グループ名)` は、RTM 従来の `renderer.rotate(角度, 軸, x, y, z)` と同じ働きをし、回転の中心だけが Blockbench でそのグループに設定されたものになります。両者は引数の数で区別されるため、従来の書き方には影響しません。座標そのものが必要な場合は、`renderer.getPivot(グループ名)` で `[x, y, z]`（単位はブロック）を取得できます。

取得される座標はゲーム内のモデル座標に換算済みで、前述の向きの変換と `bbmodelRotation` も反映されています。そのため、Blockbench で回転の中心を調整してもスクリプトを書き換える必要はありません。同じ名前のグループが複数ある場合は、最初のグループの回転の中心が使われます。モデルが `.bbmodel` でない場合や、そのグループが見つからない場合、`getPivot` は `null` を返し、`rotate` は回転を行わず、ログに警告が一行出力されます。ゲームが停止することはありません。

Blockbench の回転の中心を使わず、OBJ モデルと同じように座標を直接指定することもできます。その場合、Blockbench で読み取った値は換算が必要です。既定の向きでは x と z の符号を反転して 16 で割ります。たとえば Blockbench の (12, 0, 33.6) はゲーム内では (-0.75, 0, -2.1) になります。`bbmodelRotation: [0, 0, 0]` を指定している場合は 16 で割るだけです。Java ブロック形式のモデルでは、先に x と z からそれぞれ 8 を引いてください。

### Blockbench のアニメーションを再生する

Blockbench で作成したアニメーション（Animations）を描画スクリプトで再生できます。`.bbmodel` ファイル内のアニメーションは自動で読み込まれます。統合版形式のアニメーションファイル（`.animation.json`）は、`model` の `bbAnimations` に列挙してください。パスは `modelFile` と同じ方法で指定します。アニメーションは名前で指定し、どちらのアニメーションの名前も使えます。アニメーションはボーンを持つ形式（汎用モデル、Modded Entity、統合版エンティティなど）でのみ使えます。Java ブロック形式のモデルには動かせるボーンがありません。

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbAnimations": ["mypack/my_model.animation.json"],
  "rendererPath": "scripts/mypack/RenderMyModel.js"
}
```

スクリプトで各パーツを描画する前に `renderer.pose(entity, グループ名, アニメーション名, 時間)` を呼ぶと、そのパーツは Blockbench で見たとおりの姿勢で描画されます。時間の単位は秒で、スクリプトが決めます。Blockbench のタイムライン上の時間と同じです。親グループの動きは子グループにも反映されるため、`door_L` が `body` の中にある場合、`body` の動きに `door_L` も従います。

```js
function render(entity, pass, par3) {
    var t = (renderer.getSystemTimeMillis() % 100000) / 1000.0; // 例：時計から求めた秒数
    GL11.glPushMatrix();
    renderer.pose(entity, "door_L", "animation.door.open", t);
    door.render(renderer);
    GL11.glPopMatrix();
}
```

複数のアニメーションを同時に再生するには、アニメーションとそれぞれの時間を配列で指定します。たとえば `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])` のように書きます。アニメーションは配列の順に重ねられ、「上書き」（Override）が設定されたアニメーションは、そのパーツをいったん元の姿勢に戻してから適用されます。ブレンドウェイト（Blend Weight）も有効です。

ループモードは Blockbench と同じです。「ループ」（Loop）は長さを超えると最初から繰り返し、「最後のフレームで停止」（Hold）は最後の姿勢で止まります。「一回再生」（Once）は長さを超えると適用されなくなり、パーツは元の姿勢に戻ります。アニメーションの長さ（秒）は `renderer.getAnimationLength(アニメーション名)` で取得でき、アニメーションがあるかどうかは `renderer.hasAnimation(アニメーション名)` で確認できます。

キーフレームの値には Molang の式を使えます。計算は Blockbench のプレビューと同じで、`math.` 関数（三角関数は度単位）、条件式、`loop`、変数などに対応しています。`query.anim_time`（アニメーションの時間）と `query.life_time`（スクリプトが指定した時間）は自動で与えられます。ほかに `query.delta_time`、`query.time_of_day`、`query.moon_phase`、`query.ground_speed`、`query.distance_from_camera`、`query.get_default_bone_pivot` なども使えます。それ以外の値は、スクリプトから `renderer.setMolang(entity, "v.speed", 値)` で設定し、`renderer.getMolang(entity, "v.speed")` で読み取れます。変数はエンティティごとに持たれ、フレームをまたいで保持されます。Blockbench の「変数プレースホルダー」（Variable Placeholders）に `v.speed = 2` のように書いた値は、スクリプトが設定していないときの既定値として使われます。スライダーなどプレビュー用の操作部品は 0 とみなされます。値のない `query.` は 0 として計算され、ログに警告が一行出力されます。

### 効果音、パーティクル、タイムライン

アニメーションの効果音、パーティクル、タイムラインのキーフレームは、スクリプトが `renderer.playAnimationEffects(entity, アニメーション名, 時間)` を呼ぶと実行されます。呼ぶたびに、前回の呼び出しから経過したキーフレームが実行されます。初回はその時間ちょうどのキーフレームだけが実行され、ループするアニメーションが最初に戻ったときにも再び実行されます。通常は `render` の中で描画のたびに呼べば十分で、同じ時間で何度呼んでも重複して実行されることはありません。

効果音の「エフェクト」には Minecraft のサウンド ID（たとえば `minecraft:block.note_block.bell` やリソースパック内のサウンド）を、パーティクルの「エフェクト」には Minecraft のパーティクル ID（たとえば `minecraft:flame`）を指定してください。ロケーター（Locator）を指定した場合は、そのロケーターの現在の位置に、指定しない場合はモデルの原点に出現します。パーティクルの「エフェクト前スクリプト」とタイムラインのスクリプトは Molang として実行され、変数を設定できます。統合版のパーティクルエフェクトファイル（Snowstorm）は読み込まれません。見つからない効果音やパーティクルは、ログに警告を一行出力してそのキーフレームを読み飛ばします。

アニメーションコントローラー（Animation Controllers）、ヌルオブジェクトの IK、アーマチュア（Armature）のボーン、および `anim_time_update`、`start_delay`、`loop_delay` といった時間の進み方に関する設定は使われません。時間は常にスクリプトが指定します。

---

## English

### Overview

RealTrainMod:Reborn (RTMR) loads `.bbmodel` files saved by Blockbench directly, with no need to export them to OBJ or MQO first. Set `modelFile` in the model config to the `.bbmodel` file; everything else is written as for an OBJ model. Batching, baking, culling and the other rendering optimisations apply to these models just as they do to OBJ models.

Besides static geometry, the JavaScript render script can rotate parts about the pivots of their groups and play the animations made in Blockbench, as described below.

### Model config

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

Place the `.bbmodel` file under `assets/minecraft/models/` and give its path in the same way as for an OBJ model. Any config that uses `modelFile` accepts it, including trains, bogies, signals, rails and machines.

### Groups and parts

Blockbench group names become RTM part names, so the name given in `new Parts("door_L")` in a script refers to the group of that name.

When groups are nested, a cube or mesh belongs to the innermost group that contains it. A cube inside `body > door_L > handle`, for example, belongs to `handle` and not to `door_L`. A cube or mesh outside every group becomes a part under its own name. Groups that share a name are merged into a single part, wherever they sit in the hierarchy.

Groups and elements whose Export option is turned off in Blockbench are not loaded, and locators and null objects are skipped because they have no geometry. Rotations set on groups and elements in Blockbench are applied to the vertex positions, so the model looks the same in game as it does in Blockbench.

### Supported elements

Cubes support per-face UV and box UV (including mirroring), UV rotation, element rotation and inflate. Faces whose texture is set to none are not drawn.

Meshes support triangular and quadrilateral faces; a quad is split into two triangles following Blockbench's vertex order, and faces with five or more vertices are skipped. When a mesh uses smooth shading, its group is drawn with smooth normals.

### Orientation and scale

Sixteen Blockbench pixels make one RTM block. Blockbench's north (−Z) is taken as the front of the model and is turned to face RTM's front (+Z) when the model loads, which is a 180-degree rotation about the Y axis. Models made in the Java Block/Item format first have their 0–16 block space moved so that it is centred on the origin horizontally.

If the automatic orientation does not suit a model, `bbmodelRotation` in `model` sets the angles about the X, Y and Z axes in degrees, applied in the same order as Blockbench element rotations. When this field is present the automatic 180-degree turn is not applied; `[0, 0, 0]`, for example, keeps Blockbench's coordinates as they are.

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbmodelRotation": [0, 90, 0]
}
```

### Textures

Textures embedded in the `.bbmodel` file, which is how Blockbench saves them by default, need no further setup; the images in the file are used directly. An image used by several models is loaded only once.

To use textures from the resource pack instead, list the Blockbench texture name and the path in `textures`. The name may be given with or without `.png`, and an entry named `default` applies to every texture that has no entry of its own. Options from the third field on (`Light`, `AlphaBlend`, light textures and so on) work as they do for OBJ models. An empty path keeps the embedded image and applies only the options.

```json
"textures": [
  ["body.png", "textures/mypack/body_red.png"],
  ["glass", "", "AlphaBlend"]
]
```

In formats limited to a single texture, such as Modded Entity and Bedrock, every face uses the default texture; any other textures in the file are not used and need not be listed. If a texture that is actually used is neither embedded nor listed in `textures`, it is shown as a black and magenta checkerboard and a `[bbmodel]` warning is written to the log once.

### Rotating parts about group pivots in scripts

Render scripts for `.bbmodel` models can name a group to rotate about its pivot, without any declaration or import.

```js
function init(par1, par2) {
    door = renderer.registerParts(new Parts("door_L"));
}

function render(entity, pass, par3) {
    GL11.glPushMatrix();
    renderer.rotate(angle, 'Y', "door_L"); // rotate about the pivot of the door_L group
    door.render(renderer);
    GL11.glPopMatrix();
}
```

`renderer.rotate(angle, axis, group)` works like RTM's existing `renderer.rotate(angle, axis, x, y, z)`, except that the centre of rotation is the pivot set for that group in Blockbench. The two forms are told apart by the number of arguments, so existing scripts are not affected. When the coordinates themselves are needed, `renderer.getPivot(group)` returns them as `[x, y, z]` in blocks.

These coordinates are already converted to the model's in-game coordinates, including the orientation change and `bbmodelRotation` described above, so moving a pivot in Blockbench requires no change to the script. If several groups share a name, the pivot of the first one is used. When the model is not a `.bbmodel` or has no such group, `getPivot` returns `null` and `rotate` does not rotate; a warning is written to the log once, and the game carries on.

Pivots can also be given by hand, as with OBJ models. Values read from Blockbench must then be converted: with the default orientation, negate x and z and divide by 16, so that (12, 0, 33.6) in Blockbench becomes (-0.75, 0, -2.1) in game; with `bbmodelRotation: [0, 0, 0]`, simply divide by 16. For models in the Java Block/Item format, subtract 8 from x and z first.

### Playing Blockbench animations

Animations made in Blockbench can be played from the render script. The animations stored in the `.bbmodel` file are read automatically, and Bedrock animation files (`.animation.json`) can be added by listing them in `bbAnimations` in `model`, with paths given as for `modelFile`. Animations are referred to by name, whichever file they come from. Only formats with bones (Generic Model, Modded Entity, Bedrock Entity and so on) can be animated; models in the Java Block/Item format have no bones to move.

```json
"model": {
  "modelFile": "mypack/my_model.bbmodel",
  "bbAnimations": ["mypack/my_model.animation.json"],
  "rendererPath": "scripts/mypack/RenderMyModel.js"
}
```

Calling `renderer.pose(entity, group, animation, time)` before drawing a part draws that part in the pose Blockbench shows. The time is in seconds and is chosen by the script; it is the same time as on the Blockbench timeline. Movements of parent groups carry over to their children, so when `door_L` sits inside `body`, it follows the movement of `body` as well.

```js
function render(entity, pass, par3) {
    var t = (renderer.getSystemTimeMillis() % 100000) / 1000.0; // e.g. seconds taken from the clock
    GL11.glPushMatrix();
    renderer.pose(entity, "door_L", "animation.door.open", t);
    door.render(renderer);
    GL11.glPopMatrix();
}
```

To play several animations at once, pass the animations and their times as arrays, for example `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])`. The animations are layered in the order of the array, and an animation with Override set returns the part to its rest pose before it is applied. Blend weights are honoured as well.

Loop modes behave as in Blockbench. A looping animation starts again once the time passes its length, an animation set to hold on the last frame stays in its last pose, and an animation played once is no longer applied after its end, so the part returns to its rest pose. `renderer.getAnimationLength(animation)` returns the length in seconds, and `renderer.hasAnimation(animation)` tells whether the model has the animation.

Keyframe values may be Molang expressions, which are evaluated as in the Blockbench preview, including the `math.` functions (trigonometry in degrees), conditions, `loop` and variables. `query.anim_time` (the animation time) and `query.life_time` (the time given by the script) are provided automatically, together with `query.delta_time`, `query.time_of_day`, `query.moon_phase`, `query.ground_speed`, `query.distance_from_camera`, `query.get_default_bone_pivot` and a few others. Any other value can be set from the script with `renderer.setMolang(entity, "v.speed", value)` and read with `renderer.getMolang(entity, "v.speed")`. Variables belong to each entity and are kept from frame to frame. Values written in Blockbench's variable placeholders as `v.speed = 2` serve as defaults while the script has not set them; sliders and other preview controls count as 0. A `query.` without a value is taken as 0, and a warning is written to the log once.

### Sounds, particles and timeline scripts

The sound, particle and timeline keyframes of an animation are run when the script calls `renderer.playAnimationEffects(entity, animation, time)`. Each call runs the keyframes passed since the previous call; the first call runs only the keyframes at exactly that time, and a looping animation runs them again each time it starts over. Calling it from `render` on every frame is enough, as repeated calls at the same time do not run anything twice.

The effect of a sound keyframe is a Minecraft sound event id, such as `minecraft:block.note_block.bell` or a sound from a resource pack, and the effect of a particle keyframe is a Minecraft particle id, such as `minecraft:flame`. With a locator set, the sound or particle appears where that locator is at the moment; without one, it appears at the model origin. The pre-effect script of a particle and the scripts of the timeline are run as Molang and may set variables. Bedrock particle effect files (Snowstorm) are not read. A sound or particle that cannot be found is skipped, and a warning is written to the log once.

Animation controllers, IK of null objects, armature bones and the settings that drive the time itself, such as `anim_time_update`, `start_delay` and `loop_delay`, are not used; the time is always given by the script.
