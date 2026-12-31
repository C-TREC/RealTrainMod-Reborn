# 設定一覧

前のページ：[アドオン Mod](addons.md) ｜ [ホームに戻る](../../README.ja.md) ｜ 次のページ：[コマンドと権限](commands.md)

先に結論を言うと、初期値がそのまま私たちのおすすめで、普通は変える必要がありません。\
このページは、自分で調整したい方や、問題の原因を調べている方のためのものです。

## どこで設定するか

- Fabric：Mod Menu を入れて、Mod 一覧から RTM の設定を開く
- Forge：Mod 一覧の「設定」ボタン
- ゲーム中：キー割り当ての「RTM の設定」（初期状態では未割り当て）

項目は画面の左側でいくつかに分類されていて、選ぶとその分類だけが表示されます。fixRTM と AppleExtended の項目はそれぞれ別の分類です。右上の欄では、項目の名前と説明から検索できます。Ctrl＋F でも使えます。項目にマウスを乗せると説明が表示され、Shift を押している間は詳しい説明になります。\
* の付いた項目は再起動が必要です。画面にない項目は、`config` フォルダーのファイルを直接編集してください。

| ファイル | 内容 |
|---|---|
| `rtm.cfg` | RTM と RTMR の設定 |
| `fix-rtm.cfg` | fixRTM の設定 |
| `appleextended.cfg` | AppleExtended の設定 |

以下の表の「対象」は、どちら側の設定で決まるかを表します。「プレイヤー」は自分だけに影響し、「サーバー」はサーバーの設定が優先されます。「それぞれ」は、プレイヤーとサーバーがそれぞれ自分の設定を使います。

## よく変更される項目

| 設定 | 初期値 | 対象 | 説明 |
|---|---|---|---|
| `newModelScreen` | `true` | プレイヤー | 新しい列車選択画面を使います。オフにすると RTM の元の画面になります |
| `snowOnRoadbed` | `true` | プレイヤー | 線路の積雪と雪煙 |
| `snowFadeDistance` | `3` | プレイヤー | 雪のある所とない所の境目で、雪が何ブロックかけてまばらになるか。0～16 で、0 にすると境目がはっきりします |
| `driverHeight` | `1.12.2` | プレイヤー | 運転席の高さ。`1.7.10` にも変更できます |
| `dismountInPlace` | `true` | サーバー | 降りたとき、座っていた場所に残ります。オフにすると車両の横に移ります |
| `GeneratingDistance` | `64` | サーバー | レールを敷ける最大距離。256 以下をおすすめします |
| `GeneratingHeight` | `8` | サーバー | レールを敷ける最大の高低差。256 以下をおすすめします |

## 追加パックとメモリ

| 設定 | 初期値 | 対象 | 説明 |
|---|---|---|---|
| `packLoadMode` | `resourcepacks` | それぞれ | 追加パックの場所。`resourcepacks` は `resourcepacks/rtm`、`mods` は `mods` フォルダーです |
| `lazyModelConstruct` | `true` | プレイヤー | モデルを初めて使うときに作ります。オフにすると読み込みが長くなり、メモリも多く使います |
| `idleModelUnloadMinutes` | `10` | プレイヤー | 何分間使われなかったモデルをメモリから外すか。最大 1440 で、0 にすると外しません |
| `releaseIdleModelGeometry` | `true` | プレイヤー | しばらく使わない形状データを、一時ファイル `rtm-cache` に移します |
| `preloadTextures` | `false` | プレイヤー | 読み込み時にすべてのテクスチャを用意します。ビデオメモリを多く使います |
| `modelPackLoadSpeed` | `2` | それぞれ | 読み込みに使うプロセッサの量。0 は元の方式、1 はシングルスレッド、2 は 3 分の 1、3 はすべて。3 が最速ですが、読み込み中はパソコンが重くなります |
| `scriptingMode` | `use-default` | それぞれ | スクリプトの実行方式。再起動が必要です。下の説明をご覧ください |
| `cachedPolygonModelEnabled` | `true` | それぞれ | 読み込んだモデルをキャッシュし、2 回目からの起動を速くします |
| `kaizPatchXPersonaPacks` | `E259-1.7.10*` | サーバー | どの追加パックを KaizPatchX 上で動いているものとして扱うか |
| `dummyModelPackEnabled` | `true` | それぞれ | 足りないモデルに fixRTM の代替モデルを使います |

`scriptingMode` には次の値を指定できます。

- `use-default`：今のところ `better-with-nashorn` と同じ
- `better-with-nashorn`：スクリプトがエンジンを共有します。メモリが少なく、読み込みも速くなります
- `use-rtm-normal`：RTM と同じで、スクリプトごとにエンジンを 1 つ使います。追加パックが動かないときに試してみてください
- `cache-with-sai`：メモリが最も少なく、読み込みも最速です。ただし描画のスクリプトが 2～3 倍遅くなり、動かない追加パックもあります

