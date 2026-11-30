# -*- coding: utf-8 -*-
ID = "packs"
TITLE = "追加包載入、資源橋接與模型包記憶體"
LEAD = ("1.12 的 RTM 自己讀取 mods 資料夾中的追加包（zip／jar／資料夾），貼圖與音效由自己的資源管理器提供。1.20 的資源系統對路徑有嚴格規則、只讀 JSON 語系檔，"
        "而大量追加包的模型又讓 heap 不夠用。本章說明 RTMR 如何把追加包資源交給 1.20、如何在遊戲中重新載入，以及載入時間與記憶體的工作。")

J = "common/src/main/java/tw/com/c_trec/rtmr/"
K = "common/src/main/kotlin/tw/com/c_trec/rtmr/"


def build(h):
    c = h.c
    P = []
    P.append(h.layers([
        ("管理", [("RtmPackManager", "分階段重新載入、提交、清理", "orange", 2), ("PackManagerScreen／PackCommands", "畫面與 /rtm packs", "orange", 1), ("PackLoadReport", "失敗模型與原因", "orange", 1)]),
        ("交給 1.20", [("RTMPackSource／RTMPackResources", "PackPaths 轉換路徑；只列 sounds；合併 sounds.json", "blue", 2), ("LegacyLang＋ClientLanguageMixin", ".lang 語系", "blue", 1), ("PackTextures／AsyncPackTexture", "背景解碼、逐幀分段上傳", "blue", 1)]),
        ("記憶體", [("PackedGeometry", "幾何存成陣列", "green", 1), ("GeometryInterner", "相同陣列共用", "green", 1), ("GeometryRelease", "上傳後寫暫存檔", "green", 1), ("LazyConstruct（選項）", "第一次使用才建構", "green", 1)]),
        ("RTM 讀取", [("FIXFileLoader（fixRTM）＋SharedZipFile", "原始路徑：JSON、模型、腳本、音效設定", "purple", 2), ("ModelPackLoadThread／ExModelPackConstructThread", "登錄 → 建構（LoadThrottle 節流）", "purple", 2)]),
        ("來源", [("mods/（預設 MODS 模式）", "zip／jar／資料夾，同 1.12／fixRTM", "yellow", 1), ("resourcepacks/rtm/", "RESOURCEPACKS 模式，rtm_modelpacks.json 決定啟用與順序", "yellow", 1), ("jar 內 rtm_builtin/", "RTM／NGTLib／MCTE 內建資源", "yellow", 1)]),
    ], "追加包從檔案到遊戲的路徑（由下而上：最下層是追加包檔案，往上依序是讀取、記憶體、交給 1.20 的資源，最上是管理）"))

    P.append('<h2 id="pk-bridge">路徑與資源橋接</h2>')
    P.append(h.why("<p>PORTING.md 第 0 階段的實測（" + c("tools/AssetPathCheck.java") + "，2026-11-10）：貼圖 35790 個中有 21004 個、聲音 4145 個中有 2638 個、腳本 1632 個中有 1357 個的路徑不符合 1.20 "
                   + c("ResourceLocation") + " 的規則，多半是大寫，少數是 " + c("()+") + "、空白、非 ASCII。1.20 也拒絕 mod jar " + c("assets/") + " 下大小寫混合的路徑，所以 RTM 內建資源改放 " + c("rtm_builtin/") + "。</p>"))
    P.append(h.how("<p>RTM 自己（FIXFileLoader）查找時保留原始名稱；交給 Minecraft（TextureManager、SoundManager）時一律經 " + c("PackPaths.toMinecraft") +
                   "：合法路徑原樣、否則轉小寫（1.12 的 ResourceLocation 也會）、剩下的非法字元換成 " + c("_uXXXX_") + "。逐字元轉換，所以前後綴合法時可以分段轉換。"
                   + c("RTMPackResources") + " 建立時掃描所有包，建立「namespace → 轉換後路徑 → (包, 原始 entry)」對照，先找到者勝（同 1.12）。"
                   + c("listResources") + " 只列 " + c("sounds/**.ogg") + "，並封鎖 shaders／font／blockstates／models／texts，避免 1.20 的載入器誤讀 1.12 格式的檔案；"
                   "同 namespace 的 " + c("sounds.json") + " 依包順序合併（重複事件串接 sounds，" + c("replace:true") + " 時覆蓋）。</p>"))
    P.append(h.code(J + "compat/pack/PackPaths.java", 34, 48, notes={35: "合法路徑零配置原樣回傳（大部分情況）。", 36: "轉小寫（Locale.ROOT），與 1.12 相同。", 44: "其餘非法字元轉成 _u%04x_。"}))
    P.append(h.code(J + "compat/pack/RTMPackResources.java", 62, 81, notes={65: "MODS 模式略過非內建的 .jar 模組：它們的 assets 已由載入器提供。", 73: "封鎖清單：即使精確查找也不提供。", 75: "sounds.json 另外收集合併，不放進索引。", 79: "putIfAbsent：先找到者勝。"}))
    P.append(h.code(J + "mixin/client/ClientPackSourceMixin.java", 15, 22, notes={17: "BuiltInPackSource#loadPacks 的 TAIL：在原版客戶端資源包旁加入 RTM 的橋接資源包。", 19: "只對 ClientPackSource（不加入伺服器資料包來源）。"}))
    P.append(h.risk("<p>MODS 模式下「先找到者」取決於 FIXFileLoader 的掃描順序（HashSet，維持 1.12 行為）。研究時發現 " + c("GeneratedResourcePack.getGeneratedFile") +
                    " 的註解說產生的貼圖（測試列車物品貼圖）由 RTMPackResources 提供，但目前找不到呼叫者——是否仍正確顯示需要實機確認（本文件未驗證）。</p>"))

    P.append('<h2 id="pk-lang">舊式 .lang 語系檔</h2>')
    P.append("<p>1.20 只讀 JSON 語系檔，舊追加包的物品與方塊名稱會顯示成翻譯鍵。" + c("LegacyLang") + " 依 1.12 " + c("LanguageMap") + " 的規則（" + c("key=value") +
             "、# 註解、第一個 = 分割、去除 BOM）讀 " + c("assets/<domain>/lang/<code>.lang") + "（代碼不分大小寫），" + c("ClientLanguageMixin") +
             " 在 " + c("ClientLanguage#appendFrom") + " 的 TAIL 把它們加在同語言 JSON 之後，讓追加包能如 1.12 般覆蓋翻譯。NGT／RTM 方塊與物品也保留 1.12 的翻譯鍵 "
             + c("tile.<name>.name") + "／" + c("item.<name>.name") + "（" + c("BlockDescriptionIdMixin") + "、" + c("ItemDescriptionIdMixin") + "）。</p>")
    P.append(h.code(J + "compat/pack/LegacyLang.java", 35, 58, notes={41: "讀原始 zip entry（路徑不必合法）。", 47: "去除 BOM。", 49: "以第一個 = 分割，同 1.12。"}))

    P.append('<h2 id="pk-textures">追加包貼圖的非同步載入</h2>')
    P.append(h.why("<p>1.12 在第一次綁定貼圖時於 render thread 讀 zip、解碼 PNG、上傳。8192×8192 的貼圖（84 MB PNG）讓那一幀停 1.3 秒，F3+T 時所有包貼圖再同步讀一次又停 1.5 秒"
                   "（使用者決定改善，2026-11-14）。</p>"))
    P.append(h.how("<p>" + c("AsyncPackTexture") + " 以相同名稱註冊在原版 TextureManager，" + c("load()") + " 只把解碼工作交給最多 2 條低優先權執行緒（原版同一段 "
                   + c("SimpleTexture.TextureImage.load") + "），完成前 " + c("getId()") + " 回傳共用的透明佔位貼圖；" + c("GameRendererTexturePumpMixin") +
                   " 在每幀 " + c("GameRenderer#render") + " 開頭呼叫 " + c("PackTextures.pump()") + "，依時間預算（預設 2 ms）以與 " + c("SimpleTexture#doLoad") +
                   " 相同的呼叫分段上傳。LegacyGL 在佔位貼圖綁定時不畫該網格；display list 中的綁定改為重播時才查 id，所以載入中編譯的 list 之後會綁到正確貼圖。F3+T 時背景重新解碼，舊圖保留到新圖完成。</p>"))
    P.append(h.code(J + "compat/pack/PackTextures.java", 127, 141, notes={132: "不是候選（GUI 貼圖、非追加包、關閉時）：照原版同步載入。", 133: "註冊 AsyncPackTexture：觸發 load → 排入解碼。", 136: "尚未完成：記下以轉存 glTexParameteri，回傳佔位貼圖。"}, title="PackTextures#bindId"))
    P.append(h.code(J + "compat/pack/PackTextures.java", 234, 260, notes={236: "預先載入期間預算 30 ms，平時 2 ms。", 252: "每段列數＝SLICE_BYTES／每列位元組（預設 2 MB），至少 1 列。", 259: "最後一段完成才換上真正的 id，並補套用延後的參數。"}, title="PackTextures#pump"))
    P.append(h.chart(h.bars("最長一幀（854×480、vsync 120、55 包＋測試包）", "ms", "越低越好",
                            [("同步（1.12 的做法）", "before"), ("非同步（預設）", "after"), ("非同步＋preloadTextures", "c2")], [
                                ("8K 列車入鏡時", ["1323–1338", "55–65", "107"]),
                                ("F3+T", ["1502–1553", "252–260", "283"])], label_w=86, dfrom=0, dto=1,
                            note="範圍＝多次量測的最小–最大（淺色延伸）；增幅為同步 → 非同步（平均）。車體不出現的幀：同步 0、非同步 168–169 幀（1.46 s）、非同步＋preloadTextures 0。"),
                     "大型追加包貼圖：卡頓的最長一幀"))
    P.append("<p class='small muted'>PORTING.md「大型追加包貼圖不再卡住畫面」（2026-11-14，" + c("-PrtmTexhitchtest") + "）；讀回的貼圖 SHA-256 相同、截圖 0 像素差異。預先載入（" +
             c("Model/preloadTextures") + "）：55 包 2159 張需要 6574 MB，上限 4096 MB 內預載 1732 張，模型包載入 24.3 → 26.9 s。</p>")
    P.append(h.cfg(h.table(["鍵", "預設", "說明"], [
        [c("rtm.cfg Model/preloadTextures"), "false", "建構完成後先載入貼圖（即時生效）"],
        [c("-Drtm.texture.async"), "true", "false＝回到同步載入"],
        [c("-Drtm.texture.uploadBudgetMs") + "／" + c("preloadBudgetMs"), "2／30", "每幀上傳的時間預算"],
        [c("-Drtm.texture.sliceKB") + "／" + c("pendingMB"), "2048／768", "每段大小、等待上傳的位元組上限"],
        [c("-Drtm.texture.preloadBudgetMB"), "專用顯示記憶體的一半，否則 2 GiB", "預先載入的上限"],
    ], cls="small")))

    P.append('<h2 id="pk-manager">載入模式與遊戲中重新載入</h2>')
    P.append("<p>使用者決定（2026-11-13）：除了 1.12／fixRTM 的 MODS 模式（mods 資料夾中的追加包全部載入），另有 RESOURCEPACKS 模式（只載入 " + c("resourcepacks/rtm/") +
             " 中於 " + c("config/rtm_modelpacks.json") + " 啟用的包，第一個優先權最高，操作方式與原版資源包畫面相同），並且可以在遊戲中重新載入。</p>")
    P.append(h.flow([
        ("背景執行緒「RTM pack reload」", "FIXFileLoader.rescan（未變的 zip 沿用）→ beginStaging", "orange"),
        ("建構到暫存區", "reload 模式的 ModelPackLoadThread；期間世界照常用舊模型", "orange"),
        ("安全點一次提交", "commitStaging：map 整個替換，generation + 1（伺服器／客戶端執行緒）", "blue"),
        ("提交後清理", "SMP 對照重建、PackGLTracker 刪舊 list、釋放移除包的貼圖、reloadResourcePacks", "green"),
        ("closeRetired", "關閉不再使用的包檔：可刪除或改名", "green"),
        ("失敗時", "abortStaging：保留舊模型組", "red"),
    ], "RtmPackManager 的分階段重新載入", cols=3, bw=215, bh=62))
    P.append(h.code(J + "compat/pack/RtmPackManager.java", 385, 416, notes={390: "標題畫面（沒有世界、沒有連線）：先丟掉舊模型組，避免同時持有兩份。", 399: "建構失敗：abortStaging，舊模型組保留。", 409: "在安全時機一次切換。", 414: "關閉不再使用的包檔。"}))
    P.append(h.code(J + "mixin/client/ConnectScreenMixin.java", 26, 35, notes={31: "本機模型包還在建構（且不是在等伺服器模型包）時，先顯示等待畫面。", 33: "完成後以同樣參數重新呼叫原方法。"}))
    P.append(h.why("<p>" + c("ConnectScreenMixin") + "（2026-11-12）：移植版在背景讀取模型包、標題畫面先出現；加入者若在註冊完成前就連線，伺服器只送一次的模型組名稱會全部被丟掉，"
                   "所有模型選擇 GUI 顯示「Can't get list」、放置物變成隱形假模型。1.12 在主選單出現前就讀完。正式 jar LAN、加入者模型包延後 90 秒時，修正前 3 PASS／12 FAIL，修正後 15 PASS／0 FAIL。</p>"))
    P.append(h.test("<p>" + c("PackManagerSelfTest") + "（" + c("-PrtmPackmgrtest") + "）：執行中切換模式、啟用／停用／刪除／改名／還原、連續 apply ×5 無資源洩漏（display list 116 → 116、被取代的 408 組 GC 後全部回收）；"
                    "第 2 階段 59 PASS／0 FAIL（Fabric、Forge 皆同）。" + c("PackStartSelfTest") + "（" + c("-PrtmPackstarttest") + "）：啟動時依 packLoadMode 建清單，含非 ASCII 與空白的路徑。"
                    + c("CommandServerSelfTest") + "：" + c("/rtm packs") + " 各分支。</p>"))
    P.append(h.risk(h.ul([
        "重新載入後 heap 每次約增加 5 MB（Nashorn dynalink 的 ClassValue 連結快取）。",
        "遊戲中重新載入的峰值約為兩份模型資料（55 包約 2.8 GB × 2）；畫面在可用 heap 不足時警告。",
        "腳本自己用 " + c("GLHelper.generateGLList") + " 建的 list 不追蹤（同 1.12 不釋放）。",
        "研究時發現 " + c("LegacyLang.invalidate()") + " 沒有呼叫者：遊戲中新增／移除包後 .lang 是否更新未確認。",
    ])))

    P.append('<h2 id="pk-throttle">載入不佔滿電腦：LoadThrottle 與 PackLoadMemory</h2>')
    P.append(h.why("<p>使用者回報（2026-11-13）：載入時 CPU 100%、電腦變慢，heap 不夠時 GC 反覆執行。原因是 fixRTM 預設 WorkStealing（全部邏輯處理器、一般優先權）。</p>"))
    P.append(h.how("<p>" + c("fix-rtm.cfg model_loading/modelPackLoadSpeed") + " 預設改為 2（MultiThreaded，處理器的 1/3；已存在的值不變）；所有載入執行緒改為 " + c("NORM_PRIORITY - 2") +
                   "（Windows 上 BELOW_NORMAL）。" + c("MemoryThrottle") + " 監聽 GC 通知、每 0.5 秒取樣：近 3 秒內有 GC 且 GC 後 heap ≥ 93%、或 4 秒內 GC 暫停 ≥ 40% 且 heap ≥ 80%、或 full GC 且 heap ≥ 80% 時，"
                   "同時建構數減半（冷卻 3 秒，最低 2）；GC 後 heap &lt; 80% 且 GC 時間 &lt; 15% 連續 2 秒則加 1，最多回到原本的池大小。每個建構工作都包在 " + c("ConcurrencyGate.withPermit") + " 中。" + c("PackLoadMemory") +
                   " 在登錄前依包檔大小估計需要的 heap（客戶端 1 GiB＋6×包大小），不足時警告並在進入世界後提示一次。</p>"))
    P.append(h.code(K + "fixrtm/rtm/modelpack/init/LoadThrottle.kt", r"fun update\(heapAfterGcRatio: Double", r"^        return limit", lang="kotlin", notes={
        r"val pressure = gcRecent": "壓力條件（2026-11-14 使用者選的 option B，比第一版溫和）。",
        r"sinceDecrease >= decreaseCooldown": "減半後等 decreaseCooldown＝6 次取樣（3 秒）才可再減半，最低 MIN_LIMIT＝2。",
        r"else if \(heapAfterGcRatio < 0.80 && gcTimeShare < 0.15\)": "平靜條件，連續 recoverAfter＝4 次取樣（2 秒）加 1；沒有近期 GC 不算平靜（長時間 full GC 不會送通知）。"}))
    P.append(h.note("<p>第一版門檻（2026-11-13：壓力 90%、30%／75%、任何 full GC；平靜 &lt; 75%／&lt; 10%；最低 1）已由 option B 取代。PORTING.md 的載入量測（-Xmx5G：建構 77.7 s、GC 暫停 19.2% → 8.4%、最低降到 1）是第一版門檻下的數字。</p>"))

    P.append('<h2 id="pk-memory">模型包記憶體</h2>')
    P.append(h.why("<p>每個面約 300 位元組的 " + c("Face") + " 物件：測試包組 8.3M 面約 3 GB，4.6k 模型組需要超過 4 GB heap（PORTING.md「模型包載入效能」，2026-11-12）。</p>"))
    P.append(h.table(["類別", "原理", "開關"], [
        [c("PackedGeometry"), "只打包每個 group 都合格的模型（純 Face、有法線、單一頂點類別）：頂點／UV 依走訪順序編號，面存成索引陣列；繪製直接讀陣列發出相同的 tessellator 呼叫；需要物件時「展開」成與原本完全相同、共用關係相同的 Face 物件", "（無；必要）"],
        [c("GeometryInterner") + "（D）", "內容逐元素相同的陣列只存一份（弱參照）；每個模型仍有自己的物件，腳本修改只影響該模型", c("-Drtm.mem.dedupe=false")],
        [c("GeometryRelease") + "（A）", "display list 上傳後一段時間沒被讀取的陣列：Deflate 寫入 " + c("rtm-cache/geometry-<pid>.bin") + "、立刻讀回逐元素比對、相同才丟；需要時讀回並以 CRC32 驗證", c("-Drtm.mem.releaseUploaded=false") + "、" + c("releaseDelay") + "（60 s）"],
        [c("LazyConstruct") + "（B，選項）", "照常登錄所有模型組，第一次需要（getResourceSet、清單、選擇畫面）才在該執行緒建構", c("rtm.cfg ModelPack/lazyModelConstruct") + "（false）"],
        [c("ParseText"), "MQO 逐行正規表示式的無 regex 等效實作（MQO 解析約一半 CPU 在 java.util.regex）", "（無）"],
    ], cls="small", widths=["20%", "56%", "24%"]))
    P.append(h.code(J + "ngtlib/renderer/model/PackedGeometry.java", 445, 466, notes={447: "鎖在 geometry 上：同一模型所有 group 共用 vObj／tObj，同一索引一定得到同一個物件。", 464: "展開後永遠是普通 ArrayList。"}, title="PackedGeometry：展開（inflate）"))
    P.append(h.code(J + "ngtlib/renderer/model/GeometryRelease.java", 170, 197, notes={173: "Deflate＋CRC32。", 186: "寫入後立刻讀回逐元素比對，不同就視為失敗。", 192: "任何失敗：之後全部留在 heap。"}))
    P.append(h.table(["設定（10G、58 項、fixRTM 快取已建立）", "建構後 heap", "進世界 400 tick 後"], [
        ["全關", "3297 MB", "3478 MB"],
        ["只有 D", "2896 MB（−401）", "3076 MB（−402）"],
        ["A＋D（預設）", "2898 MB", "3071 MB（−407）"],
        ["A＋D＋B（延遲建構）", "<b>675 MB</b>", "<b>946 MB（−2532）</b>"],
    ], cls="small"))
    P.append("<p class='small muted'>PORTING.md「模型包記憶體」（2026-11-22）：D 共用 32815 個陣列、403 MB；B 延後 5754 組、建構完成 23.5 s。驗證：3147 模型／834 萬面含暫存檔往返 0 差異。"
             "更早的 wip/loadperf（2026-11-12）：載入後常駐 5.6 → 2.8 GB，-Xmx4G 從 heap 耗盡變成可進入世界。</p>")

    P.append('<h2 id="pk-zip">MS932 壓縮檔的執行緒安全：SharedZipFile</h2>')
    P.append(h.why("<p>JDK 17 讓同一檔案的 ZipFile 共用中央目錄與第一個開啟者的 ZipCoder；非 UTF-8 的解碼器不是執行緒安全的，而每個 ZipFile 只鎖自己。模型包載入執行緒與版本檢查同時讀同一個 MS932 包時出現"
                   "「Current state = FLUSHED, new state = CODING_END」（PORTING.md「Forge 47」，2026-11-21）。</p>"))
    P.append(h.code(J + "ngtlib/io/SharedZipFile.java", 40, 59, notes={41: "UTF-8 的 ZipCoder 無狀態：照舊各自開。", 44: "鍵＝canonical path｜charset。", 47: "檔案未變：共用同一個物件（參照計數），名稱解碼都在它的鎖內。"}))
    return "\n".join(P)
