# -*- coding: utf-8 -*-
ID = "gui"
TITLE = "GUI、設定畫面、配方檢視與指南書"
LEAD = ("RTM 與追加包腳本的 GUI 以 1.12 的 GuiScreen／GuiContainer 與 Forge GUI 處理器寫成；compat/gui 讓它們在 1.20 的畫面與容器系統上照原樣運作。"
        "本章也包含 1.12 設定檔、設定畫面、指令、JEI／REI、Patchouli 指南書與 macOS 的 Swing 輔助程序。")

C = "common/src/main/java/tw/com/c_trec/rtmr/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="gu-compat">1.12 GUI 相容層（compat/gui）</h2>')
    P.append(h.why("<p>RTM 有數十個 1.12 GUI（模型選擇、軌道標記、號誌轉換器、看板編輯、行車控制面板、工作台…），追加包腳本也用 " + c("Java.extend") +
                   " 繼承 1.12 的 GuiScreen（例：SuperRailBuilderX）。1.20 的 Screen、AbstractContainerScreen、輸入事件、GUI 貼圖版面都不同。（PORTING.md 第 3 段 GUI，2026-11-11）</p>"))
    P.append(h.table(["類別", "做什麼"], [
        [c("GuiScreen") + "／" + c("GuiContainer"), "以 1.20 Screen／AbstractContainerScreen 實作：init 對應 setWorldAndResolution＋initGui，render 在 legacy 區段中執行 drawScreen；保留 1.12 的繪製順序；1.12 欄位（xSize、guiLeft…）同步到原版版面"],
        [c("LegacyGui"), "每次呼叫 1.12 GUI 程式都包在 legacy 區段中，以 GuiGraphics 的姿態為模型視圖基準，維護 GUI 專屬、跨畫面保留的固定管線狀態"],
        [c("LegacyScreenInput"), "GLFW 先送按鍵再送字元：合併成一個 LWJGL2 式事件；不產生字元的鍵帶 LWJGL2 控制字元（Ctrl+A＝1、ESC＝27…）；除非開啟重複輸入，否則丟棄重複事件"],
        [c("LegacyContainer") + "／" + c("IContainerListener"), "以 AbstractContainerMenu 實作 1.12 Container，1.12 方法名（canInteractWith、transferStackInSlot、slotClick）與 1.20 方法雙向連接"],
        [c("LegacyGuiHandler") + "／" + c("IGuiHandler"), "重現 Forge 1.12 的 registerGuiHandler＋openGui：伺服器建立容器、分配視窗 ID、送開啟訊息、同步"],
        [c("GuiButton") + "、" + c("GuiTextField") + "、" + c("GuiScrollingList") + "、" + c("FontRenderer") + "…", "1.12 元件，外觀取自 " + c("LegacyGuiTextures") + "（1.20.1 的 widgets.png 版面未變；創造分頁從 26 px 拉成 1.12 的 28 px 存成 RTM 自己的貼圖）"],
    ], cls="small", widths=["30%", "70%"]))
    P.append(h.code(C + "compat/gui/LegacyGuiHandler.java", 64, 90, notes={71: "下一個視窗 ID（同原版 nextContainerCounter 的公式）。", 73: "在 withWindowId 下建立容器，LegacyContainer 建構時取得此 ID。", 77: "寫入視窗 ID、modId、GUI ID、座標，送到 rtm:open_gui。", 85: "設為玩家目前的容器並 initMenu（同步內容）。"}, title="LegacyGuiHandler#openGui"))
    P.append(h.code(C + "compat/gui/LegacyScreenInput.java", 51, 75, notes={53: "已按下：重複事件，未開啟重複輸入就吞掉。", 60: "GLFW 鍵碼轉 LWJGL2 鍵碼。", 61: "會產生字元的鍵先保留，等 charTyped 合併。", 71: "字元到達：與保留的鍵合併成一個事件。"}))
    P.append(h.note("<p>腳本以 SRG 名覆寫的方法（例：" + c("func_73863_a") + "＝drawScreen）只有在類別上真的存在才能被 Nashorn 的 " + c("Java.extend") + " 覆寫，所以 GuiScreen 的 render 先呼叫 SRG 名的方法再轉給 drawScreen。</p>"))

    P.append('<h2 id="gu-config">1.12 設定檔與設定畫面</h2>')
    P.append("<p>" + c("LegacyConfiguration") + " 重新實作 RTM 用到的 Forge " + c("Configuration") + " 子集，讀寫相同的文字格式，讓 1.7.10／1.12.2 伺服器現有的 " + c("config/rtm.cfg") +
             " 直接沿用：類別名轉小寫並排序、屬性依名稱排序，支援 I／B／D／S 型別，未知行與清單屬性原樣保留。KaizPatchX 的設定畫面（使用者決定 K）在 Fabric 上接 Mod Menu（" + c("RTMModMenu") +
             "，只有安裝 Mod Menu 時才載入），在 Forge 上接模組清單的「設定」按鈕；最後一列是 fixRTM 的 " + c("scriptingMode") + "（循環按鈕、需重新啟動，2026-11-30），按 Done 同時寫入 rtm.cfg 與 fix-rtm.cfg。</p>")
    P.append(h.code("common/src/main/java/jp/ngt/rtm/gui/RTMConfigGuiFactory.java", 59, 73, notes={61: "Done：重讀 RTM 設定並寫回 fix-rtm.cfg。", 70: "把 fixRTM 的 scriptingMode 加在最後一列。"}, title="RTMConfigGuiFactory（KaizPatchX 設定畫面的移植）"))
    P.append(h.code("common/src/main/kotlin/com/anatawa12/fixRtm/asm/config/MainConfig.kt", 78, 81, lang="kotlin", notes={80: "四個有效值：循環按鈕。", 81: "需要重新啟動（畫面以紅色 * 標示）。"}))

    P.append('<h2 id="gu-command">指令與 Tab 補全</h2>')
    P.append("<p>" + c("LegacyCommand") + " 在 Brigadier 上重現 1.12 的 " + c("CommandBase") + "／" + c("CommandHandler") + "：每個指令＝literal＋一個 greedy 字串參數，執行時照 1.12 以空白切分"
             "（連續空白產生空參數、尾端空白去除），權限等級照舊；補全以 " + c("split(\" \", -1)") + " 保留尾端的空參數，只取代最後一個字，由伺服器計算建議（2026-11-13：48 項 tab 測試 PASS）。"
             "差異：權限不足時顯示「Unknown or incomplete command」，例外訊息與 /help 採 1.20 樣式。</p>")
    P.append(h.code(C + "ngtlib/command/LegacyCommand.java", 92, 113, notes={94: "1.12 的切分方式。", 99: "補全：保留尾端空參數（正在輸入下一個字）。", 104: "completer 的例外不影響聊天輸入。"}))

    P.append('<h2 id="gu-recipes">JEI／REI 配方檢視</h2>')
    P.append("<p>使用者決定（2026-11-13）：RTM 的 5×5 工作台配方與軌道工作台配方各成一個分類，能放進 3×3 的配方加入原版合成分類，帶 1.12 metadata 的物品以損傷值區分。"
             + c("RTMRecipeViews") + " 從客戶端配方管理器讀取（所以會反映伺服器資料包的覆寫），整理成純資料給 JEI 外掛（" + c("jei_mod_plugin") + "，支援「+」配方轉移，需伺服器也裝 JEI）、"
             "REI 外掛（" + c("rei_client") + "；Forge 上以 " + c("RTMReiPluginForge") + " 的註解找到）與指南書共用。JEI 15、REI 12 只在編譯時使用，沒裝時不載入任何相關類別。</p>")
    P.append(h.code(C + "compat/jei/RTMJeiPlugin.java", 95, 117, notes={98: "沒有世界（尚未連線）就不註冊。", 101: "讀客戶端配方管理器＝伺服器同步過來的配方。", 105: "依種類分到工作台或軌道工作台；能 3×3 的另取原配方加入原版合成分類。"}))
    P.append(h.result("<p>102 個 RTM 配方：101 工作台、1 軌道工作台、46 個也能 3×3；JEI 40 PASS、REI 36 PASS、兩者都沒裝 22 PASS（PORTING.md 2026-11-13，" + c("RecipeViewSelfTest") + "）。</p>"))

    P.append('<h2 id="gu-guide">遊戲內指南書（Patchouli）</h2>')
    P.append("<p>使用者決定（2026-11-14）：" + c("rtm:guide") + " 指南書，每位玩家第一次進入某個世界時給一本（以每個世界的 UUID 清單記錄；死亡、重進或丟掉都不會再給，可用書＋鐵錠合成）。"
             + c("PatchouliHooks") + " 註冊多方塊預覽 " + c("rtm:converter") + "（資料與遊戲本身的 BlockConverter 檢查相同）與 " + c("rtm:puddling_furnace") + "（取自 " + c("PuddlingFurnaceLayout") +
             "，SurvivalServerSelfTest 也照它實際蓋一次）；" + c("Recipe55Component") + "（範本 " + c("rtm:recipe55") + "）從配方管理器讀 5×5 配方畫成頁面——Patchouli 內建的合成頁畫不出 RTM 配方。"
             "沒裝 Patchouli 時不觸及任何 Patchouli 類別，書的配方透過載入條件略過。內容 8 類 31 篇 104 頁。</p>")
    P.append(h.code(C + "compat/patchouli/RTMGuideBook.java", 55, 79, notes={59: "每世界的 UUID 清單已有此玩家：不再給。", 73: "先記錄再給書。", 74: "背包滿了就丟在地上。"}))

    P.append('<h2 id="gu-swing">macOS 的 Swing 輔助程序</h2>')
    P.append(h.why("<p>1.12 的顏色選擇器、DataMap 編輯器、看板字型清單是 Swing 視窗。macOS 上 AWT 與 GLFW 都要 AppKit 主執行緒，遊戲程序內開 Swing 會卡死；使用者選擇方案 A：仍用 Swing、外觀同 1.12（2026-11-14）。</p>"))
    P.append(h.how("<p>" + c("SwingHelperClient") + " 在客戶端無法顯示 AWT 視窗時（macOS 或其他 headless 環境；" + c("-Drtm.swingHelper=true") + " 可強制），以正在執行遊戲的 java 與 RTM jar 啟動另一個 JVM 執行 "
                   + c("SwingHelperMain") + "（只載入不依賴 Minecraft 的類別，" + c("-Xmx256m") + "），透過 stdin／stdout 交換 UTF-8 行與 Base64 字串；結果在客戶端執行緒套用。每種視窗一個程序，重複點擊時叫到最前面；遊戲結束時一起結束；無法啟動時略過並在聊天欄提示。</p>"))
    P.append(h.code(C + "gui/SwingHelperClient.java", 79, 107, notes={80: "同種視窗的程序還活著：送 FRONT 叫到最前面。", 96: "組合 JVM 參數（headless=false、256 MB、SerialGC、UTF-8）。", 105: "classpath＝模組來源路徑，主類別 SwingHelperMain。"}))
    P.append(h.risk("<p>沒有在真的 Mac 上測過（" + c("MacSwingSelfTest") + " 以強制輔助程序模式在 Windows 上 16 PASS）；每開一次視窗多一個 JVM（約 0.5–1 秒）；精簡的 Java runtime 若沒有 java.desktop 會啟動失敗。</p>"))
    P.append(h.test(h.table(["測試", "啟動"], [
        [c("GuiRenderSelfTest") + "＋" + c("GuiPortSelfTestSteps"), c("-PrtmGuitest") + "（以玩家操作開啟各 GUI、截圖、確認伺服器端效果；Fabric 72／1、Forge 70／3，2026-11-21）"],
        [c("RecipeViewSelfTest"), c("-PrtmJeitest") + "／" + c("-PrtmReitest") + "／" + c("-PrtmRecipeviewtest")],
        [c("GuideSelfTest"), c("-PrtmGuidetest")],
        [c("MacSwingSelfTest"), c("-PrtmMacswingtest")],
    ], cls="small")))
    return "\n".join(P)