## 列車

| 設定 | 初期値 | 対象 | 説明 |
|---|---|---|---|
| `jumpDoorKeys` | `true` | プレイヤー | ジャンプ＋A／D でドアを開閉します |
| `notchRepeatInterval` | `1` | プレイヤー | キーを押し続けたとき、何 tick ごとに 1 段切り替えるか。1～20 |
| `trainControllerButtons` | （[操作とキー](controls.md#コントローラーでの運転)を参照） | プレイヤー | コントローラーの各ボタンの機能。設定画面の「設定…」から変更します |
| `showControlSource` | `true` | プレイヤー | 自動システムが介入したとき、どれが制御しているかを画面に表示します |
| `controlSourceDetail` | `decimal` | プレイヤー | 2 つのノッチの間にあるときの表示方法。`decimal`、`steps`、`percent`、`none` |
| `driverOverridesAuto` | `false` | サーバー | 自動運転中、運転士がマスコンを力行側に入れると運転を引き継ぎます |
| `chunkPreloadSeconds` | `20` | サーバー | 列車が何秒後に着く所までのチャンクを前もって読み込むか。0 でオフ |
| `formationToolMaxCars` | `32` | サーバー | 一度に置ける最大の両数。1～128 |
| `enableCantCamera` | `true` | プレイヤー | 視点を線路に合わせて傾けます |
| `allowPlacingVehiclesOnProtectedRail` | `true` | サーバー | ロックされたレールの上にも車両を置けます |

## レールとマーカー

| 設定 | 初期値 | 対象 | 説明 |
|---|---|---|---|
| `MarkerDisplayDistance` | `100` | プレイヤー | マーカーのプレビュー線を何ブロック先まで表示するか |
| `disableAutoSplitByDefault` | `false` | サーバー | 長いレールを、初期設定では自動分割しないようにします |
| `showRailLength` | `true` | プレイヤー | プレビュー線の中央にレールの長さを表示します |
| `markerDistancesMoreRealPosition` | `true` | プレイヤー | マーカーの目盛りをより正確な位置に描きます |
| `mergeMarker` | `true` | プレイヤー | クリエイティブのインベントリに、マーカーを 1 種類だけ表示します |
| `connector search range` | `32` | サーバー | 配線できる最大距離 |

## 音

| 設定 | 初期値 | 対象 | 説明 |
|---|---|---|---|
| `sound train`、`sound gun` | `100` | プレイヤー | 列車、銃の音量 |
| `enableJointSound` | `true` | プレイヤー | 標準のレールのジョイント音 |
| `enableNotchSound` | `true` | プレイヤー | 標準のノッチ操作音 |
| `runningSoundRange` | `16` | プレイヤー | 走行音が聞こえる距離 |
| `hornSoundRange` | `16` | プレイヤー | 警笛が聞こえる距離 |
| `crossingSoundRange` | `64` | プレイヤー | 踏切の警報音が聞こえる距離 |
| `expandPlayableSoundCount` | `true` | プレイヤー | 同時に鳴らせる音の数を増やします |

## 見た目

ここにあるのはすべてプレイヤー自身の設定で、変更はすぐに反映されます。\
線路の積雪の項目は、上の[よく変更される項目](#よく変更される項目)にあります。

| 設定 | 初期値 | 説明 |
|---|---|---|
| `smoothVehicleAnimation` | `true` | ドアやパンタグラフなどの動きを滑らかに表示します |
| `vehicleLightGradient` | `true` | 車体の明るさを前から後ろへ少しずつ変化させます。オフにすると 1 両全体が同じ明るさになります |
| `enableSmoothLight` | `true` | 上の項目と組み合わせて、明るさの変化をより滑らかにします |
| `do smoothing` | `true` | 内蔵モデルを滑らかな陰影で描きます |
| `distantHorizonsFarView` | `true` | Distant Horizons の遠景に RTM のものを表示します |

## 最適化

ここにあるのはすべてプレイヤー自身の設定で、変更はすぐに反映されます。

| 設定 | 初期値 | 説明 |
|---|---|---|
| `replayUnchangedModels` | `true` | 変化のないモデルは前回の描画を使い回し、毎フレームのスクリプト実行をやめます |
| `replayRegionMerge` | `true` | 上のモデルを 16×16 ブロックごとにまとめて描きます。シェーダーパック使用時に特に効果があります |
| `bakeReplayedDraws` | `true` | 細かい部品をまとめます。ビデオメモリを少し多く使います |
| `crossBlockEntityBatching` | `true` | 隣り合うブロックのモデルをまとめて描きます |
| `instancedBatchFallback` | `true` | 上の項目の代わりに、macOS などの環境で使う方式です |
| `shaderPackViewCulling` | `true` | シェーダーパック使用時、視野の外にあるモデルを描きません。影は残ります |
| `distantRailScriptThrottle` | `true` | 遠くの分岐器は、毎フレームスクリプトを実行しないようにします |
| `distantRailScriptNear` | `64` | どこからを遠くとするか（ブロック） |
| `distantRailScriptBudgetMs` | `1.5` | 遠くの分岐器の更新に 1 フレームで使う時間（ミリ秒） |
| `distantRailScriptMaxStaleMs` | `1000` | 遠くの分岐器を、最長でどれだけの間隔で更新するか（ミリ秒） |
| `railListPrewarm` | `true` | まだ見えていないレールを前もって準備し、振り向いたときのカクつきを防ぎます |
| `railListPrewarmBudgetMs` | `2.0` | その準備に 1 フレームで使う時間（ミリ秒） |
| `mergeTransformedListDraws` | `false` | 動かした部品もまとめます。縁の数ピクセルが変わることがあります |
| `groupBlockEntityDrawsByState` | `false` | さらにグループ分けして描きます。重なった面では、もう一方の面が見えることがあります |

`distantHorizonsFarTrainRange`（初期値 16384 ブロック）はサーバー側の設定で、遠くの列車の位置をプレイヤーに知らせる最大距離です。列車の位置を公開したくない場合は、小さくするか 0 にしてください。

## サーバー

サーバーから配る追加パックの設定は、[サーバーの構築](server.md#追加パックをプレイヤーに配る)をご覧ください。

| 設定 | 初期値 | 説明 |
|---|---|---|
| `vehicleMovementBatching` | `true` | 列車の位置のパケットをまとめ、列車が多くても ping が跳ね上がらないようにします |
| `dataMapSkipUnchangedSync` | `true` | スクリプトが同じデータを繰り返し書き込んでも、送信しません |
| `fastChunkBookkeeping` | `true` | 大量のチャンクを読み込んだままにするときの負担を減らします |
| `addAllowAllPermission` | `true` | 権限 `fixrtm.all_permit` を使います |
| `addNegativePermission` | `true` | `negative.` で始まる禁止の権限を使います |
| `enableBlockChangeLog` | `false` | ブロックの変更を記録します |

## 互換と変換

| 設定 | 初期値 | 説明 |
|---|---|---|
| `offThreadBlockEntityFix` | `true` | CB Multipart と一緒に使ったときに固まるのを防ぎます（Forge） |
| `projectRedWireFix` | `true` | 信号源を切ったのに、チャンクを読み込み直すと ProjectRed のワイヤーやバンドルケーブルにまた電気が流れる問題を修正します（Forge） |
| `autoRestoreSameName` | `false` | 古いワールドのプレースホルダーを、名前が同じならそのまま元に戻します |

## その他

| 設定 | 初期値 | 対象 | 説明 |
|---|---|---|---|
| `Gun Break Block` | `true` | サーバー | 銃砲の弾でブロックが壊れるようにします |
| `delete bat` | `false` | サーバー | コウモリを出現させません |
| `version check` | `true` | プレイヤー | 起動時に RTM と追加パックの新しいバージョンを確認します |
| `maxDownloadKB`、`maxImageSize` | `4096` | プレイヤー | URL から画像を読み込むときの大きさの上限（KB、ピクセル） |
| `actionPartsImprovements` | `true` | プレイヤー | 遠すぎる車内のスイッチをクリックできないようにします |
| `changeTestTrainTexture` | `true` | プレイヤー | テスト列車のアイコンに TEST の文字を付けます |
| `useThreadLocalProperties` | `true` | それぞれ | CustomNPCs との問題を修正します。再起動が必要です |
| `reduceConstructModelLog` | `true` | それぞれ | モデルごとの作成メッセージを log に書きません |
| `addModelPackInformationInAllCrashReports` | `false` | それぞれ | クラッシュレポートに全追加パックの情報を付けます。起動するたびにオフに戻ります |

## 表示の問題を調べる

どの最適化が原因か分からないときは、ゲーム内の `/rtmrender` で一時的に切り替えられます。

| コマンド | 働き |
|---|---|
| `/rtmrender` | すべてのスイッチを一覧表示 |
| `/rtmrender trainreplay off` | 1 つだけオフにする。複数の名前は `+` でつなぎます |
| `/rtmrender all off` | すべてオフにする |
| `/rtmrender all on` | 設定ファイルの状態に戻す |
| `/rtmrender info` | スイッチ、シェーダーパック、グラフィックドライバーを表示 |

オフにしている間は、画面の左上に表示が出ます。この変更は保存されず、再起動すると元に戻ります。\
起動引数に `-Drtm.perf.trainreplay=false` のように書く方法もあり、設定ファイルより優先されます。
