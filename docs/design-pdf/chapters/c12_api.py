# -*- coding: utf-8 -*-
ID = "api"
TITLE = "附加模組 API"
LEAD = ("RTMR 為自己的附加模組（TrainMaintenance、RealityCatenary 等）提供擴充點。原則（docs/AddonHooks_TM.md）：只是擴充點，沒有附加模組註冊時 RTM 的行為完全不變；"
        "所有變更僅在伺服器端執行，狀態同步到客戶端並隨車儲存；處理器拋出例外只記錄一次並略過。")

C = "common/src/main/java/tw/com/c_trec/rtmr/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="ap-list">擴充點一覽</h2>')
    P.append(h.table(["API", "提供什麼", "RTM 中的呼叫點（原類別）"], [
        [c("api/train/TrainEvents"), "列車物品放置前（onPlace）、玩家破壞車輛前（onBreak）、右鍵車輛或轉向架前（onInteract）、車輛生成／移除後", c("ItemTrain") + "、" + c("EntityTrainBase") + "、" + c("EntityBogie")],
        [c("api/train/TrainPowerHooks"), "每輛車的控制電源旗標（斷電：燈讀值為 0、車門不動、RTM ATS 不運作）；ForceFactor 牽引／煞車倍率（上限 2.0，煞車不會讓列車倒退）", c("EntityTrainBase#updateSpeed")],
        [c("api/train/BogieMaintenance"), "轉向架拆裝（detach／attach、沿軌道推動拆下的轉向架）、車體頂升繪製；拆了或頂起時整列速度鎖定為 0", c("EntityTrainBase")],
        [c("api/train/TrainSpawner"), "列出已載入的列車模型（多人時客戶端看到伺服器的模型）、在軌道上放一輛車（如同列車物品放置）", "—"],
        [c("api/rail/RailLayer"), "在兩點之間鋪直線軌道（做法與玩家用標記建軌相同，含長軌道分段），回傳可存 NBT 的 LaidRail；只在仍是當初那條時拆除", "—"],
        [c("api/RtmSteelmaking"), "關閉 RTM 內建煉鋼（攪煉爐、轉爐）", c("TileEntityConverterCore") + "、" + c("ItemCrowbar") + "、" + c("ItemPaddle")],
        [c("entity/train/ext/TrainAddonData"), "每輛車依附加模組 ID 存放的 CompoundTag（\"AddonData\"），同步到客戶端；RTM 自己從不讀寫", "—"],
        [c("entity/train/PantographTargets"), "其他架空線系統提供集電弓可觸及的電線（取最近者；僅客戶端）", c("EntityTrainBase#getPantographMaxHeight")],
        [c("render/PartsCapture"), "設定接收器時 Parts#render 不繪製，改回報每個部件與模型視圖矩陣", c("Parts#render")],
        [c("gui/TrainControlPanelTab"), "行車控制面板加入附加模組的分頁（按鈕 ID 10000 起）", c("GuiVehicleControlPanel")],
    ], cls="small", widths=["26%", "50%", "24%"]))
    P.append(h.code(C + "api/train/TrainPowerHooks.java", 101, 116, notes={102: "沒有 factor 或惰行（notch 0）：回傳原值。", 105: "力行：乘以牽引倍率乘積；剛好為 1 時保留原值（不改 RTM 的數值）。", 113: "煞車放大後會讓速度反向：夾成 −absSpeed（煞車不會讓列車倒退）。"}, title="TrainPowerHooks#applyForceFactor"))
    P.append(h.code(C + "api/train/TrainEvents.java", 103, 115, notes={104: "依註冊順序呼叫。", 106: "第一個非 PASS 的結果結束放車流程。", 110: "例外：每個處理器只記錄一次，之後略過——不會讓遊戲當掉。"}))
    P.append(h.test("<p>" + c("TmHooksServerSelfTest") + "（" + c("-PrtmTmhookstest") + "，專用伺服器）：TrainSpawner、生成／移除／破壞／互動掛鉤、牽引與制動係數、控制電源、轉向架拆卸／移動／頂升及其存檔往返、跨車重新安裝（2026-11-28：46／0）。"
                    + c("RailLayerServerSelfTest") + "（" + c("-PrtmRaillayertest") + "）：長距離無道碴軌道、在其上生成列車、接上標記鋪設的軌道、拒絕有障礙或非直線、NBT 往返、只移除所鋪軌道。</p>"))
    P.append(h.risk(h.ul([
        "「不能上車」不會把已坐在車上的人趕下來；沒有電源時客戶端燈光讀值為關；分離的轉向架被打時仍會拆掉整節車；沒有「無支撐就掉下來」的模擬（AddonHooks_TM.md）。",
        c("PantographTargets.query") + " 對提供者的 RuntimeException 靜默略過、不記錄。",
        c("PartsCapture.sink") + " 是公開可寫的靜態欄位，只能在 render thread 使用，且必須與 stop() 成對。",
    ])))
    P.append("<p>開發附屬模組時，編譯需要本體 jar：" + c("./gradlew build -PrtmJar=<路徑>/rtmr-fabric-1201-<版本>.jar") + "（README）。</p>")
    return "\n".join(P)
