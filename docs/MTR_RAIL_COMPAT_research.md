# RTM 列車行駛於 MTR 軌道：可行性與設計調查（2026-11-12）

> 純調查，未修改移植原始碼。對象：本移植（`RTM_Fabric1204`）＋ 使用者 Prism 實例中的
> `MTR-fabric-4.0.5+1.20.4.jar`（複本與反編譯結果在 scratchpad `mtr_research/`，Vineflower 1.9.3 反編譯、javap 核對簽名）。
> GitHub：`Minecraft-Transit-Railway/Minecraft-Transit-Railway` 的 `4.0.6` 分支（gradle.properties 仍是 `version=4.0.5`），
> Transport Simulation Core（TSC）= `Minecraft-Transit-Railway/Transport-Simulation-Core`，**兩者皆 MIT**（jar 內 `fabric.mod.json` 亦標 MIT；
> jar 根目錄的 LICENSE 是內嵌函式庫 LogisticsCraft 的）。

## 0. 結論摘要

- **可行，而且比預期單純。** RTM 的列車移動是「純伺服器端＋純空間查詢」：每 tick 台車往前推一步 →
  找該點底下的軌道 → 取該軌道 `RailMap` 上的最近點（`EntityBogie.updateBogiePos` / `resetRailObj` / `getRail`）。
  客戶端只做插值（`EntityBogie.updatePosAndRotationClient`），不查軌道。所以只要在伺服器端把 MTR 軌道包成 RTM 的 `RailMap`
  並接到「這個座標底下是哪條軌道」這個查詢上，就能跑。**不需要新封包、不需要客戶端預測。**
- MTR 4.0.5 的軌道資料全在 TSC 的 `Simulator`（每個維度一個）。預設（`config/mtr.json` → `server.useThreadedSimulation=false`，
  使用者實例也是 false）在**伺服器主執行緒**的 START_SERVER_TICK 執行，與實體 tick 同一執行緒 → 讀取安全。
  開了 threaded 時是獨立執行緒，需用快照（設計見 §1.4）。
- 幾何是解析式：每條 Rail = 至多兩段（直線或圓弧）＋ 縱斷面函數；`RailMath.getPosition(distance, reverse)` 是公開純函數，
  可直接實作 RTM `RailMap` 子類別，精度優於 RTM 自己的 Bezier 取樣。**MTR 沒有超高（cant）**，roll 恆 0。
- 主要設計工作在**分岐**：MTR 的節點可接多條軌道，但 MTR 自己沒有「道岔開向」（MTR 列車依預先計算的路徑走，手動駕駛也只控制速度）。
  需要我們定義選線規則（建議：預設走最直的分支，節點方塊有紅石訊號時走分歧，等同 RTM 標記紅石切換）。
- 不需要的：客戶端幾何同步（MTR 雖然會把附近軌道同步到客戶端，但 RTM 用不到）。
- 不能用的（MTR 軌道上）：RTM 軌道模型/道碴/軌道腳本、超高、轉車台、標記系功能、軌道殘響音；ATC/列車偵測器/車檔需要額外適配（Phase 4）；
  MTR 號誌、MTR 列車、MTR 列車感應器都看不到 RTM 列車（Phase 5 可部分補）。
- 估計：核心（Phase 0–3：單軌行駛＋跨節點＋放置＋分岐）約 6–7 人日；全部含地上設備與 MTR 號誌互動約 10 人日。

---

## 1. MTR 4.0.5 的軌道資料模型

### 1.1 類別與位置（jar 內類別名**未混淆**；遊戲類別為 intermediary；fastutil 重新定位到 `org.mtr.libraries.*`）

