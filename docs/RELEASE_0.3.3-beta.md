# RealTrainMod:Reborn 0.3.3-beta

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

## 繁體中文

這一版以列車與道岔的繪製效能為主，特別是機廠、車站這類同時停著許多列車的場景，並讓車門、集電弓等動畫在高幀率下更順暢。世界不需要變更，新的設定項目會自動加入設定檔並預設開啟。伺服器與用戶端請使用相同版本。

### 停放中的列車

先前每一節列車在每一幀都要執行一次車輛包的繪製腳本，列車一多，腳本的執行時間就成為幀率的主要瓶頸。這一版會記住停放中的列車畫了什麼，只要內容沒有變化，就直接重畫記下的結果，不再執行腳本。車門、燈光、方向幕、速度等任何狀態改變時，會在同一幀重新執行腳本，所以畫面與先前相同。內容一直沒有變化的列車，每隔 1 秒到最長 8 秒仍會重新執行一次確認。會自行播放動畫或在繪製時寫入資料的腳本，維持每幀執行。使用光影包時，陰影與畫面本身在同一幀只執行一次腳本。

以 34 節列車停放在平地、視距與模擬距離 32 測試（RTX 3070 Ti），開關這項功能的結果如下。

| 條件 | 關閉 | 開啟（預設） |
|---|---|---|
| Sodium | 約 109 fps | 約 400 fps |
| Iris＋Complementary Reimagined | 54.3 fps | 86.2 fps |

這項功能由 Render 分類的 `vehicleRenderReplay` 控制，預設開啟。與 1.12.2 版不同的是，被重畫的列車不會執行腳本，因此腳本自己保存的數值（例如 `renderer.setData` 或腳本中的全域變數）更新的頻率會降低。如果某個車輛包依賴每幀執行腳本，請關閉這個選項。

### 近處的道岔

距離 `distantRailScriptNear`（預設 64 格）以內的道岔，先前每一幀都會執行腳本。這一版比照停放中的列車：道岔靜止且畫出的內容沒有變化時，直接重畫記下的結果。道岔轉換時仍在同一幀顯示，其餘情況至少每秒重新執行一次。在機廠道岔處（視距與模擬距離 32），幀率由 92.7 fps 提高到 106.7 fps。

這項功能由 Render 分類的 `nearRailScriptReplay` 控制，預設開啟。與 1.12.2 版不同的是，周圍亮度改變時，道岔最多會晚一秒反映，腳本自己保存的數值更新頻率也會降低。

### 動畫的平滑化

車門、集電弓、車輪、座椅與方向幕的動畫原本只在每個遊戲 tick 前進一步，也就是每秒 20 格，在高幀率下看起來會一頓一頓的。這一版在繪製時依照幀與幀之間的時間補間，動畫會跟著幀率順暢移動。腳本讀到的開關狀態（例如車門是否完全關閉）與先前相同。這項功能由 Render 分類的 `smoothVehicleAnimation` 控制，預設開啟。

### 光影包的 PBR 貼圖

先前使用 Iris 或 Oculus 時，車輛包等追加包貼圖旁的法線貼圖（`_n`）與高光貼圖（`_s`）不會被光影包讀取。現在使用會讀取資源包 PBR 貼圖的光影設定（例如 labPBR）時，這些貼圖會套用到 RTM 的模型上。

### 其他

- 使用光影包時，連續繪製的列車會沿用同一個著色器，與 0.3.2-beta 中方塊實體的做法相同。
- 有光照漸層的車體也能合併繪製，減少對 GPU 的呼叫次數。
- 腳本重複寫入相同的資料值時，不再重複送出給伺服器。

先前版本的變更請見 [RELEASE_0.3.2-beta.md](RELEASE_0.3.2-beta.md)。

## 日本語

このバージョンでは、主に車両と分岐器の描画性能を改善しました。車両基地や駅のように多くの車両が停まっている場面で特に効果があります。また、ドアやパンタグラフなどのアニメーションが高いフレームレートでも滑らかに動くようになりました。ワールドの変換は不要で、新しい設定項目は設定ファイルに自動で追加され、初期値は有効です。サーバーとクライアントは同じバージョンを使用してください。

### 停車中の車両

これまでは、すべての車両が毎フレーム車両パックの描画スクリプトを実行していたため、車両が多いとスクリプトの実行時間がフレームレートを大きく下げる原因になっていました。このバージョンでは、停車中の車両が描いた内容を記録し、内容が変わらない間はスクリプトを実行せずに記録した結果をそのまま描画します。ドア、ライト、方向幕、速度などの状態が変わると同じフレームでスクリプトを実行し直すため、見た目はこれまでと同じです。内容が変わらない車両も、1 秒から最長 8 秒の間隔でスクリプトを実行し直して確認します。自分でアニメーションを再生するスクリプトや、描画中にデータを書き込むスクリプトは、これまでどおり毎フレーム実行されます。シェーダーパック使用時は、影とメイン画面の描画で同じフレームのスクリプト実行を共有します。

車両 34 両を平地に停め、描画距離とシミュレーション距離 32 で計測した結果（RTX 3070 Ti）は次のとおりです。

| 条件 | 無効 | 有効（初期値） |
|---|---|---|
| Sodium | 約 109 fps | 約 400 fps |
| Iris＋Complementary Reimagined | 54.3 fps | 86.2 fps |

この機能は Render カテゴリの `vehicleRenderReplay` で切り替えられ、初期値は有効です。1.12.2 版との違いとして、記録から描画される車両ではスクリプトが実行されないため、スクリプト自身が保持する値（`renderer.setData` やスクリプト内のグローバル変数など）の更新頻度が下がります。毎フレームのスクリプト実行を前提とした車両パックでは、この設定を無効にしてください。

