# RTM:Reborn 新增類別說明

RTMR 在原本 RTM（`jp.ngt.*`、`jp.apple.*`）之外新增的類別都放在 `tw.com.c_trec.rtmr.*`，共 508 個檔案，約 8.1 萬行：

| 模組 | 檔案數 | 內容 |
|---|---|---|
| common | 466 | 共通程式碼：遊戲程式 374 個（`common/src/main`，367 個 Java、7 個 Kotlin）；開發用測試與量測工具 92 個（`common/src/dev`，91 個 Java、1 個 Kotlin，不放進正式 jar） |
| fabric | 14 | Fabric 專用 |
| forge | 28 | Forge 專用 |

另外 `common/src/dev` 還有 2 個沿用 RTM 套件名稱 `jp.ngt.rtm.client.bench` 的開發用基準工具，列在第二部分最後。

第一部分是放進正式 jar 的遊戲程式（`common/src/main`、`fabric/src/main`、`forge/src/main`），第二部分是只在開發環境編譯與執行的類別（`common/src/dev`）；兩部分各自依套件分組。「行數」是該檔案的總行數。

各套件的主要用途：

| 套件 | 用途 |
|---|---|
| `compat/*` | 舊版相容層：腳本舊名稱、GL 模擬、追加包資源、舊世界轉換、舊網路封包、GUI |
| `mixin/*`、`forge/mixin`、`fabric/mixin` | 對原版的修改 |
| `platform/*` | Fabric 與 Forge 不同的部分（Architectury 分平台實作） |
| `ngtlib/renderer/compat` | 舊 GL11／Tessellator 指令轉成 1.20 繪製 |
| `api/*` | 給附加模組呼叫的擴充點 |
| `entitytest`、`devtest`、`*SelfTest`、`client/bench` | 開發用的自動測試與量測工具（`common/src/dev`，見第二部分）：和遊戲程式一起編譯，但不放進正式 jar；遊戲程式只經 `devtest/DevHooks` 以名稱找到它們 |

# 第一部分：遊戲程式（正式 jar）

## api/rail（common）

給其他模組（附加模組）呼叫的軌道相關擴充點；RTM 本體從不主動使用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RailLayer.java` | 255 | 讓附加模組用程式鋪設直線 RTM 軌道：`layStraight` 在同高度、同 X 或同 Z 的兩個方塊之間鋪一條軌道，做法與玩家用軌道物品在兩個相對的標記上建軌完全相同（含長軌道的區塊分段），可指定模型與道碴，回傳可存進 NBT 的 `LaidRail`。`remove` 只在那條軌道仍是當初鋪的那條時把它拆除（不掉落物品）。僅限伺服器端。 |

## api（common）

全域層級的附加模組擴充點。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RtmSteelmaking.java` | 54 | 讓自帶煉鋼系統的附加模組在初始化時呼叫 `disable(String)` 關閉 RTM 內建煉鋼（預設開啟，RTM 自己不會關）。關閉後，攪煉爐用攪拌棒攪熱生鐵不再變成鋼（改發聊天訊息）、撬棍不能再建轉爐、既有轉爐不再吸收液態生鐵也不再反應；拆除已建好的轉爐仍會退還鋼塊。高爐、熱風爐、焦炭等其他機器不受影響。 |

## api/train（common）

列車相關的附加模組擴充點（事件、動力、生成、轉向架維修），沒有附加模組註冊時 RTM 行為完全不變。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `BogieMaintenance.java` | 258 | 轉向架拆裝與車體頂升的 API（給 TrainMaintenance 的頂升軌道與千斤頂使用）。可把車輛兩個轉向架槽位之一 `detach`（轉向架留在原地，可慢慢沿軌道推動）、`attach` 到任一車的空槽位（來自別車時兩個轉向架實體互換所屬）、存放每個槽位的附加資料，以及用 `setLift` 讓車體抬高繪製；只要編組中有任一車拆了轉向架或被頂起，整列速度鎖定為 0。所有變更僅在伺服器端執行，狀態會同步到客戶端並隨車儲存。 |
| `TrainEvents.java` | 179 | 列車事件回呼：從列車物品放置前（`onPlace`）、玩家破壞車輛前（`onBreak`）、右鍵車輛或轉向架前（`onInteract`），以及車輛生成／被摧毀後（`onSpawned` / `onRemoved`）。處理器拋出例外時只記錄一次並略過，不會讓遊戲當掉。 |
| `TrainPowerHooks.java` | 146 | 控制電源與牽引／煞車力倍率。每輛車有一個「控制電源」旗標（隨車儲存並同步），斷電時車燈讀值為 0（保留開關位置，復電後恢復）、車門無法開關、RTM 的 ATS（號誌 1 計數、100 tick 後停車）不運作；另外可註冊 `ForceFactor`，把控制車由級位算出的加速度乘上牽引或煞車倍率（有上下限，煞車不會讓列車倒退）。沒有附加模組時所有車都有電、倍率皆為 1。 |
| `TrainSpawner.java` | 174 | 讓附加模組用程式放置列車：`listModels` 列出某類型（EC / DC / CC / TC / Test）已載入的列車模型及其車長、轉向架位置與模型（多人連線時客戶端看到的是伺服器的模型）；`spawnCar` 把一輛車放在指定位置下方的軌道上，效果如同列車物品放置（不檢查障礙、不消耗物品）。 |

## appleextended/mixin（common）

把 AppleExtended 在 1.12 以 Forge 事件實作的客戶端／伺服器功能，改用 Mixin 掛進 1.20 原版類別。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `GameRendererCameraMixin.java` | 40 | 目標 `GameRenderer#renderLevel`：開頭先讓可站立地板更新站在車上玩家的視角方向（`StandingCamera#onFrame`，在 `Camera#setup` 之前）；在第一次呼叫 `Camera#getXRot` 套用視角俯仰之前，把滾轉（Z）與俯仰增量（X）疊加到視角矩陣（座位、駕駛席：AppleExtended `PlayerCameraCant`；站立：`StandingCamera` 的畫面傾斜），旋轉順序與 1.12 相同。 |
| `GameRendererFovInvoker.java` | 13 | 對 `GameRenderer#getFov` 的 invoker，讓 AppleExtended 的 `TrainFrontLightRenderer`（前照燈光束）取得當前畫面的視野角度。 |
| `ItemRendererCustomIconMixin.java` | 24 | 目標 `ItemRenderer#getModel`：回傳前交給 `CustomIconModelHandler` 替換模型，取代 1.12 用 `ModelBakeEvent` 包裝 `ItemWithModel` 物品欄模型的做法，讓 AppleExtended 的自訂物品圖示能顯示。 |
| `ItemStackPlaceCaptureMixin.java` | 28 | 目標 `ItemStack#useOn`：在伺服器端於物品使用的開頭與結尾呼叫 `BlockLogHandler` 開始／結束擷取，取代 Forge 的方塊快照擷取，供 AppleExtended 的方塊變更紀錄（放置紀錄）使用。 |
| `LevelSetBlockCaptureMixin.java` | 21 | 目標 `Level#setBlock`：在擷取期間記錄每一筆方塊變更，與上一個 Mixin 搭配，讓 `BlockLogHandler` 知道玩家這次使用物品改了哪些方塊。 |
| `SoundEnginePlayMixin.java` | 20 | 目標 `SoundEngine#play`：開頭詢問 `SoundBlocker`，需要封鎖時取消播放，重現 1.12 在 `PlaySoundEvent` 把音效設為 null 的 AppleExtended 音效封鎖功能。 |

## block/decoration（common）

裝飾方塊的移植支援。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `DecorationTextures.java` | 47 | `DecorationStore` 在方塊圖集（block atlas）這一側的實作：把裝飾方塊用到的貼圖加入圖集的 sprite 來源，取代 1.12 的 `TextureMap#registerSprite` / `mapUploadedSprites`，沒有它裝飾方塊的貼圖不會被打包進圖集。 |

## block（common）

方塊相關的共用資料。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `PuddlingFurnaceLayout.java` | 116 | 攪煉爐的建議蓋法（相對於生鐵格的座標）：生鐵格、焦炭坑、風箱開口、頂蓋等位置。指南書的「照著蓋」頁面與 Patchouli 多方塊預覽都用它，`SurvivalServerSelfTest` 也實際照這個樣板蓋一次並跑完整流程，確保樣板真的能用。 |

## （根套件）（common）

`tw.com.c_trec.rtmr` 根目錄下的零散類別。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ClientSounds.java` | 51 | 1.12 `ClientProxy` 的客戶端音效部分（`getSoundUpdater`、透過 `MovingSoundMaker` / `NGTSound` 播放音效），獨立出來是為了讓 proxy 不會提早連結到音效類別。 |
| `KaizGuiIds.java` | 17 | 只有 KaizPatchX 才有的 GUI ID（軌道物品設定、標記物品設定、DataForm），接在 1.12 `RTMCore` 的 ID 後面，讓 1.12 原有 ID 數值不變；這些 ID 只在本移植版的開啟 GUI 封包中傳遞。 |
| `RTMR.java` | 40 | 給追加包腳本辨識 RealTrainMod:Reborn 的類別（使用者決定 2026-11-30）：`VERSION`（RTMR 模組版本，取不到時為 "unknown"）、`MC_VERSION`（"1.20.1"）、`LOADER`（"fabric" 或 "forge"，NeoForge 1.20.1 載入 Forge 版也回報 "forge"）、`isRTMR()`（永遠 true）；`RTMCore.RTMR_VERSION` 也指向同一個值。`RTMCore.VERSION` 維持 1.12.2 的 "2.4.24"：許多追加包腳本依它分支（"1.7.10"／"2.4"／"KaizPatch"），移植版刻意走 1.12.2 的分支；想知道自己跑在 RTMR 上的腳本改讀這個類別（在 1.7.10／1.12.2 上 `Packages.tw.com.c_trec.rtmr.RTMR.VERSION` 不存在）。RTM 本身不讀這些值。 |

## client（common）

客戶端進入點、HUD、準星點選等客戶端初始化，以及從共用類別分出來的客戶端專用呼叫。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LoadThreadClientAccess.java` | 45 | 模型包載入／建構執行緒需要的客戶端專用呼叫（顯示當機報告、取得視窗位置、預載貼圖），獨立成一個類別，讓專用伺服器不會連結到客戶端類別。 |
| `RTMClient.java` | 173 | 客戶端進入點 `onInitializeClient`：初始化 fixRTM 客戶端、方塊實體剔除、電線繪製、舊版半透明繪製階段、客戶端舊名稱對照、啟動時記錄一次 GL／視窗／framebuffer 大小與 draw 合併路徑（`LegacyGL.logStartup`）等，並在每個客戶端 tick 開頭讓 `RailSampleMemo` 記下渲染執行緒、定期釋放閒置的取樣；依序執行 1.12 `ClientProxy` 的 preInit / init（版本檢查、方塊與物品客戶端初始化、按鍵、GUI 處理器、AppleExtended 重新載入按鈕、追加包管理器入口），綁定實體與方塊實體繪製器，並註冊音效網域與舊版 GUI 貼圖的資源重載監聽器。也負責在模型載入後第一次進入世界時，於聊天欄提示有模型載入失敗、記憶體不足或貼圖因顯示記憶體上限被略過；客戶端自我測試經 `DevHooks.site` 登錄。 |
| `RTMFirearmClient.java` | 52 | 槍械／貨物移植在 1.12 時位於 `RTMTickHandlerClient` 與 `ItemNVD` 的客戶端掛鉤（HUD、視野、手部與玩家繪製則由各 Gun／NVD 相關 Mixin 處理）。 |
| `RTMHud.java` | 68 | 對應 1.12 `RTMEventHandlerClient#onRenderGameOverlay`：在快捷列之前與頭盔覆蓋層的時機繪製 `GuiIngameCustom`，讓 RTM 的遊戲內 HUD（例如駕駛畫面）顯示出來。 |
| `RTMWorldClient.java` | 71 | RTM「世界內容」的客戶端註冊：流體、粒子，以及裝飾、特效、轉爐等方塊的方塊實體繪製器，由 `RTMBlock.initClient` 呼叫。 |
| `VehiclePick.java` | 154 | 行駛中列車的準星點選（2026-11-30）：原版 `GameRenderer#pick` 用實體上一 tick 結束時的碰撞箱判定，畫面卻以 partial tick 內插描繪；RTM 又在車體移動前更新轉向架、在其後更新座位／地板，高速時轉向架的箱子落後畫面 partialTick×v、座位的箱子領先 (1−partialTick)×v（v＝每 tick 行程，100 km/h 為 1.39 格），準星指著畫出的轉向架或座位卻點不到。只在準星點選期間（`GameRendererVehiclePickMixin` 標出）把 RTM 車輛、附著的轉向架與座位／地板的箱子移到這一幀描繪它們的位置（與 `RenderVehicleBase`／`RenderBogie`／`EntityVehiclePart#updatePartPos` 相同的姿態計算），並把搜尋範圍放寬 10 格（600 km/h 一 tick 的行程），讓畫出的箱子可能進入範圍的車輛也成為候選。實體位置、碰撞箱與伺服器都不變；靜止時位移為 0。 |

## compat/config（common）

舊版 Forge 設定檔相容層。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LegacyConfiguration.java` | 326 | 重新實作 RTM 用到的 Forge `Configuration` 子集，讀寫相同的文字格式，讓 1.7.10 / 1.12.2 伺服器現有的 `config/rtm.cfg` 可直接沿用。類別名稱轉小寫並排序、屬性依名稱排序，支援 I / B / D / S 型別，未知行與清單屬性會原樣保留。 |

## compat/gui（common）

1.12 GUI 相容層：讓 RTM 與追加包腳本中以 1.12 寫法撰寫的 GUI（`GuiScreen`、`GuiContainer`、Forge GUI 處理器等）在 1.20 的畫面與容器系統上照原樣運作。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FontRenderer.java` | 297 | 以 1.20 `Font` 實作 1.12 的 `FontRenderer`：文字依目前舊版 modelview（glTranslate / glScale 有效）立即繪製，深度測試關閉時忽略深度，繪製後與 1.12 一樣留下文字顏色並開啟 alpha 測試；寬度與換行使用 1.12 演算法搭配 1.20 字寬。程式自己的投影生效時（`LegacyGL.customProjection`）改用同一組投影與 legacy modelview（SuperRailBuilderX 工具 GUI 的文字）。 |
| `Gui.java` | 174 | 1.12 `Gui` 的立即繪製輔助方法，透過舊版 GL 層繪製並套用 1.12 的 GL 狀態變化，讓呼叫之間的狀態殘留行為與 1.12 一致；另提供帶 zLevel 的靜態版本供 `GuiScreen` / `GuiContainer` 共用。 |
| `GuiButton.java` | 111 | 1.12 `GuiButton`（含 Forge 的 `packedFGColour`），按鈕外觀取自 `LegacyGuiTextures` 提供的 1.12 版面 `widgets.png`。 |
| `GuiCheckBox.java` | 107 | Forge 的 `GuiCheckBox`：以按鈕貼圖畫出 11 px 的方框，勾選時顯示「x」，標籤在右側，點擊切換狀態。 |
| `GuiContainer.java` | 486 | 以 1.20 `AbstractContainerScreen` 實作 1.12 `GuiContainer`：保留 1.12 的繪製順序（背景層與按鈕、格子、前景層、手持物品），格子繪製與點擊（拖曳分配、雙擊、快捷鍵等）交給原版容器畫面處理，`xSize` / `guiLeft` 等 1.12 欄位會同步到原版版面。 |
| `GuiInventoryCompat.java` | 50 | 以 1.20 物品欄實體繪製器實作 1.12 的 `GuiInventory.drawEntityOnScreen`（在 GUI 中畫出實體）。 |
| `GuiScreen.java` | 529 | 以 1.20 `Screen` 實作 1.12 `GuiScreen`：`init()` 對應 `setWorldAndResolution` 並呼叫 `initGui`，`render` 在舊版 GL 區段中執行 `drawScreen`，輸入經 `LegacyScreenInput` 轉成 LWJGL2 式事件後交給 `handleMouseInput` / `handleKeyboardInput`，讓 RTM 的 1.12 GUI 程式碼不必改寫。 |
| `GuiScrollingList.java` | 275 | Forge 1.12 的 `GuiScrollingList`（捲動清單），繪製與輸入相同，清單區域以 scissor 測試裁切。 |
| `GuiTextField.java` | 501 | 1.12 `GuiTextField`（文字輸入框），邏輯與繪製相同：LWJGL2 按鍵碼、1.12 配色、每 6 tick 閃爍的游標與反色選取框。 |
| `IContainerListener.java` | 11 | 1.12 `IContainerListener` 中 RTM 容器用到的部分（視窗屬性）；在 1.20 上容器唯一的監聽者是伺服器端玩家。 |
| `IGuiHandler.java` | 16 | Forge 1.12 的 `IGuiHandler` 介面：伺服器端回傳容器、客戶端回傳畫面，透過 `LegacyGuiHandler#registerGuiHandler` 依模組註冊；實作不可在伺服器端方法中載入客戶端類別。 |
| `InventoryEffectRenderer.java` | 92 | 1.12 `InventoryEffectRenderer`：把 GUI 右移並在左側以 1.12 版面列出生效中的藥水效果，背景與圖示改用 1.20 的 sprite（1.12 的貼圖區域已不存在）。 |
| `LegacyContainer.java` | 190 | 以 1.20 `AbstractContainerMenu` 實作 1.12 `Container`：建構時從 `LegacyGuiHandler` 取得視窗 ID，並把 1.12 方法名（`canInteractWith`、`transferStackInSlot`、`slotClick` 等）與 1.20 的對應方法雙向連接，讓 RTM 覆寫的 1.12 方法照常生效。 |
| `LegacyGui.java` | 121 | 1.12 GUI 相容層的共用機制：每次呼叫 1.12 式 GUI 程式碼都包在「舊版區段」中，把目前 `GuiGraphics` 的姿態當作舊版 GL 的 modelview 基準，並維護 GUI 專屬、跨畫面保留的固定管線狀態；每個畫面開始時的狀態與 1.12 一致（白色、無光照、alpha 測試）。 |
| `LegacyGuiHandler.java` | 103 | 重現 Forge 1.12 的 GUI 路由（`registerGuiHandler` + `EntityPlayer#openGui`）：伺服器端建立容器、分配視窗 ID、傳送開啟 GUI 訊息並同步；客戶端直接顯示畫面或收到訊息後建立畫面。ID 與流程與 1.12 相同。 |
| `LegacyGuiHandlerClient.java` | 56 | `LegacyGuiHandler` 的客戶端部分（接收開啟 GUI 訊息並顯示畫面），分開放置以免專用伺服器載入客戶端類別。 |
| `LegacyGuiTextures.java` | 103 | 提供 1.12 版面的 GUI 貼圖給 1.12 GUI 程式碼與追加包腳本用 1.12 UV 繪製：1.20.1 的 `widgets.png` 與 `stats_icons.png` 版面未變，直接沿用；只有創造模式分頁貼圖寬度不同，每次資源重載時從原版貼圖重建一份 1.12 版面的副本（以 RTM 名稱存放，不影響原版）。 |
| `LegacyScreen.java` | 22 | `GuiScreen` 與 `GuiContainer` 共用的 1.12 方法介面（兩者在 1.20 上繼承不同的原版畫面），原本接受 1.12 `GuiScreen` 參數的程式碼改接受原版 `Screen` 並透過此介面呼叫。 |
| `LegacyScreenInput.java` | 137 | 把 1.20 畫面的輸入回呼轉成 LWJGL2 式事件：GLFW 先送按鍵再送字元，這裡會把兩者合併成一個事件；不產生字元的按鍵帶上 LWJGL2 控制字元；除非 GUI 開啟重複輸入，否則丟棄按鍵重複事件。 |
| `RenderItem.java` | 67 | 1.12 `RenderItem` 的 GUI 方法（`GuiScreen#itemRender`），以 1.20 的 `GuiGraphics` 物品繪製器在目前舊版 modelview 下繪製，並與 1.12 一樣把 `zLevel` 加到物品深度。 |
| `ScaledResolution.java` | 45 | 以 1.20 視窗的 GUI 縮放計算 1.12 `ScaledResolution`。 |

## compat/jei（common）

選用的 JEI（Just Enough Items）配方檢視外掛，只有安裝 JEI 時才會載入。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RTMJeiPlugin.java` | 260 | JEI 外掛（`jei_mod_plugin` 進入點）：RTM 的 5×5 工作台配方與軌道工作台配方各自成為一個分類，能放進 3×3 的 RTM 配方加入原版合成分類；帶 1.12 metadata 的 RTM 物品以損傷值區分。支援「+」配方轉移，自動把材料放進工作台（需要伺服器也裝 JEI）。 |
| `WorkbenchCategory.java` | 88 | RTM 工作台 5×5 格（與軌道工作台：同樣的格子加上道碴說明）的 JEI 分類版面：格子、箭頭與產出的位置。 |

## compat/legacy（common）

1.7.10 / 1.12.2 原版與 Forge 資料結構的對照表與替代實作，供腳本相容層與世界轉換使用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ForgeEntityData.java` | 25 | Forge 1.12 的 `Entity#getEntityData()`：每個實體一份自由格式的 compound，以 `"ForgeData"` 鍵隨實體儲存、不同步到客戶端。1.20 沒有這個儲存空間，由 `EntityForgeDataMixin` 加到所有實體上，讓舊存檔中 1.12 寫入的資料（例如 AppleExtended 列車上的 `arse_sound`）能讀回來。 |
| `ForgeTileData.java` | 35 | Forge 1.12 的 `TileEntity#getTileData()`：每個方塊實體一份自由格式的 compound（第一次使用時建立），以 `"ForgeData"` 鍵隨方塊實體儲存。1.12 沒有自動同步，但它隨方塊實體的 NBT 走：RTM 方塊實體的更新標籤／封包是整份 `writeToNBT`，所以客戶端也有；移植版 `TileEntityCustom#writeToNBT` 同樣寫入。Forge 上用 Forge 自己的 `getPersistentData`，Fabric 上由 `BlockEntityForgeDataMixin` 提供；舊世界的 ForgeData 讀得回來（SuperRailBuilderX 的路基所有權紀錄）。 |
| `LegacyBlockProperties.java` | 201 | 給追加包腳本用的 1.12 `IBlockState#getProperties()`：依扁平化對照表取得某個 (id, meta) 在 1.12 的狀態，回傳依名稱排序的屬性對照表，值的型別與 1.12 相同（顏色→`DyeColor`、朝向→`Direction`、數字、布林等）。 |
| `LegacyBlocks.java` | 262 | 扁平化前（1.7.10 / 1.12.2）方塊 ID + metadata 與 1.20 `BlockState` 的雙向轉換，取自原版 datafixer 表，與原版升級舊世界時的轉換完全相同。腳本相容層（`getBlock`、`setBlock`、`Blocks.*` 等）與世界轉換器都使用它。`legacyBlockOrModern` 讓腳本的 `getBlock` 回傳與 `Blocks.xxx` 同一種物件（2026-12-01）。 |
| `LegacyVanillaFields.java` | 487 | 由 `tools/GenLegacyFields.java` 從 MCP 1.7.10 / 1.12 對照表自動產生的資料表（請勿手動編輯）：列出原版 `Blocks` 與 `Items` 每個欄位的 SRG 名稱及其 1.7.10、1.12.2 名稱，讓腳本中的 `Blocks.xxx` / `Items.xxx` 舊寫法能對應到正確方塊與物品。 |

## compat/net（common）

