# -*- coding: utf-8 -*-
ID = "legacygl"
TITLE = "舊式 GL 模擬層（LegacyGL）"
LEAD = ("RTM、NGTLib 與 1.7.10／1.12 追加包腳本全部以 OpenGL 1.x 固定管線（glBegin、glCallList、glTranslate、glEnable(GL_LIGHTING)…）繪製；"
        "Minecraft 1.20 使用 OpenGL 3.2 core profile，這些功能都不存在。ngtlib/renderer/compat 在 core profile 上模擬它們，讓原程式與腳本不必改寫。")

D = "common/src/main/java/tw/com/c_trec/rtmr/ngtlib/renderer/compat/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="gl-why">為什麼需要模擬層</h2>')
    P.append(h.why(
        "<p>1.12 的 Minecraft 跑在相容模式（compatibility profile）的 OpenGL 上，RTM 的模型（" + c("Parts.render") + "、" + c("PolygonModel#renderAll") +
        "）、軌道、號誌、GUI 以及追加包腳本直接呼叫 LWJGL2 的 " + c("GL11") + "：矩陣堆疊、display list、即時模式、固定管線光照、alpha test。"
        "1.20 只有 core profile：沒有固定管線、沒有 display list、沒有矩陣堆疊，所有繪製都必須經過著色器與頂點緩衝。"
        "追加包盤點（PORTING.md，2026-11-10，五個伺服器的 mods 去重 298 包）有 1740 支 JS 腳本，大量直接呼叫 GL11，因此不可能改寫腳本，只能在下層模擬。</p>"))
    P.append(h.how(
        "<p>模擬層把「GL 狀態」保存在 Java 物件裡（" + c("LegacyGL.State") + "、三個矩陣堆疊），把每次繪製轉成一次 " + c("rtm:legacy_gl") +
        " 著色器的 draw：固定管線狀態轉成 " + c("RenderSystem") + " 呼叫與 uniform，幾何上傳成 GPU 緩衝。display list 錄成操作序列，幾何在錄製時就上傳，"
        "重播時以當下的矩陣與狀態畫出，成本接近 1.12 的 " + c("glCallList") + "。</p>"))

    P.append('<h2 id="gl-parts">組成</h2>')
    P.append(h.table(["類別", "替代的 1.12／LWJGL2 API", "說明"], [
        [c("GL11"), c("org.lwjgl.opengl.GL11"), "繼承真正的 LWJGL3 GL11（未模擬的常數與呼叫照常解析），以 LWJGL2 簽名覆寫固定管線函式並轉交 LegacyGL。腳本經類別別名取得它。"],
        [c("LegacyGL"), "固定管線本體", "矩陣堆疊、State、attrib stack、display list、即時模式 Mesh、繪製路徑、GL_SELECT、效能路徑（第 3 章）。"],
        [c("BufferBuilder") + "／" + c("Tessellator") + "／" + c("DefaultVertexFormats"), "1.12 Tessellator", "頂點格式沒有的元素不傳，讓 GL 的「目前值」（如 POSITION_TEX 時的 glColor）照 1.12 套用。"],
        [c("GlStateManager") + "／" + c("OpenGlHelper") + "／" + c("RenderHelper"), "1.12 MCP 類別", "建在 LegacyGL 上；RenderHelper 重現 1.12 的兩盞標準物品光源（0.4 環境光／0.6 漫射）。"],
        [c("Project") + "／" + c("Vector3f") + "／" + c("Keyboard") + "／" + c("Mouse"), "LWJGL2 util／input", "GLU 矩陣、向量、以 GLFW 輪詢的按鍵與滑鼠。"],
        [c("TileEntitySpecialRenderer") + "／" + c("LegacyEntityRenderer"), "1.12 TESR／Render&lt;T&gt;", "在 1.20 BlockEntityRenderer／EntityRenderer 上開一個 legacy 區段，重現 1.12 傳給繪製器的狀態。"],
        [c("LegacyTranslucentPass"), "Forge 1.12 render pass 1", "把半透明第 1 道排到 1.12 在幀中的位置。"],
        [c("BlockEntityCulling"), "（1.20 缺少）", "依渲染包圍盒對 TESR 做視錐剔除。"],
        [c("IrisCompat"), "ShadersMod", "Iris 光影包啟用時改用 Iris 的實體程式畫同一批緩衝。"],
        [c("ListCompiler") + "、" + c("LegacyMeshArena") + "、" + c("GpuMesh"), "display list 的實作", "錄製最佳化、共用 GPU 緩衝。"],
        [c("model/*"), "1.12 ModelBase 系列", "Java 方塊模型（RTM 類別模型、NGTLib MCModel）。"],
    ], cls="small", widths=["30%", "22%", "48%"]))

    P.append('<h2 id="gl-section">legacy 區段：從 1.20 繪製器進入 1.12 程式</h2>')
    P.append("<p>每次原版繪製器呼叫 RTM 時，都包在一個 legacy 區段中：" + c("LegacyGL.begin(pose)") + " 把原版 PoseStack 的姿勢壓入模型視圖堆疊作為基準"
             "（相當於 1.12 在繪製器內 GL 模型視圖的相機相對座標），1.12 程式在其上 glTranslate／glRotate；結束時 " + c("end()") + " 彈出，"
             + c("restoreVanillaState()") + " 把原版預期的 GL 狀態放回。方塊實體的轉接器同時重現 1.12 傳給 TESR 的狀態：</p>")
    P.append(h.code(D + "TileEntitySpecialRenderer.java", r"public final void render\(T te", r"^    }", notes={
        r"Matrix4f base = new Matrix4f": "1.12 的 TESR 收到相對相機的方塊座標 (x, y, z)，模型視圖則是相機變換：先把 pose 平移回相機原點。",
        r"LegacyGL.begin\(base, true\)": "開 legacy 區段；第二個參數標記這是方塊實體區段，可參與跨方塊實體合併（3.6 節）。",
        r"GL11.glAlphaFunc\(GL11.GL_GREATER, 0.1F\)": "1.12 在方塊實體 pass 前設好的固定管線狀態，逐項照做。",
        r"GLHelper.setBrightness\(packedLight\)": "原版算好的合成光照（方塊光／天空光）設成 lightmap 座標。",
        r"LegacyGL.restoreVanillaState": "把深度、cull、blend 等放回原版預期的狀態，避免 1.12 程式留下的狀態影響之後的原版繪製。",
        r"LegacyTranslucentPass.renderOrDefer": "第 1 道（半透明）不在這裡畫，排到 1.12 的時機（2.8 節）。"}))
    P.append(h.code(D + "LegacyGL.java", r"public static void begin\(Matrix4f pose, boolean crossBatch\)", r"^    }", notes={
        r"flushBatch\(3\)": "區段開始前先畫掉累積的合併 draw（3.5 節），除非是可延續的方塊實體區段。",
        r"appliedInSection = false": "其他繪製器可能已用原生 GL 換掉程式（Sodium 地形會 glUseProgram 0），所以每個區段的第一個 draw 完整套用著色器。",
        r"MODELVIEW.push\(new Matrix4f\(pose\)\)": "原版 pose 成為這個區段的模型視圖基準。",
        r"state.light0 = true": "1.12 在實體／方塊實體 pass 前開啟 GL_LIGHT0／1；自訂點光源一定由呼叫者自己關掉。"}, title="LegacyGL#begin"))

    P.append('<h2 id="gl-state">狀態與矩陣</h2>')
    P.append("<p>" + c("LegacyGL.State") + " 是 1.12 固定管線狀態的 Java 版本：目前顏色、GL_TEXTURE_2D、光照、blend 函式、cull、alpha test、深度、polygon offset、colorMask、"
             "lightmap 座標、lightmap texgen（車廂光照漸層）、GL_LIGHT0／1 與四盞點光源、目前法線。" + c("glPushAttrib") + "／" + c("glPopAttrib") +
             " 以 State 的複本實作；" + c("snapshot()") + "／" + c("restore()") + " 讓腳本出錯時能把未 pop 的堆疊與開了頭的 display list 還原（第 5 章「腳本錯誤隔離」）。</p>")
    P.append(h.code(D + "LegacyGL.java", r"static final class State \{", r"float nx, ny, nz = 1.0F;", notes={
        r"int alphaFunc = 0; // shader code": "alpha 比較函式轉成著色器代碼（0 GREATER … 6 NEVER），對應 legacy_gl.fsh。",
        r"boolean lightGen;": "GL_TEXTURE_GEN_S/T（GL_EYE_LINEAR）：RTM 車廂沿車身的光照漸層（K/A 第 3 項「逐節光照漸層」）。",
        r"int pointLights;": "GL_LIGHT4..7：" + c("RenderUtil#enableCustomLighting") + " 的車內點光源。",
        r"float nx, ny, nz = 1.0F;": "GL 目前法線：沒有自己法線的頂點以它打光，與 1.12 相同（黑色電線的白色部分即因此修正，PORTING 2026-11-16）。"}, title="LegacyGL.State（節錄）"))

    P.append('<h2 id="gl-draw">一次 draw 的流程</h2>')
    P.append(h.flow([
        ("GL11.glCallList／Tessellator.draw", "1.12 程式或腳本", "purple"),
        ("LegacyGL.draw(mesh)", "累積的合併 draw 與狀態不符 → 先 flush", "blue"),
        ("固定管線 → RenderSystem", "blend／depth／cull／offset／colorMask、貼圖、lightmap、shader color", "blue"),
        ("剔除與佔位", "包圍盒在視錐外 → 不送；非同步貼圖未完成 → 不畫", "orange"),
        ("Iris？", "光影包覆寫實體程式 → drawIris", "teal"),
        ("快速路徑？", "fastDraw：只差模型視圖等 5 項 → 只上傳這些（或記入 Batch）", "green"),
        ("完整路徑", "設定約 20 個 uniform（法線矩陣、LegacyFlags、alpha、lightmap…）", "blue"),
        ("drawBound", "套用程式（必要時）、上傳變更的 uniform、glDrawArrays／Elements", "blue"),
        ("recordFast", "記下這次的 uniform 輸入，供下一次快速路徑比較", "green"),
    ], "LegacyGL#draw0 的判斷順序（剔除、Iris、快速路徑、完整路徑）", cols=3, bw=215, bh=66))
    P.append(h.code(D + "LegacyGL.java", r"private static void draw0\(GpuMesh vb, int meshFlags\)", r"RenderSystem.setShaderColor\(s.r, s.g, s.b, s.a\);", notes={
        r"if \(selectMode\) \{": "GL_SELECT（滑鼠點選）期間不畫 GPU 幾何，只以 CPU 對即時模式幾何做命中測試（2.10 節）。",
        r"if \(s.blend\) \{": "固定管線狀態逐項轉成 RenderSystem 呼叫；原版的狀態快取會略過沒有變化的設定。",
        r"turnOnLightLayer": "lightmap 綁到第 2 單元；整個 pass 內只在不同時重做。",
        r"RenderSystem.setShaderColor\(s.r": "glColor 成為 ColorModulator（畫完還原）。"}, title="LegacyGL#draw0（前半：固定管線狀態）"))
    P.append(h.code(D + "LegacyGL.java", r"Matrix4f legacyMv = MODELVIEW.peek\(\);", r"flushBatch\(7\);", notes={
        r"if \(PROJECTION.size\(\) > 1\)": "legacy 投影使用中（例：模型選擇 GUI 的 1.12 預覽）：該程式擁有整個模型視圖，不再乘原版的 RenderSystem 模型視圖。",
        r"IrisCompat.pick\(s.blend\)": "Iris 光影包覆寫原版實體程式時，取得要改用的 Iris 程式（2.9 節）。",
        r"boolean placeholder =": "非同步追加包貼圖尚未載入完成時綁的是共用佔位貼圖：這幾幀不畫該網格（第 4 章）。",
        r"outsideFrustum\(vb.bounds\(\)\)": "RenderPerf.cull：8 個角都在同一裁切面外就不送 uniform 與 draw（GPU 本來也會全部裁掉）；腳本照常執行。",
        r"int flagsV = meshFlags": "固定管線狀態壓成 LegacyFlags 位元（光照、貼圖、lightmap 來源、texgen…）。",
        r"if \(fastDraw\(": "快速路徑（3.4 節）：成功就直接返回。"}, title="LegacyGL#draw0（中段：剔除、Iris、快速路徑）"))

    P.append('<h2 id="gl-lists">display list：錄製、編譯、重播</h2>')
    P.append("<p>" + c("glNewList") + " 之後的呼叫不直接執行（GL_COMPILE_AND_EXECUTE 例外），而是錄成結構化的操作（" + c("ListCompiler.Rec") +
             "：op code＋int／float／物件運算元）；其中的幾何在錄製時就上傳成 GPU 網格。" + c("glEndList") + " 時由 " + c("ListCompiler") +
             " 精簡與合併，再編成 op code 陣列，" + c("callList") + " 以直譯迴圈重播。</p>")
    P.append(h.code(D + "LegacyGL.java", r"private static void finish\(DisplayList list, int id\)", r"^    }", notes={
        r"ListCompiler.reduce\(ops\)": "compactlists：刪掉可證明沒有作用的狀態設定（重設同值、在任何讀取前又被覆寫、本來就無效的 glEnable）。",
        r"ListCompiler.merge\(reduced": "merge：相同模型視圖下連續的 QUADS／TRIANGLES draw 合成一個 arena 網格（需 RenderPerf.arena）。",
        r"v.compact = ListCompiler.Program.of": "重播形式：op code＋運算元陣列，不再每個操作一個 lambda。",
        r"if \(m.fallback != null\)": "mergebake（預設關）跨模型視圖合併時，保留未合併的版本供在其他 matrix mode 呼叫時使用。"}, title="LegacyGL#finish（glEndList）"))
    P.append(h.code(D + "LegacyGL.java", r"public static void callList\(int id\)", r"^    }", notes={
        r"recording.rec.add\(Rec.i\(ListCompiler.CALL_LIST": "在錄製另一個 list 時呼叫：錄成巢狀呼叫（同 GL）。",
        r"if \(v.fallback != null && matrixMode != GL11.GL_MODELVIEW\)": "合併過模型視圖操作的 list 若在別的 matrix mode 被呼叫，改跑保留的原始操作。"}, title="LegacyGL#callList"))
    P.append(h.result("<p>PORTING.md「Display list 合併與精簡重播」（2026-11-22）：compactlists 刪掉約 6 成的 op（modeltest 結束時 2717 → 1107）；"
                      "RTM 自己的 list 幾乎都只有 1 個 draw，可合併的主要是自編 list、同矩陣多次 draw 的包腳本（自測 samematrix：200 次呼叫 4.6 → 2.8 ms）。"
                      + c("ListMergeSelfTest") + " 在同一幀把兩種設定編出的 list 畫進兩個離屏 target 逐像素比對，9 種情形全部 0 像素差異；"
                      "開 mergebake 時 5 種有 1–14 個像素不同（邊緣與共面 z 判定），所以 mergebake 預設關閉。</p>"))

    P.append('<h2 id="gl-shader">rtm:legacy_gl 著色器</h2>')
    P.append("<p>頂點格式是原版的 NEW_ENTITY（位置、顏色、UV、overlay、lightmap、法線），所以同一份緩衝也能交給原版／Iris 的實體程式畫。"
             "片段著色器重現貼圖×頂點色×glColor、alpha test（含 1.12 的 8 位元精度）、lightmap（uniform、每頂點或 texgen 表）與霧：</p>")
    P.append(h.code("common/src/main/resources/assets/rtm/shaders/core/legacy_gl.fsh", r"void main\(\) \{", r"^}", lang="glsl", notes={
        r"vec4 color = \(LegacyFlags & 4\)": "LegacyFlags 位元 4＝GL_TEXTURE_2D 開啟。",
        r"float a = floor\(color.a \* 255.0 \+ 0.5\)": "以 8 位元精度比較 alpha：內插出的 1.0 在著色器中可能是 0.99999994，曾讓車輛第 0 pass 的 glAlphaFunc(GL_EQUAL, 1.0) 隨機丟掉像素。",
        r"if \(\(LegacyFlags & 48\) == 32\)": "lightmap texgen：沿車身取樣的光照表，在片段中內插（大面上的燈光位置不會滑動）。",
        r"linear_fog": "原版的線性霧。"}))

    P.append('<h2 id="gl-arena">GPU 儲存：GpuMesh、LegacyMeshArena、串流緩衝</h2>')
    P.append("<p>" + c("GpuMesh") + " 是繪製用幾何的介面，可以是原版 " + c("VertexBuffer") + "（每個網格一個 VAO），或 " + c("LegacyMeshArena") +
             " 大緩衝中的一段。高面數列車每節車每幀有數百個小網格，每次切換 VAO 的驅動成本與繪製本身相當；arena 把 NEW_ENTITY、循序索引的網格放進共用一個 VAO 的大緩衝"
             "（32 MiB chunk），以 " + c("glDrawArrays(mode, first, n)") + " 或 quad 時以原版共用 quad 索引＋" + c("glDrawElementsBaseVertex") + " 繪製，"
             "VAO 只在不是目前綁定時才綁（" + c("GlStateManagerVaoMixin") + " 記錄目前的 VAO）。即時模式幾何寫進串流緩衝（滿了才 orphan）。</p>")
    P.append(h.code(D + "LegacyMeshArena.java", r"^/\*\*", r"^final class LegacyMeshArena"))
    P.append(h.note("<p>list 刪除時 arena 範圍歸還（first-fit＋合併），chunk 本身不釋放。合併 draw（3.5 節）還可能指向即將歸還的範圍，所以 "
                    + c("Range#close") + " 先畫掉累積的 draw。Iris 擴充頂點格式等不符合條件的網格照舊用 VertexBuffer。</p>"))

    P.append('<h2 id="gl-translucent">半透明第 1 道（LegacyTranslucentPass）</h2>')
    P.append(h.why("<p>使用者回報（2026-11-12，TR-EMU800）：車底假陰影（AlphaBlend 材質）下方的軌道消失、車窗後的月台門看不到。"
                   "1.12 Forge 的順序是：實心地形 → 實體 pass 0（車輛、實體、TESR）→ 粒子 → 半透明地形 → 實體 pass 1（blend、alpha GREATER 0.1、<b>不寫深度</b>）。"
                   "移植版原本在每個 render 呼叫中緊接 pass 0 就畫 pass 1，而 1.20 先畫實體再畫方塊實體，車輛的 pass 1 又開著深度寫入，於是之後的軌道、方塊實體、半透明地形都被擋住。</p>"))
    P.append(h.how("<p>各轉接器（" + c("RenderVehicleBase") + "、" + c("RenderTrolley") + "、" + c("LegacyEntityRenderer") + "、" + c("TileEntitySpecialRenderer") +
                   "）只畫 pass 0，pass 1 交給 " + c("renderOrDefer") + "：繪製世界期間排入佇列（保存自己的 pose 與 packedLight），在 " + c("WorldRenderEvents.AFTER_TRANSLUCENT") +
                   "（方塊實體、半透明地形、粒子之後，雲之前＝1.12 pass 1 的位置）依 GLOBAL（車輛）→ ENTITY → BLOCK_ENTITY 的順序以 1.12 pass 1 的乾淨狀態畫出；"
                   "世界繪製之外（GUI、物品預覽）立即畫。Iris 陰影 pass 中半透明零件不投影。</p>"))
    P.append(h.code(D + "LegacyTranslucentPass.java", r"public static void init\(\)", r"^    }", title="AFTER_TRANSLUCENT 掛點"))
    P.append(h.note("<p>與 1.12 的差異（使用者 2026-11-12 決定維持）：1.12 在 pass 1 各呼叫之間只重設 lightmap 與顏色，其餘狀態會從前一個渲染器漏過來"
                    "（例：某些渲染器結尾的 glDepthMask(true) 讓之後的 pass 1 全部寫深度）；移植版每一筆都從乾淨的 pass 1 狀態開始，所以玻璃後面的燈光看得到。</p>"))

    P.append('<h2 id="gl-culling">方塊實體剔除與全域方塊實體</h2>')
    P.append("<p>1.20 沒有逐方塊實體的視錐測試，1.12 TESR 也只用距離判斷。" + c("BlockEntityCulling") + " 以 " + c("WorldRenderEvents.AFTER_SETUP") +
             " 取得的視錐測試渲染包圍盒；範圍超出原點 16³ 區段者改為全域方塊實體（" + c("shouldRenderOffScreen") + "），每幀只畫一次（1.20 原本會畫兩次）。"
             "範圍快取在 " + c("TileEntityCustom") + "，每 20 tick 與載入時重算。" + c("-Drtm.cullmode=1.12") + " 可切回 1.12 規則。</p>")
    P.append(h.table(["偏離 1.12 之處（使用者同意 2026-11-11）", "理由"], [
        ["機械／裝飾物原本只在原點區段可見時畫 → 範圍超出區段者改全域", "大型模型本體在畫面內、原點區段在畫面外時不會消失"],
        ["TileEntityLight 的無限範圍 → 用模型範圍", "可以正常剔除"],
        ["Machine／CrossingGate／Ornament 的範圍依實際渲染變換（旋轉、縮放、偏移、模型幾何）", "1.12 的範圍未轉換，會誤剔"],
        ["全域方塊實體不重複繪製", "1.20 畫兩次"],
    ], cls="small", widths=["60%", "40%"]))
    P.append("<p>電車線（2026-11-15 使用者規則「只受描繪距離限制」）：1.20 的全域方塊實體清單只在區段<b>編譯</b>時更新，未進過畫面的區段裡的礙子不在清單上；"
             "AppleExtended 的 " + c("TileEntityConnectorBase#getRenderBoundingBox") + " 又只有 ±32／±16 格。修正為框改 INFINITE（＝KaizPatchX），並在 "
             + c("AFTER_ENTITIES") + " 補畫本幀尚未測試過的已載入接點（距離判斷照舊）。PORTING.md 記錄的粗測：機廠道岔 20.3 → 30.8 fps、台鐵架空線 297 → 325 fps（剔除，2026-11-11）。</p>")

    P.append('<h2 id="gl-iris">Iris 光影包</h2>')
    P.append(h.why("<p>Iris 啟用光影包時會鎖住非 Iris 程式的顏色／深度寫入；" + c("rtm:legacy_gl") + " 一經 apply 整幀都寫不進去，畫面只剩天空色（PORTING.md 2026-11-14）。</p>"))
    P.append(h.how("<p>" + c("IrisCompat") + " 以反射偵測 Iris（不需編譯期依賴；Forge 上以 API 類別檔判斷）。Iris 覆寫原版程式時，" + c("LegacyGL.drawIris") +
                   " 改用 Iris 的 " + c("rendertype_entity_cutout_no_cull") + "（blend 時 " + c("entity_translucent") + "）畫同一批 NEW_ENTITY 緩衝："
                   "ModelViewMat 帶完整 legacy 變換、沒有逐頂點亮度的網格以常數頂點屬性給 lightmap、apply 前把 Iris 的 alpha test 參考值換成 legacy 狀態、"
                   "GL_TEXTURE_2D 關閉時綁 1×1 白貼圖。光影包的陰影扭曲在大面上會彎曲，所以 Iris 載入時把 QUADS／TRIANGLES 細分成邊長 ≤ 1 的小面"
                   "（" + c("-Drtm.iris.subdivideLength") + "）。同一區段內同一 Iris 程式只完整 apply 一次（快速路徑）。</p>"))
    P.append(h.chart(h.bars("各視點的 fps（RenderBench，正式 jar，1920×1080，視距 12）", "fps", "越高越好",
                            [("Sodium", "c1"), ("Iris 未開光影", "c2"), ("光影：快速路徑", "c3"), ("光影：每次完整 apply", "c4")], [
                                ("station_hibiki", ["53.9", "57.9", "30.0", "17.0"]),
                                ("mrt_viaduct_station", ["227.7", "286.6", "99.6", "70.9"]),
                                ("switch_depot（約 2.8 萬 RTM 方塊實體）", ["161.0", "162.5", "132.2", "13.9"]),
                                ("station_yuzumi_train", ["316.6", "353.9", "156.8", "90.7"])], delta=False, label_w=130),
                     "Iris 光影包：四種設定的 fps。第三條（快速路徑，目前的做法）與第四條（每次完整 apply）的差在方塊實體多的 switch_depot 最大：132.2 對 13.9 fps"))
    P.append("<p class='small muted'>數字取自 PORTING.md「Iris 光影包」（2026-11-14，Sodium 0.5.8／Iris 1.7.2／Complementary Reimagined r5.7.1）。</p>")
    P.append(h.risk("<p>光影包下光照全由光影包計算：車內點光源、光照漸層、AppleExtended 的螢幕空間頭燈不生效；alpha test 只對應 GREATER／GEQUAL／EQUAL；半透明零件不投影；"
                    "陰影 pass 會再畫一次 RTM 實體與方塊實體。跨方塊實體合併（第 3 章）在光影包使用中不跨區段。</p>"))

    P.append('<h2 id="gl-select">GL_SELECT 點選與深度緩衝</h2>')
    P.append("<p>標記錨點拖曳與世界內 InternalGUI 按鈕用 1.12 的 GL_SELECT。LegacyGL 在 CPU 上模擬：選取模式中即時幾何不畫，每個圖元轉到裁切空間並對點選範圍裁切，"
             "留下的就是名稱堆疊頂端名稱的命中，命中紀錄的格式與 GL 相同。限制：只有 GPU 的幾何（display list、static mesh）在點選時不畫也不測試（RTM 只用即時幾何點選）。</p>")
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/mixin/client/RenderTargetDepthMixin.java", r"^/\*\*", r"^}", notes={
        r"internalFormat == GL_DEPTH_COMPONENT \?": "只改「未指定大小」的深度格式；顏色貼圖與 Forge 帶 stencil 的 GL_DEPTH32F_STENCIL8 不變。"}, title="RenderTargetDepthMixin（2026-11-29）"))
    P.append(h.why("<p>1.12 的 Framebuffer 要求 24 位元深度；1.20 以未指定大小的 " + c("GL_DEPTH_COMPONENT") + " 配置，位元數由驅動決定。"
                   "有的驅動給得較少，遠處車內的座椅（車體內側數公分）就會透出車體。開發用 " + c("-PrtmDepthinfo") + "（" + c("DepthInfoCheck") + "）記錄實際取得的格式與位元數。</p>", "深度緩衝"))

    P.append('<h2 id="gl-tests">測試</h2>')
    P.append(h.table(["測試", "啟動", "驗證內容"], [
        [c("ClientRenderSelfTest"), c("-PrtmClienttest") + "（預設的 runClient）", "以 display list 與立即模式兩種方式在玩家面前繪製追加包 MQO 模型並截圖"],
        [c("ListMergeSelfTest"), c("-Drtm.clienttest.listmerge=true"), "合併／精簡前後的 list 在同一幀畫進兩個離屏 target 逐像素比對"],
        [c("CullRenderSelfTest"), c("-PrtmCulltest"), "原點在畫面外、本體延伸進畫面的大型機器、長軌道、列車與電車線不被錯誤剔除"],
        [c("LegacyVertexCheck"), "隨 clienttest", "LegacyVertexSink 與元素鏈寫出相同位元組"],
        [c("ModelRenderSelfTest") + "／" + c("OrnamentRenderSelfTest") + "／" + c("MediaRenderSelfTest"), c("-PrtmModeltest") + " 等", "Java 類別模型、NGTO、裝飾物、媒體螢幕的繪製"],
        ["Iris 截圖", c("-PrtmIristest"), "光影包下 traintest 場景（Iris／Sodium jar 與光影包需手動放入 run/）"],
    ], cls="small", widths=["30%", "28%", "42%"]))
    return "\n".join(P)
