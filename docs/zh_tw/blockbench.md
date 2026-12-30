# Blockbench 模型（.bbmodel）

[追加包製作](pack-making.md) ｜ [回到首頁](../../README.md)

## 概要

以前用 Blockbench 做好模型，要先匯出成 OBJ 或 MQO 才能放進 RTM，每改一次就要再匯出一次。

現在 RTMR 可以直接讀取 `.bbmodel`，在設定檔的 `modelFile` 填入檔案就好，其他寫法和 OBJ 模型相同，繪製上的優化也一樣會套用。

另外也可以在腳本中照著群組的旋轉中心轉動部件，或是播放在 Blockbench 裡做好的動畫。

## 設定檔的寫法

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

## 群組就是部件

Blockbench 的群組名稱就是 RTM 的部件名稱，腳本裡的 `new Parts("door_L")` 會對應到同名的群組。

群組裡還有群組的時候，方塊和網格屬於最內層的那一個。例如 `body > door_L > handle` 裡的方塊屬於 `handle`，不屬於 `door_L`。

其他規則：

- 不在任何群組裡的方塊或網格，會用自己的名稱成為一個部件
- 名稱相同的群組會合併成同一個部件，不管在哪一層
- 取消「匯出」（Export）的群組和元素不會讀取
- 定位點（Locator）和空物件（Null Object）沒有形狀，也會略過

在 Blockbench 裡設定的旋轉會直接反映在形狀上，看到什麼樣子，遊戲裡就是什麼樣子。

## 支援的元素

方塊（Cube）支援逐面 UV、方塊 UV（Box UV，包含鏡像）、UV 旋轉、元素旋轉和膨脹（Inflate）。貼圖設為「無」的面不會繪製。

網格（Mesh）支援三角形和四邊形，四邊形會依照 Blockbench 的頂點順序分成兩個三角形。五個頂點以上的面會略過，請先切開。\
網格設為平滑著色（Smooth Shading）時，所屬的群組會使用平滑法線。

## 方向與比例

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

## 貼圖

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

## 在腳本中轉動部件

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

### 想自己寫座標

也可以像 OBJ 模型那樣自己指定座標，不過 Blockbench 裡的數值要先換算：

- 預設方向：x 和 z 加上負號，再全部除以 16。例如 (12, 0, 33.6) 會變成 (-0.75, 0, -2.1)
- 寫了 `bbmodelRotation: [0, 0, 0]`：只要除以 16
- Java 方塊格式：先把 x 和 z 各減去 8

## 播放 Blockbench 動畫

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

### 同時播放好幾個動畫

用陣列寫出動畫和各自的時間，例如 `renderer.pose(entity, "arm", ["walk", "wave"], [t1, t2])`。

動畫會照順序疊加。設定為「覆蓋」（Override）的動畫，會先把部件恢復成原本的姿勢再套用。混合權重（Blend Weight）也有效。

### 循環模式

和 Blockbench 相同：

- 循環（Loop）：超過長度後從頭重複
- 停留在最後一格（Hold）：停在最後的姿勢
- 播放一次（Once）：超過長度後不再套用，部件回到原本的姿勢

`renderer.getAnimationLength(動畫名稱)` 可以取得動畫的長度（秒），`renderer.hasAnimation(動畫名稱)` 可以確認動畫是否存在。

### Molang

關鍵影格可以使用 Molang 運算式，計算方式和 Blockbench 的預覽相同，包含 `math.` 函式（三角函數的單位是度）、條件式、`loop` 和變數。

可以使用的 `query.`：

- `query.anim_time`：動畫時間
- `query.life_time`：腳本指定的時間
- `query.delta_time`、`query.time_of_day`、`query.moon_phase`、`query.ground_speed`、`query.distance_from_camera`、`query.get_default_bone_pivot` 等

其他沒有值的 `query.` 會當成 0，並在記錄檔留下一行警告。

腳本想把數值交給動畫，請用 `renderer.setMolang(entity, "v.speed", 數值)`，讀取則是 `renderer.getMolang(entity, "v.speed")`。變數屬於各個實體，換動畫時也會保留。

Blockbench「變數預覽」（Variable Placeholders）裡寫成 `v.speed = 2` 的數值，會在腳本沒有設定時當成預設值。滑桿之類預覽用的控制項則當成 0。

## 音效、粒子與時間軸

動畫裡的音效、粒子和時間軸，由腳本呼叫 `renderer.playAnimationEffects(entity, 動畫名稱, 時間)` 觸發。

通常在 `render` 裡每次繪製時呼叫就好，它會執行上次呼叫之後經過的關鍵影格，同一個時間呼叫好幾次也不會重複觸發。\
第一次呼叫只會執行剛好在那個時間的關鍵影格。循環的動畫從頭重複時，會再觸發一次。

「效果」這一欄要填的是 Minecraft 的 ID：

- 音效：例如 `minecraft:block.note_block.bell`，也可以是資源包裡的音效
- 粒子：例如 `minecraft:flame`

有指定定位點（Locator）時，會出現在定位點目前的位置，沒有指定就是模型的原點。\
粒子的「效果前腳本」和時間軸的腳本會以 Molang 執行，可以用來設定變數。\
找不到音效或粒子時會略過，並在記錄檔留下一行警告。

## 目前還不支援的

- 動畫控制器（Animation Controllers）
- 空物件的 IK，以及骨架（Armature）的骨骼
- `anim_time_update`、`start_delay`、`loop_delay` 等和時間有關的設定，時間一律由腳本決定
- 基岩版的粒子效果檔（Snowstorm）
