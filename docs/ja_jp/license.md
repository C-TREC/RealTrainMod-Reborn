# ライセンス、謝辞、ビルド

前のページ：[互換性と既知の問題](compatibility.md) ｜ [ホームに戻る](../../README.ja.md)

少し堅いページですが、RTMR の転載、Mod パックへの収録、改変を考えている方は、必ず最後まで読んでください。

## まず要点から

- 自分で遊ぶ、サーバーを開く：できます。私たちに確認する必要はありません。
- Mod パックに入れる、転載する：できます。ソースコードの入手方法（このリポジトリの URL とバージョンなど）を添え、ライセンスファイルと著作権表示を残してください。
- 改変して公開する：できます。改変した部分も LGPL 3.0 でソースコードを公開し、何をいつ変えたのかを明記してください。
- 追加パック：このライセンスの対象外です。各作者の規約に従ってください。このリポジトリに追加パックは含まれていません。

これは読みやすくまとめたものです。正式な内容はライセンスファイルをご確認ください。

## 各部分のライセンス

RTMR は多くの人のコードが集まってできていて、部分ごとにライセンスが異なります。

| 部分 | 権利者 | ライセンス |
|---|---|---|
| NGTLib、RTM、MCTE のオリジナルのソースコードとリソース | NGT-5479 | LGPL の対象外。NGT-5479 氏の許可を得て配布（公開配布を含む） |
| AppleExtended による変更 | (c) Applepie and other authors 2026 | GNU LGPL 3.0 と RTM 原作者例外 |
| KaizPatchX による変更 | (c) Kaiz_JP and other authors 2021 | GNU LGPL 3.0 と RTM 原作者例外 |
| fixRTM | (c) anatawa12 and other authors 2020 | GNU LGPL 3.0 と RTM 原作者例外 |
| RTMR（本プロジェクト）による変更 | (c) C-TREC and other authors 2026 | GNU LGPL 3.0 と RTM 原作者例外 |
| 同梱ライブラリ OpenJDK Nashorn 15.4 | Oracle and/or its affiliates | GNU GPL v2 と Classpath Exception |
| 同梱ライブラリ Sai 0.0.2（Mozilla Rhino のフォーク） | anatawa12、Rhino の貢献者 | Mozilla Public License 2.0 |
| 同梱ライブラリ Apache Groovy 4.0.27 | The Apache Software Foundation | Apache License 2.0 |
| 同梱ライブラリ MixinExtras 0.3.5（Forge 版のみ） | LlamaLad7 | MIT License |

全文は [LICENSE](../../LICENSE)、[LICENSE-GPL-3.0.txt](../../LICENSE-GPL-3.0.txt)、[LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt](../../LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt)、[LICENSE-FOR-ORIGINAL-AUTHOR.txt](../../LICENSE-FOR-ORIGINAL-AUTHOR.txt) を、サードパーティのライブラリについては [NOTICE.txt](../../NOTICE.txt) をご覧ください。

RTM 原作者例外とは、NGT-5479 氏が、著作権表示を残すことを条件に、LGPL の制限を受けずにこれらのコードを RTM、NGTLib、MCTE の改善に利用できるというものです。

RTMR が変更したファイルには、ファイル冒頭の著作権表示にその旨を記載しています。

## 謝辞

- NGT-5479 氏：RealTrainMod、NGTLib、MCTerrainEditor の作者。本移植版の配布も許可していただきました
- Applepie 氏：[AppleExtended](https://github.com/ringo-1234/AppleExtended)。本移植のベースです
- Kaiz_JP 氏：[KaizPatchX](https://github.com/Kai-Z-JP/KaizPatchX)
- anatawa12 氏：[fixRTM](https://github.com/fixrtm/fixRTM) と Sai
- 鴿舍（Dovecot Studio）：[新時速（Nextrain）](https://dovecot.dev/nextrain/)。編成ツールの構想とグラフィックのもとになりました

そして、すべての追加パックの作者のみなさん、テストに協力してくださったプレイヤーのみなさんに感謝します。\
チームのメンバーとお世話になった方々の一覧は、[公式サイト](https://www.rtm-reborn.com/jp/about)にあります。

## 自分でビルドする

普通に遊ぶだけなら必要ありません。ダウンロードするだけで大丈夫です。

JDK 17 が必要です。Gradle を JDK 21 以降で実行しないでください。初回は Minecraft と依存ライブラリのダウンロードがあるので、数分ほど気長にお待ちください。

```bash
git clone https://github.com/C-TREC/RealTrainMod-Reborn.git
cd RealTrainMod-Reborn
JAVA_HOME=/path/to/jdk-17 ./gradlew build -x test
```

```bat
:: Windows（cmd）
set JAVA_HOME=C:\Program Files\Java\jdk-17
gradlew.bat build -x test
```

ビルドが終わると、ファイルは次の場所にできます。

| ファイル | 場所 |
|---|---|
| Fabric 版 | `fabric/build/libs/rtmr-fabric-1201-<バージョン>.jar` |
| Forge 版 | `forge/build/libs/rtmr-forge-1201-<バージョン>.jar` |
| 共用版 | `build/libs/rtmr-universal-1201-<バージョン>.jar` |

## 開発に参加する

IntelliJ IDEA でルートの `build.gradle` を開き、Gradle JVM と Project SDK の両方を JDK 17 にします。\
`./gradlew :fabric:runClient` または `:forge:runClient` で開発用のゲームが起動します。ゲームフォルダーは `run/` です。

| パス | 内容 |
|---|---|
| `common/src/main/java/jp/ngt` | RTM、NGTLib、MCTE の本体。追加パックのスクリプトから見つけられるように、パッケージ名は変えていません |
| `common/src/main/java/jp/apple/appleextended` | AppleExtended の機能 |
| `common/src/main/kotlin` | fixRTM |
| `common/src/main/java/tw/com/c_trec/rtmr` | RTMR で追加した部分 |
| `fabric/`、`forge/` | 各ローダーのエントリーポイント |
| `rtm-nashorn/`、`rtm-sai/` | 同梱のスクリプトエンジン |

各ライブラリのバージョンは [`gradle.properties`](../../gradle.properties) をご覧ください。
