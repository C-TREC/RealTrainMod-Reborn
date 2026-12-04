# RealTrainMod:Reborn 0.3.4-beta

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

## 繁體中文

這一版可以直接讀取 Blockbench 的 `.bbmodel` 模型，並讓為 1.7.10 與 1.12.2 撰寫的追加包腳本能在更多情況下正常運作。另外改善了使用光影包時的繪製效能，也修正了操作部件、探照燈與雲層的幾個問題。世界不需要變更，新的設定項目會自動加入設定檔。伺服器與用戶端請使用相同版本。

### Blockbench 模型

模型設定檔的 `modelFile` 現在可以直接指定 Blockbench 儲存的 `.bbmodel` 檔，不需要先匯出成 OBJ 或 MQO。模型的方向、大小與貼圖會自動處理，內嵌在檔案中的貼圖也可以直接使用。繪製腳本中可以用 `renderer.getPivot(group)` 取得群組在 Blockbench 中設定的旋轉中心，並用 `renderer.rotate(angle, axis, group)` 以該中心轉動部件。目前支援靜態幾何與旋轉中心，Blockbench 的動畫不會被讀取。寫法與注意事項請見 [BBModel.md](BBModel.md)。

### 舊版追加包的腳本

1.7.10 與 1.12.2 的追加包腳本中，常會直接使用 Minecraft 的混淆名稱（`func_` 或 `field_` 開頭的名稱）。先前只有個別整理過的名稱能夠使用，這一版收錄了兩個版本的全部名稱，會自動對應到 1.20.1 中相同的方法或欄位。1.20.1 已經不存在的項目，讀取時會得到預設值（0、false 或 null），寫入則會被忽略，記錄檔中只會出現一次提示，腳本的其餘部分會繼續執行。

此外也加入了 Groovy 執行環境，以及舊版 OpenGL 的頂點陣列與緩衝區功能，使用這些功能繪製的車輛包（例如 CR400AF-2001）現在可以正常顯示。

### 光影包的繪製效能

使用 Iris 或 Oculus 時，畫面外的 RTM 模型不再送往主畫面繪製。停放中的列車與道岔重畫記下的結果時，連續且狀態相同的繪製會合併成一個模型。以 Complementary Reimagined 在機廠內 23 節列車的場景、視距與模擬距離 32 測試，幀率由 70.5 fps 提高到 99.4 fps；未使用光影包時由 85 fps 提高到 93 fps。

這兩項功能分別由 Render 分類的 `shaderPackViewCulling` 與 `bakeReplayedDraws` 控制，預設開啟。先前只能用啟動參數開啟的 `mergeTransformedListDraws` 與 `groupBlockEntityDrawsByState` 也加入了設定檔與設定畫面，預設維持關閉。

在遊戲中開啟或關閉光影包後，合併繪製先前要重新啟動遊戲才會恢復，現在切換後會立即重建。使用光影包時，道碴側面的光照與陰影會依照各面的實際方向計算；未使用光影包時外觀不變。

### 修正

- 帶有操作部件的模型（例如內建的近江鐵道 220 形）沒有顯示選取框，點選時也會選到錯誤的部件。
- 探照燈的光束使幀率大幅下降。
- 未使用光影包時，從雲層下方透過列車窗戶等半透明部件看去，雲會畫在車內之上。
- 部分追加包腳本使用的 1.12.2 方法名稱（取得視角實體、眼睛高度、遊戲內介面等）無法使用。
- 鏡頭移動時，近處的道岔偶爾會殘留上一幀的光照。
- 包管理器的搜尋欄位改到按鈕上方，捲軸也不再遮住標籤。

先前版本的變更請見 [RELEASE_0.3.3-beta.md](RELEASE_0.3.3-beta.md)。

## 日本語

このバージョンでは、Blockbench の `.bbmodel` モデルを直接読み込めるようになり、1.7.10 と 1.12.2 向けに書かれた追加パックのスクリプトが動作する範囲も広がりました。あわせて、シェーダーパック使用時の描画性能を改善し、操作部品、サーチライト、雲に関するいくつかの問題を修正しました。ワールドの変換は不要で、新しい設定項目は設定ファイルに自動で追加されます。サーバーとクライアントは同じバージョンを使用してください。

### Blockbench モデル

モデル設定ファイルの `modelFile` に、Blockbench で保存した `.bbmodel` ファイルを直接指定できるようになりました。OBJ や MQO に書き出す必要はありません。モデルの向き、大きさ、テクスチャは自動で処理され、ファイルに埋め込まれたテクスチャもそのまま使えます。描画スクリプトでは `renderer.getPivot(group)` で Blockbench で設定したグループの回転中心を取得し、`renderer.rotate(angle, axis, group)` でその中心を軸に部品を回転できます。現在対応しているのは静的な形状と回転中心で、Blockbench のアニメーションは読み込まれません。書き方と注意点は [BBModel.md](BBModel.md) を参照してください。

### 旧バージョン向け追加パックのスクリプト

1.7.10 や 1.12.2 の追加パックのスクリプトでは、Minecraft の難読化名（`func_` や `field_` で始まる名前）が直接使われていることがよくあります。これまでは個別に対応した名前しか使えませんでしたが、このバージョンでは両バージョンのすべての名前を収録し、1.20.1 の対応するメソッドやフィールドに自動で結び付けます。1.20.1 に存在しない項目は、読み取ると初期値（0、false、null）になり、書き込みは無視されます。ログには一度だけ通知が出力され、スクリプトの残りの部分はそのまま実行されます。

