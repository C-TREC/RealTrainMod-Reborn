# -*- coding: utf-8 -*-
ID = "net"
TITLE = "網路與多人安全"
LEAD = ("RTM 的封包類別與追加包腳本都使用 Forge 1.12 的 SimpleNetworkWrapper；RTMR 以 Architectury 的 NetworkManager 重新實作它，"
        "並依使用者決定強化客戶端→伺服器封包的檢查：只擋濫用，正常遊玩與 1.12 相同。")

C = "common/src/main/java/tw/com/c_trec/rtmr/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="nt-wrapper">SimpleNetworkWrapper 相容（compat/net）</h2>')
    P.append(h.why("<p>追加包 JS 會呼叫 " + c("RTMCore.NETWORK_WRAPPER.sendToAll(...)") + "，所以公開方法的名稱與簽章必須維持不變；1.20.1 改用 Architectury " + c("NetworkManager") +
                   "，在 Fabric 上與 1.20.4 版是同一個 play channel（PORTING.md 2026-11-21）。</p>"))
    P.append(h.how("<p>每個 wrapper 一個頻道 " + c("<name>:main") + "；payload＝1 位元組識別碼＋訊息的 " + c("toBytes") + "。同一訊息類別在兩端以不同 ID 註冊時「最後註冊者勝」，與 Forge 的 "
                   + c("FMLIndexedMessageToMessageCodec") + " 相同。處理器在網路執行緒執行，回傳非 null 時把回覆送回發送者；需要遊戲狀態的處理器自己排到伺服器執行緒（fixRTM " + c("ThreadUtil") +
                   "）。移植新增 " + c("sendToTracking(msg, entity)") + "：只送給正在追蹤該實體的玩家。" + c("IMessage") + "、" + c("IMessageHandler") + "、" + c("MessageContext") +
                   "（" + c("ctx.side") + "、" + c("getServerHandler().player") + "）、" + c("ByteBufUtils") + "、" + c("TargetPoint") + "（維度改為 level key）照 Forge 1.12 的形狀提供。</p>"))
    P.append(h.code(C + "compat/net/SimpleNetworkWrapper.java", 85, 108, notes={87: "讀 1 位元組無號識別碼，查工廠；未知識別碼直接忽略。", 89: "依訊息類別查本端的處理器（Forge 每端各自一張表）。", 93: "在網路執行緒處理，有回覆就送回。", 100: "送出時查識別碼；未登錄就丟 IllegalArgumentException。"}))

    P.append('<h2 id="nt-guard">客戶端→伺服器封包的檢查（PacketGuard）</h2>')
    P.append(h.why("<p>2026-11-12 回報的問題：" + c("PacketSyncItem") + " 可依名稱改寫任一玩家的容器、" + c("PacketCollisionObj") + " 可改任一模型組的碰撞面、" + c("PacketMarkerRPClient") +
                   " 可對任意座標寫入軌道位置並建軌、模型包下載可被重複觸發、" + c("/ngt") + " 讓伺服器對外連線。使用者決定（2026-11-12、11-14）：只擋濫用，正常遊玩與 1.12 相同。</p>"))
    P.append(h.how("<p>" + c("PacketGuard.canSee") + "：目標在傳送者世界的已載入區塊、且水平距離在伺服器視距＋1 區塊內；" + c("inReach") + "：在原版容器距離 8＋2＝10 格內（右鍵開啟的畫面）。"
                   "兩者都先檢查區塊是否已載入，偽造座標不會載入或生成區塊。各封包的修改處以 " + c("port (security, user decision …)") + " 註解標示。</p>"))
    P.append(h.code(C + "network/PacketGuard.java", 27, 52, notes={28: "座標為 null 或區塊未載入（hasChunkAt 不觸發載入）：一律拒絕。", 31: "可見範圍＝（伺服器視距＋1）× 16。", 47: "inReach：先查區塊，再以方塊中心的 3D 距離 ≤ 10 格判定。"}))
    P.append(h.table(["封包／功能", "檢查（PORTING.md）"], [
        [c("PacketSyncItem"), "名稱必須是送出者本人、正開著 ContainerNPC、格子編號在容器內"],
        [c("PacketCollisionObj"), "只接受 RTM 視為 OP 的玩家；只限真實模型組與 collisionParts 列出的零件；頂點數超過封包內容即拒絕"],
        [c("PacketMarkerRPClient"), "目標是已載入區塊中、玩家可修改且未被保護的標記；只寫入群組範圍內（±2×GeneratingDistance、高差 ≤ 2×GeneratingHeight）；玩家在 72 格內"],
        ["模型包下載 getModelPack", "同一玩家上傳中或距上次 &lt; 5 秒：忽略"],
        [c("/ngt"), "權限 0 → 2"],
        ["售票機", "只在開著 ContainerTicketVendor 且 stillValid 時掉落車票；與原版關閉容器封包同一佇列"],
        [c("PacketNBT"), "只接受 10 格內 NPC 的 menu、特定方塊實體、自己手持的特定物品；附魔等鍵保留伺服器值"],
        ["StartCrafting／setTrainTab／TMacro", "必須是開著的那台工作台／只改自己／司機 NPC 在 inReach"],
        ["notch、DataMap、SetTrainState、SelectResource", "目標須 canSee"],
        ["MCTE PacketFilter／PacketGenerator", "需本人、需編輯器與權限、需手持 generator"],
        [c("ThreadUtil") + " 伺服器佇列", "逐一 try/catch：單一格式錯誤的封包不會讓伺服器停機"],
    ], cls="small", widths=["30%", "70%"]))
    P.append(h.code("common/src/main/java/jp/ngt/rtm/network/PacketNoticeHandlerServer.java", 80, 92, notes={83: "送出者目前開的容器必須是 RTM 工作台且 stillValid（1.12 直接強制轉型、不檢查）。", 87: "tileAt 不會載入區塊。", 88: "必須正是該容器所屬的工作台。"}, title="例：StartCrafting（原 RTM 類別的移植修改）"))
    P.append(h.result("<p>" + c("SecurityServerSelfTest") + "（" + c("-PrtmSectest") + "）：2026-11-12 26 項 PASS（連跑兩次）；2026-11-14 新增 29 項，合計 57 PASS／0 FAIL。commandtest 107 PASS。</p>"))
    P.append(h.risk(h.ul([
        "「isConnected」每次對全體廣播；" + c("PacketCollisionObj") + " 仍在網路執行緒寫入模型組；專用伺服器上 collisionParts 碰撞要等第一位 OP 進服才生效。",
        "需使用者決定、未改（PORTING.md）：售票機與 ARTPE 在開著容器時可無限領取、「speaker」共用清單任何人都能改、裝飾模型可被同名覆蓋、MCTE 自訂濾鏡可執行任意 JS（需 useEditor）、撬棍偏移畫面可改模型名。",
    ])))

    P.append('<h2 id="nt-mp">多人：模型清單、伺服器設定與站立同步</h2>')
    P.append("<p>伺服器只在玩家加入時送一次模型組名稱；加入者只收自己已註冊的模型組中找得到的名稱。" + c("ConnectScreenMixin") + "（第 4 章）讓客戶端在加入伺服器前先等本機模型包建構完成。"
             + c("PacketServerSettings") + "（S→C，加入時與設定變更時）送 " + c("Rail/disableAutoSplitByDefault") + "：軌道由伺服器鋪設，客戶端的模型畫面要顯示伺服器的預設值（使用者決定 2026-11-28）。"
             "可站立地板的 " + c("PacketStandingReport") + "／" + c("PacketStandingSync") + " 見第 7 章；伺服器只在目標是列車、座標有限、距離 &lt; 48 格、位置在車形狀內（餘裕 1.5、連結處 1.2）時採用回報，否則令客戶端下車。</p>")
    P.append(h.table(["多人測試（PORTING.md 2026-11-12）", "修正前", "修正後"], [
        ["正式 jar LAN、加入者模型包延後 90 秒", "3 PASS／12 FAIL（SMP 表 0／4627）", "15／0"],
        ["專用伺服器＋2 加入者", "—", "伺服器 10／0，加入者 16＋15 PASS"],
    ], cls="small"))
    P.append(h.test("<p>" + c("MpSelfTestClient") + "／" + c("MpSelfTestServer") + "：" + c("-PrtmMptest=lan|join") + "、" + c("runServer -PrtmMptest") + "，或 " + c("sh tools/mptest.sh lan|server") +
                    "：以真正的第二個客戶端驗證模型清單同步、模型選擇 GUI、標記建軌、放置列車在各客戶端一致。" + c("NetServerSelfTest") + "（" + c("-PrtmNettest") + "）：NGTLib 保護、封包往返。</p>"))
    return "\n".join(P)