| 類別 | 重點（javap 已確認） |
|---|---|
| `org.mtr.core.data.Rail extends RailSchema extends TwoPositionsBase` | `public final RailMath railMath`；`getStartAngle(boolean)`/`getStartAngle(Position)`；`getSpeedLimitKilometersPerHour(boolean)`、`getSpeedLimitMetersPerMillisecond(Position)`；`isPlatform/isSiding/canTurnBack/canAccelerate`；`getTransportMode()`；`closeTo(Position,double)`（AABB 檢查）；`getHexId()`（`TwoPositionsBase`）。`position1/2`、`angle1/2`、`shape`、`verticalRadius` 是 `protected`。 |
| `org.mtr.core.data.RailMath` | `public Vector getPosition(double, boolean)`、`getLength()`、`getShape()`、`getHorizontalRadii()`、`getVerticalRadius()`、`render(...)`、`public final long minX..maxZ`（中心線 AABB）。`h1,k1,r1,tStart1,tEnd1,…,reverseT1,isStraight1…` 為 private final。 |
| `org.mtr.core.data.Data`（abstract；`Simulator`、`ClientData`/`MinecraftClientData` 都繼承） | `public final ObjectArraySet<Rail> rails`、`public final Object2ObjectOpenHashMap<String,Rail> railIdMap`、`public final Object2ObjectOpenHashMap<Position, Object2ObjectOpenHashMap<Position, Rail>> positionsToRail`、`public void sync()`。 |
| `org.mtr.core.simulation.Simulator extends Data` | `public final String dimension`（例 `minecraft/overworld`）、`public void run(Runnable)`（排入模擬執行緒）、`tick()`。 |
| `org.mtr.core.Main` | `private final ObjectImmutableList<Simulator> simulators`；`manualTick()`、`sendMessageC2S(Integer worldIndex, QueueObject)`。 |
| `org.mtr.mod.Init` | `private static Main main`；`public static <T> void sendMessageC2S(String key, MinecraftServer, World, SerializedDataBase, Consumer<T>, Class<T>)`（參數是 MTR 的 `org.mtr.mapping.holder.*` 包裝型別）。 |
| `org.mtr.mod.client.MinecraftClientData` | `getInstance()`；`railWrapperList`、繼承的 `rails/positionsToRail`。 |
| `org.mtr.mod.block.BlockNode` | 軌道節點方塊（`FACING`、`IS_45`、`IS_22_5`、`IS_CONNECTED`），碰撞箱為空；`onUse2` 沒拿刷子時回 FAIL（→ 物品的 useOn 仍會被呼叫）。 |

### 1.2 伺服器端：在哪、誰在動它
- `Init.init()` → `registerServerStarted` 建 `new Main(<world>/mtr, port, useThreadedSimulation, useThreadedFileLoading, …, dimensions)`，
  每個維度一個 `Simulator`。
- **存檔**：`<world>/mtr/<namespace>/<path>/rails/<2 位 hex>/<railHexId>`，每條軌道一個 MessagePack 檔（`FileLoader`）；
  舊 3.x 格式由 `org.mtr.legacy.data.LegacyRailLoader` 讀入。每 30 秒自動存檔。外部不應直接讀檔（會落後）。
- **執行緒**：
  - `useThreadedSimulation=false`（預設；使用者 `mtr.json` 也是 false）：`registerStartServerTick` 中 `main.manualTick()`
    → 每個 `Simulator.tick()` 在**伺服器主執行緒**、世界 tick 之前執行。所有軌道增刪（`UpdateDataRequest`/`DeleteDataRequest`
    → `sync()`）都在這裡處理（C2S 訊息佇列 `messageQueueC2S` 在 `Simulator.tick` 尾端處理）。實體 tick 時資料一致。
  - `useThreadedSimulation=true`：`ScheduledExecutorService` 每 10 ms 跑一次 `Simulator::tick`。此時 `rails`/`positionsToRail`
    會在別的執行緒被 `sync()` **clear 後重建**（非原子），伺服器執行緒直接讀會競態。
  - **不可阻塞模擬執行緒**：不要從伺服器執行緒同步等待 `Simulator.run()` 的結果；MTR 自己在 `sendWorldTimeUpdate` 等不到回應時會
    「Transport Simulation Core not responding; stopping Minecraft server!」。
- **沒有公開 API、沒有變更事件**。對外只有字串鍵的操作（`OperationProcessor`：`get_data`、`update_data`、`delete_data`、`rails`、
  `block_rails` …），全是非同步佇列。
- **空間索引**：只有 `positionsToRail`（以「節點方塊座標」為鍵，查某節點連到哪些軌道是 O(1)）。「某點附近有哪些軌道」MTR 自己也是
  全表掃描 `rail.closeTo(...)`（`DataRequest.getData`）。→ 我們要自建網格索引。
- `Rail` 物件的幾何（`railMath`、端點、角度、速限）全是 final；修改軌道時 MTR 是**換一個新 Rail 物件**（`Rail.copy(...)` / 新增）。
  所以舊參考在別的執行緒讀幾何是安全的（只是可能過期一 tick）。

### 1.3 客戶端
- `InitClient`：區塊載入等時機送 `PacketRequestData(new DataRequest(uuid, 相機方塊座標, 視距×16))`，伺服器回傳該半徑內的
  rails（`DataResponse.write()` → `MinecraftClientData.sync()`）。軌道增刪由 `PacketUpdateData`/`PacketDeleteData`（ResponseType.ALL）廣播給該世界所有玩家。
- 封包在**客戶端主執行緒**處理（`RegistryClient` 把 `MinecraftClient::execute` 傳給 `PacketBufferReceiver.receive`）。
- 只有視距內的軌道 → **客戶端資料不完整，不適合作為移動依據**。好在 RTM 不需要（§4.4）。

