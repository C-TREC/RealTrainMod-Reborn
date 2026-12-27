# 附屬模組

上一頁：[常見問題](faq.md) ｜ [回到首頁](../../README.md) ｜ 下一頁：[設定總表](config.md)

RTMR 本身就可以玩，不過想把號誌、自動運轉或造景做得更完整的話，可以看看這些模組。

它們大多是以前 1.7.10、1.12.2 時代大家很熟悉的模組。RTM 要搬到新版本，光有列車和軌道是不夠的，所以我們依照各自的授權，把它們也一起移植了過來。

下面的模組都支援 Minecraft 1.20.1 的 Fabric 與 Forge。在伺服器上使用時，伺服器和玩家都要安裝，請下載和載入器相符的檔案，放進 `mods`。\
移植版的問題請回報到各自的倉庫，不要去詢問原作者。

## 號誌與運轉

以下的模組需要先安裝 RTMR 和 Architectury API。

### ATSAssistMod

在軌道上設置地上子，組成 ATC、TASC、ATO 和各種列車保護裝置，讓列車可以自動加速、自動停進月台。\
也有用條件觸發動作的 IFTTT 方塊。

- 原作：Kaiz_JP
- 授權：GPL-3.0
- 需要：RTMR 0.3.6-beta 以上
- [下載](https://github.com/C-TREC/RTMR-ATSAssistMod/releases) ｜ [說明](https://github.com/C-TREC/RTMR-ATSAssistMod#繁體中文)

要注意的是，它沿用原作的設計，任何玩家都可以更改地上子的設定，IFTTT 方塊裡的 JavaScript 也會在伺服器上執行，請在信任的伺服器上使用。

### SignalControllerMod

號誌控制器。讀取下一座號誌的現示，自動決定這一座要顯示什麼，不用自己接一大堆線。

- 原作：masa300
- 授權：GPL-3.0
- 需要：RTMR 0.3.5-beta 以上
- [下載](https://github.com/C-TREC/RTMR-SignalControllerMod/releases) ｜ [說明](https://github.com/C-TREC/RTMR-SignalControllerMod#繁體中文)

要留意的是，它沿用原作的設計，設定時不會檢查權限，任何玩家都能修改控制器，請在信任的伺服器上使用。

### WebCTC

用瀏覽器打開就能看到路線、列車和號誌的狀態，還能做出自己的操作盤，很有坐在行控中心的感覺。

- 原作：Kaiz_JP、masa0300
- 授權：AGPL-3.0
- 需要：RTMR 0.3.5-beta 以上，Forge 版需要 Forge 47.1 以上
- [下載](https://github.com/C-TREC/RTMR-WebCTC/releases) ｜ [說明](https://github.com/C-TREC/RTMR-WebCTC#繁體中文)

網頁預設使用 8080 連接埠，要讓外面的人連進來的話，請自行確認伺服器的防火牆設定。

## 造景

這些不是 RTMR 專用的，沒有 RTMR 也可以使用，只是蓋鐵路的時候特別好用。

### H10BuildingMaterial

Ha10gen 的建築材料模組，包含 MinatoC.C. 的 addBlocks。\
本移植版依原作的[使用規約](https://sites.google.com/view/h10bm/terms)，以改造品的形式公開，使用前請先看過規約。

- 需要：Fabric Loader 0.15.11 以上與 Fabric API，或 Forge 47
- [下載](https://github.com/C-TREC/H10BuildingMaterial-1.20.1/releases) ｜ [說明](https://github.com/C-TREC/H10BuildingMaterial-1.20.1#繁體中文)

### EkiMod

ChAoSUnItY 的車站裝飾模組，有月台、擋土牆、車站建材、燈具、刺鐵絲網和測距儀。\
它需要搭配同一位作者的 EkiLib，裡面另外有車站名牌、驗票閘門和售票機。

- 原作：ChAoSUnItY
- 授權：MIT
- 需要：EkiLib 1.0.21 以上、Architectury API，Fabric 版另外需要 Fabric API
- [EkiMod 下載](https://github.com/C-TREC/EkiMod-1.20.1/releases) ｜ [EkiMod 說明](https://github.com/C-TREC/EkiMod-1.20.1#繁體中文) ｜ [EkiLib 下載](https://github.com/C-TREC/EkiLib-1.20.1/releases) ｜ [EkiLib 說明](https://github.com/C-TREC/EkiLib-1.20.1#繁體中文)

同樣沿用原作的設計，EkiLib 的車站清單沒有檢查權限，任何玩家都可以新增、修改或刪除車站。

## 舊世界裡已經有這些方塊

從 1.7.10 或 1.12.2 轉換世界時，ATSAssistMod 和 SignalControllerMod 的方塊會先以佔位物保留，裝上對應的模組後就會還原，設定也會一起回來。1.12.2 世界裡的 EkiMod 方塊也可以還原。\
詳細請見[舊世界轉換](world-conversion.md#可以還原的模組)。

## 自己做一個

想製作 RTMR 的附屬模組，請見[附屬模組開發](addon-dev.md)。做好之後也歡迎到 [Discord](https://discord.gg/3qvEsjW64r) 告訴我們。
