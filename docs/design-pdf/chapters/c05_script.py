# -*- coding: utf-8 -*-
ID = "script"
TITLE = "追加包腳本相容"
LEAD = ("追加包的 JavaScript（Nashorn）直接使用 1.7.10／1.12.2 的類別名稱（MCP 名、LWJGL2）、SRG／MCP 成員名稱與已不存在的物件。"
        "compat/script 讓這些寫法在 1.20.1 上解析到正確的類別與成員，並讓腳本錯誤永遠不會讓遊戲當掉。")

J = "common/src/main/java/tw/com/c_trec/rtmr/"


def build(h):
    c = h.c
    P = []
    P.append(h.why("<p>追加包盤點（PORTING.md，2026-11-10，五個伺服器的 mods 去重 298 包）：JS 1740 支、SRG 名稱 295 個（全數可解析）、Java 類別參照 328 個。"
                   "腳本會寫 " + c("Java.type(\"net.minecraft.entity.Entity\")") + "、" + c("entity.field_70177_z") + "、" + c("world.getBlock(x, y, z)") +
                   "；這些在 1.20.1 全部不存在。而正式版的類別與成員是 intermediary（Fabric）或 SRG（Forge）名稱，連「1.12 MCP 名恰好等於 1.20 Mojang 名」的成員（"
                   + c("getFloat") + "、" + c("getX") + "）腳本也找不到。</p>"))
    P.append(h.seq([("腳本", "yellow"), ("Nashorn（重新定位）", "teal"), ("NashornContextMixin", "blue"), ("LegacyMemberLinker", "blue"), ("MojmapIndex", "green")], [
        (0, 1, "Java.type(\"net.minecraft.entity.Entity\")"),
        (1, 2, "Context#findClass"),
        ("note", 2, "LegacyClassAliases.resolve → 1.20 類別；否則 ScriptClassLookup（記住找不到的）"),
        (0, 1, "entity.field_70177_z / getYaw()"),
        (1, 3, "dynalink：GET／CALL 連結（每個呼叫點一次）"),
        ("note", 3, "LegacyMembers 表（lambda，Loom 重新映射）"),
        (3, 4, "表中沒有、是 MC 類別 → Mojang 名稱"),
        ("note", 4, "正式版：Mojang 名 → intermediary／SRG；ReflectiveCall 選多載"),
        (3, 1, "都不是 → null：交回 Nashorn 原本的 bean linker"),
    ], "一次腳本存取的解析順序", W=720, step=30))

    P.append('<h2 id="sc-nashorn">Nashorn 執行環境（rtm-nashorn）</h2>')
    P.append(h.why("<p>JDK 15 起沒有內建 Nashorn，1.20.1 跑在 JDK 17，必須自己帶一份。Forge 47 自帶 Nashorn 15.3（給 JS coremod）且位於較低的模組層：第二個 "
                   + c("org.openjdk.nashorn") + " 模組會被拒絕，那一份也無法被 Mixin 改寫。根本解法（PORTING.md「Forge 47」，2026-11-21）是把 15.4 重新定位成 RTM 自己的一份，兩個載入器都用它。</p>"))
    P.append(h.code("rtm-nashorn/build.gradle", 24, 46, lang="groovy", notes={26: "relocate 到 jp.ngt.rtm.libs.nashorn。", 31: "FMLModType: GAMELIBRARY：少了它，Forge 會把函式庫載到遊戲層以下，Mixin 不套用、看不到遊戲類別。", 41: "shadow 的 relocator 看不到的字串（invokedynamic concat 描述子、parser.js 的 Packages 名稱）以 ASM ClassRemapper 補改。"}))
    P.append(h.code(J + "compat/script/ScriptModuleAccess.java", 16, 21, notes={19: "Forge 上 Nashorn 是遊戲層的具名模組：讓它讀 Mixin 模組（注入的程式用到 CallbackInfoReturnable）。", 20: "以及 RTM 自己的模組。具名模組只能替自己加 reads，所以實際呼叫在 Nashorn jar 內的 RtmModuleReads。"}))
    P.append("<p>引擎以 " + c("NashornScriptEngineFactory.getScriptEngine(new String[]{\"-doe\", \"--language=es6\"}, …)") + " 用模組的類別載入器建立，並先 " + c("load(\"nashorn:mozilla_compat.js\")") +
             "（" + c("ScriptUtil") + "）。初始化順序見 1.3 節：" + c("ScriptModuleAccess.init") + " → fixRTM construct（腳本模式）→ NGTLib preInit → " + c("LegacyMappings.init") + "。</p>")

    P.append('<h2 id="sc-classes">舊類別名稱：LegacyClassAliases 與 NashornContextMixin</h2>')
    P.append(h.how("<p>用自訂 ClassLoader 回傳名稱不同的類別會被 JVM 拒絕，所以改為攔截 Nashorn 的 " + c("Context#findClass") + "（" + c("Java.type") + "、" + c("Packages.*") +
                   "、" + c("importPackage") + " 都經過它）。別名目標一律寫成類別常值（" + c("() -> Blocks.class") + "），由 Loom 在正式版重新映射，絕不用字串；包在 Supplier 中，客戶端專用類別才不會在專用伺服器上被載入。</p>"))
    P.append(h.code(J + "mixin/NashornContextMixin.java", 12, 27, notes={12: "目標是重新定位後的類別名，remap = false。", 16: "別名表有就直接回傳 1.20 的類別。", 23: "否則 findClass 內的 Class.forName 改走 ScriptClassLookup。"}))
    P.append(h.code(J + "compat/script/LegacyMappings.java", 100, 125, notes={101: "LWJGL2 的 GL11 → 模擬層的 GL11（第 2 章）。", 117: "Forge Loader（1.12 與 1.7.10 名稱）→ LegacyForgeLoader（KaizPatchX 行為）。", 121: "AppleExtended 1.12 的 jp.apple.rail.* → 移植版套件。"}, title="LegacyMappings#aliases（節錄）"))
    P.append(h.code(J + "compat/script/ScriptClassLookup.java", 46, 57, notes={48: "已知找不到：直接丟出相同的 ClassNotFoundException（訊息相同）。", 53: "只記住 ClassNotFoundException；找到的不快取（JVM 自己會回答）。"}))
    P.append(h.result("<p>" + c("ScriptClassLookup") + " 是載入時間最佳化：使用 " + c("importPackage") + " 的腳本每個自由名稱都要試過所有匯入的套件，Fabric 的類別載入器每次找不到都以類別名加鎖並搜尋全部模組 jar，"
                      "多核平行建構時 JFR 量到阻塞 12–23 s（PORTING.md wip/loadperf，2026-11-12）。整批 loadperf 變更：Model load time 24.3／26.7 → 18.7／19.5 s、建構執行緒 CPU 210／207 → 154／150 s。</p>"))

    P.append('<h2 id="sc-members">舊成員名稱：LegacyMembers 與 LegacyMemberLinker</h2>')
    P.append("<p>Nashorn 15.4 透過 " + c("GuardingDynamicLinkerExporter") + "（ServiceLoader，" + c("META-INF/services") + " 指向 " + c("LegacyLinkerExporter") +
             "）掛上自訂的 dynalink linker，排在 Nashorn 的 bean linker 之前。" + c("LegacyMembers") + " 是四張表（實例欄位／方法、靜態欄位／方法），每個存取器都是 lambda 或方法參照："
             "沿父類別與各層直接介面往上找，static 不繼承。表分批建立：" + c("LegacyMappings") + "（依包實際使用次數排序的第一批）、" + c("LegacyMappingsExtra") + "（1.20 名稱與舊名不同者）、"
             + c("LegacyMappingsReborn") + "（已安裝包中仍未對應的 SRG：SuperRailBuilderX、hi03、NGTO Builder、NPCCars、台灣月台門、TR-TIDS…），以及各自的 Client 版。</p>")
    P.append(h.code(J + "compat/script/LegacyMappings.java", 46, 56, notes={48: "1.7.10 的 TileEntity.xCoord 是 int 欄位：以 getBlockPos().getX() 讀取，setter 為 null（唯讀）。"}, title="一筆舊名稱的寫法"))
    P.append(h.code(J + "compat/script/LegacyMemberLinker.java", 106, 133, notes={107: "Minecraft 類別或其子類別（RTM 實體繼承 MC 類別）也要查 Mojang 名稱索引。", 108: "表中沒有、也不是 MC 類別：回傳 null，交回 Nashorn。", 125: "guard 是類別 guard：同一類別的接收者重用這次連結。", 127: "SET 只接受有 setter 的欄位；唯讀者交給 Nashorn 自己處理。"}, title="LegacyMemberLinker：實例成員"))
    P.append(h.code(J + "compat/script/LegacyMembers.java", 22, 36, notes={27: "NaN 與 ∞ 變 0，其餘 (int)(long)d：ECMAScript ToInt32 的取模語意（0xC0203040 成為負的 ARGB int，不會飽和）。", 35: "字串、布林交給 Nashorn 的 JSType.toInt32（曾有包傳 \"5\" 讓繪製腳本崩潰）。"}, title="JS 值轉 int"))
    P.append(h.note("<p>已知限制：1.20 的 AABB 不可變，1.7.10 會就地修改的 " + c("expand") + "／" + c("offset") + " 改為回傳新物件（已盤點的腳本都使用回傳值，行為相同）。"
                    + c("NGTUtil.getMethod") + " 不轉換 MCP／SRG 方法名（PORTING.md 已知限制）。</p>"))

    P.append('<h2 id="sc-mojmap">正式版的 Mojang 名稱後備：MojmapIndex 與 ReflectiveCall</h2>')
    P.append(h.how("<p>" + c("tools/GenMojmapIndex.java") + " 從 Loom 的 tiny v2 對應表產生 " + c("rtm/mojmap-index.txt.gz") + "（Fabric：intermediary）與 " + c("rtm/mojmap-index-forge.txt.gz") +
                   "（Forge：SRG " + c("m_") + "／" + c("f_") + "），只收 named 與 runtime 不同的成員；1.20.1 重新產生後 59084 個成員（PORTING.md 1.20.1 段落）。開發環境本來就是 Mojang 名稱，索引為空。"
                   "intermediary 讓每個多載各有不同名稱，Nashorn 自己的多載解析無法使用，所以 " + c("ReflectiveCall") + " 依參數數量與型別相容度評分選擇（完全相同 4、isInstance 3、數字對數字等 2），並像 Nashorn 一樣轉換 JS 的數字與字串。</p>"))
    P.append(h.code(J + "compat/script/MojmapIndex.java", 39, 64, notes={42: "開發環境：直接返回，索引為空。", 44: "依載入器選擇索引檔（intermediary 鍵在 Forge 上永遠對不到）。", 53: "逐行解析 c／m／f；方法可以有多個執行期名。"}))
    P.append(h.code(J + "compat/script/ReflectiveCall.java", 17, 41, notes={22: "參數數量必須相同。", 30: "取分數最高者，同分保留先出現的。", 41: "依目標型別轉換（Integer 走 ToInt32，字串／布林轉數字）。"}))
    P.append(h.risk("<p>開發環境索引為空，所以開發用自我測試不經過這條路徑；1.20.1 正式版的驗證紀錄在 PORTING.md 中只有 1.20.4 時期（MathHelper、NBTTagCompound、BlockPos 等手動驗證全部正確）。升級 MC 版本時必須重新產生索引。</p>"))

    P.append('<h2 id="sc-shim">已不存在的物件：shim</h2>')
    P.append(h.table(["類別", "替代的 1.7.10／1.12 物件", "重點"], [
        [c("LegacyBlockMappings") + "／" + c("LegacyBlocks"), c("Blocks.xxx") + "、" + c("getBlock") + "／" + c("getBlockMetadata") + "／" + c("setBlock"), "扁平化前 ID＋meta 與 1.20 BlockState 雙向轉換（取自原版 datafixer 表）；以 LegacyBlock 表示，" + c("world.getBlock(..) == Blocks.stained_glass") + " 仍成立"],
        [c("LegacyForgeLoader"), "Forge " + c("Loader"), c("isModLoaded(\"fix-rtm\")") + "（以及 appleextended／applelib）回傳 true，讓 14 個腳本走 fixRTM／KaizPatchX 路徑；其他 ID 依 Architectury " + c("Platform.isModLoaded")],
        [c("LegacyBiomes"), "數字生態域 ID、" + c("getBiomeArray"), "仍存在的沿用 1.12 編號，較新的從 176 起依首次使用編號；寫入套用到整欄並重送"],
        [c("LegacyParticleTypes"), c("EnumParticleTypes") + "、1.7.10 粒子名", "需要參數或已不存在的類型不產生粒子"],
        [c("LegacyWorldProvider") + "／" + c("LegacyMapStorage") + "／" + c("LegacyStructureData"), c("World#provider") + "、" + c("mapStorage"), "維度編號、天空光；SuperRailBuilderX 的 KaizPatch 路徑把 MapGenStructureData 當 NBT 儲存區"],
        [c("LegacyChunkDataPacket"), c("SPacketChunkData") + "／" + c("S21PacketChunkData"), "腳本改生態域後重送區塊"],
        [c("LegacyTextureUtil") + "／" + c("LegacyDynamicTexture"), c("TextureUtil") + "、" + c("DynamicTexture(BufferedImage)") + "、" + c("TextureManager#bindTexture"),
         "E259 捲簾貼圖：1.12 的上傳方式（ARGB、GL_NEAREST、GL_REPEAT、上傳後保持綁定），綁定進舊 GL 狀態（2026-11-30）"],
        [c("GL13") + "（ngtlib/renderer/compat）", "LWJGL2 " + c("GL13"), "LWJGL3 的 " + c("glMultiTexCoord*") + " 在 core profile 會讓 JVM 中止（SRBX 工具 GUI）；改到舊 GL 層：作用中單元只記錄、貼圖座標寫到單元 0／光照貼圖（2026-11-30）"],
        [c("ForgeTileData") + "（compat/legacy）", "Forge " + c("TileEntity#getTileData"), "SRBX 路基所有權：Forge 用自己的 getPersistentData，Fabric 由 mixin 存成 \"ForgeData\"；隨 " + c("writeToNBT") + " 進存檔與更新標籤，同 1.12（2026-11-30）"],
    ], cls="small", widths=["26%", "26%", "48%"]))
    P.append(h.why("<p>2026-11-30 另補的缺口（PORTING.md「腳本 API 缺口」）：" + c("GL11.glGetBoolean(int, ByteBuffer)") + "（LWJGL2 語意，寫入遮罩取舊 GL 狀態）、" + c("Block.getStateId") + "（" + c("func_176210_f") +
                   "；沒有扁平化前 ID 的方塊改為 256＋登錄 ID，可來回轉換）、" + c("ITileEntityProvider") + " → " + c("EntityBlock") + "；E259 每幀的 " + c("formation.getEntry(entity) == null") +
                   " 其實是同一毫秒放置的兩列車拿到相同編成 ID（" + c("currentTimeMillis") + "），改為撞號時取下一個。</p>", "1.12 API 缺口"))

    P.append('<h2 id="sc-modes">fixRTM 腳本模式與 sai</h2>')
    P.append("<p>fixRTM 的 " + c("config/fix-rtm.cfg model_loading/scriptingMode") + " 有三種執行環境，全部移植：" + c("use-rtm-normal") + "（預設，同 1.12：RTM 自己的 ScriptUtil）、"
             + c("better-with-nashorn") + "（fixRTM 的 Nashorn：每執行緒共用引擎、每腳本自己的 Global）、" + c("cache-with-sai") + "（sai：Rhino 分支，編譯成類別並快取到磁碟）。"
             "RTM 設定畫面最後一列可循環切換（需重新啟動），" + c("-Dfixrtm.scriptingMode=<值>") + " 只覆寫本次執行。</p>")
    P.append(h.code("common/src/main/kotlin/tw/com/c_trec/rtmr/fixrtm/scripting/FIXScriptUtilLoad.kt", r"^val scriptRuntime", r"^}", lang="kotlin", notes={
        r"by lazy": "1.12 隨外觀類別初始化；這裡改為 lazy，只有選到 sai 才建立 sai 執行環境與快取。",
        r"UseRtmNormal -> IScriptRuntime.AssertingRuntime": "預設模式不會走到這裡（useOurScripting 為 false）。"}))
    P.append(h.why("<p>sai 0.0.2 是 Java 8 版，" + c("WrapFactory") + " 對每個包裝的物件檢查 " + c("jdk.nashorn.api.scripting.JSObject") + "——Java 17 沒有這個類別，"
                   "於是第一個碰到 Java 物件的腳本就 " + c("NoClassDefFoundError") + "。58 包實測：Load errors 213（194 個是 JSObject、12 個 Program too complex、6 個 Java is not defined、1 個 importPackage 參數是類別），"
                   "另有 1198 種執行期腳本錯誤（全部只記錄，遊戲沒有崩潰）。1.12 的 sai 也沒有 " + c("Java") + " 物件與成員名稱轉接（PORTING.md 2026-11-30）。</p>"))
    P.append(h.how("<p>" + c("rtm-sai") + " 把 sai 中那些 Nashorn 介面類別改指向 RTM 的 Nashorn 15.4。" + c("SaiCompat") + " 在 sai 上重現 Nashorn 路徑的相容行為：WrapFactory 把有舊成員的物件／類別包成 "
                   + c("LegacyJavaObject") + "／" + c("LegacyJavaClass") + "，查找順序是舊名稱表 → MojmapIndex → sai 自己的成員；Java 字串、數字、布林以 JS 原始值交給腳本；提供 Nashorn 的 "
                   + c("Java") + " 物件（type／from／to／extend／isType／isJavaObject／typeName）與 mozilla_compat 的 importPackage／importClass（依匯入順序、第一個符合者勝）。"
                   "太大的腳本（例：EMU3000 render、SuperRailBuilder3）改用 sai 直譯器；執行後 scope 快取預設關閉（" + c("-Dfixrtm.sai.scopeCache=true") + " 才開），因為還原的 scope 不會重做頂層副作用。</p>"))
    P.append(h.code(J + "compat/script/SaiCompat.java", 145, 167, notes={148: "Java 原始值不包裝：typeof s == \"string\"、s === \"x\" 與 Nashorn 相同。", 154: "List／Map 保留 sai 自己的索引與鍵存取。", 162: "有舊 static 成員或（正式版）MC 類別：包成 LegacyJavaClass。"}, title="SaiCompat.WrapFactoryImpl"))
    P.append(h.table(["58 包（PORTING.md 2026-11-30）", "use-rtm-normal", "better-with-nashorn", "cache-with-sai 修正前", "修正後"], [
        ["Load errors", "0", "0", "213", "<b>0</b>"],
        ["腳本錯誤種類", "0", "0", "1198", "<b>0</b>"],
        ["ScriptSelfTest 與 Nashorn 對照", "—", "40/40", "—", "40/40"],
    ], cls="small"))
    MODES = [("use-rtm-normal", "c1"), ("cache-with-sai", "c2"), ("better-with-nashorn", "c3")]
    P.append(h.chart(h.bars("繪製腳本的時間（每個值是一個 session）", "ms／幀", "越低越好", MODES, [
        ("switch_depot", ["4.03／3.91", "13.35／10.63", "3.83"]), ("beitun_depot", ["5.62／5.57", "17.82／15.16", "5.39"]),
        ("station_hibiki", ["4.66／4.55", "9.78／9.98", "3.75"])], delta=False, label_w=90,
        note="兩個值＝兩個 session（淺色延伸＝兩者之差），各 session 的條件不完全相同。"),
        "三種腳本模式的繪製腳本時間：sai 慢 2～3 倍"))
    LM = [("normal", "c1"), ("sai 冷", "c2"), ("sai 熱", "c2"), ("better-with-nashorn", "c3")]

    def lb(title, metric, vals, note=None):
        return h.bars(title, metric, "越低越好", LM, [("58 包", vals)], W=360, label_w=40, delta=False, note=note)
    P.append(h.chart([
        lb("建構時間", "s", ["21.2／19.5", "12.5", "8.1", "16.7"], "normal 為兩次載入。sai 熱＝已有類別快取。"),
        lb("建構執行緒 CPU", "s", ["104.7／87.6", "53.4", "45.4", "60.8"]),
        lb("載入後常駐 heap", "MB", ["2829／2826", "1827", "1809", "2159"]),
    ], "模型包載入（LoadBench，-Xmx10G）：sai 建構時間減半、heap 少約 1 GB", cols=2))
    P.append(h.risk("<p>結論（PORTING.md）：sai 的繪製腳本慢 2～3 倍，但 heap 少約 1 GB、建構時間減半；better-with-nashorn 同等或更快且省記憶體。預設仍是 use-rtm-normal。"
                    "其他風險：Forge 上 sai 沒有實際執行過（只確認建置）；Rhino 分不出讀屬性與呼叫，同名欄位與方法只能當欄位；交還 Java 的 JS 物件是 sai 原生物件。</p>"))

    P.append('<h2 id="sc-version">版本辨識：RTMCore.VERSION 與 RTMR.VERSION</h2>')
    P.append(h.why("<p>許多追加包腳本依 " + c("RTMCore.VERSION") + " 分支（\"1.7.10\"／\"2.4\"／\"KaizPatch\" 等字串比對），移植版刻意走 1.12.2 的分支，所以 " + c("RTMCore.VERSION") +
                   " 維持 1.12.2 RTM 的 \"2.4.24\"。但想用 1.20 名稱或 RTMR 新功能的腳本需要知道自己跑在 RTMR 上。使用者決定（2026-11-30）新增一個只給腳本看的辨識類別，RTM 本身不讀這些值。</p>"))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/RTMR.java", r"^/\*\*", r"^}", notes={
        r"Packages.tw.com.c_trec.rtmr.RTMR.VERSION; \} catch": "在 1.7.10／1.12.2 上這個類別不存在：放在 try 中，取不到即不是 RTMR。",
        r"public static final String VERSION = modVersion\(\);": "RTMR 模組版本（例 \"0.2.3-beta\"），取不到時為 \"unknown\"；RTMCore.RTMR_VERSION 指向同一個值。",
        r"Platform.isFabric\(\) \? \"fabric\" : \"forge\"": "NeoForge 1.20.1 載入 Forge 版，也回報 \"forge\"。"}))
    P.append(h.code("common/src/main/java/jp/ngt/rtm/RTMCore.java", r'public static final String VERSION = "2.4.24";', r"RTMR_VERSION", title="RTMCore（原 RTM 類別）"))
    P.append(h.why("<p>為什麼不直接改 VERSION：依版本字串分支的既有包會因此改走別的路徑（commit 166c3744：RTMCore.VERSION stays 2.4.24 so existing version branches are unchanged）；以新的類別提供辨識，既有包的行為完全不變。</p>", "設計取捨"))

    P.append('<h3 id="sc-persona">每包 KaizPatchX 人格</h3>')
    P.append(h.why("<p>有些包只在 KaizPatchX 上走較完整的分支（E259：煞車段數取自列車設定，9 段而不是 8 段）。使用者決定（2026-11-30）只對指定的包讓腳本讀到 "
                   + c("\"2.4.24 KaizPatchX/1.10.4\"") + "（含 \"2.4\"／\"KaizPatch\"、不含 \"1.7.10\"），其他包與 Java 仍是 \"2.4.24\"；預設只有 E259。</p>", "需求"))
    P.append(h.how("<p>腳本建立時依腳本檔所在的包（fixRTM " + c("FIXFileLoader") + " 讀出它的包，檔名＝rtm.cfg 的識別字）標記它的 global（Nashorn " + c("Global") + "、sai " + c("ScriptScope") +
                   "）；" + c("RTMCore.VERSION") + " 放在舊名稱 static 表（" + c("LegacyMembers.ScriptStatic") + "），每次讀取時問「目前執行的腳本的 global」——better-with-nashorn 一個編譯好的腳本在多個 global 執行，不能在連結時決定。"
                   + c("//include") + " 在引入者的 global 中執行，所以由引入者的包決定。設定：rtm.cfg " + c("Script/kaizPatchXPersonaPacks") + "；「KaizPatchX 相容」畫面（RTM 設定畫面的按鈕）與追加包管理畫面的每包切換，"
                   "只列出腳本有 KaizPatchX 判斷的包（" + c("KaizPatchXPacks") + "）；下次載入追加包時生效；連上伺服器時以伺服器的清單為準（" + c("PacketServerSettings") + "）。</p>"))
    P.append(h.risk("<p>SuperRailBuilderX 的 KaizPatchX 路徑需要 K 1.7.10 的整套軌道編輯 API（" + c("RailProperty") + "、" + c("core.getProperty()") + "、" + c("subRails")
                    + " 等）與另一個路基資料存放處（世界資料 " + c("SRBXRoadbedOwnership_<維度>") + "），尚未實作，SRBX 不在預設清單（PORTING.md「B3 範圍」）。</p>"))

    P.append('<h2 id="sc-errors">腳本錯誤隔離</h2>')
    P.append(h.why("<p>1.12 的繪製腳本錯誤會讓遊戲崩潰；模型建構錯誤會被包成 " + c("ModelConstructingException") + " 寫進當機報告，模型載入永遠不會完成。"
                   "使用者決定（建構 2026-11-11、執行期 2026-11-22，見程式註解）：腳本錯誤只記錄、略過，永不讓遊戲當掉。</p>"))
    P.append(h.how("<p>" + c("ScriptUtil.callSafely") + "／" + c("doScriptIgnoreError") + " 攔下 Throwable（VirtualMachineError 照樣拋出，StackOverflowError 除外），以「腳本名#函式#根本原因訊息」為鍵："
                   "第一次記錄 error 並附堆疊，之後只計數、每 1000 次 warn 一次，回傳 fallback 值。繪製中失敗時 " + c("PartsRenderer#callScript") + " 用 " + c("LegacyGL.snapshot()") + "／"
                   + c("restore()") + " 把未 pop 的矩陣堆疊、attrib、開了頭的 display list 還原。建構失敗的模型由 " + c("ModelPackManager.discardFailedSet") + " 移除並寫入 " + c("PackLoadReport") +
                   "，進世界後聊天欄提示一次。</p>"))
    P.append(h.code("common/src/main/java/jp/ngt/ngtlib/io/ScriptUtil.java", 125, 157, notes={131: "只有 VirtualMachineError（不含 StackOverflowError）照樣拋出。", 149: "鍵：腳本名#函式#根本原因。", 152: "第 1 次 error 附堆疊，之後每 1000 次 warn。"}, title="ScriptUtil：錯誤只報一次（原 NGTLib 類別的移植修改）"))
    P.append(h.code("common/src/main/java/jp/ngt/rtm/render/PartsRenderer.java", 93, 113, notes={96: "只在 render thread 處理 GL 狀態（init() 在建構執行緒上沒有 GL context）。", 99: "呼叫前快照 LegacyGL 狀態。", 111: "失敗時還原。"}, title="PartsRenderer#callScript"))
    P.append(h.test("<p>" + c("ScriptSelfTest") + "：伺服器端案例在 " + c("-Drtm.selftest") + "（所有 runServer 一律帶）時執行，客戶端案例由 traintest 呼叫，含 " + c("scriptErrorContained") +
                    "（traintest 故意放一支錯誤腳本）；同樣的案例在 sai 再跑一次並與 Nashorn 結果逐字比對（" + c("[selftest] SAI OK") + "）。" + c("FixRtmSelfTest") + "：三種模式各 PASS。</p>"))
    return "\n".join(P)
