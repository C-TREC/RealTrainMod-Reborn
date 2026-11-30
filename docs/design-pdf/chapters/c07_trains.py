# -*- coding: utf-8 -*-
ID = "trains"
TITLE = "列車與實體"
LEAD = ("本章是 RTMR 在列車實體上新增的行為：可站立地板（2026-11-28 重做）、原地下車、玩家模型隨超高傾斜、行駛中列車的準星點選與伺服器點擊距離、"
        "車輛追蹤與幽靈車修正、區塊卸載時的轉向架，以及每個實體都會跑的掛鉤的效能索引。")

C = "common/src/main/java/tw/com/c_trec/rtmr/"
S = C + "train/standing/"


def build(h):
    c = h.c
    P = []
    P.append('<h2 id="tr-standing">可站立地板（train/standing）</h2>')
    P.append(h.why("<p>使用者決定（2026-11-28）重做 AppleExtended 的 " + c("TrainPlatformHandler") + "／" + c("PlayerCameraTrain") + "：AE 在雙端每 tick 大範圍搜尋實體、以世界座標帶著玩家移動，"
                   "在坡道與超高上會滑動、與世界方塊互相干擾。新的作法讓站在車上的實體活在車廂的模型座標裡。</p>"))
    P.append(h.how("<p>站在車上的實體以「車廂座標」記錄（" + c("Standing") + "，存在實體本身的欄位，沒站在車上的實體每次只多讀一個欄位）。位置每 tick 由車廂姿態（" + c("CarPose") +
                   "＝與 " + c("RenderVehicleBase") + " 描繪車體相同的平移＋Y(yaw)、X(−pitch)、Z(roll)，模型 y＝0 是地板）換回世界座標。" + c("Entity#move") + " 由 " + c("EntityStandingMixin") +
                   " 改在車廂座標裡進行：水平輸入只依車廂 yaw 換算、重力沿車廂上下；只和車廂自己的形狀碰撞（" + c("CarShape") + "：地板＋" + c("collisionParts") + " 面轉成的方塊，尊重 "
                   + c("exclusionParts") + "，連結處地板延伸 1.2 m 到隔壁車）；不碰世界方塊、不窒息、不被推出方塊。對象：玩家、生物、掉落物、經驗球。</p>"))
    P.append(h.layers([
        ("用戶端", [("StandingClient", "自己的玩家：上車、放到車廂位置、傳送時下車；有變動才回報（至少每秒一次）", "blue", 2), ("StandingCamera", "視角記在車廂座標；超高成為畫面傾斜", "blue", 1), ("PlayerCantRenderMixin", "玩家模型隨超高傾斜", "blue", 1)]),
        ("封包", [("PacketStandingReport（C→S）", "自己站在哪節車的哪個位置", "orange", 1), ("PacketStandingSync（S→C）", "每節車只送有變動者＋離開的實體，每秒一次完整更新", "orange", 1)]),
        ("伺服器", [("StandingServer", "每維度每 tick 結束：生物／掉落物上車（每節車一次區域查詢）、放到車廂位置、檢查玩家回報", "green", 2), ("ServerEntityStandingMixin／ServerGamePacketListenerStandingMixin", "比照乘客：不送位置封包、不做移動檢查", "green", 2)]),
        ("共通", [("StandingPhysics", "車廂座標中的原版移動、上台階、蹲下不走出邊緣、上下車", "purple", 2), ("CarPose／CarShape", "姿態換算、可站立範圍", "purple", 1), ("EntityStandingMixin", "Entity#move 改走車廂", "purple", 1)]),
    ], "可站立地板的分工（由下而上：最下層的共通物理是基礎）：自己的玩家由用戶端模擬並回報，其他實體由伺服器模擬"))
    P.append(h.code(S + "StandingPhysics.java", r"public static void move\(Entity e, Standing s, Vec3 worldMovement\)", r"^    }", notes={
        r"Vec3 m = pose.movementToLocal\(worldMovement\)": "原版算好的移動量（世界座標）換成車廂座標：水平只依 yaw、上下沿車廂。",
        r"e.isSteppingCarefully\(\) && e.onGround\(\)": "蹲下時不走出地板邊緣（原版 maybeBackOffFromEdge 的車廂版）。",
        r"shape.collect\(": "只收集車廂自己的碰撞形狀（地板、collisionParts）。",
        r"Vec3 done = collide\(": "原版的碰撞演算法（含上台階）套在這些形狀上。",
        r"place\(e, s, pose\);": "把實體放到車廂座標對應的世界位置。",
        r"leave\(e, s, pose, done": "走出地板範圍（或從地板掉下）：換到連結的車或下車。"}, title="StandingPhysics#move"))
    P.append(h.code(S + "StandingPhysics.java", r"private static boolean stepOffOntoFreeSpace\(Entity e\)", r"^    }", notes={
        r"getBlockCollisions\(e, box\)": "車上不碰世界方塊，走出的瞬間落點可能在方塊裡（略高於地板的月台、牆）。",
        r"up > e.maxUpStep\(\)": "頂面在一步高度內（玩家 0.6）就站上去；否則回傳 false：不離開、退回這一步（當作牆）。"}, title="走下車時的落點（2026-11-30 修正：使用者回報會沉進方塊）"))
    P.append(h.code(C + "mixin/EntityStandingMixin.java", 42, 74, notes={42: "Entity#move 開頭：站在車上就改在車廂裡移動並取消原版移動。", 61: "不會窒息。", 68: "不被推出方塊（車廂會穿過方塊，例如低隧道）。"}))
    P.append(h.code(S + "StandingServer.java", r"public static void onReport", r"^    }", title="伺服器檢查玩家回報的車內位置"))
    P.append(h.table(["使用者決定（PORTING.md 2026-11-28／30）", "內容"], [
        ["側面", "整面可走出；走出／被推出時帶走車廂在該點的速度（2b／3b）"],
        ["生物", "在車上停止尋路與移動輸入（" + c("MobStandingMixin") + "），轉頭、攻擊、被推照常"],
        ["座椅", c("EntityFloor") + " 沒有碰撞箱＝1.12 AE（1.7.10 K 的座椅是實心的）；使用者確認保留可穿過座椅"],
        ["視角", c("enableCantCamera") + "（appleextended.cfg render）關閉時只跟 yaw；座位與駕駛席仍用 AE 的 " + c("PlayerCameraCant")],
        ["玩家模型", "站立或坐著時身體與頭隨車廂超高傾斜（1.12 是直立）；臥鋪（座位類型 3）維持自己的姿勢"],
    ], cls="small", widths=["22%", "78%"]))
    P.append(h.code(C + "mixin/client/PlayerCantRenderMixin.java", r"@Inject\(method = \"render", r"this.rtm\$cantPushed\+\+;", notes={
        r"float roll = car.prevRotationRoll": "內插的車廂 roll。",
        r"Axis.YP.rotationDegrees\(carYaw\)": "繞玩家所在點、沿車廂長軸旋轉：Y(yaw) → Z(roll) → Y(−yaw)，與車體相同的滾轉、不含坡度。"}, title="PlayerCantRenderMixin（使用者決定 2026-11-30）"))
    P.append(h.test("<p>" + c("StandingSelfTest") + "（" + c("-PrtmStandingtest") + "）：兩節連結的 223 在平直軌道、一節在坡度＋超高的軌道上；上車、穿過車內方塊、走過連結處、村民與掉落物上車、"
                    "列車開動時伺服器與用戶端位置一致、從行駛中的列車側面走出時帶著車速、坡道超高車上行走時腳不離地板且畫面傾斜等於超高、被傳送時下車、月台（半磚 0.25 高）踏上、牆擋住（2026-11-30：41／0）。</p>"))

    P.append('<h2 id="tr-dismount">原地下車</h2>')
    P.append(h.why("<p>使用者決定（2026-11-13）：玩家從列車（駕駛座或座位）下車時留在原本坐的位置，由列車地板接住；1.12 的 " + c("fixRiderPosOnDismount") + " 會把玩家移到碰撞箱旁 0.5 格。"
                   "調查發現原先推測的「位置封包比乘客封包先到」並不成立，所以這是新加的行為而非修正。該位置（站立的碰撞箱）與方塊重疊時退回 1.12 的車旁位置。</p>"))
    P.append(h.code("common/src/main/java/jp/ngt/rtm/entity/vehicle/EntityVehicleBase.java", r"public void fixRiderPosOnDismount", r"AABB vehicleAABB = null;", notes={r"this.level\(\).isClientSide \|\| \(jp.ngt.rtm.RTMConfig.dismountInPlace": "用戶端不修正（由伺服器決定）；伺服器在 dismountInPlace 開啟且座位處沒有方塊時不移動玩家。"}, title="EntityVehicleBase（原 RTM 類別的移植修改）"))
    P.append(h.cfg("<p>" + c("config/rtm.cfg Entity/dismountInPlace") + "（預設 true，伺服器端，立即生效）。只影響「玩家 × 列車」；生物、NPC、汽車／船／飛機維持 1.12。"
                   "用戶端不再執行玩家的位置修正：由伺服器決定，1.20 在乘客變更封包後立刻重送位置。測試：" + c("DismountSelfTest") + "（" + c("-PrtmDismounttest") + "），EMU800 包 83 PASS／0 FAIL。</p>"))

    P.append('<h2 id="tr-pick">行駛中列車的準星點選（VehiclePick）</h2>')
    P.append(h.why("<p>準星點選（" + c("GameRenderer#pick") + " → " + c("ProjectileUtil#getEntityHitResult") + "）用實體碰撞箱＝上一個 tick 結束時的位置，畫面卻在兩個 tick 之間內插。RTM 又在一個 tick 內不同時間擺放零件："
                   "轉向架在車廂移動前（" + c("BogieController#updateBogies") + "），座位／地板在車廂移動後。所以轉向架的碰撞箱落後畫出的轉向架 pt×v，座位的碰撞箱超前 (1−pt)×v"
                   "（v＝每 tick 行駛距離：100 km/h 1.39 格、200 km/h 2.78 格），而碰撞箱只有 2.75（轉向架）／1.0（座位）寬。1.12 AE 與 1.7.10 K 的程式順序相同，同樣有此偏差。</p>"))
    P.append(h.flow([
        ("GameRenderer#pick(partialTicks)", "GameRendererVehiclePickMixin 包住 getEntityHitResult", "blue"),
        ("VehiclePick.begin(pt)", "記下 partial tick：只有這段期間作用", "green"),
        ("Level#getEntities（候選）", "ProjectileUtilVehiclePickMixin：範圍放寬 10 格找 RTM 車輛（600 km/h 一 tick 的行程）", "orange"),
        ("Entity#getBoundingBox", "RTM 車輛／轉向架／座位：移到這一幀描繪的位置", "orange"),
        ("原版射線判定", "照常；其他實體與投射物不受影響", "gray"),
        ("VehiclePick.end()", "", "green"),
    ], "準星點選期間才把 RTM 車輛的箱子移到描繪位置", cols=3, bw=215, bh=60))
    P.append(h.code(C + "client/VehiclePick.java", r"private static net.minecraft.world.phys.Vec3 bogiePos", r"^    }", notes={
        r"float\[\]\[\] pos = train.getResourceState\(\)": "轉向架在車型設定中的位置。",
        r"v.rotateAroundX\(train.xRotO": "與 RenderBogie#renderBogie 相同：以內插的車體 pitch／yaw 旋轉，加上內插的車體位置。"}, title="VehiclePick#bogiePos：與 RenderBogie 相同的姿態計算"))
    P.append(h.code(C + "mixin/client/ProjectileUtilVehiclePickMixin.java", r"@WrapOperation\(method = GET_ENTITY_HIT_RESULT, at = @At\(value = \"INVOKE\",\s*$", r"^}", notes={
        r"VehiclePick.addCandidates": "加入畫出的箱子可能在範圍內的 RTM 車輛。",
        r"VehiclePick.pickBox": "以描繪位置的箱子判定。"}))

    P.append('<h2 id="tr-reach">伺服器的點擊距離（VehicleInteractReach）</h2>')
    P.append(h.why("<p>用戶端描繪的列車比伺服器晚約 6 tick（AE 的快照內插 " + c("RENDER_DELAY_TICKS = 6") + "）加上延遲；原版伺服器檢查互動（眼睛到伺服器碰撞箱 &lt; 6 格；Forge 47：" + c("canReach(entity, 3.0)") +
                   "）。站在車外的玩家點行駛中的列車，約 60–90 km/h 以上會被伺服器默默拒絕（1.12 同樣）。使用者決定（2026-11-30）放寬。</p>"))
    P.append(h.code(C + "train/VehicleInteractReach.java", r"public static boolean withinLagged", r"^    }", notes={
        r"car == null \|\| car.isRemoved\(\)": "只限 RTM 車輛本體、跟著車的轉向架與零件；乘坐或站在 RTM 車上的玩家維持原版（伺服器上隨車移動，原本就準）。",
        r"int ticks = lagTicks": "往回 min(renderDelay＋2＋ceil(延遲/50 ms)（最多 8）, 16) tick。",
        r"trail.get\(n, p\)": "VehicleTrail：該車在本伺服器上每 tick 記錄的位置（24 個）。",
        r"step > MAX_STEP_PER_TICK": "一 tick 跳超過 16 格（傳送）就停止。",
        r"MAX_SHIFT \* MAX_SHIFT": "最多回推 64 格。",
        r"box.move\(dx, dy, dz\).distanceToSqr\(eye\) < maxDistSq": "沿路徑每 0.5 格取樣，任一位置在同一觸及距離內即接受。"}))
    P.append(h.code("fabric/src/main/java/tw/com/c_trec/rtmr/fabric/mixin/ServerGamePacketListenerInteractMixin.java", r"@WrapOperation", r"^    }", notes={
        r"d >= ServerGamePacketListenerImpl.MAX_INTERACTION_DISTANCE": "原版判定不過時才另外檢查；通過就回傳距離 0。"}, title="Fabric：包住 handleInteract 的距離計算（Forge 版包 canReach）"))
    P.append(h.result(h.table(["PickSpeedSelfTest（站在車外 2.9 格，點畫面上 2.8 格內的車體／轉向架／座位）", "放寬前", "放寬後"], [
        ["100 km/h", "3／13（座位 0／10）", "<b>13／13</b>"], ["200 km/h", "0／13", "<b>13／13</b>"], ["接近中 24–40 格、通過後 40 格以上", "0／4", "0／4（仍拒絕）"],
        ["站在 200 km/h 的車上點 15.9 格外的座位", "拒絕", "拒絕"],
    ], cls="small") + "<p class='small muted'>PORTING.md 2026-11-30，" + c("-PrtmPickspeedtest") + " 36／0（Fabric；Forge 只建置）。</p>"))

    P.append('<h2 id="tr-track">車輛追蹤、幽靈車與區塊卸載</h2>')
    P.append("<p>" + c("ServerEntityMixin") + " 重現 fixRTM 的 " + c("newEntityTrackerEntry") + "：RTM 車輛與轉向架不送原版的移動／速度封包，改由 " + c("VehicleTrackerEntry") +
             " 每 updateInterval tick 送 " + c("PacketVehicleMovement") + "；乘客改變時送乘客封包，並把下車的玩家拉回伺服器位置。</p>")
    P.append(h.code(C + "mixin/ServerEntityMixin.java", 42, 67, notes={47: "取消原版 sendChanges：不送移動或速度封包。", 53: "下車的玩家以 connection.teleport 拉回伺服器位置（1.20 新增，1.12 沒有）。", 62: "每 updateInterval tick 送 PacketVehicleMovement 給追蹤者。"}))
    P.append(h.why("<p>使用者回報（2026-11-15，1.12.2 有同樣的錯誤）：列車離開視野再回來時，模型在預設 223 與所選模型間閃爍，或留下「幽靈車」。原因是 fixRTM 的 NotifyUntracked（客戶端在實體移除時通知伺服器）"
                   "與重新追蹤競爭：1.20 客戶端只依伺服器指示移除實體，通知只會晚到，於是伺服器剛重新追蹤又把玩家移出追蹤集合。修正：伺服器忽略 NotifyUntracked（保留註冊以維持協定相容），客戶端不再送出；"
                   + c("TickProcessQueue") + " 的跨執行緒清單改為同步。" + c("RetrackSelfTest") + "：修正前 14 PASS／17 FAIL（每輛車 140 tick 內重建 26–39 次、35–80% 的幀畫成 223、殘留 3 輛車＋6 個轉向架），修正後 31／0。</p>", "幽靈車與 223 閃爍"))
    P.append(h.code("common/src/main/java/jp/ngt/rtm/entity/train/EntityBogie.java", r"private static boolean isDead\(Entity entity\)", r"^    }", notes={
        r"reason != Entity.RemovalReason.UNLOADED_TO_CHUNK": "隨區塊卸載的車在 1.12 不算死亡（isDead 仍為 false），編成照樣帶著它走；用 isRemoved() 時行駛中編成的轉向架會失去列車而「Ticking entity」NPE。"}, title="EntityBogie（2026-11-29 修正）"))
    P.append(h.test("<p>" + c("TrainServerSelfTest") + " 的 " + c("-Drtm.trainservertest.unload=true") + "：讓編成中非前頭的車與轉向架照區塊卸載的方式離開世界，再讓編成行駛。</p>"))

    P.append('<h2 id="tr-perf">實體掛鉤的效能索引（EntityPerfIndex）</h2>')
    P.append(h.why("<p>使用者的 profile（2026-11-15）：每個實體每次移動都跑 " + c("CollisionPartsMixin") + "（1.12 " + c("GetCollisionBoxesEvent") + " 的重現：在 ±10.5 格內 " + c("Level#getEntities") +
                   " 找有 collisionParts 的模型）與 " + c("ConveyorEntityMixin") + "（每個實體每 tick 讀框內每格方塊找輸送帶）。</p>"))
    P.append(h.how("<p>" + c("EntityPerfIndex") + "（行為相同）：每個 Level 一個 " + c("IResourceSelector") + " 實體的集合（" + c("EntityPerfIndexMixin") + " 在 " + c("Entity#setLevelCallback") +
                   " 登錄）——沒有這種實體就跳過掃描，有則以它們共同的最具體類別查詢；輸送帶則每個區段一個「哪些格是鷹架」的 4096 位元表（" + c("LevelChunkSectionPerfMixin") +
                   "，只為有過此方塊的區段配置，每次寫入精確更新）與每個 Level 的「可能有鷹架的區塊」集合，沒有就直接略過。兩者都曾逐次與原程式比對驗證（對照路徑已於 2026-11-28 刪除）。</p>"))
    P.append(h.risk("<p>直接改寫 PalettedContainer（不經 " + c("LevelChunkSection#setBlockState") + "）的模組會讓位元表過時；原版、RTM、WorldEdit 類工具都經過 setBlockState。</p>"))
    return "\n".join(P)
