# 導入と更新

[ホームに戻る](../../README.ja.md) ｜ 次のページ：[追加パック](packs.md)

## 必要なもの

Minecraft 1.20.1 と Java 17 以降、それに次のどちらかのローダーが必要です。

Fabric：

| Mod | バージョン |
|---|---|
| Fabric Loader | 0.15 以降 |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.92.3+1.20.1 以降 |
| [Architectury API](https://modrinth.com/mod/architectury-api)（Fabric） | 9.2.14 以降 |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | 1.10.17+kotlin.1.9.22 以降 |

Forge または NeoForge：

| Mod | バージョン |
|---|---|
| Forge | 47 以降、または NeoForge 1.20.1 |
| [Architectury API](https://modrinth.com/mod/architectury-api)（Forge） | 9.2.14 以降 |
| [Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) | 4.10 以降（4.x） |

## どの jar を選べばいいか

[ダウンロードページ](https://github.com/C-TREC/RealTrainMod-Reborn/releases)には、バージョンごとに 3 つのファイルがあります。中身は同じで、違うのは対応するローダーだけです。

| ファイル | 対応ローダー |
|---|---|
| `rtmr-universal-1201-<バージョン>.jar` | Fabric、Forge、NeoForge のどれでも |
| `rtmr-fabric-1201-<バージョン>.jar` | Fabric |
| `rtmr-forge-1201-<バージョン>.jar` | Forge、NeoForge |

迷ったら `rtmr-universal` を選んでください。ファイルが少し大きくなるだけです。\
入れるのは 3 つのうち 1 つだけです。一緒に入れるとぶつかってしまいます。

`rtmr-universal` を使うと、Forge の Mod 一覧に「RealTrainMod: Junction」が 1 つ増えます。RTMR を読み込むためだけのものなので、見かけても心配はいりません。

## 導入の手順

1. ローダーをインストールし、ゲームを一度起動します。
2. RTMR と前提 Mod を `mods` フォルダーに入れます。
3. 追加パックを `resourcepacks/rtm` フォルダーに入れます。フォルダーがなければ自分で作ってください。
4. ゲームに入ってパック管理を開き、使いたい追加パックを有効にして「完了」を押します。

忘れやすいのが 4 番目です。入れたばかりの追加パックは、最初は無効になっています。詳しくは[追加パック](packs.md)をご覧ください。

## 更新

古い jar を取り除いてから、新しいものを入れてください。設定ファイル、追加パック、ワールドはそのままで大丈夫です。

とはいえまだベータ版なので、更新の前にはワールドのバックアップをおすすめします。\
マルチプレイの場合、サーバーとプレイヤーを同時に更新する必要があるバージョンでは、[更新内容](https://github.com/C-TREC/RealTrainMod-Reborn/releases)の冒頭にそのことを書いています。

## 一緒に入れられる Mod

どれも必須ではありませんが、入れておくと便利です。

| Mod | 用途 |
|---|---|
| [Mod Menu](https://modrinth.com/mod/modmenu)（Fabric） | Mod 一覧から RTM の設定画面を開けます。Forge には最初から「設定」ボタンがあるので不要です |
| [JEI](https://modrinth.com/mod/jei) または [REI](https://modrinth.com/mod/rei) | RTM の作業台のレシピを確認できます |
| [Patchouli](https://modrinth.com/mod/patchouli) | ゲーム内の RTM ガイド。最初の鋼のインゴットから、レールの敷設や信号まで教えてくれます |
| [Distant Horizons](https://modrinth.com/mod/distanthorizons) | 遠景に線路や走っている列車が見えるようになります |
| [Sodium](https://modrinth.com/mod/sodium)、[Iris](https://modrinth.com/mod/iris)、[Lithium](https://modrinth.com/mod/lithium)（Fabric） | 安心して一緒に使えます |

一緒に使えない Mod については、[互換性と既知の問題](compatibility.md)をご覧ください。
