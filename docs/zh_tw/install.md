# 安裝與更新

[回到首頁](../../README.md) ｜ 下一頁：[追加包](packs.md)

## 需要準備的東西

Minecraft 1.20.1，Java 17 以上，以及下面其中一種載入器。

Fabric：

| 模組 | 版本 |
|---|---|
| Fabric Loader | 0.15 以上 |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.92.3+1.20.1 以上 |
| [Architectury API](https://modrinth.com/mod/architectury-api)（Fabric） | 9.2.14 以上 |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | 1.10.17+kotlin.1.9.22 以上 |

Forge 或 NeoForge：

| 模組 | 版本 |
|---|---|
| Forge | 47 以上，或 NeoForge 1.20.1 |
| [Architectury API](https://modrinth.com/mod/architectury-api)（Forge） | 9.2.14 以上 |
| [Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) | 4.10 以上（4.x） |

## 該下載哪一個 jar

[下載頁面](https://github.com/C-TREC/RealTrainMod-Reborn/releases)每一版都有三個檔案，內容相同，差別只在載入器。

| 檔案 | 適用 |
|---|---|
| `rtmr-universal-1201-<版本>.jar` | Fabric、Forge、NeoForge 都可以 |
| `rtmr-fabric-1201-<版本>.jar` | Fabric |
| `rtmr-forge-1201-<版本>.jar` | Forge、NeoForge |

懶得分辨的話，選 `rtmr-universal` 就好，只是檔案稍微大一點。\
三個檔案只能放其中一個，一起放進去會打架。

使用 `rtmr-universal` 時，Forge 的模組清單會多出一個「RealTrainMod: Junction」。它只負責載入 RTMR，看到它不用擔心。

## 安裝步驟

1. 安裝載入器，執行一次遊戲。
2. 把 RTMR 和前置模組放進 `mods` 資料夾。
3. 把追加包放進 `resourcepacks/rtm` 資料夾，沒有這個資料夾就自己建一個。
4. 進入遊戲，打開追加包管理器，把要用的追加包啟用後按「完成」。

第四步很容易漏掉。剛放進去的追加包預設是停用的，詳細請見[追加包](packs.md)。

## 更新

先移除舊的 jar，再放入新的。設定檔、追加包和世界都不需要動。

更新前還是建議備份一下世界，畢竟目前仍是 beta 版。\
在伺服器上玩的話，需要伺服器和玩家一起更新的版本，會寫在[更新說明](https://github.com/C-TREC/RealTrainMod-Reborn/releases)的開頭。

## 可以一起裝的模組

這些都不是必要的，裝了會更方便。

| 模組 | 用途 |
|---|---|
| [Mod Menu](https://modrinth.com/mod/modmenu)（Fabric） | 從模組清單打開 RTM 的設定畫面。Forge 本身就有「設定」按鈕，不需要它 |
| [JEI](https://modrinth.com/mod/jei) 或 [REI](https://modrinth.com/mod/rei) | 查看 RTM 工作台的配方 |
| [Patchouli](https://modrinth.com/mod/patchouli) | 遊戲內的 RTM 指南，從第一個鋼錠教到鋪軌道和號誌 |
| [Distant Horizons](https://modrinth.com/mod/distanthorizons) | 在遠景中看見軌道和行駛中的列車 |
| [Sodium](https://modrinth.com/mod/sodium)、[Iris](https://modrinth.com/mod/iris)、[Lithium](https://modrinth.com/mod/lithium)（Fabric） | 可以放心一起使用 |

不能一起用的模組請見[相容性與已知問題](compatibility.md)。
