# RealTrainMod:Reborn 0.3.0-beta

這是 RTMR 第一個公開發佈的版本。目前仍是 beta 版，用於正式伺服器前請先備份，舊世界請先複製一份再轉換。伺服器與用戶端請使用相同版本。

## 舊世界轉換

轉換 1.7.10／1.12.2 世界時，其他模組內容的處理方式有所改變。UpToDate 的方塊與物品仍會換成對應的原版內容；除此之外，其他模組的方塊、物品、方塊實體與實體都不再替換或刪除，而是保留為帶有原始資料的佔位物，之後可以透過對照設定（`config/rtm_legacy_mappings/`）或同名還原（`Legacy/autoRestoreSameName`，預設關閉）還原。以往會直接刪除的 chisel 與 asphaltmod 也改為保留。原本用來追加對照的 `config/rtm_legacy_mod_content.txt` 已不再使用，若檔案仍在，啟動時只會記錄一行訊息並略過。

從 1.7.10 KaizPatchX 世界轉換時，SuperRailBuilderX 存在 `data/SRBXRoadbedOwnership_<維度>.dat` 的路基歸屬紀錄，會在所在區塊載入時搬到對應的軌道上，讓 SRBX 在 RTMR 上也能讀到。原檔不會修改；已經用舊版 RTMR 轉換過的世界，進入時同樣會補上。

## 追加包與腳本

追加包的預設載入位置改為 `resourcepacks/rtm/`，可以在遊戲內的追加包管理畫面啟用與排序。已經有 `config/rtm.cfg` 的環境會維持原本的設定；想沿用 1.12 的方式放在 `mods` 資料夾，請將 `packLoadMode` 設為 `mods`。

部分 1.7.10 追加包的腳本會判斷自己是否在 KaizPatchX 上執行。設定畫面新增「KaizPatchX 相容」，會列出這類已安裝的追加包，可以逐包選擇以 1.12 或 KaizPatchX 的方式執行。預設只有 E259 使用 KaizPatchX 的方式，緊急煞車的段數因此回到正確的 9 段。連線到伺服器時，以伺服器的設定為準。

補上幾個追加包會用到、但先前缺少的 API：
- 方塊實體的 Forge 自訂資料（`getTileData`）。SuperRailBuilderX 的路基歸屬功能先前因此無法運作。
- SuperRailBuilderX 建造工具畫面每一幀出現的錯誤，以及修正後接著會發生的遊戲當機。
- E259 自訂貼圖所需的貼圖相關方法。
- 同一毫秒內放置兩列列車時，兩個編組會拿到相同的編號，導致 E259 找不到編組位置。1.12 也有同樣的問題，這裡改為撞號時改用下一個編號。

腳本模式 `cache-with-sai` 現在可以正常使用，`scriptingMode` 也移到 RTM 設定畫面中（需要重新啟動）。此外，腳本可以讀取 `tw.com.c_trec.rtmr.RTMR.VERSION` 來判斷是否在 RTMR 上執行；`RTMCore.VERSION` 仍維持 1.12.2 的值。

## 繪製效能

新增兩項預設開啟的優化，都不會改變畫面，也都可以在設定畫面關閉：
- 相鄰方塊實體（軌道、電桿、礙子等）的不透明部分合併繪製（`crossBlockEntityBatching`）。需要顯示卡支援 multi draw indirect。
- 距離超過 64 格的道岔，不再每一幀執行腳本，改為重畫上次的結果；道岔轉換或移動時會立即更新（`distantRailScriptThrottle`）。

在開發用電腦上以台中捷運北屯機廠、視距 32、2560×1440 測試，0.2.3 約 85 fps，這一版約 137 fps。

macOS 等不支援 multi draw indirect 的環境，另外提供實驗性的 instanced 合併繪製（`instancedBatchFallback`）。不過在 Apple M5 上實測反而變慢，因此預設關閉。

## 修正

- 自訂圖示的列車、汽車物品拿在手上時，會像盾牌一樣平行貼在畫面前。現在改為和一般物品相同的角度與厚度，與 1.7.10 一致。
- RTM 設定畫面中有 15 個選項沒有說明，現已補上繁體中文、簡體中文、日文與英文。說明文字也會依畫面寬度自動換行，不會超出畫面。
- 修正「延遲建立模型」設定的說明文字亂碼。
- 世界備份畫面的說明改為符合目前的轉換方式；轉換訊息中殘留的「1.20.4」改為 1.20.1。

## 其他

- MCTE 地形生成的雜訊與洞穴產生部分重新撰寫，移除原本從 Minecraft 移植過來的程式碼。生成結果與先前逐位元相同，既有世界的新區塊可以無縫銜接。
- 授權整理：RTMR 修改過的 AppleExtended、fixRTM、KaizPatchX 檔案都加上修改聲明，並補上內附 Nashorn 的 GPL v2（含 Classpath Exception）授權全文與原始碼位置。
- 開發用的測試程式移到另一個非公開的儲存庫，發佈的 jar 內容不受影響。

先前版本的變更請見 [RELEASE_0.2.3-beta.md](RELEASE_0.2.3-beta.md)。