### 1.4 RTM 怎麼讀（建議）
1. **取得 Simulator**：
   - 主要：選用的 Mixin（`@Pseudo`，目標 `org.mtr.core.data.Data#sync` 的 TAIL，`require = 0`，放在獨立的 `rtm.mtr.mixins.json`
     ＋ `IMixinConfigPlugin` 只在 `FabricLoader.isModLoaded("mtr")` 時套用）。`this instanceof Simulator` 時以 `simulator.dimension`
     登錄。Simulator 建構子最後會呼叫 `sync()`，所以伺服器啟動時就會登錄全部維度；伺服器停止時清空。
   - 後備：反射 `org.mtr.mod.Init#main` → `org.mtr.core.Main#simulators`（MTR 自己的名稱，正式環境不會被重新對應；不違反
     PORTING.md「不對 MC 成員做字串反射」原則）。
   - 維度鍵：自己用 `level.dimension().location()` 組 `"namespace/path"`（等同 `Init.getWorldId`，免得建 MTR holder 物件）。
2. **快照（兩種模式通用）**：同一個 `Data#sync` TAIL（在模擬執行緒或主執行緒，視模式而定，總之與 MTR 的修改同一執行緒、且此刻資料一致）
   複製 `positionsToRail` 成不可變陣列（節點→[(對端節點, Rail)]），`volatile` 發佈＋版本號。成本 O(軌道數)，MTR 的 `sync()` 本身就是同階。
   伺服器執行緒查詢時若版本變了，才由快照**懶建**網格索引（例：16×16 格 → 與其中心線 AABB 擴張 W 後相交的 Rail 清單）。
   這樣 threaded 模式也安全，且永遠不讀 MTR 正在改的集合。
3. **過濾**：`getTransportMode()==TRAIN`、`railMath.getShape()!=CABLE`、`railMath.getLength()>=0.5`、`Rail.isValid()`（有效性檢查）。
4. **健康旗標**：仿 `FreeEndpointRailResolver.healthy`：任何 `LinkageError`/`RuntimeException` → 本次執行停用相容、log 一次。

---

## 2. 幾何

### 2.1 MTR 的公式（`RailMath`，4.0.5 反編譯）
- 方向：`Angle` 16 方位（22.5° 一格），`E=0°, S=90°`，向量 = `(cos α, sin α)`（x 東、z 南）。
- `Rail` 建 `RailMath` 時把兩端排序：`reversePositions = position1.compareTo(position2) > 0`，`railMath` 一律從「較小」端走向「較大」端。
  端點角度（經 `Rail.getAngles`）是「從該端點進入這條軌道」的方向。
- 水平：至多兩段，參數 `t` 就是弧長（直線段 `|d/dt| = 1`）：
  - 圓弧：`x = h + r·cos(t/r) + 0.5`, `z = k + r·sin(t/r) + 0.5`
  - 直線：`x = h·t + k·(對角?0:r) + 0.5`, `z = k·t + h·r + 0.5`（`h=cos α, k=sin α`，`r` 為截距）
  - 形狀：平行端點 → 直線或 S 形雙圓弧（兩段等半徑）；不平行 → 「直線＋圓弧」或「圓弧＋直線」；不合法 → 全 0（`isValid()` false）。
  - `getPosition(value, reverse)`：`value` 夾到 `[0, L]`，`L = |tEnd1-tStart1| + |tEnd2-tStart2|` = **水平**弧長；`value <= count1` 走第 1 段，
    否則第 2 段。x/z 已含 +0.5（方塊中心）。
- 縱斷面 `getPositionY(value)`（`value` 為水平距離；端點 y 恰為節點方塊 Y）：
  - `QUADRATIC`（預設）：兩段拋物線，前半 `y = y0 + (Δy/2)·(v/(L/2))²`，後半對稱；**兩端斜率 0**，中點最大斜率 `2Δy/L`。
  - `TWO_RADII`：`verticalRadius<=0` → 線性；否則兩端各一段半徑 R 的豎曲線＋中間直線坡（`getVTheta()`）。`verticalRadius` 會被夾到 `getMaxVerticalRadius()`。
  - `CABLE`：纜車下垂曲線（排除）。
- **沒有超高/cant**。
- 渲染高度：預設軌道畫在 `y + 0.065625`（`RenderRails.renderRailStandard`），3D 軌道模型另有 `getModelYOffset()`。
  RTM 標記高度 0 的軌道頂 = `blockY + (0+1)·THICKNESS = blockY + 0.0625`（`RailPosition.init`，`BlockLargeRailBase.THICKNESS`）。
  → 兩者差 0.3 mm，**MTR 軌頂取 `y + 0.0625`，RTM 列車就和放在同高 RTM 軌道上一樣。**

