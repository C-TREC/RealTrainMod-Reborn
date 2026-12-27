# アドオン Mod の開発

前のページ：[追加パックの制作](pack-making.md) ｜ [ホームに戻る](../../README.ja.md) ｜ 次のページ：[互換性と既知の問題](compatibility.md)

Java や Kotlin でアドオン Mod を作りたい方に向けたページです。\
外部から使うためのクラスは、すべて `tw.com.c_trec.rtmr.api` にあります。まだベータ版なので、今後変わる可能性があることをあらかじめご承知おきください。

## 列車の自動制御

`tw.com.c_trec.rtmr.api.train.TrainControl`

ATS、ATC、ATO のようなシステムが、運転士のマスコンを動かさずに独自の指令を出せます。実際の指令は、マスコンと各システムの要求をまとめて決まり、非常ブレーキが最優先です。\
追加パックのスクリプトからも使えます。

詳しい説明は [TrainControl](../TrainControl.md#日本語) をご覧ください。

## そのほかのフック

| クラス | 用途 |
|---|---|
| `api.train.TrainSpawner` | 列車の一覧の取得、プログラムからの列車の設置 |
| `api.train.TrainEvents` | 列車の設置、撤去、クリック、出現などのイベント |
| `api.train.TrainPowerHooks` | 電源と、力行・ブレーキの倍率の制御 |
| `api.train.BogieMaintenance` | 台車の分離、取り付け、ジャッキアップ |
| `api.rail.RailLayer` | プログラムからの直線レールの敷設 |
| `api.rail.LoadedRailBlocks` | 読み込み済みチャンクにあるレールの取得 |
| `api.RtmSteelmaking` | RTM の製鋼の無効化 |
| `api.model.BBModels`、`BBAnimator` | Blockbench のモデルとアニメーションの使用 |

`TrainSpawner`、`TrainEvents`、`TrainPowerHooks`、`BogieMaintenance`、`RailLayer`、`RtmSteelmaking` の使い方は[アドオン Mod 用フック](../AddonHooks_TM.md#日本語)を、Blockbench については [Blockbench モデル](../BBModel.md#日本語)をご覧ください。

## コンパイル

まだ Maven では公開していないので、使うローダーの jar をダウンロードして依存関係に加えてください。\
`rtmr-universal` はクラスが内側の jar に入っているため、コンパイルには使えません。`rtmr-fabric` か `rtmr-forge` を使ってください。

## ライセンス

RTMR は LGPL 3.0 で公開しています。アドオン Mod のライセンスは自由に決めてかまいませんが、RTMR のコードをコピーしたり改変したりした場合は、[ライセンスの説明](license.md)に従ってください。
