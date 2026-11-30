# -*- coding: utf-8 -*-
ID = "dev"
TITLE = "開發與測試基礎設施"
LEAD = ("RTMR 的每項移植與最佳化都以自動化的自我測試驗證：以玩家的操作方式在真實的遊戲中建立場景、截圖、在伺服器端判定 PASS／FAIL。"
        "2026-11-28 起這些測試與量測工具移到 common/src/dev，和遊戲程式一起編譯、但不放進正式 jar。")

D = "common/src/dev/java/tw/com/c_trec/rtmr/devtest/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="dv-split">正式 jar 與開發用類別的分離：DevHooks／DevSites</h2>')
    P.append(h.why("<p>使用者核准的「本體程式整理」（2026-11-28）：80 個自我測試、測試驅動、串接與基準工具搬出正式 jar（正式 jar 少 138 個 class），但開發執行的時機與監聽器順序都不能變。</p>"))
    P.append(h.how("<p>遊戲程式原本登錄測試的地方改呼叫 " + c("DevHooks.site(\"名稱\")") + "：" + c("DevHooks") + " 在類別初始化時以名稱找 " + c("tw.com.c_trec.rtmr.devtest.DevSites") +
                   "，找到（開發執行）就把名稱交給它，找不到（正式 jar）每個呼叫點什麼都不做。" + c("gradle/rtm-devclasses.gradle") + " 讓 fabric／forge 的 shadowJar 排除 common/src/dev 的類別，"
                   "建置後檢查正式 jar 的每個 class 都沒有直接引用它們，否則建置失敗。留在正式 jar 的開發用小件：DevHooks、RenderProfiler（" + c("-Drtm.renderprofile") + "）、LightTextureBenchMixin、載入器的 devtest mixin（只在 " + c("-Drtm.chain") + " 的開發執行套用）。</p>"))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/devtest/DevHooks.java", r"public final class DevHooks", r"^}", notes={
        r'SITES = "tw.com.c_trec.rtmr.devtest.DevSites"': "以字串名稱查找：正式 jar 中沒有任何直接引用。",
        r"return null; // release jar": "正式 jar：沒有 DevSites，HANDLER 為 null。",
        r"public static void site\(String name\)": "呼叫點的時機與順序就是原本登錄測試的地方。"}))
    P.append(h.table(["site 名稱", "呼叫處", "登錄的內容（DevSites）"], [
        [c("init.begin") + "／" + c("init.end"), "RTMFabric／RTMForge", "DevExitGuard（開發轉換器留下非 daemon 執行緒池：遊戲停止後強制結束 JVM）、專用伺服器測試串接"],
        [c("core.scriptSelfTest"), "RTMCore", c("-Drtm.selftest") + " 時的 ScriptSelfTest"],
        [c("core.server") + "／" + c("core.server2"), "RTMCore", "專用伺服器測試（train、signal、mp、ticket、wire…）；" + c("-Drtm.devstop.seconds")],
        [c("core.autostop") + "／" + c("core.commandtest"), "RTMCore", c("-PrtmAutostop") + "（載入完執行 /rtm packs 後停止）、CommandServerSelfTest"],
        [c("events.server") + "、" + c("world.conversion") + "、" + c("mcte.world") + "、" + c("fixrtm"), "各子系統", "實體、轉換、MCTE 世界、fixRTM 的伺服器端測試"],
        [c("client") + "、" + c("client.tools") + "、" + c("ae.client") + "、" + c("mcte.client"), "RTMClient、載入器 client 入口、AE、MCTE", "全部客戶端自我測試、RenderBench／LoadBench／HighPolyBench／SoundProbe、LegacyVertexCheck、DepthInfoCheck"],
    ], cls="small", widths=["26%", "24%", "50%"]))

    P.append('<h2 id="dv-chain">自我測試與串接執行</h2>')
    P.append("<p>每個測試是一個「驅動程式」：以客戶端 tick 或伺服器 tick 推進步驟，以玩家的方式操作（放標記、啟動起點標記、按鍵、模擬點擊與輸入、用物品放置列車），截圖到本機的 docs/（不進版本控制），"
             "在伺服器端檢查結果並輸出 " + c("[xxxtest] PASS／FAIL") + "，最後自行關閉遊戲。" + c("SelfTestGate") + " 讓以客戶端 tick 驅動的測試等待伺服器端條件成立（客戶端與伺服器 tick 不同步）。"
             + c("-PrtmAll") + "（或同時給多個測試參數）設定 " + c("-Drtm.chain=a,b,c") + "：" + c("SelfTestChain") + " 在一次啟動中依序執行多個驅動程式，每個結束後移除其監聽器、"
             "把它的 static 欄位還原成第一次執行前的值；客戶端由 " + c("SelfTestChainClient") + " 離開世界、載入下一個測試世界；專用伺服器由 " + c("DevServerChain") +
             " 在同一個 JVM 中重新啟動（Fabric／Forge 各有 devtest mixin 避免模組重複初始化）。" + c("sh tools/regress.sh chain [fabric|forge]") + " 兩次啟動跑完全部用戶端與伺服器測試。</p>")
    P.append(h.code(D + "SelfTestChain.java", r"^/\*\*", r"^public final class SelfTestChain"))
    P.append(h.table(["類別（common/src/dev）", "數量", "例"], [
        ["客戶端自我測試（client/）", "約 30", "Train／Rail／Signal／Gui／Model／Ornament／Media／Cull／Standing／Dismount／PickSpeed／Retrack／PackManager／TexHitch／Iris…"],
        ["實體測試（client/entitytest、entitytest/）", "17", "載具、移動機械、貨物、槍械、流體、NPC：客戶端操作＋伺服器存檔重載檢查"],
        ["伺服器測試（根套件）", "8", "Train、Signal、Survival（照真實機制走完生存進程）、Security、Net、RailLayer、TmHooks、MiniTags"],
        ["其他套件", "—", "Command、mptest（真正的第二個客戶端）、轉換、扁平化、MCTE、fixRTM"],
    ], cls="small", widths=["34%", "10%", "56%"]))
    P.append(h.note("<p>gradle 參數的完整清單見附錄 B（由 gradle/rtm-devruns.gradle 自動產生）。測試世界：1.20.1 以與原 rtmtest 相同的設定（superflat、平原、種子 −8694851867024856911、和平）重新產生；"
                    "會修改世界的測試在複製的世界上執行（" + c("-PrtmWorld=<副本>") + "）。</p>"))

    P.append('<h2 id="dv-bench">量測工具</h2>')
    P.append(h.table(["工具", "啟動", "說明"], [
        [c("RenderProfiler") + "（正式 jar 內）", c("-Drtm.renderprofile=true"), "每幀 legacy 區段的 CPU／GPU 時間（GL timestamp）、子區段 SUB、各方塊實體類別的時間／次數／最遠距離、最外層腳本呼叫；未啟用時完全不作用"],
        [c("RenderBench") + "＋" + c("BenchProf"), c("-PrtmBench -PrtmWorld=<存檔>") + "（" + c("-Drtm.bench=true") + "）", "1.12.2 AE 對照用的 1.20 半邊：同一份視點檔、同樣的 CSV；" + c("rtm.bench.modes") + " 同 session A/B、每模式截圖、" + c("rtm.bench.metrics") + " 錄原版 F3+L"],
        [c("HighPolyBench"), c("-Drtm.hpbench=true"), "高面數列車：平行軌道、各視點各模式"],
        [c("LoadBench"), c("-Drtm.loadbench=true"), "JSON 註冊與建構完成時間、各執行緒 CPU、第一次出現標題畫面的時間、常駐堆積"],
        [c("SoundProbe"), "（系統屬性）", "把聆聽者沿 X 軸移到各距離，記錄 OpenAL 實際套用的增益，與 1.12.2 的同一量測比對"],
        [c("LightTextureBenchMixin"), c("-Drtm.bench.noflicker=true"), "把 lightmap 的隨機閃爍固定為 0，讓同一視點的截圖能逐像素比較"],
        [c("DevSites#devStop"), c("-Drtm.devstop.seconds=N") + "、" + c("-Drtm.devstop.join") + "、" + c("-PrtmJoin=host:port"), "分析複製的世界：伺服器開始 tick 後 N 秒停止並每分鐘記錄 tick 時間；客戶端加入、斷線即關閉"],
    ], cls="small", widths=["24%", "28%", "48%"]))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/ngtlib/renderer/compat/RenderProfiler.java", r"public static void outsideSection", r"^    }", notes={
        r"frameCpu \+= nanos": "合併 draw 在區段結束後才畫（crossbatch），其時間也算進 RTM 的 CPU 時間。"}))
    P.append(h.note("<p>這個版本沒有名為 perfdiag 的類別、開關或工具；正式 jar 中可用的量測只有 " + c("-Drtm.renderprofile") + "（繪製）與 " + c("-Drtm.perftime") +
                    "（EntityPerfIndex 的計時）。RenderBench、BenchProf、census 等都只在開發執行中。</p>", "perfdiag"))
    P.append(h.risk("<p>多數自我測試的截圖跨 session 不固定（雲、實體、時間），同一程式重跑兩次也差數千像素，所以畫面比對一律用 bench 的 noflicker 截圖在同一 session 內進行。"
                    "Forge 版的部分新功能（sai、點擊距離）只確認建置成功，尚未在 Forge 開發執行中跑過（PORTING.md 註明「Forge 未執行」的項目）。</p>"))
    return "\n".join(P)
