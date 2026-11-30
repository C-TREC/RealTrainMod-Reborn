# -*- coding: utf-8 -*-
ID = "convert"
TITLE = "舊世界轉換（1.7.10／1.12.2 存檔）"
LEAD = ("RTMR 在區塊載入時自動把 1.7.10 KaizPatchX／RTM 與 1.12.2 RTM／AppleExtended 存檔中的 RTM 方塊、方塊實體、實體與物品轉成本移植的格式；"
        "UpToDate 的方塊與物品換成對應的原版方塊與物品；其他所有模組的方塊、物品、方塊實體與實體都不會刪除，而是保留為帶有原始資料的佔位物，之後可透過對照設定或同名還原選項恢復。")

C = "common/src/main/java/tw/com/c_trec/rtmr/"


def build(h):
    c = h.c
    P = []
    P.append(h.why("<p>原版的資料修正器（DataFixer）以原版 ID 表解讀扁平化前的數字方塊 ID：模組方塊中低於 256 的會被誤讀成原版方塊，其餘變成空氣。"
                   "實例：東杏世界的 ID 165 被讀成黏液塊，21 萬個方塊被讀成地獄方塊、半磚、柵欄門。而 Forge 把每個世界的數字 ID 表存在 level.dat（1.7.10 " + c("FML.ItemData") +
                   "、1.12 " + c("FML.Registries") + "），1.20 第一次存檔就會刪掉這一段，區塊卻是載入時才升級。（PORTING.md 第 4 項，2026-11-11）</p>"))
    P.append(h.flow([
        ("LevelStorageSourceMixin", "readLevelData：舊 Forge 世界第一次開啟 → LegacyWorld 保存 ID 表到 rtm_legacy_world.dat", "purple"),
        ("WorldOpenFlowsMixin（用戶端）", "模型包未建構完 → 等待畫面；第一次轉換前 → 原版備份確認畫面", "gray"),
        ("ChunkStorageMixin：upgradeChunkTag HEAD", "LegacyConverter.preChunk：取出 RTM 內容、非原版方塊先改成空氣", "blue"),
        ("原版 DataFixer", "照常升級（不改動）：只看到原版方塊", "gray"),
        ("ChunkStorageMixin：upgradeChunkTag RETURN", "LegacyConverter.postChunk：RTM 方塊狀態、方塊實體、實體寫回 1.20 區塊", "blue"),
        ("LegacyRestore（之後的每次載入）", "佔位物有對應物時自動還原（palette 先過濾）", "green"),
    ], "區塊轉換管線：在原版升級的前後各掛一次", cols=3, bw=215, bh=70))

    P.append('<h2 id="cv-world">舊世界的偵測與紀錄：LegacyWorld</h2>')
    P.append("<p>" + c("LegacyWorld") + " 代表一個由 1.7.10 或 1.12.2 Forge 儲存的世界。第一次開啟時把 ID 表複製到世界資料夾的 " + c("rtm_legacy_world.dat") +
             "（也記錄轉換來源版本、模組清單與計數，永不刪除）；" + c("blockKind(id)") + " 把 4096 個數字 ID 分成 VANILLA（" + c("minecraft:") + "）、RTM 與 OTHER（含沒有名稱的 ID，"
             "否則原版修正器會把 165 誤讀成黏液塊）。" + c("forStoragePath()") + " 能從 " + c("region") + "、" + c("DIM-1") + "、" + c("dimensions/<ns>/<name>") + " 回推世界根目錄。</p>")
    P.append(h.code(C + "compat/world/convert/LegacyWorld.java", r"private static LegacyWorld fromLevelDat", r'readRegistry\(regs.getCompound\("minecraft:items"\)', notes={
        r"if \(dataVersion >= FLATTENING_DATA_VERSION\)": "DataVersion ≥ 1451（扁平化）表示已是 1.13 以後的世界。",
        r'if \(!level.contains\("FML"': "沒有 FML：不是 Forge 世界。",
        r'if \(fml.contains\("ItemData"': "1.7.10 的 ItemData：鍵的首字元 \\u0001 是方塊、\\u0002 是物品。",
        r'fml.contains\("Registries"': "1.12 的 Registries：minecraft:blocks／items 的 ids 清單。"}))

    P.append('<h2 id="cv-chunk">區塊轉換：ChunkStorageMixin 與 LegacyConverter</h2>')
    P.append(h.how("<p><b>升級前（preChunk）</b>：只處理 DataVersion &lt; 1451 的區塊。逐節逐格解碼 " + c("Blocks") + "／" + c("Add") + "／" + c("Data") + "：原版方塊不動；非原版一律先改成空氣（原版修正器看到的是空氣，不會誤讀）；"
                   "RTM 方塊記下位置與 id／meta 之後轉換；UpToDate（命名空間 " + c("uptodate") + "）的方塊依 " + c("LegacyModContent") + " 對照表換成原版對應物（寫回原版替身的舊 ID，讓原版自己升級門、樓梯形狀）；"
                   "其他每個模組的方塊都記入 " + c("LegacyPlaceholderStore") + " 並成為佔位方塊，方塊實體、實體與物品堆疊也同樣保留為帶原始資料的佔位物——不換成原版方塊、也不刪除（以前的 chisel／asphaltmod 移除清單與額外對照檔 " + c("config/rtm_legacy_mod_content.txt") + " 已取消；那個檔案現在只記錄一行 log 後忽略）。RTM 方塊實體與實體以 " + c("LegacyIds") + "（1.12 " + c("rtm:<snake_case>") + "、1.7.10 " + c("RTM:<camelCase>") +
                   "）與 " + c("LegacyNbt") + "（1.7.10 KaizPatchX 的模型名、軌道屬性、TrainState→DataMap 等）轉成 1.12.2 AppleExtended 格式。"
                   "<br><b>升級後（postChunk）</b>：把 RTM 方塊狀態寫進新的 PalettedContainer，形狀更新寫入 UpgradeData，加入方塊實體與實體，最後處理需要等原版修正後才能轉的物品堆疊。</p>"))
    P.append(h.code(C + "mixin/ChunkStorageMixin.java", 42, 66, notes={46: "先清掉上一次殘留的 ThreadLocal。", 50: "preChunk 回傳 Pending（RTM 內容），經 ThreadLocal 傳到 RETURN。", 51: "例外只記錄、計數 failed chunk；原版升級照常進行，不讓遊戲當掉。", 66: "postChunk：寫回原版剛升級完的 1.20 區塊標籤。"}))
    P.append(h.code(C + "compat/world/convert/LegacyConverter.java", r"int id = \(blocks\[i\] & 255\)", r"rtmBlocks\.put\(BlockPos", notes={
        r"int id = \(blocks\[i\] & 255\)": "數字 ID＝Blocks 低 8 位元＋Add nibble 左移 8 位（最多 4096）。",
        r"kind == LegacyWorld.VANILLA": "原版方塊不動，交給原版修正器。",
        r"blocks\[i\] = 0;": "非原版：把 id／add／data 清成 0，原版修正器看到空氣，不會誤讀。",
        r"rtmBlocks\.put\(BlockPos": "RTM 方塊：記下位置與 id／meta，升級後（postChunk）轉換；其他模組的方塊在其後處理（UpToDate → 原版，其餘 → 佔位物）。"}, title="LegacyConverter#preChunk（節錄）：逐格解碼"))
    P.append(h.note("<p>" + c("IOWorkerMixin") + " 修正一個原版資料完整性問題（使用者同意，2026-11-11）：" + c("IOWorker#loadAsync") + " 對尚未寫入的區塊直接回傳同一份 tag，而 "
                    + c("upgradeChunkTag") + " 一定會修改它；若 IO 執行緒同時在序列化，就會出現「Failed to store chunk」、region 截斷、區塊遺失後被重新生成。RTM 轉換大量載入／卸載區塊時特別容易觸發。"
                    "改為交出複本後，自撞地圖 203384 區塊兩輪 store／read 失敗皆 0（未修補的對照 3 輪為 5／11／0 次）。</p>", "原版修補"))
    P.append(h.code(C + "mixin/IOWorkerMixin.java", 20, 25))

    P.append('<h2 id="cv-other">玩家資料、地圖與其他存檔</h2>')
    P.append(h.table(["Mixin", "目標", "做什麼"], [
        [c("PlayerDataStorageMixin"), c("PlayerDataStorage#load"), "playerdata 在原版修正前做 RTM 預轉換（乘坐狀態、物品堆疊），修正後補 postStacks"],
        [c("PrimaryLevelDataMixin"), c("PrimaryLevelData#parse"), "單人主機 level.dat 的 Player 標籤（1.20.1 在這裡才修正）"],
        [c("DimensionDataStorageMixin") + "＋" + c("LegacyMaps"), c("DimensionDataStorage#readTagFromDisk"), "地圖資料：原版 MapIdFix 把整個檔案多包一層導致全部空白；Forge 的自訂維度 ID 改成 " + c("rtm:legacy/dim<N>") + "，保留原圖"],
        [c("ItemStackFlatteningMixin"), c("ItemStack#of(CompoundTag)"), "所有存檔中的物品堆疊讀取時把扁平化前的 RTM 舊 ID 換成新 ID（第 11 章）"],
        [c("EntityForgeDataMixin"), c("Entity#saveWithoutId／load"), "Fabric 上提供 Forge 1.12 的 " + c("getEntityData()") + "（\"ForgeData\"），讓舊存檔寫入的資料讀得回來"],
    ], cls="small", widths=["28%", "28%", "44%"]))
    P.append(h.code(C + "compat/world/convert/LegacyMaps.java", 36, 54, notes={40: "版本 < 1925 時只把 data compound 交給修正器，MapIdFix 會把它包回正確結構。", 48: "-1..1 以外的數字維度改成字串 rtm:legacy/dim<N>：沒有這個 level，地圖保留原圖、不會重畫。"}))
    P.append(h.result("<p>修正前東杏 37/37、台中捷運 252/252 張地圖讀取失敗（「Not a string」／「Invalid map dimension: null」，PORTING.md 2026-11-12）。</p>"))

    P.append('<h2 id="cv-entry">進入點、等待模型包與備份確認</h2>')
    P.append("<p>" + c("LegacyWorldConversion.init()") + "（由 RTMCore 呼叫）註冊佔位物、還原器與 " + c("/rtm legacy") + " 指令，並在 " + c("SERVER_BEFORE_START") +
             " 時讓專用伺服器等待模型包建構完成——1.12 在主選單前就建構完，本移植改在背景建構；若先載入區塊，需要包資料的方塊實體（如看板）會 NPE 而被丟棄，造成舊資料遺失。"
             "單人遊戲由 " + c("WorldOpenFlowsMixin") + " 在開啟前先等待，並在第一次轉換前用原版的備份確認畫面詢問（原版只在快照升降級時詢問）。</p>")
    P.append(h.code(C + "mixin/client/WorldOpenFlowsMixin.java", r"private void rtm\$askBackupBeforeConversion", r"new BackupConfirmScreen", notes={
        r"// model packs still constructing": "模型包未建構完成：取消這次呼叫、顯示等待畫面，完成後以同樣參數重新呼叫。",
        r"if \(!w.isLegacy\(\) \|\| w.conversionStarted\(\)\) return;": "不是舊世界或已開始過轉換：放行（只在第一次詢問）。",
        r"Component title = ": "取消原呼叫（上一行），改開原版 BackupConfirmScreen。",
        r'"rtm.legacyWorld.backupWarning"': "說明文字（zh_tw／zh_cn／ja_jp／en_us，程式內為英文後備）：RTM 內容轉成 1.20.1、UpToDate 換成原版、其他所有模組的內容保留為佔位物、不刪除，之後可透過對照設定或同名還原選項恢復；轉換不可逆。"}))

    P.append('<h2 id="cv-restore">佔位物與還原</h2>')
    P.append("<p>RTM 與 UpToDate 以外的模組內容一律成為無作用的替身（不論 1.20 有沒有類似的東西；要等有還原規則時才換回）：其他模組的方塊變成 " + c("rtm:legacy_block") + "（很小、沒有碰撞、顯示屏障圖示，右鍵說明它代表什麼），原始資料不存在每個方塊一個方塊實體"
             "（chisel／asphalt 世界可能有數千萬個），而是依區域與維度各存一個壓縮 NBT 檔 " + c("<world>/rtm_legacy/placeholders/<ns>/<dim>/r.<x>.<z>.dat") + "（調色盤＋每節索引，記憶體預算 96 MiB，超過以 LRU 寫出）；"
             "其他模組的實體與尚未移植的 RTM 內容（KaizPatchX 坡道軌道、部分標記、未移植實體）成為 " + c("rtm:legacy_placeholder") + " 方塊實體與實體，保留完整 NBT。</p>")
    P.append(h.how("<p>" + c("LegacyRestore") + " 在區塊、實體、容器、物品展示框、掉落物、生物裝備、玩家背包與終界箱載入時，把已有對應物的佔位物換成實際內容。規則來源依序是 Java 還原器、"
                   + c("config/rtm_legacy_mappings/*.json") + "、各模組或資料包的 " + c("data/<ns>/rtm_legacy_mappings/*.json") + "（RTM 內建 Eki Mod 與 SignalControllerMod 對照）、以及選項 "
                   + c("Legacy/autoRestoreSameName") + "（預設關）的同名規則——所以沒有規則時，重新安裝同一模組並不會自動還原；目標模組未安裝時規則保留但不生效。只在世界有轉換紀錄時啟用，區塊先比對調色盤名稱再解碼，每 tick 預算 20 ms。"
                   "還原的條目封存而不刪除（使用者決定 2026-11-14）。" + c("/rtm legacy scan|restore [modid]|redo chiselsandbits|reload") + "（權限 2）；restore 先備份受影響的 region 檔。</p>"))
    P.append(h.code(C + "compat/world/convert/LegacyMappings.java", 190, 225, notes={191: "建新的索引，完成後一次替換（volatile）。", 192: "config/rtm_legacy_mappings 下的 .json 依檔名排序；單檔錯誤只計數。", 209: "伺服器資源中的 rtm_legacy_mappings/*.json（資料包），TreeMap 排序。"}, title="LegacyMappings#reload"))
    P.append(h.result("<p>legacyrestoretest 43/43 PASS；沒有佔位的區塊額外成本 0.5 µs，只有無對照佔位的區塊 54 µs（調色盤過濾）。四個世界副本轉換後 RTM 方塊實體與實體的種類與數量與原始檔一致"
                      "（Niura 10 種、自撞 23 種、台中 1.12.2 全部、東杏 27 種；東杏少 31 個，原因待查）。UpToDate：145 種方塊、13 億方塊；" + c("-PrtmWorldtestAll") + " Niura 82k 區塊 202 秒、自撞 203k 區塊 559 秒。（PORTING.md 2026-11-11～14）</p>"))

    P.append('<h2 id="cv-cnb">Chisels &amp; Bits 雕刻方塊還原</h2>')
    P.append("<p>安裝 Fabric 版 C&amp;B 後，" + c("LegacyChiselsAndBits") + " 把轉換時保存為佔位物的舊雕刻方塊（1.12.2 C&amp;B 與 1.7.10 Chisels &amp; Bits: Retro）還原：" + c("LegacyCnbBlob") +
             "（純 Java，也供 " + c("tools/CnbBlobCheck.java") + " 離線檢查舊區域檔）解碼舊體素資料，依世界轉換相同規則把每個 bit 的狀態轉成 1.20 狀態，直接寫出 C&amp;B 的方塊實體 NBT（不需要 C&amp;B 類別）；"
             + c("LegacyCnbStatistics") + " 以 C&amp;B 自己的演算法算出完整的 statistics——少了它 C&amp;B 第一次同步會帶空的碰撞表，客戶端把方塊當成完整方塊而卡住玩家。"
             "離線檢查 95231 個雕刻方塊實體解碼 0 失敗、狀態比對 0 不符（PORTING.md）。</p>")
    P.append(h.risk(h.ul([
        "轉換不可逆；專用伺服器不備份，只印警告橫幅。",
        "Forge 自訂維度（DIM100 等）的區塊不轉換（MCTE MEGA_CITY 的 DIM100 例外，見第 10 章）；ForgeChunkManager 的票證不隨轉換保存。",
        "C&amp;B 還原以「C&amp;B for Fabric 1.20.4 1.4.157」的格式為目標，1.20.1 版的格式是否相同未確認；1.20 只有 1/16 位元。",
    ])))

    P.append('<h2 id="cv-tickets">Forge 1.12 強制區塊載入</h2>')
    P.append("<p>RTM 的區塊載入器（讓列車在無人時行駛）用 Forge 1.12 的 " + c("ForgeChunkManager") + "。" + c("compat/world/ForgeChunkManager") + " 以 1.20 的區塊票證實作：每張 RTM 票證有自己的票證鍵（列車與轉向架強制同一區塊時不互相解除），"
             "等級 31（實體會 tick），超過深度時解除最舊的區塊；有強制區塊的世界在沒有玩家時繼續 tick 實體（1.20 原本只對 /forceload 這樣做）。" + c("RTMChunkTicketData") +
             " 把票證存在每個 level 的 " + c("data/rtm_chunk_tickets.dat") + "，伺服器重啟後交還給載入回呼。" + c("TicketServerSelfTest") + "（" + c("-PrtmTickettest") + "，跑兩次）驗證。</p>")
    P.append(h.code(C + "compat/world/ForgeChunkManager.java", 106, 122, notes={110: "票證已釋放或 level 已卸載：忽略（Forge 的 invalid ticket）。", 115: "每張 RTM 票各自一個 1.20 票證鍵。", 118: "超過深度：解除最早加入的區塊（LinkedHashSet）。"}))
    P.append(h.test(h.table(["測試", "啟動", "內容"], [
        [c("WorldConversionSelfTest"), c("runServer -PrtmWorldtest"), "在複製的舊世界中載入（即轉換）含 RTM 方塊實體的區塊，確認模型都找得到"],
        [c("WorldConversionFullTest"), c("-PrtmWorldtest -PrtmWorldtestAll"), "轉換所有維度的每個區塊，比對佔位數與旁存區"],
        [c("LegacyRestoreSelfTest"), c("-PrtmLegacyrestoretest") + "（兩次）", "自動還原、設定檔與資料包規則、scan／restore"],
        [c("LegacyModContentSelfTest"), c("-PrtmModcontenttest"), "UpToDate 對照表"],
        ["截圖檢查", c("runClient -PrtmWorldshot -PrtmWorld=<save>"), "飛到每個目標點截圖"],
    ], cls="small")))
    return "\n".join(P)
