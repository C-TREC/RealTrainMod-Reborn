# 授權、致謝與建置

上一頁：[相容性與已知問題](compatibility.md) ｜ [回到首頁](../../README.md)

這一頁比較硬，但如果你打算轉載、放進整合包或修改 RTMR，請務必看完。

## 先講重點

- 自己玩、開伺服器：可以，不需要另外問我們。
- 放進整合包或轉載：可以，請附上原始碼的取得方式（例如這個倉庫的網址和版本），並保留授權檔案與著作權聲明。
- 修改後再發佈：可以，修改的部分同樣要以 LGPL 3.0 公開原始碼，並註明改了什麼、什麼時候改的。
- 追加包：不在這個授權的範圍內，請遵守各作者的規定。本倉庫不包含任何追加包。

以上只是方便閱讀的整理，實際內容以授權檔案為準。

## 各部分的授權

RTMR 是由很多人的程式碼一起組成的，每個部分的授權並不相同。

| 部分 | 權利人 | 授權 |
|---|---|---|
| NGTLib、RTM、MCTE 的原始程式碼與資源 | NGT-5479 | 不適用 LGPL，經 NGT-5479 同意散布（含公開發佈） |
| AppleExtended 的修改 | (c) Applepie and other authors 2026 | GNU LGPL 3.0 與 RTM 原作者例外 |
| KaizPatchX 的修改 | (c) Kaiz_JP and other authors 2021 | GNU LGPL 3.0 與 RTM 原作者例外 |
| fixRTM | (c) anatawa12 and other authors 2020 | GNU LGPL 3.0 與 RTM 原作者例外 |
| RTMR（本專案）的修改 | (c) C-TREC and other authors 2026 | GNU LGPL 3.0 與 RTM 原作者例外 |
| 內附函式庫 OpenJDK Nashorn 15.4 | Oracle and/or its affiliates | GNU GPL v2 與 Classpath Exception |
| 內附函式庫 Sai 0.0.2（Mozilla Rhino 的分支） | anatawa12 與 Rhino 貢獻者 | Mozilla Public License 2.0 |
| 內附函式庫 Apache Groovy 4.0.27 | The Apache Software Foundation | Apache License 2.0 |
| 內附函式庫 MixinExtras 0.3.5（僅 Forge 版） | LlamaLad7 | MIT License |

全文請見 [LICENSE](../../LICENSE)、[LICENSE-GPL-3.0.txt](../../LICENSE-GPL-3.0.txt)、[LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt](../../LICENSE-GPL-2.0-CLASSPATH-EXCEPTION.txt)、[LICENSE-FOR-ORIGINAL-AUTHOR.txt](../../LICENSE-FOR-ORIGINAL-AUTHOR.txt)，第三方函式庫的說明在 [NOTICE.txt](../../NOTICE.txt)。

RTM 原作者例外，指的是 NGT-5479 在保留著作權聲明的前提下，可以不受 LGPL 限制，將這些程式碼用於改進 RTM、NGTLib 與 MCTE。

RTMR 修改過的檔案，在檔案開頭的著作權聲明中都有註明。

## 致謝

- NGT-5479：RealTrainMod、NGTLib、MCTerrainEditor 的作者，並同意本移植版的散布
- Applepie：[AppleExtended](https://github.com/ringo-1234/AppleExtended)，本移植的基礎
- Kaiz_JP：[KaizPatchX](https://github.com/Kai-Z-JP/KaizPatchX)
- anatawa12：[fixRTM](https://github.com/fixrtm/fixRTM) 與 Sai
- 鴿舍團隊：[新時速（Nextrain）](https://dovecot.dev/nextrain/)，編組工具的構想與美術來源

還有所有追加包的作者，以及協助測試的玩家們。\
團隊成員與完整的感謝名單在[官方網站](https://www.rtm-reborn.com/zh-tw/about)。

## 自己建置

一般玩家不需要做這一步，直接下載就好。

需要 JDK 17，請不要用 JDK 21 以上執行 Gradle。第一次需要下載 Minecraft 與相依套件，請耐心等幾分鐘。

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

建置完成後，檔案在這些地方：

| 檔案 | 位置 |
|---|---|
| Fabric 版 | `fabric/build/libs/rtmr-fabric-1201-<版本>.jar` |
| Forge 版 | `forge/build/libs/rtmr-forge-1201-<版本>.jar` |
| 共用版 | `build/libs/rtmr-universal-1201-<版本>.jar` |

## 參與開發

以 IntelliJ IDEA 開啟根目錄的 `build.gradle`，Gradle JVM 與 Project SDK 都設為 JDK 17。\
執行 `./gradlew :fabric:runClient` 或 `:forge:runClient` 可以啟動開發用的遊戲，遊戲資料夾是 `run/`。

| 路徑 | 內容 |
|---|---|
| `common/src/main/java/jp/ngt` | RTM、NGTLib、MCTE 本體。套件名稱維持不變，追加包的腳本才找得到 |
| `common/src/main/java/jp/apple/appleextended` | AppleExtended 的功能 |
| `common/src/main/kotlin` | fixRTM |
| `common/src/main/java/tw/com/c_trec/rtmr` | RTMR 新增的部分 |
| `fabric/`、`forge/` | 各載入器的進入點 |
| `rtm-nashorn/`、`rtm-sai/` | 內附的腳本引擎 |

各套件的版本請見 [`gradle.properties`](../../gradle.properties)。
