# 舊世界轉換

上一頁：[操作與按鍵](controls.md) ｜ [回到首頁](../../README.md) ｜ 下一頁：[常見問題](faq.md)

那張或許已經塵封許久的地圖，現在可以在 1.20.1 重新打開了。\
1.7.10 和 1.12.2 的 RTM 世界，軌道、號誌、裝飾和列車都會自動轉換。

## 先備份

這句話我們會一直重複：**請務必先複製一份世界。**

轉換過的區塊無法變回舊格式，之後也不能再用 1.7.10 或 1.12.2 開啟。\
單人遊戲在轉換前會詢問要不要備份，專用伺服器則不會，請自己先複製好。

## 步驟

1. 複製整個世界資料夾。
2. 把複製的那一份放進 `saves`，伺服器則是放在伺服器的資料夾。
3. 裝好舊世界用到的追加包。
4. 想保留其他模組的方塊的話，先裝好對應的 1.20.1 模組（見下方）。
5. 打開世界。

轉換是在區塊載入的時候進行的，走到哪裡轉換到哪裡，所以第一次經過的地方會比較慢。

## 會變成什麼樣子

| 原本的內容 | 轉換後 |
|---|---|
| RTM 的軌道、號誌、裝飾、列車 | 直接轉換 |
| 原版方塊 | 對應的 1.20.1 方塊 |
| UpToDate 的方塊與物品 | 對應的原版方塊與物品 |
| 其他模組的方塊、物品、實體 | 先以佔位物保留，資料不會刪除 |

使用過 JustEnoughIDs 的 1.12.2 世界也可以轉換。

佔位物看起來會不太一樣，但原本的資料都還在。之後裝上對應的模組，就有機會還原回來。

## 可以還原的模組

裝上對應的 1.20.1 版本後，這些模組的方塊會自動還原：

- Chisels & Bits
- Chisel，請安裝 [Chisel Modern](https://www.curseforge.com/minecraft/mc-mods/chisel-modern)。Chisel Reborn 的方塊名稱不同，無法對應
- ForgeMultipart、ProjectRed
- ChickenChunks
- Eki Mod（1.12.2）
- SignalControllerMod
- ATSAssistMod

其他模組的方塊不用自己從頭寫對照表。開啟轉換過的世界後，RTMR 會把還沒有對應的方塊全部列進 `config/rtm_legacy_mappings/remaining_blocks.json`，每一筆都附上數量和其中一個的座標，方便你過去看它原本是什麼：

```json
{"from": "stationsMod:NotoMod.ticketMachine@5", "block": "", "count": 1, "at": "minecraft:overworld 469 4 -5555", ...}
```

在 `"block"` 後面的引號裡填上 1.20.1 的方塊，例如 `minecraft:stone` 或 `minecraft:oak_stairs[facing=east]`，留空的就維持原樣。\
填完用 `/rtm legacy reload` 套用，還沒載入的區塊再用 `/rtm legacy restore` 一次換完。之後清單只會補上新的方塊，不會動到你填好的內容。

如果新舊兩邊的名稱完全相同，也可以打開設定的 `autoRestoreSameName`。

想知道還剩下哪些佔位物，請用 `/rtm legacy scan`，完整清單會寫在世界資料夾的 `rtm_legacy/scan.tsv`。

## 轉換完覺得哪裡不對

請先不要繼續在上面蓋東西。把遇到的狀況、原本的版本和 `logs/latest.log` 告訴我們，等修正之後，用當初保留的那份原始存檔重新轉換。\
這也是為什麼我們一直說要備份。

以前的版本曾經有這些問題，更新後請用原始存檔重新轉換：

- 0.3.9-beta 之前：部分世界的混凝土等方塊會變成空氣
- 0.3.9-beta hotfix 1 之前：使用過 JustEnoughIDs 的世界會變成別的方塊

另外，0.3.10-beta 之前沒有塗過色的鷹架和樓梯會變成黑色，這個不需要重新轉換，更新伺服器就會恢復。
