# -*- coding: utf-8 -*-
ID = "overview"
TITLE = "總覽與架構"
LEAD = ("RTMR 把以 Forge 1.12.2（AppleExtended＋fixRTM）與 1.7.10（KaizPatchX）為基礎的 RealTrainMod 移植到 Minecraft 1.20.1，"
        "以 Architectury 分成共用的 common 與 Fabric、Forge 兩個載入器子專案。本章說明整體結構、初始化順序、平台層與 mixin 的分布。")


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="ov-goal">目標與原則</h2>')
    P.append("<p>移植的出發點寫在 PORTING.md 開頭的「原則」：主體是 AppleExtended（RTM／NGTLib／MCTE 1.12.2＋fixRTM），"
             "KaizPatchX 特有的功能做成相容層；追加包（模型包）的 JavaScript 直接呼叫 " + c("jp.ngt.*") + " 的類別與公開方法，所以這些套件、類別與方法名稱全部保留；"
             "最佳化與移植都必須「行為等價」，不改 RTM 的遊戲邏輯語意；偵測到舊版 RTM 存檔時自動轉換。</p>")
    P.append(h.table(["原則", "對設計的影響"], [
        ["保留 " + c("jp.ngt.*") + "／" + c("jp.apple.*") + " 名稱", "原 RTM 程式碼留在原套件；RTMR 自己新增的類別一律放在 " + c("tw.com.c_trec.rtmr.*") + "（2026-11-22 起，本文件的對象）。"],
        ["追加包腳本照舊可用", "需要舊類別名（1.7.10／1.12 MCP、LWJGL2）、舊 SRG／MCP 成員名、舊 GL 固定管線與 1.12 GUI 類別的替身（第 2、3、5、9 章）。"],
        ["行為等價", "每個效能最佳化都有開關可關掉對照，並以逐像素截圖或逐值比對驗證（第 3 章、第 13 章）。"],
        ["KaizPatchX／AppleExtended 行為差異由使用者逐項決定", "PORTING.md「KaizPatchX / AppleExtended 行為選擇」（2026-11-11）記錄每一項選 K 或 A；本文件以「使用者決定」標示。"],
        ["舊世界自動轉換", "區塊載入時轉換 RTM 內容，UpToDate 換成原版對應物，其他所有模組的內容不刪除，保留為帶原始資料的佔位物，之後可透過對照設定或同名還原選項恢復（第 6 章）。"],
    ], widths=["32%", "68%"]))
    P.append(h.why("<p>正式環境的 Minecraft 類別與成員名稱不是 Mojang 名稱：Fabric 是 intermediary（" + c("class_1657") + "、" + c("method_xxxx") +
                   "），Forge 是 SRG（" + c("m_xxxxx_") + "）。Loom 只會重新映射程式碼中的參照，<b>不會</b>轉換字串。因此 PORTING.md「正式環境名稱（重要）」"
                   "定下規則：別名表與成員表一律以 Java 程式碼表達（" + c("Blocks.class") + "、" + c("Entity::getYRot") + "、lambda），絕不用字串反射；"
                   "驗收以正式 jar 為準。這條規則貫穿腳本相容層（第 5 章）。</p>", "名稱映射"))

    P.append('<h2 id="ov-structure">專案結構</h2>')
    P.append("<p>根目錄的 " + c("settings.gradle") + " 定義五個子專案。common 裡沒有 Fabric API，只有 Minecraft、fabric-loader（提供 "
             + c("@Environment") + " 與 Mixin）與 Architectury API；載入器專屬的事件與服務經由平台層（" + c("tw.com.c_trec.rtmr.platform") + "）接到各載入器。</p>")
    P.append(h.code("settings.gradle", r"Architectury layout", r"^rootProject", notes={
        r'include\("common"\)': "與載入器無關的全部程式碼、Kotlin（fixRTM）、資源與 mixin 設定。",
        r'include\("rtm-nashorn"\)': "Nashorn 15.4 重新定位到 " + c("jp.ngt.rtm.libs.nashorn") + "，以 jar-in-jar 打包給兩個載入器（第 5 章）。",
        r'include\("rtm-sai"\)': "fixRTM 腳本模式 " + c("cache-with-sai") + " 用的 sai 0.0.2，其 Nashorn 介面類別改指向上面那份 Nashorn。"}))
    P.append(h.layers([
        ("追加包", [("1.7.10／1.12.2 RTM 追加包", "zip／jar／資料夾：JSON、MQO／OBJ／NGTO 模型、貼圖、音效、JS 腳本", "yellow", 3)]),
        ("common：RTMR", [("tw.com.c_trec.rtmr.*", "相容層 compat/*、LegacyGL、mixin、平台介面、站立地板、API、效能", "blue", 3)]),
        ("common：原程式", [("jp.ngt.rtm / ngtlib / mcte", "RTM 本體（保留原名）", "purple", 1), ("jp.apple.appleextended", "AppleExtended", "purple", 1), ("com.anatawa12.fixRtm", "fixRTM（Kotlin）", "purple", 1)]),
        ("平台層", [("platform/**/fabric", "Fabric API 事件 → PlatformEvent\nRtmPlatformImpl", "green", 1), ("platform/**/forge", "Forge 事件／mixin → PlatformEvent\nRtmPlatformImpl", "orange", 1)]),
        ("函式庫", [("Minecraft 1.20.1 + Architectury API 9.2.14", "", "gray", 2), ("Nashorn 15.4（重新定位）", "jar-in-jar", "teal", 1), ("sai 0.0.2", "jar-in-jar", "teal", 1)]),
        ("載入器", [("fabric", "RTMFabric／RTMFabricClient\nfabric.mod.json · Mod Menu", "green", 1), ("forge", "RTMForge／RTMForgeClient\nmods.toml · FluidType · 補掛點的 mixin", "orange", 1)]),
    ], "RTMR 的分層（由下而上）。下層是上層的基礎；上層依賴下層；common 不直接依賴任何載入器 API。"))
    P.append(h.table(["路徑", "內容"], [
        [c("common/src/main/java/jp/ngt/{rtm,ngtlib,mcte}"), "原 RTM／NGTLib／MCTE（套件與公開名稱不變，只做移植所需的修改）"],
        [c("common/src/main/java/jp/apple/appleextended"), "AppleExtended 附加功能（2026-11-28 精簡，見第 7 章可站立地板）"],
        [c("common/src/main/kotlin/com/anatawa12/fixRtm"), "fixRTM（模型載入、腳本執行環境、快取、權限）"],
        [c("common/src/main/{java,kotlin}/tw/com/c_trec/rtmr"), "RTMR 新增的類別（本文件的對象）"],
        [c("common/src/dev/{java,kotlin}"), "開發用自我測試與量測工具：與遊戲程式一起編譯，不放進正式 jar（第 13 章）"],
        [c("fabric/src/main/java/tw/com/c_trec/rtmr"), "Fabric 入口、平台實作、Fabric 專用 mixin"],
        [c("forge/src/main/java/tw/com/c_trec/rtmr"), "Forge 入口、FluidType、平台實作、補出 Fabric API 掛點的 mixin"],
        [c("gradle/rtm-devruns.gradle"), "兩個載入器共用的開發執行設定（" + c("-Prtm…") + " 測試參數）"],
        [c("tools/"), "建置、打包、測試輔助與資料產生工具（GenMojmapIndex、GenLegacyFields 等）"],
    ], widths=["40%", "60%"]))
    P.append(h.note("<p>2026-11-30 起 master 不再追蹤測試輸出：" + c("docs/*.png") + "、" + c("docs/f3") + "、" + c("docs/world-conversion") + "、"
                    + c("docs/pack-inventory") + "、" + c("docs/render-box-survey.tsv") + "、" + c("docs/proto-dynalink") + "、" + c("tools/testpacks") +
                    " 都已加入 .gitignore，只存在於開發者本機。本文件提到自我測試「截圖到 docs/」時，指的是這些本機檔案。</p>", "倉庫內容"))

    P.append('<h2 id="ov-init">載入器入口與初始化順序</h2>')
    P.append("<p>1.12 的 RTM 由 Forge 依序呼叫 preInit／init／postInit；1.20.4 Fabric 版把它們收斂成 fabric.mod.json 的 main 與 client 入口。"
             "RTMR 讓兩個載入器以<b>同一個順序、同一個執行緒</b>呼叫相同的共通初始化：RTMCore → RTMConfig → MCTE → AppleLib，用戶端再執行 RTMClient、開發工具與 AppleExtended ClientProxy。</p>")
    P.append(h.code("fabric/src/main/java/tw/com/c_trec/rtmr/fabric/RTMFabric.java", r"public final class RTMFabric", r"^}", notes={
        r'site\("init.begin"\)': "開發用掛點（正式 jar 中什麼都不做，見 13 章 DevHooks）。",
        r"FabricPlatformEvents.register": "先把 Fabric API 事件接到 common 的 " + c("PlatformEvent") + "，之後 RTM 註冊的監聽者才收得到。",
        r"RTMCore\(\).onInitialize": "依 1.20.4 fabric.mod.json main 入口的順序執行共通初始化。"}, title="Fabric main 入口"))
    P.append(h.code("forge/src/main/java/tw/com/c_trec/rtmr/forge/RTMForge.java", r"Fabric runs the \"main\" entrypoints", r"site\(\"init.end\"\)", notes={
        r"FMLConstructModEvent e\) -> e.enqueueWork": "FML 在工作執行緒平行建構模組；RTM 的初始化改排進 " + c("enqueueWork") + "：所有模組建構完後在主執行緒執行，與 Fabric 相同。",
        r"Runnable closeRegistries = openRegistries": "RTM 初始化時立即註冊並使用方塊／物品（配方的 ItemStack、" + c("Block#asItem") + "、腳本讀的 static 欄位），所以暫時解凍註冊表，結束後再凍結。",
        r"RTMForgeClient::init": "用戶端部分（RTMClient、開發工具、AE ClientProxy）。"}, title="Forge：把初始化移到主執行緒"))
    P.append(h.why("<p>PORTING.md「Forge 47」記錄：先前把初始化放在建構子裡時，用戶端初始化跑在 FML 的平行工作執行緒，與模型包載入執行緒同時讀同一個 MS932 編碼的 zip，"
                   "JDK 17 非 UTF-8 的 ZipCoder 解碼器不是執行緒安全的，結果壞掉（後來另以 " + c("SharedZipFile") + " 根治，見第 4 章）。"
                   "移到 " + c("enqueueWork") + " 後，執行緒與順序都和 Fabric 一致。</p>", "Forge 的初始化時機"))
    P.append(h.code("common/src/main/java/jp/ngt/rtm/RTMCore.java", r"fixRTM @Mod construct", r"RTMPacket.init\(\);", notes={
        r"ScriptModuleAccess.init": "Forge 上 Nashorn 是具名模組，必須在第一個腳本執行前加上 reads（第 5 章）。",
        r"LegacyMappings.init": "建立腳本用的舊類別名／舊成員名表。",
        r'site\("core.scriptSelfTest"\)': "開發用：" + c("-Drtm.selftest") + " 時跑腳本自我測試。",
        r"LegacyWorldConversion.init": "舊世界轉換的進入點（佔位物註冊等，第 6 章）。"}, title="RTMCore#onInitialize（節錄）：1.12 preInit 的順序"))

    P.append('<h2 id="ov-platform">平台層：PlatformEvent 與 @ExpectPlatform</h2>')
    P.append("<p>原則（PORTING.md「Fabric API → Architectury」）：Architectury 的事件只在「它在 Fabric 上由同一個 Fabric API 事件觸發」時使用；"
             "觸發點不同或 Architectury 沒有的，改用 " + c("PlatformEvent") + "（名稱比照 Fabric API），由各載入器從自己的掛點觸發。這樣 Fabric 版的時機與 1.20.4 版完全相同，"
             "Forge 版則盡量找同一位置（找不到就用 mixin 補出來）。</p>")
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/platform/PlatformEvent.java", r"^/\*\*", r"^}", notes={
        r"CopyOnWriteArrayList": "觸發中新增的監聽者從下一次才參與，與 Fabric 以陣列實作的事件相同。",
        r"public void unregister": "只給開發用的自我測試串接（SelfTestChain）移除已結束的測試監聽者。"}))
    P.append(h.table(["common 事件（platform/…）", "Fabric 來源", "Forge 來源"], [
        [c("WorldRenderEvents") + " START／AFTER_SETUP／AFTER_ENTITIES／AFTER_TRANSLUCENT／LAST／END", "Fabric API 同名事件", c("LevelRendererEventsMixin") + "：Fabric API WorldRendererMixin 的同一位置"],
        [c("ServerEntityEvents") + "／" + c("ClientEntityEvents"), "Fabric API", c("ServerEntityCallbacksMixin") + "／" + c("ClientEntityCallbacksMixin") + "（" + c("onTrackingStart") + " 結尾、" + c("onTrackingEnd") + " 開頭）"],
        [c("DataPackReloadEvents.END"), "END_DATA_PACK_RELOAD", c("MinecraftServerReloadMixin") + "（含成功旗標）"],
        [c("ServerPlayConnectionEvents.JOIN"), "Fabric API", c("PlayerLoggedInEvent")],
        [c("Server/ClientChunkEvents"), "Fabric API", c("ChunkEvent.Load／Unload")],
        [c("UseBlockCallback"), "Fabric API（需要命中向量）", c("PlayerInteractEvent.RightClickBlock")],
        [c("PlayerBlockBreakEvents.BEFORE"), "Fabric API", c("BlockEvent.BreakEvent")],
        [c("ClientPlayConnectionEvents") + "、" + c("ClientReceiveMessageEvents"), "Fabric API", c("ClientPlayerNetworkEvent") + "、" + c("ClientChatReceivedEvent.System")],
        [c("ScreenEvents") + "／" + c("Screens"), "Fabric API", c("ScreenEvent.Init.Post／Render.Post") + "、" + c("ScreenInvoker")],
    ], cls="small", widths=["38%", "22%", "40%"]))
    P.append("<p>載入器服務（Minecraft 與 Architectury 都沒有的）以 Architectury 的 " + c("@ExpectPlatform") + " 宣告在 " + c("RtmPlatform") + "／" + c("RtmClientPlatform") +
             "，由 " + c("RtmPlatformImpl") + "／" + c("RtmClientPlatformImpl") + " 在各載入器實作：假玩家與假連線、實體類型建立、追蹤某實體的玩家、動態尋路節點類型、"
             "物品／防具自訂渲染器、流體精靈、核心著色器註冊、按鍵目前綁定、畫面按鈕等。</p>")
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/platform/RtmPlatform.java", r"@ExpectPlatform", r"^    }", notes={
        r"@ExpectPlatform": "Architectury 在建置時把這個方法改為呼叫 " + c("…platform.fabric.RtmPlatformImpl") + " 或 " + c("…platform.forge.RtmPlatformImpl") + " 的同名靜態方法。"}))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/platform/RtmRegistry.java", r"^/\*\*", r"^}", title="所有 RTM 註冊項目的入口"))

    P.append('<h2 id="ov-mixins">Mixin 設定一覽</h2>')
    P.append("<p>RTMR 對 Minecraft 的修改全部以 Mixin 實作，分成七份設定檔。common 的四份在兩個載入器都套用；Forge 另有一個 mixin 外掛，先啟動 jar-in-jar 內建的 MixinExtras"
             "（所有設定都用到 " + c("@WrapOperation") + "、" + c("@Local") + "）。開發用的兩份只在帶 " + c("-Drtm.chain") + " 的開發執行套用。</p>")
    P.append(h.table(["設定檔", "套件", "內容", "數量（共通＋客戶端）"], [
        [c("rtm.mixins.json"), c("tw.com.c_trec.rtmr.mixin"), "1.12 Forge 事件與欄位、舊世界轉換掛點、效能索引、站立地板、LegacyGL 掛點、聲音衰減、準星點選", "39＋40"],
        [c("rtm.ae.mixins.json"), c("…appleextended.mixin"), "AppleExtended 以 Forge 事件實作的功能（傾斜視角、自訂圖示、方塊紀錄、音效封鎖）", "2＋4"],
        [c("rtm.fixrtm.mixins.json"), c("…mixin.fixrtm"), "fixRTM 的當機報告項目與擴充音源數", "1＋1"],
        [c("mcte.mixins.json"), c("…mcte.mixin"), "MCTE 世界類型、維度、迷你模型", "8＋4"],
        [c("rtm.fabric.mixins.json"), c("…fabric.mixin"), "方塊被玩家破壞（removedByPlayer）、槍械 HUD、點擊距離", "2＋2"],
        [c("rtm.forge.mixins.json"), c("…forge.mixin"), "補出 Fabric API 的掛點、FluidType、removedByPlayer、點擊距離（外掛 ForgeMixinPlugin）", "7＋6"],
        [c("rtm.devtest.mixins.json") + "／" + c("rtm.forge.devtest.mixins.json"), c("…devtest.mixin"), "測試串接在同一 JVM 重啟伺服器（外掛 DevChainMixinPlugin）", "2／2"],
    ], cls="small", widths=["24%", "20%", "40%", "16%"]))

    P.append('<h2 id="ov-libs">內建函式庫（jar-in-jar）</h2>')
    P.append(h.table(["函式庫", "原因", "打包方式"], [
        ["Nashorn 15.4 → " + c("jp.ngt.rtm.libs.nashorn"), "JDK 15 起沒有內建 Nashorn；Forge 47 自帶的 15.3 位於較低的模組層，既不能有第二個同名模組，也無法被 mixin 改寫（" + c("NashornContextMixin") + "）", "shadow relocate＋ASM 補改字串常數；manifest " + c("FMLModType: GAMELIBRARY") + "（Forge 上是遊戲層的具名模組）"],
        ["sai 0.0.2（" + c("rtm-sai") + "）", "fixRTM " + c("cache-with-sai") + " 模式；原版 sai 檢查 Java 17 沒有的 " + c("jdk.nashorn.api.scripting.JSObject"), "把那些介面類別改指向 RTM 的 Nashorn；GAMELIBRARY"],
        ["MixinExtras 0.3.5（Forge）", "Fabric Loader 自帶並自動啟動，Forge 不會", c("ForgeMixinPlugin") + " 在套用任何 mixin 前啟動"],
    ], cls="small", widths=["24%", "46%", "30%"]))
    P.append("<p>Mod Menu、JEI、REI、Patchouli 只在編譯時使用（選用整合）；玩家需另裝 Architectury API，Fabric 版還需 Fabric API 與 Fabric Language Kotlin，Forge 版需 Kotlin for Forge。</p>")

    P.append('<h2 id="ov-sound">聲音：立體聲的距離衰減</h2>')
    P.append(h.why("<p>使用者回報（2026-11-12）：同一個台中捷運世界，1.12.2 的站內音樂、月台門、廣播有遠近感，移植版不論多遠都一樣大聲。追加包的音檔大多是立體聲（bench 全部包 762 立體聲／279 單聲道）。"
                   "1.12 的 paulscode 以軟體計算線性衰減 " + c("gain = clamp(1 - d / (16 * max(volume, 1)), 0, 1)") + " 寫入 AL_GAIN，對立體聲也有效；1.20 把同一條曲線交給 OpenAL，"
                   "而 OpenAL Soft 只對單聲道做距離衰減——這是引擎差異，不是移植錯誤。</p>"))
    P.append(h.how("<p>" + c("LegacyAttenuation") + " 只對 RTM 的聲音（列車、機器、喇叭、腳本，或 namespace 屬於 RTM／追加包的聲音實例）且緩衝區多於 1 聲道時，照 1.12 的公式自己算增益寫入 AL_GAIN（不平移）：" +
                   c("SoundEngineLegacyAttenuationMixin") + " 在聲道設定後交給它 1.12 的距離（播放開始時固定），" + c("ChannelLegacyAttenuationMixin") + " 在 setVolume／setSelfPosition 時、" +
                   c("ListenerLegacyAttenuationMixin") + " 在聽者移動時重算。單聲道與其他模組、原版的聲音完全不變。fixRTM 的 " + c("expandPlayableSoundCount") + "（" + c("SoundLibraryMixin") +
                   "）向 OpenAL 要求 1024＋32 個音源並放寬聲道池上限。</p>"))
    P.append(h.result(h.table(["聲音（有效增益）", "距離", "1.12", "修正前", "修正後"], [
        ["站內音樂 立體聲 vol 4", "8／32／56", "0.875／0.500／0.083", "1.000／1.000／0.665", "0.875／0.500／0.083"],
        ["月台門 立體聲 vol 1", "4／12／24／48", "0.75／0.25／0／0", "1.00／1.00／0.83／0.33", "0.75／0.25／0／0"],
    ], cls="small") + "<p class='small muted'>PORTING.md「聲音距離感」：SoundProbe 在同一場景記錄 OpenAL 實際值，60 列中修正前 27 列不同（全是立體聲），修正後 0 列不同（差 &lt; 0.002）。</p>"))

    P.append('<h2 id="ov-numbers">規模</h2>')
    P.append(h.table(["範圍", "檔案數"], [
        ["tw.com.c_trec.rtmr.* 全部（common＋fabric＋forge，含開發用）", "480（約 7.4 萬行）"],
        ["common 遊戲程式（common/src/main）", "356（349 Java、7 Kotlin）"],
        ["common 開發用（common/src/dev，tw 套件）", "82（81 Java、1 Kotlin）＋ jp.ngt.rtm.client.bench 2 個"],
        ["fabric／forge", "14／28"],
    ], widths=["70%", "30%"]))
    P.append("<p>每個類別的一行說明見附錄 A（由 docs/RTMR_新增類別說明.md 產生，連到對應章節）。</p>")
    return "\n".join(P)
