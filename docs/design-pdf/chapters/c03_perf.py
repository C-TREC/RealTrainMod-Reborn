# -*- coding: utf-8 -*-
ID = "perf"
TITLE = "繪製效能"
LEAD = ("模擬層讓 1.12 程式能畫，但每次 glCallList 都從驅動內的 display list 變成一次模擬的 draw（狀態轉換、uniform 比較上傳、glDrawArrays）。"
        "本章整理 2026-11-14 到 11-30 的效能工作：每一項都「畫面不變」、可用開關關閉對照，並以同一 session 的 A/B 與逐像素截圖驗證。")

D = "common/src/main/java/tw/com/c_trec/rtmr/ngtlib/renderer/compat/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="pf-method">量測方法與驗證原則</h2>')
    P.append("<p>使用者的原則是「最佳化＝行為等價」：任何會改變畫面或遊戲語意的做法都只列為提案，等使用者決定。實作上每一項最佳化都：</p>")
    P.append(h.ol([
        "有一個 " + c("-Drtm.perf.<名稱>=false") + " 開關（" + c("RenderPerf") + "），可在執行中由基準工具切換；",
        "在<b>同一個 session</b> 內輪流量測關／開（各 5–10 秒 × 2–3 輪），避免跨啟動的雜訊；",
        "以 " + c("-Drtm.bench.noflicker=true") + "（" + c("LightTextureBenchMixin") + "：把原版 lightmap 的隨機閃爍固定為 0）讓同一視點的截圖能逐像素比較，"
        "以「關／開／關」三張兩兩 0 像素差異作為畫面相同的證據；",
        "另跑自我測試串接（clienttest＋listmerge、railtest、traintest、ornamenttest、wirerendertest）確認沒有錯誤。",
    ]))
    P.append(h.table(["工具", "啟動", "量什麼"], [
        [c("RenderProfiler"), c("-Drtm.renderprofile=true") + "（" + c("rtm.renderprofile.gpu=false") + " 只量 CPU）", "每幀 RTM 舊式區段的 CPU／GPU 時間、子區段 SUB（0 道碴、1 靜態 list、2 動態腳本、5 draw 前段、6 drawBound 的 uniform、7 glDraw*、11 軌道幾何重算次數、12 區段外的 flush）、各方塊實體類別"],
        [c("RenderBench") + "（dev）", c("-PrtmBench -PrtmWorld=<存檔>"), "固定設定與視點，記錄幀間時間；" + c("rtm.bench.modes") + " 同 session A/B；每模式截圖"],
        [c("BenchProf") + "（dev）", "隨 RenderBench", "以模式的錄製區間彙整 RenderProfiler：fast draw、合併 draw、flush 原因、跨區段失敗原因、census"],
        [c("HighPolyBench") + "（dev）", c("-Drtm.hpbench=true"), "平行軌道上放高面數列車，各視點各模式量測並截圖"],
        [c("LoadBench") + "（dev）", c("-Drtm.loadbench=true"), "模型包載入時間、執行緒 CPU、常駐堆積（第 4 章）"],
    ], cls="small", widths=["20%", "30%", "50%"]))
    P.append(h.code(D + "RenderPerf.java", r"private static final String\[\] NAMES", r"default -> throw", notes={
        r'String\[\] NAMES': "applyMode 認得的開關；crossgroup 與 mergebake 不在預設集合（會改變少數像素）。",
        r'"MODE@a@b"': "例：" + c("opt@crossgroup") + "＝全開再加上預設關閉的 crossgroup。",
        r'boolean all = !mode.startsWith\("base"\)': c("base") + "＝全部關（最佳化之前的程式路徑），" + c("opt") + "＝全開，" + c("opt-a+b") + "＝除 a、b 外全開，" + c("only-a") + "＝只開 a。",
        r'case "railsamples"': "軌道取樣記憶與軌道幾何快取不在 compat 套件，但也由這裡切換。"}, title="RenderPerf#applyMode：基準工具切換開關"))

    P.append('<h2 id="pf-switches">開關一覽</h2>')
    P.append(h.table(["開關（-Drtm.perf.…）", "預設", "加入", "內容"], [
        [c("arena"), "開", "11-14", "display list 幾何放進共用 VAO 的大緩衝（LegacyMeshArena）；編譯 list 時決定"],
        [c("drawpath"), "開", "11-14", "list 以陣列表查、uniform 依 shader 快取、sampler 只在貼圖綁定變化後重綁"],
        [c("cull"), "開", "11-14", "包圍盒完全在視錐外的 list／static mesh 不送出（腳本照常執行）"],
        [c("stream"), "開", "11-14", "即時幾何寫進串流緩衝，不再每次 glBufferData＋3 次 VAO 綁定"],
        [c("uniforms"), "開", "11-15", "已套用程式的 uniform 以陣列記錄上傳值；dirty 旗標為 false 者略過比較"],
        [c("railTicker"), "開", "11-15", "軌道方塊不掛原版 ticker（RailBaseTicking），用戶端只處理未完成設定者"],
        [c("merge") + "／" + c("compactlists"), "開", "11-22", "display list 合併連續 draw、刪除無效狀態設定、op code 重播"],
        [c("mergebake"), "<b>關</b>", "11-22", "跨模型視圖合併（頂點烘焙）：少數邊緣／共面像素不同"],
        [c("applyonce"), "開", "11-28", "區段開始時若期間沒有其他程式被套用，不做完整 ShaderInstance#apply"],
        [c("modelcache"), "開", "11-28", "display list 外的 PolygonModel#renderAll（電線）錄成 list 重播（ModelListCache）"],
        [c("railsamples"), "開", "11-30", "RailMap 取樣記憶（RailSampleMemo）"],
        [c("railgeom"), "開", "11-30", "軌道靜態幾何快取（RailGeometryCache）"],
        [c("fastdraw"), "開", "11-30", "重複 draw 只上傳模型視圖、法線矩陣、lightmap 座標與光源方向"],
        [c("batch"), "開", "11-30", "依序合併 draw：glMultiDraw*Indirect＋雙胞胎程式（需 GL 擴充）；" + c("rtm.perf.batch.min") + " 門檻預設 16"],
        [c("crossbatch"), "開", "11-30", "不透明的合併 draw 跨方塊實體延續"],
        [c("instanced"), "<b>關</b>", "11-30", "沒有 multi draw indirect 時（macOS）以 instanced draw 合併；Mac 實測較慢，實驗性。值來自 rtm.cfg Render/instancedBatchFallback"],
        [c("railthrottle"), "開", "11-30", "遠處軌道腳本的錄製／重播（核准的行為變更 C）；值與 crossbatch 一樣來自 rtm.cfg Render（3.8 節），-D 屬性優先"],
        [c("crossgroup"), "<b>關</b>", "11-30", "跨方塊實體時依狀態／貼圖分組：深度完全相同處的像素可能不同"],
    ], cls="small", widths=["22%", "8%", "9%", "61%"]))
    P.append("<p class='small muted'>日期為 PORTING.md 或 commit 的日期（2026 年）。LegacyVertexSink（逐頂點一次寫入）沒有開關：它寫出的位元組與元素鏈相同，以 " + c("LegacyVertexCheck") + " 逐位元組驗證。</p>")

    P.append('<h2 id="pf-highpoly">高面數列車（2026-11-14）與軌道（2026-11-15）</h2>')
    P.append(h.why("<p>500系 8 節（每節 MQO 9–13 MB）的基準：幀 5–7 ms 中 RTM 約 4–5 ms，GPU 約 2 ms，CPU 受限。繪製腳本約佔 render thread 45%，其中一半是 "
                   + c("LegacyGL.draw") + "：" + c("glDrawElements") + " 與每個網格各自的 VAO 綁定（" + c("glBindVertexArray") + " 約 11%）、逐次 uniform／sampler 設定、HashMap 查 list。"
                   "callList 每幀約 1 萬次，84% 是目前材質沒有幾何的空 list。（PORTING.md「高面數列車的繪製 FPS」）</p>"))
    BO = [("base", "before"), ("opt", "after")]
    VIEWS = ["close", "long", "cab", "interior", "side"]

    def hp(title, base, opt, deltas):
        return h.bars(title, "平均 fps", "越高越好", BO, [(v, [b, o], d) for v, b, o, d in zip(VIEWS, base, opt, deltas)], W=360, label_w=58)
    P.append(h.chart([
        hp("500系 8 節，原版", ["188", "157", "186", "158", "159"], ["221", "189", "278", "191", "239"], ["+18%", "+21%", "+50%", "+20%", "+51%"]),
        hp("500系 8 節，Sodium 0.5.8", ["215", "178", "213", "176", "180"], ["255", "222", "331", "216", "276"], ["+18%", "+25%", "+55%", "+23%", "+54%"]),
        hp("E001 10 節，原版（刻度不同）", ["747", "557", "959", "815", "795"], ["841", "674", "1348", "955", "1215"], ["+13%", "+21%", "+41%", "+17%", "+53%"]),
    ], "高面數列車：base（最佳化前，淺色斜線）→ opt（arena＋drawpath＋cull＋stream，深色）的平均 fps；右側為增幅。三張圖各自的刻度不同，E001 的 fps 約為 500系的 4–5 倍", cols=2))
    P.append("<p class='small muted'>arena＋drawpath＋cull＋stream；同一 session 交替 base／opt，各 5 秒 ×3 輪取第 2、3 輪平均。HighPolyBench 17 個視點 base 與 opt 0 像素差異。</p>")
    UO = [("opt-uniforms", "before"), ("opt", "after")]
    P.append(h.chart([
        h.bars("fps（原版／Sodium 0.5.8）", "fps", "越高越好", UO, [
            ("switch_depot\n原版", ["161.6", "180.5"], "+12%"), ("switch_depot\nSodium", ["136.9", "152.2"], "+11%"),
            ("yuzumi_train\n原版", ["249", "257"]), ("yuzumi_train\nSodium", ["297", "315"]),
            ("mrt_viaduct\n原版", ["169", "173"])], W=360, label_w=84),
        h.bars("RTM CPU 時間（原版）", "ms／幀", "越低越好", UO, [
            ("switch_depot", ["4.79", "4.08"]), ("yuzumi_train", ["0.75", "0.74"]), ("mrt_viaduct", ["0.84", "0.82"])], W=360, label_w=80,
            note="mrt_viaduct_station 未量 Sodium。yuzumi_train＝station_yuzumi_train。"),
    ], "軌道多的視點（2026-11-15）：opt-uniforms（只關 uniforms）→ opt（全開）。左：fps；右：RTM 繪製的 CPU 時間", cols=2))
    P.append("<p>軌道 ticker（" + c("RailBaseTicking") + "）：switch_depot（2.8 萬個 RTM 方塊實體）用戶端 tick 2.8–3.1 → 1.2 ms、整合伺服器 mspt 4.9–5.7 → 2.0–2.2 ms。"
             "1.12 的 " + c("update()") + " 在伺服器什麼都不做、用戶端只在第一次找到核心時設定一次，所以未完成設定的基座放進小清單，在 " + c("Level#tickBlockEntities") +
             " 開頭（" + c("LevelRailBaseTickMixin") + "）以原版 ticker 相同的條件處理完就移出。</p>")

    P.append('<h2 id="pf-1128">逐頂點寫入、applyonce、電線 list 快取（2026-11-28）</h2>')
    P.append(h.table(["變更", "原因", "結果（commit 訊息記錄的量測）"], [
        [c("LegacyVertexSink") + "＋" + c("BufferBuilderLegacyVertexMixin"), "即時幾何的元素鏈每個頂點每個元素都在 ImmutableMap 查格式元素；鐵路標誌與電線在某些車站佔 render thread 一半以上", "station_hibiki 56.5 → 70.1 fps；20000 個隨機／邊界頂點 0 個不同位元組"],
        [c("RenderPerf.applyonce"), "每個方塊實體區段開頭的完整 ShaderInstance#apply（station_hibiki 每幀約 3000 次 draw 的大宗）", "per-draw setup 2.4 → 1.4 ms／幀；7 個視點同 session A/B +7～+21% fps，截圖相同"],
        [c("ModelListCache") + "（" + c("RenderPerf.modelcache") + "）", "電線每段每幀以即時模式畫一次模型（1.12 亦然）", "station_hibiki +19～+28%、beitun_depot +10%，截圖相同"],
        [c("NGTUtil.getField") + " 等反射快取、" + c("PackedGeometry.pack") + " 不裝箱", "反射查找與 Integer 裝箱", "幾何傾印 4627 組全同；建構執行緒 CPU 116.5 → 110 s"],
    ], cls="small", widths=["26%", "40%", "34%"]))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/mixin/client/BufferBuilderLegacyVertexMixin.java", r"public boolean rtm\$vertexNewEntity", r"^    }", notes={
        r"if \(!this.fullFormat": "只在 NEW_ENTITY、本頂點尚未寫入任何元素、沒有預設顏色時接手；否則回傳 false 走原本的元素鏈。",
        r"this.putByte\(12, \(byte\) r\)": "顏色以呼叫端給的 0–255 整數寫入（原版的批次方法收 float，int→float→int 可能改值）。",
        r"normalIntValue\(nx\)": "法線用原版同一個轉換函式。",
        r"this.nextElementByte \+= 36": "NEW_ENTITY 一個頂點 36 位元組；padding 位元組兩邊都不寫。"}))
    P.append(h.code(D + "ModelListCache.java", r"public static boolean render\(PolygonModel model, boolean smoothing\)", r"^    }", notes={
        r"LegacyGL.isRecording\(\) \|\| LegacyGL.isSelectMode\(\)": "正在編譯 list（draw 照舊內嵌在那個 list）或 GL_SELECT 點選中：不快取。",
        r"PackedGeometry.FaceList": "只有全部群組都已打包（PackedGeometry）的模型；否則永遠不快取。",
        r"LegacyGL.newList\(id, GL11.GL_COMPILE\)": "第一次：把 tessellateAndDraw 錄成 list（平滑與否各一份）。",
        r"LegacyGL.callList\(id\)": "之後直接重播；LegacyGL 以當下的貼圖、顏色、lightmap 與矩陣畫，與即時繪製相同。"}))

    P.append('<h2 id="pf-rail">分岐器：RailMap 取樣記憶與軌道幾何快取（2026-11-30）</h2>')
    P.append(h.why("<p>分岐器核心每幀比一般軌道貴約 40 倍：一般軌道是 1 個快取的 display list，分岐器的可動部分每幀由包腳本（內建 " + c("LibRenderRail.js") +
                   " 的 " + c("renderRailDynamic2") + " → " + c("renderRailMapDynamic") + "）每半格一段、每段 2–3 次 " + c("Parts.render") + " 重畫。"
                   "switch_depot 的 22 個分岐器每幀約 5300 次 callList／draw、6.3 ms。1.12 AE 與 1.7.10 K 做的事相同；差別是每次 callList 的成本（1.12 在驅動內），"
                   "約一半時間在模擬的 draw，另一半是 Nashorn 與 RailMap 計算（" + c("BezierCurve#getSlope") + " 的 atan2）。（PORTING.md「分岐器（轉轍器）繪製效能」）</p>"))
    P.append(h.how("<p><b>RailSampleMemo</b>：在用戶端 render thread 上，" + c("RailMapBasic") + "／" + c("RailMapSwitch") + " 的 " + c("getRailPos／Height／Yaw／Pitch／Roll(split, index)") +
                   " 依 split 記住第一次算出的值（同一段程式、同一個 double／float），之後直接回傳；" + c("getRailPos") + " 仍每次回傳新陣列。每次使用前比對所有輸入"
                   "（線段物件、起終點 posY、cant 各值的位元），變了就清掉。每個 RailMap 最多 4 種 split，全部合計最多 262144 個取樣（約 10 MB），閒置 200 tick 者在預算滿時或每 600 tick 釋放。"
                   "<br><b>RailGeometryCache</b>：" + c("RailPartsRendererBase#createRailGeometry") + " 在要求重繪時每幀算 2–3 次，而光照未就緒的軌道每幀都要求重繪（K 相同）；"
                   "結果改存在軌道核心，鍵（核心座標、railPositions[0]、minimumSplit／endOffset、各 RailMap 及其線段與 RailPosition 的值）不變就沿用。</p>"))
    P.append(h.code("common/src/main/java/jp/ngt/rtm/rail/util/RailMapBasic.java", r"public float getRailYaw\(int par1, int par2\)", r"^    }", notes={
        r"this.memoSplit\(par1, par2\)": "取得這個 split 的取樣表；不適用（非 render thread、split 超過 4096、預算用完）時為 null。",
        r"m.yaw\[par2\] = this.railYaw": "第一次：照原本的計算算出並存起來。",
        r"return this.railYaw\(par1, par2\);": "不記憶時照原本計算。"}, title="RailMapBasic#getRailYaw（原 RTM 類別的移植修改）"))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/rail/RailSampleMemo.java", r"public boolean matches\(Object lineH", r"^    }", notes={
        r"Double.doubleToRawLongBits\(startY\)": "以位元比較數值輸入：只要計算的輸入完全相同，第一次算出的結果就是之後每一次的結果。",
        r"this.lineH == lineH && this.lineV == lineV": "線段以物件同一性比較（RailMap 換線時是新物件）。",
        r"this.clear\(\);": "任一輸入不同：清掉全部取樣並接收新的輸入。"}))
    P.append(h.code("common/src/main/java/jp/ngt/rtm/rail/util/RailMapBasic.java", r"private RailSampleMemo.Split memoSplit\(int split, int index\)", r"^    }", notes={
        r"RailSampleMemo.active\(\)": "只在開關開啟且在 render thread 上；伺服器與其他執行緒照舊計算。"}, title="RailMapBasic#memoSplit（原 RTM 類別的移植修改）"))
    P.append(h.result("<p>軌道幾何快取：beitun_depot 平時每幀 65 次重算（光照未就緒的軌道）→ 0 次，靜態部分（SUB[1]）1.11–1.12 → 0.79 ms；switch_depot 平時 0 次（無差別）。"
                      "畫面 0 像素差異（switch_depot、beitun_depot、railtest 分岐器視點，關／開／關，兩次 session）。取樣記憶單獨：switch_depot 分岐器 5.41 → 5.30 ms（−2%）。</p>"))

    P.append('<h2 id="pf-fast">重複 draw 的快速路徑（fastDraw）</h2>')
    P.append(h.how("<p>分岐器等腳本每個方塊實體重播數百個小 list，相鄰 draw 之間通常只有模型視圖（與法線矩陣）、lightmap 座標不同；完整路徑每次都對約 20 個 uniform 做 set 再逐一比較。"
                   "快速路徑在上一個完整 draw 之後記下所有 uniform 的<b>輸入</b>（" + c("recordFast") + "），下一個 draw 若同一個 shader、仍是目前的 GL 程式、同一個區段內已套用過，"
                   "且所有輸入逐值相同，就只設定並比較上傳 ModelViewMat、LegacyNormalMat、LegacyLightUV、Light0／1_Direction 五個。不依賴「狀態變更計數」，每次都直接比較值；"
                   "上傳到 GL 的值與時機與完整路徑相同。</p>"))
    P.append(h.code(D + "LegacyGL.java", r"private static boolean fastInputsEqual\(", r"^    }", notes={
        r"if \(flagsV != fastFlags": "LegacyFlags、光源遮罩、alpha 參考值與函式。",
        r"RenderSystem.getShaderColor\(\);": "shader 顏色、霧顏色以位元比較。",
        r"RenderSystem.getShaderGlintAlpha": "glint、霧起點／終點／形狀、遊戲時間。",
        r"FAST_TEXMAT.equals\(TEXTURE.peek\(\)\)": "視窗大小、legacy 貼圖矩陣、投影、RenderSystem 貼圖矩陣、反視角旋轉。"}, title="快速路徑的輸入比較"))
    P.append(h.code(D + "LegacyGL.java", r"// the values the full way sets for these five", r"vaoBound = true; // beginDepth > 0", notes={
        r"if \(!current\) \{": "跨區段入口（crossbatch）：這個區段還沒套用過程式，只能記入合併批次，不能直接畫。",
        r"if \(Batch.tryAppend\(vb, s, sh, false\)\) return true;": "能合併就記錄下來（3.6 節），不畫。",
        r"RenderSystem.setupShaderLights\(sh\)": "光源方向與完整路徑同樣設定；",
        r"rtm\$isDirty\(\)": "只有 dirty 且值與上次上傳不同的 uniform 才 upload。",
        r"vb.draw\(\);": "glDrawArrays／Elements。"}, title="LegacyGL#fastDraw（後半）"))
    SEG = [("分岐器核心", "c1"), ("一般軌道核心", "c2"), ("其他 RTM（RTM CPU − 前兩項）", "c3")]
    P.append(h.chart([
        h.stacked("RTM CPU 時間的組成", "ms／幀", "越低越好", SEG, [
            ("switch_depot", [
                ("base3", [5.76, 0.39, 6.35 - 5.76 - 0.39], "6.35（5.76＋0.39＋0.20）"),
                ("只關 fastdraw", [5.62, 0.38, 0], "未記錄總計（5.62＋0.38）"),
                ("全開", [5.11, 0.38, 5.69 - 5.11 - 0.38], "5.69（5.11＋0.38＋0.20）")], "−10%"),
            ("beitun_depot", [
                ("base3", [7.09, 1.53, 9.92 - 7.09 - 1.53], "9.92（7.09＋1.53＋1.30）"),
                ("只關 fastdraw", [6.67, 1.10, 0], "未記錄總計（6.67＋1.10）"),
                ("全開", [6.12, 1.10, 8.50 - 6.12 - 1.10], "8.50（6.12＋1.10＋1.28）")], "−14%"),
        ], label_w=92, note="括號內＝分岐器核心＋一般軌道核心＋其他（其他＝RTM CPU 減去前兩項）。base3＝railsamples、railgeom、fastdraw 三項全關；「只關 fastdraw」＝前兩項開，這一輪沒有記錄 RTM CPU 總計。beitun 的一般軌道 1.53 → 1.10 來自 railgeom。"),
        h.bars("fps", "fps", "越高越好", [("base3", "before"), ("全開", "after")], [
            ("switch_depot", ["118.6", "129.7"], "+9%"), ("beitun_depot", ["78.5", "88.7"], "+13%")], label_w=92),
    ], "fastDraw（含 railsamples／railgeom）A/B：上＝每幀 RTM CPU 時間依方塊實體種類拆開（總計在右）；下＝fps。switch_depot 24 個分岐器；beitun_depot 29 個分岐器、約 198 個一般軌道", cols=1))
    P.append("<p class='small muted'>PORTING.md 2026-11-30：開發用戶端、10G、1920×1080、視距 12、renderprofile（只 CPU）、noflicker；四種組合兩兩 0 像素差異；97% 的 draw 走快速路徑。</p>")

    P.append('<h2 id="pf-batch">依序合併 draw（LegacyGL.Batch）</h2>')
    P.append(h.how("<p>走快速路徑的 draw 先記錄（arena 靜態網格範圍、模型視圖、法線矩陣、lightmap 座標）而不畫，在同一個 legacy 區段內累積；之後依記錄順序以 "
                   + c("glMultiDrawArraysIndirect") + "／" + c("glMultiDrawElementsIndirect") + " 一次畫出（每個 draw 一個 indirect 指令，順序不變）。"
                   "畫它們的是 legacy_gl 的「雙胞胎程式」：頂點著色器只把三個每 draw 不同的 uniform 換成從 uniform block（std140，每 draw 128 bytes）以 " + c("gl_DrawIDARB") +
                   " 取出的同名區域變數，其餘原文不變；片段著色器相同；其他 uniform 以 " + c("glProgramUniform") + " 設成 legacy_gl 程式目前持有的值。"
                   "少於 16 個（" + c("-Drtm.perf.batch.min") + "）的累積 draw 照快速路徑逐一畫：一次 indirect 呼叫的固定成本約等於十幾個單一 draw。</p>"))
    P.append(h.code(D + "LegacyGL.java", r"String idx;", r'int vs = compile', notes={
        r'GL_ARB_shader_draw_parameters : require': "需要 gl_DrawIDARB。",
        r'struct LegacyDraw': "每個 draw 一筆：模型視圖 mat4、法線矩陣三列、lightmap 座標。",
        r'mat4 ModelViewMat = legacyDraws\[" \+ idx': "原本的 uniform 名稱變成區域變數（索引是 gl_DrawIDARB；instanced 備援為 LegacyBase＋gl_InstanceID），著色器其餘部分一字不改，所以算出的結果與 legacy_gl 相同。"}, title="由 legacy_gl.vsh 產生雙胞胎程式"))
    P.append(h.code(D + "LegacyGL.java", r"static void checkCaps\(\)", r'jp.ngt.ngtlib.io.NGTLog.debug\("\[LegacyGL\] draw batching', notes={
        r"boolean mdi =": "multi draw indirect：OpenGL 4.3，或 ARB_multi_draw_indirect＋ARB_draw_indirect，且函式指標存在（Minecraft 要的是 3.2 core context，新功能以擴充提供）。",
        r"boolean sso =": "glProgramUniform：OpenGL 4.1 或 ARB_separate_shader_objects。",
        r"mdiCaps = mdi && sso": "multi draw indirect 路徑還需要 gl_DrawIDARB（ARB_shader_draw_parameters）與 glBindBufferRange。",
        r"instCaps = sso && range && inst": "instanced 備援（macOS OpenGL 4.1 沒有 multi draw indirect）：只在 RenderPerf.instanced 開時使用，預設關。"}, title="能力檢查"))
    P.append(h.note("<p>macOS（Apple M5，OpenGL 4.1 on Metal）沒有 multi draw indirect，合併 draw 與跨方塊實體合併都不啟用，所有 draw 走快速路徑逐一畫。"
                    "2026-11-30 加入的 instanced 備援（" + c("rtm.cfg Render/instancedBatchFallback") + "、" + c("-Drtm.perf.instanced") + "）在 Mac 上實測反而較慢，所以預設關閉（實驗性選項）。"
                    "另外，先前在 Mac 量到的 36.6 fps（遠處軌道節流開）無法重現：同一個 commit 之後再量是 28.8 fps，差異可能來自電池供電／低耗電模式。</p>"
                    + h.chart([
                        h.bars("instanced 備援（北屯 RD 32、節流開，3 輪 × 15 秒）", "fps", "越高越好", [("備援關（預設）", "after"), ("備援開", "c2")],
                               [("Mac（Apple M5）", ["29.84", "25.38"], "−15%")], W=360, label_w=70,
                               note="分析器下 RTM CPU 31.4 ms（開）對 26.3 ms（關）；GL 呼叫只少 11%。"),
                        h.bars("同一 commit 的兩次量測（節流開）", "fps", "越高越好", [("早先", "c4"), ("之後", "c1")],
                               [("Mac（Apple M5）", ["36.6", "28.8"], "無法重現")], W=360, label_w=70,
                               note="36.6 fps 之後無法重現，可能是電池／低耗電模式；不要用它當基準。"),
                    ], "Mac 的量測（2026-11-30）。機器、解析度與 Sodium 設定都與本章其他數字（Windows、RTX 3070 Ti）不同，不能直接比較", cols=2), "macOS 與 instanced 備援"))
    P.append(h.why("<p>延後畫出最大的風險是<b>順序</b>：其他程式（原版、其他模組、腳本）在兩次 draw 之間直接改 GL 狀態時，延後的 draw 會套到錯誤的狀態。"
                   "所以任何不是 LegacyGL 自己發出的 GL 使用前都要先畫掉累積的 draw：</p>" + h.ul([
                       c("GlStateManagerBatchMixin") + "：GlStateManager 的全部 void 方法（狀態、貼圖、buffer、framebuffer、shader、uniform、讀回）開頭呼叫 " + c("LegacyGL.onExternalGl()") + "；LegacyGL 自己的呼叫（" + c("ownGl") + " 計數）不觸發；",
                       "RTM 的原生 GL 呼叫處（ARB shader、前照燈、相機、compat " + c("GlStateManager.viewport") + "、GPU timestamp）各自先 flush；",
                       c("ScriptRawGl") + "：腳本（含 //include）呼叫 GL11 模擬以外的 OpenGL（GL12+、GL11C、ARB／EXT…、" + c("Java.type(\"org.lwjgl…\")") + "）者，每次呼叫前先 flush、執行期間不合併；讀不到腳本也視為有；",
                       "下一個 draw 的狀態／shader／lightmap 不同、不能合併、區段開始／結束、換 shader、" + c("restoreVanillaState") + "、GL_SELECT、display list 編譯與刪除。",
                   ]), "flush 時機"))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/mixin/client/GlStateManagerBatchMixin.java", r"^@Mixin", r"^}", notes={
        r'"_activeTexture"': "目標清單涵蓋會改變、使用或讀回 GL 狀態的每個方法。",
        r"LegacyGL.onExternalGl\(\);": "有累積且不是 LegacyGL 自己的呼叫時，先畫掉。"}))
    P.append(h.code(D + "ScriptRawGl.java", r"private static final Pattern RAW", r"^    }", notes={
        r'GL\(1\[2-9\]': "GL12 以後的函式呼叫（常數不算）。",
        r'Java\\\\s\*\\\\.\\\\s\*type': "以 Java.type 取得 LWJGL 類別。",
        r"return true;": "讀不到腳本：保守地視為會用原生 GL。"}))
    BA = [("opt-batch", "before"), ("opt", "after")]
    P.append(h.chart([
        h.bars("fps", "fps", "越高越好", BA, [
            ("switch_depot", ["130.9", "161.9"], "+24%"), ("beitun_depot", ["89.0", "106.6"], "+20%"),
            ("station_hibiki", ["92.8", "96.3"]), ("yuzumi_train", ["218.7", "220.0"])], W=360, label_w=82),
        h.bars("RTM CPU 時間", "ms／幀", "越低越好", BA, [
            ("switch_depot", ["5.68", "4.35"]), ("beitun_depot", ["8.49", "6.74"]),
            ("station_hibiki", ["7.65", "7.37"]), ("yuzumi_train", ["2.65", "2.66"])], W=360, label_w=82),
    ], "依序合併 draw：opt-batch（只關 batch）→ opt。yuzumi_train＝station_yuzumi_train", cols=2))
    P.append(h.table(["每幀（opt）", "switch_depot", "beitun_depot", "station_hibiki", "station_yuzumi_train"], [
        ["分岐器核心 ms（opt-batch → opt）", "5.16 → <b>3.85</b>", "6.22 → <b>4.54</b>", "—", "—"],
        ["合併的 draw／flush／indirect 呼叫", "5234／76／24", "6543／182／29", "2038／552／19", "354／86／0"],
    ], cls="small"))
    P.append("<p class='small muted'>PORTING.md 2026-11-30。最終版（uniform block 一律綁定整個宣告大小）另一次 session：switch_depot 分岐器 4.92 → 3.78 ms、fps 135.9 → 164.2；"
             "beitun_depot 5.97 → 4.61 ms、fps 90.7 → 103.7；三個視點 0 像素差異。列車大多不走快速路徑（每材質／pass 換狀態），幾乎不合併。</p>")

    P.append('<h2 id="pf-cross">跨方塊實體合併（crossbatch）</h2>')
    P.append(h.why("<p>Batch 只在一個 legacy 區段（＝一個方塊實體）內合併；一般軌道核心每個 1 個 draw、電桿／礙子每個幾個，數量多但各自不到門檻。"
                   "使用者實機的北屯機廠 RD 32（正式版 0.2.3-beta＋Sodium）只有 67 fps，目標 75–100 fps。</p>"))
    P.append(h.how("<p>只在 level 的方塊實體迴圈內（" + c("LevelRendererBlockEntityPassMixin") + " 標出：實體迴圈結束的 " + c("endLastBatch") + " 前——Sodium 在其後畫方塊實體——"
                   "以及 " + c("\"blockentities\"") + " 開始，到 " + c("\"destroyProgress\"") + " 或 " + c("renderLevel") + " 結尾）、只對 " + c("TileEntitySpecialRenderer") +
                   " 的 pass 0 區段（" + c("begin(pose, true)") + "）：區段結束時若累積的 draw 不透明（無 blend、深度測試與寫入開），就留到下一個方塊實體。"
                   "下一個區段的 draw 經「跨區段入口」接上：同一 shader、所有 uniform 輸入與上次完整 draw 逐值相同、不透明、vanilla 記錄的上一個程式仍是 legacy_gl"
                   "（之後任何別的程式都會經 GlStateManager → 先 flush）。flush 畫完後再把 " + c("restoreVanillaState") + " 該留下的狀態放回去。Iris 光影包使用中不跨區段。</p>"))
    P.append(h.code(D + "LegacyGL.java", r"public static void end\(\) \{", r"^    }", notes={
        r"boolean carry = crossSection": "outermost 的方塊實體區段、有累積、全部不透明、可延續（canCarry）時才留下。",
        r"Batch.carried = true;": "標記為延續中；flush 會在畫完後放回 restoreVanillaState 的狀態。",
        r"ownGl\+\+;": "釋放 VAO 是 LegacyGL 自己的 GL 呼叫，不觸發 flush。"}, title="LegacyGL#end：區段結束時延續不透明的合併 draw"))
    P.append(h.code(D + "LegacyGL.java", r"private static boolean canCarry\(\)", r"^    }", notes={
        r"blockEntityPass && !blockEntityPassIris": "只在方塊實體迴圈內，且迴圈開始時沒有使用 Iris 光影包。",
        r"recording == null && !selectMode && batchSuppress == 0": "不在錄 display list、不在 GL_SELECT、沒有執行含原生 GL 的腳本。"}))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/mixin/client/LevelRendererBlockEntityPassMixin.java", r"^@Mixin", r"^}", notes={
        r"endLastBatch\(\)V\", ordinal = 0\), require = 0": "實體迴圈結束：Sodium 在其後的 checkPoseStack 畫方塊實體；require = 0：找不到時由 \"blockentities\" 代替。",
        r'stringValue=destroyProgress': "方塊實體迴圈結束：畫掉剩下的。",
        r'at = @At\("RETURN"\)': "保險：renderLevel 結尾一定結束。"}))
    OO = [("off", "before"), ("on", "after")]
    P.append(h.chart([
        h.bars("fps", "fps", "越高越好", OO, [
            ("switch_depot", ["154.7", "161.0"], "+4%"), ("station_hibiki", ["111.0", "132.5"], "+19%"), ("yuzumi_train", ["307.2", "290.2"], "−6%")], W=360, label_w=82),
        h.bars("RTM CPU 時間", "ms／幀", "越低越好", OO, [
            ("switch_depot", ["4.70", "4.58"]), ("station_hibiki", ["6.06", "5.01"]), ("yuzumi_train", ["1.84", "1.98"])], W=360, label_w=82,
            note="電桿 ms：station_hibiki 2.01 → 1.15、yuzumi_train 0.14 → 0.08（switch_depot 未分項）。"),
    ], "跨方塊實體合併，視距 12、1920×1080：off（opt-crossbatch）→ on。yuzumi_train＝station_yuzumi_train（300 fps 的小場景反而變慢）", cols=2))
    OC = [("off", "before"), ("on（預設）", "after"), ("on＋crossgroup", "c2")]
    P.append(h.chart([
        h.bars("fps（第 1–2 輪平均）", "fps", "越高越好", OC, [("北屯 RD 32", ["110.2", "120.2", "123.7"], "+9%")], W=360, label_w=70,
               note="增幅為 off → on；crossgroup 預設關（會改變少數像素）。"),
        h.bars("每幀時間（兩輪，淺色延伸＝兩輪的差）", "ms／幀", "越低越好", OC, [
            ("RTM CPU", ["7.05／6.92", "6.53／6.07", "6.07／5.99"]), ("電桿（631 個）", ["1.75／1.73", "0.84／0.78", "0.87／0.85"]),
            ("F3+L blockentities", ["8.09／8.09", "6.80／6.76", None])], W=360, label_w=86, dto=1),
    ], "北屯機廠 RD 32（2560×1440）＋Sodium 0.5.13：跨方塊實體合併 off／on／on＋分組。F3+L blockentities 是原版分析器的方塊實體區段，含 RTM 以外的方塊實體", cols=2))
    P.append("<p class='small muted'>PORTING.md 2026-11-30。RD 32 會把 RTM 方塊實體畫到 512 格（軌道＝視距×32 格，其他＝視距×16 格）；Sodium 下這個視點的 CPU 幀時間約 85% 是 RTM 方塊實體。"
             "五個視點 off／on／off 兩兩 0 像素差異；crossgroup 改變不同組之間的先後，深度完全相同處的像素不同（switch_depot 1 px、beitun_depot 4 px、beitun_rd32 22 px），所以預設關閉。</p>")
    P.append(h.risk(h.ul([
        "畫面相同依賴「雙胞胎程式與 legacy_gl 對同樣的值算出同樣的結果」：本機 NVIDIA 以 0 像素確認，AMD／Intel 未驗證。",
        "不經 GlStateManager 的原生 GL 呼叫看不到：RTM 本身的已加 flush；包腳本以文字比對判斷，反射或字串組類別名等間接呼叫偵測不到；方塊實體迴圈內其他模組的 BER 若直接呼叫原生 GL，會排在留下的 draw 之前。",
        "小視點（yuzumi_train，300 fps）跨區段反而多約 0.1–0.15 ms：相鄰方塊實體貼圖不同時 batch 很小。",
        "有疑慮時：" + c("-Drtm.perf.crossbatch=false") + " 回到區段內合併、" + c("-Drtm.perf.batch=false") + " 回到快速路徑、" + c("-Drtm.perf.fastdraw=false") + " 回到完整路徑。",
    ])))
    P.append(h.tip("<p>剩下的大項（RD 32、Sodium、on）：分岐器核心 3.4–3.6 ms（32 個，幾乎全是 renderRailDynamic 腳本與 RailMap 計算），一般軌道 1.5 ms（261 個），電桿 0.8 ms，draw 路徑約 1.5–2 ms。"
                   "再降只能從腳本下手或讓遠處方塊實體少畫（會改變畫面，需使用者決定）。使用者隨後核准了方案 C（下一節）。</p>"))

    T = "common/src/main/java/tw/com/c_trec/rtmr/render/"
    P.append('<h2 id="pf-throttle">遠處軌道腳本的錄製與重播（RailScriptThrottle，方案 C）</h2>')
    P.append(h.why("<p>上一節之後，北屯機廠 RD 32 剩下的大項幾乎都是分岐器的 " + c("renderRailDynamic") + " 腳本。使用者決定（2026-11-30）：A＝跨方塊實體合併改成 RTM 設定（預設開）；"
                   "C＝新增選項：遠處分岐器的繪製腳本不再每幀執行。<b>這是相對 1.12 的行為變更（已核准）</b>：1.12 每幀執行 renderRailDynamic。使用者核准「2＋3 混合」：錄製／重播＋（狀態改變優先、時間預算內輪流、最長過期時間），"
                   "近距離預設 64 格（原提案 128）。（PORTING.md「繪製設定（A／C）與遠處軌道腳本節流」）</p>"))
    P.append(h.how("<p><b>錄製</b>（" + c("LegacyDrawRecorder") + "）：腳本執行時，每個經 " + c("LegacyGL.draw") + " 的 draw 記下網格、mesh flags、完整固定管線狀態（相鄰相同者共用）、legacy 模型視圖（16 個 float＋JOML properties："
                   "決定法線矩陣走「正交」還是「反轉置」捷徑，必須一起還原，否則光照差 1 個色階）、貼圖矩陣，以及呼叫前後的狀態與堆疊深度。"
                   "<b>重播</b>：呼叫前狀態（逐位元）、堆疊深度、matrix mode、shader 都與紀錄相同、網格都還活著（" + c("GpuMesh#live") + "）時，逐一設回狀態與矩陣、呼叫<b>同一個</b> " + c("LegacyGL.draw") +
                   "（所以照樣走快速路徑、合併 draw、跨方塊實體合併、視錐剔除）。鏡頭與錄製時相同則矩陣逐位元相同；鏡頭移動後以 double 算「相對起始矩陣」的變換再乘上這一幀的起始矩陣。"
                   "重播的下一個 draw 與上一個只差模型視圖、且上一個剛進入合併批次末尾時，" + c("LegacyGL#appendLikeTail") + " 直接放進同一個批次。"
                   "<br><b>不錄</b>（照舊每幀執行）：立即幾何、display list 編譯／刪除、任何非 LegacyGL 的 GlStateManager 呼叫、含原生 GL 的腳本、巢狀區段、GL_SELECT、legacy 投影、點光源／光照 texgen、載入中的貼圖、堆疊不平衡、腳本錯誤、Iris 光影包、pass 1；連續 3 次錄不起來的核心 10 秒內不再嘗試。</p>"))
    P.append(h.flow([
        ("renderLevel HEAD", "RailScriptThrottle.beginFrame：依上次執行時間排序上一幀的遠處核心，選出預算內要輪流執行者", "blue"),
        ("距離 ≤ distantRailScriptNear", "（到渲染包圍盒）每幀執行，與以前相同", "gray"),
        ("沒有紀錄／重播被拒／分岐器狀態改變", "立即執行並重錄（不等預算）", "orange"),
        ("紀錄超過 MaxStaleMs", "優先執行", "orange"),
        ("輪到且在預算內", "執行並重錄（每幀至少一個）", "green"),
        ("其餘", "LegacyDrawRecorder.replay", "purple"),
    ], "RailScriptThrottle#decide：每個軌道核心每幀決定一次", cols=3, bw=215, bh=66))
    P.append(h.code(T + "RailScriptThrottle.java", r"private static void decide\(Core c", r"^    }", notes={
        r"dx = Math.max\(Math.max\(box.minX - camX": "鏡頭到渲染包圍盒的距離（不是到方塊中心）。",
        r"if \(dx \* dx \+ dy \* dy \+ dz \* dz <= near \* near\)": "近距離：每幀執行，不錄。",
        r"else if \(changed\)": "分岐器狀態（SwitchType 物件與每個 Point#getMovement）與紀錄時不同：立即執行。",
        r"maxStaleMs \* 1_000_000L": "紀錄過期：優先執行。",
        r"spent < budgetNanos\(\) \|\| rrRuns == 0": "輪流：本幀已用時間在預算內，或本幀還沒有任何輪流執行（至少一個）。"}))
    P.append(h.code("common/src/main/java/tw/com/c_trec/rtmr/ngtlib/renderer/compat/LegacyDrawRecorder.java", r"public static boolean replay\(Record r", r"MOVED_REPLAYS\+\+;", notes={
        r"r.shader != LegacyGL.shader": "換過 shader：不重播（改為執行腳本）。",
        r"LegacyGL.MODELVIEW.size\(\) != r.mvDepth": "堆疊深度、matrix mode、區段深度、選取模式、錄製中等任一不同：拒絕。",
        r"LegacyGL.state.same\(r.in\)": "呼叫前的固定管線狀態必須逐位元相同。",
        r"r.mesh\[i\].live\(\)": "網格已關閉（儲存區可能放了別的幾何）：拒絕。",
        r"boolean exact = top.equals\(r.start\)": "鏡頭沒動：矩陣原樣放回，與腳本畫的逐位元相同；否則以 double 重算。"}, title="LegacyDrawRecorder#replay（前半：何時拒絕）"))
    P.append(h.code(T + "RenderConfig.java", r"public static void apply\(\)", r"^    }", notes={
        r'bool\("rtm.perf.crossbatch"': "A：rtm.cfg Render/crossBlockEntityBatching；啟動時給的 -D 屬性優先（排查用）。",
        r'bool\("rtm.perf.instanced"': "instanced 備援：rtm.cfg Render/instancedBatchFallback（預設 false，3.6 節的注意）。",
        r'"rtm.perf.railthrottle"': "C 的開關與三個參數。"}, title="RenderConfig#apply：rtm.cfg Render → 繪製開關（RTMConfig#syncConfig 時，只在客戶端）"))
    P.append(h.cfg(h.table(["rtm.cfg Render 鍵", "預設", "內容"], [
        [c("crossBlockEntityBatching"), "true", "A：跨方塊實體合併 draw（" + c("-Drtm.perf.crossbatch") + " 優先）"],
        [c("instancedBatchFallback"), "false", "實驗性：沒有 multi draw indirect 時的 instanced 合併（" + c("-Drtm.perf.instanced") + "）"],
        [c("distantRailScriptThrottle"), "true", "C 開關（" + c("-Drtm.perf.railthrottle") + "）"],
        [c("distantRailScriptNear"), "64", "這個距離（格）內一律每幀執行（" + c("-Drtm.perf.railthrottle.near") + "）"],
        [c("distantRailScriptBudgetMs"), "1.5", "每幀輪流執行遠處腳本的時間預算（" + c(".budget") + "）"],
        [c("distantRailScriptMaxStaleMs"), "1000", "紀錄最多沿用多久（" + c(".stale") + "）"],
    ], cls="small") + "<p>RTM 設定畫面自動列出這六列（zh_tw／zh_cn／ja_jp／en_us 滑鼠提示），按 Done 立即生效；基準工具的模式名 " + c("railthrottle") + "（" + c("opt-railthrottle") + "＝只關 C）。</p>"))
    CC = [("C 關", "before"), ("C 開", "after")]
    P.append(h.chart([
        h.bars("fps（各 15 秒 ×3 輪平均，profile 關）", "fps", "越高越好", CC, [("beitun_rd32", ["97.5", "137.4"], "+41%")], label_w=120),
        h.bars("每幀時間（每一輪；淺色延伸＝各輪的差）", "ms", "越低越好", CC, [
            ("幀時間中位數", ["10.31／9.90／9.95", "7.20／7.09／7.12"]),
            ("分岐器核心（33 個）", ["6.18／5.79", "2.88／2.83"]),
            ("腳本合計", ["7.52（1176）／7.09", "3.10（807）／3.05（810）"])], label_w=120,
            note="幀時間中位數為 profile 關的三輪；分岐器與腳本為 profile 開的兩輪，括號內為腳本呼叫數。≈＝各輪平均的變化。"),
    ], "遠處軌道腳本節流（方案 C），beitun_rd32：RD 32、2560×1440、Sodium 0.5.13、A（跨方塊實體合併）開。上：fps；下：每幀時間", cols=1))
    P.append(h.table(["beitun_rd32，C 開的每幀計數", "值"], [
        ["近距離執行／輪流執行／重播", "2／65–67／366–369"],
        ["重播的 draw（其中走 appendLikeTail）", "6352–6407（5127–5166）"],
    ], cls="small", widths=["60%", "40%"]))
    P.append("<p class='small muted'>PORTING.md 2026-11-30。其他視點（視距 12）：beitun_depot 119.3／119.1 → 162.0／158.8 fps；switch_depot、station_hibiki、station_yuzumi_train 幾乎不變（分岐器大多在 64 格內或全部在預算內）。"
             "bench noflicker 截圖關／開／關在五個視點全部 0 像素差異（靜止場景：紀錄都在同一個鏡頭錄的）。railtest 的節流檢查：遠景重播與每幀執行 0 px；鏡頭剛移動的下一 tick 0／4 px（double 重算與腳本 float 運算的捨入，記為 INFO，1 秒內重錄）；"
             "遠處分岐器轉換時畫面每一幀都跟上。</p>")
    P.append(h.risk(h.ul([
        "腳本若讀取 LegacyGL 以外的狀態並據此改變畫面（系統時間動畫、鏡頭距離 LOD、計數器、粒子／音效等副作用），遠處時最多延遲 MaxStaleMs 或依輪流頻率（核准的行為差異）；分岐器轉換本身一律立即。",
        "以反射等間接方式呼叫原生 GL、且不經 GlStateManager 的腳本，錄製偵測不到（與合併 draw 的風險相同）；有疑慮時 " + c("distantRailScriptThrottle=false") + "。",
        "只在本機 NVIDIA 確認；Forge 只確認建置。紀錄記憶體每個 draw 約 100 byte（beitun_rd32 全部約 1 MB）。",
    ])))
    return "\n".join(P)
