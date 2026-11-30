# -*- coding: utf-8 -*-
ID = "glossary"
TITLE = "名詞解釋"
APPENDIX = "C"
LEAD = "本文件中反覆出現的名詞與縮寫。"

TERMS = [
    ("RTM／RTMR", "RealTrainMod（NGT-5479）；RealTrainMod:Reborn＝本移植版。"),
    ("K／A（KaizPatchX／AppleExtended）", "1.7.10 的 KaizPatchX 與 1.12.2 的 AppleExtended 是 RTM 的兩個延伸版本；兩者行為不同之處由使用者逐項決定採用哪一邊（PORTING.md「K/A 行為選擇」）。"),
    ("fixRTM", "anatawa12 的 1.12.2 RTM 修正模組（Kotlin），已合併進 RTMR：模型載入、腳本執行環境、快取、權限、當機報告。"),
    ("追加包（模型包）", "RTM 的內容包（zip／jar／資料夾）：JSON 設定、MQO／OBJ／NGTO 模型、貼圖、音效、JavaScript 腳本。"),
    ("Architectury", "讓一份共用程式碼（common）同時建置 Fabric 與 Forge 版的工具組；@ExpectPlatform 由各載入器提供實作。"),
    ("Mixin", "在載入時修改 Minecraft 類別位元組碼的框架；RTMR 對原版的修改全部以 mixin 實作（@Inject、@WrapOperation、@Redirect、@ModifyArg…）。"),
    ("intermediary／SRG／Mojang 名稱", "正式版 Fabric 的類別成員名是 intermediary（class_1657、method_xxxx），Forge 是 SRG（m_xxxxx_、f_xxxxx_），開發環境是 Mojang 名稱；Loom 只重新映射程式碼中的參照，不轉換字串。"),
    ("MCP／SRG 舊名稱", "1.7.10／1.12 時代的名稱：SRG（func_70040_Z、field_70177_z）與 MCP 可讀名稱（getLookVec、rotationYaw）；追加包腳本直接使用它們。"),
    ("Nashorn／dynalink", "JDK 的 JavaScript 引擎（JDK 15 起移除，RTMR 自帶 15.4）；dynalink 是它解析成員存取的連結框架，RTMR 在其中掛上 LegacyMemberLinker。"),
    ("sai", "anatawa12 的 Rhino 分支，fixRTM 的 cache-with-sai 腳本模式把腳本編譯成類別並快取。"),
    ("legacy 區段", "LegacyGL.begin(pose) … end() 之間：1.20 的繪製器呼叫 1.12 程式碼的範圍，原版的 pose 成為模型視圖基準。"),
    ("display list", "OpenGL 1.x 的指令錄製與重播（glNewList／glCallList）；LegacyGL 以操作序列與 GPU 網格模擬。"),
    ("TESR／BER", "1.12 TileEntitySpecialRenderer／1.20 BlockEntityRenderer：方塊實體的繪製器。"),
    ("pass 0／pass 1", "Forge 1.12 的實體繪製道：0＝不透明，1＝半透明（在半透明地形之後、不寫深度）。"),
    ("arena", "LegacyMeshArena：display list 幾何共用一個 VAO 的大型 GPU 緩衝。"),
    ("快速路徑（fastDraw）", "與上一次完整 draw 只差模型視圖、法線矩陣、lightmap 座標與光源方向的 draw，只上傳這些 uniform。"),
    ("合併 draw（Batch）／雙胞胎程式", "累積快速路徑的 draw，以 glMultiDraw*Indirect 一次畫出；雙胞胎程式是只把三個 uniform 改成從 uniform block（gl_DrawIDARB 索引）讀取的 legacy_gl。"),
    ("crossbatch", "不透明的合併 draw 跨方塊實體延續，直到方塊實體迴圈結束或任何其他 GL 使用。"),
    ("flush", "畫掉累積的合併 draw。"),
    ("noflicker", "-Drtm.bench.noflicker：固定 lightmap 的隨機閃爍，使同一視點的截圖能逐像素比較。"),
    ("0 像素差異", "同一 session 內「關／開／關」三張截圖兩兩逐像素相同：RTMR 判定最佳化不改畫面的標準。"),
    ("SUB[n]", "RenderProfiler 的子區段計時（0 道碴、1 靜態 list、2 動態腳本、5 draw 前段、6 uniform、7 glDraw*、11 軌道幾何重算次數、12 區段外 flush）。"),
    ("分岐器核心／一般軌道核心", "TileEntityLargeRailSwitchCore／TileEntityLargeRailCore：一條（組）軌道的繪製與資料所在的方塊實體；分岐器的可動部分每幀由腳本重畫。"),
    ("RailMap／split", "軌道的幾何曲線（Bezier）；split 是取樣段數，RailSampleMemo 依 split 記住取樣。"),
    ("collisionParts", "模型設定中可站立、可碰撞的部件；可站立地板與 1.12 GetCollisionBoxesEvent 的重現都用它。"),
    ("佔位物（placeholder）", "舊世界中 RTM 與 UpToDate 以外的模組內容（以及 RTM 尚未移植的內容）的替身，保留原始資料，之後可透過對照設定或同名還原選項恢復。"),
    ("扁平化（flattening）", "1.13 起「一種方塊／物品一個 ID」；1.12 以 metadata／損傷值區分種類的內容需要轉換。"),
    ("SMP 模型表", "伺服器送給客戶端的模型組名稱清單（多人時客戶端只顯示伺服器有的模型）。"),
    ("自我測試（self test）／串接（chain）", "common/src/dev 中以 -Prtm… 啟動的自動化測試；-PrtmAll 把多個串在同一次啟動。"),
    ("使用者決定", "PORTING.md 記錄的、由專案擁有者逐項做出的行為選擇（日期標於本文）。"),
]


def build(h):
    return h.table(["名詞", "說明"], [["<b>%s</b>" % h.e(t), h.e(d)] for t, d in TERMS], cls="small", widths=["28%", "72%"])