### 2.2 對應到 RTM `RailMap`（`jp.ngt.rtm.rail.util.RailMap`）
RTM 介面：`getStartRP/getEndRP/getLength/getNearlestPoint(split,x,z)/getRailPos(split,i)→{z,x}/getRailHeight/getRailYaw/getRailPitch/getRailRoll`，
索引 `i/split` 是沿線比例（`RailMapBasic` 的 Bezier 以弧長正規化）。台車用 `split = getLength()*360`（`EntityBogie.SPLITS_PER_METER`）。

建議 `RailMapMtr extends RailMap`（放在 `jp.ngt.rtm.compat.mtr.impl`，只有這個套件引用 MTR 類別）：

| RTM 方法 | 實作 |
|---|---|
| `getLength()` | 與 `RailMapBasic` 同語意：`sqrt(Lh² + Δy²)`（`Lh = railMath.getLength()`）。只影響 split 與放置。 |
| `getRailPos(split,i)` | `s = i/split·Lh`；`v = railMath.getPosition(s,false)`；回傳 `{v.z, v.x}`（RTM 是 {z,x}）。 |
| `getRailHeight(split,i)` | `v.y + 0.0625`。 |
| `getRailYaw(split,i)` | RTM 慣例 `yaw = atan2(dx, dz)`（`px += sin(yaw)`、`pz += cos(yaw)`）= `90° − α_MTR`。用解析切線（見下）或 `s±1e-3` 差分。 |
| `getRailPitch(split,i)` | `toDegrees(atan2(dy, ds))`（RTM 的 `lineVertical.getSlope` 也是對水平距離）。 |
| `getRailRoll` | `0`（MTR 無超高）。 |
| `getNearlestPoint(split,x,z)` | 每段直線/圓弧可解析投影：圓弧 `θ=atan2(z-0.5-k, x-0.5-h)`→`t=θ·r` 再依 `tStart/reverseT` 正規化並夾到段內；直線用內積。需要 `h1…reverseT2` 等 private 欄位 → 以反射讀**同一個實例**的值（與 MTR 數值完全一致）；反射失敗時後備：每 0.25 m 取樣找最近點 + 2–3 次牛頓/黃金分割細化（< 1 mm）。最後 `floor(s/Lh·split)`。 |
| `getStartRP/getEndRP` | 合成 `RailPosition(nodeX, nodeY, nodeZ, dir=round(yaw/45)&7, 0)` 再 `setPosition(中心x, y+0.0625, 中心z)`。 |
| `equals/hashCode` | **改以 MTR rail hexId 比較**（基底版只比 startRP 方塊座標；同一節點出發的兩條 MTR 軌道會被當成同一條 → `ItemTrain.checkObstacle`、`collideWithBogie` 誤判）。 |
| `setRail/placeRailBlocks/breakRail/canPlaceRail/createRailList` | 覆寫為 no-op/false（不得在世界放方塊）。 |

效能：後台車的距離搜尋（`updateBogiePos` 的 `indexMin..indexMax` 迴圈）約 `(speed+0.25)·720` 次 `getRailPos`，每次 1 次 sin/cos，可接受；
需要時對同一 tick 的同一 index 做小快取。

### 2.3 精度與接縫
- 節點處兩條軌道端點都是「節點方塊中心」（數值誤差 ~1e-12），高度恰為節點 Y。
- 同一節點上的所有軌道都切於節點方向（節點方塊只有一個軸向，22.5° 步進）→ **平面 yaw G1 連續**。
- 縱向：QUADRATIC 兩端斜率 0 → pitch 連續；`TWO_RADII` 且 R=0（線性坡）在節點有折角（RTM 自己的直線坡軌也有，可接受）。
- 段內兩段（直線/圓弧）接點也是 G1。RTM 索引量化 1/360 m，換軌時 RTM 本來就把 `prevPosIndex` 設 -1 重新找最近點。
- 外觀：MTR 預設軌距與 RTM 轉向架模型可能不一致（純視覺）；車體不會有超高傾斜。

---

## 3. 網路拓撲與分岐

### 3.1 MTR 的拓撲
- 節點 = 方塊座標 `Position`。`positionsToRail.get(P)` = P 連出的所有 (對端, Rail)。`Rail.getStartAngle(P)` = 從 P 進入該軌道的方向。
- 在節點 P，軌道依出發角分成兩「側」：角度 ≈ α 與 ≈ α+180°。由 R 抵達 P 的台車，只能接到**另一側**的軌道；另一側 0 條 = 線路終點，
  ≥2 條 = 對向（facing）分岐需要選擇；從多條那側駛向單一那側（背向/trailing）則唯一。