Forge 1.12 `SimpleNetworkWrapper` 網路 API 的相容實作，RTM 的封包類別與追加包腳本可沿用原本的寫法。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ByteBufUtils.java` | 48 | RTM 用到的 Forge 1.12 `ByteBufUtils` 子集（字串、NBT 等的讀寫），傳輸格式只需在本模組兩端一致。 |
| `ClientNetworkBridge.java` | 25 | `SimpleNetworkWrapper` 的客戶端部分，分開放置讓專用伺服器不會載入客戶端類別。 |
| `IMessage.java` | 10 | Forge 1.12 的 `IMessage` 介面，實作需要有公開的無參數建構子。 |
| `IMessageHandler.java` | 9 | Forge 1.12 的 `IMessageHandler` 介面：與 Forge 一樣在網路執行緒上呼叫，回傳非 null 時把回覆送回發送者。 |
| `MessageContext.java` | 49 | Forge 1.12 的 `MessageContext`，提供 `ctx.side` 與 `ctx.getServerHandler().player`。 |
| `SimpleNetworkWrapper.java` | 185 | Forge 1.12 `SimpleNetworkWrapper` 的實作：每個 wrapper 一個遊玩頻道（Architectury `NetworkManager`），封包內容為 1 位元組識別碼加上訊息的 `toBytes`，處理器在網路執行緒執行。追加包腳本會呼叫 `RTMCore.NETWORK_WRAPPER.sendToAll(...)`，因此公開方法的名稱與簽章必須維持不變。 |
| `TargetPoint.java` | 22 | Forge 1.12 的 `NetworkRegistry.TargetPoint`（指定座標與範圍的傳送目標），整數維度 ID 改為 level key。 |

## compat/pack（common）

RTM 追加包（模型包）的載入、資源公開、貼圖、語系檔與追加包管理器核心。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `AsyncPackTexture.java` | 103 | 追加包貼圖的非同步版本：和原本的 `SimpleTexture` 一樣註冊在原版 `TextureManager`，但讀取與解碼在背景執行緒進行，並分多個畫面逐列上傳；完成前 `getId()` 回傳共用的透明佔位貼圖（舊版 GL 在其綁定時不繪製網格），完成後的結果與原本同步載入完全相同。資源重載時會在背景重新解碼，舊貼圖保留到新貼圖完成為止。第一次建立時向 Iris 登記 PBR 貼圖的載入器（`IrisPbr`）。 |
| `LegacyLang.java` | 59 | 讀取追加包中 1.7.10 / 1.12.2 格式的 `assets/<domain>/lang/<code>.lang`（1.20 只讀 JSON），語系代碼不分大小寫，解析規則同 1.12 `LanguageMap`；沒有它舊追加包的物品與方塊名稱會顯示成翻譯鍵。 |
| `PackCommands.java` | 126 | `/rtm packs` 指令（權限等級 2）：不帶參數顯示載入摘要；`list`、`enable`、`disable`（resourcepacks 模式，存到 `rtm_modelpacks.json`）與 `reload`，追加包 ID 可用 Tab 補完。 |
| `PackLoadMode.java` | 49 | 追加包來源設定（`config/rtm.cfg` 的 `ModelPack/packLoadMode`）：`MODS`（預設，與 1.12 / fixRTM 相同，mods 資料夾中所有 zip / jar / 資料夾都是追加包），或 `RESOURCEPACKS`（只載入 `resourcepacks/rtm/` 中於 `rtm_modelpacks.json` 啟用的追加包，依其順序，忽略 mods 中的追加包）。 |
| `PackLoadReport.java` | 183 | 模型包載入的診斷摘要：各資源類型與子類型的數量，以及載入／建構執行緒遇到的錯誤（哪些追加包的哪些模型失敗、原因）。由 `/rtm packs` 顯示，載入完成時記錄一次，不參與載入本身。 |
| `PackPaths.java` | 63 | 把追加包裡的原始路徑（大小寫混雜、空白、括號、非 ASCII）轉成 1.20 `ResourceLocation` 接受的字元：合法路徑不變，否則轉小寫並把剩下的非法字元換成 `_uXXXX_`。逐字元轉換，所以前後綴合法時可分段轉換（`sounds.json` 改寫依賴此特性）。 |
| `PackReloadClient.java` | 165 | `RtmPackManager` 遊戲內重新載入追加包的客戶端部分（提交後重建名稱對照、刪除舊顯示清單、釋放貼圖、觸發資源重載等）。 |
| `PackSelection.java` | 168 | `RESOURCEPACKS` 模式下的追加包資料夾（`<gameDir>/resourcepacks/rtm/`）與啟用清單 `config/rtm_modelpacks.json`：順序與原版資源包相同，清單第一個優先權最高；兩個追加包（或追加包與 RTM 內建內容）定義同名模型或相同資源路徑時，優先權高的勝出。 |
| `PackTextures.java` | 571 | 消除追加包貼圖造成的畫面卡頓：1.12 在第一次綁定時於繪製執行緒讀取、解碼並上傳貼圖，8192×8192 的貼圖會讓遊戲凍結數秒。現在改為註冊 `AsyncPackTexture`，由最多 2 條低優先權執行緒解碼，再於每個畫面開頭依時間預算（預設 2 ms）分段上傳；可用 `-Drtm.texture.async=false` 恢復同步載入。上傳完成換上新 id 時通知 Iris（`IrisPbr.track`），讓光影包找得到 PBR 貼圖。 |
| `RtmPackManager.java` | 508 | 追加包管理器核心：追加包清單、啟用與排序，以及遊戲內分階段重新載入。重新載入時在背景重新掃描並建構到暫存區，期間所有物件繼續使用目前的模型；建構完成後在安全時機（伺服器或客戶端執行緒）一次切換，之後清理舊顯示清單、貼圖並關閉不再使用的追加包檔案（可刪除或改名）。失敗時保留原本的模型。 |
| `RTMPackResources.java` | 253 | 把所有 RTM 追加包的資源以一個客戶端資源包的形式提供給 1.20 資源管理器，路徑經 `PackPaths` 轉換後再對回原始 zip 項目（先找到者優先，同 1.12）；合併各追加包同命名空間的 `sounds.json`，且只列出音效檔，避免 1.20 的載入器誤讀 1.12 格式的模型、字型、著色器與語系檔。 |
| `RTMPackSource.java` | 49 | 把 `RTMPackResources` 註冊為一個永遠啟用的客戶端資源包。 |

## compat/pack/gui（common）

追加包管理器的畫面。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FailedModelsScreen.java` | 92 | 顯示某個追加包載入失敗的模型及原因（取自 `PackLoadReport`）。 |
| `PackManagerEntryPoints.java` | 60 | 追加包管理器畫面的入口：暫停選單左上角的按鈕、標題畫面（AppleExtended「ReLoad Packs」下方）的按鈕，以及一個預設未綁定的快捷鍵（RTM 類別）。 |
| `PackManagerScreen.java` | 634 | 「RTM ModelPackManager」畫面，操作方式與原版資源包畫面相同：左邊可用、右邊已啟用（上方優先權最高），每個追加包有圖示與兩行說明（模型數、紅字顯示失敗模型，滑鼠移上去列出、點擊開啟詳情），底部有開啟資料夾、重新掃描、完成（套用）、取消。mods 模式下 mods 資料夾的追加包唯讀顯示，並提供切換到 resourcepacks 模式的按鈕。 |
| `PackReloadProgressScreen.java` | 101 | 追加包重新載入的進度畫面：在繪製執行緒讀取重新載入執行緒發布的狀態，完成後顯示結果，按「完成」回到上一個畫面或回到遊戲。 |

## compat/patchouli（common）

選用的 Patchouli 遊戲內指南書整合；沒裝 Patchouli 時不會觸及任何 Patchouli 類別。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `PatchouliHooks.java` | 106 | `RTMGuideBook` 的 Patchouli 端：註冊指南書中的多方塊預覽 `rtm:converter`（轉爐，資料與遊戲本身的 `BlockConverter` 檢查相同）與 `rtm:puddling_furnace`（攪煉爐，取自 `PuddlingFurnaceLayout`），確保書上的結構與遊戲判定一致。只在安裝 Patchouli 時載入。 |
| `Recipe55Component.java` | 162 | Patchouli 自訂元件（範本 `rtm:recipe55`）：從客戶端配方管理器讀取 RTM 工作台的 5×5 配方並畫成頁面（產出名稱、配方格、在哪裡合成），讓書上顯示的永遠是遊戲實際使用的配方；Patchouli 內建的合成頁面無法顯示這類配方。 |
| `RTMGuideBook.java` | 127 | 遊戲內指南書 `rtm:guide` 的整合入口：有 Patchouli 時註冊多方塊，並在每位玩家第一次進入某個世界時給一本書（以每個世界的 UUID 清單記錄，死亡、重進或丟掉都不會再給，可用書 + 鐵錠合成）；沒有 Patchouli 時書的資料不會被讀取，合成配方也透過載入條件略過。 |

## compat/recipeview（common）

供配方檢視模組使用的共用資料，不含 JEI / REI 類別。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RTMRecipeViews.java` | 242 | 把 RTM（NGTLib）的配方整理成純資料給 JEI / REI 外掛與指南書使用：配方來自客戶端配方管理器，因此會反映伺服器的配方（含資料包覆寫）。分為 RTM 工作台（5×5 配方與彈匣補充）、軌道工作台（軌道配方加道碴）以及也能在原版 3×3／2×2 合成格完成的配方。 |

## compat/rei（common）

選用的 REI（Roughly Enough Items）配方檢視外掛，只有安裝 REI 時才會載入。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RTMReiPlugin.java` | 142 | REI 外掛（`rei_client` 進入點），內容與 JEI 外掛相同：RTM 工作台／軌道工作台分類、能放進 3×3 的配方加入 REI 合成分類、工作台箭頭的點擊區域、以損傷值區分 1.12 metadata 物品；並隱藏 REI 自動產生的空材料顯示。不支援配方轉移。 |
| `WorkbenchCategory.java` | 76 | RTM 工作台 5×5 格（與軌道工作台：同樣的格子加上道碴說明）的 REI 分類。 |
| `WorkbenchDisplay.java` | 37 | REI 中的一筆 RTM 工作台配方，輸入為 25 個格子（空格為空材料）。 |

## compat/script（common）

追加包腳本（Nashorn JS）的舊名稱相容層：讓腳本中使用的 1.7.10 / 1.12.2 類別名稱、SRG / MCP 成員名稱在 1.20 上仍能解析到正確的類別與成員。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `KaizPatchXPacks.java` | 105 | 找出已安裝追加包中腳本有 KaizPatchX 判斷（字串常值含 "KaizPatch"）的包：zip／jar（檔名非 UTF-8 時以 MS932 再試）／資料夾的 .js，依路徑、大小、時間快取。只有這些包會出現在 KaizPatchX 相容畫面與追加包管理畫面的切換。 |
| `LegacyBlockMappings.java` | 170 | 給追加包腳本用的扁平化前方塊 API：`Blocks.xxx`、1.7.10 的 `getBlock` / `getBlockMetadata` / `setBlock`、1.12.2 的 `getStateFromMeta` 等。方塊以 `LegacyBlock` 表示，所以即使 1.20 已把彩色玻璃等拆成多個方塊，`world.getBlock(..) == Blocks.stained_glass` 仍然成立。2026-12-01：1.12 的 `BlockStairs`／`BlockDoor`／`BlockFenceGate`／`BlockLadder`／`BlockButton`／`BlockDoublePlant` 別名與 `BlockLog` 標記類別（`LegacyInstanceof`）、`World.getBlock`／`IBlockState.getBlock` 回 `LegacyBlock`、Forge 的 `isLeaves`／`canPlaceBlockAt`。 |
| `LegacyClassAliases.java` | 28 | 把 1.7.10 / 1.12.2 腳本使用的類別名稱（MCP 名稱、LWJGL2）對應到 1.20 上存在的類別，目標一律以類別常值指定，讓 Loom 在正式版重新映射。由 Nashorn `Context#findClass` 的 Mixin 查詢，涵蓋 `Java.type`、`Packages.*` 與 `importPackage`。 |
| `LegacyInstanceof.java` | 70 | 腳本 `x instanceof 類別` 的 1.12 答案（Nashorn 經 `NashornInstanceofMixin`，sai 經 `SaiCompat.LegacyJavaClass#hasInstance`）：腳本拿到的 1.12 方塊（`LegacyBlock`）以其 1.20 方塊判斷方塊類別或 Minecraft 介面，`Blocks.oak_stairs instanceof BlockStairs`、`Blocks.chest instanceof ITileEntityProvider` 與 1.12 相同；1.12 `BlockLog` 是標記類別，依舊方塊名（log／log2）判斷，因為 1.20 的原木與乾草塊、石英柱、紫珀柱、骨塊同為 RotatedPillarBlock。NGTO Builder 2 依此轉換放置方塊的 metadata（2026-12-01）。 |
| `LegacyLinkerExporter.java` | 15 | 透過 `META-INF/services` 被 Nashorn 的 dynalink 工廠載入，初始化舊名稱表並提供 `LegacyMemberLinker`。 |
| `LegacyMappings.java` | 143 | 追加包腳本使用的舊成員名稱第一批（依追加包實際使用次數排序），每筆列出 SRG 與 MCP 名稱，並保持 1.7.10 / 1.12.2 的語意（例如 1.7.10 的 `TileEntity.xCoord` 是 int 欄位）。 |
| `LegacyMappingsClient.java` | 196 | 只存在於客戶端的舊成員名稱（專用伺服器上沒有的類別），對應 `LegacyMappings`。 |
| `LegacyMappingsClientExtra.java` | 68 | 只存在於客戶端的舊成員名稱第二批，對應 `LegacyMappingsExtra`。 |
| `LegacyMappingsExtra.java` | 496 | 第二批舊成員名稱：1.20 名稱與舊名稱不同的成員（同名的由 Mojang 名稱備援處理），保留 1.7.10 與 1.12.2 的語意差異。已知限制：1.20 的 AABB 不可變，因此 1.7.10 會就地修改的 `expand` / `offset` 改為回傳新物件（已盤點的腳本都使用回傳值，行為相同）。腳本的 `java.lang.Class.forName` 先查 `LegacyClassAliases`（SuperRailBuilderX 以 1.12 類別名反射，2026-12-01）。 |
| `LegacyMappingsReborn.java` | 339 | 第三批舊成員名稱：已安裝追加包中仍未對應的 SRG 名稱（SuperRailBuilderX / hi03 工具函式庫、NGTO Builder、NPCCars、台灣月台門、TR-TIDS 等），保持 1.12 語意。 |
| `LegacyMappingsRebornClient.java` | 111 | 第三批中只存在於客戶端的舊成員名稱。 |
| `LegacyMemberLinker.java` | 178 | Nashorn 的 dynalink linker：讓腳本在 1.20 物件上使用舊 SRG / MCP 成員名稱；只回應表中有的名稱，其他存取一律交回 Nashorn 原本的 bean 連結。 |
| `LegacyMembers.java` | 190 | 1.20 上仍存在之類別的舊成員名稱表，每個存取器都是 lambda 或方法參照，讓 Loom 在正式版重新映射，絕不以字串名稱解析。由 `LegacyMemberLinker` 讀取。 |
| `MojmapIndex.java` | 140 | 僅正式版使用：1.20.1 成員的 Mojang 名稱到執行期名稱的索引（Fabric 為 intermediary 名稱，Forge 為 SRG `m_` / `f_` 名稱），由 `tools/GenMojmapIndex.java` 產生。讓腳本可以呼叫舊 MCP 名稱恰好與 Mojang 名稱相同的成員（`getFloat`、`getX` 等）；開發環境本來就用 Mojang 名稱，所以索引為空。 |
| `PackPersona.java` | 254 | 每包 KaizPatchX 人格（使用者決定 2026-11-30）：rtm.cfg `Script/kaizPatchXPersonaPacks` 列出的追加包（檔名／資料夾名，`*`／`?`，預設 `E259-1.7.10*`）的腳本讀 `RTMCore.VERSION` 得到 "2.4.24 KaizPatchX/1.10.4"，其他包與 Java 一律 "2.4.24"。腳本建立時依腳本檔所在的包標記它的 global（Nashorn `Global`、sai scope，弱參照），讀取時依正在執行的腳本的 global 決定；`//include` 的腳本在引入者的 global 中執行，由引入者的包決定。連上伺服器時以伺服器送來的清單為準。開發用 `-Drtm.persona.kpx=true\|false`。 |
| `ReflectiveCall.java` | 118 | 對透過 `MojmapIndex` 找到的成員做多載選擇與參數轉換：intermediary 名稱讓每個多載各有不同名稱，Nashorn 自己的多載解析無法使用，因此這裡依參數數量與型別相容度挑選，並像 Nashorn 一樣轉換 JS 的數字與字串。 |
| `SaiCompat.java` | 587 | fixRTM 腳本模式 `cache-with-sai`（sai，Rhino 分支；預設不使用）下與 Nashorn 路徑相同的腳本相容：`WrapFactoryImpl` 把有舊成員名稱的物件／類別包成 `LegacyJavaObject`／`LegacyJavaClass`，舊 SRG／MCP 名稱（正式版另含經 `MojmapIndex` 的 Mojang 名稱）先於物件本身的成員查找，與 `LegacyMemberLinker` 排在 Nashorn bean linker 之前相同；Java 字串、數字、布林以 JS 原始值交給腳本（同 Nashorn）；提供 Nashorn 的 `Java` 物件（`type`／`from`／`to`／`extend`／`isType`／`isJavaObject`／`typeName`）與 mozilla_compat 的 `importPackage`／`importClass`（`ScriptScope`：全域名稱找不到時依匯入順序搜尋，找到的類別留在全域；字串或非套件參數照 Nashorn 接受而不拋出）。舊類別名稱由 sai 的類別載入器依 `LegacyClassAliases` 回答。2026-12-01：`LegacyJavaClass#hasInstance` 經 `LegacyInstanceof` 回答 1.12 的 instanceof；舊成員表的 Java 呼叫拋出的受檢例外包成 `WrappedException`。 |
| `ScriptClassLookup.java` | 58 | 載入時間最佳化（結果不變）：使用 `importPackage` / `JavaImporter` 的腳本會對每個名稱嘗試所有匯入的套件，大部分都找不到，而 Fabric 的類別載入器每次都要對類別名稱加鎖並搜尋所有模組 jar，在多核心平行建構模型時造成大量執行緒阻塞（約 12 秒）。這裡記住找不到的名稱，之後直接拋出相同的 `ClassNotFoundException`。 |
| `ScriptModuleAccess.java` | 22 | 在第一個腳本執行前，讓 Nashorn 模組可以讀取 Mixin 模組與 RTM 模組（`NashornContextMixin` 注入的程式碼需要）；只有 Forge（Nashorn 是遊戲層的具名模組）需要，Fabric 不做任何事。 |

## compat/script/gui（common）

每包 KaizPatchX 人格的客戶端介面。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `KaizPatchXClient.java` | 52 | 把畫面上的清單寫進 rtm.cfg（重新同步、存檔）；收到伺服器的清單（`PacketServerSettings`）時改用它，並在聊天欄列出判定與本機不同的包（單人／區網主機同一份設定，不處理）。只在客戶端。 |
| `KaizPatchXScreen.java` | 128 | 「KaizPatchX 相容」畫面：只列出腳本有 KaizPatchX 判斷的已安裝包，每包一個「1.12／KaizPatchX」切換、已驗證的包標「建議」，寫明下次載入追加包時生效；Done 寫入 rtm.cfg。由 RTM 設定畫面的「設定…」按鈕開啟。只在客戶端。 |

## compat/script/shim（common）

追加包腳本會建構或存取、但在 1.20 已不存在的 1.7.10 / 1.12 物件的替代實作。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LegacyBiomes.java` | 194 | 給腳本用的 1.12 / 1.7.10 數字生態域 ID 與 `Chunk#getBiomeArray`：仍存在的生態域沿用 1.12 編號，較新的依首次使用順序從 176 起編號；生態域陣列以每欄一個位元組讀取地表，腳本寫入的變更會套用到整個欄並重新送給玩家（與 1.20 `/fillbiome` 相同）。 |
| `LegacyChunkDataPacket.java` | 24 | 腳本建立的 1.12 `SPacketChunkData` / 1.7.10 `S21PacketChunkData`（修改生態域後重送區塊用），送出時轉成 1.20 的區塊封包。 |
| `LegacyDynamicTexture.java` | 34 | 給腳本用的 1.12 `DynamicTexture`：1.12 建構子 `(BufferedImage)`（立即上傳 ARGB 像素）與 `(寬, 高)`，並保留 1.20 的建構子；是 1.20 `DynamicTexture` 的子類別，可交給 `TextureManager`。類別名稱與 1.20 Mojang 名稱相同，由別名在開發環境與正式版都指向它。只在客戶端。 |
| `LegacyForgeLoader.java` | 26 | 腳本中 Forge `Loader`（1.12 與 1.7.10 兩種套件名稱）的替代品：依 KaizPatchX 行為，`isModLoaded("fix-rtm")` 回傳 true（本移植已內含 fixRTM，有 14 個腳本只有在回報已載入時才走 fixRTM / KaizPatchX 路徑）；本移植以 AppleExtended 為基礎，`"appleextended"` 與 `"applelib"`（SuperRailBuilderX 0.4 以它選擇 AppleExtended 路徑）也回傳 true；其他 ID 依 Architectury `Platform.isModLoaded`（Fabric／Forge 的模組清單）回答。 |
| `LegacyMapStorage.java` | 52 | 給腳本用的 1.12 / 1.7.10 `World#mapStorage`：主世界的儲存資料（所有維度共用，同 1.12），內容為 `LegacyStructureData`。 |
| `LegacyParticleTypes.java` | 118 | 給腳本用的 1.12 `EnumParticleTypes`（常數、`getByName`）與 1.7.10 `World#spawnParticle(String, ...)` 的粒子名稱；需要方塊／物品參數的類型與 1.20 已不存在的類型不會產生任何粒子。 |
| `LegacyStructureData.java` | 37 | 給腳本用的 1.12 / 1.7.10 `MapGenStructureData`：腳本把它當作世界儲存資料中的單純 NBT 儲存區（SuperRailBuilderX 的 KaizPatch 路徑），與 1.12 一樣存在 `"Features"` 下。 |
| `LegacyTextureUtil.java` | 115 | 給腳本用的 1.12 `TextureUtil`（`glGenTextures`／`func_110996_a`、`uploadTextureImage`／`func_110987_a`：以圖片大小重新配置並上傳 ARGB 像素、GL_NEAREST、GL_REPEAT、上傳後保持綁定；`deleteTexture`），以及 `TextureManager#bindTexture`（`func_110577_a`，綁到舊 GL 狀態）與 `getDynamicTextureLocation`（`func_110578_a`，`dynamic/<名稱>_<n>`，路徑轉小寫同 1.12）的實作（E259 lib_CustomTexture）。只在客戶端。 |
| `LegacyWorldProvider.java` | 59 | 給腳本用的 1.12 / 1.7.10 `World#provider`：維度編號（主世界 0、地獄 -1、終界 1，其他維度依名稱給號）以及是否有天空光。 |

## compat/world/convert（common）

