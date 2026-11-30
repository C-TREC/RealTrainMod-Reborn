# -*- coding: utf-8 -*-
ID = "mcte"
TITLE = "MCTE（MCTerrainEditor）"
LEAD = ("MCTE 是 NGT 的地形編輯器（modid mcte，由 rtm 一併提供）：編輯器、迷你模型（NGTO）、Pictorial／Script 世界類型與 MEGA_CITY 維度。"
        "2026-11-21 一度移除，同日使用者改變決定後依 1.20.1／Architectury 還原。RTMR 為它新增 1.12 地形生成的逐位元重現（雜訊與洞穴／峽谷為依規格淨室重寫）、世界與維度相容 mixin，以及迷你模型內部世界。")

C = "common/src/main/java/tw/com/c_trec/rtmr/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="mc-gen">世界類型與 1.12 地形的重現</h2>')
    P.append(h.why("<p>Pictorial 生成器依地形圖與生態域圖生成世界；1.20 的噪聲類別取亂數的方式不同，不重寫就無法與 1.12 同種子的世界一致——舊世界未生成的區域會出現斷層。"
                   "1.20 也在世界建立前就解碼生成器、把第 4 個維度視為「實驗性」、並以 " + c("WorldGenSettingsFix") + " 把不認得的世界類型改成預設主世界。（PORTING.md「MCTE 世界類型」，2026-11-13）</p>"))
    P.append(h.table(["類別", "內容"], [
        [c("MCTEWorldGen"), "把 1.12 的 WorldTypePictorial／WorldTypeScript 與 MEGA_CITY 註冊為 1.20 的 chunk generator／biome source；世界預設、維度、維度類型以 " + c("data/mcte/") + " 提供；在 SERVER_STARTING 記下世界資料夾，第一次使用時才讀 " + c("<world>/mcte") + " 的設定"],
        [c("LegacyTerrainNoise"), "表格 sin／cos（65536 筆正弦表）、floor、2D simplex 與 octave 合成、溫度雜訊，以及舊 improved-noise 建構子的亂數消耗順序；依功能規格淨室重寫（不含 Mojang 程式）"],
        [c("LegacyCaveCarver"), "洞穴與峽谷（17×17 候選區塊、房間與分岔、峽谷寬度剖面）；每個區塊一個實例以配合 1.20 的多執行緒生成；方塊比對沿用 1.12 的方塊身分（花崗岩算石頭）；同樣是淨室重寫"],
        [c("LegacyPrimer"), "1.12 ChunkPrimer（索引 x&lt;&lt;12｜z&lt;&lt;8｜y），連超出範圍參數的行為也保留"],
        [c("LegacyBiome"), "Pictorial 需要的 1.12 Biome 資料（名稱、top／filler 方塊、溫度）與對應的 1.20 生態域（依原版世界升級的修正決定，轉換的區塊與新生成的一致）"],
    ], cls="small", widths=["22%", "78%"]))
    P.append(h.code(C + "mcte/world/gen/LegacyPrimer.java", 14, 29, notes={18: "與 1.12 相同的索引：保留這個佈局才能逐位元重現 1.12 Pictorial 以 setBlockState(x, z, height)（y、z 顛倒）呼叫的結果。", 27: "直接寫入陣列，不做邊界修正（同 1.12）。"}))
    P.append(h.note("<p>使用者決定 B（2026-11-13）：1.12 的 Pictorial 因 y／z 參數顛倒，地形圖實際上沒有作用（只落在 y 0–15）。新世界改用 KaizPatchX 1.7.10 的正確演算法（預設 " + c("\"layout\": \"1.7.10\"") +
                    "）；" + c("\"1.12.2\"") + " 佈局只保留給 1.12 開過的舊世界，以逐位元相同為目標。</p>"))
    P.append(h.result("<p>" + c("MCTEWorldSelfTest") + "（拿 1.12.2 生成過的世界與其未開啟前的副本比對）：Pictorial 1.12.2 佈局 412 個未裝飾區塊逐方塊 0 差異（地形、表層、岩床、洞穴、峽谷）、331776 欄生態域相同；"
                      "1.7.10 佈局 65181／65536 欄頂端等於圖片高度；Script 170 個區塊逐方塊相同；整個 1.12 世界副本 36 個舊區塊 0 差異（PORTING.md 2026-11-13）。</p>"))

    P.append('<h2 id="mc-mixins">世界、維度與存檔相容</h2>')
    P.append(h.table(["Mixin", "目標", "做什麼"], [
        [c("LevelStorageSourceGeneratorMixin") + "＋" + c("LegacyWorldGenerators"), "讀 level.dat 的 lambda", "舊 level.dat 的 generatorName pictorial／script 換成 MCTE 生成器，舊世界未生成的區域延續原本的地形"],
        [c("DimensionTypeStorageMixin"), c("DimensionType#getStorageFolder"), "舊世界的 MEGA_CITY 沿用 " + c("<world>/DIM100")],
        [c("WorldDimensionsMixin") + "＋accessor", c("checkStability") + "／" + c("bake"), "每個世界都帶 MEGA_CITY（同 1.12），但不算進維度數：否則 1.20 把所有世界標成實驗性"],
        [c("DedicatedServerLevelTypeMixin"), "server.properties 的 level-type", c("level-type=pictorial|script") + "（不分大小寫）建立 MCTE 世界"],
        [c("PlayerListRespawnMixin"), c("PlayerList#respawn"), "在 MEGA_CITY 死亡就在 MEGA_CITY 重生（1.12 canRespawnHere）"],
        [c("InventoryArmorSlotMixin"), "玩家防具欄 mayPlace", "迷你模型可放進頭部或胸部欄位（Forge 1.12 SlotArmor 詢問 isValidArmor）"],
        [c("ClientLevelDataMixin") + "（用戶端）", c("getHorizonHeight"), "MEGA_CITY 的地平線是 16"],
        [c("WorldCreationUiStateMixin") + "／" + c("WorldTypeEntryMixin"), "建立世界畫面", "Pictorial 的「自訂」按鈕開 GuiCreatePictorialWorld；按鈕文字沿用 1.12 的翻譯鍵"],
        [c("MiniatureWornRenderMixin"), c("LivingEntityRenderer#render"), "畫出穿在胸部欄位的迷你模型"],
    ], cls="small", widths=["30%", "24%", "46%"]))
    P.append(h.code(C + "compat/world/convert/LegacyWorldGenerators.java", 33, 57, notes={34: "已經是 1.16＋的 level.dat：不處理。", 38: "Pictorial：沿用 1.12 的 generatorOptions；有無 DataVersion 決定 1.7.10 或 1.12.2 佈局。"}))
    P.append(h.code(C + "mcte/mixin/WorldDimensionsMixin.java", 22, 36, notes={22: "MEGA_CITY 的穩定性固定為 stable。", 29: "bake 中計算維度數的 List#size() 扣掉 MEGA_CITY。"}))

    P.append('<h2 id="mc-mini">迷你模型內部世界與腳本</h2>')
    P.append("<p>1.12 的 " + c("MCTEWorld") + " 本身就是 World，原版方塊的紅石、活塞、方塊實體邏輯可以在迷你模型裡運作；1.20 的方塊邏輯要求 Level／ServerLevel。" + c("MiniatureServerLevel") +
             " 以 " + c("Unsafe#allocateInstance") + " 不經建構子建立一個 ServerLevel 外殼，覆寫方塊邏輯會呼叫的方法，改為讀寫 MCTEWorld 的方塊、方塊實體、排程刻與時間；聲音、粒子、遊戲事件、實體不做事（同 1.12）。失敗時 MCTEWorld 停止模擬該模型。"
             + c("MCTEScriptMembers") + " 向 LegacyMembers 登錄 NGTO Builder 腳本需要的成員（" + c("func_77978_p") + "＝取得物品 NBT 等），少了它 " + c("render_Liner.js") + " 會在進入 MCTE 之前中止。</p>")
    P.append(h.code(C + "mcte/world/MiniatureServerLevel.java", 87, 97, notes={88: "不經建構子配置（ServerLevel 的建構需要伺服器、存檔與 chunk map）。", 91: "經 LevelRandomAccessor 設定亂數來源。", 93: "1.20 的佇列式鄰居更新（1.12 是遞迴）。"}))
    P.append(h.risk(h.ul([
        "沒有地形圖時用 1.20 原版主世界雜訊；裝飾、結構、生物生成使用 1.20 系統，無法與 1.12 逐方塊相同。",
        "迷你方塊的爆炸抗性、梯子、燃燒、火源不依方塊實體內容；紅石線一律連接；NGTO 內的實體不建立（PORTING.md 已知限制）。",
    ])))
    P.append(h.test(h.table(["測試", "啟動"], [
        [c("MCTESelfTest"), c("runClient -PrtmMctetest") + "（編輯器 Fill／Copy／Paste／Undo、迷你模型、NGTO Builder 腳本；26／0）"],
        [c("MCTEWorldSelfTest"), c("runServer -PmcteWorldtest=<1.12 世界>")],
        [c("MCTETerrainSelfTest"), c("runServer -PrtmMcteTerrainTest") + "（雜訊、洞穴／峽谷、generatePrimer 兩種 layout，與舊類別擷取的參考值逐位元比對；115 組）"],
        [c("MCTEWorldGuiSelfTest"), c("runClient -PmcteWorldguitest=<mcte.cfg>")],
        [c("MiniTagsServerSelfTest"), c("-PrtmMinitest") + "（迷你模型內的紅石電路）"],
    ], cls="small")))
    return "\n".join(P)
