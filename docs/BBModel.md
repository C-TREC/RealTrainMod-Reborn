# Blockbench Models (.bbmodel) in RealTrainMod:Reborn

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

---

## 繁體中文

### 概要

RealTrainMod:Reborn（RTMR）可以直接讀取 Blockbench 儲存的 `.bbmodel` 檔，不需要事先匯出成 OBJ 或 MQO。在模型設定檔的 `modelFile` 中指定 `.bbmodel` 檔即可，其餘的寫法與 OBJ 模型相同。繪製批次、烘焙與剔除等最佳化，也會與 OBJ 模型一樣套用。

目前支援靜態幾何與群組的旋轉中心。Blockbench 的動畫（Animations）不會被讀取；部件的動作請如以往在 JS 繪製腳本中處理，並可依下文所述，以群組的旋轉中心轉動部件。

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

---

## 日本語

### 概要

RealTrainMod:Reborn（RTMR）は、Blockbench で保存した `.bbmodel` ファイルを直接読み込めます。OBJ や MQO への書き出しは必要ありません。モデル設定ファイルの `modelFile` に `.bbmodel` ファイルを指定するだけで、その他の書き方は OBJ モデルと同じです。描画のバッチ処理、ベイク、カリングなどの最適化も、OBJ モデルと同様に適用されます。

現在対応しているのは、静的な形状とグループの回転の中心です。Blockbench のアニメーション（Animations）は読み込まれません。部品の動きはこれまでどおり JS の描画スクリプトで処理してください。後述のとおり、グループの回転の中心を軸に部品を回転させることができます。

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

---

## English

### Overview

RealTrainMod:Reborn (RTMR) loads `.bbmodel` files saved by Blockbench directly, with no need to export them to OBJ or MQO first. Set `modelFile` in the model config to the `.bbmodel` file; everything else is written as for an OBJ model. Batching, baking, culling and the other rendering optimisations apply to these models just as they do to OBJ models.

Static geometry and group pivots are supported at present. Blockbench animations are not read; parts are animated in the JavaScript render script as before, and they can be rotated about the pivot of their group as described below.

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