また、Groovy の実行環境と、旧バージョンの OpenGL の頂点配列およびバッファ機能を追加しました。これらを使って描画する車両パック（CR400AF-2001 など）も正しく表示されるようになりました。

### シェーダーパック使用時の描画性能

Iris や Oculus の使用時、画面外にある RTM のモデルをメイン画面の描画に送らないようにしました。また、停車中の車両や分岐器を記録から描画し直す際、状態が同じ連続した描画を一つのモデルにまとめます。Complementary Reimagined を使い、車両基地に 23 両が停まっている場面（描画距離とシミュレーション距離 32）で計測したところ、70.5 fps から 99.4 fps に向上しました。シェーダーパックを使わない場合は 85 fps から 93 fps です。

これらの機能は Render カテゴリの `shaderPackViewCulling` と `bakeReplayedDraws` で切り替えられ、初期値は有効です。これまで起動引数でしか有効にできなかった `mergeTransformedListDraws` と `groupBlockEntityDrawsByState` も設定ファイルと設定画面に追加しました。こちらの初期値は無効のままです。

ゲーム中にシェーダーパックを切り替えた後、まとめて描画する機能はこれまでゲームを再起動するまで戻りませんでしたが、切り替え直後に作り直されるようになりました。シェーダーパック使用時のバラストの側面は、各面の実際の向きに合わせて光と影が計算されます。シェーダーパックを使わない場合の見た目は変わりません。

### 修正

- 操作部品を持つモデル（内蔵の近江鉄道 220 形など）で選択枠が表示されず、クリックすると別の部品が選ばれることがありました。
- サーチライトの光線でフレームレートが大きく下がっていました。
- シェーダーパックを使わずに雲の下から車両の窓などの半透明部品越しに見ると、雲が車内の上に描かれていました。
- 一部の追加パックのスクリプトが使う 1.12.2 のメソッド名（視点のエンティティ、目の高さ、ゲーム内 GUI など）が使えませんでした。
- カメラが動いているとき、近くの分岐器に前のフレームの光が残ることがありました。
- パックマネージャーの検索欄をボタンの上に移し、スクロールバーがラベルに重ならないようにしました。

以前のバージョンの変更点は [RELEASE_0.3.3-beta.md](RELEASE_0.3.3-beta.md) を参照してください。

## English

This release reads Blockbench `.bbmodel` models directly, and more scripts written for 1.7.10 and 1.12.2 add-on packs now work as they did there. Rendering with shader packs is faster, and several problems with operable parts, searchlights and clouds have been fixed. Worlds do not need to be changed, and the new settings are added to the configuration file automatically. Please use the same version on the server and the client.

### Blockbench models

The `modelFile` entry of a model configuration can now name a `.bbmodel` file saved by Blockbench, without exporting it to OBJ or MQO first. Orientation, scale and textures are handled automatically, and textures embedded in the file can be used as they are. In a render script, `renderer.getPivot(group)` returns the pivot point a group has in Blockbench, and `renderer.rotate(angle, axis, group)` turns a part about that point. Static geometry and pivot points are supported for now; Blockbench animations are not read. See [BBModel.md](BBModel.md) for how to write the configuration and what to watch out for.

### Scripts of older add-on packs

Scripts of 1.7.10 and 1.12.2 add-on packs often use Minecraft's obfuscated names (those beginning with `func_` or `field_`) directly. Until now only names that had been handled one by one could be used. This release includes every such name of both versions and links each to the same method or field in 1.20.1. Where a member no longer exists in 1.20.1, reading it gives the default value (0, false or null) and writing it is ignored; the log mentions it once, and the rest of the script keeps running.

A Groovy runtime and the vertex array and buffer functions of older OpenGL versions have also been added, so vehicle packs that draw with them, such as CR400AF-2001, now display correctly.

### Rendering performance with shader packs

With Iris or Oculus, RTM models outside the view are no longer sent to the main view. When parked trains and turnouts are drawn again from their recordings, consecutive draws in the same state are merged into a single model. With Complementary Reimagined in a depot with 23 parked cars, at render and simulation distance 32, the frame rate went from 70.5 fps to 99.4 fps; without a shader pack it went from 85 fps to 93 fps.

These features are controlled by `shaderPackViewCulling` and `bakeReplayedDraws` in the Render category and are on by default. `mergeTransformedListDraws` and `groupBlockEntityDrawsByState`, which could only be turned on with launch arguments before, are now in the configuration file and the settings screen as well, and stay off by default.

After a shader pack was turned on or off in game, merged drawing used to come back only after restarting the game; it is now rebuilt right after the switch. With a shader pack, the sides of ballast are lit and shaded according to the direction they actually face. Without a shader pack nothing changes.

### Fixes

- Models with operable parts, such as the built-in Ohmi Railway Series 220, showed no selection outline, and clicking could select the wrong part.
- Searchlight beams lowered the frame rate considerably.
- Without a shader pack, clouds seen from below through train windows and other translucent parts were drawn over the car interior.
- Some 1.12.2 method names used by add-on pack scripts (the view entity, eye height, the in-game GUI and others) could not be used.
- While the camera was moving, nearby turnouts could keep the lighting of the previous frame.
- The search box of the pack manager has moved above the buttons, and the scrollbar no longer covers the labels.

For the changes in earlier versions, see [RELEASE_0.3.3-beta.md](RELEASE_0.3.3-beta.md).