- 單向：`speedLimit1/2` 其中之一為 0（MTR 畫箭頭；`Data.sync` 的 runway 判斷同樣邏輯）。`getSpeedLimitKilometersPerHour(false)` = 沿 `railMath` 正向行駛的速限。
- **MTR 沒有道岔狀態**：MTR 車輛沿 `Siding`/`Depot` 預先算好的路徑（`PathData` 列表、`railProgress`）走；4.x 手動駕駛（`PacketDriveTrain`）也只改速度不改路徑。

### 3.2 RTM 原本怎麼處理分岐
- 道岔是一整塊 `TileEntityLargeRailSwitchCore`（底座方塊涵蓋整個分岐區域），台車查到它時用
  `getSwitch().getNearestPoint(bogie).getActiveRailMap(world)`（`EntityBogie.resetRailObj`）。
- `Point`（`rail/util/Point.java`）：兩條 `RailMapSwitch` 中**較短者為本線、較長者為支線**；`getActiveRailMap` = 根部標記座標
  `rpRoot.checkRSInput(world)`（有紅石→反位走支線）或 API `setForcedReversed`。道岔是「剛性」的：開向不對時從支線背向進入，
  台車會被投影到作用中的那條 RailMap 上（跳線/脫線），沒有彈簧道岔。換開向時列車還壓在上面也不會鎖定。

### 3.3 建議的 MTR 選線規則（待使用者決定，見 §6）
台車找軌道的順序（`MtrRailProvider.find(bogie, px, py, pz)`）：
1. **保持**：台車目前在 MTR 代理軌道上，且預測點投影到該軌 `s ∈ [−ε, Lh+ε]`、橫向偏差 ≤ 0.125 m（同 AE `FreeEndpointRailResolver` 的門檻）→ 回傳同一軌。
   這一條很重要：分岐根部附近兩條分支在幾公尺內幾乎重疊，純空間查詢會亂跳。
2. **跨節點**：投影超出端點 → 取該端節點 P、另一側的候選軌道：
   - 0 條 → 回傳 null → `MotionState.FLY`（與 RTM 軌道盡頭相同的脫線行為）。
   - 1 條 → 該軌。
   - ≥2 條（對向分岐）→ 依「節點開向」選：預設＝**最直**的一條（節點處曲率最小 → 長度較短 → hexId，確定性），
     **節點方塊（MTR rail node）有紅石訊號** → 走分歧（與 RTM「根部標記有紅石→反位」對應）；3 分支以上可依訊號強度選第 n 條（待定）。
     這是世界狀態的純函數，同一列車所有台車經過同一節點會走同一條（與 RTM 一樣，若列車壓在上面時切換，後面的台車會分家/脫線 —— RTM 同樣如此）。
3. **純空間查詢**（剛放置、區塊重載、從 RTM 軌道接過來）：網格中水平距離 ≤ W（建議 1.5 m，約 RTM 道碴半寬）且軌頂 ≤ `py+2`
   的軌道中，取**最高**者（RTM `getRailFromCoordinates(px, py+2, pz)` 由上往下找第一個軌道方塊），同高取最近，再同則與台車 yaw 最一致者。
4. 單向軌：建議不強制（RTM 列車是手動駕駛，RTM 沒有單向概念），可選擇只在分岐選線時排除逆向分支（待定）。

背向通過開錯的分岐：建議**照台車目前所在的軌道走**（自然行為）；這與 RTM 剛性道岔不同（RTM 會被拉到作用中的線上），屬於 MTR 沒有「道岔區域」概念下的必然差異（待確認）。

RTM ↔ MTR 混合：RTM 軌道優先（先跑原本的 `FreeEndpointRailResolver` 與 `getRailFromCoordinates`，都是 null 才問 MTR），
所以沒有 MTR、或關閉相容時行為完全不變；RTM 軌道末端與 MTR 軌道對齊時可直接接續（反向亦然）。

---

## 4. 移植版的整合點