### 近くの分岐器

`distantRailScriptNear`（初期値 64 ブロック）以内の分岐器は、これまで毎フレームスクリプトを実行していました。このバージョンでは停車中の車両と同様に、分岐器が動いておらず描画内容も変わらない間は、記録した結果をそのまま描画します。転換時は同じフレームで表示され、それ以外の場合も少なくとも 1 秒に 1 回はスクリプトを実行し直します。車両基地の分岐器付近（描画距離とシミュレーション距離 32）では、92.7 fps から 106.7 fps に向上しました。

この機能は Render カテゴリの `nearRailScriptReplay` で切り替えられ、初期値は有効です。1.12.2 版との違いとして、周囲の明るさが変わったときの反映が最大 1 秒遅れることがあり、スクリプト自身が保持する値の更新頻度も下がります。

### アニメーションの補間

ドア、パンタグラフ、車輪、座席、方向幕のアニメーションは、これまでゲームの tick ごと、つまり 1 秒に 20 回しか進まなかったため、高いフレームレートではカクついて見えていました。このバージョンでは描画時にフレーム間の時間に応じて補間するので、フレームレートに合わせて滑らかに動きます。スクリプトが読み取る状態（ドアが完全に閉じているかどうかなど）はこれまでと同じです。この機能は Render カテゴリの `smoothVehicleAnimation` で切り替えられ、初期値は有効です。

### シェーダーパックの PBR テクスチャ

これまで Iris や Oculus を使用していても、車両パックなどのテクスチャに付属する法線マップ（`_n`）とスペキュラーマップ（`_s`）はシェーダーパックに読み込まれませんでした。リソースパックの PBR テクスチャを読み込むシェーダー設定（labPBR など）では、これらのテクスチャが RTM のモデルにも適用されるようになりました。

### その他

- シェーダーパック使用時、続けて描画される車両は同じシェーダーを使い続けます。0.3.2-beta のブロックエンティティと同じ方式です。
- 光の濃淡がある車体もまとめて描画できるようになり、GPU への呼び出し回数が減りました。
- スクリプトが同じデータ値を繰り返し書き込んだ場合に、サーバーへ重複して送信しなくなりました。

以前のバージョンの変更点は [RELEASE_0.3.2-beta.md](RELEASE_0.3.2-beta.md) を参照してください。

## English

This release focuses on rendering performance for trains and turnouts, especially in depots and stations where many trains are parked at once. Door, pantograph and other animations also move smoothly at high frame rates now. Worlds do not need to be changed; the new settings are added to the configuration file automatically and are enabled by default. Please use the same version on the server and the client.

### Parked trains

Until now every car ran its vehicle pack's render script on every frame, so with many trains the script time became the main limit on the frame rate. This release remembers what a parked car drew and, as long as nothing changes, draws that again instead of running the script. Any change of state, such as the doors, lights, rollsign or speed, runs the script again in the same frame, so the picture is the same as before. A car whose drawing never changes is still checked by running its script every 1 to 8 seconds. Scripts that animate by themselves or write data while drawing keep running every frame. With a shader pack, the shadow pass and the main view share one script run per frame.

With 34 cars parked on flat ground, at render and simulation distance 32 (RTX 3070 Ti), turning the feature off and on gives the following.

| Setup | Off | On (default) |
|---|---|---|
| Sodium | about 109 fps | about 400 fps |
| Iris + Complementary Reimagined | 54.3 fps | 86.2 fps |

The feature is controlled by `vehicleRenderReplay` in the Render category and is on by default. Unlike the 1.12.2 version, a car that is drawn again from its recording does not run its script, so values the script keeps for itself (for example through `renderer.setData` or global variables in the script) are updated less often. If a vehicle pack relies on its script running every frame, please turn this option off.

### Nearby turnouts

Turnouts within `distantRailScriptNear` blocks (64 by default) used to run their script on every frame. Like parked trains, a turnout that is standing still and keeps drawing the same is now drawn again from its recording. Switching still shows in the same frame, and the script runs again at least once a second in any case. Near the depot turnouts (render and simulation distance 32) the frame rate went from 92.7 fps to 106.7 fps.

The feature is controlled by `nearRailScriptReplay` in the Render category and is on by default. Unlike the 1.12.2 version, a change in the surrounding brightness can show up to one second late on a turnout, and values the script keeps for itself are updated less often.

### Smoother animation

Doors, pantographs, wheels, seats and rollsigns used to advance only once per game tick, that is 20 steps per second, which looked choppy at high frame rates. They are now interpolated between ticks while drawing, so they move smoothly at any frame rate. The states a script reads, such as whether a door is fully closed, are the same as before. The feature is controlled by `smoothVehicleAnimation` in the Render category and is on by default.

### PBR textures with shader packs

With Iris or Oculus, the normal maps (`_n`) and specular maps (`_s`) next to the textures of vehicle packs and other add-on packs were not picked up by the shader pack. With shader settings that read resource pack PBR textures (labPBR, for example), these maps are now applied to RTM models as well.

### Other changes

- With a shader pack, trains drawn one after another keep using the same shader, as block entities already did in 0.3.2-beta.
- Car bodies with lighting gradients can now be drawn in batches as well, which reduces the number of calls to the GPU.
- When a script writes the same data value again, it is no longer sent to the server again.

For the changes in earlier versions, see [RELEASE_0.3.2-beta.md](RELEASE_0.3.2-beta.md).