舊世界（1.7.10 KaizPatchX / RTM、1.12.2 RTM / AppleExtended）的自動轉換：在區塊載入時把 RTM 方塊、方塊實體、實體與物品轉成本移植的格式，並把其他模組的內容保存為佔位物，日後可還原。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ConversionStats.java` | 61 | 每個世界的轉換計數（各種方塊、方塊實體、實體、對照成原版的 UpToDate 內容、佔位物、被丟棄的資料的數量），存在世界紀錄中；區塊在背景執行緒升級，每種佔位或被丟棄的 ID 第一次出現時記錄到日誌。 |
| `LegacyChiselsAndBits.java` | 838 | 在安裝 Fabric 版 Chisels & Bits 後，把轉換時保存為佔位物的舊 C&B 雕刻方塊（1.12.2 C&B 與 1.7.10 Chisels & Bits: Retro）還原：解碼舊體素資料，依世界轉換相同規則把每個 bit 的狀態轉成 1.20 狀態，直接寫出 C&B 的方塊實體 NBT（不需要 C&B 類別）。也還原雕刻方塊物品、bit 與工具，並修正舊版還原寫錯資料（方塊變空氣、碰撞錯誤）的區塊。 |
| `LegacyCnbBlob.java` | 381 | 舊版 Chisels & Bits 體素資料（blob）的解碼器，支援 1.12.2 C&B 與 1.7.10 Retro 的有版本與無版本格式。純 Java、不依賴 Minecraft 類別，因此也可由 `tools/CnbBlobCheck.java` 直接檢查舊的區域檔。 |
| `LegacyCnbStatistics.java` | 177 | 以 C&B 1.20 自己的演算法計算雕刻方塊實體的完整 `statistics`（欄統計、光照、碰撞資料）。若缺少這些資料，C&B 第一次送出的同步封包會帶著空的碰撞表，客戶端會把該方塊當成完整方塊而卡住玩家，直到重開遊戲。 |
| `LegacyCommands.java` | 393 | `/rtm legacy` 指令（權限等級 2）：`scan` 依原模組列出剩餘佔位物與目前能否還原（完整清單寫到 `scan.tsv`）；`restore [modid]` 先備份區域檔再逐步還原所有區域中有對應規則的佔位物；`redo chiselsandbits` 重新還原舊版還原錯誤的 C&B 方塊；`reload` 重新讀取設定與對應表。 |
| `LegacyConverter.java` | 602 | 在原版升級流程前後轉換舊區塊與玩家資料中的 RTM 內容：原版修正器執行前，把不屬於原版的數字 ID 方塊換成空氣（否則會被誤讀成錯誤的原版方塊），取出並轉換 RTM 方塊、方塊實體與實體；UpToDate 方塊照對照表轉成原版，其他模組的方塊、方塊實體、實體與物品變成保留原始資料的佔位物（不刪除）；原版升級後再把 RTM 方塊狀態、方塊實體與實體寫回新區塊。沒有對應物的內容變成保留原始資料的佔位物。 |
| `LegacyIds.java` | 257 | 舊 RTM 註冊名稱到 1.20 名稱的對照：1.12.2 為 `rtm:<snake_case>`（與本移植相同），1.7.10 為 `RTM:<camelCase>`（含 KaizPatchX 接受的 `RTM:rtm:<name>`），先對應到 1.12 名稱。null 表示沒有對應物（保留為佔位物），`DROP` 表示刻意丟棄。 |
| `LegacyMappings.java` | 703 | 其他模組佔位物的可擴充還原規則：舊的 `modid:name[@meta]`（可加方塊實體／NBT 條件）對應到 1.20 方塊狀態、物品或實體，並可附 NBT 轉換規則與 Java 掛鉤。規則來源依序為 Java 還原器、使用者的 `config/rtm_legacy_mappings/*.json`、各模組或資料包的 `data/<ns>/rtm_legacy_mappings/*.json`（RTM 內建 Eki Mod 對照表），以及選用的同名自動還原；目標模組未安裝時規則保留但不生效。 |
| `LegacyMaps.java` | 60 | 修正舊世界地圖物品資料（`map_<n>.dat`）全部變空白的問題：1.20.3 起原版 `MapIdFix` 會把整個檔案多包一層導致讀不到欄位，這裡改為只把資料 compound 交給修正器；另把 Forge 模組維度或地圖畫工具寫入的非標準維度 ID 轉成 `rtm:legacy/dim<id>`，讓地圖保留原本的圖像且不會被重繪。 |
| `LegacyModContent.java` | 423 | UpToDate（`uptodate`）方塊／物品到原版 1.20 內容的對照表，在世界轉換退回佔位物之前套用：目標可以是 1.20 方塊狀態、讓原版自行升級的舊原版 ID（門、樓梯、柵欄等需要鄰居更新的方塊）或物品 ID；UpToDate 木桶的方塊實體經原版替身升級。使用者決定（2026-11-30）只有 UpToDate 轉成原版內容，其他模組（含以前直接刪除的 chisel、asphaltmod）一律成為保留原始資料的佔位物；舊版的額外對照檔 `config/rtm_legacy_mod_content.txt` 不再讀取（存在時記一行）。 |
| `LegacyNbt.java` | 792 | 把舊 RTM 方塊實體、實體與物品堆疊的 NBT 轉成本移植讀取的格式（1.12.2 AppleExtended 格式）：1.12.2 資料只需改 ID 與物品堆疊；1.7.10 KaizPatchX 資料則依規則轉換模型名稱、軌道屬性、`TrainState` 到 `DataMap`、放置鍵與 KaizPatchX 載入時套用的預設值等。 |
| `LegacyPlaceholders.java` | 256 | 沒有 1.20 對應物之舊內容的無作用替身：其他模組方塊（資料存在 `LegacyPlaceholderStore`）與尚未移植的 RTM 內容（KaizPatchX 坡道軌道、部分標記、已廢除方塊、Forge 流體、未移植實體）。方塊很小、沒有碰撞、顯示屏障圖示，右鍵會說明它代表什麼；實體看不見也不會移動，原始資料全部保留以便日後還原。 |
| `LegacyPlaceholderStore.java` | 677 | 被換成佔位方塊的其他模組方塊之原始資料儲存區：不使用每個方塊一個方塊實體（chisel / asphalt 世界可能有數千萬個），而是在世界資料夾下依區域與維度各存一個壓縮 NBT 檔，以調色盤加每節區塊索引的方式記錄。 |
| `LegacyRestore.java` | 550 | 在佔位物的內容已有對應物時自動還原：載入區塊或實體、容器中的物品、物品展示框、掉落物、生物裝備、玩家物品欄與終界箱時，把可轉換的 RTM 佔位物換成實際內容；其他模組內容則依 `LegacyMappings` 還原，已還原的儲存項目會封存而非刪除。只在已轉換的世界中啟用，且先檢查調色盤，沒有相符內容的世界幾乎沒有額外負擔。 |
| `LegacySrbxRoadbed.java` | 400 | 1.7.10 KaizPatchX 世界中 SuperRailBuilderX 的路基所有權紀錄（世界資料 `data/SRBXRoadbedOwnership_<維度>.dat`，以座標＋stamp 為鍵）搬到 AppleExtended 路徑讀取的位置：轉換後該格 TE 的 ForgeData（`getTileData`）。紀錄所在區塊載入時，stamp 與 TE 現況相同才搬（否則記為過期），升格紀錄的 1.7.10 方塊 ID 換成 RTMR 給腳本的 ID、TE 快照換成轉換後的 NBT；已有的資料不覆寫；做過的座標記在 `data/rtmr_srbx_roadbed.dat`（不重複）。原 .dat 只讀。以前的 RTMR 轉換過的世界同樣在區塊載入時搬。 |
| `LegacyWorld.java` | 316 | 代表一個由 1.7.10 或 1.12.2 Forge 儲存的世界：Forge 把每個世界的數字 ID 表存在 `level.dat`，但 1.20 第一次存檔就會刪掉該段落，而區塊又是載入時才升級，所以第一次開啟時把 ID 表複製到世界資料夾的紀錄檔。該檔也記錄轉換來源版本、模組清單與計數，永不刪除。 |
| `LegacyWorldConversion.java` | 114 | 舊世界自動轉換的進入點：註冊佔位物、在專用伺服器上發出警告、儲存每個世界的紀錄；實際轉換由區塊儲存、玩家資料與 level 儲存的 Mixin 執行，單人遊戲開啟前會先要求備份。 |
| `LegacyWorldConversionClient.java` | 182 | 世界轉換的客戶端部分：佔位物的繪製，以及開發用的截圖檢查（開啟轉換後的世界，飛到 `-PrtmWorldtest` 寫出的每個目標點截圖後結束）。 |
| `LegacyWorldGenerators.java` | 97 | 原版 `WorldGenSettingsFix` 會把不認識的世界類型變成預設主世界，這裡在原版修正後把 MCTE 的舊世界類型「pictorial」與「script」改回 `mcte:pictorial` / `mcte:script`，讓新產生的區塊仍由原本的生成器產生。 |
| `ModelPackWaitScreen.java` | 48 | 在客戶端還在建構 RTM 模型包時開啟世界會顯示此等待畫面，建構完成後才進入世界（1.12 在主選單前就完成建構，繪製器假設模型已建構好）。 |

## compat/world（common）

Forge 1.12 強制區塊載入（chunk loading）的相容實作。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ForgeChunkManager.java` | 213 | 以 1.20 區塊票證實作 RTM 用到的 Forge 1.12 `ForgeChunkManager`：`forceChunk` 使用等級 31 的票證（實體會 tick），超過深度時解除最舊的區塊；每張 RTM 票證有自己的 1.20 票證鍵，列車與轉向架強制同一區塊時不會互相解除。也讓有強制區塊的世界在沒有玩家時繼續 tick 實體（1.20 原本只對 `/forceload` 區塊這樣做），讓開啟區塊載入器的列車能在無人時繼續行駛。 |
| `RTMChunkTicketData.java` | 234 | Forge 1.12 票證儲存與讀取的對應實作，每個 level 一個檔案：儲存票證類型、深度與模組資料（實體票證另存實體 UUID 與所在區塊）；載入時等實體或 level 就緒後交給 RTM 的載入回呼，讓區塊載入器在伺服器重啟後重新強制它們的區塊。 |

## devtest（common）

遊戲程式到開發用測試的唯一連結；測試本體、結束保護與串接執行器都在 `common/src/dev`（第二部分），正式遊戲中永遠不啟用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `DevHooks.java` | 48 | 遊戲程式到開發用測試的唯一連結（在正式 jar 裡）：原本登錄測試的地方改呼叫 `DevHooks.site("名稱")`，時機與順序不變；以類別名稱找 `DevSites`，正式 jar 沒有它時每個呼叫點什麼都不做。 |

## entity/ai（common）

實體 AI 的相容層。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LegacyEntityAIBase.java` | 96 | 以 1.20 `Goal` 實作 1.12 `EntityAIBase` 的方法名稱（`shouldExecute`、`startExecuting`、`updateTask` 等），並把 1.12 的 mutex bits 對應到 `Goal.Flag`，且讓執行中的目標每 tick 更新（1.20 預設每兩 tick 一次），讓 RTM 的 NPC AI 任務維持 1.12 程式碼與行為。 |

## entity（common）

實體相關的客戶端分離類別與材質相容。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `EntityBulletClient.java` | 46 | 1.12 `EntityBullet#updateClient`（僅客戶端）的內容，從共用類別中分離出來，避免專用伺服器載入客戶端類別。 |
| `LegacyBlockMaterial.java` | 93 | 1.20 方塊已沒有「材質」，這裡提供 `EntityBullet` 判斷用的 1.12 `IBlockState#getMaterial()`：NGT / RTM 方塊用其 1.12 材質，1.12 已存在的原版方塊依當時的方塊建構子對照，新方塊則依 1.20 方塊標籤推測。讓子彈擊中玻璃等方塊時的行為與 1.12 相同。 |

## entity/fluid（common）

流體實體的客戶端部分。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `EntityFluidClient.java` | 20 | `EntityFluid` 的客戶端專用呼叫（顯示聊天訊息），分開放置避免專用伺服器載入客戶端類別。 |

## entity/npc（common）

NPC 相關。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `NPCGuns.java` | 54 | 把 1.12 `EntityNPC`、`Role`、`NPCPartsRenderer`、`RenderNPC` 對手持 `ItemGun` 的各種呼叫（判斷、使用時間、停止使用、使用中 tick、右鍵）集中在一處。 |

## entity/train/ext（common）

列車實體的附加資料（給附加模組使用）。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `CarMaintenanceState.java` | 85 | `BogieMaintenance` 的內部狀態：記錄車輛哪些轉向架槽位已拆下及其轉向架最後的位置，在伺服器端以 NBT `"RTMR_Maintenance"` 隨車儲存；只有附加模組拆過轉向架的車才會有此資料。 |
| `TrainAddonData.java` | 55 | 附加模組擴充點：每輛車可存放各附加模組（以模組 ID 為命名空間）自己的 `CompoundTag`，RTM 以 NBT `"AddonData"` 隨車儲存並同步到客戶端，但自己從不讀寫。只能在伺服器端寫入。 |

## entity/train（common）

列車實體相關擴充。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `PantographTargets.java` | 72 | 附加模組擴充點：讓 RTM 以外的架空線系統提供集電弓可觸及的電線（例如 RealityCatenary）；`EntityTrainBase#getPantographMaxHeight` 會取 RTM 本身電線與各提供者中最近的一條。僅客戶端，沒有註冊提供者時行為完全不變。 |

## entity/util（common）

實體查詢工具。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ClientEntityLookup.java` | 26 | `EntityLookup` 的客戶端部分：在 `ClientLevel` 的繪製實體清單中依 UUID 找出已載入的實體。 |
| `EntityLookup.java` | 25 | 依 UUID 尋找已載入的實體：1.12 是搜尋 `world.loadedEntityList`，1.20 改由 level 的實體儲存（伺服器依 UUID，客戶端交給 `ClientEntityLookup`）。 |

## gui（common）

RTM GUI 的客戶端註冊、Swing 視窗處理與行車控制面板擴充點。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RTMGuiClientInit.java` | 53 | 1.12 裝飾方塊與截圖相機的客戶端註冊（原本位於 `ClientProxy#init`、`RTMBlock#initClient`、`RTMEventHandlerClient`）。 |
| `RTMGuiHandlerClient.java` | 166 | 1.12 `RTMGuiHandler#getClientGuiElement` 的客戶端部分（分支相同），依 GUI ID 建立對應的 RTM 畫面。 |
| `SwingHelperClient.java` | 252 | 在客戶端無法顯示 AWT 視窗時（macOS 因 AWT 與 GLFW 都需要主執行緒，或其他無頭環境），改在另一個輔助 JVM（`SwingHelperMain`）開啟 1.12 的 Swing 視窗（顏色選擇器、DataMap 編輯器、看板字型清單）。遊戲不會被阻塞，結果在客戶端執行緒套用；每種視窗一個輔助程序，隨遊戲結束；無法啟動時略過該動作並在聊天欄提示。 |
| `TrainControlPanelTab.java` | 86 | 附加模組擴充點：在行車控制面板（`GuiVehicleControlPanel`）RTM 自己的分頁之後加入附加模組的分頁，面板會把按鈕、繪製、tick 與滑鼠滾輪交給該分頁；附加模組的按鈕 ID 請用 10000 以上。沒有註冊分頁時面板不變。 |

## gui/swing（common）

不依賴 Minecraft 的 Swing 視窗程式碼，可在遊戲程序或獨立輔助程序中執行。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `SwingHelperMain.java` | 314 | Swing 輔助程序的主程式：由 `SwingHelperClient` 以相同的 java 執行檔與 RTM jar 啟動，透過 stdin / stdout（UTF-8 行、Base64 字串）與遊戲溝通，只載入不依賴 Minecraft 的類別。讓 macOS 玩家也能使用顏色選擇器、DataMap 編輯器與字型清單。 |
| `SwingWindows.java` | 136 | 1.12 的顏色選擇器（`GuiSelectModel#openColorChooser`）與看板字型清單（`GuiSignboard`）的不依賴 Minecraft 版本，視窗建構方式與 1.12 完全相同，Windows / Linux 在遊戲程序內使用，macOS 在輔助程序中使用。 |

## item/flattening（common）

物品扁平化：把 1.12 以 metadata 區分種類的 RTM 物品拆成每種一個物品，並處理舊物品堆疊的轉換。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ItemFlattening.java` | 428 | 物品扁平化的共用對照表：13 個以 1.12 metadata 區分種類的 RTM 物品（家族：非方塊 8 個、方塊 5 個）改為每種一個物品，共 89 個種類（鏡子物品已於 2026-11-28 移除）。`ItemUtil.create` / `getMetadata` 用它在「家族 + meta」與種類物品之間互換（1.12 依 meta 分支的程式碼不必改）；讀取物品堆疊時把舊 ID + 損傷值轉成新 ID；世界轉換器與腳本層也用同一張表。表格只含字串，所以在物品註冊前讀取的資料（如 `hotbar.nbt`）也能轉換。 |
| `ItemLegacyFlattened.java` | 45 | 舊扁平化 ID（`rtm:installed_object`、`rtm:material` 等）下仍註冊的物品，作為漏網舊堆疊（其他模組的物品格式、`ItemStack.CODEC`）的保險：不出現在創造模式分頁，顯示所代表物品的名稱，放進玩家物品欄時會變成該物品。 |

## item（common）

物品的客戶端分離類別。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ItemWithModelClient.java` | 19 | 1.12 `ItemWithModel#onItemRightClick` 的客戶端部分：右鍵時開啟該物品的模型選擇畫面（`displayGuiScreen`），分開放置避免專用伺服器載入客戶端類別。 |

## mcte/gui（common）

MCTE GUI 處理中只能在客戶端載入的部分。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `MCTEGuiHandlerClient.java` | 55 | 對應 1.12 `MCTEGuiHandler#getClientGuiElement`：依 GUI ID 建立 `GuiEditor`、`GuiGenerator`、`GuiPainter`、`GuiItemMiniature` 等客戶端畫面。獨立成僅限客戶端的類別，`MCTEGuiHandler` 在專用伺服器上才不會連帶載入 GUI 類別而崩潰。 |

## mcte（common）

MCTE 與追加包腳本之間的相容設定。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `MCTEScriptMembers.java` | 29 | 向共用的 `LegacyMembers` 表登錄 MCTE 腳本路徑需要的 1.7.10／1.12.2 SRG／MCP 成員名稱（如 `func_77978_p`＝取得物品 NBT、`func_74764_b`＝hasKey）。NGTO Builder v1.x 的 `render_Liner.js`／`server_Liner.js` 靠它們讀取手持迷你模型的 NBT；少了它腳本會在進入 MCTE 之前就以「func_77978_p is not a function」中止。 |

## mcte/mixin/client（common）

MCTE 在客戶端對原版類別的 mixin：MEGA_CITY 天空、迷你模型穿戴渲染、建立世界畫面的世界類型選項。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ClientLevelDataMixin.java` | 20 | 目標 `ClientLevel.ClientLevelData#getHorizonHeight`：重現 1.12 `WorldProviderMegaCity#getHorizon` = 16，MEGA_CITY 維度的天空要到 y 16 以下才變暗，而不是原版的 63。 |
| `MiniatureWornRenderMixin.java` | 31 | 目標 `LivingEntityRenderer#render` 開頭：重現 1.12 `RenderItemMiniature` 對 `RenderPlayerEvent.Pre` 與人形生物 `RenderLivingEvent.Specials.Pre` 的處理，把玩家或人形生物穿在胸部欄位的 MCTE 迷你模型畫出來。 |
| `WorldCreationUiStateMixin.java` | 27 | 目標 `WorldCreationUiState#getPresetEditor`：讓 Pictorial 世界預設出現「自訂」按鈕並開啟 `GuiCreatePictorialWorld`（1.12 `WorldTypePictorial#isCustomizable`）。1.20 的 `PresetEditor.EDITORS` 是不可變 Map，只能在查詢時擴充。 |
| `WorldTypeEntryMixin.java` | 37 | 目標 `WorldCreationUiState.WorldTypeEntry#describePreset`：MCTE 預設的「世界類型」按鈕文字沿用 1.12 的 `generator.pictorial` 翻譯（Pictorial／ピクトリアル），`script` 則如 1.12 直接顯示鍵名；否則 1.20 會去查不存在的 `generator.mcte.pictorial`。 |

## mcte/mixin（common）

MCTE 的世界生成、維度與存檔相容 mixin，讓 1.12 的 Pictorial／Script 世界類型與 MEGA_CITY 維度在 1.20 照舊運作，舊世界也能沿用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `DedicatedServerLevelTypeMixin.java` | 42 | 目標 `DedicatedServerProperties$WorldDimensionData#create`：讓 `server.properties` 的 `level-type=pictorial`／`script`（不分大小寫，同 1.12）建立 MCTE 世界；否則 1.20 會當成不存在的 `minecraft:pictorial` 預設。1.12 用 `generator-settings` 指定設定檔路徑的方式無法沿用，設定改放世界的 `mcte` 資料夾。 |
| `DimensionTypeStorageMixin.java` | 30 | 目標 `DimensionType#getStorageFolder`：舊世界的 MEGA_CITY（1.12 維度 100）繼續使用 `<world>/DIM100` 資料夾，而不是 1.20 的 `dimensions/mcte/mega_city`，轉換後維度內容才不會像是消失。 |
| `InventoryArmorSlotMixin.java` | 29 | 目標 `InventoryMenu$1#mayPlace`（玩家防具欄）：重現 Forge 1.12 `SlotArmor` 詢問 `Item#isValidArmor` 的行為，讓 MCTE 迷你模型能放進頭部或胸部欄位；1.20 原本只接受 `Mob#getEquipmentSlotForItem` 指定的單一欄位。 |
| `LevelRandomAccessor.java` | 22 | 目標 `Level#random`：存取器，替不經建構子產生的 `MiniatureServerLevel` 設定亂數來源。也用於 `FakeWorldClientLevel`（另設定 `isClientSide`）。 |
| `LevelStorageSourceGeneratorMixin.java` | 33 | 目標 `LevelStorageSource` 讀取 level.dat 的 lambda（`method_29582`）：舊 level.dat 的 `generatorName` 為 `pictorial`／`script` 時，在交給 `readWorldGenSettings` 前換成 MCTE 生成器（`LegacyWorldGenerators`），舊 MCTE 世界開啟後未生成的區域才會延續原本的地形。 |
| `PlayerListRespawnMixin.java` | 59 | 目標 `PlayerList#respawn`：重現 1.12 `WorldProviderMegaCity#canRespawnHere`，在 MEGA_CITY 死亡的玩家就在 MEGA_CITY 重生（該維度的床，否則世界出生點 x/z 的地表）。1.20 只有一個重生點，所以原本的重生點會保留，供在其他地方死亡時使用。 |
| `WorldDimensionsEntryAccessor.java` | 12 | 目標 `WorldDimensions$1Entry#key`：存取器，讓 `WorldDimensionsMixin` 判斷某個維度項目是否為 MEGA_CITY。 |
| `WorldDimensionsMixin.java` | 37 | 目標 `WorldDimensions#checkStability`／`bake`：每個世界都會帶 MEGA_CITY 維度（同 1.12），但不把它算進維度數；否則 1.20 會把所有世界標成「實驗性」並在建立／載入時跳出警告。 |

## mcte/world/gen（common）

MCTE 生成器的地形計算，在同一種子下產出與 1.12 完全相同的方塊。雜訊與洞穴／峽谷是依功能規格淨室重寫的（2026-11-30，不含 Mojang 程式，取代原本逐行複製的 `LegacyNoise`／`LegacyMapGen`），以 `MCTETerrainSelfTest` 驗證與舊類別逐位元相同。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LegacyCaveCarver.java` | 501 | 在 `LegacyPrimer` 上挖出洞穴與峽谷（周圍 17×17 個候選區塊、房間與分岔、峽谷寬度剖面、水邊停止、y 10 以下填岩漿），供開啟地圖結構時（1.7.10 layout 則一律）的 Pictorial 生成器使用，位置與 1.12 相同。每個區塊各建一個實例以配合 1.20 的多執行緒生成；方塊比對沿用 1.12 的方塊身分（花崗岩等仍算石頭、紅沙算沙），並提供呼叫端用的 `isLegacyStone`／`sameLegacyBlock`。 |
| `LegacyTerrainNoise.java` | 245 | MCTE 生成器用到的地形輔助：65536 筆正弦表的 `tableSin`／`tableCos`、`floorInt`、2D simplex（`Simplex2D`）與其 octave 合成（`SimplexOctaves`）、生態域溫度雜訊，以及舊 improved-noise／octave 建構子的亂數消耗順序。1.20 的噪聲類別取亂數方式不同，不用這份就無法與 1.12 同種子世界一致。 |
| `LegacyPrimer.java` | 76 | 1.12 `ChunkPrimer`（16×256×16，索引 `x << 12 \| z << 8 \| y`）的移植，連超出範圍參數的行為也保留，以逐位元重現 1.12 Pictorial 生成器把 y、z 顛倒呼叫 `setBlockState(x, z, height)` 的結果。 |

## mcte/world（common）

MCTE 世界生成的註冊、1.12 生態域資料與迷你模型內部世界。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LegacyBiome.java` | 211 | 提供 Pictorial 生成器需要的 1.12 `Biome` 資料：寫進 mcte.cfg 的名稱（如「Extreme Hills」）、`topBlock`／`fillerBlock`、基礎溫度（低於 0.15 時海平面下結冰）及存進區塊的 1.20 生態域。1.20 生態域依原版世界升級的資料修正決定，因此轉換過來的 1.12 區塊與新生成的區塊會得到相同生態域。 |
| `MCTEWorldGen.java` | 105 | 把 1.12 的 `WorldTypePictorial`、`WorldTypeScript` 與 MEGA_CITY 維度註冊為 1.20 的 chunk generator／biome source 類型（世界預設、維度與維度類型本身以 `data/mcte/` 資料提供）。1.20 在世界建立前就解碼生成器，所以在 SERVER_STARTING 記下伺服器的世界資料夾，第一次使用時才讀取設定。 |
| `MiniatureServerLevel.java` | 524 | MCTE 迷你模型內部世界的 `ServerLevel` 外殼：以 `Unsafe#allocateInstance` 不經建構子建立，覆寫紅石、活塞、方塊實體邏輯會呼叫的方法，改為讀寫 `MCTEWorld` 的方塊、方塊實體、排程刻與時間；聲音、粒子、遊戲事件、實體則不做事（同 1.12）。1.12 的 `MCTEWorld` 本身就是 `World`，而 1.20 的方塊邏輯要求 `Level`／`ServerLevel`，沒有它迷你模型裡的原版方塊無法模擬；失敗時 `MCTEWorld` 會停止模擬該模型。 |

## mixin（common）

RTM 對原版（及 Lithium、內建 Nashorn）類別的共通／伺服器端 mixin 與存取器：重現 1.12 Forge 事件與欄位、舊世界轉換掛點、效能索引，以及追加包腳本需要直接存取的欄位。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `AbstractContainerMenuAccessor.java` | 18 | 目標 `AbstractContainerMenu#containerId`：1.12 的 `Container#windowId` 是建構後才由 Forge `openGui` 指定；以固定 ID 原版選單為基礎的容器（如 `ContainerTrainControlPanel`＝`InventoryMenu`，ID 0）靠它取得正確的視窗 ID。 |
| `BaseCommandBlockAccessor.java` | 15 | 目標 `BaseCommandBlock#command`：追加包腳本會直接寫 1.7.10／1.12 的 `CommandBlockLogic#commandStored`，只替換指令；`setCommand` 會順便重設成功次數，所以改用欄位存取。 |
| `BlockDescriptionIdMixin.java` | 20 | 目標 `Block#getDescriptionId`：NGT／RTM 方塊保留 1.12 的翻譯鍵 `tile.<unlocalizedName>.name`，原有語言檔與追加包的 .lang 才對得上。 |
| `BlockEntityForgeDataMixin.java` | 49 | 目標 `BlockEntity#saveAdditional`／`load`：在 Fabric 上提供 Forge 1.12 的 `TileEntity#getTileData()`（所有方塊實體），以「ForgeData」標籤存讀（存成複本，同 Forge 1.20）。Forge 1.20 本身已有 `getPersistentData`，RTM 直接用它、不另外寫入。 |
| `BlockEntityPositionAccessor.java` | 15 | 目標 `BlockEntity#worldPosition`：提供 1.12 `TileEntity#setPos`；追加包腳本會在放置前移動方塊實體，而 1.20 沒有這個 setter。 |
| `BlockStateDataAccessor.java` | 19 | 目標 `BlockStateData#ID_BY_OLD`（扁平化對照表）：取得 1.13 前方塊狀態的 1.12 屬性名稱與值，供腳本呼叫 `IBlockState#getProperties`。 |
| `ChunkMapAccessor.java` | 16 | 目標 `ChunkMap#entityMap`：fixRTM NotifyUntracked 需要的 1.12 `EntityTracker#trackedEntityHashTable` 對應物。 |
| `ChunkMapChunksInvoker.java` | 13 | 目標 `ChunkMap#getChunks`：取得伺服器世界已載入的區塊，用來組出 1.12 的 `World#loadedTileEntityList`。 |
| `ChunkStorageMixin.java` | 71 | 目標 `ChunkStorage`（建構子與 `upgradeChunkTag`）：在原版區塊升級（載入時或 `--forceUpgrade`）前，把 1.13 前區塊中 RTM 與其他模組的內容取出，原版修正器跑完後再把 RTM 內容放回（`LegacyConverter`）。是舊世界 RTM 轉換的核心掛點，世界由此儲存的 region 資料夾判定。 |
| `CollisionPartsMixin.java` | 55 | 目標 `Entity#collide`（在碰撞形狀清單 STORE 時修改）：重現 1.12 `GetCollisionBoxesEvent`，把 RTM 模型的 `collisionParts` 碰撞箱加入玩家移動時的碰撞形狀，玩家才能站在列車或模型的碰撞部位上。在 STORE 處修改，其他模組改寫 `getEntityCollisions` 時也照樣有效。 |
| `CommandSourceStackAccessor.java` | 16 | 目標 `CommandSourceStack#source`：取出指令來源包裝的實際來源（伺服器主控台、指令方塊、rcon），讓 NGTLib／RTM 指令照 1.12 `ICommandSender` 的方式發訊息、取名稱、檢查管理員權限。 |
| `ConveyorEntityMixin.java` | 57 | 目標 `Entity#updateInWaterStateAndDoWaterCurrentPushing` 結尾：重現 1.12 RTM 輸送帶（`conveyorSpeed` 不為 0 的 `BlockScaffold`／`BlockScaffoldStairs`）推動實體；輸送帶算作水時，也套用 1.12 的入水狀態（水花、摔落距離歸零、滅火）。 |
| `DimensionDataStorageMixin.java` | 30 | 目標 `DimensionDataStorage#readTagFromDisk`：舊世界的地圖資料檔（`map_<id>`）先經 `LegacyMaps#beforeFixers` 處理再交給原版修正器；1.20.1 對所有 saved data 一律以 SAVED_DATA 修正，因此要在這裡辨認地圖檔。 |
| `EntityCollisionMixin.java` | 42 | 目標 `Entity#collide` 中的 `getEntityCollisions`：實作 `ILegacyCollisionBox` 的實體（RTM 流體團塊）讓其他實體以其 1.12 碰撞箱而非實體箱碰撞。裝有 Lithium 時這個注入會略過，改由 `LithiumEntityCollisionsMixin` 處理。 |
| `EntityForgeDataMixin.java` | 54 | 目標 `Entity#saveWithoutId`／`load`：在 Fabric 上提供 Forge 1.12 的 `Entity#getEntityData()`，以「ForgeData」標籤存讀。Forge 1.20 本身已有 `getPersistentData`，RTM 直接用它、不另外寫入，避免覆蓋其他模組存在其中的資料。 |
| `EntityJoinMixin.java` | 27 | 目標 `PersistentEntitySectionManager#addEntity`：重現 1.12 `EntityJoinWorldEvent`，供 RTM「delete bat」選項阻止蝙蝠加入世界（生成、世界生成或隨區塊載入皆然）。與 1.12 不同，被擋下的蝙蝠不會再被存回區塊。 |
| `EntityPerfIndexMixin.java` | 24 | 目標 `Entity#setLevelCallback`：實體加入或離開世界的實體儲存時，把實作 `IResourceSelector` 的實體登錄進或移出 `EntityPerfIndex` 的每世界索引（效能最佳化用）。 |
| `EntityStandingMixin.java` | 74 | 目標 `Entity`：存放 `Standing`（`Standing.Holder`）；站在車上時 `move` 改在車廂裡進行（模擬它的那一端：自己的玩家在用戶端、其他實體在伺服器），不會窒息、不被推出方塊。 |
| `IOWorkerMixin.java` | 26 | 目標 `IOWorker` 的 `loadAsync` lambda：修正原版的資料完整性問題（非 RTM 行為）：讀取仍在等待寫入的區塊時改交出複本，避免 `upgradeChunkTag` 修改標籤時與 IO 執行緒序列化衝突，造成「Failed to store chunk」、region 項目截斷與區塊遺失後重新生成。RTM 舊世界轉換大量載入／卸載區塊時特別容易觸發。 |
| `ItemDescriptionIdMixin.java` | 20 | 目標 `Item#getDescriptionId`：NGT／RTM 物品保留 1.12 的翻譯鍵 `item.<unlocalizedName>.name`。 |
| `ItemStackFlatteningMixin.java` | 22 | 目標 `ItemStack#of(CompoundTag)`：所有存檔中的物品堆疊（玩家背包、容器、掉落物、物品展示框、hotbar.nbt、用 `ItemStack.of` 的 RTM 方塊實體）讀取時，舊的扁平化前 ID 改成新 ID（`ItemFlattening#convertStackTag`），舊世界的 RTM 物品才不會消失。 |
| `LevelChunkPerfMixin.java` | 21 | 目標 `LevelChunk#setBlockState`：寫入鷹架（輸送帶）方塊狀態時標記該區段並把區塊登錄到世界索引，供 `EntityPerfIndex` 略過不必要的輸送帶掃描。 |
| `LevelChunkSectionPerfMixin.java` | 86 | 目標 `LevelChunkSection`（建構、`read`、`setBlockState`）：以每格一位元記錄區段中哪些格是 `BlockScaffold`／`BlockScaffoldStairs`，只替曾出現過這類方塊的區段配置，並在每次寫入時保持精確，讓輸送帶檢查可以快速略過。 |
| `LevelPerfIndexMixin.java` | 55 | 目標 `Level`：替每個客戶端與伺服器世界附加 `EntityPerfIndex` 的索引，第一次使用時以同步方式建立（區塊事件與實體回呼可能早於世界建構完成）。 |
| `LevelRailBaseTickMixin.java` | 20 | 目標 `Level#tickBlockEntities` 開頭：在原版方塊實體刻的位置，替尚未完成初始化的軌道基座方塊執行客戶端設定刻（`RailBaseTicking`），取代每個基座都掛原版 ticker 的開銷。 |
| `LevelStorageSourceMixin.java` | 34 | 目標 `LevelStorageSource#readLevelData`：舊 Forge 世界第一次開啟時，在 1.20 改寫 level.dat 之前先保存其 ID 對照表（`LegacyWorld`），並記下正在讀取的世界，供 `PrimaryLevelDataMixin` 轉換單人主機的玩家資料。單人與專用伺服器都會經過這裡。 |
| `LithiumEntityCollisionsMixin.java` | 28 | 目標 Lithium 0.12.x 的 `LithiumEntityCollisions$1$1` 迭代器：`EntityCollisionMixin` 的 Lithium 版，讓有 1.12 碰撞箱的實體在 Lithium 的碰撞與硬實體檢查中使用該碰撞箱。未安裝 Lithium 時不套用。 |
| `LivingEntityStandingMixin.java` | 32 | 目標 `LivingEntity#calculateEntityAnimation`：站在車上時走路動畫依車內移動量，不把被車載著移動當成走路。 |
| `MobStandingMixin.java` | 28 | 目標 `Mob#serverAiStep` 結尾：站在車上的生物停止尋路與移動輸入（不會自己在車內走動或走出車外），轉頭、攻擊、被推仍正常。 |
| `NashornContextMixin.java` | 28 | 目標內建 Nashorn 的 `Context#findClass`：讓追加包腳本可以使用舊的 1.7.10／1.12.2／LWJGL2 類別名稱，經 `LegacyClassAliases` 對應到移植版的類別。 |
| `NashornInstanceofMixin.java` | 22 | 目標 rtm-nashorn 的 `ScriptRuntime#INSTANCEOF`：右邊是 Java 類別時先問 `LegacyInstanceof`，有 1.12 的答案就回傳它，否則照原本的判斷。 |
| `NGTPlayerEventsMixin.java` | 39 | 目標 `Player#interactOn`／`attack` 開頭：在與 1.12 Forge 相同的位置觸發 `PlayerInteractEvent.EntityInteract` 與 `AttackEntityEvent`，供 NGTLib 保護功能（`NGTEventHandler`）在客戶端與伺服器擋下對受保護實體的互動與攻擊。 |
| `PlayerDataStorageMixin.java` | 37 | 目標 `PlayerDataStorage#load`：`playerdata/*.dat` 在原版玩家修正前先做 RTM 世界轉換（RTM 物品堆疊、乘坐狀態）。 |
| `PrimaryLevelDataMixin.java` | 27 | 目標 `PrimaryLevelData#parse`：舊世界 level.dat 中單人主機的 Player 標籤，在原版玩家資料修正前先做與 playerdata 檔相同的 RTM 預轉換（1.20.1 是在這裡才修正 Player 標籤）。 |
| `RecipeManagerMixin.java` | 39 | 目標 `RecipeManager#apply` 結尾：每次資料包（重新）載入後，把透過 NGTLib `RecipeManager` 以程式碼登錄的配方（其他模組加入的 RTM 工作台配方、彈匣補充等）加入原版配方管理器，客戶端經配方同步封包取得。 |
| `ServerEntityMixin.java` | 68 | 目標 `ServerEntity#sendChanges`：重現 fixRTM 的 `newEntityTrackerEntry`，RTM 車輛與轉向架改由 `VehicleTrackerEntry` 以 `PacketVehicleMovement` 同步位置與速度，取代原版的移動更新封包。 |
| `ServerEntityStandingMixin.java` | 27 | 目標 `ServerEntity#sendChanges`：站在車上的實體比照乘客，不送位置與速度封包（改由 `PacketStandingSync`），離開時下一次更新送完整位置。 |
| `ServerGamePacketListenerStandingMixin.java` | 25 | 目標 `ServerGamePacketListenerImpl#handleMovePlayer`／`tick`：站在車上的玩家的移動封包比照乘客，只取視角、不做移動檢查、不判定浮空踢出。 |
| `ServerPlayerAccessor.java` | 20 | 目標 `ServerPlayer`（`containerCounter`、`nextContainerCounter`、`initMenu`）：讓 `LegacyGuiHandler` 在伺服器玩家上實作 Forge 1.12 的 `openGui`。 |
| `SlotAccessor.java` | 18 | 目標 `Slot#x`／`y`：1.12 的欄位座標可以修改（MCTE `GuiEditor` 會移動快捷列欄位，伺服器端 `PacketResetSlot` 會重設），1.20 改成 final，需要存取器才能改寫。 |
| `TrackedEntityAccessor.java` | 24 | 目標 `ChunkMap$TrackedEntity#seenBy`：fixRTM NotifyUntracked 需要的 1.12 `EntityTrackerEntry#trackingPlayers`（正在追蹤此實體的玩家）。 |

## mixin/client（common）

RTM 在客戶端對原版類別的 mixin 與存取器：重現 1.12 的渲染／輸入／HUD 事件、RTM 聲音的距離衰減、追加包資源橋接，以及舊式 GL 層的效能掛點。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `AbstractContainerScreenAccessor.java` | 18 | 目標 `AbstractContainerScreen#menu`：1.12 `GuiContainer` 的 `inventorySlots` 可替換（`GuiRTMWorkBench` 第 1／2 頁顯示僅客戶端的配方容器），1.20 的 `menu` 是 final，靠此存取器替換。 |
| `BlendModeAccessor.java` | 14 | 目標 `BlendMode#lastApplied`（靜態）：`LegacyGL` 的 `applyonce`（舊式區段開始時省略完整的 `ShaderInstance#apply`）用，判斷 `legacy_gl` 的混合模式是否就是最後套用的那一個（`apply()` 此時本來就會略過混合模式）。 |
| `BufferBuilderLegacyVertexMixin.java` | 63 | 目標 `BufferBuilder`：實作 `LegacyVertexSink`。在 NEW_ENTITY 格式、目前頂點尚未寫入任何元素且沒有預設顏色時，一次寫入與元素鏈 `vertex().color().uv().overlayCoords().uv2().normal().endVertex()` 相同的 36 位元組（位置 float、顏色 byte、UV float、overlay 與光照貼圖各兩個 short、法線以 `normalIntValue` 轉 byte，padding 不動）再 `endVertex`；條件不符時回傳 false，由呼叫端照舊走元素鏈。 |
| `ChannelLegacyAttenuationMixin.java` | 131 | 目標 OpenAL `Channel`（`setVolume`、`setSelfPosition`、附加緩衝、`destroy`）：對使用多聲道緩衝的 RTM 聲音套用 1.12 paulscode 的軟體線性衰減（AL_GAIN＝距離增益×音量），否則 OpenAL 完全不衰減立體聲。非 RTM 聲音與單聲道緩衝的行為與原版完全相同（見 `LegacyAttenuation`）。 |
| `ClientLanguageMixin.java` | 21 | 目標 `ClientLanguage#appendFrom`：在同語言的 json 語言檔之後加入追加包的 .lang 項目，讓追加包能如 1.12 般覆蓋翻譯。 |
| `ClientPackSourceMixin.java` | 23 | 目標 `BuiltInPackSource#loadPacks`：在原版客戶端資源包旁註冊 RTM 追加包橋接資源包，追加包的材質、聲音等資源才能被 Minecraft 讀到。 |
| `ConnectScreenMixin.java` | 36 | 目標 `ConnectScreen#startConnecting`：加入伺服器（伺服器列表、直接連線、區網、快速遊玩）前，先等本機 RTM 模型包載入並建構完成，與開啟單人世界時一樣。否則伺服器只送一次的模型組名稱會被全部丟棄，所有模型選擇 GUI 顯示「Can't get list」、放置物變成隱形假模型，直到重新連線。 |
| `GameRendererFovAccessor.java` | 12 | 目標 `GameRenderer#fov`：NGTLib `ClientProxy#zoom` 調整視野縮放用（1.12 `EntityRenderer.fovModifierHand`）。 |
| `GameRendererTexturePumpMixin.java` | 25 | 目標 `GameRenderer#render` 開頭與結尾：每幀繪製前執行 `PackTextures` 的非同步追加包材質上傳步驟、遞增 `VehicleRenderCache` 的幀計數（同一幀的陰影與主畫面共用紀錄），並設定 `AnimSmoothing` 的 partial tick（結尾清除）。 |
| `GameRendererVehiclePickMixin.java` | 33 | 目標 `GameRenderer#pick` 中的 `ProjectileUtil#getEntityHitResult` 呼叫：前後呼叫 `VehiclePick.begin(partialTicks)`／`end()`，標出「準星點選中」，讓 `ProjectileUtilVehiclePickMixin` 只在這段期間作用。 |
| `GlStateManagerBatchMixin.java` | 36 | 目標 `GlStateManager` 的全部 void 方法（狀態、材質、buffer、framebuffer、shader、uniform、讀回）：開頭先畫掉 `LegacyGL` 累積的合併 draw（`LegacyGL#onExternalGl`），讓它們仍排在這次呼叫之前；`LegacyGL` 自己的呼叫不觸發；沒有累積時沒有作用。 |
| `GlStateManagerVaoMixin.java` | 37 | 目標 `GlStateManager`（`_glBindVertexArray`、`_bindTexture`、刪除材質）：記錄目前綁定的 VAO 並計算材質綁定變化，讓 `LegacyMeshArena` 只在中途被其他東西綁過時才重綁共用 VAO、`LegacyGL` 只在材質變更後重綁取樣器，減少 GL 呼叫。 |
| `GuiHotbarMixin.java` | 17 | 目標 `Gui#renderHotbar` 開頭：重現 1.12 `RenderGameOverlayEvent.Pre(HOTBAR)`，繪製 RTM 駕駛室內的 HUD（`GuiIngameCustom`）。 |
| `GunFovMixin.java` | 16 | 目標 `AbstractClientPlayer#getFieldOfViewModifier`：重現 1.12 `FOVUpdateEvent`，以 `RTMCore.proxy.getFov` 取代視野倍率（槍械瞄準時的縮放）。 |
| `GunHandMixin.java` | 28 | 目標 `GameRenderer#renderItemInHand`：重現 1.12 `RenderHandEvent`，在火砲／瞄準鏡視角模式（0～2）不畫手，並以世界相機變換畫出第一人稱的槍口火光。 |
| `GunPlayerRenderMixin.java` | 32 | 目標 `PlayerRenderer#render` 結尾：重現 1.12 `RenderPlayerEvent.Post`，以該事件當時的 GL 模型視圖（相機變換）畫出第三人稱的槍口火光。 |
| `KeyboardInputMixin.java` | 20 | 目標 `KeyboardInput#tick` 結尾：重現 Forge 1.12 `InputUpdateEvent`（讀完移動按鍵後觸發），供 `RTMKeyHandlerClient#onInputUpdateEvent` 處理按鍵輸入；只對本機玩家呼叫。 |
| `LevelRendererBallastMixin.java` | 17 | 目標 `LevelRenderer#setSectionDirty`：區段被標記重建時通知 `RailBallastInvalidator`，讓 RTM 道碴隨所在區段一起重建（使用者選定的 KaizPatchX 行為）。 |
| `LevelRendererBlockEntityPassMixin.java` | 57 | 目標 `LevelRenderer#renderLevel`：開頭通知 `RailScriptThrottle` 新的一幀（遠處軌道腳本的排程）；標出方塊實體迴圈（實體迴圈結束的 `endLastBatch` 前——Sodium 在其後的 `checkPoseStack` 畫方塊實體——以及 `"blockentities"` 區段開始，到 `"destroyProgress"`）；只有在這段內 `LegacyGL` 才讓一個方塊實體的合併 draw 留到下一個方塊實體（`RenderPerf.crossbatch`）；結束時（與 `renderLevel` 結尾）畫掉剩下的。2026-12-01：另標出實體迴圈（`"entities"` 開始到其結束），讓列車區段比照方塊實體延續（`LegacyGL.beginEntityPass`／`endEntityPass`，C1）。 |
| `LightTextureBenchMixin.java` | 26 | 目標 `LightTexture#tick` 結尾：僅供量測（`-Drtm.bench.noflicker=true`）：把光照貼圖的隨機方塊光閃爍固定為 0，讓同一視角的截圖能逐像素比較渲染路徑；平時不作用。 |
| `ListenerLegacyAttenuationMixin.java` | 21 | 目標 OpenAL `Listener#setListenerPosition` 結尾：聽者移動時重新計算每個 RTM 聲源的距離增益，重現 1.12 `Library#setListenerPosition` 的行為（見 `LegacyAttenuation`）。 |
| `LocalPlayerStandingMixin.java` | 19 | 目標 `LocalPlayer#moveTowardsClosestSpace`：站在車上時不被推出世界方塊（車廂會穿過方塊）。 |
| `MouseHandlerAccessor.java` | 15 | 目標 `MouseHandler#xpos`／`ypos`：開發用 GUI 測試（`-Drtm.guitest`）模擬點擊時設定游標位置。 |
| `NVDEntityRenderMixin.java` | 46 | 目標 `LivingEntityRenderer#render`：重現 1.12 `RenderLivingEvent.Pre/Post`，觀看者戴著夜視裝置時，其他生物以全亮度與 (1.0, 0.5, 0.4) 色調繪製。1.12 另外會關掉光照陰影，1.20 的實體著色器則保留陰影。 |
| `PauseScreenAccessor.java` | 12 | 目標 `PauseScreen#showPauseMenu`：1.20.1 沒有 1.20.2 才加入的 `showsPauseMenu()`，以欄位存取補上。 |
| `PlayerCantRenderMixin.java` | 77 | 目標 `PlayerRenderer#render` 前後：使用者決定（2026-11-30；1.12 的玩家一律直立）：站在車上（可站立地板）或坐在座位／駕駛席的玩家，身體與頭一起依車廂的超高（roll）傾斜繪製，繞玩家所在點、沿車廂長軸旋轉（Y(yaw)→Z(roll)→Y(−yaw)），與車體相同的滾轉但不含坡度；臥鋪（座位類型 3）維持自己的姿勢，roll 為 0 時不動。 |
| `ProjectileUtilVehiclePickMixin.java` | 38 | 目標 `ProjectileUtil#getEntityHitResult` 中的 `Level#getEntities` 與 `Entity#getBoundingBox`：只在 `VehiclePick.active()`（準星點選中）時，把畫出的箱子可能進入搜尋範圍的 RTM 車輛／轉向架／座位加入候選，並改用這一幀描繪位置的箱子判定；其他實體與其他呼叫者（投射物）不變。 |
| `RenderTargetDepthMixin.java` | 25 | 目標 `RenderTarget#createBuffers` 中的 `_texImage2D`（內部格式參數）：1.12 的 Framebuffer 要求 24 位元深度（`GL_DEPTH_COMPONENT24`），1.20 以未指定大小的 `GL_DEPTH_COMPONENT` 配置，位元數由驅動決定，有的驅動給得較少，遠處車內座椅（車體內側數公分）就會透出車體。這裡把所有 render target 的未指定深度格式改要 `GL_DEPTH_COMPONENT24`（render target 之間會互相複製深度，所以一起改），其他格式（顏色貼圖、Forge 帶 stencil 的 `GL_DEPTH32F_STENCIL8`）不變。 |
| `ScreenEffectRendererStandingMixin.java` | 21 | 目標 `ScreenEffectRenderer#getViewBlockingState`：站在車上時頭穿過方塊（低隧道）不顯示方塊內畫面。 |
| `ShaderInstanceAccessor.java` | 32 | 目標 `ShaderInstance`（`lastProgramId`、`uniforms`、`samplerNames`、`blend`，以及靜態的 `lastAppliedShader`）：`LegacyGL` 繪製快速路徑用，在連續的舊式繪製之間保持 `legacy_gl` 著色器程式綁定，並讓 `applyonce` 判斷上次套用 `apply()` 的是否仍是 `legacy_gl`。 |
| `SleeperSeatRenderMixin.java` | 55 | 目標 `PlayerRenderer#render` 前後：重現 1.12 `RTMEventHandlerClient#onRenderPlayer`，坐在臥鋪座位（座位類型 3）的玩家以躺下的姿勢繪製；旋轉照 1.12 的矩陣順序套用，並抵銷 1.20 渲染器已做的平移。 |
| `SoundBufferAccessor.java` | 14 | 目標 `SoundBuffer#format`：讀取靜態緩衝的聲道數，供 `ChannelLegacyAttenuationMixin` 判斷是否為多聲道。 |
| `SoundEngineAccessor.java` | 16 | 目標 `SoundEngine#instanceToChannel`：取得正在播放的聲音實例，對應 1.12 `SoundManager.playingSounds`（AppleExtended ARSE 以反射讀取）。 |
| `SoundEngineLegacyAttenuationMixin.java` | 49 | 目標 `SoundEngine#play`：在聲道設定排入佇列後、附加緩衝前，把 RTM 聲音的 1.12 衰減距離（`16 * max(volume, 1)`，播放開始時固定）交給聲道，供 `LegacyAttenuation` 使用。 |
| `SoundManagerAccessor.java` | 13 | 目標 `SoundManager#soundEngine`：聲音探測工具 `SoundProbe` 與 AppleExtended ARSE 使用（1.12 `SoundHandler.sndManager`）。 |
| `SpriteSourceListMixin.java` | 34 | 目標 `SpriteResourceLoader#load`（1.20.2+ 的 `SpriteSourceList`）：重現 1.12 `TextureStitchEvent.Pre` → `DecorationStore#onTextureStitch`，把裝飾方塊材質（`deco*.png`）加入方塊圖集。 |
| `TextureAtlasAccessor.java` | 16 | 目標 `TextureAtlas#texturesByName`：取得圖集中已上傳的精靈（1.12 `TextureMap#mapUploadedSprites`），用於裝飾方塊材質清單。 |
| `UniformAccessor.java` | 15 | 目標 `Uniform#dirty`：`LegacyGL` 快速路徑（`RenderPerf.uniforms`）用，判斷 uniform 是否仍是上次送進程式的值，以省略重複上傳。 |
| `VehicleChunkRenderMixin.java` | 41 | 目標 `LevelRenderer#renderLevel`：對 RTM 車輛（`EntityVehicleBase`）拿掉「所在區段已編譯」的繪製條件，重現 AppleExtended `WeatherEffectDummy` 的效果：車輛所在區段尚未編譯時也照樣顯示，不會突然消失。 |
| `WorldOpenFlowsMixin.java` | 75 | 目標 `WorldOpenFlows#doLoadLevel`：開啟 1.7.10／1.12.2 舊 Forge 世界、即將進行 RTM 轉換前，先用原版的備份確認畫面詢問是否備份（原版只在快照升降級時詢問）；按取消則回到上一個畫面。 |

## mixin/fixrtm/client（common）

fixRTM 在客戶端的功能移植。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `SoundLibraryMixin.java` | 61 | 目標 OpenAL `Library#init`：實作 fixRTM 的 `expandPlayableSoundCount` 選項，向 OpenAL 要求 1024＋32 個單聲道音源並放寬聲道池上限，盡量得到 1.12 的 1024 一般／32 串流聲道，大量列車聲音同時播放時不會被截掉。OpenAL 給得較少時聲道池跟著縮小，拒絕時則照未開選項建立。 |

## mixin/fixrtm（common）

fixRTM 的共通功能移植。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `CrashReportMixin.java` | 38 | 目標 `CrashReport#getDetails`：重現 Forge 1.12 `FMLCommonHandler#registerCrashCallable`，在當機報告的「System Details」列出 fixRTM 登錄的項目（「RTM Model Status」），方便判讀與模型包有關的當機。 |

## modelpack（common）

模型包載入的選用記憶體最佳化。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LazyConstruct.java` | 140 | 選用的延遲模型建構（`rtm.cfg` 的 `lazyModelConstruct=true` 或 `-Drtm.mem.lazyConstruct=true`，預設關閉）：客戶端載入模型包時照常登錄所有模型組（json、名稱、清單、指令、多人模型清單不變），但等到第一次需要（`getResourceSet`、`getModelList`、選擇畫面繪製該按鈕時）才解析模型與建立腳本。可降低記憶體與載入時間，代價是模型第一次出現時短暫卡頓；專用伺服器與關閉選項時完全不受影響。 |

## network（common）

RTMR 新增的封包，以及客戶端→伺服器封包的安全檢查。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `PacketGuard.java` | 81 | 指名方塊或實體的客戶端→伺服器封包共用檢查：`canSee` 要求目標位於傳送者世界的已載入區塊、且在伺服器視距（+1 區塊）內；`inReach` 要求在可操作距離（原版容器距離 8＋2 格）內，用於右鍵開啟的畫面。兩者都先檢查區塊，偽造座標不會載入或生成區塊，藉此擋下惡意客戶端的遠端操作。 |
| `PacketServerSettings.java` | 56 | 伺服器→用戶端（加入時、設定變更時）：用戶端必須依伺服器的設定，目前是 `Rail/disableAutoSplitByDefault`（新軌道物品預設是否勾選 Disable Auto Split）。 |
| `PacketStandingReport.java` | 54 | 用戶端→伺服器：自己的玩家站在哪節車的哪個車內位置（或沒有站在車上）。 |
| `PacketStandingSync.java` | 75 | 伺服器→附近用戶端：某節車上站著的實體與車內位置（只送有變動者）以及離開的實體。 |

## ngtlib/block（common）

1.12.2 方塊 API 在 1.20 的替代介面與工具，讓 NGT／RTM 方塊維持原本的 meta、硬度、光照、材質與破壞行為。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ILegacyMetaBlock.java` | 20 | 1.12.2 `Block#getStateFromMeta`／`getMetaFromState` 的介面：1.20 沒有方塊 meta，用過 meta 的 RTM 方塊改以 BlockState 屬性精確重現 meta 值並實作此介面，供舊世界轉換與腳本使用；沒有 meta 的方塊用預設（meta 0 ↔ 預設狀態）。 |
| `IRemovedByPlayer.java` | 21 | Forge 1.12.2 `Block#removedByPlayer`：玩家破壞方塊時（`playerWillDestroy` 之後）取代移除動作，回傳 false 即保留方塊。由兩端的 `ServerPlayerGameModeMixin`／`MultiPlayerGameModeMixin` 呼叫，預設實作為 `defaultRemovedByPlayer`。 |
| `ISubBlocks.java` | 10 | 1.12.2 `Block#getSubBlocks`：方塊物品在創造模式分頁顯示的各個子堆疊。 |
| `ITickableTileEntity.java` | 11 | 1.12.2 方塊實體的 `ITickable`：`update()` 在兩端每刻執行；`BlockContainerCustom#getTicker` 會替實作此介面的方塊實體類型提供 ticker。 |
| `LegacyBlockProps.java` | 169 | 以相同算式重現 1.12.2 建構後設定（`setHardness`、`setResistance`、`setLightLevel`、`setLightOpacity`、`setSoundType`、`setTickRandomly`）的建構器，因為 1.20 要在方塊建構前就放進 `BlockBehaviour.Properties`。也宣告 1.12 的 `isOpaqueCube`／`isFullCube`，決定遮擋、預設光透度、紅石傳導與窒息；採集工具改以 `mineable/pickaxe` 標籤表達。 |
| `LegacyLight.java` | 47 | 由方塊實體決定的方塊亮度：1.12 可依方塊實體回傳每個位置的亮度，1.20 光照只看方塊狀態，因此加上 `LIGHT` 屬性，並在每次方塊實體更新後由伺服器同步成 1.12 的值（`ILightValueTile#getLightValue`）。舊世界載入時會有一刻沒有光。 |
| `LegacyLiquidFluid.java` | 136 | `BlockLiquidBase`（RTM 液體，如鐵水、爐渣）的流體狀態：本身不流動擴散（仍由 RTM 方塊邏輯處理，同 1.12），存在是為了讓原版流體渲染器畫出它、液體射線偵測能命中，以及藉 `minecraft:lava` 標籤給 1.12 熔岩材質的液體熔岩效果。 |
| `LegacyMaterial.java` | 59 | RTM 方塊依賴的 1.12.2 `Material` 部分（數值與 1.12 原版常數相同）；1.20 已無 Material，其效果分散在 `BlockBehaviour.Properties` 與方塊標籤（見 `LegacyBlockProps`）。 |

## ngtlib/command（common）

NGTLib／RTM 指令的 1.12 指令系統相容。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `CommandNGTClient.java` | 20 | `/ngt clearMedia` 的客戶端部分：1.12 由整合伺服器執行緒直接呼叫僅客戶端的 `MediaBase`；此類別只在整合伺服器執行該指令時才載入，專用伺服器不會碰到客戶端類別。 |
| `LegacyCommand.java` | 253 | 在 Brigadier 上重現 1.12 `CommandBase`／`CommandHandler` 的介面，讓 NGTLib／RTM 指令維持 1.12 的參數切分（連續空白產生空參數、尾端空白去除）與權限等級，且每個指令都有 Tab 補完。與 1.12 的差異：權限不足時顯示「Unknown or incomplete command」，例外訊息與 `/help` 顯示採 1.20 樣式。 |

## ngtlib/entity（common）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ILegacyCollisionBox.java` | 11 | 1.12 `Entity#getCollisionBoundingBox()` 與實體箱不同時的介面：其他實體移動時碰撞的實心箱，由 `EntityCollisionMixin` 使用（1.20 只用實體箱）。 |

## ngtlib/io（common）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `SharedZipFile.java` | 72 | 以非 UTF-8 字集（MS932 追加包）讀取的壓縮檔，每個檔案只共用一個 `ZipFile` 物件。JDK 17 非 UTF-8 的 ZipCoder 只有一個非執行緒安全的解碼器，模型包載入執行緒與版本檢查同時讀同一個 MS932 包時會損壞（「Current state = FLUSHED, new state = CODING_END」）；共用後所有項目名稱都在同一把鎖下解碼，讀取內容與時機不變。 |

## ngtlib/item/craft（common）

RTM 工作台配方的 1.12 比對規則與資料包格式。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LegacyIngredient.java` | 277 | 1.12 `ShapedRecipes55`（5×5 工作台配方）的一格：重現 1.12 的物品＋meta（32767＝任意）、礦物辭典、染料比對規則，可列多個替代品或 1.20 物品標籤（如 `#minecraft:planks`、`#rtm:steel_ingots`）。也提供資料包 JSON 格式，可用 `damage` 指定精確耐久（如滿彈匣）；第一個替代品是工作台配方頁顯示的物品。 |
| `LegacyRecipe.java` | 51 | 在 1.20 合成配方上提供 NGTLib 配方用到的 1.12 `IRecipe` 部分（註冊名、`getRecipeOutput`）。RTM 自己的配方改為資料包 JSON（`rtm:shaped55`／`rtm:repair`），其他模組以 `RecipeManager#addRecipe` 加入的則由 `RecipeManagerMixin` 在資料包載入後加入原版配方管理器，兩者都會同步到客戶端。 |

## ngtlib/item（common）

1.12.2 物品 API 的替代介面。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ICreativeSubItems.java` | 13 | 1.12.2 `Item#getSubItems`：物品在創造模式分頁顯示的子物品，實作以 `NGTRegHandler.isInCreativeTab` 判斷分頁（同 1.12 `isInCreativeTab`）。 |
| `IItemBlockMeta.java` | 6 | 1.12.2 `ItemBlock#getMetadata(int damage)`：有子類型的方塊物品由耐久值換算要放置的 meta。 |

## ngtlib/renderer/compat（common）

「LegacyGL」舊式渲染相容層：在 1.20 core profile 渲染器上模擬 OpenGL 1.x 固定管線、LWJGL2 與 1.12 的渲染類別，讓 RTM／NGTLib 原本的渲染程式與追加包腳本照舊繪製，並包含高多邊形模型的效能最佳化。腳本經類別別名使用這些替身。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `BlockEntityCulling.java` | 263 | 依渲染包圍盒對舊式（1.12 TESR）方塊實體渲染器做視錐剔除，補上 1.20 沒有的逐方塊實體視錐測試。預設的 EXTENDED 模式還修正 1.12 的缺陷：模型本體在畫面內、所在區段卻在畫面外時被隱藏（伸出區段的模型改放全域清單）；`-Drtm.cullmode=1.12` 可切回 1.12 原規則。全域方塊實體也只畫一次，不會像 1.20 那樣畫兩次。 |
| `BufferBuilder.java` | 72 | 1.12 `BufferBuilder` 子集（begin／pos／tex／color／normal／lightmap／endVertex），送進 `LegacyGL.Mesh`；頂點格式沒有的元素不傳，使 GL 的「目前值」（如 POSITION_TEX 時的 glColor）照 1.12 套用。 |
| `DefaultVertexFormats.java` | 27 | 1.12 `DefaultVertexFormats`：決定 `BufferBuilder` 會傳遞哪些頂點元素。 |
| `GL11.java` | 775 | LWJGL2 `org.lwjgl.opengl.GL11` 的替身，供 1.7.10／1.12.2 程式與追加包腳本使用。繼承真正的 LWJGL3 類別，未模擬的常數與呼叫照常解析；固定管線呼叫（矩陣、目前顏色、enable 位元、即時模式、顯示清單）轉交 `LegacyGL`，方法簽名依 LWJGL2。 |
| `GL13.java` | 70 | LWJGL2 `org.lwjgl.opengl.GL13` 的替身（別名），建在舊 GL 層上：`glActiveTexture` 只記在 `GlStateManager`（與 `OpenGlHelper#setActiveTexture` 相同，不切換 GL 本身；`GL11.glGetInteger(GL_ACTIVE_TEXTURE)` 回答它），`glMultiTexCoord*` 依單元寫到單元 0 的目前貼圖座標或光照貼圖座標，`glClientActiveTexture` 不做事；常數照 GL 1.3。以前腳本拿到的是 LWJGL3 自己的 GL13，core profile 沒有 `glMultiTexCoord*`，呼叫時 LWJGL 直接讓 JVM 中止（SuperRailBuilderX 工具 GUI 每幀還原兩個單元的貼圖座標）。只在客戶端。 |
| `GlStateManager.java` | 82 | 1.12 `GlStateManager`（MCP 名稱）建在舊式 GL 層上，腳本經類別別名使用，SRG 名稱由 `LegacyMappingsClient` 對應。 |
| `GpuMesh.java` | 125 | `LegacyGL` 繪製的 GPU 幾何介面：可以是原版 `VertexBuffer`（每個網格一個 VAO），或共用 `LegacyMeshArena` 緩衝中的一段（多個網格共用 VAO，連續繪製不必切換）；兩者畫出完全相同的頂點與順序。`live()` 在網格關閉後為 false（其儲存區可能已放了別的幾何），`LegacyDrawRecorder` 的紀錄不會重播已關閉的網格。 |
| `IrisCompat.java` | 157 | 舊式 GL 層的 Iris 光影支援：啟用光影包時，Iris 會鎖住其他程式的顏色／深度寫入，使 RTM 自己的 `rtm:legacy_gl` 繪製全部消失；此時 `LegacyGL#draw` 改用 Iris 覆寫後的實體著色器畫同樣的頂點緩衝。以著色器類別偵測覆寫，不需編譯期依賴 Iris。 |
| `IrisPbr.java` | 160 | 光影包（Iris／Oculus）下追加包貼圖的 PBR（LabPBR `_n`／`_s`，2026-12-01 使用者回報）：Iris 只為原版 `SimpleTexture`／`TextureAtlas` 類別載入 PBR 貼圖，並以 TextureTracker 由 GL id 找貼圖物件，RTM 的 `AsyncPackTexture` 兩者都沒有。這裡向 `PBRTextureLoaderRegistry` 登記該類別的載入器（與 SimplePBRLoader 相同的 `<路徑>_n.png`／`_s.png`），背景上傳完成時登記 id，並提供 pipeline 目前的法線／高光貼圖，讓 `LegacyGL#drawIris` 的快速路徑在它們改變時完整 apply。反射＋動態代理，不需編譯期依賴；`-Drtm.iris.nopbr=true` 關閉，`-Drtm.iris.pbrlog=true` 記錄每次查找。 |
| `Keyboard.java` | 329 | LWJGL2 `org.lwjgl.input.Keyboard` 子集（以 GLFW 輪詢）：提供腳本使用的 LWJGL2 按鍵碼（`KEY_*`，也接受純數字）與 `isKeyDown`；不模擬事件佇列（next／getEventKey）。`setSimulatedKey` 讓開發用自我測試模擬按鍵（只影響腳本的輪詢）。 |
| `LegacyBlockRenderer.java` | 75 | 以 `LegacyGL` 重現 1.12 `BlockRendererDispatcher#renderBlockBrightness`：用即時模式畫出方塊狀態的烘焙模型（Y 軸轉 90 度、亮度為顏色、染色面乘上染色索引 0 的方塊顏色）。限制：箱子這類需方塊實體模型的方塊不在此繪製。 |
| `LegacyDrawRecorder.java` | 396 | 遠處軌道腳本節流（`RailScriptThrottle`）用：錄下一次腳本呼叫經 `LegacyGL` 畫的每個 draw（顯示清單／靜態網格、mesh flags、完整固定管線狀態、legacy modelview 與其 JOML properties、貼圖矩陣）以及呼叫前後的狀態、堆疊深度；重播時逐一設回狀態與矩陣、呼叫同一個 `LegacyGL.draw`（照樣走快速路徑與合併），最後留下呼叫後的狀態。鏡頭與錄製時相同則矩陣逐位元相同；鏡頭移動後以 double 算「相對起始矩陣」的變換再乘上目前的起始矩陣。立即幾何、顯示清單編譯／刪除、非 LegacyGL 的 GlStateManager 呼叫、巢狀區段、GL_SELECT、點光源／光照 texgen、載入中的材質、堆疊不平衡、腳本錯誤等一律不錄；呼叫前狀態不同、網格已關閉、換 shader 時不重播。2026-12-01 起近距離軌道腳本與列車車體也使用（`RailScriptThrottle` 的 nearReplay、`VehicleRenderCache`）：`sameOutput` 判斷兩筆紀錄是否畫出相同內容；「車輛模式」（`begin(x, y, z, true)`）允許光照漸層與點光源，與鏡頭有關的平面與光源位置不進紀錄、重播時沿用當下的值，即時幾何經 `RawMeshCache` 的靜態網格錄製。光影包使用中也錄製（`RenderPerf.iristhrottle`）。 |
| `LegacyEntityRenderer.java` | 80 | 在 1.20 `EntityRenderer` 上實作 1.12 `Render<T>`，經 `LegacyGL` 繪製，重現 1.12 傳給 `doRender` 的相機變換、相對座標與內插 yaw。第 0 道在 1.20 渲染呼叫中執行，`shouldRenderInPass(1)` 的半透明第 1 道交給 `LegacyTranslucentPass` 在 1.12 的時機繪製。 |
| `LegacyGL.java` | 4318 | 舊式渲染相容層的核心：在 1.20 core profile 渲染器上模擬 RTM／NGTLib 與追加包腳本使用的 OpenGL 1.x 固定管線。自行維護模型視圖／材質／投影矩陣堆疊，把顯示清單錄成操作清單並將幾何上傳成 GPU 緩衝（重播成本接近 glCallList），以 `rtm:legacy_gl` 著色器重現材質、顏色、光照、光照貼圖、alpha 測試與霧。只在渲染執行緒使用。也包含不改畫面的繪製快速路徑（皆可由 `RenderPerf` 關閉）：區段開始時省略重複的 `ShaderInstance#apply`（`applyonce`）；與上一次完整 draw 只差模型視圖、法線矩陣、光照貼圖座標與光源方向的 draw 只設定並上傳這些（`fastDraw`）；靜態 arena 網格的快速路徑 draw 依舊式區段記錄，再以 `glMultiDraw*Indirect` 與 `legacy_gl` 的雙胞胎程式依記錄順序一次畫出（`LegacyGL.Batch`，每個 draw 的矩陣與光照貼圖座標放在以 `gl_DrawIDARB` 索引的 uniform block），沒有 multi draw indirect／`ARB_shader_draw_parameters` 的 GL（macOS 的 OpenGL 4.1 on Metal）改用 instanced 備援：同樣的記錄放進同一個 uniform buffer，以 `glBindBufferRange` 分窗綁定，另一個雙胞胎程式以 `LegacyBase + gl_InstanceID` 取記錄（GLSL 1.50 core，不需擴充），依記錄順序以 `glDrawArraysInstanced`／`glDrawElementsInstancedBaseVertex` 畫，連續同一網格範圍的 draw 合成一次呼叫（每個 instance 一個 draw，順序不變），其餘每個 draw 只設 `LegacyBase`（`RenderPerf.instanced`；multi draw indirect 可用時絕不使用，開發用 `-Drtm.perf.forceInstanced=true` 可強制；雙胞胎程式建不起來或 uniform block 太小時記錄一次 log 後該路徑不再使用，照快速路徑逐一畫），以及不透明的合併 draw 在方塊實體迴圈內留給下一個方塊實體（`crossbatch`）；任何其他 GL 使用、狀態或著色器變更前都會先畫掉累積的 draw。`batchStatus()` 說明目前用哪條合併路徑與原因，並附上視窗大小與 framebuffer 大小（Retina 兩者不同）；`logStartup()` 在客戶端啟動時記錄一次 GL renderer、視窗／framebuffer 大小與合併路徑。另提供遠處軌道腳本節流的錄製／重播掛點（`LegacyDrawRecorder`），重播的 draw 與前一個重播 draw 只差模型視圖時由 `appendLikeTail` 直接放進合併批次的末尾。2026-12-01：沒有 multi draw indirect 時的 multi draw 備援（`drawMulti`：頂點範圍不重疊的不同網格合成一次 `glMultiDrawArrays`／`glMultiDrawElementsBaseVertex`，第三個雙胞胎程式以 `gl_VertexID` 二分搜尋紀錄，第一次使用前以 transform feedback 檢查 `gl_VertexID`；`RenderPerf.multidraw`）；光影包下連續的 RTM 方塊實體與列車之間保留 Iris 程式（`iriscarry`），`drawIris` 快速路徑的 uniform／貼圖快取，PBR 貼圖改變時完整 apply；實體迴圈中的列車區段比照方塊實體延續（`beginEntityPass`，`vehiclecarry`）；光照漸層／點光源的 draw 也走快速路徑與合併（`fastLightingEqual`，每筆紀錄 160 bytes，`texgenfast`）；空的 display list 直接返回；不 push 的自訂投影（`customProjection`）、`glDisable(GL_FOG)`、legacy 貼圖矩陣，以及物品圖示的法線修正（`begin(pose, vanillaNormal)`）。 |
| `LegacyMeshArena.java` | 515 | 顯示清單幾何的共用 GPU 儲存：高多邊形列車每節車每幀有數百個小部件網格，各用一個 VAO 時切換成本與繪製本身相當；改把它們放進共用一個 VAO 的大緩衝，以 `glDrawArrays`／`glDrawElementsBaseVertex` 繪製，只在需要時綁定。也提供合併 draw（`LegacyGL.Batch`）需要的靜態 range 資訊（模式、起點、數量、quad 索引型別）與 chunk 綁定，range 交還前先畫掉仍指向它的累積 draw；統計 range 的 draw 數與實際的 GL draw 呼叫數（合併後一次呼叫畫多個）。畫面完全相同。2026-12-01：靜態塊滿了就放大（GPU 端複製、同一個 VAO、範圍起點不變，最大 512 MiB，保留 1/16 給副本），所有網格留在同一個 VAO，避免合併在兩塊之間中斷；multi draw 備援在同一次呼叫中重複的網格用其頂點副本（`aliasFirst`，16384 個頂點以下、合計最多 200 萬個頂點，隨網格釋放）。 |
| `LegacyTranslucentPass.java` | 149 | 把 Forge 1.12 的第 1 道（半透明實體／方塊實體）放回 1.12 在幀中的位置：先排入佇列，在半透明地形與粒子之後、雲與天氣之前，依 GLOBAL→ENTITY→BLOCK_ENTITY 順序以混合開、深度寫入關繪製；GUI／物品預覽時則立即繪製。沒有它，AlphaBlend 部件（如列車的假陰影平面）會遮住之後才畫的軌道等方塊實體；每次呼叫都從乾淨的狀態開始，避免前一個渲染器的狀態外洩。 |
| `LegacyVanillaBridge.java` | 84 | 讓舊式 GL 層上的程式呼叫 1.20 原版渲染器（PoseStack＋MultiBufferSource）：以目前的舊式模型視圖與光照貼圖座標為姿勢與光照，立即繪製以維持舊式繪製順序，之後還原舊式層預期的渲染狀態。 |
| `LegacyVertexSink.java` | 21 | 效能（畫面不變）：`LegacyGL` 即時模式幾何的每個 NEW_ENTITY 頂點只呼叫一次（由 `BufferBuilderLegacyVertexMixin` 實作）。元素鏈 `vertex().color()…endVertex()` 對每個頂點的每個元素都要到 ImmutableMap 查格式元素（部分車站的鐵路標誌與電線佔了渲染執行緒一半以上）；這裡一次寫入相同的位元組，顏色仍以呼叫端給的 0–255 整數傳入（原版的批次 `vertex(...)` 收 float，int→float→int 可能改變數值）。 |
| `ListCompiler.java` | 699 | `LegacyGL` 顯示清單的錄製與編譯最佳化：刪除可證明無效的狀態設定（`compactlists`）、把相同模型視圖下連續的 QUADS／TRIANGLES 繪製合併成一個 arena 網格（`merge`，選用的 `mergebake` 可跨模型視圖操作合併），並編成操作碼陣列重播以免每個操作一個 lambda。畫面不變，只減少高多邊形模型的 CPU 與繪製呼叫。 |
| `MinecraftForgeClient.java` | 25 | Forge 1.12 `MinecraftForgeClient#getRenderPass()`：目前的實體渲染道（0 不透明、1 半透明、-1 非實體渲染），由在一次 1.20 渲染呼叫中跑兩道的舊式實體渲染器設定。 |
| `ModelListCache.java` | 109 | 效能（`RenderPerf.modelcache`，`-Drtm.perf.modelcache=false` 關閉；畫面不變）：在 display list 之外呼叫的 `PolygonModel#renderAll`（電線每段每幀以即時模式畫一次模型：`RenderElectricalWiring`／`WirePartsRenderer#renderWireStraight`，1.12 亦然）第一次錄成 display list（平滑與否各一份），之後重播。模型的 tessellator 輸出每次相同，`LegacyGL` 重播 list 時套用當下的貼圖、顏色、光照貼圖與矩陣，與即時繪製完全一樣。正在編譯 list、GL_SELECT 點選中，或有群組未打包成 `PackedGeometry` 的模型不快取；模型被回收（重新載入追加包）後刪除其 list。 |
| `Mouse.java` | 120 | LWJGL2 `org.lwjgl.input.Mouse` 子集（GLFW）：座標以影格緩衝像素計、Y 由視窗底部起算；事件存取器描述 1.12 GUI 相容層（`GuiScreen#handleMouseInput`）正在派送的輸入事件，滾輪每格 120（同 Windows 上的 LWJGL2）。 |
| `OpenGlHelper.java` | 47 | 1.12 `OpenGlHelper`（MCP 名稱）建在舊式 GL 層上供腳本使用。RTMBodyMotion（方向幕繪製前後存回光照貼圖）、NGTOBuilder／SuperRailBuilderX、NPCCarsPack 都會用到；缺了它這些存取全部失敗，每節車每幀丟出好幾個例外。 |
| `Project.java` | 83 | LWJGL2 `org.lwjgl.util.glu.Project`／`GLU` 子集，作用在舊式矩陣堆疊上，產生的矩陣與 LWJGL2 實作相同。 |
| `RawMeshCache.java` | 142 | 效能最佳化（`RenderPerf.iriscache`，2026-12-01）：光影包使用中，`NGTTessellator#draw` 的即時幾何（看板、電桿等）每次都要細分、建立 Iris 擴充頂點格式並上傳；輸入（原始頂點資料、屬性旗標、沒有法線時的目前法線）3 秒內第二次相同時把建好的網格留成靜態網格，之後同一輸入直接畫它（同一個 `LegacyGL.draw`）。只出現一次的輸入照舊即時建立，3 秒沒用到的釋放，最多 4096 筆。列車車體錄製中（`VehicleRenderCache`）也經它把即時幾何變成可重播的靜態網格（第一次就建，紀錄持有並在重播時更新使用時間）。只在渲染執行緒。 |
| `RenderHelper.java` | 47 | 1.12 `RenderHelper`：開啟 GL_LIGHTING 與 1.12 的兩盞「標準物品」光源，光源方向以呼叫當時的模型視圖固定在眼空間，`legacy_gl` 著色器使用相同的 0.4 環境光／0.6 漫射模型。 |
| `RenderPerf.java` | 224 | 繪製最佳化的開關集合：`arena`、`drawpath`、`cull`、`stream`、`uniforms`、`merge`、`compactlists`、`applyonce`、`modelcache`、`fastdraw`、`batch`、`instanced`、`multidraw`、`crossbatch`、`iriscarry`、`iristhrottle`、`iriscache`、`vehiclecarry`、`texgenfast` 都預設開啟且不改變畫面，可用 `-Drtm.perf.<name>=false` 個別關閉（`railsamples`、`railgeom` 也由這裡切換 `RailSampleMemo`／`RailGeometryCache`；`crossbatch`、`instanced` 與基準用的模式名 `railthrottle`、`railnear`（`RailScriptThrottle`）、`trainreplay`（`VehicleRenderCache`）——這三個是核准的行為變更——的值來自 rtm.cfg Render 類別，經 `RenderConfig` 設定）；`mergebake` 與 `crossgroup` 會改變少數邊緣或深度相同處的像素，預設關閉（`-Drtm.perf.<name>=true` 開啟）；開發／診斷用的 `forceInstanced`（`-Drtm.perf.forceInstanced=true` 或模式後綴 `@forceInstanced`）在有 multi draw indirect 的 GPU 上也改用 instanced 備援，供比較。`applyMode` 提供基準用的模式（`base`＝全關、`opt`＝全開、`opt-NAME`、`only-NAME`、`MODE@a@b`），`ListMergeSelfTest` 與 `HighPolyBench`／`RenderBench` 用它在執行中切換（arena、merge、compactlists 只影響切換後才編譯的 list）。 |
| `RenderProfiler.java` | 191 | 僅供量測（`-Drtm.renderprofile=true`，基準測試使用）：每幀量測 RTM 舊式渲染區段的 CPU 時間與 GPU 時間（GL timestamp 查詢）及整個世界繪製的 GPU 時間（區段結束後才畫出的合併 draw 也算進 RTM 時間）；每個方塊實體類別的時間（總計與繪製器內）、次數與最遠距離，以及最外層模型腳本呼叫（`PartsRenderer#callScript`）與其 GL 狀態快照的時間；每 2000 幀的記錄附上 range draw 數、實際 GL draw 呼叫數、合併呼叫數與 `LegacyGL.batchStatus()`（合併路徑、視窗／framebuffer 大小）；未啟用時完全不作用。 |
| `ScriptRawGl.java` | 37 | 合併 draw 用：判斷 pack 腳本（含 //include）是否呼叫 GL11 模擬以外的 OpenGL（GL12 以後、GL11C、ARB／EXT 等、`Java.type("org.lwjgl...")`）；是的話 `PartsRenderer` 在每次呼叫該腳本前先畫掉累積的 draw，執行期間不合併。讀不到腳本也視為是。 |
| `Tessellator.java` | 23 | 1.12 `Tessellator` 建在舊式 GL 層上，搭配 `BufferBuilder` 使用。 |
| `TileEntitySpecialRenderer.java` | 128 | 在 1.20 `BlockEntityRenderer` 上實作 1.12 `TileEntitySpecialRenderer`，經 `LegacyGL` 繪製，重現 1.12 傳給 TESR 的狀態：相機變換的模型視圖、方塊相對相機的座標、方塊的合成光照、白色與標準物品光照。RTM 的軌道、號誌等方塊模型都經由它繪製。 |
| `Vector3f.java` | 127 | LWJGL2 `org.lwjgl.util.vector.Vector3f`（RTM 與腳本用到的子集）；LWJGL3 已無此類別，腳本經類別別名使用這一個。 |

## ngtlib/renderer/compat/model（common）

1.12 原版 Java 方塊模型（`ModelBase` 系列）的移植，經舊式 GL 層繪製，供 RTM 類別模型與 NGTLib `MCModel` 使用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ModelBase.java` | 63 | 1.12 `ModelBase`：舊式 Java 方塊模型（RTM 類別模型、NGTLib MCModel）的基底，方塊以 `ModelRenderer` 經舊式 GL 層繪製。 |
| `ModelBox.java` | 98 | 1.12 `ModelBox`：保持相同的頂點順序、方塊 UV 配置與鏡像。 |
| `ModelChest.java` | 39 | 1.12 `ModelChest`（RTM `ModelContainer_BigChest` 使用），UV 配置為 1.12 的 64×64 箱子材質。 |
| `ModelMinecart.java` | 50 | 1.12 `ModelMinecart`（RTM `ModelTrain_Minecart` 使用）。 |
| `ModelRenderer.java` | 233 | 1.12 `ModelRenderer` 建在 `LegacyGL` 上：方塊在第一次渲染時的縮放下編譯一次（之後的縮放忽略，同 1.12），以 1.12 的變換順序繪製（偏移、旋轉點×縮放、再依 Z→Y→X 旋轉）。1.12 的顯示清單改為一個 GPU 緩衝的 `StaticMesh`，在呼叫端正在編譯的顯示清單中會被錄入。 |
| `PositionTextureVertex.java` | 33 | 1.12 `PositionTextureVertex`：帶 UV 的模型頂點。 |
| `TexturedQuad.java` | 86 | 1.12 `TexturedQuad`：`ModelBox` 的一個面，以 GL_QUADS 畫出位置、UV 與面法線（不含顏色與光照貼圖，因此套用目前的 glColor 與光照貼圖座標）。 |
| `TextureOffset.java` | 16 | 1.12 `TextureOffset`：模型部件的材質偏移座標。 |

## ngtlib/renderer/media（common）

媒體螢幕（網路圖片、GIF）的材質工具與安全限制。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LegacyTextureUtil.java` | 67 | 媒體類別使用的三個 1.12 `TextureUtil` 呼叫，GL 結果相同（材質名稱、只配置 mip 0 的 RGBA、GL_NEAREST／GL_REPEAT、ARGB 像素）。 |
| `MediaLimits.java` | 125 | 媒體螢幕（Picture、AnimatedPicture／EBB 的 http GIF）從 URL 載入圖片時的位元組與像素尺寸上限及解碼檢查：過大或非圖片的回應直接拒絕，不會耗盡記憶體或讓客戶端當機（1.12 會 NPE）。上限在 `config/rtm.cfg` 的「Media」設定，其餘載入行為不變。 |

## ngtlib/renderer/model（common）

追加包模型幾何的記憶體與載入時間最佳化，對外行為與原本相同。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `GeometryInterner.java` | 115 | 內容相同的模型幾何陣列只存一份：不同追加包附帶的同一個模型檔、共用轉向架檔的各車種變體可共用陣列物件，但每個模型仍有自己的物件，腳本修改模型只影響該模型。以逐元素比對確認相等、採弱參照；`-Drtm.mem.dedupe=false` 關閉。 |
| `GeometryRelease.java` | 240 | 模型幾何上傳到 GPU 後，由背景執行緒把一段時間（預設 60 秒）沒被讀取的 `PackedGeometry` 陣列寫入暫存檔 `rtm-cache/geometry-<pid>.bin` 並從堆積釋放；需要時讀回並以 CRC32 驗證，值完全相同。`-Drtm.mem.releaseUploaded=false` 關閉、`-Drtm.mem.releaseDelay` 調整延遲；無法寫檔時陣列就留在堆積。 |
| `PackedGeometry.java` | 572 | 把載入的 MQO 模型幾何改存成陣列，而不是每面約 300 位元組的物件（測試包組 8.3M 面約佔 3 GB）。渲染直接讀陣列並發出相同呼叫；腳本、碰撞部件、軌道渲染等需要物件時才「展開」成與原本完全相同的 Face 物件。打包時頂點與 UV 的編號改用 `Reference2IntOpenHashMap`（不裝箱，編號不變）。是大量追加包能在合理堆積內載入的關鍵。 |
| `ParseText.java` | 102 | 多邊形模型解析器逐行正規表示式的無 regex 等效實作（MQO 解析約一半 CPU 花在 `java.util.regex`），對任何輸入都回傳與原 regex 相同的結果，縮短模型載入時間。 |

## ngtlib/renderer（common）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `PackGLTracker.java` | 66 | 追蹤模型組幾何（Parts、NGTO／NGTZ 模型）編譯出的顯示清單屬於哪一次模型包載入；重新載入取代舊世代後刪除其清單，多次重載才不會累積舊幾何的 GPU 緩衝。腳本自建的清單不追蹤（同 1.12 不釋放）。 |

## ngtlib/sound（common）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LegacyAttenuation.java` | 120 | 重現 1.12 對多聲道（立體聲）RTM 聲音的距離衰減：1.12 以軟體計算 `clamp(1 - 距離 / (16 * max(volume, 1)), 0, 1)` 寫入 AL_GAIN，對立體聲也有效；1.20 交給 OpenAL，而 OpenAL Soft 只衰減單聲道，導致車站音樂、月台門、廣播與許多列車聲在任何距離都一樣大聲。此類別對立體聲 RTM 聲音套用 1.12 的軟體增益（不平移），單聲道仍交給 OpenAL（曲線相同）。 |

## ngtlib/world（common）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FakeWorldClientLevel.java` | 349 | 縮小方塊等 `NGTWorld` 內方塊實體的客戶端 `Level` 視圖（使用者決定 2026-12-01）：1.12 它們的 `getWorld()` 是假世界本身，移植版原本是真實客戶端世界，鐵軌亮度、號誌底座、電線桿連接都查到世界原點附近（縮小方塊內的鐵軌全黑）。`ClientLevel` 子類別，以 `Unsafe#allocateInstance` 建立（同 `MiniatureServerLevel`）：方塊、方塊實體、光照（1.12 NGTWorld 的規則）與 `isLoaded` 來自假世界，時間、維度、登錄表、光照引擎來自真實世界，聲音、粒子、事件、實體為空；只供繪製器讀取。`NGTWorld#getTileEntityLevel` 在客戶端回傳它。 |
| `FakeWorldLevel.java` | 17 | 代表一個 `NGTWorld` 的 `Level` 介面（1.12 的 NGTWorld 本身就是 World）：`FakeWorldClientLevel` 實作它；鐵軌亮度的「位置已載入」判斷遇到它時用 1.12 的 `isBlockLoaded`（結構內）。 |
| `SavedDataFactory.java` | 25 | 在 1.20.1 補出 1.20.2+ 的 `SavedData.Factory`，讓以該 API 撰寫的 RTM saved data 能用在 1.20.1 的 `DimensionDataStorage`（它分開接收讀取器與建構子）。`type` 參數未使用。 |

## platform/client（common）

Architectury API 沒有提供（或時機不同）的客戶端載入器掛點與服務：common 程式碼在此註冊監聽者，由 Fabric／Forge 子專案在與 Fabric API 相同的時機觸發；類別與成員名稱比照 Fabric API。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ClientChunkEvents.java` | 27 | 客戶端世界的區塊載入／卸載事件（對應 Fabric `ClientChunkEvents`）。 |
| `ClientEntityEvents.java` | 21 | 實體載入客戶端世界的事件（對應 Fabric `ClientEntityEvents.ENTITY_LOAD`）。 |
| `ClientPlayConnectionEvents.java` | 28 | 客戶端遊戲連線就緒／關閉的事件（對應 Fabric `ClientPlayConnectionEvents`）。 |
| `ClientReceiveMessageEvents.java` | 20 | 客戶端收到遊戲（系統）訊息的事件（對應 Fabric `ClientReceiveMessageEvents.GAME`）。 |
| `RtmClientPlatform.java` | 90 | 客戶端載入器服務的 `@ExpectPlatform` 入口：物品與防具自訂渲染器、流體精靈、核心著色器註冊、按鍵綁定查詢、畫面按鈕與 afterRender 監聽等 Minecraft 與 Architectury 都沒提供的功能，由各載入器的 `RtmClientPlatformImpl` 實作。 |
| `ScreenEvents.java` | 38 | 畫面掛點：畫面初始化後（AFTER_INIT）與個別畫面繪製後（afterRender），對應 Fabric `ScreenEvents`。 |
| `Screens.java` | 20 | 對應 Fabric `Screens`：`getButtons` 取得畫面的元件清單，對清單增刪即直接加入／移除畫面上的元件。 |
| `WorldRenderContext.java` | 36 | 世界渲染道的狀態（相機、矩陣等）介面，名稱比照 Fabric `WorldRenderContext`。 |
| `WorldRenderEvents.java` | 33 | `LevelRenderer#renderLevel` 中的掛點（比照 Fabric 同名的 `WorldRenderEvents`，如 AFTER_ENTITIES、AFTER_TRANSLUCENT），RTM 的半透明第 1 道、道碴重建等在這些點執行；Forge 由 `LevelRendererEventsMixin` 在相同位置觸發。 |

## platform/event（common）

Architectury API 沒有提供（或時機不同）的伺服器／共通端載入器事件，名稱與時機比照 Fabric API。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `DataPackReloadEvents.java` | 18 | 伺服器資料包重新載入完成的事件（對應 Fabric `ServerLifecycleEvents.END_DATA_PACK_RELOAD`）。 |
| `PlayerBlockBreakEvents.java` | 34 | 玩家在伺服器破壞方塊之前的事件（對應 Fabric `PlayerBlockBreakEvents.BEFORE`）；任一監聽者回傳 false 就取消破壞，其餘監聽者不再呼叫。 |
| `ServerChunkEvents.java` | 24 | 伺服器世界的區塊載入／卸載事件（對應 Fabric `ServerChunkEvents`）。 |
| `ServerEntityEvents.java` | 24 | 實體載入／卸載伺服器世界的事件（對應 Fabric `ServerEntityEvents`）。 |
| `ServerPlayConnectionEvents.java` | 22 | 玩家遊戲連線就緒的事件（Fabric `ServerPlayConnectionEvents.JOIN` 的時機；Architectury 的 `PLAYER_JOIN` 要到 `PlayerList#placeNewPlayer` 結尾才觸發，太晚）。 |
| `UseBlockCallback.java` | 36 | 玩家右鍵方塊、在物品／方塊使用之前於兩端觸發（對應 Fabric `UseBlockCallback`），第一個非 PASS 的結果即為互動結果。Architectury 的 `RIGHT_CLICK_BLOCK` 沒有命中向量，而 NGTLib 的保護檢查需要它。 |

## platform（common）

Architectury `@ExpectPlatform` 的共通入口：事件基底、載入器服務與註冊。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `PlatformEvent.java` | 29 | 上述載入器事件的共用基底：common 程式碼註冊監聽者，各載入器子專案從自己的掛點、在 1.20.4 Fabric 版的相同時機觸發；觸發中新增的監聽者從下一次起才參與（同 Fabric 的陣列式事件）。 |
| `RtmPlatform.java` | 106 | 伺服器／共通端載入器服務的 `@ExpectPlatform` 入口：假玩家與假連線、實體類型建立、註冊、追蹤某實體的玩家、動態尋路節點類型、載入器的實體附加資料、模組來源路徑等，由各載入器的 `RtmPlatformImpl` 實作。 |
| `RtmRegistry.java` | 41 | 所有 RTM 註冊項目的入口：依呼叫順序立即註冊（同 1.12 `GameRegistry`），Fabric 與 Forge 都一樣，因為 RTM 初始化時馬上就要用這些項目（配方的物品堆疊、`Block#asItem`）。物件由呼叫端建立並放在追加包腳本會讀的 public static 欄位；`registerBlockItem` 另處理方塊物品對照。 |

## rail（common）

軌道渲染與方塊實體刻的移植調整。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RailBallastInvalidator.java` | 71 | 使用者選定 KaizPatchX 行為：KaizPatchX 把道碴畫在區塊網格中，會隨區段重建；移植版的道碴畫在軌道核心的顯示清單，所以每當原版標記區段需重建（鄰接方塊放置／破壞、光照變化），就把該區段內軌道基座的道碴標記為重建。每幀收集，於下一次世界渲染開始時一次處理。 |
| `RailBaseTicking.java` | 104 | 效能最佳化（行為相同）：軌道基座方塊實體不再掛原版 ticker。其 1.12 `update()` 在伺服器什麼都不做、在客戶端只在找到軌道核心時做一次設定；尚未設定的基座放進小清單，在原版方塊實體刻的時機處理完就移出。軌道密集區有數萬個基座，可省下大量客戶端與整合伺服器的刻時間；`-Drtm.perf.railTicker=false` 恢復原版 ticker。 |
| `RailSampleMemo.java` | 171 | 效能最佳化（行為相同）：render thread 上 `RailMapBasic`／`RailMapSwitch` 的 `getRailPos／Height／Yaw／Pitch／Roll(split, index)` 依 split 記住第一次算出的值（`getRailPos` 仍每次回傳新陣列）；每次使用前比對線段與 RailPosition 的輸入，變了就清掉；每個 RailMap 最多 4 種 split、全部合計最多約 26 萬個取樣，閒置的定期釋放。`-Drtm.perf.railsamples=false` 關閉。 |

## render（common）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `AnimSmoothing.java` | 52 | 車輛動畫的平滑（使用者決定 2026-12-01）：車門、集電弓、車輪、座椅旋轉、方向幕的動畫值每個 tick 才前進一步，原本每秒只有 20 格；繪製一幀的期間（`GameRendererTexturePumpMixin` 設定 partial tick，含光影包的陰影 pass），render thread 上經 `EntityVehicleBase` 的 getter 讀到前後兩個 tick 之間的內插值（車輪角走較短的方向），其他執行緒與 tick 中照舊是整數，端點仍是精確整數。rtm.cfg `Render/smoothVehicleAnimation`（預設開），`-Drtm.perf.animsmooth=false` 關閉。 |
| `PartsCapture.java` | 57 | 給追加模組的擴充點：設定接收器時，`Parts#render` 不繪製，而是回報每個要畫的部件與當時的模型視圖矩陣，讓追加模組得知模型部件在給定實體數值下的位置（例如哪些部件隨集電弓值移動）。未設定時完全沒有影響。 |
| `RailGeometryCache.java` | 139 | 效能最佳化（行為相同）：軌道核心的靜態幾何（`RailPartsRendererBase#createRailGeometry`）在輸入不變時沿用；鍵為核心座標、railPositions[0]、minimumSplit／endOffset 與各 RailMap 及其線段、RailPosition 的值；光照未就緒而每幀要求重繪的軌道不再每幀重算。`-Drtm.perf.railgeom=false` 關閉。 |
| `RailScriptThrottle.java` | 362 | 效能最佳化（使用者核准的行為變更「C」，2026-11-30；1.12 每幀執行）：離鏡頭超過 `distantRailScriptNear`（預設 64 格，量到軌道核心的渲染包圍盒）的軌道核心，`renderRailDynamic` 腳本（分岐器的可動部分）不再每幀執行，而是重畫 `LegacyDrawRecorder` 錄下的內容。遠處在下列情況重新執行並重錄：沒有紀錄或無法重播、分岐器狀態改變／轉換中（各 Point 的 `getMovement`）、紀錄超過 `distantRailScriptMaxStaleMs`（預設 1000 ms）；其餘依「最久沒執行」輪流，每幀在 `distantRailScriptBudgetMs`（預設 1.5 ms，以 nanoTime 量上次的執行時間）內，至少一個。pass 1、含原生 GL 的腳本不作用（光影包使用中原本也不作用，2026-12-01 起由 `RenderPerf.iristhrottle` 開啟）；連續 3 次錄不起來的核心 10 秒內照舊每幀執行。視錐外的核心照舊不畫也不執行。2026-12-01：`distantRailScriptNear` 以內的核心在 `nearRailScriptReplay`（預設開，`-Drtm.perf.railnear`）時，比照靜止列車在分岐器靜止且每條軌道連續 2 次畫出相同內容後重播，至少每 `nearRecheckMs`（1000 ms，`-Drtm.perf.railthrottle.nearrecheck`）重新執行一次，分岐器轉換時立即執行；一直變化或寫 DataMap 的腳本 5 秒內照舊每幀執行（核准的行為變更）。 |
| `RenderConfig.java` | 45 | 把 rtm.cfg 的 Render 類別（`crossBlockEntityBatching`、`instancedBatchFallback`、`vehicleRenderReplay`、`smoothVehicleAnimation`、`distantRailScript*`、`nearRailScriptReplay`）套用到客戶端的繪製開關（`RenderPerf.crossbatch`、`RenderPerf.instanced`、`VehicleRenderCache`、`AnimSmoothing`、`RailScriptThrottle`）；每次設定同步（啟動、設定畫面 Done）時執行。啟動時給的 `-Drtm.perf.crossbatch`／`instanced`／`trainreplay`／`animsmooth`／`railthrottle`／`railthrottle.near`／`.budget`／`.stale`／`railnear` 優先（排查用）。 |
| `VehicleRenderCache.java` | 232 | 效能最佳化（使用者決定 2026-12-01，大量列車的 A1＋A3；核准的行為差異）：車輛車體（`RenderVehicleBase#renderBody` 的一次 `renderWithTexture`，一個 RenderPass 的全部材質）在畫出相同內容時改為重播 `LegacyDrawRecorder` 的紀錄，不執行追加包腳本。A3：光影包的陰影 pass 與主畫面在同一幀共用一次執行；A1：連續 2 次輸出相同（`LegacyDrawRecorder#sameOutput`）、簽章不變（模型組、`DataMap` 版本、車門／集電弓／座椅／方向幕／車輪、速度、燈、乘客、顏色）且靜止的車體，在重新檢查間隔內重播；間隔從 1 秒起，每次重新檢查仍相同就加倍，最多 8 秒（`-Drtm.perf.trainreplay.recheck`／`.maxrecheck`）。執行中改變 DataMap 值的呼叫不重播；一直變化的車體 5 秒、錄不起來的 10 秒不錄製；行駛中且沒有光影包時不錄製。rtm.cfg `Render/vehicleRenderReplay`（預設開），`-Drtm.perf.trainreplay=false` 關閉。只在渲染執行緒。 |

## train（common）

行駛中列車的伺服器端點擊判定（車輛位置軌跡與回推的距離檢查）。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `VehicleInteractReach.java` | 109 | 伺服器端對 RTM 車輛點擊的距離檢查（使用者決定 2026-11-30）：用戶端描繪 RTM 車輛比伺服器晚 `getRenderDelayTicks()`（快照內插，列車為 6）加上網路延遲，站在軌道旁的玩家點的是伺服器上數 tick 前的列車，原版距離檢查（眼睛到實體箱 6 格；Forge 為 `canReach(entity, 3)`）在約 60–90 km/h 以上就丟掉點擊（1.12 相同）。只對 RTM 車輛、附著的轉向架與座位／地板／貨物：把實體箱沿該車在伺服器上最近 `min(renderDelay + 2 + ceil(延遲 / 50 ms), 16)` tick 實際走過的路徑（`VehicleTrail`，tick 之間每 0.5 格取樣）往回移，在同樣距離內也接受；最多回推 64 格，一 tick 跳超過 16 格（傳送）就停止。乘坐或站在 RTM 車輛上的玩家與其他實體維持原版檢查；車輛沒動時位移為 0。 |
| `VehicleTrail.java` | 42 | 伺服器端：RTM 車輛最近 24 個 tick 結束時的位置（由新到舊的環狀緩衝，`EntityVehicleBase#onVehicleUpdate` 每 tick 記錄一次），供 `VehicleInteractReach` 沿實際路徑回推。 |

## train/standing（common）

可站立地板（2026-11-28 重做，取代 AppleExtended 的 `TrainPlatformHandler`）：站在車上的實體以車廂模型座標記錄，跟著車廂的坡度與超高移動，只和車廂自己的形狀碰撞。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `CarPose.java` | 129 | 車體的位置與旋轉，與 `RenderVehicleBase` 描繪車體時相同（平移＋Y(yaw)、X(-pitch)、Z(roll)）；模型 y = 0 是地板。提供車廂座標與世界座標互換，以及把原版的移動量換成車內移動量（水平只依 yaw，上下沿車廂）。 |
| `CarShape.java` | 211 | 每種車廂模型的可站立範圍：地板（模型外形的長寬；專用伺服器沒有模型時用 `trainDistance`）與 `collisionParts` 面轉成的方塊（同 `ColFace#toBox`），依 z 分格加速查詢，尊重腳本設定的 `exclusionParts`；連結的車之間地板延伸到隔壁車。 |
| `Standing.java` | 54 | 一個站在車上的實體：所在的車與車廂座標，存在實體本身的欄位（mixin），沒站在車上的實體每次只多讀一個欄位。 |
| `StandingPhysics.java` | 327 | 站立的物理：在車廂座標裡套用原版的移動（含上台階、蹲下不走出邊緣）、只和車廂形狀碰撞；腳在地板範圍內且在一階之內就上車；走出範圍時換到連結的車，否則帶著車廂在該點的速度離開。車上的實體不和世界方塊碰撞，所以走下車的位置可能在方塊裡（比地板略高的月台、牆）：能以台階高度踏上去就踏上去，否則不離開、退回這一 tick 的移動（當作牆；1.12 AppleExtended 以世界碰撞移動站著的玩家，也不會卡進方塊）；從地板掉下去時照常離開。 |
| `StandingServer.java` | 196 | 伺服器端：每個維度每 tick 結束時，讓地板上的生物／掉落物上車（每節車一次區域查詢）、把站著的實體放到車廂位置、只把有變動的位置送給附近玩家（每秒一次完整更新）；檢查玩家回報的車內位置。 |
| `StandingTracker.java` | 102 | 兩端各自站在車上的實體清單，以及伺服器要通知用戶端「已離開」的實體。 |

## train/standing/client（common）

可站立地板的用戶端部分。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `StandingCamera.java` | 92 | 站在車上的玩家視角：看的方向記在車廂座標裡，滑鼠在車內轉；車廂的 yaw、坡度、超高一起轉動視角。玩家的 yaw／pitch 設成實際看的方向，繞視線剩下的旋轉當作畫面傾斜（`enableCantCamera` 關閉時只跟 yaw）。 |
| `StandingClient.java` | 190 | 用戶端每 tick 結束時：自己的玩家上車、放到車廂位置、被傳送時下車，車內位置有變動才回報伺服器（至少每秒一次）；其他站在車上的實體依伺服器送來的車內位置放到本機的車廂上。 |

## util（common）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `EntityPerfIndex.java` | 244 | 讓每個實體都會跑的 RTM 掛鉤略過不可能有效果的工作（行為相同）：玩家移動時的 `collisionParts` 檢查只在世界中有可能命中的 `IResourceSelector` 實體時才掃描；每刻的輸送帶檢查在世界、區段或格子沒有鷹架方塊時直接略過。兩者都曾逐次與原程式比對驗證；`-Drtm.perftime` 計時。 |

## fixrtm/io（common，Kotlin）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `BuiltinModelPack.kt` | 105 | RTM／NGTLib／MCTE 自帶的資源：1.12 放在模組 jar 的 `assets/` 下、當作一般追加包讀取；1.20 會拒絕其中大小寫混合的路徑，因此改放 jar 的 `rtm_builtin/`，經與追加包相同的橋接提供給 Minecraft。 |

## fixrtm/rtm/modelpack/init（common，Kotlin）

模型包載入時的資源控制。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `LoadThrottle.kt` | 273 | `LoadThreads` 等：讓模型包載入不會佔滿整台電腦。載入執行緒以低於正常的優先權執行，堆積快滿時節流建構工作（避免 GC 抖動讓所有核心滿載）；載入的內容不變，只是同時建構的數量變少。 |
| `PackLoadMemory.kt` | 85 | 啟動時的記憶體檢查：模型包載入開始時，依找到的追加包估算需要的堆積，最大堆積不足時記錄警告，客戶端並在加入世界後於聊天欄提示。不會阻止載入，堆積吃緊時改由節流處理。 |

## fixrtm/scripting（common，Kotlin）

fixRTM 腳本執行工具 `FIXScriptUtil`，拆成兩個檔案組成同一個多檔外觀類別。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FIXScriptUtilBase.kt` | 16 | `FIXScriptUtil` 中沒有依賴的部分：腳本檔名屬性常數 `SCRIPT_NAME_PROPERTY`，以及用來觸發類別初始化的空函式 `loadFIXScriptUtil`。 |
| `FIXScriptUtilLoad.kt` | 77 | `FIXScriptUtil` 的另一半：依 `MainConfig.scriptingMode` 延遲選定腳本執行環境（Sai 快取、Nashorn 或 RTM 原生），以及 `getScriptAndDoScript`：讀取追加包腳本與其相依腳本，命中快取就重用引擎，否則編譯、執行並快取。延遲初始化讓沒選用的 Sai 環境與快取不會被建立。 |

## fixrtm/utils（common，Kotlin）

Forge 1.12 工具類別的替身，供 fixRTM 的當機報告使用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ICrashCallable.kt` | 17 | Forge 1.12 `ICrashCallable` 的替身：fixRTM 的 `crashCallable` 由 `CrashReportMixin` 以「標籤: call()」的形式加入當機報告的 System Details。 |
| `TextTable.kt` | 93 | Forge 1.12 `TextTable`（LGPL 2.1）中 fixRTM 當機報告用到的子集，產生相同的文字表格。 |

## client（fabric）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RTMModMenu.java` | 17 | KaizPatchX 行為（使用者決定）：KaizPatchX 把設定畫面接在 Forge 模組列表的「Config」按鈕；Fabric 上改接 Mod Menu 的設定按鈕（`modmenu` 進入點，只有安裝 Mod Menu 時才載入）。 |

## fabric/devtest/mixin（fabric）

開發用自動測試鏈（`-Drtm.chain`）在同一個 JVM 內連續啟動多次伺服器所需的 mixin，正式遊戲中絕不套用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `DedicatedServerChainMixin.java` | 18 | 目標 `DedicatedServer#stopServer`：測試鏈中停止專用伺服器時不關閉共用執行緒池（`Util.shutdownExecutors`），下一次啟動還要用；JVM 在最後一步結束。 |
| `DevChainMixinPlugin.java` | 45 | `rtm.devtest.mixins.json` 的 mixin 外掛：只在帶 `-Drtm.chain` 的開發執行中套用這組 mixin。 |
| `ServerMainChainMixin.java` | 52 | 目標 `Main#main`：Fabric Loader 把模組初始化放在 `Main#main` 中，測試鏈之後再次呼叫時不重複初始化模組，並先忘掉已停止的伺服器，讓 `Hooks.setGameInstance` 接受新的伺服器。 |

## fabric/mixin/client（fabric）

Fabric 版專用的客戶端 mixin（Forge 版另有對應實作）。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `GunHudMixin.java` | 32 | 目標 `Gui#render`：重現 1.12 `RenderGameOverlayEvent.Pre(HELMET)`，在原版繪製相機覆蓋層的位置（暈影之後）畫出瞄準鏡／夜視覆蓋層；處於 RTM 視角模式時取消南瓜頭覆蓋。 |
| `MultiPlayerGameModeMixin.java` | 33 | 目標 `MultiPlayerGameMode#destroyBlock` 中的 `setBlock`：客戶端預測破壞時，NGT／RTM 方塊改呼叫 Forge 1.12 的 `removedByPlayer`（willHarvest＝false，同 Forge 在客戶端的值）。 |

## fabric/mixin（fabric）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ServerGamePacketListenerInteractMixin.java` | 37 | 目標 `ServerGamePacketListenerImpl#handleInteract` 中的 `AABB#distanceToSqr`：原版的實體點擊距離檢查（< `MAX_INTERACTION_DISTANCE`）不通過時，再交給 `VehicleInteractReach#withinLagged`，通過就回傳距離 0；`handleInteract` 的其他檢查（世界邊界、目標實體、互動本身）不變。Forge 47 換成 `canReach`，另有自己的 mixin。 |
| `ServerPlayerGameModeMixin.java` | 37 | 目標 `ServerPlayerGameMode#destroyBlock` 中的 `removeBlock`：NGT／RTM 方塊改呼叫 Forge 1.12 的 `removedByPlayer`（`IRemovedByPlayer`），willHarvest＝能否採集（創造模式為 false），讓 RTM 方塊自訂被玩家破壞時的處理。 |

## fabric（fabric）

Fabric 版的模組進入點。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RTMFabric.java` | 23 | Fabric「main」進入點：裝好 Fabric 平台掛點後，依 1.20.4 版 fabric.mod.json 的順序執行共通初始化（RTMCore、RTMConfig、MCTE、AppleExtended AppleLib）。 |
| `RTMFabricClient.java` | 19 | Fabric「client」進入點：裝好 Fabric 客戶端平台掛點後，依序執行客戶端初始化（RTMClient、RenderBench／LoadBench／HighPolyBench／SoundProbe 開發工具、AppleExtended ClientProxy）。 |

## platform/client/fabric（fabric）

`platform/client` 的 Fabric 實作。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FabricClientPlatformEvents.java` | 153 | 從 Fabric API 事件觸發 common 的客戶端平台掛點（與 1.20.4 版直接註冊的事件、時機相同，RTM 監聽者依註冊順序執行）。 |
| `RtmClientPlatformImpl.java` | 76 | `RtmClientPlatform` 的 Fabric 實作，直接呼叫對應的 Fabric API。 |

## platform/fabric（fabric）

`platform` 的 Fabric 實作。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FabricPlatformEvents.java` | 59 | 從 Fabric API 事件觸發 common 的伺服器／共通平台掛點（事件與時機同 1.20.4 版，RTM 監聽者依註冊順序執行）。 |
| `RtmPlatformImpl.java` | 83 | `RtmPlatform` 的 Fabric 實作，直接呼叫對應的 Fabric API。 |

## forge（forge）

Forge 版的模組進入點與 Forge 專用的膠合程式。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ClientAccess.java` | 15 | Forge 共通膠合程式需要的僅客戶端查詢（目前只有取得 `Minecraft` 實例），只在客戶端載入，伺服器才不會碰到客戶端類別。 |
| `ForgeFluids.java` | 123 | Forge 要求每種流體都有 `FluidType`（Fabric 沒有）：替每個 RTM `LegacyLiquidFluid` 註冊一個 `rtm:<name>`。1.12 熔岩材質的液體（pig_iron_l、steel_l、slag）具備熔岩的推動、物品移動與 `isInLava` 傷害；其他（furnace_fire、exhaust_gas）不推動、不能游泳或溺水，與 Fabric 上實體看到的效果一致。客戶端設定靜止／流動精靈、不染色。 |
| `MCTEForge.java` | 13 | Forge 模組「mcte」：只是讓 `mcte` 成為已載入的模組 ID，供依賴它的追加模組使用（Fabric 以 `provides` 達成）；MCTE 本身由 `RTMForge` 在 RTMConfig 之後初始化。 |
| `RTMForge.java` | 170 | Forge 模組「rtm」：依 Fabric「main」進入點的順序執行共通初始化（RTMCore、RTMConfig、MCTE、AppleExtended AppleLib），客戶端再交給 `RTMForgeClient`。初始化期間暫時解凍原版／Forge 註冊表，讓 RTM 能如 1.12 般依序立即註冊（凍結判定同時看原版的 `frozen` 與 Forge `NamespacedWrapper` 自己的旗標：開發執行中後者在模組建構時已凍結），並註冊 `ForgeFluids`。 |
| `RTMForgeClient.java` | 59 | `RTMForge` 的客戶端部分：裝好 Forge 客戶端平台掛點後，依 Fabric「client」進入點的順序執行客戶端初始化（RTMClient、各基準測試工具、AppleExtended ClientProxy），並把 KaizPatchX 的設定畫面接到 Forge 模組列表的「Config」按鈕。 |

## forge/compat（forge）

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `RTMReiPluginForge.java` | 8 | REI 在 Forge 上以註解尋找客戶端外掛（Fabric 用 `rei_client` 進入點），此類別讓 REI 載入 RTM 的配方顯示外掛 `RTMReiPlugin`。 |

## forge/devtest/mixin（forge）

開發用自動測試鏈（`-Drtm.chain`）的 Forge 版 mixin，正式遊戲中絕不套用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `DedicatedServerChainMixin.java` | 18 | 目標 `DedicatedServer#stopServer`：測試鏈中停止專用伺服器時不關閉共用執行緒池（`Util.shutdownExecutors`），下一次啟動還要用；JVM 在最後一步結束。 |
| `DevChainMixinPlugin.java` | 45 | `rtm.forge.devtest.mixins.json` 的 mixin 外掛：只在帶 `-Drtm.chain` 的開發執行中套用這組 mixin。 |
| `ServerMainChainMixin.java` | 27 | 目標 `Main#main`：Forge 在 `Main#main` 中載入模組（`ServerModLoader.load`），測試鏈之後再次呼叫時不重複載入模組。 |

## forge/mixin（forge）

在 Forge 上補出 Fabric API 提供、而 Forge 沒有（或時機不同）的掛點，讓 RTM 在兩個載入器上於相同位置執行；另含 Forge 流體與方塊破壞的相容處理。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `BlockEntityWithoutLevelRendererMixin.java` | 31 | 目標 `BlockEntityWithoutLevelRenderer#renderByItem`：Forge 版的 `RtmClientPlatform#registerItemRenderer`（比照 Fabric API 的 `BuiltinModelItemRendererMixin`），把 `builtin/entity` 物品模型交給已註冊的 RTM 物品渲染器繪製。 |
| `ClientEntityCallbacksMixin.java` | 20 | 目標 `ClientLevel$EntityCallbacks#onTrackingStart` 結尾：在 Fabric API 的同一位置觸發 `ClientEntityEvents.ENTITY_LOAD`。 |
| `EntityLavaMixin.java` | 31 | 目標 `Entity#isInLava` 回傳值：Forge 的 `isInLava` 只認 `ForgeMod.LAVA_TYPE`，Fabric（原版）則看 `minecraft:lava` 標籤；讓 `ForgeFluids` 中類熔岩的 RTM 液體也算熔岩，保持兩邊一樣的傷害與移動效果。 |
| `ForgeMixinPlugin.java` | 47 | `rtm.forge.mixins.json` 的 mixin 外掛：在套用任何 mixin 前啟動以 jar-in-jar 內建的 MixinExtras（所有 RTM mixin 設定都用到 `@WrapOperation`、`@Local` 等）；Fabric Loader 會自行啟動，Forge 不會。 |
| `HumanoidArmorLayerMixin.java` | 39 | 目標 `HumanoidArmorLayer#renderArmorPiece`：Forge 版的 `RtmClientPlatform#registerArmorRenderer`（比照 Fabric API 的 `ArmorFeatureRendererMixin`），已註冊渲染器的物品改由該渲染器繪製，取代原版防具。 |
| `LegacyLiquidFluidMixin.java` | 30 | 目標 `LegacyLiquidFluid` 建構子：替 RTM 舊式液體綁上 `ForgeFluids` 的 `FluidType`；Forge 遇到沒有 FluidType 的模組流體會拋出例外。 |
| `LevelRendererEventsMixin.java` | 102 | 目標 `LevelRenderer#renderLevel`／`setupRender`：在 Fabric API `WorldRendererMixin` 的相同位置觸發 `WorldRenderEvents`（START、AFTER_SETUP、AFTER_ENTITIES、AFTER_TRANSLUCENT、LAST、END），RTM 的渲染道才會在兩個載入器上同一時機執行；Forge 自己的 `RenderLevelStageEvent` 位置不同。 |
| `MinecraftServerReloadMixin.java` | 34 | 目標 `MinecraftServer#reloadResources`：比照 Fabric API，在重新載入完成時於伺服器執行緒觸發 `DataPackReloadEvents.END`，並附上新的資源管理器與是否成功（Forge 沒有帶這個旗標的重新載入結束事件）。 |
| `MultiPlayerGameModeMixin.java` | 36 | 目標 `MultiPlayerGameMode#destroyBlock`：與 Fabric 版相同，客戶端預測破壞時 NGT／RTM 方塊改呼叫 `removedByPlayer(..., false)`，取代 Forge 的 `BlockState#onDestroyedByPlayer`。 |
| `ScreenInvoker.java` | 16 | 目標 `Screen#removeWidget`：供 Forge 版 `RtmClientPlatformImpl` 實作 `Screens#getButtons` 的元件移除；`addRenderableWidget` 因註解處理器無法對應泛型方法，另在 `RtmClientPlatformImpl` 處理。 |
| `ServerEntityCallbacksMixin.java` | 31 | 目標 `ServerLevel$EntityCallbacks`：在 Fabric API 的相同位置觸發 `ServerEntityEvents`（`onTrackingStart` 結尾為 ENTITY_LOAD、`onTrackingEnd` 開頭為 ENTITY_UNLOAD）；Forge 的 `EntityJoinLevelEvent` 太早，實體還不在世界中。 |
| `ServerGamePacketListenerInteractMixin.java` | 49 | Fabric 同名 mixin 的 Forge 版：目標 `handleInteract` 中的 `ServerPlayer#canReach(entity, 3.0)`（Forge 47.3）與 `canReachRaw(entity, 3.0)`（47.4），各一個處理器、都是 `require = 0`，只有執行中的 Forge 有的那一個生效（0.3.0／0.3.1 必須找到 canReach，在 47.4 上無法啟動）；不通過時以相同的箱子（實體箱加 pick 半徑）與距離交給 `VehicleInteractReach#withinLagged`。 |
| `ServerPlayerGameModeMixin.java` | 39 | 目標 `ServerPlayerGameMode#removeBlock` 中的 `onDestroyedByPlayer`：NGT／RTM 方塊改呼叫自己的 `removedByPlayer`，willHarvest＝非創造且工具正確（與 Fabric 版相同），其他方塊照 Forge 原本的呼叫。 |
| `WalkNodeEvaluatorMixin.java` | 43 | 目標 `WalkNodeEvaluator#getBlockPathTypeRaw`／`checkNeighbourBlocks`：Forge 版的 `RtmPlatform#registerDynamicPathNodeType`（比照 Fabric API 的 `LandPathNodeMakerMixin`，優先度 999），讀到方塊狀態後若該方塊的提供者回傳非 null 的尋路類型就採用，讓生物尋路正確看待 RTM 方塊。 |

## platform/client/forge（forge）

`platform/client` 的 Forge 實作。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ForgeClientPlatformEvents.java` | 122 | 從最接近的 Forge 事件觸發 common 的客戶端平台掛點：區塊載入／卸載（`ChunkEvent`）、連線（`ClientPlayerNetworkEvent.LoggingIn/LoggingOut`）、系統訊息（`ClientChatReceivedEvent.System`）、畫面初始化與繪製後（`ScreenEvent`）、核心著色器（`RegisterShadersEvent`）。`WorldRenderEvents` 與 `ClientEntityEvents` 則由 mixin 在 Fabric 的位置觸發。 |
| `ForgeWorldRenderContext.java` | 72 | Forge 上的世界渲染道狀態，由 `LevelRendererEventsMixin` 填入（每個 `LevelRenderer` 一個，同 Fabric）。 |
| `RtmClientPlatformImpl.java` | 152 | `RtmClientPlatform` 的 Forge 實作：物品與防具渲染器由 mixin 在 Fabric `BuiltinItemRendererRegistry`／`ArmorRenderer` 的位置呼叫，流體精靈交給 `ForgeFluids` 的 FluidType，其餘服務對應到 Forge API。 |

## platform/forge（forge）

`platform` 的 Forge 實作。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ForgePlatformEvents.java` | 74 | 從最接近的 Forge 事件觸發 common 的伺服器／共通平台掛點：玩家加入（`PlayerLoggedInEvent`）、伺服器區塊載入／卸載（`ChunkEvent`）、右鍵方塊（`PlayerInteractEvent.RightClickBlock`，非 PASS 結果即取消）、破壞方塊前（`BlockEvent.BreakEvent`）。`ServerEntityEvents` 與資料包重新載入事件則由 mixin 在 Fabric 的位置觸發。 |
| `RtmPlatformImpl.java` | 120 | `RtmPlatform` 的 Forge 實作，結果與 Fabric 版相同。 |

# 第二部分：開發用類別（`common/src/dev`，不放進正式 jar）

這些類別和遊戲程式一起編譯（可以直接使用遊戲程式的類別），但不會打包進正式 jar；遊戲程式只透過 `devtest/DevHooks#site("名稱")` 以類別名稱找到 `devtest/DevSites`，正式 jar 中找不到時每個呼叫點什麼都不做。測試以 `gradle/rtm-devruns.gradle` 的 `-Prtm…` 參數啟動。

## （根套件）（common/src/dev）

各功能區塊的伺服器端開發用自動測試，以 `./gradlew runServer -P…` 啟動，輸出 PASS/FAIL 後自行關閉伺服器。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `MiniTagsServerSelfTest.java` | 278 | 開發用自動測試：驗證 MCTE 迷你模型內由外部供電的原版紅石電路（紅石線、中繼器、紅石燈、輸入／輸出埠）能運作，以及 RTM 鋼錠／焦炭的共通標籤與可吃其他模組鋼材（`c:steel_ingots`）的 RTM 配方。 |
| `NetServerSelfTest.java` | 306 | 開發用自動測試（專用伺服器、跑兩次）：驗證 NGTLib 保護（方塊與實體的鎖定／解鎖與 `ProtectedObjects` 存檔跨重啟）、Usage／RTMTooltip 項目、`MCWrapper`、「delete bat」選項與封包往返。 |
| `RailLayerServerSelfTest.java` | 235 | 開發用自動測試：在專用伺服器驗證追加用軌道鋪設 API `RailLayer`（長距離無道碴軌道、在其上生成列車、接上標記鋪設的軌道、有障礙或非直線時拒絕、NBT 往返、只移除所鋪軌道且不掉落、`BlockMarker` 無玩家時的切換訊息）。 |
| `SecurityServerSelfTest.java` | 643 | 開發用自動測試：驗證 2026-11-12 的五項多人強化與 2026-11-14 的封包強化（售票機、`PacketNBT`、MCTE、方塊畫面等）都會拒絕濫用，而正常用法仍然可用。 |
| `SignalServerSelfTest.java` | 168 | `TrainServerSelfTest` 的號誌部分：驗證列車偵測器→輸入連接器→號誌的接線、兩個絕緣子間的架空線，存檔重載後方塊實體／連線／號誌等級正確，列車移除後號誌回到 PROCEED。 |
| `SurvivalServerSelfTest.java` | 772 | 開發用自動測試：以假的生存模式玩家透過真實機制走完 RTM 生存進程（焦炭、風箱、生鐵與爐渣、攪煉爐煉鋼、水冷、鋼鋸、高爐、轉爐、鋼板），一路合成到列車、軌道與標記。 |
| `TmHooksServerSelfTest.java` | 546 | 開發用自動測試：在專用伺服器驗證給 TrainMaintenance 追加模組的擴充點（`TrainSpawner` 與生成／移除／破壞／互動掛鉤、牽引與制動係數、控制電源、轉向架拆卸／移動／頂升及其存檔往返、跨車重新安裝）。 |
| `TrainServerSelfTest.java` | 344 | 開發用專用伺服器測試（跑兩次）：第一次鋪直線軌道、照 `ItemTrain` 的方式生成兩節 TK5000 並連結後存檔（編成不寫入 rtm_formations.dat），第二次驗證區塊載入後列車還在、且編成能從車輛本身重建（KaizPatchX FormationSize）。`-Drtm.trainservertest.unload=true`（只在生成那次）：讓編成中非前頭的車與其轉向架照區塊卸載的方式離開世界（仍留在編成中，同 1.12）後讓編成行駛，確認不再以「Ticking entity」當掉（`EntityBogie#collideWithBogie` 的 `getTrain()` 為 null）。 |

## client（common/src/dev）

客戶端自我測試與檢查（以 `-Prtm…`／`-Drtm.xxxtest=true` 啟動，平常不會執行）。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `AEScriptRenderSelfTest.java` | 354 | 開發用自我測試：驗證從 JS 繪製腳本呼叫 GIF 腳本 API、含 Groovy 腳本的模型（Groovy 支援已於 2026-11-28 移除）被略過並列入載入報告而不中斷載入，以及標題畫面「ReLoad Packs」重新載入前後的載入報告一致。 |
| `AppleExtendedSelfTest.java` | 490 | 開發用自我測試（`-PrtmAetest`）：驗證 AppleExtended 附加功能，包括設定檔與設定畫面（暫停選單按鈕、分類、經畫面修改數值）、方塊變更紀錄（PLACE／BREAK）、方塊高亮、前照燈（L／H 鍵、伺服器狀態、夜間光束）、傾斜視角角度、音效封鎖、脫軌保護（列車停下並提示司機「Rail not found」）與自訂物品圖示。 |
| `ClientRenderSelfTest.java` | 142 | 開發用自我測試：透過舊版 GL 模擬層，以顯示清單與立即模式兩種方式在玩家面前繪製追加包的 MQO 模型並截圖。 |
| `CullRenderSelfTest.java` | 350 | 開發用自我測試：驗證原點在畫面外、但本體延伸進畫面的大型機器、長軌道、列車與架空線不會被錯誤剔除（culling），並記錄各視角被視錐測試／剔除的方塊實體數。 |
| `DepthInfoCheck.java` | 36 | 開發用檢查（`./gradlew runClient -PrtmDepthinfo`）：記錄 GL renderer 與主 render target 深度貼圖實際取得的內部格式與位元數（`[depthinfo]`），然後關閉客戶端；用來確認 `RenderTargetDepthMixin` 要到 24 位元深度。 |
| `DismountSelfTest.java` | 555 | 開發用自我測試：驗證玩家從駕駛座與座椅下車後的位置，分別在 `dismountInPlace` 為 true（留在座位處）與 false（1.12 的車旁位置）時，客戶端與伺服器的位置都符合預期。 |
| `FlatteningClientSelfTest.java` | 84 | 開發用自我測試（客戶端）：驗證物品扁平化後每個新物品與舊物品都有烘焙好的物品模型、帶 meta 的舊物品顯示對應種類的模型，且名稱都有翻譯。 |
| `GapsClientSelfTest.java` | 412 | 開發用自我測試：驗證 `RenderUtil` 自訂光源（夜間車內燈）、MCTE 迷你模型穿戴（盔甲欄規則、殭屍與玩家身上的繪製）與 MCTE 用法提示等客戶端缺口已補齊。 |
| `GuideSelfTest.java` | 605 | 開發用自我測試：驗證 Patchouli 指南書每位玩家只拿到一次、合成配方、轉爐／攪煉爐多方塊在四個方向都通過檢查、各語系每一頁都能開啟；沒裝 Patchouli 時則確認沒有書、沒有配方也沒有錯誤。 |
| `GuiPortSelfTestSteps.java` | 345 | `GuiRenderSelfTest` 的一組步驟：驗證 RTM 工作台與軌道工作台、NGTLib 配方在原版合成格中的表現、油漆工具、裝飾方塊編輯器、截圖相機與保護鑰匙等 GUI。 |
| `GuiRenderSelfTest.java` | 1316 | 開發用自我測試：以玩家操作的方式（互動、按鍵、模擬點擊與輸入）開啟各種 1.12 GUI（模型選擇、軌道標記、號誌轉換器、看板編輯、貨車物品欄、行車控制面板、KaizPatchX 設定畫面（含 Render 類別九列與最後一列 fixRTM `scriptingMode`）等），截圖並確認每個操作在伺服器端產生正確效果。 |
| `LegacyVertexCheck.java` | 68 | 開發用檢查（隨 clienttest 執行）：以 20000 個隨機與邊界值（顏色 0／255 與超出範圍、超過 ±1 的法線、負光照）比較 `LegacyVertexSink` 與元素鏈寫出的 NEW_ENTITY 位元組（兩者都不寫的 padding 略過），輸出 `[vertexcheck] PASS / FAIL`。 |
| `ListMergeSelfTest.java` | 277 | 開發用自我測試：驗證顯示清單合併／精簡清單（`RenderPerf#merge` / `compactlists`）開與關時，在各種平移、旋轉、縮放與狀態變化下畫出的畫面完全相同。 |
| `MacSwingSelfTest.java` | 425 | 開發用自我測試：驗證顏色選擇器、DataMap 編輯器與看板字型清單這些 Swing 視窗，在同程序模式與強制使用 macOS 輔助程序模式下都能把值正確送回遊戲與伺服器，且輔助程序會正常結束、啟動失敗時會退回。 |
| `MediaRenderSelfTest.java` | 762 | 開發用自我測試：驗證內建媒體機器（圖片螢幕、電子看板等）與 `NGTRenderer` 的地圖、桌面、網址圖片繪製，讀回的貼圖與 1.12 會上傳的影像一致，並檢查 MSIMS。 |
| `MiniRenderSelfTest.java` | 410 | 開發用自我測試（`-PrtmMinirendertest`，只用內建模型）：把 4×4×4 場景（鐵軌、3color 號誌、電線桿、日光燈、轉轍器、玻璃／金塊／樓梯）做成 0.25 與 1.0 的 MCTE 縮小方塊，放置、展示框、掉落物、雙手、頭／胸穿戴與物品欄截圖；檢查無 NBT 石頭的位置、y 0 以下暗處的光照、縮小方塊內方塊實體的 level 是假世界視圖、鐵軌核心的光照來自假世界。1.12 對照為 AppleExtended 環境的同場景 harness。 |
| `ModelRenderSelfTest.java` | 427 | 開發用自我測試：驗證內建的 Java 類別模型、NGTO / NGTZ 模型列車、NGTO Builder 物件、BigChest 貨櫃、交叉座椅與缺失模型都能正確繪製。 |
| `MpSelfTestClient.java` | 757 | 開發用自我測試：以真正的第二個客戶端（區域網路或專用伺服器）驗證多人連線，包括模型清單同步、模型選擇 GUI、標記建軌、放置列車等玩家操作的結果在各客戶端一致。 |
| `OrnamentRenderSelfTest.java` | 358 | 開發用自我測試：驗證各種裝飾物（電線桿、管線、鷹架與電扶梯、植物、日光燈、標誌、旗子、看板、追加包電線桿、鐵架、旋轉電線桿、油漆）的客戶端模型與繪製器正確。 |
| `PackManagerSelfTest.java` | 752 | 開發用自我測試：驗證追加包管理器在執行中切換載入模式、啟用／停用／刪除／改名／還原追加包，以及重複套用時沒有資源洩漏。 |
| `PickSpeedSelfTest.java` | 631 | 開發用自我測試（`-PrtmPickspeedtest -PrtmWorld=<rtmtest 副本>`）：一節 223 在長直線軌道上以 50／100／200 km/h 行駛，每 tick 對 partial tick 0..1 比較轉向架、座位／地板與車體的箱子和該幀描繪的位置，從眼睛對畫出箱子內 27 個點射線，分別以原本的箱子與 `VehiclePick` 點選，並實際呼叫 `GameRenderer#pick`；接著驗證伺服器端 `VehicleInteractReach`：站在 200 km/h 的車上點遠端座位仍被拒絕，站在軌道旁、列車以 100／200 km/h 經過時點擊車體／轉向架／座位會被接受（關閉時被拒），超出容許範圍者仍被拒絕。 |
| `RailRenderSelfTest.java` | 492 | 開發用自我測試（`-PrtmRailtest`）：以玩家方式（放標記、啟動起點標記）鋪設直線、曲線與道岔軌道，截圖確認繪製正確；並在同一 session 內以 `RailScriptThrottle.enabled` 開關比較遠處軌道腳本的重播：遠景重播與每幀執行 0 px、鏡頭剛移動後的重播、遠處與近處分岐器轉換時畫面每一幀都跟上。2026-12-01：近距離重播（`nearRailScriptReplay`）與每幀執行的截圖比較。 |
| `RecipeViewSelfTest.java` | 349 | 開發用自我測試：驗證 JEI、REI 外掛註冊的配方與用途查詢、檢視頁面與工作台畫面正確，並確認兩者都沒裝時 RTM 照樣運作。 |
| `RenderGapsSelfTest.java` | 354 | 開發用自我測試：驗證三個繪製缺口：1.12 粒子名稱可透過 `MCWrapperClient` 產生、追加包腳本可呼叫 `PartsRenderer#renderItem`、放在箱子／旗幟／告示牌上的號誌會畫出底下原本的方塊實體。 |
| `RetrackSelfTest.java` | 496 | 開發用自我測試：驗證列車離開玩家追蹤範圍再回來後，模型不會在預設 223 與選定模型之間閃爍，也不會留下「幽靈列車」。 |
| `SelfTestGate.java` | 89 | 讓以客戶端 tick 驅動的自我測試能等待伺服器端條件成立，而不是假設固定幾個 tick 後就成立（客戶端與伺服器 tick 並不同步，長畫面後可能一次跑好幾個 tick）。 |
| `SignalRenderSelfTest.java` | 745 | 開發用自我測試：以玩家方式建置軌道、列車偵測器、配線、號誌、門型架與架空線、ATC、車擋、平交道柵欄等，驗證號誌系統的繪製、配線與擺放變換（偏移、旋轉、縮放）正確。 |
| `StandingSelfTest.java` | 607 | 開發用自我測試（`-PrtmStandingtest`）：兩節連結的 223 在平直軌道、一節在有坡度與超高的軌道上；玩家上車、穿過車內的世界方塊、走過連結處到隔壁車，村民與掉落物上車並停在原地，列車開動時一起移動（伺服器與用戶端位置一致），從行駛中的列車側面走出時帶著車速，在坡道超高車上行走時腳不離地板、畫面傾斜等於超高、玩家模型隨超高傾斜（`PlayerCantRenderMixin`），被傳送時下車；從停著的車走向比地板略高的月台會踏上月台而不是陷進去，走向旁邊的牆則留在車上。 |
| `TexHitchSelfTest.java` | 403 | 開發用自我測試：量測非同步追加包貼圖載入時，出現 8192×8192 大貼圖列車的畫面時間（卡頓），並檢查資源重載與貼圖釋放。 |
| `TrainRenderSelfTest.java` | 396 | 開發用自我測試：以列車物品放置追加包列車（TK5000）與內建 223 系，截圖靜止與以 5 級行駛的畫面，並比對伺服器與客戶端位置。 |
| `UsmpSelfTest.java` | 74 | 開發用自我測試：驗證 1.12 的 `useServerModelPack` 流程在整合伺服器上可正常完成（等待、上傳、完成後載入模型包）。 |
| `WireRenderSelfTest.java` | 171 | 開發用自我測試：在兩個礙子之間接上不同電線模型，從側面、上方、下方與斜角截圖，用於比對電線繪製修改前後的結果。 |
| `WorldContentSelfTest.java` | 471 | 開發用自我測試：驗證「世界內容」移植，包括 RTM 流體、轉爐進料、粒子、裝飾模型同步、剪票口、電扶梯輸送、特效標記、原子彈、內建 223 的碰撞部件等。 |

## client/bench（common/src/dev）

效能量測工具，未加對應的系統屬性時完全不作用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `HighPolyBench.java` | 422 | 高面數列車繪製效能測試：鋪設多條平行軌道並放上指定模型的列車，在各視點、各繪製模式下記錄畫面時間、RTM 的 CPU／GPU 時間與舊版繪製呼叫次數，輸出 CSV 與每種模式的截圖。預設視距與模擬距離 32（使用者 2026-12-01，`-Drtm.hpbench.sd`）；大量列車的量測（錄製重播、C1）也用它。 |
| `LoadBench.java` | 250 | 模型包載入效能測試：記錄 JSON 註冊與模型建構完成的時間、各執行緒的 CPU 時間、第一次出現標題畫面的時間，以及載入完成後常駐的堆積記憶體量。 |
| `SoundProbe.java` | 201 | 音效一致性量測：對最近的 RTM 機器方塊實體以正常 RTM 路徑播放指定音效，把聆聽者沿 X 軸移到各距離，記錄 OpenAL 實際套用的增益，用來與 1.12.2 的同一量測比對音量衰減。 |

## client/entitytest（common/src/dev）

`-PrtmEntitytest` 實體自我測試（客戶端）的主程式與各分區。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `BuilderToolDriver.java` | 360 | 開發用：像玩家一樣操作建造類追加包（SuperRailBuilder3、SuperRailBuilderX、NGTO Builder 1／2）的腳本工具：從物品放置工具車並右鍵成為主機，之後以模擬的 LWJGL2 鍵盤／滑鼠（`Keyboard.setSimulatedKey`、`Mouse.setSimulatedButton`）與 `EntityRenderSelfTest` 的鏡頭對準世界上的點操作；步驟加入共用的步驟清單。 |
| `EntityRenderSelfTest.java` | 280 | 開發用自我測試主程式：依序執行載具、移動機械、貨物、槍械、流體、NPC 各分區，以玩家方式從物品生成實體、操作並截圖，驗證實體移植的行為與繪製。2026-12-01 起含建造類追加包的段落 srb3／srbx／ngto（`BuilderToolDriver`）。 |
| `EntityTestCargo.java` | 181 | 實體測試「貨物」分區：驗證 koki100 貨車透過物品欄裝載貨櫃、貨櫃物品欄（含超過 64 的堆疊）、單獨的貨櫃與連結礦車的固定器。 |
| `EntityTestFirearm.java` | 233 | 實體測試「槍械」分區：驗證手槍射穿玻璃、生存模式的射擊與裝填規則、狙擊鏡與夜視鏡覆蓋層、子彈繪製，以及火砲的放置、裝填、射擊與乘坐 HUD。 |
| `EntityTestFluid.java` | 100 | 實體測試「流體」分區：驗證從液體桶倒出鋼水、用桶子撈熱生鐵、放置並點燃焦炭。 |
| `EntityTestMovingMachine.java` | 201 | 實體測試「移動機械」分區：驗證兩個移動機械方塊以撬棍配對、透過 GUI 設定範圍、紅石啟動後方塊以實體移動並在終點放回，以及載具產生器把方塊變成 NGTO 車輛。 |
| `EntityTestNgtoBuilder.java` | 377 | `-PrtmEntitytest` 的 `ngto` 段落（需要 NGTOBuilder2.3.1 或 NGTO Builder_v1.12，沒有則略過）：手持 NGTO 的ライン設置、プロップ設置（放置後的朝向與旋轉）、プロップ配列、草木／積雪ブラシ、ワイヤー設置、計測、地面設置、山脈生成（都含 Ctrl+Z），ビーム／架線設置只測啟動與選點；v1 的 Liner（MCTE 腳本 API）、Prop、Wire、Measure。檢查伺服器腳本放置與移除的方塊數、電線數。 |
| `EntityTestNPC.java` | 271 | 實體測試「NPC」分區：驗證從 `item_motorman` 生成各種模型與職業的 NPC、手持物品與盔甲、NPC 與店員 GUI，以及讓司機 NPC 依號誌 AI 與巨集駕駛列車。 |
| `EntityTestSrb3.java` | 146 | `-PrtmEntitytest` 的 `srb3` 段落（需要 SuperRailBuilder3_v1.5，沒有則略過）：直線（兩點＋Enter）、經過中點的曲線、從既有軌道端點延伸、Ctrl＋右鍵分割、從選取的軌道做分岐、Delete 刪除、Q 結束。 |
| `EntityTestSrbx.java` | 236 | `-PrtmEntitytest` 的 `srbx` 段落（需要 SuperRailBuilderX，沒有則略過）：在 RTMR 的 AppleExtended 路徑上手持軌道操作レール生成A／B、複線コピー、線路分割、レール移動、カント整形、分岐生成、組ホーム、渡り線生成與 Tab 工具輪（都含 Ctrl+Z）；檢查每個請求寫回工具 DataMap 的 `...Result` 與世界上的軌道。 |
| `EntityTestVehicle.java` | 379 | 實體測試「載具」分區：驗證汽車、船、飛機、手推車（原版鐵軌）、升降機從 `ItemVehicle` 生成後，能以玩家的移動鍵乘坐與駕駛。 |

## command（common/src/dev）

指令的專用伺服器自我測試。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `CommandServerSelfTest.java` | 939 | 專用伺服器自我測試：以各權限等級的假玩家與伺服器主控台，實際執行 `/rtm`、`/mctrl`、`/ngt`、`/permit`、`/protect`、`/usage`、`/npc`、`/trec` 與 `/rtm packs` 的每個分支，驗證輸出與效果。 |

## compat/jei（common/src/dev）

`RecipeViewSelfTest` 的 JEI 端測試掛鉤。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `JeiSelfTestHooks.java` | 148 | `RecipeViewSelfTest` 在 JEI 環境下需要的測試掛鉤，只在有 JEI 時載入。 |

## compat/pack（common/src/dev）

追加包載入的自我測試。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `PackStartSelfTest.java` | 83 | 開發用自我測試：驗證啟動時依設定的 `packLoadMode` 建立追加包清單（修正 0.0.16 在 resourcepacks 模式下仍掃描 mods 的問題），且在含非 ASCII 與空白的路徑下正確載入啟用的追加包。 |

## compat/patchouli（common/src/dev）

`GuideSelfTest` 的 Patchouli 端測試掛鉤。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `GuideSelfTestHooks.java` | 166 | `GuideSelfTest` 需要的 Patchouli 端測試掛鉤，只在有 Patchouli 時載入。 |

## compat/rei（common/src/dev）

`RecipeViewSelfTest` 的 REI 端測試掛鉤。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ReiSelfTestHooks.java` | 148 | `RecipeViewSelfTest` 在 REI 環境下需要的測試掛鉤，只在有 REI 時載入。 |

## compat/script（common/src/dev）

腳本相容層的自我測試。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `ScriptGapsSelfTest.java` | 472 | 開發用自我測試（traintest 經 `ScriptSelfTest.runClient` 執行）：2026-11-30 補上的 1.12 腳本 API 缺口——`getTileData`（腳本寫入、存檔、更新標籤、讀回、原版方塊實體、1.12 世界轉換保留 ForgeData）、以已安裝的 SuperRailBuilderX 自己的 `SRBXRoadbedOwnership.js` 在 traintest 的實際軌道上做 transfer／release／promotion（之後把世界還原）、`glGetBoolean(int, ByteBuffer)`、LWJGL2 `GL13`、`Block.getStateId`、`ITileEntityProvider`、`TextureUtil`／`DynamicTexture`／`TextureManager`（並從 GL 讀回上傳的像素）、同一毫秒的編成 ID 不重複，以及 E259 的 render／sound 腳本走 1.12 分支（`-Drtm.traintest.model=E259-1` 時）。JS 案例同時在 sai 比對。需要的包沒裝時記 `[selftest] INFO`。 |
| `ScriptSelfTest.java` | 227 | 開發用自我測試：透過實際的腳本執行路徑驗證舊類別別名與舊成員名稱都能正確解析；同樣的案例（另加幾個執行環境相關的：Java 字串／數字是 JS 原始值、mozilla_compat `importPackage`／`importClass`、`Java.from`／`Java.to`）也在 sai 執行環境（`cache-with-sai`）跑一次，結果文字須與 Nashorn 相同（`[selftest] SAI OK`）。 |

## compat/world/convert（common/src/dev）

舊世界轉換的自我測試（在複製的舊世界上執行）。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FlatteningConversionSelfTest.java` | 111 | 開發用自我測試：驗證世界轉換器寫出扁平化後的新物品 ID（不需要磁碟上的世界）。 |
| `LegacyModContentSelfTest.java` | 146 | 開發用自我測試：對原始世界掃描出的所有其他模組內容套用 `LegacyModContent`，驗證每個 UpToDate 方塊都對應到非空氣方塊、每個物品都有對應物品、對照表只含 UpToDate（其他模組全部是佔位物），並輸出對照結果表。 |
| `LegacyRestoreSelfTest.java` | 420 | 開發用自我測試（分兩次執行）：驗證區塊載入時自動還原（Eki 內建與資料包規則）、未符合條件者不動、設定檔規則與 `/rtm legacy reload`、同名選項、`scan` 與 `restore`（含備份與未載入區塊）以及 Tab 補完。 |
| `SrbxRoadbedSelfTest.java` | 190 | 開發用自我測試（專用伺服器，`-PrtmServerArgs="-Drtm.srbxroadbedtest=true"`，執行目錄放一份含 `SRBXRoadbedOwnership_0.dat` 的 1.7.10 KaizPatchX 世界副本）：載入每筆紀錄的區塊，讓 `LegacySrbxRoadbed` 搬移後逐筆比對轉換後 TE 的 ForgeData 與 .dat，再以已安裝 SRBX 自己的 `SRBXRoadbedOwnership.js` 讀升格鏈與借用紀錄；存檔停止。跑第二次確認讀回且不重複搬移。 |
| `WorldConversionFullTest.java` | 297 | 開發用自我測試：在複製的舊世界中透過正常區塊載入轉換所有維度的每一個區塊，比對佔位方塊數與儲存區的記錄，輸出轉換總計、各模組佔位物數量與耗時。 |
| `WorldConversionSelfTest.java` | 255 | 開發用自我測試：在複製的舊世界中載入（即轉換）含 RTM 方塊實體的區塊，統計各類型的 RTM 方塊實體與實體，並確認它們的模型都能在已載入的追加包中找到。 |

## devtest（common/src/dev）

測試登錄與串接執行器的開發用部分。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `DevExitGuard.java` | 61 | Architectury 開發轉換器會留下兩個非 daemon 執行緒池，導致遊戲停止後 JVM 不結束、gradle 執行與等待它的自我測試卡住；這裡在啟動模組的執行緒與所有伺服器執行緒結束後強制結束 JVM。 |
| `DevServerChain.java` | 227 | `SelfTestChain` 的專用伺服器端：每個步驟在同一個 JVM 中重新啟動一次專用伺服器，搭配開發用 Mixin 避免模組重複載入，並為各步驟準備對應的測試世界。 |
| `DevSites.java` | 235 | 開發用：每個 `DevHooks.site` 名稱對應的測試／量測工具登錄，內容是搬出前原本寫在該處的程式；另含分析用的 `-Drtm.devstop.seconds`（伺服器開始 tick 後 N 秒自行停止並每分鐘記錄 tick 時間，`-Drtm.devstop.join` 在玩家加入 40 tick 後執行指令）、`-PrtmJoin` 的客戶端斷線即關閉、clienttest 時的 `LegacyVertexCheck` 與 `-PrtmDepthinfo`。 |
| `SelfTestChain.java` | 272 | 自我測試串接執行器：設定 `-Drtm.chain=a,b,c`（`-PrtmAll` 或同時指定多個測試）時，在一次遊戲啟動中依序執行多個測試驅動程式，每個結束後移除其監聽器再開始下一個；未設定時各測試照原本方式註冊。 |
| `SelfTestChainClient.java` | 180 | `SelfTestChain` 的客戶端部分：等待標題畫面後依序註冊每個測試、載入其測試世界，測試結束時離開世界、還原選項並繼續下一個，最後一個結束後關閉遊戲。 |

## entitytest（common/src/dev）

`-PrtmEntityServertest` 等專用伺服器端實體自我測試（分兩次執行：生成並存檔，再重新載入檢查）。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `EntityServerSelfTest.java` | 287 | 開發用自我測試主程式：第一次執行讓假玩家從物品生成各分區的實體並存檔，第二次執行檢查重新載入後的實體與 NBT 是否正確，並確認專用伺服器上沒有載入任何客戶端類別。 |
| `NPCTestSupport.java` | 129 | 客戶端與專用伺服器 NPC 測試分區共用的步驟：以玩家方式放置 NPC、軌道、列車與司機。 |
| `ServerTestCargo.java` | 142 | 伺服器實體測試「貨物」分區：驗證 koki100 載著貨櫃、單獨的貨櫃與連結礦車的固定器在存檔重載後內容不變。 |
| `ServerTestFirearm.java` | 72 | 伺服器實體測試「槍械」分區：驗證裝填砲彈的火砲與射入地面的子彈在存檔重載後狀態正確。 |
| `ServerTestFluid.java` | 45 | 伺服器實體測試「流體」分區：驗證鋼水塊與點燃的焦炭在存檔重載後仍存在。 |
| `ServerTestMovingMachine.java` | 84 | 伺服器實體測試「移動機械」分區：驗證方塊移動途中存檔後，重新載入時方塊會被放回且通電的機械會完成移動。 |
| `ServerTestNPC.java` | 141 | 伺服器實體測試「NPC」分區：驗證各種 NPC 的模型、職業、物品欄、店員選單、運行圖與乘車狀態在存檔重載後保留。 |
| `ServerTestVehicle.java` | 120 | 伺服器實體測試「載具」分區：驗證汽車、飛機、船、手推車的放置與無人駕駛，以及重載後的模型、位置與狀態 NBT。 |
| `TicketServerSelfTest.java` | 358 | 開發用自我測試（分兩次執行）：驗證開啟區塊載入器的列車在沒有玩家時靠自己的票證持續行駛，重啟後由儲存的票證重新載入並繼續移動；同時驗證守衛 NPC 的 AI 會開槍且彈藥不減。 |
| `WireServerSelfTest.java` | 277 | 開發用自我測試（分兩次執行）：驗證各種情況（同區塊、一端在遠處、連接到實體）的電線在區域卸載與伺服器重啟後都不會消失。 |

## item/flattening（common/src/dev）

物品扁平化的自我測試。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FlatteningServerSelfTest.java` | 410 | 開發用自我測試（專用伺服器）：驗證扁平化對照表與註冊的種類、`ItemUtil.create` / `getMetadata`、箱子／掉落物／玩家物品欄中的舊物品轉換、保險用舊物品、創造模式分頁順序、RTM 配方、腳本層與世界轉換器。 |

## mcte/client（common/src/dev）

MCTE 客戶端側的開發用自動測試，只在帶有對應參數的開發執行中啟動。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `MCTESelfTest.java` | 534 | 開發用自動測試（`-PrtmMctetest`）：驗證 NGTO Builder v1.x 模型組（渲染腳本使用 MCTE）能載入並渲染、追加包腳本能從 JS 呼叫 MCTE API（`MCTE.itemMiniature`、`ItemMiniature.getNGTObject`、`GuiItemMiniature`），並以玩家的操作方式走過編輯器的 Fill／Copy／Paste／Undo／Replace／Random 濾鏡、迷你模型放置與其 GUI、`/mcte minesweeper`、`/mcte clear`，逐項在伺服器世界判定 PASS/FAIL 並截圖。 |
| `MCTEWorldGuiSelfTest.java` | 189 | 開發用自動測試：從標題畫面經「建立新世界」→世界類型「Pictorial」→「自訂」（`GuiCreatePictorialWorld` 讀入 mcte.cfg）建立世界，驗證新世界確實使用 MCTE 生成器，且地形／生態域圖片被複製到 `<world>/mcte`。 |

## mcte/world（common/src/dev）

MCTE 世界生成的開發用自動測試。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `MCTEWorldSelfTest.java` | 355 | 開發用自動測試：拿 1.12.2 AppleExtended 生成過的世界與其未開啟前的副本比對，驗證轉換後的世界取得 MCTE 生成器、同種子下地形／地表／基岩／洞穴／峽谷／逐柱生態域與 1.12（或 1.7.10 佈局則對照地形圖高度）一致，以及 1.20 區塊流程、MEGA_CITY 生成與穩定性。 |
| `MCTETerrainSelfTest.java` | 895 | 開發用自動測試（`runServer -PrtmMcteTerrainTest`）：以黑箱方式（只用公開 API）把 `LegacyTerrainNoise`／`LegacyCaveCarver` 的所有輸出（全部 float 位元樣式的 sin／cos、floor、Random 狀態、simplex／octave、溫度雜訊、方塊輔助、合成 primer 上的洞穴與峽谷）以及 `ChunkProviderPictorialCustom#generatePrimer`（兩種 layout）做成摘要值，與刪除舊類別前擷取的參考值比對。 |
| `MCTETerrainImpl.java` | 162 | `MCTETerrainSelfTest` 驅動的公開 API 介面與目前實作（刪除前另有舊類別的實作，用於並排比較）。 |
| `MCTETerrainReference.java` | 131 | `MCTETerrainSelfTest` 的參考摘要值（115 組，2026-11-30 以被取代的舊類別擷取）。 |

## mptest（common/src/dev）

多人連線自動測試的伺服器端。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `MpSelfTestServer.java` | 281 | 開發用多人自動測試的伺服器半邊（`-Drtm.mptest=lan\|join\|server`）：由加入的客戶端以 `/rtmmptest setup`／`check`／`done` 驅動，驗證客戶端放置的東西在伺服器端正確，每項記錄 PASS/FAIL；專用伺服器在預期人數完成或逾時後自行關閉。 |

## fixrtm（common/src/dev，Kotlin）

合併進來的 fixRTM 的自我測試（Kotlin）。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `FixRtmSelfTest.kt` | 211 | 開發用測試：驗證移植的 fixRTM 各部分，隨其他 self-test（`-Drtm.selftest`）一起執行並記錄 PASS/FAIL。 |

## jp.ngt.rtm.client.bench（common/src/dev，RTM 套件名）

沿用 RTM 套件名稱 `jp.ngt.rtm.client.bench` 的繪製基準工具（與 1.12.2 AppleExtended 版同名對照），未加 `-Drtm.bench=true` 時完全不作用。

| 檔案 | 行數 | 內容與功用 |
|---|---|---|
| `BenchProf.java` | 135 | 開發用：在 `RenderBench` 選定的區間（一個基準模式的記錄期間或視點的 settle 階段）彙整 `RenderProfiler` 的數字（SUB 區段時間、各方塊實體類別的時間／次數／最遠距離、腳本呼叫、draw 與 callList 次數、實際 GL draw 呼叫數與 instanced 備援的統計、fast draw、合併 draw 與各種 flush 原因、`RailSampleMemo` 的取樣數），取代 RenderProfiler 自己每 2000 幀的記錄（以反射讀取計數器）；`census` 列出視距內已載入區塊中各 RTM 方塊實體類別的數量與距離分布。 |
| `RenderBench.java` | 558 | 開發用繪製基準（`-Drtm.bench=true`；`./gradlew runClient -PrtmBench -PrtmWorld=<存檔>`）：與 1.12.2 AppleExtended 對照的 1.20 半邊，兩邊讀同一份視點檔、寫同樣的 CSV 欄位。固定設定（視窗大小、視距、關 vsync 與幀率上限、正午晴天、不生成生物…）並切到旁觀模式，每個視點傳送並固定視角、可用列車物品生成列車、等區塊與區段佇列清空，記錄 `rtm.bench.seconds` 秒的幀間時間；先跑一輪暖機並截圖。`rtm.bench.modes` 可在同一 session 輪流切換 `RenderPerf#applyMode` 的模式做 A/B（`rtm.bench.rounds` 輪、每模式截圖、`rtm.bench.metrics` 錄原版 F3+L 量測），`rtm.bench.mode=prepare` 只做一輪 settle 後存檔結束。 |
