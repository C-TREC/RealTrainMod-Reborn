# RealTrainMod:Reborn

[繁體中文](README.md) ｜ 日本語 ｜ [English](README.en.md)

2013 年、RealTrainMod（RTM）が世に出ました。\
精密なモデル、自由度の高い追加パック、そして独特の運転感覚。今の目で見ても、これに並ぶ Mod はなかなかありません。

ただ、その RTM は今も、かつて一時代を築いた 1.7.10 と 1.12.2 にとどまったままです。

Reborn（再生）という言葉には、この Mod への私たちの願いを込めました。\
RealTrainMod:Reborn（略して RTMR）は、RTM を Minecraft 1.20.1 に移植したものです。新しいバージョンで RTM がもう一度輝くこと、そして長く眠っていたみなさんのワールドや追加パックに、また出番が来ることを願っています。

[ダウンロード](https://github.com/C-TREC/RealTrainMod-Reborn/releases) ｜ [公式サイト](https://www.rtm-reborn.com/jp/home) ｜ [Discord](https://discord.gg/3qvEsjW64r) ｜ [不具合の報告](https://github.com/C-TREC/RealTrainMod-Reborn/issues)

## RTMR とは

RTMR は RTM の非公式移植版です。AppleExtended（1.12.2）をベースに、KaizPatchX（1.7.10）と fixRTM の機能を取り込んでいます。配布については、原作者の NGT-5479 氏から許可をいただいています。

いちばん大切にしているのは互換性です。1.7.10 と 1.12.2 の追加パックは、中のスクリプトも含めて、ほとんどがそのまま使えます。昔の RTM ワールドも、変換して続きを作れます。

そのうえで、これまでになかったものもいくつか作りました。

- ゲームを再起動せずに追加パックを入れ替えられるパック管理
- 1 つの画面で列車をまるごと組める編成ツール
- アニメーション付きの赤と緑の手旗
- 検索と 3D プレビューができる列車の選択画面
- Blockbench のモデルとアニメーションの直接利用
- 雪が積もり、列車が通ると雪煙が上がる線路
- サーバーからプレイヤーへの追加パックの配布

最適化にもかなり力を入れました。追加パックが多いほど違いがはっきり出ます。その経緯は[最適化について](docs/ja_jp/performance.md)に書きました。\
それぞれの機能については[機能の紹介](docs/ja_jp/features.md)をご覧ください。

## はじめる前に

RTMR はまだベータ版で、今も不具合の修正を続けています。そこで、先に 3 つだけお伝えしておきます。

1. 必ずバックアップを取ってください。変換した古いワールドは元に戻せません。コピーを作ってから開いてください。
2. サーバーとプレイヤーは、できるだけ同じバージョンを使ってください。同時に更新する必要があるときは、更新内容の説明に書きます。
3. 問題が起きたときは、[こちら](https://github.com/C-TREC/RealTrainMod-Reborn/issues)か Discord にお知らせください。RTM、AppleExtended、KaizPatchX の作者への問い合わせはご遠慮ください。

## 導入

Minecraft 1.20.1 と Java 17 以降が必要です。Fabric と Forge のどちらにも対応していて、NeoForge 1.20.1 でも使えます。

| ローダー | 前提 Mod |
|---|---|
| Fabric | [Fabric API](https://modrinth.com/mod/fabric-api)、[Architectury API](https://modrinth.com/mod/architectury-api)、[Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) |
| Forge／NeoForge | [Architectury API](https://modrinth.com/mod/architectury-api)、[Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) |

RTMR と前提 Mod を `mods` に、追加パックを `resourcepacks/rtm` に入れて、ゲーム内のパック管理で有効にすれば準備完了です。\
どの jar か迷ったら、`rtmr-universal` を選べば大丈夫です。

前提 Mod のバージョンや更新の方法は、[導入と更新](docs/ja_jp/install.md)をご覧ください。

## ドキュメント

お伝えしたいことが多く、1 ページに詰め込むと探しにくくなるので、章ごとに分けました。

遊ぶ前に読んでおくと役立つもの：

1. [導入と更新](docs/ja_jp/install.md)
2. [追加パック](docs/ja_jp/packs.md)
3. [機能の紹介](docs/ja_jp/features.md)
4. [最適化について](docs/ja_jp/performance.md)
5. [操作とキー](docs/ja_jp/controls.md)
6. [古いワールドの変換](docs/ja_jp/world-conversion.md)
7. [よくある質問](docs/ja_jp/faq.md)
8. [アドオン Mod](docs/ja_jp/addons.md)

普段は読まなくてもよく、必要になったら開くもの：

9. [設定一覧](docs/ja_jp/config.md)
10. [コマンドと権限](docs/ja_jp/commands.md)
11. [サーバーの構築](docs/ja_jp/server.md)
12. [追加パックの制作](docs/ja_jp/pack-making.md)
13. [アドオン Mod の開発](docs/ja_jp/addon-dev.md)
14. [互換性と既知の問題](docs/ja_jp/compatibility.md)
15. [ライセンス、謝辞、ビルド](docs/ja_jp/license.md)

## ライセンス

RTMR による変更部分は、GNU LGPL 3.0（RTM 原作者例外付き）で公開しています。RTM 本体のプログラムとリソースは NGT-5479 氏のもので、許可を得て配布しています。\
転載、Mod パックへの収録、改変の前に、[ライセンスの説明](docs/ja_jp/license.md)をお読みください。

## 最後に

RTM を生み出した NGT-5479 氏、そして今日までつないでくださった Applepie 氏、Kaiz_JP 氏、anatawa12 氏に感謝します。追加パックの作者のみなさん、ここまで応援やテストで支えてくれた仲間たちにも、心からお礼を申し上げます。\
みなさんがいなければ、この再生の日は来ませんでした。

それでは、どうぞ存分にお楽しみください！
