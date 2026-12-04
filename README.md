# RealTrainMod:Reborn (RTMR)

[繁體中文](#繁體中文) ｜ [日本語](#日本語) ｜ [English](#english)

> 本專案的移植程式碼、測試與文件，大部分是借助 AI 撰寫的（Anthropic Claude Opus 5.5，模型 ID `claude-opus-5-5`，透過 Claude Code 使用）。開發方向、審查與遊戲內測試由 C-TREC 負責。
>
> 本プロジェクトの移植コード・テスト・ドキュメントの多くは AI の支援を受けて書かれています（Anthropic Claude Opus 5.5、モデル ID `claude-opus-5-5`、Claude Code 経由）。方針の決定、レビュー、ゲーム内での確認は C-TREC が行っています。
>
> Much of the porting code, tests and documentation in this project was written with AI assistance (Anthropic Claude Opus 5.5, model ID `claude-opus-5-5`, used through Claude Code). Direction, review and in-game testing are done by C-TREC.

---

## 繁體中文

### 簡介

RealTrainMod:Reborn（RTMR）是將 NGT-5479 的 RealTrainMod（RTM）移植到 Minecraft 1.20.1 的非官方版本。本模組以 AppleExtended（RTM 1.12.2，內含 fixRTM）為基礎，並納入 KaizPatchX（RTM 1.7.10）的功能，目標是讓 1.7.10 與 1.12.2 的 RTM 追加包（車輛、軌道、號誌、裝飾與腳本）不需修改即可在 1.20.1 上使用。

支援 Fabric 與 Forge 47，NeoForge 1.20.1 也可以載入 Forge 版。目前仍是 beta 版，用於正式伺服器前請先備份；舊世界請先複製一份再進行轉換。

本模組並非 NGT-5479 或 AppleExtended、KaizPatchX 作者發佈的官方版本。使用上的問題請回報到本倉庫，請勿向原作者詢問。

### 功能

追加包方面，1.7.10（KaizPatchX 格式）與 1.12.2（RTM 2.4.x 格式）的追加包都能直接載入，其中的 JavaScript 腳本會自動對應舊的類別名稱與 SRG／MCP 成員名稱。部分 1.7.10 追加包的腳本會判斷執行環境是否為 KaizPatchX；這類追加包可以在設定畫面中個別指定是否以 KaizPatchX 的方式執行，預設只有 E259 是如此。追加包預設放在 `resourcepacks/rtm/`，可在遊戲內的追加包管理畫面啟用、調整順序與重新載入。

開啟 1.7.10 或 1.12.2 的 RTM 世界時，本模組會自動轉換其中的方塊、物品與實體。UpToDate 的方塊與物品會換成對應的原版內容；其他模組的方塊、物品與實體則保留為帶有原始資料的佔位物，不會刪除，之後可以透過對照設定或同名還原功能（`Legacy/autoRestoreSameName`，預設關閉）還原。Chisels & Bits 的雕刻方塊與 SuperRailBuilderX 的路基紀錄也會一併轉換。

列車可以站在上面行走，行駛中地板與視角會隨坡度和超高傾斜，站著或坐著的玩家模型也會跟著傾斜。多人遊戲與專用伺服器皆可使用。

繪製部分以模擬層重現舊版 OpenGL 的畫法，並加入數項不影響畫面的效能改善，例如將相鄰方塊實體合併繪製、降低遠處道岔的腳本執行頻率等，各項都可在設定畫面中關閉。

其他：
- `RTMCore.VERSION` 維持與 1.12.2 相同的值；腳本若需要判斷是否在 RTMR 上執行，可以讀取 `tw.com.c_trec.rtmr.RTMR.VERSION`。
- 同時移植了 MCTerrainEditor（MCTE）。
- 可搭配 Mod Menu（設定畫面）、JEI／REI（配方）、Patchouli（遊戲內說明書）使用，並與 Sodium、Iris（光影）相容。

### 追加包製作

給追加包作者的說明文件：

- [Blockbench 模型（.bbmodel）](docs/BBModel.md#繁體中文)：不經轉換直接使用 Blockbench 模型，以及在腳本中以群組的旋轉中心轉動部件的方法。

### 安裝

Fabric 版請將下列模組放入 `mods` 資料夾，需要 Fabric Loader 0.15 以上與 Java 17 以上。

| 模組 | 版本 |
|---|---|
| `rtmr-fabric-1201-<版本>.jar` | 本模組 |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.92.3+1.20.1 以上 |
| [Architectury API](https://modrinth.com/mod/architectury-api)（Fabric） | 9.2.14 以上 |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | 1.10.17+kotlin.1.9.22 以上 |

Forge 版同樣放入 `mods` 資料夾。

| 模組 | 版本 |
|---|---|
| `rtmr-forge-1201-<版本>.jar` | 本模組 |
| Forge | 47（1.20.1）以上，或 NeoForge 1.20.1 |
| [Architectury API](https://modrinth.com/mod/architectury-api)（Forge） | 9.2.14 以上 |
| [Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) | 4.10 以上（4.x） |

追加包請放在 `resourcepacks/rtm/`。若想沿用 1.12 的方式放在 `mods` 資料夾，請將 `config/rtm.cfg` 的 `packLoadMode` 改為 `mods`。

下列模組並非必要，安裝後可以使用對應的功能。版本欄是開發時實際搭配測試的版本。

| 模組 | 用途 | 測試版本 |
|---|---|---|
| [Mod Menu](https://modrinth.com/mod/modmenu)（Fabric） | 從模組清單開啟 RTM 設定畫面。Forge 版不需要，模組清單本身就有「設定」按鈕 | 7.2.2 |
| [JEI](https://modrinth.com/mod/jei) 或 [REI](https://modrinth.com/mod/rei) | 查看 RTM 工作台的配方 | JEI 15.20.0.106、REI 12.1.785 |
| [Patchouli](https://modrinth.com/mod/patchouli) | 遊戲內的 RTM 說明書 | 1.20.1-84.1 |
| [Sodium](https://modrinth.com/mod/sodium)、[Iris](https://modrinth.com/mod/iris)、[Lithium](https://modrinth.com/mod/lithium)（Fabric） | 可以一起使用。使用 Iris 光影包時，部分繪製優化會自動停用 | Sodium 0.5.13 |

### 注意事項

- 伺服器與用戶端請使用相同版本。0.1.x 無法與 0.2.x 以後的版本連線。
- 世界轉換無法復原，轉換後的世界不能再以 1.7.10 或 1.12.2 開啟。請務必先複製世界。
- RTM 的設定畫面可從 Mod Menu 或 Forge 模組清單的「設定」開啟，每個選項都附有說明。繪製相關的優化、腳本模式 `scriptingMode`（預設 `use-rtm-normal`）與 KaizPatchX 相容名單都在這裡設定。繪製優化也可以用 JVM 參數關閉，例如 `-Drtm.perf.batch=false`，參數名稱請見 [PORTING.md](PORTING.md)。
- 本模組直接使用 OpenGL 繪製，因此不支援將 OpenGL 替換為其他繪圖 API 的模組（例如 VulkanMod）。
- macOS 可以執行，但測試仍不充分。OpenGL 4.1 沒有 multi draw indirect，因此改用另一種合併方式，把多個網格合在一次呼叫裡繪製（設定 `instancedBatchFallback`，預設開啟）。在 Apple M5 上的大型機廠，幀率約為不合併時的 1.5 倍，畫面相同。之前版本的設定檔若存有 `false`，需要在設定畫面中手動打開。
- 各版本的變更請見 [`docs/RELEASE_*.md`](docs)，移植的細節與設計決策請見 [PORTING.md](PORTING.md)，新增類別的說明請見 [docs/RTMR_新增類別說明.md](docs/RTMR_新增類別說明.md)。

### 授權

本專案由多位權利人的程式碼組成，散布前請先閱讀本節。

| 部分 | 權利人 | 授權 |
|---|---|---|
| NGTLib、RTM、MCTE 的原始程式碼與資源 | NGT-5479 | 不適用 LGPL，經 NGT-5479 同意散布（含公開發佈） |
| AppleExtended 的修改 | (c) Applepie and other authors 2026 | GNU LGPL 3.0 與 RTM 原作者例外 |
| KaizPatchX 的修改 | (c) Kaiz_JP and other authors 2021 | GNU LGPL 3.0 與 RTM 原作者例外 |
| fixRTM | (c) anatawa12 and other authors 2020 | GNU LGPL 3.0 與 RTM 原作者例外 |
| RTMR（本專案）的修改 | (c) C-TREC and other authors 2026 | GNU LGPL 3.0 與 RTM 原作者例外 |
| 內附函式庫 OpenJDK Nashorn 15.4 | Oracle and/or its affiliates | GNU GPL v2 與 Classpath Exception |
| 內附函式庫 Sai 0.0.2（Mozilla Rhino 的分支） | anatawa12 與 Rhino 貢獻者 | Mozilla Public License 2.0 |

授權全文請見 [LICENSE](LICENSE)、[LICENSE-GPL-3.0.txt](LICENSE-GPL-3.0.txt)、[LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt](LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt)、[LICENSE-FOR-ORIGINAL-AUTHOR.txt](LICENSE-FOR-ORIGINAL-AUTHOR.txt)，第三方函式庫的說明請見 [NOTICE.txt](NOTICE.txt)。RTMR 修改過的檔案，在檔案開頭的著作權聲明中都有註明。

RTM 原作者例外是指：RTM 的原作者 NGT-5479 在保留著作權聲明的前提下，可以不受 LGPL 限制，將這些程式碼用於改進 RTM、NGTLib 與 MCTE。

散布本模組的 jar 或整合包時，請一併提供對應版本的原始碼，或註明取得方式（例如本倉庫網址與版本標籤），並保留上述授權檔案與著作權聲明。修改後再散布時，修改部分同樣須以 LGPL 3.0 提供原始碼，並註明修改內容與日期。

追加包不在上述授權範圍內，著作權屬於各追加包的作者，請遵守各自的規定。本倉庫不包含任何追加包。借助 AI 撰寫的部分，與其他部分適用相同的授權。

### 致謝

感謝 NGT-5479（RealTrainMod、NGTLib、MCTerrainEditor 的作者，並同意本移植版的散布）、Applepie（[AppleExtended](https://github.com/ringo-1234/AppleExtended)，本移植的基礎）、Kaiz_JP（[KaizPatchX](https://github.com/Kai-Z-JP/KaizPatchX)）、anatawa12（[fixRTM](https://github.com/fixrtm/fixRTM) 與 Sai），以及所有追加包作者與協助測試的玩家。

### 建置

需要 JDK 17。請勿以 JDK 21 以上執行 Gradle。Gradle 8.8 會由 `gradlew` 自動下載。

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

建置結果位於 `fabric/build/libs/rtmr-fabric-1201-<版本>.jar` 與 `forge/build/libs/rtmr-forge-1201-<版本>.jar`，`*-sources.jar` 為原始碼。第一次建置需要下載 Minecraft 與相依套件，約需數分鐘。

### 開發

| 項目 | 版本 |
|---|---|
| Minecraft | 1.20.1 |
| Architectury Loom／plugin | 1.6.422／3.4.162（更新的 Loom 需要更新的 Gradle 與 Java） |
| Architectury API | 9.2.14 |
| Fabric Loader／Fabric API | 0.15.11／0.92.3+1.20.1 |
| Forge | 47.3.0 |
| Kotlin | 1.9.22（fabric-language-kotlin 1.10.17、Kotlin for Forge 4.11.0） |

版本設定在 [`gradle.properties`](gradle.properties)，對應表使用 Mojang 官方對應。

以 IntelliJ IDEA 開發時，請以 Gradle 專案開啟根目錄的 `build.gradle`，並將 Gradle JVM 與 Project SDK 都設為 JDK 17。執行 `./gradlew :fabric:runClient`（或 `:forge:runClient`）可以啟動開發用客戶端，遊戲資料夾為 `run/`（不在版本控制內），追加包放在 `run/resourcepacks/rtm/`。

開發用的自動測試與效能量測程式放在另一個非公開的儲存庫，並非必要。沒有它也能正常建置，`runClient`／`runServer` 會以一般方式啟動，但結束遊戲後需要手動停止 Gradle 執行中的程序。

編譯附屬模組時，可以指定本模組的 jar：`./gradlew build -PrtmJar=<路徑>/rtmr-fabric-1201-<版本>.jar`。

| 路徑 | 內容 |
|---|---|
| `common/src/main/java/jp/ngt/{rtm,ngtlib,mcte}` | RTM、NGTLib、MCTE 本體（保留原本的套件名稱，追加包的腳本才能找到這些類別） |
| `common/src/main/java/jp/apple/appleextended` | AppleExtended 的追加功能 |
| `common/src/main/kotlin` | fixRTM |
| `common/src/main/java/tw/com/c_trec/rtmr` | RTMR 新增的類別（相容層、繪製模擬層、世界轉換、mixin 等） |
| `fabric/`、`forge/` | 各載入器的進入點與實作 |
| `rtm-nashorn`、`rtm-sai` | 內附的腳本引擎（更改套件名稱後的 Nashorn 15.4，以及 Sai） |
| `tools/` | 建置、打包與資源產生用的腳本 |

---

## 日本語

### 概要

RealTrainMod:Reborn（RTMR）は、NGT-5479 氏の RealTrainMod（RTM）を Minecraft 1.20.1 に移植した非公式版です。AppleExtended（RTM 1.12.2、fixRTM を含む）をベースに KaizPatchX（RTM 1.7.10）の機能を取り込み、1.7.10 と 1.12.2 の RTM アドオンパック（車両、レール、信号、装飾、スクリプト）を改変せずに 1.20.1 で使えるようにすることを目指しています。

Fabric と Forge 47 に対応しており、NeoForge 1.20.1 でも Forge 版を読み込めます。現在はベータ版のため、本番サーバーで使用する前にはバックアップを取ってください。古いワールドは、必ずコピーしてから変換してください。

本 MOD は NGT-5479 氏や AppleExtended、KaizPatchX の作者による公式版ではありません。不具合は本リポジトリへ報告し、原作者への問い合わせはお控えください。

### 機能

1.7.10（KaizPatchX 形式）と 1.12.2（RTM 2.4.x 形式）のアドオンパックをそのまま読み込めます。パック内の JavaScript スクリプトは、旧クラス名や SRG／MCP のメンバー名が自動的に対応付けられます。1.7.10 のパックの中には、KaizPatchX 上で動いているかを判定するスクリプトを持つものがあります。こうしたパックは、設定画面でパックごとに KaizPatchX 向けの処理を使うかどうかを選べます（既定では E259 のみ）。アドオンパックは既定で `resourcepacks/rtm/` に置き、ゲーム内のパック管理画面で有効化、並べ替え、再読み込みができます。

1.7.10 や 1.12.2 の RTM ワールドを開くと、ブロック、アイテム、エンティティを自動で変換します。UpToDate のブロックとアイテムは対応するバニラのものに置き換えます。それ以外の MOD のブロック、アイテム、エンティティは削除せず、元のデータを持つプレースホルダーとして残します。これらは対応設定や同名復元（`Legacy/autoRestoreSameName`、既定ではオフ）によって後から元に戻せます。Chisels & Bits の彫刻ブロックと SuperRailBuilderX の路盤記録も変換されます。

走行中の列車の上を歩くことができ、床と視点は勾配やカントに合わせて傾きます。立っているプレイヤーや座っているプレイヤーのモデルも同様に傾きます。マルチプレイと専用サーバーにも対応しています。

描画は旧 OpenGL の描画方法をエミュレーションで再現しており、隣接するブロックエンティティの描画の結合や、遠くの分岐器のスクリプト実行頻度の抑制など、画面を変えない性能改善を加えています。いずれも設定画面でオフにできます。

その他：
- `RTMCore.VERSION` は 1.12.2 と同じ値のままです。RTMR 上かどうかを判別したいスクリプトは `tw.com.c_trec.rtmr.RTMR.VERSION` を参照できます。
- MCTerrainEditor（MCTE）も移植しています。
- Mod Menu（設定画面）、JEI／REI（レシピ）、Patchouli（ゲーム内ガイド）と連携でき、Sodium と Iris（シェーダー）にも対応しています。

### アドオン制作

アドオン制作者向けのドキュメント：

- [Blockbench モデル（.bbmodel）](docs/BBModel.md#日本語)：Blockbench のモデルを変換せずに使う方法と、スクリプトでグループの回転の中心を軸に部品を回転させる方法。

### 導入

Fabric 版は、`rtmr-fabric-1201-<バージョン>.jar`、Fabric API 0.92.3+1.20.1 以降、Architectury API（Fabric）9.2.14 以降、Fabric Language Kotlin 1.10.17+kotlin.1.9.22 以降を `mods` フォルダーに入れてください。Fabric Loader 0.15 以降と Java 17 以降が必要です。

Forge 版は、`rtmr-forge-1201-<バージョン>.jar`、Architectury API（Forge）9.2.14 以降、Kotlin for Forge 4.10 以降（4.x）を `mods` フォルダーに入れてください。Forge 47（1.20.1）以降、または NeoForge 1.20.1 で動作します。

アドオンパックは `resourcepacks/rtm/` に置いてください。1.12 と同じく `mods` フォルダーに置く場合は、`config/rtm.cfg` の `packLoadMode` を `mods` に変更してください。

次の MOD は必須ではありませんが、入れると対応する機能が使えます。バージョン欄は開発時に組み合わせて確認したものです。

| MOD | 用途 | 確認したバージョン |
|---|---|---|
| [Mod Menu](https://modrinth.com/mod/modmenu)（Fabric） | MOD 一覧から RTM の設定画面を開けます。Forge は MOD 一覧に「設定」ボタンがあるため不要です | 7.2.2 |
| [JEI](https://modrinth.com/mod/jei) または [REI](https://modrinth.com/mod/rei) | RTM の作業台のレシピを確認できます | JEI 15.20.0.106、REI 12.1.785 |
| [Patchouli](https://modrinth.com/mod/patchouli) | ゲーム内の RTM ガイドブック | 1.20.1-84.1 |
| [Sodium](https://modrinth.com/mod/sodium)、[Iris](https://modrinth.com/mod/iris)、[Lithium](https://modrinth.com/mod/lithium)（Fabric） | 併用できます。Iris のシェーダーパック使用時は、一部の描画最適化が自動的に無効になります | Sodium 0.5.13 |

### 注意事項

- サーバーとクライアントは同じバージョンを使用してください。0.1.x と 0.2.x 以降は接続できません。
- ワールドの変換は元に戻せず、変換後のワールドは 1.7.10 や 1.12.2 では開けません。必ずコピーを取ってから変換してください。
- RTM の設定画面は、Mod Menu または Forge の MOD 一覧の「設定」から開けます。各項目には説明が付いています。描画の最適化、スクリプトモード `scriptingMode`（既定は `use-rtm-normal`）、KaizPatchX 互換リストはここで設定します。描画の最適化は `-Drtm.perf.batch=false` のような JVM 引数でも無効にできます。
- OpenGL を直接使って描画しているため、OpenGL を別の描画 API に置き換える MOD（VulkanMod など）には対応していません。
- macOS でも動作しますが、まだ十分に検証されていません。OpenGL 4.1 には multi draw indirect が無いため、複数のメッシュを 1 回の呼び出しにまとめる別の方式で結合します（設定 `instancedBatchFallback`、既定でオン）。Apple M5 の大きな車両基地では、結合しない場合の約 1.5 倍のフレームレートになり、見た目は変わりません。以前のバージョンの設定ファイルに `false` が保存されている場合は、設定画面からオンにしてください。
- 各バージョンの変更点は [`docs/RELEASE_*.md`](docs)、移植の詳細は [PORTING.md](PORTING.md) にあります（いずれも中国語）。

### ライセンス

| 部分 | 権利者 | ライセンス |
|---|---|---|
| NGTLib、RTM、MCTE のオリジナルのソースコードとリソース | NGT-5479 | LGPL の対象外。NGT-5479 氏の許可を得て配布（公開配布を含む） |
| AppleExtended による変更 | (c) Applepie and other authors 2026 | GNU LGPL 3.0 と RTM 原作者例外 |
| KaizPatchX による変更 | (c) Kaiz_JP and other authors 2021 | GNU LGPL 3.0 と RTM 原作者例外 |
| fixRTM | (c) anatawa12 and other authors 2020 | GNU LGPL 3.0 と RTM 原作者例外 |
| RTMR（本プロジェクト）による変更 | (c) C-TREC and other authors 2026 | GNU LGPL 3.0 と RTM 原作者例外 |
| 同梱ライブラリ OpenJDK Nashorn 15.4 | Oracle and/or its affiliates | GNU GPL v2 と Classpath Exception |
| 同梱ライブラリ Sai 0.0.2（Mozilla Rhino のフォーク） | anatawa12、Rhino の貢献者 | Mozilla Public License 2.0 |

ライセンスの全文は [LICENSE](LICENSE)、[LICENSE-GPL-3.0.txt](LICENSE-GPL-3.0.txt)、[LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt](LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt)、[LICENSE-FOR-ORIGINAL-AUTHOR.txt](LICENSE-FOR-ORIGINAL-AUTHOR.txt)、サードパーティのライブラリについては [NOTICE.txt](NOTICE.txt) をご覧ください。RTMR が変更したファイルには、冒頭の著作権表示にその旨を記載しています。

RTM 原作者例外とは、RTM の原作者である NGT-5479 氏が、著作権表示を残すことを条件に、LGPL にかかわらずこれらのコードを RTM、NGTLib、MCTE の改善に利用できるというものです。

jar やモッドパックを配布する場合は、対応するバージョンのソースコードを添付するか入手方法（本リポジトリの URL とバージョンタグなど）を示し、上記のライセンスファイルと著作権表示を残してください。改変して配布する場合は、改変部分のソースコードも LGPL 3.0 で提供し、変更内容と日付を明記してください。

アドオンパックは上記ライセンスの対象外です。各パックの著作権はそれぞれの作者にありますので、各パックの規約に従ってください。本リポジトリにアドオンパックは含まれていません。AI の支援を受けて書かれた部分にも、他の部分と同じライセンスが適用されます。

### 謝辞

NGT-5479 氏（RealTrainMod、NGTLib、MCTerrainEditor の作者。本移植版の配布を許可していただきました）、Applepie 氏（[AppleExtended](https://github.com/ringo-1234/AppleExtended)）、Kaiz_JP 氏（[KaizPatchX](https://github.com/Kai-Z-JP/KaizPatchX)）、anatawa12 氏（[fixRTM](https://github.com/fixrtm/fixRTM)、Sai）、そしてアドオンパックの作者の皆様とテストに協力してくださった皆様に感謝いたします。

### ビルドと開発

JDK 17 が必要です。Gradle を JDK 21 以降で実行しないでください。

```bash
git clone https://github.com/C-TREC/RealTrainMod-Reborn.git
cd RealTrainMod-Reborn
JAVA_HOME=/path/to/jdk-17 ./gradlew build -x test
```

成果物は `fabric/build/libs/rtmr-fabric-1201-<バージョン>.jar` と `forge/build/libs/rtmr-forge-1201-<バージョン>.jar` に出力されます。開発用クライアントは `./gradlew :fabric:runClient` で起動でき、ゲームフォルダーは `run/`、アドオンパックは `run/resourcepacks/rtm/` に置きます。

開発用の自動テストと性能計測のコードは別の非公開リポジトリにあり、必須ではありません。なくてもビルドでき、`runClient`／`runServer` は通常どおり起動しますが、ゲーム終了後に Gradle のプロセスを手動で止める必要があります。各バージョンとフォルダー構成の一覧は中国語の節の表を参照してください。

---

## English

### About

RealTrainMod:Reborn (RTMR) is an unofficial port of NGT-5479's RealTrainMod (RTM) to Minecraft 1.20.1. It is based on AppleExtended (RTM 1.12.2, which includes fixRTM) and brings in features from KaizPatchX (RTM 1.7.10). The aim is for RTM add-on packs made for 1.7.10 and 1.12.2 (vehicles, rails, signals, decorations and scripts) to work on 1.20.1 without changes.

It runs on Fabric and Forge 47, and NeoForge 1.20.1 can load the Forge build. RTMR is still in beta, so please make a backup before using it on a live server, and always copy an old world before converting it.

This is not an official release by NGT-5479 or by the authors of AppleExtended or KaizPatchX. Please report problems to this repository rather than to the original authors.

### Features

Add-on packs in the 1.7.10 (KaizPatchX) and 1.12.2 (RTM 2.4.x) formats load as they are, and their JavaScript scripts have old class names and SRG / MCP member names mapped automatically. Some 1.7.10 packs contain scripts that check whether they are running on KaizPatchX; for those, the config screen lets you choose per pack whether to take the KaizPatchX code path (by default only E259 does). Packs live in `resourcepacks/rtm/` by default and can be enabled, reordered and reloaded from the in-game pack manager.

When a 1.7.10 or 1.12.2 RTM world is opened, its blocks, items and entities are converted automatically. UpToDate blocks and items are replaced with their vanilla equivalents. Content from any other mod is not deleted; it is kept as placeholders that hold the original data, which can be restored later through restore mappings or the same-name restore option (`Legacy/autoRestoreSameName`, off by default). Chisels & Bits blocks and SuperRailBuilderX roadbed records are converted as well.

You can walk on moving trains, with the floor and the view following slopes and cant; standing and seated player models tilt with the train too. Multiplayer and dedicated servers are supported.

Rendering reproduces the old OpenGL drawing through an emulation layer, with a number of optimisations that leave the picture unchanged, such as drawing neighbouring block entities together and running the scripts of distant turnouts less often. Each of them can be turned off on the config screen.

Also:
- `RTMCore.VERSION` keeps its 1.12.2 value. Scripts that need to know they are running on RTMR can read `tw.com.c_trec.rtmr.RTMR.VERSION`.
- MCTerrainEditor (MCTE) is ported as well.
- Works with Mod Menu (config screen), JEI / REI (recipes) and Patchouli (in-game guide), and is compatible with Sodium and Iris (shaders).

### For pack authors

Documentation for add-on pack authors:

- [Blockbench models (.bbmodel)](docs/BBModel.md#english): using Blockbench models without conversion, and rotating parts about group pivots in scripts.

### Installation

For Fabric, put `rtmr-fabric-1201-<version>.jar`, Fabric API 0.92.3+1.20.1 or later, Architectury API (Fabric) 9.2.14 or later and Fabric Language Kotlin 1.10.17+kotlin.1.9.22 or later into the `mods` folder. Fabric Loader 0.15 or later and Java 17 or later are required.

For Forge, put `rtmr-forge-1201-<version>.jar`, Architectury API (Forge) 9.2.14 or later and Kotlin for Forge 4.10 or later (4.x) into the `mods` folder. Forge 47 (1.20.1) or later, or NeoForge 1.20.1, is required.

Add-on packs go into `resourcepacks/rtm/`. To keep them in the `mods` folder as in 1.12, set `packLoadMode` to `mods` in `config/rtm.cfg`.

The following mods are optional and enable the features listed. The versions are the ones RTMR was tested with during development.

| Mod | What for | Tested with |
|---|---|---|
| [Mod Menu](https://modrinth.com/mod/modmenu) (Fabric) | Opens the RTM config screen from the mod list. Not needed on Forge, whose mod list already has a "Config" button | 7.2.2 |
| [JEI](https://modrinth.com/mod/jei) or [REI](https://modrinth.com/mod/rei) | Shows the recipes of the RTM workbenches | JEI 15.20.0.106, REI 12.1.785 |
| [Patchouli](https://modrinth.com/mod/patchouli) | The in-game RTM guide book | 1.20.1-84.1 |
| [Sodium](https://modrinth.com/mod/sodium), [Iris](https://modrinth.com/mod/iris), [Lithium](https://modrinth.com/mod/lithium) (Fabric) | Can be used together with RTMR. With an Iris shader pack, some rendering optimisations turn themselves off | Sodium 0.5.13 |

### Notes

- Use the same version on the server and the clients. 0.1.x cannot connect to 0.2.x or later.
- World conversion cannot be undone, and a converted world can no longer be opened with 1.7.10 or 1.12.2. Always make a copy first.
- The RTM config screen opens from Mod Menu or the "Config" button in the Forge mod list, and every option has a description. The rendering optimisations, the script mode `scriptingMode` (default `use-rtm-normal`) and the KaizPatchX compatibility list are set there. The rendering optimisations can also be turned off with JVM options such as `-Drtm.perf.batch=false`.
- RTMR draws with OpenGL directly, so mods that replace OpenGL with another graphics API (such as VulkanMod) are not supported.
- RTMR runs on macOS, but it has not been tested much there. OpenGL 4.1 has no multi draw indirect, so RTMR batches draws another way there, drawing several meshes in one call (option `instancedBatchFallback`, on by default). At a large rail yard on an Apple M5 this gives about 1.5 times the frame rate of unbatched drawing, with the same picture. If a config file from an earlier version has it set to `false`, turn it on in the config screen.
- Changes in each version are in [`docs/RELEASE_*.md`](docs), and porting details are in [PORTING.md](PORTING.md) (both in Chinese).

### License

| Part | Rights holder | License |
|---|---|---|
| Original NGTLib, RTM and MCTE source code and resources | NGT-5479 | Not covered by the LGPL; distributed with NGT-5479's permission, including public release |
| Changes by AppleExtended | (c) Applepie and other authors 2026 | GNU LGPL 3.0 with the Original RTM Author Exception |
| Changes by KaizPatchX | (c) Kaiz_JP and other authors 2021 | GNU LGPL 3.0 with the Original RTM Author Exception |
| fixRTM | (c) anatawa12 and other authors 2020 | GNU LGPL 3.0 with the Original RTM Author Exception |
| Changes by RTMR (this project) | (c) C-TREC and other authors 2026 | GNU LGPL 3.0 with the Original RTM Author Exception |
| Bundled OpenJDK Nashorn 15.4 | Oracle and/or its affiliates | GNU GPL v2 with the Classpath Exception |
| Bundled Sai 0.0.2 (a fork of Mozilla Rhino) | anatawa12 and the Rhino contributors | Mozilla Public License 2.0 |

The full texts are in [LICENSE](LICENSE), [LICENSE-GPL-3.0.txt](LICENSE-GPL-3.0.txt), [LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt](LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt) and [LICENSE-FOR-ORIGINAL-AUTHOR.txt](LICENSE-FOR-ORIGINAL-AUTHOR.txt); third-party libraries are described in [NOTICE.txt](NOTICE.txt). Files changed by RTMR say so in the copyright notice at the top of the file.

Under the Original RTM Author Exception, NGT-5479, the original author of RTM, may use this code to improve RTM, NGTLib and MCTE regardless of the LGPL, as long as the copyright notices are kept.

If you distribute the jars or a modpack containing them, include the source code of the same version or say where to get it (for example this repository's URL and the version tag), and keep the license files and copyright notices. If you distribute a modified version, provide the source of your changes under the LGPL 3.0 as well, with a note of what was changed and when.

Add-on packs are not covered by these licenses. Each pack belongs to its authors, and their own terms apply. This repository contains no add-on packs. Parts written with AI assistance are under the same licenses as the rest.

### Credits

Thanks to NGT-5479 (author of RealTrainMod, NGTLib and MCTerrainEditor, who permitted this port), Applepie ([AppleExtended](https://github.com/ringo-1234/AppleExtended)), Kaiz_JP ([KaizPatchX](https://github.com/Kai-Z-JP/KaizPatchX)), anatawa12 ([fixRTM](https://github.com/fixrtm/fixRTM) and Sai), and all the add-on pack authors and players who helped with testing.

### Building and development

JDK 17 is required. Do not run Gradle with JDK 21 or later.

```bash
git clone https://github.com/C-TREC/RealTrainMod-Reborn.git
cd RealTrainMod-Reborn
JAVA_HOME=/path/to/jdk-17 ./gradlew build -x test
```

The jars are written to `fabric/build/libs/rtmr-fabric-1201-<version>.jar` and `forge/build/libs/rtmr-forge-1201-<version>.jar`. `./gradlew :fabric:runClient` starts a development client; the game folder is `run/` and add-on packs go into `run/resourcepacks/rtm/`.

The automated tests and performance tools used during development are kept in a separate private repository and are not needed. Without them the build works and `runClient` / `runServer` start normally, but the Gradle process has to be stopped by hand after the game closes. The version table and folder layout are in the Chinese section.