### 4.1 「這個位置的軌道」所有查詢點
| 位置 | 用途 | 處理 |
|---|---|---|
| `entity/train/EntityBogie.getRail(px,py,pz)`（L303） | **移動**：先 `FreeEndpointRailResolver.resolve`，再 `TileEntityLargeRailBase.getRailFromCoordinates(px, py+2, pz, minY)` | 兩者 null 後 → `MtrRailCompat.findCore(this, px, py, pz)`（Phase 1–3） |
| `EntityBogie.resetRailObj`（L270） | 換軌、`TileEntityLargeRailSwitchCore` 取作用中 RailMap、`onChangeRail`（接縫音） | 代理核心的 `getRailMap(entity)` 回傳 `RailMapMtr`；每條 MTR 軌 = 一個「邏輯軌道」→ 每過一個 MTR 節點響一次接縫音（等同 RTM 換軌） |
| `EntityBogie.onUpdate`（L409–415） | `currentRailObj.colliding = true`、無軌時 `resetRailObj` | 代理核心持有 `colliding`/佔用狀態（Phase 4 偵測器用） |
| `EntityBogie.collideWithBogie`（L564–565） | 連結判斷 `getRailMapFromCoordinates` + `canConnect` | 走 §4.2 的靜態後備即可；`canConnect` 比端點座標，MTR 相鄰軌道成立 |
| `entity/train/EntityTrainBase.updateBlockCollisionState`（L377） | 由軌道核心讀 `getSignal()` → `setSignal`（ATC/ATS） | 代理核心的 signal（由 ATC 寫入，Phase 4） |
| `item/ItemTrain.useOn`（L92）、`computePosRotation`、`checkObstacle`（L163） | **放置**列車、阻擋檢查 | §4.2 靜態後備；`checkObstacle` 依 `RailMap.equals` → 需 hexId 版 equals |
| `item/ItemInstalledObject.setEntityOnRail`（L307） | 放 ATC/偵測器/車檔等於軌道上 | §4.2 後備（Phase 4） |
| `entity/EntityATC.setSignalToRail`、`entity/EntityTrainDetector.onUpdate` | 往下 8 格找 `TileEntityLargeRailBase` | Phase 4：找不到時查 MTR 代理核心 |
| `apple/appleextended/rail/srbxpatch/FreeEndpointRailResolver` | RTM 自由端點接續 | 當 `currentRailObj` 是代理時明確 return null（其 `live()` 檢查本來也會失敗） |
| `TileEntityLargeRailBase.getRailFromCoordinates/getRailMapFromCoordinates`（L125–160，腳本可見） | 上列多處＋腳本（包內 JS：`getRailFromCoordinates` 25 次、`getRailMapFromCoordinates` 1 次、`getCurrentRailObj` 3 次，見 `docs/pack-inventory/js-members.tsv`）；內建 `TrackLayer.js` | 在這兩個靜態方法的 RTM 結果為 null 時加 MTR 後備。影響：只有在 MTR 軌道處，原本回 null 的腳本呼叫會拿到代理物件 |
| `EntityVehicle`（L275/412/429）、`TileEntityMovingMachine`（L389） | 檢查 `BlockLargeRailBase` 方塊 | 不處理（與 MTR 無關） |

### 4.2 代理核心（建議）
`MtrRailCore extends TileEntityLargeRailNormalCore`（**不放進世界**的 BlockEntity；pos = 該 MTR 軌道 railMath 起點節點、state = RTM 一般軌道核心方塊預設狀態、
`setLevel(level)`），每個 (維度, hexId) 一個實例快取（`currentRailObj != 新核心` 的 identity 判斷才會成立，signal/佔用狀態才保得住），
MTR 快照中消失時丟棄。覆寫：`getRailMap/getAllRailMaps`（→ `RailMapMtr`）、`isReberbSound`→false、`isSameLogicalRail`（同 hexId）、
`getResourceState`（預設 `ResourceStateRail`，避免腳本 NPE）、`update/sendPacket/setRemoved/breakLogicalRail` no-op。
理由：`EntityBogie.currentRailObj`、`FreeEndpointRailResolver`、`EntityTrainBase` 的 signal、腳本的 `getCurrentRailObj()` 都以
`TileEntityLargeRailCore` 為型別；用代理可把改動集中在幾個「null 後的後備」，不必重構已驗證的移動程式。
替代方案（把台車改成介面型別）改動面大、且會改到腳本看到的型別，不建議。

### 4.3 放置 RTM 列車到 MTR 軌道
- 玩家右鍵 MTR 節點方塊（`BlockNode.onUse2` 回 FAIL → `ItemTrain.useOn` 照樣被呼叫）或軌道正下方的地面方塊。
- `getRailMapFromCoordinates(world, player, i, j, k)` 的 MTR 後備：在 `(i+0.5, k+0.5)` 附近找軌頂高度落在 `[j, j+2]`
  （點節點＝同高；點地面＝軌道在上一格）的軌道；多條時（分岐根部）以玩家視線方向與軌道 yaw 的夾角選。
- 之後 `computePosRotation`（`getNearlestPoint(128,…)`、yaw/pitch/height）與 `doSpawn` 原樣運作；編成生成時每節車各自落軌。

### 4.4 多人同步
- RTM 列車移動只在伺服器（`BogieController.moveTrainWithBogie` 註明 ServerOnly）；客戶端台車/車體由 `PacketVehicleMovement`
  與 `carYaw/carPitch/carRoll` 插值（`EntityBogie.updatePosAndRotationClient`）。→ **客戶端不需要 MTR 幾何，無新封包。**
