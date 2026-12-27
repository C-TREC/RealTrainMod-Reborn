# RealTrainMod:Reborn

繁體中文 ｜ [日本語](README.ja.md) ｜ [English](README.en.md)

2013 年，RealTrainMod（RTM）問世。\
高精度的模型、自由的追加包，加上獨特的駕駛體驗，即使以今日的眼光來看，依然鮮有類似的模組能夠與之相比。

只是時至今日，RTM 仍停留在 1.7.10 和 1.12.2 這兩個曾經輝煌的版本。

Reborn（重生）一詞，代表著我們對這個模組的期許。\
RealTrainMod:Reborn（簡稱 RTMR）把 RTM 帶到了 Minecraft 1.20.1，希望它能夠在高版本重新發光發熱，也希望各位塵封許久的地圖和追加包，能夠再次派上用場。

[下載](https://github.com/C-TREC/RealTrainMod-Reborn/releases) ｜ [官方網站](https://www.rtm-reborn.com/zh-tw/home) ｜ [Discord](https://discord.gg/3qvEsjW64r) ｜ [問題回報](https://github.com/C-TREC/RealTrainMod-Reborn/issues)

## 這是什麼

RTMR 是 RTM 的非官方移植版，以 AppleExtended（1.12.2）為基礎，並整合了 KaizPatchX（1.7.10）與 fixRTM 的功能。散布已取得原作者 NGT-5479 的同意。

我們最在意的是相容性。1.7.10 和 1.12.2 的追加包，連同裡面的腳本，大多不需要修改就能直接使用；舊的 RTM 世界也可以轉換過來繼續蓋。

在這之上，我們做了一些以前沒有的東西：

- 不用重開遊戲就能增減追加包的追加包管理器
- 在一個畫面裡組好整列車的編組工具
- 有動畫的紅綠手旗
- 可以搜尋、可以 3D 預覽的列車選擇介面
- 直接使用 Blockbench 模型與動畫
- 會積雪、會被列車捲起雪霧的軌道
- 由伺服器把追加包傳給玩家

另外也花了很多力氣在優化上，追加包裝得越多，差別越明顯，過程寫在[關於優化](docs/zh_tw/performance.md)。\
每一項的介紹請見[功能介紹](docs/zh_tw/features.md)。

## 開始之前

RTMR 目前仍是 beta 版，我們還在持續修復問題，所以有三件事想請各位先知道。

1. 請先備份。轉換過的舊世界無法變回去，請務必複製一份再開。
2. 伺服器和玩家請盡量使用同一個版本。必須一起更新的時候，更新說明裡會寫。
3. 遇到問題請回報到[這裡](https://github.com/C-TREC/RealTrainMod-Reborn/issues)或 Discord，請不要去詢問 RTM、AppleExtended、KaizPatchX 的作者。

## 安裝

需要 Minecraft 1.20.1 與 Java 17 以上，Fabric、Forge 都支援，NeoForge 1.20.1 也可以使用。

| 載入器 | 前置模組 |
|---|---|
| Fabric | [Fabric API](https://modrinth.com/mod/fabric-api)、[Architectury API](https://modrinth.com/mod/architectury-api)、[Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) |
| Forge／NeoForge | [Architectury API](https://modrinth.com/mod/architectury-api)、[Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) |

把 RTMR 和前置模組放進 `mods`，追加包放進 `resourcepacks/rtm`，再到遊戲內的追加包管理器啟用就可以了。\
不知道該下載哪一個 jar 的話，選 `rtmr-universal` 就對了。

前置模組的版本和更新方法請見[安裝與更新](docs/zh_tw/install.md)。

## 說明文件

想說的東西有點多，全部塞在這一頁會很難找，所以分成了幾個章節。

玩之前可以看看：

1. [安裝與更新](docs/zh_tw/install.md)
2. [追加包](docs/zh_tw/packs.md)
3. [功能介紹](docs/zh_tw/features.md)
4. [關於優化](docs/zh_tw/performance.md)
5. [操作與按鍵](docs/zh_tw/controls.md)
6. [舊世界轉換](docs/zh_tw/world-conversion.md)
7. [常見問題](docs/zh_tw/faq.md)
8. [附屬模組](docs/zh_tw/addons.md)

平常用不到，需要的時候再翻：

9. [設定總表](docs/zh_tw/config.md)
10. [指令與權限](docs/zh_tw/commands.md)
11. [伺服器架設](docs/zh_tw/server.md)
12. [追加包製作](docs/zh_tw/pack-making.md)
13. [附屬模組開發](docs/zh_tw/addon-dev.md)
14. [相容性與已知問題](docs/zh_tw/compatibility.md)
15. [授權、致謝與建置](docs/zh_tw/license.md)

## 授權

RTMR 的修改部分以 GNU LGPL 3.0（附 RTM 原作者例外）公開。RTM 本體的程式與資源屬於 NGT-5479，經同意後散布。\
要轉載、放進整合包或修改之前，請先看過[授權說明](docs/zh_tw/license.md)。

## 最後

感謝 NGT-5479 創造了 RTM，也感謝 Applepie、Kaiz_JP、anatawa12 讓它延續到今天，還有所有追加包作者，以及一路上支持與協助測試的夥伴們。\
沒有各位，就沒有重生的這一天。

祝各位遊玩愉快！