- MTR 4.0.5 確實會同步軌道到客戶端（§1.3），但僅視距內；RTM 不使用它。
- MTR 兩端都必須安裝（MTR 本身要求）；`mtrRailCompat` 只在伺服器端有作用。
- MTR 軌道存在於模擬器記憶體，不受區塊載入影響；RTM 列車本來就用 chunk ticket 載入所在區塊。

### 4.5 在 MTR 軌道上**不能用／不同**的 RTM 功能
- RTM 軌道模型、道碴、軌道 render script、`RailMap` 方塊生成（MTR 自己畫軌道）。
- 超高/cant（roll 恆 0）、`cantRandom`；軌道 `reverbSound` 殘響接縫音（一律一般接縫音）。
- 標記系：分岐標記、AE 分段軌道（`TileEntityLargeRailSectionCore`）、SRBX 自由端點、軌道設定 GUI、`relocateRail`、轉車台（`RailMapTurntable`）。
- 道岔動畫/`Point.getMovement`、API `setForcedReversed`（可另為 MTR 節點提供同等 API）。
- ATC、列車偵測器（TrainDetector）、車檔等「放在軌道上的設置物」：需 Phase 4 才能放/作用；`TileEntityLargeRailBase.isTrainOnRail` 類偵測不適用。
- RTM 號誌本身不依賴軌道（由配線/偵測器驅動），但要靠偵測器 → 同上。
- MTR 方面：MTR 號誌/閉塞、MTR 列車、MTR 列車感應器方塊、車站/PIDS 看不到 RTM 列車；RTM 列車與 MTR 模擬列車**互相穿過**（MTR 列車不是實體）。
- ATSAssistMod 地上子：判定方式未在本次確認，需實測。

---

## 5. 風險與分階段計畫

### 5.1 風險/阻礙
1. **非公開 API**：`Init.main`、`Main.simulators`、`RailMath` private 欄位、`Data#sync` 都是內部實作；MTR 4.0.6+ 可能改。
   對策：版本閘（先只認 4.0.5，可設白名單）、健康旗標、反射/Mixin 皆 `require=0`，失敗即停用＋log，RTM 本體不受影響。
2. **threaded 模擬**：§1.4 快照設計解決；切記不能在伺服器執行緒等模擬執行緒。
3. **分岐語意差異**：MTR 沒有道岔區域，RTM 剛性道岔的行為無法一比一重現（背向開錯道岔、切換時壓在上面）。需使用者決定規則（§6）。
4. **根部重疊區的歧義**（放置與重新載入時）：以「保持現軌＋拓撲」為主、空間查詢只作初始化；放置時用玩家朝向決定。
5. **大型網路效能**：快照 O(n) 每次 `sync`（MTR 本身每次也是 O(n) 以上）；網格索引懶建；台車每 tick 查詢為 O(該格軌道數)。
   需在使用者大型世界實測 `sync` 頻率（Depot 生成/側線移除也會觸發 `sync`）。
6. **與 MTR 列車共用軌道**：無碰撞、無互相號誌（Phase 5 可讓 MTR 列車在 RTM 列車後停車）。
7. **行為等價**：RTM 優先查詢保證沒有 MTR 或關閉時完全不變；開啟時唯一可見差異是 MTR 軌道處的 `getRailFromCoordinates` 類腳本呼叫不再回 null。
8. 開發環境：MTR 預設開 8888 webserver（`Init.findFreePort`）；測試用 `config/mtr.json` 設 `webserverPort: 0`（≤0 即不開）。

### 5.2 階段與估計（人日，含 `-PrtmMtrtest` 自動測試）
| Phase | 內容 | 估計 |
|---|---|---|
| 0 | 建置整合：`modCompileOnly files('libs/MTR-fabric-4.0.5+1.20.4.jar')`（或 Modrinth maven），測試時 `-PrtmMtr` 才 `modLocalRuntime`；`compat.mtr`（無 MTR 參照的門面）＋`compat.mtr.impl`（反射載入）；`rtm.mtr.mixins.json`＋plugin；Simulator 登錄、快照、網格索引；設定項；`/rtm mtr probe` 偵錯指令 | 1–1.5 |
| 1 | `RailMapMtr`、`MtrRailCore` 代理；`EntityBogie.getRail` 後備；單條 MTR 軌道上行駛（直線、曲線、坡）；`ItemTrain` 放置；測試：用 MTR 公開的 `Rail.newRail(...)` ＋ `PacketUpdateData.sendDirectlyToServerRail(serverWorld, rail)` 在測試世界建軌 | 2 |
| 2 | 跨節點（保持規則、終點 FLY、RTM↔MTR 接續、反向行駛、多節編成、連結判斷 `equals/canConnect`）、區塊重載/存讀檔後重新落軌 | 2 |
| 3 | 分岐選線（預設最直＋節點紅石；3 分支規則）、單向處理、選用的 API（腳本可設節點開向） | 1–1.5 |
| 4 | 地上設備：ATC / 列車偵測器 / 車檔可放在 MTR 軌道上（`setEntityOnRail`、`setSignalToRail`、偵測器往下找軌道的後備；代理核心持有 signal 與佔用） | 2 |
| 5（選用） | MTR 號誌互動：RTM 列車所在 MTR 軌道每 ~0.5 s 送 `block_rails`（`new BlockRails(railIds, colors)` → `Rail.blockRail`，冷卻 1000 ms，只在該軌有號誌顏色時有效）讓 MTR 列車停在後方；反向把 MTR 閉塞狀態轉成 RTM 號誌值另議 | 1.5 |

原本設想的「客戶端預測/渲染」階段**不需要**（§4.4）。

### 5.3 相容策略（無 MTR 時 RTM 照常）
- `fabric.mod.json`：`"suggests": {"mtr": "4.0.*"}`（不加 depends）。
- 只有 `jp.ngt.rtm.compat.mtr.impl.*` 參照 MTR 類別；門面 `jp.ngt.rtm.compat.mtr.MtrRailCompat` 在
  `RTMConfig.mtrRailCompat && FabricLoader.isModLoaded("mtr") && 版本相符` 時以 `Class.forName` 載入實作，其餘情況為 NOOP；
  呼叫點只加「RTM 結果為 null 時 `MtrRailCompat.xxx(...)`」。
- 設定：`config/rtm.cfg`（`LegacyConfiguration`），在 `RTMConfig.syncConfig()` 加
  `cfg.get("Rail", "mtrRailCompat", true)`，註解說明「Let RTM trains run on MTR (Minecraft Transit Railway) rails. Server side.」；
  Mod Menu 設定畫面同步列出。建議即時生效（關閉時在 MTR 軌道上的 RTM 列車下一 tick 會 FLY），或標示需重開（待定，非關鍵）。
- MTR 相容的 Mixin 獨立設定檔、`defaultRequire 0`，不影響 `rtm.mixins.json`（其 `defaultRequire: 1`）。

---

## 6. 需要使用者決定的事項
1. **對向分岐怎麼選**：建議「預設走最直的分支；MTR 節點方塊受紅石充能時走分歧」（對應 RTM 根部標記紅石）。3 分支以上：依紅石強度選第 n 條？還是只支援二分？
2. **背向通過開錯的分岐**：照所在軌道走（建議，自然）還是模仿 RTM 剛性道岔（被拉到作用中的線/脫線）？
3. **MTR 單向軌與速限**：建議都不強制（RTM 無此概念）；或單向在選線時排除逆向分支？速限是否要轉成 ATC 式自動限速？
4. **MTR 號誌互動（Phase 5）**：要不要讓 RTM 列車佔用 MTR 閉塞，使 MTR 自動列車停在其後方？預設開或關？
5. **Phase 4（ATC／列車偵測器／車檔放在 MTR 軌道上）**要不要做，還是先只做行駛（Phase 0–3）？

## 附：主要參考位置
- MTR 反編譯：scratchpad `mtr_research/src/org/mtr/core/data/{Rail,RailMath,Data,Client}.java`、`core/simulation/Simulator.java`、
  `core/Main.java`、`core/operation/{DataRequest,BlockRails,RailsRequest}.java`、`core/servlet/OperationProcessor.java`、
  `mod/Init.java`、`mod/InitClient.java`（L485 DataRequest）、`mod/client/MinecraftClientData.java`、`mod/packet/{PacketRequestData,PacketUpdateData,PacketRequestResponseBase}.java`、
  `mod/render/RenderRails.java`（高度偏移）、`mod/block/BlockNode.java`。
- 移植版：`src/main/java/jp/ngt/rtm/entity/train/EntityBogie.java`（L190–330、L404–416、L564）、`entity/train/util/BogieController.java`（L127–232）、
  `entity/train/EntityTrainBase.java`（L374–387）、`rail/TileEntityLargeRailBase.java`（L125–160）、`rail/TileEntityLargeRailCore.java`、
  `rail/util/{RailMap,RailMapBasic,RailMapSwitch,RailPosition,Point,SwitchType}.java`、`item/ItemTrain.java`（L80–175）、
  `item/ItemInstalledObject.java`（L306）、`entity/EntityATC.java`、`entity/EntityTrainDetector.java`、
  `apple/appleextended/rail/srbxpatch/FreeEndpointRailResolver.java`、`RTMConfig.java`。
