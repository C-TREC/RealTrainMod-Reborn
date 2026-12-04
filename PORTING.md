# RTM (AppleExtended 1.12.2 base) → Fabric 1.20.4 → 1.20.1 Architectury 移植筆記

> 2026-11-21 起目標改為 **Minecraft 1.20.1 + Architectury（common／fabric，之後加 forge）**，見文末「1.20.1／Architectury」。
> 以下 1.20.4 時期的筆記照原樣保留（類別名稱、決策仍適用；路徑 `src/main` 現在是 `common/src/main`）。
> 筆記提到的自我測試、量測工具與 `tools/regress.sh` 等開發用程式放在另一個私人儲存庫（選用；沒有它也能建置與執行）。

## 原則
- 主體：AppleExtended（`..\AppleExtended`，RTM/NGTLib/MCTE 1.12.2 + fixRTM，LGPLv3）。
- KaizPatchX（`..\ReplayMod_RTM\KaizPatchX`）特有功能做成相容層，以東杏包驗收。
- 保留 `jp.ngt.*` 套件/類別/公開方法名稱：追加包 JS 直接呼叫它們。
- 行為等價：不改 RTM 遊戲邏輯語意。
- 舊世界轉換：本體完成後內建於 Mod，偵測到舊版 RTM 存檔時自動轉換。

## 腳本相容層（已驗證，見 docs/proto-dynalink）
舊包 JS 會用 1.7.10 / 1.12.2 的 SRG（`field_70177_z`、`func_70040_Z`）與 MCP 名稱存取 MC 物件。

1. **成員名稱**：Nashorn 15.4 透過 `GuardingDynamicLinkerExporter`（ServiceLoader）掛自訂 dynalink linker，
   把舊 SRG/MCP 欄位與方法導到 1.20.4 成員或轉接方法。原型已通過：SRG 欄位讀、MCP 欄位寫、SRG/MCP 方法呼叫。
2. **類別名稱**：自訂 ClassLoader 回傳不同名稱的類別會被 JVM 拒絕（已實測 ClassNotFoundException）。
   改用 Mixin 攔截 `org.openjdk.nashorn.internal.runtime.Context#findClass` 查別名表
   （Nashorn 是 jar-in-jar，由 Knot 載入，可被 Mixin）。退路：ASM 動態產生同名轉接類別。
3. **GL11 / Tessellator / RenderHelper**：提供同名 shim，狀態轉成 PoseStack / BufferBuilder / RenderSystem。
4. 名稱對照表來源：MCP 1.7.10 (stable_12) 與 1.12.2 (stable_39) 的 SRG→MCP，再人工對到 1.20.4 Mojang 名；
   範圍以掃描實際追加包 JS 用到的成員為準。
5. `importPackage` 需要 `load("nashorn:mozilla_compat.js")`（RTM 原本就會載入）。

## 階段
0. 骨架 ✅、套件包掃描/載入、cfg/state/模型解析器
1. 車輛實體、轉向架、靜態渲染
2. 軌道、鋪設、行駛
3. 腳本相容層（上面 1–3）
4. 聲音、號誌、ATS、設置物、看板
5. 多人同步、效能
6. 舊世界自動轉換

## 建置
JAVA_HOME = JDK 17，`./gradlew build`。Architectury Loom 1.6.422 / Gradle 8.8（新版 Loom 需要更新的 Gradle／Java，不要升級）。

## 追加包盤點（2026-11-10，五個伺服器 mods，去重 298 包）
- 工具：`java tools/PackInventory.java docs/pack-inventory <mods>...`（`-Djsdump=<dir>` 匯出全部 JS），
  `java tools/ResolveSrg.java tools/mappings docs/pack-inventory` → `srg-resolved.tsv`（SRG→MCP→1.7.10/1.12.2 owner）。
- JS 1740 支、SRG 名稱 295 個（全數可解析）、Java 類別參照 328 個。
- **版本判斷**：大量腳本以 `RTMCore.VERSION` 分支（含 "1.7.10" / "2.4" / "KaizPatch"）。
  方針：VERSION 回報 1.12.2 風格（含 "2.4"）讓雙版本腳本走 1.12.2 分支；
  名稱轉接器同時收 1.7.10 與 1.12.2 對照，讓只寫 1.7.10 的腳本也能動；KaizPatchX 專屬 API 另外實作。
  若之後遇到需要「每包不同人格」的情況，可在 linker 以呼叫端腳本類別判斷所屬包。

## 結構決定（2026-11-10）
- **單一 source set**：`@SideOnly(Side.CLIENT)` → `@Environment(EnvType.CLIENT)`（Fabric 會在伺服器端剝除，等價）。
- **Kotlin**：fixRTM 是 Kotlin，加入 `org.jetbrains.kotlin.jvm 1.9.22` + `fabric-language-kotlin`；.kt 放 `src/main/kotlin`。
- **移植流程**：`port-wip/` = 尚未移植的原始碼（main/fixrtm/cr/main-resources；2026-11-14 已全部清空並刪除，見文末「port-wip 清空」）。`tools/port.sh <path>` 搬檔並套 `tools/remap.sed`，
  `tools/cj.sh [N]` 編譯並列錯誤。**不要對已搬過的路徑重跑 port.sh**（會把檔案清空）。

## 正式環境名稱（重要）
正式環境 MC 類別/成員是 intermediary 名（`class_1657`、`method_xxxx`），字串名稱不會被 Loom 轉換。
因此**別名表與成員表一律用 Java 程式碼表達**（`Blocks.class`、`Entity::getYRot`、lambda），絕不用字串反射。
副作用：開發環境中 Mojang 名稱可能「剛好」能被腳本呼叫到，正式環境不行；驗收以正式 jar 為準。

## 舊 GL 模擬層（`jp.ngt.ngtlib.renderer.compat`）
- `LegacyGL`：modelview/texture/projection 矩陣堆疊、固定管線狀態（顏色、enable bits、blend、alpha test、depth、
  polygon offset、lightmap 座標、綁定貼圖）、attrib stack。
- display list = op 序列；其中的幾何體上傳成 GPU `VertexBuffer`，replay 時以當下矩陣繪製（效能特性同 glCallList）。
- immediate（glBegin/Tessellator）→ 共用 DYNAMIC VertexBuffer 立即繪製。
- shader `rtm:legacy_gl`（NEW_ENTITY 格式）：貼圖×頂點色×glColor、GL_LIGHTING（MC 雙光源）、lightmap（uniform 或每頂點）、
  alpha test（GL_GREATER）、texture matrix（`GLHelper.preMoveTexUV`）、霧。
- 入口：原版 renderer 呼叫 RTM 時 `LegacyGL.begin(poseStack.last().pose())` … `end()` + `restoreVanillaState()`。
- `compat.GL11` 繼承 LWJGL3 GL11（常數與未模擬函式照常可用），以 LWJGL2 簽名覆寫固定管線函式。
  移植 Java 程式碼時 `org.lwjgl.opengl.GL11` import 改指向它；腳本透過類別別名取得。
- 尚未處理：半透明排序、GL_SELECT（滑鼠拾取）、glGetTexImage。

## 腳本相容（`jp.ngt.rtm.compat.script`）
- `LegacyClassAliases` + `mixin/NashornContextMixin`（攔截 `Context#findClass`）→ Java.type / Packages / importPackage 都吃別名。
- `LegacyMembers`（表）+ `LegacyMemberLinker`（dynalink）+ `LegacyLinkerExporter`（META-INF/services）。
- `LegacyMappings`：依 `srg-resolved.tsv` 使用次數逐步補齊；目前先放 TileEntity/BlockPos/Entity/World 常用項。

## 追加包資源橋接（`jp.ngt.rtm.compat.pack`）
- 實測（`tools/AssetPathCheck.java`）：貼圖 35790 中 21004、聲音 4145 中 2638、腳本 1632 中 1357 的路徑
  不合 1.20.4 ResourceLocation 規則（多為大寫，少數 `()+`、空白、非 ASCII）。
- `PackPaths.sanitize`：合法路徑不變；否則轉小寫（同 1.12 RL）並把剩餘非法字元換成 `_uXXXX_`。逐字元轉換，
  前後綴合法時可組合。**RTM 由追加包名稱建 ResourceLocation 時一律經過它。**
- `RTMPackResources`：以 fixRTM `FIXFileLoader` 的包清單（mods 內 zip/資料夾）建立 sanitized→原始 entry 索引，
  作為一個常駐的 client resource pack（`ClientPackSourceMixin` 掛在 `BuiltInPackSource#loadPacks`）。
  - 同名檔案：先找到的包優先（同 1.12 資源順序）。
  - `sounds.json`：同 namespace 全部合併（重複事件串接 sounds、`replace` 覆蓋），事件名與音檔名 sanitize。
  - `listResources` 只列出 `sounds/**.ogg`（1.20 SoundManager 需要），其餘刻意回空，並封鎖 `shaders/ font/ blockstates/ models/block/ models/item/ texts/`：
    避免 1.20.4 掃目錄的載入器吃到 1.12 格式檔。其餘以精確查找提供。
- TODO：1.12 `.lang` 翻譯檔 → 自行解析後注入（1.20.4 只讀 json lang）。

## 第 0 階段（2026-11-10 完成）
- `./gradlew runServer -PrtmAutostop`（埠 25599，載入完自動停）→ 東杏 Train/Rail、LiPackS、台中捷運 共 1534 資源、0 錯誤。
  `/rtm packs`（op 2）列出各類型數量與錯誤（`PackLoadReport`）。
- 給 Minecraft 查找（TextureManager/SoundManager）的位置一律 `PackPaths.toMinecraft(raw)`；RTM 自己經 FIXFileLoader 的查找保留原始名。
- `NGTJson` 加了 `File` 的 Gson adapter（Java 17 無法反射 File），序列化格式同原本。
- 決定：client 端仍在 onInitialize 開始讀包（平行、較快）；需要 GL 的 model 建構必須在 render thread 進行（render 移植時處理）。
- 待辦：RTM.cfg / fix-rtm.cfg 讀取（沿用 Forge cfg 格式以便伺服器設定照用）；RTM 內建資源（預設模型等）放入 src/main/resources；
  construct thread 改 daemon（失敗時不必等 watchdog 60 秒，崩潰語意不變）。

## 網路層（`jp.ngt.rtm.compat.net`）
- Forge `SimpleNetworkWrapper` / `IMessage` / `IMessageHandler` / `MessageContext` / `ByteBufUtils` / `TargetPoint` 同 API 替身；
  每個 wrapper 一個 Fabric play channel（`<name>:main`），payload = 1 byte discriminator + toBytes。
- 處理器在網路執行緒上直接執行（同 Forge 1.12 的時序）；回傳非 null 會回送給發送端。
- 追加包 JS 會呼叫 `RTMCore.NETWORK_WRAPPER.sendToAll(new PacketFormation(...))`，名稱與簽名不可改。
- `tools/remap.sed` 已加入 import 對應；`TargetPoint` 的 int 維度改為 `ResourceKey<Level>`（或傳 Level）。

## 舊方塊表（`jp.ngt.rtm.compat.legacy.LegacyBlocks`）
- 1.7.10/1.12 的「方塊 id + meta」↔ 1.20.4 BlockState，用原版 `BlockStateData`（flattening 表）＋ DataFixer
  BLOCK_STATE 升級到目前版本產生——與原版升級舊世界的結果完全一致。舊世界轉換器也用這張表。
- 舊方塊以 `LegacyBlock` 物件代表（`Blocks.stained_glass` 等），讓腳本 `getBlock(..) == Blocks.X` 照常成立；
  `getBlockMetadata` 由 BlockState 反查（無法精確表達的狀態取屬性最相符者）。
- `tools/GenLegacyFields.java` 由 MCP 資料產生 `LegacyVanillaFields`（Blocks/Items 的 SRG 與 1.7.10/1.12 名稱）。
- 驗證：4080 狀態、254 方塊、683 個 Blocks 欄位全數解析；stained_glass:14→red_stained_glass、wool:5→lime_wool、
  oak_stairs:2→facing=south、getIdFromBlock(stained_glass)=95。
- 待辦：Items 同樣處理（染料 meta 等）；dynalink 型別轉換 LegacyBlock→Block（腳本把 Blocks.X 傳給要 Block 的 Java API 時）。

## Mojang 名稱後備查找（正式環境）
- 問題：正式環境成員名是 intermediary，連「1.12 MCP 名 = 1.20.4 Mojang 名」的成員（getFloat、getX…）腳本也找不到。
- `tools/GenMojmapIndex.java` 由 Loom 的 1.20.4 tiny mappings 產生 `rtm/mojmap-index.txt.gz`（named≠intermediary 的 62571 成員，520KB）。
  **升級 MC 版本時要重新產生。**
- `MojmapIndex`（僅正式環境載入）+ `ReflectiveCall`（多載以參數數量/型別選擇，JS 數字/字串轉換）接在 `LegacyMemberLinker`
  的手寫表之後：手寫表優先（名稱不同或語意不同者），其餘 MC 類別及其子類（RTM 實體等）走後備。
- 正式伺服器驗證：MathHelper.sin/floor/clamp(int/float 多載)、NBTTagCompound.putFloat/getString/contains、
  BlockPos.distManhattan/above()/above(int) 全部正確。
- 因此手寫的 `LegacyMappings` 只需要涵蓋「改名或語意改變」的成員。

## SRG 名稱對照表（2026-12-05，使用者決定：全部 SRG 名稱都要能用、版本移植要好維護）
- 目的：模型包腳本裡的 1.7.10 / 1.12.2 SRG 名稱（`func_xxx` / `field_xxx`）不必再逐一手寫，全部由產生的對照表處理。
- 產生方式：`tools/gen-legacy-links.sh`（`tools/GenLegacyLinks.java`），輸入全是 Gradle 快取裡已有的檔案，不需下載。
  MCPConfig 從 1.12.2 到 1.16.5 沿用了仍存在成員的 SRG 編號，而 1.16.5 是第一個有 Mojang 官方對照的版本，
  所以「SRG 編號 → 1.16.5 Mojang 名 → 1.20.1（含繼承）」可以自動對上。1.7.10 / 1.12.2 的 obf jar 用來找成員最早宣告的類別與欄位型別。
- 產出（要 commit）：`rtm/legacy-srg-links.tsv`（24044 個名稱，狀態 AUTO / SIG / RENAMED / ADAPTER / UNMAPPED）、
  `rtm/legacy-class-links.tsv`（1.12.2 類別名 → 1.20.1 類別，含 Fabric intermediary 名）。
- 人工資料只有 `tools/legacy-links/` 三個 TSV：`renames.tsv`（編號沒延續或之後改名的成員；目標寫錯時產生器直接失敗）、
  `classes.tsv`（1.16.5→1.20.1 改名的類別）、`legacy-classes.tsv`（類別名例外）。需要轉換程式的成員照舊寫在 `LegacyMappings*.java`，
  產生器會自動標成 ADAPTER。
- 執行期 `LegacySrgLinks`（Nashorn 連結器、sai、`NGTUtil.getField` 共用），順序：手寫轉接 → 對照表（MC 類別用 1.20.1 Mojang 名，
  正式環境經 `MojmapIndex`）→ RTMR 的舊 API 替身類別（compat Tessellator 等）上的 MCP 名 → 都找不到時回傳舊型別的預設值
  （null / 0 / false），寫入忽略，日誌每個名稱記一次「does not support yet」，腳本繼續執行（使用者選 B）。
- 類別名只自動對應 1.12.2 的名稱：有腳本靠「1.7.10 專有類別是否存在」判斷版本，對應了會走錯分支。繪圖類別
  （舊 `net.minecraft.client.renderer.*`、Mojang `com.mojang.blaze3d.*`）只走手寫別名，腳本一律經舊 GL 模擬層繪製。
- 盤點的 298 包實際用到的 SRG 名稱：271/295 個名稱、1998/2098 次使用可解析（其餘多為 `Blocks.*` 舊方塊欄位，由 LegacyBlocks 處理，及已不存在的成員）。
- **升級 MC 版本時**：把 `gen-legacy-links.sh` 的最後兩個輸入（新版 Loom mappings.tiny 與 merged jar）換掉重跑，
  產生器報出的缺口補進 `tools/legacy-links/`，再重新產生 `GenMojmapIndex` 的索引。

## 第 1 階段：註冊骨架（2026-11-11）
- 方塊 44、物品 84、BlockEntity 型別 44、創造分頁 3（名稱與 1.12 相同，modid rtm）。meta → `meta` IntegerProperty，
  完整對照見 `docs/block-meta-map.md`；所有 RTM 方塊實作 `ILegacyMetaBlock`（1.12 getStateFromMeta）供轉換器使用。
- BlockEntity id：1.12 存 `minecraft:<key>`，現為 `rtm:<key 小寫>`（轉換器對應）。
- 決定：TE 驅動的亮度 → 方塊狀態的 light 屬性由 TE 同步；`ItemUtil.writeToNBT` 存字串 id（轉換器處理舊數字 id）。
- **與 1.12 的已知差異（平台限制）**：有耐久的物品（鋼鋸、船槳）1.20 不能堆疊，只能 1 個。
- 測試環境：東杏/台中包引用 `RTM-ScriptsSoundLib` 的聲音腳本，run/mods 必須一併放入（1.12 缺腳本同樣報錯）。

## 第 1b 階段：封包 + 軌道（2026-11-11）
- 封包：NGTCore.NETWORK_WRAPPER("ngtlib")、RTMCore.NETWORK_WRAPPER("rtm") 依 1.12 順序註冊；未移植的以 `RTMPacket.skipPacket()` 保留 id。
  網路層修正：同一訊息類別在兩端用不同 id 註冊（PacketNotice 0/1）時依 Forge 方式處理。
- 軌道：標記、直線、曲線、分段、道岔可在遊戲中建造並正確渲染（docs/railtest.png、railtest_switch.png；`./gradlew runClient -PrtmRailtest`）。
- y<0（1.12 不存在）：RailMap 方塊 Y 改用 floor；PacketCustom 的 y<=0 判斷改用世界最低高度；座標查找延伸到最低高度。
  決定：`PacketSelectResource` 以 y<0 表示「實體」的約定改用專用標記值（Integer.MIN_VALUE），因為 1.20 方塊可在 y<0。
- 道碴 NBT 寫 1.12 方塊名 + meta，經 `LegacyBlocks` 解析（1.12 snow 方塊 vs 1.20 snow 層的歧義），舊世界資料可原樣讀取。
- **已採用 KaizPatchX 修正（使用者決定 2026-11-11）**：原 AppleExtended `createSectionedRail` 先放所有 base 再放 core，core 落在前一段 base 上時
  `breakLogicalRail` 刪掉整條軌道。現依 KaizPatchX 27c0295 改為 core 先放、base 後放（與 1.12 AppleExtended 的已知差異）。

## 第 1c 階段：車輛（2026-11-11）
- 東杏 TK5000、內建 223 可放置、渲染（含 render script、駕駛台儀表）、運轉、乘坐、發聲；專用伺服器可生成/存檔/讀檔。
  `-PrtmTraintest`（docs/traintest*.png）、`-PrtmTrainServertest`。軌道順序修正後 `-PrtmRailtest` 重驗通過。
- 實體：rtm:floor/bogie/electric_car/diesel_car/test_car/freight_car/tanker（追蹤範圍 1024、間隔 2 tick，同 1.12）。
- LegacyGL：alpha test 支援全部 glAlphaFunc 模式（8-bit 精度比較）；lightmap 開關旗標。
- 決定：
  - PacketVehicleMovement 的「已移除」標記改 Integer.MIN_VALUE（y<0 合法），同 PacketSelectResource。
  - PacketVehicleMovement 改在 client 主執行緒處理（1.20 的 client world 不允許網路執行緒存取實體，否則會有並行修改崩潰）。
  - `EntityVehiclePart.getVehicle` → `getParentVehicle`（與 1.20 `Entity#getVehicle` 衝突）；腳本仍可用舊名。
- 保留的 1.12 bug：轉向架生成後至少存活 100 tick；區塊重載後 floor 重複；NotifyUntracked 的 "entry not found" 日誌；
  聲音系統數個（hornSoundRange 無效、fixSoundName 不比對無 domain 名稱、名稱表不清除、音量淡出重複套用）。
- 1.12 崩潰改為記錄：座位被生物佔用時右鍵 → 1.12 NPE 崩潰，現僅記錄。
- 待辦：Java class 模型（ModelBase 層，kiha600 與內建轉向架依賴）、下車找空位（1.12 有，未重現）、設置物/貨物/NPC/汽車等實體、
  GUI、ATS（需 ARIS）、電線（集電弓高度）、車內燈光（GL lights）、光照漸層、chunk loader 存檔。

## KaizPatchX / AppleExtended 行為選擇（使用者逐項決定 2026-11-11，全域套用）
調查：`docs/kaizpatchx-compat-survey.md`。K = KaizPatchX、A = AppleExtended。
| # | 項目 | 採用 |
|---|---|---|
| 1 | JSON `offset` 套用到號誌/機械 | A（號誌、機械也套用；使用者 2026-11-11 由 K 改為 A） |
| 2 | 對準時 outline pass 253、燈光/方向幕所在 pass | K（燈光、方向幕在主 pass；不傳 253 給腳本） |
| 3 | 車體搖晃、逐節光照漸層、車輛 Y 偏移 | K（無） |
| 4 | 軌道 renderRailStatic | K（display list 快取、分段全域索引、max(length*2, minimumSplit) 取樣） |
| 5 | useCustomColor 染色 | A |
| 6 | 號誌旋轉/縮放順序 | A |
| 7 | 座位 | 先 `seatPosF`，沒有才 `slotPos`，再沒有才舊 `seatPos` |
| 8 | `vibration` | K（無效果） |
| 9 | `collisionParts` | A（生效） |
| 10 | 號誌值 -1 | K（-1..127） |
| 11 | SoundUpdaterTrain 細節（ATS 鈴只在控制車等） | K |
另外不衝突的補齊項目一律加入：K 專屬聲音欄位、getModelSet 等舊 API、VecHelper、Loader.isModLoaded("fix-rtm")=true。
世界資料差異（Transponder、坡道軌道、markerStraight/Void、TEConnector、DataMap Namespace/List）於第 4 項世界轉換處理。
- 實作備註（KaizPatchX 行為代理，2026-11-11）：
  - 第 3 項保留 `getVehicleYOffset`：K 的列車 posY 已含 TRAIN_HEIGHT、A 沒有，移除會讓列車下沉 1.19 格；保留才與 K 畫面一致。
  - 第 2 項：`PartsRenderer.shouldRenderOutline` 恆為 false（號誌/機械的 ModelObject 一併適用），ActionParts 的高亮在 LIGHT pass 畫（同 K）。
  - 第 4 項：腳本錯誤拋出 "On init script : <name>"，與 K 一樣會讓客戶端崩潰。
  - `sound_Reversal` 只在有設定時播放（K 會退回撥桿聲；照 K 會改變 1.12 包的行為，故不採用）。
  - `Loader.isModLoaded`：`fix-rtm` 與 `appleextended` 皆回傳 true（本移植以 AppleExtended 為基礎，SRBX 走其 AE 分支，所需類別已移植）。
  - `setGettingPower` 不存 NBT（同 A）；StopMarkerLED 每 tick 校正，重開後即恢復。
  - Keyboard 替身補上 `getKeyName` / `getKeyIndex`（NGTOBuilder 用 39 次）。

## 第 2 段：號誌、電線、設置物（2026-11-11）
- `-PrtmSignaltest`：列車經過偵測器 → 兩個號誌（LiPackS shokuto3、內建 3color）0→1→5；集電弓讀實際電線高度；
  ATC、車檔、平交道遮斷桿、探照燈（通電後方塊亮度 0→15）。docs/signaltest_*.png。`-PrtmTrainServertest` 含號誌鏈與架空線存讀檔。
- 已移植：電線網路（Connection、ElectricalWiring/ConnectorBase/Connector、DummyEW、WireManager）、ATC/偵測器/車檔實體與放置、
  PacketWire/PacketSignalConverter、無線轉換器 chunk loader、PermissionManager 的 EDIT_ORNAMENT 檢查、各類渲染。
- 移植決定：
  - 已載入的配線 TE 用每個 Level 的集合追蹤（1.20 沒有全域 TE 清單）；同理標記方塊。
  - Dummy 配線 TE 借用絕緣子的 BlockEntity 型別（1.20 拒絕未註冊型別）。
  - TE 驅動亮度用 `light` 方塊狀態屬性，每次變化一次方塊更新；隨機亮度看板（-16）可能接近每 tick 更新。
  - BE renderer adapter 跑 pass 0 與 pass 1（pass 1 開 blend、不寫深度，同 1.12）。
  - chunk loader ticket 隨每個 Level 存檔（data/rtm_chunk_tickets.dat，RTMChunkTicketData），載入時同 Forge 1.12 交還 loader
    （ENTITY 票等實體載入，找不到即丟棄；不會存檔的實體＝轉向架的票不存）；有 RTM 票時世界不因無玩家 300 tick 後停止實體更新
    （Forge 持久區塊行為）。每張票用獨立的 1.20 ticket key（列車與轉向架不再共用、互相解除）。測試：-PrtmTickettest（跑兩次）。
- 保留的 1.12 bug：新接線的號誌在偵測器狀態改變前維持 0；WireManager 不會因方塊破壞/卸載移除電線；WireManager 在單人時
  伺服器與客戶端執行緒共用未同步的 map；RenderSignal 把方塊方向當 partialTicks 傳給底座 TE renderer；TileEntityLight 丟棄旋轉後法線；
  設置物破壞音不會播；移除的無線轉換器留在頻道表。
- 待觀察：兩個相鄰新標記偶爾建軌失敗（"no suitable switch type"）。可能是測試場景殘留標記被當成道岔；搜尋結果排序用
  hashCode 相減（AppleExtended 原寫法）順序不固定。尚未判定為移植問題。
- 內建 223 的集電弓頭距電線約 0.8 格：模型比 config 的 pantoPos 短約 1 格，屬內建內容本身（1.12 相同）。
- TODO：Connector/ElectricalWiring/Signal/SignalConverter/Speaker/TicketVendor/設置物的 GUI、售票機物品欄、號誌下方原版 BE（箱子等）不繪製、
  PacketMovingMachine/MoveMM、ARIS 版 ATS。

## ATSAssistMod（使用者指示 2026-11-11）
- 不包含、不模擬 ATSAssistMod（`jp.kaiz.atsassistmod.*`）；先前加的 `getTCC` 替身已移除。
- 需要為 ATSAssistMod 另外適配的追加包（E233 and E133_v3.96、E133-NL、10010型_TIMS試作的相關部分等）不列入測試；
  其行為等同於在未裝 ATSAssistMod 的 1.7.10 伺服器上執行。
- 之後（第 5 項，2→3→1→4 完成後）：把 ATSAssistMod（github.com/Kai-Z-JP/ATSAssistMod，GPL-3.0；另有 C-TREC 的 1.12.2 非官方移植可參考）
  移植為**獨立的** Fabric 模組（依賴本移植、不併入 RTM 本體），完成後再把依賴它的包納入測試。

## 第 3 段：GUI（2026-11-11）
- `-PrtmGuitest` 12 項全 PASS（伺服器端確認效果），docs/guitest_*.png：模型選擇（列車/號誌/軌道、3D 預覽）、駕駛面板
  （物品欄/設定/機能、customButtons → DataMap）、標記、號誌轉換器、看板、材質選擇、貨車物品欄、售票機、喇叭、車站、偏移 GUI、
  車內 HUD、腳本 GuiScreen（SRBX 式 Java.extend）。專用伺服器 0 錯誤、不載入客戶端類別。
- 相容層 `jp.ngt.rtm.compat.gui`：GuiScreen→Screen、GuiContainer→AbstractContainerScreen（共用 LegacyScreen），
  drawScreen 等在 LegacyGL 區段內執行；LWJGL2 式輸入事件；GuiButton/GuiTextField/FontRenderer/RenderItem 等替身；
  1.12 版面貼圖（widgets/tabs/stats_icons）由 1.20 sprite 每次重載重組；openGui 路由同 FML（IGuiHandler、id 同 1.12、`rtm:open_gui`）；
  GL_SELECT 以 CPU 模擬（標記錨點拖曳可用）。腳本別名：GuiScreen、GuiButton、FontRenderer、GlStateManager（22 方法）等。
- 修正：JS 數字轉 int 用 ToInt32 規則（`0xC0…` 顏色不再被截斷）。
- 決定：Swing 視窗（載入進度/顏色/DataMap/字型）照 1.12 只用 Swing、不做備援。1.20 client Main 會無條件設 java.awt.headless=true，
  且 AWT 快取第一次 isHeadless() 結果 → 在 RTMCore.onInitialize 最前面改回 false（macOS 除外，AWT 與 GLFW 主執行緒不相容）；
  關閉容器時手持物品依 1.20 放回物品欄（原版容器行為，非 RTM 邏輯）。
- 偏離：預設 transferStackInSlot 回傳 EMPTY（1.12 會無限迴圈）；物品欄鍵只在按下瞬間送出。
- 保留的 1.12 bug：模型選擇 "cansel" 按鈕在畫面外、`Inventory_FreightCar` 未翻譯、自訂按鈕文字溢出／空陣列 "Out of range"、
  InventoryVendor remove 無效；transferStackInSlot 回傳 null（1.12 NPE）改記錄略過。
- TODO：工作台（RecipeManager）、移動機械、油漆工具、裝飾方塊、NPC/Motorman、貨櫃、相機、砲台 HUD、瞄準鏡/NVD、MacroRecorder、
  AppleConfig GUI、MCTE、ARTPE/ARSE；選擇模式下顯示清單幾何不繪製也不參與命中。
- K/A GUI 差異：待使用者逐項決定。
- **GUI 的 K/A 選擇（使用者逐項決定 2026-11-11）**：1 駕駛面板 K；2 按鍵 K（集電弓鍵、終點前後鍵、跳躍＋A/D 開門）；
  3 模型選擇 K（不分大小寫搜尋、鍵盤捲動、固定預覽角度、軌道/標記物品設定畫面）；4 標記 GUI K（無 Line Script 欄）；
  5 材質選擇 K（顯示名稱、選完關閉）；6 車站 K（寬/高/深欄）；7 喇叭 A；8 售票機 K（價格畫面）→ 2026-11-14 改為 A（見文末「售票機 GUI 改為 AppleExtended 行為」）；9 車內 HUD K；
  10 偏移 GUI A；11 K 專屬 GUI（DataForm、設定畫面）加入。

## 第 1 項：class 模型與 NGTO（2026-11-11）
- `-PrtmModeltest`（docs/modeltest_*.png）：kiha600、標準 class 轉向架、礦車、BigChest、cross seat、missing 模型、
  NGTO 列車（モ1600）、NGTZ（含 render script）、NGTOBuilder2.3.1 的樹/花草、NGT-100/SteveCar/musashi。
- 相容層 `jp.ngt.ngtlib.renderer.compat.model`：1.12 ModelBase/ModelRenderer/ModelBox/TexturedQuad 等（1.12 頂點順序、box UV、
  鏡像、Z→Y→X 旋轉；renderWithRotation 保留 1.12 的 Y→X→Z）；每個 renderer 的 display list = 一個 static mesh。`remap.sed` 已加模型類別對應。
- 包內 `.class` 模型：AppleExtended 只載入 4 個內建；不做通用載入（1.7.10 編譯的類別本來也無法在 1.20 執行）。
- NGTO 方塊：調色盤存 1.12 名稱+meta → `minecraft:` 經 LegacyBlocks、其他 mod 名稱經 1.20 註冊表＋1.12 meta 規則、數字 id 經 byId；
  未知名稱 → air（同 1.12）。鄰接相依形狀（柵欄、玻璃片、樓梯、門/雙格植物）依結構重算；光照依 1.12 規則（全亮）。
- `ModelSetContainer` 改在 client 建模型。
- 決定：MCTE 需要移植（NGTO Builder v1.x 的 render_Liner.js 依賴 MCTE，缺少時模型載入崩潰）→ 提前與第 4 項並行。
  BigChest：1.15 起原版箱子貼圖排列改變 → 執行時重排成 1.12 排列（TODO，貨櫃尚不能生成）。
- 已知限制：NGTO 內的方塊實體掛在真實 client world（1.20 無法建立假 Level），雙箱子可見差異。
- 保留的 1.12 bug：NGTO 第一幀不顯示；已載入 NGTO 清單無上限（K 上限 256，僅效能）且 hashCode 近乎常數；南北向光照取上方方塊；
  sculpture 模式面檢查多一格；box 模型只以第一次的 scale 編譯；NGTZ 大小框只取最後一個部件。
- TODO：NGTO 內存的實體不生成；`NGTObject.toTemplate` 回傳空；`TileEntityCustom.setPos` 到其他位置；方塊渲染失敗只記錄一次。
- 待觀察：複製來的世界第一次跑時，傳送後約 10 tick 內放標記偶爾建軌失敗（改動前就有，重跑通過）。
- **GUI K 版完成（2026-11-11）**：11 項全部實作，`-PrtmGuitest` 36 項全過（docs/guitest_k_*.png）。新封包（RTM 頻道接在舊 id 後）：
  PacketRailItemSettings 21、PacketMarkerItemSettings 22、PacketStationData 23、PacketDataForm 24；新 GUI id 在 `KaizGuiIds`。
  車站同時寫 `station_name` 與 `StationName` + Width/Height/Depth（舊資料預設 8/3/8）；DataMap 加 List 型別。
  `config/rtm.cfg` 以 Forge 格式讀寫（第二個 main entrypoint `RTMConfig`）；K 的設定畫面經 Mod Menu 開啟（列出 1.12 RTM.cfg 項目）。
  Swing 實測：client 端 isHeadless()=false，讀包進度視窗、DataMap 編輯器、顏色選擇、看板字型清單皆可開啟。
  與 K 的細節：套用軌道設定時 AutoSplit 重設為 true（同 K）；shift 點道碴只顯示一次（K 會無限遞迴）；新按鍵名無翻譯（同 K）；
  notDisplayCab 時腳本 renderGui 仍執行。

## 新增 K/A 決定（使用者 2026-11-11）
- 設置物（TileEntityPlaceable 系）的變換順序 = K：offset 在依方塊朝向旋轉之後套用，旋轉 Rz·Rx·Ry。（JSON config `offset` 仍為 A，見第 1 項。）
- 編成重建 = K：讀檔時找不到所屬編成（或 EntryPos ≥ Size）→ 依列車記錄的 FormationSize 重建，而非變成單節新編成。

## 建置與整合（2026-11-11）
- Mod Menu 必須 `modCompileOnly(...) { transitive = false }`：否則它帶入的 fabric-api 模組讓 Loom 不再套用 Fabric API 的
  transitive access wideners（BlockEntitySupplier、BlockEntityRenderers.register 等變成無法存取）。
- 第 4 項轉換器 WIP（`wip/world-converter`）已合併（1e3a4ec）；自創二代目副本：RTM 方塊/BE/實體數量與 1.7.10 原檔一致。
- MCTE 已在 master（a11e9c3）。選取高度決定（使用者 2026-11-11）：1.12 以 y ≤ 0 表示「無選取」，改為以 1.20 世界底部為界
  （可選取/編輯負高度區域）。

## 修補（2026-11-11）
- **GL11 常數（重大）**：Nashorn 只看得到類別自身宣告的 static 成員，compat `GL11` 繼承 LWJGL GL11 的常數對腳本不可見，
  `GL11.GL_*` 全是 undefined→0（glEnable/glDisable(0) 約 2 萬筆 GL_INVALID_ENUM；BasicWire 以 mode 0 繪製→號誌接線不可見）。
  現在 compat GL11 重新宣告全部 528 個常數（`tools/GenGL11Constants.java`）；core profile 不支援的 enable 能力與查詢參數存於 LegacyGL 狀態；
  補 glTexParameteri / glGetTexEnvi / glGetFloat(pname)。各測試 GL debug 訊息 0。**同理：腳本可見的 shim 類別不能只靠繼承提供 static 成員。**
- 電線接點 = K 的 updateWirePos（安裝面旋轉→X(pitch)→Y(yaw)→Z(roll)→offset，不套 scale；每次讀 NBT 後重算）。
  K 本身的限制照搬：有 pitch/roll/scale 時線頭偏離模型。
- MCTE：補 ItemStack.func_77978_p / NBTTagCompound.func_74764_b（`jp.ngt.mcte.MCTEScriptMembers`）；`-PrtmMctetest` 26/26；
  負高度選取依決定改為世界底部。undo = K（使用者 2026-11-11）：寫回方塊時同步 client（1.12 不同步，client 殘留已撤銷方塊）。
- **模型包 construct 競態／專用伺服器啟動卡住（2026-11-11）**：fixRTM 以執行緒池平行 construct，`ModelPackManager` 的
  resourceCache / scriptCache / modelCache 是 HashMap，擴容中 `containsKey` 成立但 `get` 回 null → `getResource` 回 null →
  `FIXFileLoader.getInputStream` NPE（BR2000 等，偶發）。改 ConcurrentHashMap，`RTMClassModels.getModel` 加 synchronized
  （1.12 AppleExtended 有同一競態；非行為變更）。construct 失敗照 1.12 fixRTM：交出 crash report、modelConstructed 維持 false；
  但 port 的專用伺服器在載入世界前等待模型（1.12 是下一個 tick 才 crash），所以等待迴圈改為重拋該 crash
  （存 crash-reports 後停止，世界未載入／未轉換），並記錄「N of M model sets failed to construct」；
  載入執行緒放棄等待，免得非 daemon 執行緒讓 JVM 不結束（1.12 專用伺服器靠 System.exit）。
  驗證：166 包 `-PrtmAutostop` 8/8 完成（修改前 8 次也未重現，屬偶發）；故意壞包 → crash report、程序結束。

## 第 4 項：舊世界轉換結果（2026-11-11，3d4b08f）
- 四個世界副本：RTM 方塊實體/實體數量與原檔一致（Niura 10 種、自撞 23 種、台中 1.12.2 全部、東杏 27 種）。
  東杏載入後少 31 個（26 軌道底座+核心於 -367 23 -218 `baru1067mm_pit`（在指令方塊上）、閘機 -2255 37 2754、平交道 463 44 -5875 / -5755），原因待查。
- 修正：未對應的數字 id 移除（不再被原版依數字誤讀：東杏 165→黏液塊、21 萬地獄方塊→半磚/柵欄門）；MCTE → `mcte:`；
  專用伺服器等追加包讀完才載入世界（否則 13 個看板 NPE 被丟）；模型建構中開世界改為等待；Java 17 下非 UTF-8 檔名 zip 以 MS932 重試；
  fixRTM dummy model set 移植。腳本別名：AxisAlignedBB、func_177228_b、Vec3/Vec3d、EnumFacing、EnumDyeColor 等約 90 個成員。
- 其他模組方塊（docs/world-conversion/other-mod-content_*.tsv）：UpToDate（Niura 3.7 億、自撞 9.1 億、東杏 1430 萬）→ 對照到 1.20.4 原版（進行中）；
  chisel 與 asphaltmod **轉成空氣**（數量過大，使用者 2026-11-11 改變決定；做成資料驅動規則，日後可改；**2026-11-30 起改為佔位**，見「其他模組內容只保留佔位」）；
  其餘模組（oe、h10bm、stationsMod/eki、ForgeMultipart、C&B、ATSAssistMod、未對應數字 id）**保留為佔位方塊**
  （使用者決定 2026-11-11）：佔位方塊不帶 BE，原始資料按區域另存，可日後還原（ATSAssistMod 移植後自動還原）。
- 不支援資料：Transponder、installedObject meta 24、坡道軌道、markerStraight/Void 在四個世界皆 0；佔位：子彈（自撞 4、東杏 197）、
  東杏汽車 7（建設用載具）與飛機 2、台中 NPC 5；東杏孤立轉向架 10 丟棄。
- 東杏世界需要自撞地圖 mods 裡的 `MhnElecSoundlib` 才能啟動（東杏伺服器 mods 中沒有）。
- 東杏世界的驗證延後到「完全移植」後的總體檢驗（使用者 2026-11-11）；在那之前只用 Niura / 自撞 / 台中副本測試。
- `-PrtmWorldshot -PrtmWorldshotF3 -PrtmWorld=<save>`：保留 HUD 並開 F3（證明 1.20.4/Fabric）；鏡頭自動找空曠視點。台中捷運 F3 截圖：docs/f3/。
- 轉換器待修：1.12 的 `data/map_*.dat`（地圖物品）讀取失敗 "Invalid map dimension: null"（資料檔沒加 DataVersion，原版未升級）。
- 台中捷運發車標腳本 `[EditableDepSign] File Not Found`：使用者確認是測試環境沒有提供其 JSON 設定檔所致，不是移植問題，不處理。

## 排定：渲染效能對照測試（使用者要求 2026-11-11；UpToDate 對照表完成後執行）
- 1.12.2 端：AppleExtended 開發環境（`..\AppleExtended`，runClient），未轉換的台中捷運原始世界**副本**＋台中 mods 的包。
- 1.20.4 端：**正式 jar**（含 MojmapIndex 反射後備的成本）＋轉換後副本＋同一組包。
- 相同條件：同位置/視角、同解析度與視距、關垂直同步；有列車／無列車兩種情境；量平均 fps、1% low、frame time。
- 若差距來自 LegacyGL 每網格繪製或腳本反射呼叫 → 優化（合併網格繪製、為腳本常用方法建立快取呼叫路徑），且不得改變行為。
- 原版 bug 修補（使用者同意 2026-11-11）：1.20.4 `IOWorker#loadAsync` 對尚未寫入的 pendingStore 直接回傳同一份 tag，
  與 IO 執行緒寫檔並行修改時造成 CME / 區塊損壞（EOFException → 區塊重新生成）。以 IOWorkerMixin 改為回傳複本
  （`ChunkStorage#upgradeChunkTag` 對任何區塊都會 put/remove `__context`；Mojang 後續版本同樣改成複本）。其餘原版行為不變。
  驗證（自撞地圖新副本、`-PrtmWorldtest -PrtmWorldtestAll`、203384 區塊）：修補 2 輪 store/read 失敗皆 0；
  同時並行的未修補對照 1 次（CME → 同區塊 EOF），先前未修補 3 輪為 5 / 11 / 0 次（偶發）。

## 合併（2026-11-11 晚）
- IOWorkerMixin（09a0a9a，另開對話）：只在 loadAsync 讀到 pending store 時回傳複本；已檢查。
- 裝飾物渲染（wip/ornament → 31a2fd3）：RenderOrnament（日光燈、管線、鷹架、鷹架樓梯、架線柱 linepole/framework、植物）、
  RenderSignBoard（含 FontImage 的 AWT 文字繪製與貼圖上傳）、RenderRailroadSign、RenderFlag、RenderPaint；ModelSetOrnament 現在會建模型
  （之前從未建構，這類方塊全部隱形；台中轉換後 3977 個架線柱）。旋轉順序依 K。`-PrtmOrnamenttest`、docs/ornamenttest_*.png、
  docs/f3/taichung_poles_*.png。修正：`ItemWithModel.getModelState` 對 meta≠0 的創造模式物品讀成空 State（顏色 0 → useCustomColor 模型全黑）。
  仍未綁定渲染器：Effect、MovingMachine、Mechanism、Decoration（需 DecorationStore）、Mirror、Converter（A 本身也不畫）。
  TODO：大型 BE 未依 render box 做 culling（大型裝飾物在其區段離開畫面時會消失）。
- UpToDate 對照＋其他模組佔位（wip/legacy-mod-content → 4157aac）：145 種 UpToDate 方塊／476 組（13 億方塊）＋33 物品，
  `docs/world-conversion/uptodate-mapping.tsv`、`-PrtmModcontenttest`；海磷石磚牆 → prismarine_wall（使用者決定），深色海磷石牆維持佔位；
  chisel／asphaltmod 移除（資料驅動規則；2026-11-30 起改為佔位）；其他模組 → `rtm:legacy_block`（無 BE）／`rtm:legacy_air`，原始資料存 `<world>/rtm_legacy/placeholders/`，
  `LegacyPlaceholderStore` 提供查詢/還原；`-PrtmWorldtestAll`：Niura 82k 區塊 202 秒、自撞 203k 區塊 559 秒，數量全部一致。
- 植物裝飾物隨機大小 = A（使用者 2026-11-11）：依 minRandomScale 隨機縮放無腳本的植物模型（K 存值但不套用）。現行即為 A。
- AO 陰影修正（2026-11-11）：1.20 依碰撞形狀決定 AO（整格碰撞的架線柱/鋼骨會在周圍壓出方形陰影），改用 1.12 規則
  `getAmbientOcclusionLightValue`＝material.blocksMovement && isFullCube ? 0.2 : 1.0（LegacyBlockProps.getShadeBrightness，
  BlockCustom／BlockContainerCustom 覆寫）。docs/ao_fix_compare.png。
- 效能對照準備完成（2026-11-11）：`..\RTM_RenderBench`（viewpoints.txt、run_1122.sh、run_1204.sh、packs/、pristine/、results/）。
  1.12.2＝AppleExtended `perf-baseline` 分支（4977105，以 reobf jar 直接啟動，因為 dev 名稱下包腳本的 SRG 呼叫會崩）；
  1.20.4＝正式 remapJar＋免啟動器 Fabric 0.15.11 client（`jp.ngt.rtm.client.bench`、`-PrtmBench`）。
  6 個視點（台中捷運：車站外、捷運高架車站、機廠道岔約 2.9 萬軌道格、台鐵架空線號誌、月台內、月台內＋2 輛列車），1920x1080、視距 12、
  無垂直同步/上限、10G heap 同 G1 參數。正式量測（無其他工作時）：`BUILD=1 ./run_1204.sh measure r1 && ./run_1122.sh measure r1`，再跑 r2/r3 並交替先後。
  可比性限制：Java 8 vs 17、LWJGL2 vs 3、原版渲染器不同；EkiMod/C&B/ForgeMultipart 在 1.20.4 為佔位方塊、1.12 端缺；BE 數量約差 5%。
- 設定畫面標示需重開項目（使用者要求 2026-11-11，port 追加）：Property#setRequiresMcRestart（use ServerModelPack、do smoothing、version check、
  mirror texture size / render frequency），名稱後紅色 *、畫面下方說明列，Done 時若改到這些項目跳出 toast（zh_tw/ja_jp/en_us）。
  其餘項目按 Done 後立即生效（RTMConfig.syncConfig）。
- GUI 測試的「駕駛面板車門按鈕」檢查偶發失敗（按下後隔一步就檢查伺服器狀態，時間差）；重跑 36/36 通過。

## 第 5 項 ATSAssistMod（2026-11-11，獨立模組 `..\ATSAssistMod_Fabric1204`，ad3b1ce）
- 移植 1.8.0-rc.2（與伺服器上的 SNAPSHOT jar 類別一致）；modid `atsassistmod`，依賴 `rtm`；GPL-3.0、保留 Kaiz_JP 署名。
  jar：`ATSAssistMod_Fabric1204/build/libs/ATSAssistMod-1.8.0-rc.2-fabric1204.jar`（對 RTM 46bda46 建置）。
- 全部功能：地上子 14 種、IFTTT、車站廣播、保安裝置選擇、DataMap 編輯器；ATC/TASC/ATO/保安（ATACS、R-ATS、Rn-ATS、構內）；16 個封包同 id；
  `jp.kaiz.atsassistmod.api` 不變（E233 的 getTCC/isTASC 腳本可用）。
- 舊世界還原：用 RTM 佔位方塊存檔 API 在區塊載入時還原方塊與 TE（自撞副本 107/107 一致）；玩家物品欄的佔位物品也還原（箱子內的尚未）。
- 測試：專用伺服器 26/26、客戶端 E233 21/21（ATO、構內 25km/h、ATC 30km/h 自動煞車、TASC 停車誤差 0.10 m）。docs/atsatest_*.png（在該 repo）。
- 偏離／待決定：封包處理改在遊戲執行緒（1.20 不允許網路執行緒改世界）；列車控制器每 tick 執行兩次（同 1.7.10）；VoiceText 無位置音效；
  IFTTT SetBlock 舊數字 id 無對應時不放置；保安畫面缺「隱藏 HUD」核取框；**原版行為保留（使用者 2026-11-11 決定保留）**：任何客戶端可用封包把任意位置設成地上子、IFTTT JS 在伺服器執行。
- 回報的 RTM bug：「10010型_TIMS試作」缺零件名稱 → ActionParts.setupOutlineModel NPE 讓全部模型載入失敗（已修正，見下方「alpha 修補」）。

## 其餘實體（wip/entities → 3f33893，2026-11-11）
- 汽車/船/飛機/台車/升降機（item_vehicle 0–4）、移動機械（mmbb、PacketMovingMachine/MoveMM）、機構模擬、槍砲（子彈、彈匣、瞄準鏡/夜視）、
  貨物（貨櫃含物品欄、砲台、tie）、流體、NPC/司機（AI、選單、GUI、/trec、/npc、巨集錄製）。id `rtm:<1.12 名>`，NBT 同 1.12。
- `-PrtmEntitytest` 103/0（docs/entitytest_*.png），`-PrtmEntityServertest` 兩輪 20/0、41/0；回歸通過。
- K/A 差異：使用者 2026-11-11 決定全部採 A（1.12），以下 K 行為不採用：K 對載具/NPC/貨櫃/砲台存 ModelName；K 的 NPC 死亡掉落物品（A 不掉）；K 的槍每發都要換彈匣；
  K 的 NPC EntityData、子彈 inData。
- 模型建構失敗略過（使用者 2026-11-11 決定保留）：`PackLoadReport.failedModel` 記錄，載入完成時在 log 依追加包分組列出完整清單（「RTM 列車包載入不完全 / model packs loaded incompletely」區塊，含模型名、類型、json 路徑、原因），開遊戲後第一次進入世界時聊天欄提示一次（`rtm.packload.incomplete`）。log 用系統預設編碼（原版 Java 17 行為）。JSON 登錄階段的錯誤仍照 1.12 整個停止。
- 偏離 1.12（使用者 2026-11-11 決定保留）：升降機的伺服器碰撞箱固定在升降機位置（1.12 會漂走，在 1.20 會導致無法使用）。
- 轉換器已補 1.7.10 實體 id（13db3f4，尚未實測）；TODO：子彈 inTile 數字 id、已轉換世界中這些實體的佔位物件還原。

## alpha 修補：正式版軌道測試失敗、TIMS 包（2026-11-11）
- 正式 jar「標記不變軌道」查明**不是名稱對應問題**：正式 jar 在全新/重跑/玩家存在遠處的世界上皆可建軌。原因是 traintest 的時序假設：
  測試世界存檔的玩家在 (452,-57,322)，傳送到 base 後區塊要 6–15 tick 才開始 tick 方塊實體、載入實體；舊測試傳送後 10 tick 就放標記、
  5 tick 後啟動 → 標記 TE 還沒 tick（RailPosition 為 null，同 1.12 語意）→ rail 0 找不到標記，rail 1 時 4 個標記都在 → 「沒有適合的分岐」；
  舊列車在清場後才載入，擋住新列車。正式版較慢所以較容易踩到。
  - 修正：`SelfTestGate`（客戶端 tick 驅動測試等待伺服器端條件）：traintest 先等區域 tick+實體載入再清場，放標記後等標記 tick 過再啟動；
    失敗時列出附近標記的 RailPosition 狀態。Rail/Model/Signal/Gui 測試仍是固定 tick 間隔（同樣風險，目前通過）。
  - 全面搜尋同類正式環境問題（字串反射 MC 成員、Class.forName MC 類別、類別名稱邏輯、未 remap 的覆寫、mixin remap=false）：
    無新發現（TileEntityMarker clearRemoved/setRemoved 在正式 jar 已正確 remap 為 method_10996/method_11012）。
- 「10010型_TIMS試作」：共用腳本 `ActionParts(..., "panel_2-1")`，此物件只在 Tc 模型。**1.12 AppleExtended 同樣 NPE 且整個模型載入無法完成**。
  - 偏離 1.12：`ActionParts` 採 KaizPatchX b5ee8c0 行為（缺少的物件不建外框、記錄 error，該零件在此模型無法點選）。
  - 偏離 1.12（使用者要求：一個壞包不能讓其他包失敗）：模型組建構失敗時記錄錯誤（/rtm packs）並移除該模型組（查找得到 dummy，同未安裝），
    其餘照常完成載入；1.12 是 crash report 且載入永遠不完成。兩種建構執行緒（fixRTM / UseOriginal）都適用。
  - 注意：TIMS 包需要 `MugenTrainSoundLib.zip`（缺少時該 4 個模型被略過並記錄，其他包不受影響）。

## 大型模型裁切（wip/be-culling → 892bf81，使用者同意 4 項偏離 2026-11-11）
- `BlockEntityCulling`（TESR adapter）：1.12 距離判斷 → 以 `WorldRenderEvents.AFTER_SETUP` 取得的 Frustum 測渲染範圍；範圍超出原點 16³ 區段者
  `shouldRenderOffScreen`；範圍快取在 TileEntityCustom（每 20 tick 與 load 時重算）；全域 BE 每幀只畫一次（1.20 原本畫兩次）。
  `-Drtm.cullmode=1.12` 可切回 1.12 規則。
- 偏離 1.12（皆經使用者同意）：(1) 機械/裝飾物原本只在原點區段可見時畫（Forge RenderGlobal:716-736）→ 範圍超出區段者改全域；
  (2) TileEntityLight 無限範圍忽略 renderAABB → 用模型範圍；(3) Machine/CrossingGate/Ornament 範圍未旋轉縮放偏移 → 依實際渲染變換、含模型幾何；
  (4) 全域 BE 不重複繪製。
- 調查：`tools/RenderBoxSurvey.java` → `docs/render-box-survey.tsv`（7050 設定；包只用 renderAABB；98 個 >16 格多為月台門）。
- 效能（粗測）：機廠道岔 20.3→30.8 fps；台鐵架空線 297→325 fps。
- TODO：號誌/門型架依模型大小算範圍；腳本動畫部件的邊界餘裕；全域 BE 的遮蔽判斷。

## 使用者實測回報（2026-11-11 晚）
- Prism 實例（98 個模組，含 Sodium/Iris/Indium/Lithium/MTR 4/JCM/ANTE）啟動崩潰：`resourcepackupdater-2.0.1` 的 MinecraftMixin 找不到
  `reloadResourcePacks(Z)`（1.20.3 起改成 `(Z, GameLoadCookie)`），該 jar 只支援到 1.20.2，與 RTM 無關。
- **Lithium 啟動崩潰（已修正）**：Lithium 0.12.1 的 `entity.collisions.movement.EntityMixin` 先 @Redirect 了 `Entity#collide` 的 `getEntityCollisions`，
  RTM 的 `EntityCollisionMixin` 被略過；rtm.mixins.json 是 `defaultRequire: 1`，所以略過就是致命錯誤（客戶端與專用伺服器都會崩潰；第一次回報被 resourcepackupdater 先擋住）。
  修正：`EntityCollisionMixin` 加 `require = 0`；新增 `LithiumEntityCollisionsMixin`（@Pseudo，目標 `LithiumEntityCollisions$1$1#computeNext*`，
  從 `canCollideWith` 起的 slice 把 `getBoundingBox()` 換成 1.12 碰撞框，不動移動實體自己的世界邊界檢查）。Lithium 也用同一個迭代器做 hard-entity 檢查，
  因此有 Lithium 時那裡也用 1.12 碰撞框（與 1.12 的 getCollisionBoxes 一致）。由另一個 session 分析，本 session 套用並驗證：refmap 映射成
  method_30949/method_5829；正式 jar＋Lithium 專用伺服器啟動正常，`-Dmixin.debug.export` 確認 redirect 套在 canCollideWith 之後那次。
- 使用者整包（154 個模組：Sodium/Iris/Indium/Lithium/MTR 4/JCM/ANTE/yuushya…，用 Prism 的函式庫與 Loader 0.20.1、FLK 1.14.2）正式版客戶端 traintest：
  模型 0 錯誤，列車放置/運轉/乘坐正常，Sodium 下渲染正常。20 個「ogg does not exist」是追加包 sounds.json 路徑寫錯（與 1.12 同）。
- 語言：新增 zh_cn（載入失敗提示、設定畫面），現有 en_us / zh_tw / ja_jp / zh_cn。

## 半透明（AlphaBlend）pass 1 的繪製時機（2026-11-12，wip/alphablend）
- 使用者回報（TR-EMU800）：車底假陰影（alpha1 / mat2，AlphaBlend）下方的軌道消失；車窗後方的月台門等 BE 也看不到（窗內變成天空色）。
- 原因：1.12 Forge 的順序是 實心/cutout 地形 → renderEntities pass 0（weatherEffects＝RTM 車輛、實體、TESR）→ 粒子 → 半透明地形 →
  renderEntities pass 1（同順序；blend SRC_ALPHA/ONE_MINUS_SRC_ALPHA、alpha GREATER 0.1、**不寫深度**，EntityRenderer#renderWorldPass 1450-1466；
  1.7.10 也一樣不寫深度）。移植版在每個 render 呼叫裡緊接 pass 0 跑 pass 1，而 1.20.4 先畫實體再畫 BE ⇒ 車輛的 pass 1 畫在軌道 BER 之前；
  而且 `RenderVehicleBase` 的 pass 1 還開著深度寫入（`beginLegacyEntityState` 是 pass 0 狀態）⇒ 半透明面寫進深度，之後的軌道/BE/半透明地形全被擋掉。
  BE 轉接器（TileEntitySpecialRenderer）與 LegacyEntityRenderer 的 pass 1 不寫深度，但同樣畫得太早（在後畫的 BE 與半透明地形之前）。
- 修正：`ngtlib.renderer.compat.LegacyTranslucentPass`。各轉接器在自己的 render 呼叫只畫 pass 0，pass 1 交給 `renderOrDefer`：繪製世界期間排入佇列，
  在 Fabric `WorldRenderEvents.AFTER_TRANSLUCENT`（BE、半透明地形、粒子之後，雲之前＝1.12 pass 1 的位置）依 1.12 順序 GLOBAL（車輛、台車）→ ENTITY → BLOCK_ENTITY 畫；
  世界繪製之外（GUI/物品預覽）立即畫。每筆保存自己的相機 pose 與 packedLight，用 1.12 pass 1 的 GL 狀態開始。
  使用處：RenderVehicleBase、RenderTrolley、LegacyEntityRenderer、TileEntitySpecialRenderer（Ornament/Machine/Signal/Wire/Mechanism/MovingMachine/Paint…皆經它）。
- 與 1.12 的差異（port:）：1.12 在 pass 1 的各呼叫之間只重設 lightmap 與顏色（TESR 另開 item lighting），其餘 GL 狀態會從前一個渲染器漏過來
  （例：車輛 renderLightEffect、PartsRenderer.renderLightEffect、RenderPaint 結尾 glDepthMask(true) ⇒ 之後的 pass 1 全部寫深度）；移植版每筆都從乾淨的 pass 1 狀態開始，
  與既有 pass 0 轉接器的做法一致。
- 未變：K 的 pass 分配（車輛燈光/方向幕在主 pass，使用者決定）。Fabulous 畫質下 pass 1 畫進主 framebuffer（與實體相同），未特別處理。
- 驗證：RTM_RenderBench 台中捷運 yuzumi 月台 TR-EMU845_1（使用者的 [RTM] TR-EMU800 Pack.zip），docs/alphablend_front(_crop).png（車頭下方軌道）、
  alphablend_side(_crop).png（車側：車底軌道）、alphablend_side_windows.png（窗後月台門）、alphablend_cab.png（駕駛室；擋風玻璃從內側被背面剔除，1.12 相同）。
  traintest / culltest / ornamenttest 無錯誤、Load errors: 0、截圖與 master 相同（植物大小為隨機）。
- 使用者 2026-11-12 決定：玻璃後面燈光看不見（1.12 在 pass 1 內 depthMask 狀態外洩造成）**不做切換開關**，維持移植版每次呼叫重設 1.12 pass-1 狀態的行為（燈光在半透明後面也看得到）。

## 模型包載入效能（wip/loadperf，2026-11-12）
目標：縮短載入時間、降低記憶體與 CPU，**行為不變**（模型組、幾何、腳本、錯誤清單與原本相同）。

### 量測方式
- 大型包組：RTM_RenderBench/fabric1204/game/mods 的 55 個包（4547 json → 4621 模型組），正式 jar、無啟動器 Fabric 客戶端
  （同 run_1204.sh 的 classpath，私有遊戲目錄 scratchpad/loadbench），G1、-Xms/-Xmx10G（同 bench_common.sh），i7-13700K。
- `-Drtm.loadbench=true`（`jp.ngt.rtm.client.bench.LoadBench`，平常不啟用）：json 登錄完成／模型建構完成／標題畫面的 JVM uptime、
  各執行緒 CPU、full GC 後常駐 heap，`ready` 後由腳本取 `jcmd GC.class_histogram`，再自行結束。
  `-Drtm.loadbench.dump=<file>`：每個模型組一行（類型、名稱、json md5、每個 ModelObject 的模型類別＋整個幾何的 hash＋材質/貼圖），用來比對兩個版本的載入結果。
  `-Drtm.loadbench.timeline=true`：每秒的建構執行緒／整個程序使用核心數。`-Drtm.loadbench.world=true`：quick play 進世界 400 tick 後記錄 heap 並結束。
- **Windows 電源節流（EcoQoS）**：客戶端視窗在背景時，Windows 11 把整個程序排到 E-core，載入慢約一倍（建構期間只用約 7 核）。
  量測一律對自己啟動的那個程序關掉節流（等同前景視窗；scratchpad/loadbench/nothrottle.ps1，只改該程序屬性）。1.12 同樣受影響。
- JFR（`settings=profile`）＋ thread dump 找熱點。

### 基準（b5c336c，2 次）與 1.12
| | 基準 port | 最佳化後 port | 1.12 AE（cache 關 / 開） |
|---|---|---|---|
| Model load time | 24.3 / 26.7 s | 18.7 / 19.5 s | 31.4 s / 20.7 s（節流下 27.6 / 16.1–17.3 s） |
| 建構完成（JVM uptime） | 37.1 / 39.6 s | 30.3 / 34.8 s | （Forge 啟動另計） |
| 標題畫面 | 28.1 / 32.8 s | 23.9 / 29.8 s | |
| 程序 CPU（至建構完成） | 430 / 422 s | 306 / 297 s | 420 s / 274 s |
| 建構執行緒 CPU | 210 / 207 s | 154 / 150 s | |
| 載入執行緒 CPU（json 登錄） | 3.8 / 4.2 s | 0.8 / 0.9 s | |
| 載入後常駐 heap | 5.6 GB | 2.8 GB | 5.3–5.6 GB |
| 載入中 GC 後最大值 | 6.7–7.0 GB | 3.6–3.9 GB | 7.6–8.1 GB |
| -Xmx4G | heap 耗盡（約 100 s 起 full GC 不停，手動停止） | 到標題 18.6 s；台中世界 400 tick 後 3.1 GB | （常駐 >5 GB，同樣不行） |

- 執行緒：fixRTM WorkStealing（= 邏輯核心數 24）不變；程序峰值約 76 個執行緒。
- 固定建構順序（`-Dfixrtm.modelPackLoadSpeed=1`，單執行緒）：基準 90.9 s → 60.7 s，**兩版的模型組 dump（4621 組含幾何 hash）逐位元組相同**。

### 熱點（基準 JFR）
- json 登錄（單執行緒 4–17 s）：每個 json 都重新開 zip 並線性掃描全部 entry 找同檔名。
- 建構 CPU：MQO 解析約 65%（每行的 regex 約 25%、文字編碼判定 7%、Float.parseFloat 8%、頂點法線 10%，其中有一個算完不用的 acos 是 JNI 呼叫，
  thread dump 中 24 個建構執行緒有 8–9 個停在裡面）；Nashorn 編譯/執行約 20%（每個引擎各自編譯、定義類別）。
- Knot 類別查找爭用：importPackage 腳本的未命中查找每次都讓 Knot 掃全部 jar，並以類別名稱鎖序列化（JFR 12–23 s 阻塞）。
- 同一模型檔被並行建構的多個模型組各解析一次（各留一份）：3462 個 MqoModel 中約 350 個是重複。
- 常駐記憶體：MQO 幾何以物件保存（每面約 300 bytes：Face、Vertex[]/TextureCoordinate[]、每個法線一個 Vertex、每個角一個 TextureCoordinate），
  8.3M 面約 3 GB；Nashorn 每個引擎的 PrintWriter 緩衝等約 0.3 GB（[C，1.12 亦同）。

### 變更（各為一個 commit，皆不改行為）
1. e072a7d json 登錄期間每個 zip 只開一次並建立「檔名 → 第一個同名 entry（entry 順序）」索引，即原迴圈會回傳的 entry；登錄 4–17 s → 1–3 s。
2. 8f37935 Nashorn `Context#findClass` 的 `Class.forName` 經 `ScriptClassLookup`：某 loader 找不到的名稱記住，之後直接丟同樣的 ClassNotFoundException
   （Knot 的 code source 固定，找不到的類別之後不會出現）；命中不快取。
3. 6a48b9b / 1207d75 MQO 每行的 `\s+` 摺疊＋trim 與 `V(…)`/`UV(…)`/`M(…)`/物件名 regex 改為等價的字串處理（`ParseText`）。
   `tools/ParseTextCheck.java`：bench＋使用者包全部 5657 個 .mqo 的 9761 萬行（原始與 trim 後）＋300 萬隨機字串（含各種換行字元、控制字元、代理對）0 差異。
4. bf0c790 移除 `Face.calcVertexNormals` 中算完不用的 `v1.getAngle(v2)`（純函式）。
5. 23ae15e 文字編碼判定：bytes 能無錯解碼為 UTF-8 且不含 U+FFFD、至少 10 字元時，原迴圈第一圈就回傳 UTF-8；改為不建 String 直接判定，其他情況照原迴圈。
   `tools/CharsetDetectCheck.java`：99,769 個包內文字檔＋200 萬隨機 byte 字串 0 差異。
6. a214d08 包的 sha1（fixRTM 模型快取用，未移植）改為讀取時才算（啟動時不再讀完 1 GB 的包）。
7. 5d816d2 模型快取：正在載入的模型檔，其他模型組等它完成並取得同一個模型（= 快取命中時本來就拿到的結果）；先載入者失敗時各自重新載入（各自的例外）。
   MqoModel 3462 → 3112，常駐 5.5 → 4.6 GB，建構 CPU −18%。
8. 3f6e784 **MQO 幾何打包**（`PackedGeometry`）：解析完立刻把各 GroupObject.faces 換成 `PackedGeometry.FaceList`，幾何存成 int/short 陣列
   （原物件的 raw float bits / short，共用的物件只存一次）。繪製（GroupObject.render、NGTRenderHelper.renderCustomModelEveryParts、
   BlockEntityCulling 的範圍）直接讀陣列並發出相同的 renderer 呼叫；其他任何用到該 list 的地方（腳本、collisionParts、ActionParts 外框、
   軌道 renderer…）先把那個 group 還原成物件：同類別、同欄位值、同樣的共用關係，之後就是普通 ArrayList（size/isEmpty 不需還原）。
   常駐 4.6 → 2.8 GB，-Xmx4G 可到標題並進世界。
   - 驗證：`-Drtm.packcheck=true` 對 3142 模型 / 40,870 group / 831 萬面比對 renderer 呼叫（全部與逐材質、smooth/flat，共 14.3 億個值）、
     裁切範圍、還原後物件圖（類別、raw 值、一對一共用關係）：0 差異。固定順序 dump 與基準相同（見上）。
   - 迴歸：`runServer -PrtmAutostop`（Load errors 0）、`-PrtmModeltest`、`-PrtmTraintest`（行駛/駕駛/座位正常）、`-PrtmGuitest` 36/0、
     `-PrtmEntitytest`（無實體的 rtmtest 副本）103 PASS / 0 FAIL、`-PrtmOrnamenttest -PrtmReloadtest`（F3+T 重新載入前後的畫面相同，只差雲）。
   - 軌道 renderer（RailPartsRenderer*）逐面讀取，世界中用到的軌道模型會還原成物件（只限用到的型號）；未改軌道檔案。
9. 開發用：bbc8fba / 363fba4 / f117db9（LoadBench、-PrtmReloadtest）、76cf660（`-Dfixrtm.<名稱>=N` 覆寫 fixRTM int 設定預設值，未設定時不變）。

### 載入結果的不定性（基準本身就有）
- 模型快取只以檔名為 key：同一模型檔被 accuracy 不同（LOW/MEDIUM）的模型組使用時，先載入者的精度勝出（1.12 同）。並行建構順序不定，
  所以 dump 中這幾組（yukiSignalATC 系列、ft1 轉向架的 NM-23/chiki7000/koki100…、siki1000 轉向架、NGTOBuilder2 電線）每次執行可能不同，
  基準兩次執行之間也會不同（例：NM-23 的 ft1 在基準第 1 次是 adff…，第 2 次是 20ce…）。固定建構順序時兩版完全相同。

### 未實作（會改變行為，需使用者決定）
- Nashorn：多個模型共用一個 Context（各自 Global）或 fixRTM 的 better-with-nashorn / cache-with-sai，可省下每個引擎的重新編譯與類別定義（建構 CPU 約 20%、JVM 類別定義鎖）；
  引擎/Context 身分與快取語意不同。
- fixRTM 多邊形模型磁碟快取（1.12 預設開，1.12 cache 開 16–21 s / 關 28–31 s）：快取模型的 getType/檔名與解析結果不同，且需 1.5 GB 磁碟。
- 以值共用 TextureCoordinate / 法線 Vertex：VoxelUtil 以 identity 比較 UV、Vertex 可變，結果會變。
- 繪製上傳後丟棄幾何：碰撞、外框、腳本、重新載入都還會讀，所以改採上面的可還原打包。
- RTM 自行關閉 Windows 電源節流（SetProcessInformation）：背景載入快約一倍，但屬於改變 OS 排程行為；目前建議載入時讓視窗在前景。
- 模型快取 key 加上 accuracy（消除上述不定性）：會改變目前「先載入者勝出」的結果。
## MTR 軌道相容（2026-11-12，wip/mtr-compat）—— 已移除
MTR 相容層已移出本體（2026-11-21 起改由獨立附加模組 RTMR MTR Compat 提供），本體不再打包；當時的設計與測試紀錄見 git 歷史（wip/mtr-compat）。

## 聲音距離感：立體聲 RTM 音效（2026-11-12，wip/sound-parity）

使用者回報：同一台中捷運世界，1.12.2 的站內音樂／月台門／廣播有遠近感，1.20.4 不論多遠都一樣大聲。

### 原因（引擎差異，非 RTM 程式移植錯誤）
- 追加包的音檔大多是**立體聲**：台中 staMusic 41 檔中 40、廣播 38/38、TaiwanPlatformDoor 2/2、RTM-Machine 22/22；
  bench 全部包 762 立體聲 / 279 單聲道（`OggChannels.java` 讀 vorbis 標頭）。
- 1.12（paulscode SoundSystem + LibraryLWJGLOpenAL，ATTENUATION_LINEAR）：距離衰減是**軟體算的**
  （`Source.calculateGain`：`gain = clamp(1 - d / distOrRoll)`，`distOrRoll = 16 * max(volume, 1)` 開始播放時決定），
  寫進 `AL_GAIN = gain * sourceVolume`，OpenAL 本身 `AL_ROLLOFF_FACTOR 0`。聲源或聽者移動時重算。純 AL_GAIN，所以立體聲也有效。
- 1.20.4（`com.mojang.blaze3d.audio.Channel#linearAttenuation`）：同一條曲線改交給 OpenAL（`AL_LINEAR_DISTANCE`、
  `AL_MAX_DISTANCE` = 同距離、rolloff 1、reference 0）。OpenAL Soft 只對**單聲道**做距離衰減與定位
  （`AL_SOURCE_SPATIALIZE_SOFT` 預設 AUTO），立體聲在任何距離都是原音量。
- 結果：例如月台門（volume 1、16 格）在 1.12 是 4 格 0.75、8 格 0.5、16 格無聲；1.20 是 0～16 格全音量，
  之後還照 AppleExtended `SoundRangeHelper`（crossingSoundRange 64）慢慢降，到 64 格才消失。站內音樂（machine SoundPlayer，volume 4、64 格）
  1.12 線性 1→0，1.20 到 52 格都是全音量。列車音（MovingSoundEntity，16 格）同樣問題。

### 修正
- `jp.ngt.ngtlib.sound.LegacyAttenuation` + client mixin `ChannelLegacyAttenuationMixin`、`ListenerLegacyAttenuationMixin`、
  `SoundEngineLegacyAttenuationMixin`、`SoundBufferAccessor`：對 **RTM 的聲音**（`MovingSoundCustom` 全部：列車、機器、喇叭、腳本；
  或檔案 namespace 是 rtm/mcte/ngtlib/追加包 namespace 的 vanilla 聲音實例）且**緩衝區多於 1 聲道**時，
  照 paulscode 公式自己算增益寫入 `AL_GAIN`（`SoundEngine#play` 設定完 channel 後交給它 1.12 的距離；`setVolume`、
  `setSelfPosition`、聽者移動時重算；全部在聲音執行緒）。
- 單聲道不動：OpenAL 線性模型 reference 0 時就是同一條 `1 - d/max`，而且 1.12 也由 OpenAL 定位單聲道。其他模組／vanilla 聲音不動。
- A/B 試聽用：`-Drtm.sound.noLegacyAttenuation=true` 回到原本 1.20 行為（預設開啟修正）。

### 驗證（同場景數值比對，不靠耳朵）
- 探針：port `jp.ngt.rtm.client.bench.SoundProbe`（`-Drtm.soundprobe=out.csv`，平常不啟動）；1.12 對應版本在
  AppleExtended 暫存分支 `wip/sound-probe`（scratchpad worktree，未推送，不進 main）。台中世界 station_yuzumi 附近的 RTM 喇叭方塊上
  播 5 個聲音（站內音樂 vol 4、月台門 vol 1、廣播 vol 1、單聲道 taichungmrt_out vol 1／4），聽者沿 +X 0～72 格，記錄 OpenAL 實際值
  （1.12：paulscode gain/sourceVolume/distOrRoll + `AL_GAIN`；1.20：`AL_GAIN`、`AL_MAX_DISTANCE`、距離模型、聲道數）。
- 結果（有效增益 = OpenAL 對聲源套用的倍率，不含主音量）：

| 聲音 | 距離 | 1.12 | 修正前 | 修正後 |
|---|---|---|---|---|
| 站內音樂 立體聲 vol 4 | 8 / 32 / 56 | 0.875 / 0.500 / 0.083 | 1.000 / 1.000 / 0.665 | 0.875 / 0.500 / 0.083 |
| 月台門 立體聲 vol 1 | 4 / 12 / 24 / 48 | 0.75 / 0.25 / 0 / 0 | 1.00 / 1.00 / 0.83 / 0.33 | 0.75 / 0.25 / 0 / 0 |
| 廣播 立體聲 vol 1 | 同上 | 同上 | 同上 | 同上 |
| taichungmrt_out 單聲道 vol 1／4 | 全部 | — | 與 1.12 相同 | 與 1.12 相同 |

  60 列中修正前 27 列不同（全是立體聲），修正後 0 列不同（差 < 0.002）。

### 仍與 1.12 不同（引擎本身，未改）
- 聽者位置：1.12 是玩家眼睛，1.20 是攝影機（只有 F5 第三人稱時不同，所有聲音皆然）。
- 1.20 的 OpenAL Soft 版本較新（重取樣器、選項「定向音訊」HRTF 開啟時單聲道會經 HRTF）；1.12 無此選項。
- 同時發聲數：1.12 fixRTM `expandPlayableSoundCount` 要求 1024 一般 + 32 串流，實際受 OpenAL 上限（約 255）；1.20 是 247 一般 + 8 串流。
  RTM 聲音都不是串流（SoundCustom 與追加包 sounds.json `"stream": false`），一般情況不會用完。
- AppleExtended `SoundRangeHelper` 用玩家腳的位置（兩邊相同照搬）。探針中 1.12 在 16、24 格回報的實例音量仍是 base（1.20 是照公式降低），
  原因未查明；但該距離下 vol 1 的聲音已被線性衰減歸零、vol 4 的聲音被夾到 1，聽不出差別。
## 網路 / 事件 / 工具類剩餘部分（wip/port-net，2026-11-12）
範圍：port-wip 的 rtm/network、rtm/event、ngtlib/event、ngtlib/util、ngtlib/world、ngtlib/protection、rtm/util、
modelpack 殘餘、rtm/ngtlib 根目錄殘餘，以及 useServerModelPack。指令（rtm/command、ngtlib/command）改由 wip/port-cmd 負責；
本分支提供它們依賴的程式庫（簽名同 1.12：`ItemProtectionKey.getKey(String)`、`Usage.INSTANCE.requestUsage(Player)`、
`NGTCertificate.registerKey(Player, String)`）。

### 已移植
- 封包（rtm/network 14 個）：src 中已有且逐一比對過（只差 1.20 型別名稱），port-wip 的原檔刪除。
- NGTLib 保護系統：`ProtectionManager`、`ProtectionData`（overworld `data/ProtectedObjects.dat`，檔名與 NBT 版面同 1.12，舊世界資料可直接讀）、
  `ItemProtectionKey`（`ngtlib:protection_key`，不在創造分頁，同 1.12）、`PacketProtection` 接上。
  事件位置同 Forge：RightClickBlock＝Fabric UseBlockCallback（只在伺服器取消，同 1.12「客戶端取消就不會送封包」）；
  LeftClickBlock＝AttackBlockCallback，命中點用 1.12 `ForgeHooks.rayTraceEyeHitVec`（距離＝觸及距離＋1，客戶端 4.5/5、伺服器 5）；
  BreakEvent＝PlayerBlockBreakEvents.BEFORE；EntityInteract／AttackEntityEvent＝`NGTPlayerEventsMixin`（Player#interactOn 旁觀者檢查之後、Player#attack 開頭，
  與 Forge 相同：客戶端在封包送出後、伺服器端各觸發一次）。Fabric 的實體回呼在客戶端送封包前執行，用它會讓鑰匙右鍵實體永遠到不了伺服器，所以不用。
  `allowPlacingVehiclesOnProtectedRail`（fixRTM MainConfig）照原本例外處理。
- `Usage`（/usage 與 L_Shift 工具提示）、`RTMTooltip`（1.12 的全部條目）、ItemCustom/BlockCustom/BlockContainerCustom 的工具提示 TODO。
- `MCWrapper`（NGTOBuilder 等包用 `getPosX/getEntities/breakBlock…` 約 260 處）。`getRandom` 回傳以世界亂數為來源的 `java.util.Random`
  （1.20 的 RandomSource 方法名在正式環境被混淆，腳本叫不到）。
- `NGTCertificate`（/ngt 認證；網址、key 檔 `mods/ngt/data.ngt` 同 1.12）、ngtlib `PacketNoticeHandlerClient` 的 regKey。
- NGTLib 設定 `config/ngtlib.cfg`（Mod / version check、shadersmod name、debug log，同 1.12 鍵名）。
- NGTEventHandler／NGTEventHandlerClient：登入時同步保護資料、世界載入讀保護資料、資源重新載入時 `GLHelper.initGLList()`（1.12 TextureStitchEvent.Post）、
  連線時版本更新訊息＋「/usage」提示（1.12 ClientConnectedToServerEvent）。版本檢查：NGTLib ClientProxy preInit/postInit、RTM ClientProxy#versionCheck（mods 內 pack*.json）。
- NGTLib ClientProxy#zoom（GameRenderer#fov＝1.12 fovModifierHand，`GameRendererFovAccessor`）。
- RTMEventHandler：登入時 `SpeakerSounds.syncSoundList`；「delete bat」（`EntityJoinMixin`：PersistentEntitySectionManager#addEntity，涵蓋生成與區塊載入）；
  GetCollisionBoxesEvent → `CollisionHelper`（`CollisionPartsMixin`：Entity#collide 存入實體碰撞清單時，對玩家加上模型 collisionParts 的碰撞箱，
  使用者決定 #9 A「collisionParts 生效」此前實際上沒有接上）。
- RTMEventHandlerClient 殘餘：寢台座位（seat type 3）玩家旋轉（`SleeperSeatRenderMixin`，連 1.12 在平移前旋轉的矩陣順序一起重現）、
  NPC 持槍的槍口火光（RenderLivingEvent.Post → RenderNPC 預設模型路徑）。其餘（FOV、手、NVD、HUD、聲音網域）先前已移植。
- `useServerModelPack`（RTMConfig「Model / use ServerModelPack」）：照 1.12，客戶端載入執行緒每 500 ms 送 "getModelPack" 直到 "setConnected"，
  等 ModelPackWriter 收到 "finish" 才開始讀包；伺服器（同一設定為 true 時）把 mods 內 `ModelPack_*.zip` 以 512 bytes 封包、每包間隔 100 ms 送給所有人，
  客戶端寫成 mods 內的 `Temp#<名稱>`。為此 `RTMConfig.ensureLoaded()` 改在 RTMCore#onInitialize 一開始讀設定（1.12 preInit 先讀設定；
  先前 port 的設定在載入執行緒啟動後才讀，useServerModelPack 永遠是 false）。
  port：等待伺服器期間 `ModelPackWaitScreen` 不攔開世界（1.12 沒有這個等待畫面；單人世界要先開，內建伺服器才能回應）。
- 已取代／未使用而刪除：WorldProviderDummy、SaveHandlerDummy（1.20 NGTWorld 不是 World）、MirrorFrustrum、DummyViewer、RTMResourceManager
  （由 RTMPackResources 取代；fixrtm 的 RTMResourceManager.kt 只服務它）、ModelPackMngGUI（1.12 沒人用）、RTMAdvancement（1.12 為空）。

### 保留的 1.12 行為／bug
- useServerModelPack 的下載在 1.12 本身就不會傳檔：伺服器用 `NGTFileLoader.findFile` 找 `ModelPack_*.zip`，但它只比對 zip/jar「裡面」的項目，mods 內的 zip 本身永遠找不到（巢狀的會因 FileInputStream 開不了而略過），所以只送 "finish"（-PrtmUsmptest 實測：連線、等待、finish、模型載入皆照 1.12，未寫任何 Temp# 檔）。就算找到，`ModelPackWriter` 每個封包用非附加模式開檔（只留最後一塊），且每包都送整個 512 bytes 陣列（最後一塊後面是上一塊的殘留）；
  伺服器沒開 useServerModelPack 時客戶端永遠等不到 "finish"，模型永遠不載入；未連上伺服器前一直等待。照搬。
- 保護：鎖定訊息在客戶端與伺服器各送一次（方塊左鍵在 port 只有一次：Fabric 客戶端取消後不送封包，結果相同）；登入時保護資料用 sendToAll 送給所有人；
  對方塊的上面點擊時命中點落在上一格（1.12 以 hitVec floor 取座標）。
- 寢台座位的旋轉在相機座標下、平移之前套用（他人看到的位置會偏移），1.12 同。
- delete bat：1.12 被取消的區塊內蝙蝠仍留在區塊實體清單（會再存檔、不會 tick）；port 不加入世界，之後存檔就消失。

### 安全性（回報；已於 wip/security 修正，見「多人安全性強化」）
- PacketSyncItem（C→S）：任何客戶端可依「玩家名稱」改寫任一玩家目前開啟容器的任一格物品（等同無權限給物品）。
- PacketCollisionObj（C→S）：任何客戶端可改伺服器上任一模型組的碰撞面（collisionParts），影響所有玩家的碰撞。
- PacketMarkerRPClient（C→S）：任何客戶端可對任意座標的標記寫入 RailPosition 並觸發建軌（無距離/權限檢查）。
- PacketNotice "getModelPack"（C→S）：伺服器開 useServerModelPack 時，每次請求都開一個上傳執行緒把全部 ModelPack_*.zip 送給所有玩家（可被重複觸發）；
  "isConnected"/"getModelPack" 也會對全體廣播。
- /ngt <key>：伺服器對固定網址（Dropbox）發 HTTP 請求（權限 0，任何玩家可觸發）。版本檢查也會依包內 pack*.json 的 updateURL 連線。

### 未移植（不屬本分支）
- RTMRecipe（工作台/合成，wip/port-world）、RTMFluid（流體方塊）、RTMChunkManager 回呼、DecorationStore 登入載入、ClientProxy 粒子（ParticleSpark、EntityMeltedMetalFX）與相機 FOV、
  `RenderUtil` 的 GL 點光源、MCTETooltip（兩者已於 wip/gaps-client 完成，見「用戶端剩餘缺口」）。

### 測試
- `./gradlew runServer -PrtmNettest`（兩次；專用伺服器、FakePlayer）：保護鎖定/解鎖（方塊、實體，經真實 ServerPlayerGameMode#destroyBlock、Player#interactOn/attack）、
  重開後 ProtectedObjects.dat 讀回仍保護、Usage/RTMTooltip、MCWrapper（含 breakBlock 掉落）、delete bat、PacketProtection/PacketNotice/PacketModelPack 往返、ngtlib.cfg。
- `./gradlew runClient -PrtmUsmptest`（run/config/rtm.cfg use ServerModelPack=true、run/mods 只放一個 ModelPack_test.zip，**不要用 mods junction**：會寫 Temp# 檔）。
  結果：useServerModelPack 生效、載入執行緒等待伺服器、等待中可進單人世界、setConnected、finish 後模型載入（Load errors 0）；上傳 0 個檔（同 1.12，見上）。

## 10010 型（TIMS 試作）低 FPS（2026-11-12，wip/perf-10010）
使用者回報 Toukou「10010型_TIMS試作」在移植版 FPS 極低。結論：**主要是移植版的問題**（另有包本身偏重，1.12 也慢）。

### 量測（RenderBench 私有副本，台中捷運 yuzumi 月台，6 節車廂，1920x1080、視距 12、20 秒；客戶端關閉 Windows 電源節流；
同時有其他 agent 的客戶端在跑，雜訊大，列兩輪）
| | 空月台 | 10010 ×6 | EMU800 ×6（對照） |
|---|---|---|---|
| 1.12.2 AppleExtended | 500 / 424 fps | 134 / 52 fps | 254 / 114 fps |
| 移植版 0.0.3-alpha（修正前） | 235 / 204 | **14.6 / 12.9**（中位 69–76 ms） | 160 / 86 |
| 移植版（修正後） | 231 / 205 | **113 / 85**（中位 7.9–10.9 ms） | 160 / 100 |
- 同一輪內 10010/EMU800 比：1.12 為 0.53 / 0.46，修正前 0.09 / 0.15，修正後 0.71 / 0.85。
- 1.12 用的包副本：T/M/Mp 的 `panel_2-1` 改為普通 Parts（原包在 1.12 會 NPE、模型載入無法完成）。
- 不依賴 ATSAssistMod（只有 importPackage，實際用 DataMap）。需要 MugenTrainSoundLib。

### 原因與修正
1. **`jp.ngt.ngtlib.util.MCWrapper` 未移植**（之後 master 的 wip/port-net 也移植了，合併時採用 master 版）。包內 RTMBodyMotion（車體晃動）
   每幀每節車呼叫 `MCWrapper.getWorld/getEntities`；名稱不存在時 mozilla_compat 的 `__noSuchProperty__` 對 ~20 個 importPackage
   各試 `Java.type`（每個再試 5 種巢狀類別名）→ **每秒約 12～30 萬個 ClassNotFoundException**（JFR jdk.ExceptionStatistics），
   外加 ReferenceError。乘客載重晃動功能也因此被停用（現在與 1.12 相同可用）。
2. **車體（mat1）完全不顯示**：`Parts` 第一次 render 時才編譯 display list；有 ActionParts 的模型（10010 全部 4 種）在材質 0 的 NORMAL 前
   先跑 PICK pass（GL_SELECT），於是材質 0 的 list 在選取模式中編譯，`LegacyGL.Mesh` 把幾何拿去做選取測試而沒錄進 list → 永遠是空 list。
   GL 的 glNewList 不受 render mode 影響，改為：錄製 display list 時一律照常錄幾何（選取測試只用於直接繪製的幾何）。
3. **`net.minecraft.client.renderer.OpenGlHelper` 沒有別名**：RTMBodyMotion 在每次畫行先前後讀寫 lightmap（`lastBrightnessX/Y`、
   `func_77475_a(field_77476_b, …)`），失敗後靠 try/catch 退回，每節車每幀數個例外；NGTOBuilder / SuperRailBuilderX / NPCCarsPack 的
   `func_148821_a` 也因此失效。新增 `compat.OpenGlHelper`（MCP 名＋5 個 SRG 名：field_77476_b、func_77475_a、func_148821_a、func_77473_a、
   func_148822_b）；`lastBrightnessX/Y` 由 `LegacyGL.lightmap` 鏡像（Java 端記錄，編譯 list 時也記、replay 不記，同 1.12）。
   glBlendFunc 的 alpha 分離因子不模擬（同既有 GlStateManager#tryBlendFuncSeparate）。
- 修正後剩下約 1.5k 例外/秒，皆與 1.12 相同（RTMBodyMotion 探測 Angelica 類別；TIMS 呼叫 `t.getModelName()`＝KaizPatchX 專屬 API，1.12 AE 也沒有）。

### JFR 比較（修正後）
- 1.12 與移植版 render thread 的 Java 取樣都約 2/3（1.12 67%、移植 51%）落在包的 render script（RTMBodyMotion、TIMS、每材質呼叫一次 render）。
  移植版另有約 17% 是台中世界的 RenderRailroadSign 立即模式幾何（場景，與列車無關）。
- 包的已知開銷（1.12 同樣存在，給包作者的建議）：每節車都註冊 ActionParts → RTM 每幀多跑一次完整 render()（PICK pass，1.12 是真正的
  GL_SELECT，很貴）；RTMBodyMotion 每個材質都重畫一次行先（每幀 4 次）；lightmap 讀取每次先探測 Angelica 類別（例外）；TIMS 用例外判斷車種。

### 未處理／待決定
- 提案（未實作，會改變 1.12 行為）：KaizPatchX 的 `EntityVehicleBase.getModelName()`（TIMS 用來判斷編成車種；1.12 AE 沒有 → 顯示「?」）。
- 觀察：移植版車體整體比 1.12 暗（EMU800 也一樣，非 10010 特有），另案調查。
## AppleExtended Groovy 腳本、GIF 腳本 API、追加包重新載入（wip/port-ae-script，2026-11-12）
來源：`jp.apple.appleextended.script.*`（GroovyScriptEngine / GroovyScriptExecuter / GroovyScriptUtil / ScriptLoader）、
`script.api.gif.*`（GifAnimation / ScriptGifRenderer）、`reloader.*`（PackReloader / ReloadGuiHandler）。

### Groovy —— `.groovy` 腳本已移除（2026-11-28），執行環境恢復供 JS 使用（使用者決定 2026-12-05）
AE 的 Groovy 腳本支援已移除：`.groovy` 腳本在載入時回報「Groovy scripts are not supported」並略過（`ScriptLoader`），原實作紀錄見 git 歷史。
完整的 AppleExtended Groovy（`.groovy` 模型腳本）之後可能再做。

Groovy 4.0.27 執行環境（只有 `org.apache.groovy:groovy`，不含 groovy-jsr223）在 2026-12-05 放回：舊版 CR400AF-2001 JS 包（26.11.14）的
`cr400af2001_animated.js` 以 `new (Java.type('groovy.lang.GroovyClassLoader'))(Vertex.class.getClassLoader()).parseClass(src)` 編譯三個 Groovy 類別
（風擋變形與集電弓的頂點運算；`Cr400af2001RenderBatches`：風擋、下部管線、集電弓網格與 LED 捲動字幕，以 LWJGL2 client array、VBO＋element buffer、
display list 繪製）。沒有 Groovy 時 init 失敗，車體不畫、只剩轉向架。
- `groovy.lang.GroovyClassLoader` 是類別別名 → `tw.com.c_trec.rtmr.compat.script.LegacyGroovyClassLoader`（Nashorn `Context#findClass` mixin 與 sai 的類別載入都查
  `LegacyClassAliases`）。它的每個編譯單元（所有 `parseClass` 多載都經過 `createCompilationUnit`）換上一個 `ClassNodeResolver`，先回答
  `LegacyClassAliases` 的名稱（類別節點由別名目標類別本身建立，不讀 class 檔）：`org.lwjgl.opengl.GL11`／`GL13`／`GL15` 解析成舊 GL 層的類別，
  編譯出的 bytecode 直接呼叫它們（CR400 的三個類別編譯後沒有任何 `org/lwjgl/opengl` 參照）。LWJGL3 本身的舊 GL（glVertexPointer、glPushClientAttrib、
  glNewList…）在 1.20.1 core profile 沒有函式，呼叫會讓 JVM 中止。編譯錯誤照一般腳本錯誤丟回呼叫的腳本（只記錄一次，遊戲繼續）。
- 舊 GL 層新增 client array／buffer object 模擬（`LegacyClientArrays`）：`GL11` 的 `gl{Vertex,Normal,TexCoord,Color}Pointer`（LWJGL2 的
  `(size, stride, FloatBuffer)` 等、LWJGL3 的 `(size, type, stride, Buffer)` 與綁定 buffer 時的 `(…, long offset)`）、`glEnable/DisableClientState`、
  `glPush/PopClientAttrib`、`glDrawArrays`、`glDrawElements`（Int/Short/ByteBuffer 與 element buffer 偏移）、`glGetInteger` 的兩個 buffer 綁定與
  `GL_CLIENT_ACTIVE_TEXTURE`；`GL13.glClientActiveTexture`；新的 `GL15`（別名 `org.lwjgl.opengl.GL15`，JS 也用）：buffer 是 CPU 端的位元組儲存
  （不是 GL buffer：綁定真的 element buffer 會改到 Minecraft 綁著的 VAO）。繪製時把啟用的陣列讀成一個 `LegacyGL.Mesh`（同 glBegin／glEnd），
  因此 display list 編譯、GL_SELECT 點選、半透明 pass 與 Iris 照常；停用的陣列用目前的顏色／法線／貼圖座標；貼圖座標只讀 unit 0（光照貼圖 unit 的陣列忽略，
  用目前的光照）。讀到資料外（指標超出 buffer、buffer 已刪除、沒有綁定 buffer 的原始位址）在開始畫之前丟出例外（腳本錯誤）。
- 同一個包另外用到兩個 SRG 名稱，補進舊名稱對應：`Entity.func_70068_e`（getDistanceSqToEntity → `distanceToSqr(Entity)`）與
  `GlStateManager.func_179117_G`（resetColor）。
- 測試（Fabric dev client，只載 CR400 包；2026-12-05）：舊包 8 個車型 init 都成功（Groovy 編譯、`math=native`、`moving=indexed-vbo`、`scroll=native-buffer`），
  車體、兩車之間的風擋（連結後）、LED 捲動字幕、6 號車集電弓（升起＝原模型；降下＝Groovy 變形網格，動作中逐格變形）都有畫，log 沒有 CR400 的腳本錯誤、
  JVM 沒有中止。改前（同一場景）只有轉向架，log 為 `ClassNotFoundException: groovy.lang.GroovyClassLoader`。新版包（26.12.4，不用 Groovy）改前改後
  畫面相同（三個鏡頭逐位元組相同，連結處鏡頭只差風擋擺動的 23 個像素）。3 號車的集電弓在包內設定為不動（`enabled:false`），畫的是原模型。

### GIF 腳本 API（`ScriptGifRenderer.setGif([[x,y,z]×4], "path.gif")`）
- 只接受 JS 陣列（`ScriptObjectMirror`，standalone Nashorn 版），同 AE：Groovy 的 List 傳進去會被吞掉例外而不畫（AE 相同）。
- GIF 由 MC ResourceManager 讀（`PackPaths.toMinecraft`），合成（disposal restoreToBackgroundColor、偏移）、時間（delay≤1 → 100 ms）、
  四頂點 UV、GL 狀態（關光照/剔除、blend SRC_ALPHA/ONE_MINUS_SRC_ALPHA、alpha GREATER 0.1、glColor 白）同 AE；經 LegacyGL 的
  GlStateManager/Tessellator 替身繪製；DynamicTexture 以 NativeImage（ABGR）上傳（NEAREST/REPEAT 同 1.12）。
- 快取：`clearCache` 在 render thread 釋放貼圖（AE 只丟 map，貼圖洩漏）；map 改 ConcurrentHashMap（AE 的 HashMap 被載入執行緒與 render thread 同時用）。
  `ScriptGifRenderer` 本身不是 client-only 類別（`ModelPackManager.clearCache` 兩端都會呼叫），client 類別只在 setGif 與非空快取時接觸。
- `setCurrentModelObject` / `clearCurrentModelObject` 照 AE 在 PartsRenderer.render 前後設定（AE 也沒有讀它的地方）。

### 追加包重新載入（標題畫面右上「§bReLoad Packs」）
- 按鈕：TitleScreen 的 (width-105, 5) 100×20，忙碌時灰色「§7Loading...」不可按（1.12 DrawScreenEvent.Post → Fabric `ScreenEvents.afterRender`）。
- 只在標題畫面（沒有世界）。流程：清 `UnconstructSetsQueue`（count/backed，原本以反射，改為 `resetForReload()`/`pendingCount()`）→
  清 allModelSetMap/smpModelSetMap、`clearCache`（Groovy loader、GIF 貼圖）、`modelLoaded/modelConstructed=false` →
  執行一次與開遊戲完全相同的 `ModelPackLoadThread`（Swing 進度視窗、fixRTM 平行建構）→ 等待完成 → 旗標設 true（同 AE）。
  失敗模型略過＋清單、VirtualMachineError 重拋都由同一個建構執行緒處理，因此與開遊戲時一致；新模型的 display list / VertexBuffer 在第一次繪製時建立。
- **與 AE 的差異（port:）**：
  1. AE 在重設的同時啟動載入執行緒，且自己又把所有 json 再登錄一次（executeReloadLogic）：與重設（清 map、fileCache）互相競態，每個模型組建構兩次。
     移植版先重設、再只跑一般載入（AE 的第二次登錄唯一的不同是「路徑含 block/item 的 json 也登錄」，開遊戲時不會登錄這些）。
  2. AE 等 120 秒就強制 modelConstructed=true（建構可能還在跑，此時開世界會用到半建好的模型組）；移植版等載入執行緒結束。
  3. `isReloading` 在啟動執行緒前就設定（AE 在新執行緒裡設，兩次快速點擊可能啟動兩次重新載入）。
  4. `PackLoadReport`（移植版診斷）在重新載入開始時清空並遞增世代：/rtm packs 與略過清單反映新的載入；進入世界的「載入不完全」提示每次載入後一次。
  5. 舊模型的 GL display list 與 1.12 一樣不釋放（AE 也洩漏）；新開的 zip 包不會被發現（FIXFileLoader 的包清單在啟動時決定，AE 相同；資料夾包的檔案修改會反映）。

### 測試
- `runServer -PrtmAutostop`（`-Drtm.selftest=true`）：`[groovyselftest]` 8 例（別名 import、SRG/MCP 方法與欄位、靜態欄位、GString/BigDecimal 參數、
  Mojang 名稱、EnumFacing、AxisAlignedBB、RTM 類別、一般 Groovy 行為）。
- `runClient -PrtmAEScripttest`：gradle 把 `tools/testpacks/RTM_AEScriptTest` 打包到 `run/jar-mods-cache/v1/mods/`（其他執行會刪除）。
  測試包：`AEGroovyTest01`（Groovy render：GL11 別名、SRG 欄位/方法、包內 Groovy 類別 `rtmtest.AETestHelper`；Groovy server：BlockPos 別名、
  `func_174877_v`/`field_145850_b`/`field_72995_K`）、`AEGifTest01`（JS render + `setGif`，4 格 GIF，`tools/GenTestGif.java` 產生）。
  進世界放置 → 檢查 → 回標題 → 按重新載入 → 比對 /rtm packs 摘要、錯誤、略過清單 → 再進世界 → 檢查。docs/aescript_*.png。
- 結果（2026-11-12）：`-PrtmAEScripttest` **32 PASS / 0 FAIL**（docs/aescript_world.png、_title.png、_title_loading.png、_title_after.png、
  _world_reload.png）：重新載入約 15 秒（55 包＋測試包），/rtm packs 摘要 18 行前後一致、Load errors 0、略過 0；GIF 4 格皆有繪出；
  重新載入後 Groovy 引擎與模型組為新物件，回到世界後 render/server 腳本照常執行。
  **正式 jar** 專用伺服器（自有副本，埠 25597，LiPackS＋ScriptsSoundLib＋測試包）：`[groovyselftest]` 8/8（intermediary 名稱下的 MojmapIndex
  後備 `MathHelper.floor/clamp`、`BlockPos.above` 也通過）、Groovy server 腳本建構、Load errors 0。
- 開發中發現：Groovy 編譯器的 ASM 解析會讀到 LWJGL3 的 `org/lwjgl/opengl/GL11.class`（見上方「有別名的 `.class` 資源隱藏」）。

## 伺服器指令：NGTLib / RTM（wip/port-cmd，2026-11-12）
- 已移植（1.12 AppleExtended 行為）：`/rtm`（door/pan/speed、delAllTrain/dat、drf、dismount、flyspeed、說明文字；權限 4）、`/mctrl`（notch/dir/dm:/state:/move/addYaw/addPitch/fire，
  目標 @a/@n/@r:N/名稱；權限 0）、`/ngt`（clearMedia、認證金鑰；1.12 為 0，port 改 2，見「多人安全性強化」）、`/permit`（list/myname/add/remove＋fixRTM 的 tab 補全；3）、`/protect`（3）、`/usage`（0）；
  既有 `/npc`、`/trec` 改由 `RTMCommand.init` 註冊；`/rtm packs`、`/rtm mtr probe`（移植版追加，權限 2）與 1.12 的 `/rtm` 掛在同一個 Brigadier `rtm` 節點。
  fixRTM 權限 API（`com.anatawa12.fixRtm.PermissionManager`、`api.IPermissionManager`/`ApiBridge`）一併移植，`registerBuiltinPermissions` 在 RTMCore 初始化時呼叫（1.12 FixRtm#preInit）。
- `jp.ngt.ngtlib.command.LegacyCommand`：1.12 CommandBase/CommandHandler 在 Brigadier 上的轉接。每個指令 = literal＋一個 greedy 參數，以 1.12 規則
  `"name args".split(" ")` 切分（連續空白 = 空參數）；補全用 `split(" ", -1)` 並取代最後一個字；`getListOfStringsMatchingLastWord`（不分大小寫前綴）同 1.12。
  1.12 ICommandSender：執行實體（玩家、指令方塊礦車、execute as），否則來源本身（主控台/指令方塊/rcon，經 `CommandSourceStackAccessor`）；
  `getPosition`：實體 (x, y+0.5, z)、主控台/rcon 原點、指令方塊其方塊（同 1.12）。`PermissionManager.getName` 也改用它（rcon "Rcon"、指令方塊 "@"）。
- 保留的 1.12 行為／bug：`/mctrl @n` 實際取最後一個符合的實體（距離從未更新）；`dm:` 對不存在的鍵給無型別值 → 例外；`state:` 錯誤值每個目標各印一次 "Illegal argument." 與堆疊；
  轉向架生成後 100 tick 內 setDead 無效（delAllTrain 後轉向架晚一點才消失）；同一 tick 生成的兩節車編成 id 相同（currentTimeMillis），連結後該編成不在 FormationManager 中（1.12 同）；
  `dat`/`drf`/`door`… 不區分大小寫；玩家專用子指令由非玩家執行時無任何輸出；`/ngt <key>` 在伺服器執行緒連線認證網址。
- 與 1.12 的差異（port:）：
  - 權限不足：1.20 Brigadier 顯示「Unknown or incomplete command」/「Incorrect argument for command」（1.12「You do not have permission…」）；指令丟出例外時為 1.20 的
    「An unexpected error occurred…」（1.12 commands.generic.exception）；`/help` 顯示 Brigadier 用法，不是 `commands.*.usage`。
  - 結尾空白：1.12 忽略；Brigadier 視為錯誤（1.20 聊天畫面會先修剪，只有指令方塊會遇到）。
  - `/ngt clearMedia`：1.12 在整合伺服器執行緒直接呼叫 client 的 MediaBase.clear()（無 GL context），改排到 client 執行緒。
  - `/rtm dat`、`/mctrl` 走訪實體清單的複本（1.20 setDead 立即移除實體；1.12 只標記，清單仍含它）——迭代結果與 1.12 相同。
- **KaizPatchX 行為（使用者 2026-11-12 決定，`port (user decision 2026-11-12: K)`）**：
  1. `/rtm` 權限 2（1.12 為 4）：指令方塊可執行；bare `/rtm` 也以 2 判斷。`/rtm packs`、`/rtm mtr probe` 仍為 2。
  2. K 專屬子指令：`summon <ModelTrain:EC|DC|Test|CC|TC> <model> x y z [yaw] [NBT]`（任何執行者；K 只有 5 個參數時讀 args[5] → 例外，保留；
     訊息同 K："Type/SubType named %s not found."、"Model named %s not found in %s."、"Rail not found."；notifyOperators → sendSuccess(…, true)；
     NBT 用 1.20 SNBT 解析（1.7.10 JsonToNBT）；tagError 以 1.7.10 英文為後備；成功訊息為 1.20 的 "Summoned new %s"（1.7.10 "Object successfully summoned"）；
     K 單一 EntityTrain → 依子類型用 1.12 類別（同 ItemTrain）；位置/角度 = ItemTrain#computePosRotation 帶入指定 yaw，Y 用 1.12 實體慣例（K 加 TRAIN_HEIGHT）。
     `delRidingFormation`：乘坐列車時刪除整個編成，"Deleted N" + "trains."（K 原文無空格）；沒乘坐則無輸出。不加 use1122marker。
  3. delAllTrain（含 1.12 別名 `dat`，不分大小寫，任何執行者）：刪執行者世界的列車、轉向架、EntityFloor（未死者），再清空 FormationManager（新增 `clearFormations`），
     三行 "Deleted N" + "trains." / "entities." / "formations."；不再刪放在地上的貨物/砲台（1.12 會）。
  4. 其餘維持 1.12：door/pan/speed（小數、"Applied … to N trains."）、flySpeed 0.1..10、未知子指令顯示說明、無 tab 補全（2026-11-13 起所有指令都有補全，見「指令 Tab 補全」）、/mctrl。
- 原 K/A 差異清單（供參考）：
  1. `/rtm` 權限：K 2、A 4（指令方塊權限 2：K 可用、A 不可）。調查：東杏/自撞/Niura/台中副本共 3895 個指令方塊，**沒有任何一個**使用 rtm/mctrl/ngt/permit/protect/usage。
  2. K 專屬子指令：`use1122marker`（client 端 K 標記設定，移植版無此設定）、`delRidingFormation`（≈ A 的 drf，訊息不同）、`summon <ModelTrain:EC|DC|Test|CC|TC> <model> x y z [yaw] [NBT]`。
  3. K 的 tab 補全：`/rtm` 子指令清單、`/mctrl` 的 @a/@n/@r 與 notch/dir/dm:/state:。
  4. door/pan/speed：K 只接受整數、剛好 2 個參數、不回訊息；A 接受小數並回 "Applied … to N trains."。
  5. delAllTrain：K 也清除 FormationManager 並回 3 行（列車/實體/編成數）、刪 EntityFloor；A 刪孤立的 EntityVehiclePart、回 1 行，另有 `dat`。
  6. flySpeed：K 夾在 0..10、無訊息；A 0.1..10、有訊息。未知子指令：K 無輸出、A 顯示說明。
  7. `/mctrl state:` 對象：K 只有列車、A 所有載具；K 無 move/addYaw/addPitch/fire。`/permit` 說明：K "<player>"、A "<player or -all>"；`/ngt clearMedia`、`/usage` 只有 A。
- 測試：`./gradlew runServer -PrtmCommandtest`（`CommandServerSelfTest`，tools/regress.sh 已加入；K 決定後 **121 PASS / 0 FAIL**，含 summon 各分支、delRidingFormation、主控台 summon/delAllTrain、權限 1/2）：專用伺服器上建軌道、2 節編成（第一節設為控制車）、汽車、127mm 砲台，
  以可攔截訊息的 ServerPlayer（Fabric FakePlayer 不能乘坐）與主控台執行全部指令/分支、權限 0/2/3/4、`/permit` tab 補全 → **105 PASS / 0 FAIL**，Load errors 0。
- 剩下：`MediaBase` 仍是暫時 stub（wip/port-media 移植後刪除）；`/ngt <key>` 未在測試中執行（會連外部網址）。
## AppleExtended 方塊：ARSE 聲音方塊、ARTPE 編成製作器、車輛模型方塊（2026-11-12，wip/port-ae-blocks）
1.12 這三部分是各自的 `@Mod`（appleextended / arse / artpe），移植版併入 RTM；**註冊名、方塊實體 id、網路頻道沿用 1.12 的 namespace**，
舊世界與舊物品 1:1 對應。入口 `jp.apple.appleextended.AppleLibContent.init()`（RTMCore，RTMEntity.init 之後）／`initClient()`（RTMClient）。
- 創造分頁 `appleextended:applelib_tab`（1.12 AppleLib.tabAppleLib，圖示＝編成製作器）。AppleLib 其餘 preInit（設定、日誌、ReplaySync、TrainTickHandler、proxy）不在此分支。
- **ARSE**（`arse:sounder`、`arse:sound_remover`；BE `arse:sounder`、`arse:tile_remover`；頻道 `arse:main`，PacketArsePlaySound 0／PacketArseSetSound 1）：
  Sounder 每 tick 對範圍（方塊 -3..+4）內的 RTM 列車，若其 Forge 實體資料 `arse_sound` 與目標不同就送播放封包；RSIF 模式依紅石選 A/B；GUI（Sounder、聲音選擇：
  已註冊聲音事件＋RTM 包 ogg、搜尋、捲軸拖曳、找不到時用輸入字串）。SoundRemover 把 `arse_sound` 設為 none 並停止該列車所有 MovingSoundTrain（含列車自己的運轉音，同 1.12）；
  右鍵切換「需要紅石」（日文訊息照 1.12）。
- **ARTPE**（`artpe:trainplacerblock`、`artpe:artpe_train`；BE `artpe:tile_train_placer`；GUI handler／頻道 `artpe`，PacketFinishEditing 1、PacketPreloadModels 2（只在客戶端註冊，同 1.12））：
  編成編輯器（最多 20 輛、右鍵切換方向、名稱、出力）、EC/DC 模型篩選、編成物品沿軌道（跨相連軌道最多 16 段）放置整列並組成一個編成；SoundGuard（客戶端實體載入時 no_name→Root.Train.Kiha600、名稱表補 rtm）。
- **車輛模型方塊**（`appleextended:train_model_block`、BE `appleextended:tile_train_model`）：ItemWithModel 物品放置（伺服器端放置、45° 吸附、點在 RTM 軌道上 +0.2325、創造模式也消耗，同 1.12）；
  潛行＋空手＝模型選擇、撬棍＝偏移 GUI（A）；車體＋兩個轉向架以 TESR 繪製（entity = null）；方塊不掉落物品（物品不是 ItemBlock，1.12 相同）。
- 移植上的實作：
  - Forge `Entity#getEntityData()` → `ForgeEntityData` ＋ `EntityForgeDataMixin`（所有實體，NBT `ForgeData`，同 Forge；舊存檔的 ForgeData 讀得回來）。
  - 停止聲音：`SoundManagerAccessor`／`SoundEngineAccessor`（1.12 以反射讀 sndManager.playingSounds）；MovingSoundEntity.entity、GuiSelectModel 私有成員、Formation#reallocation/sendPacket、
    MovingSoundMaker.NAME_COMPATIBLE_MAP 照 1.12 用反射（RTM 自己的名稱，正式環境不重新對應）。
  - 普通 1.12 Block + TE → `AppleTileBlock`（方塊模型、1.12 預設掉落＋爆炸機率、ITickable 兩端 tick）。礦石/鐵材質需鎬 → `mineable/pickaxe` 加三個方塊。
  - TileEntityTrainPlacer：1.12 無更新封包、更新 tag 只有 id/x/y/z（客戶端 readFromNBT 得到一個空格）；編輯中的清單是客戶端 TE 的，照搬。
  - 1.12 lang（rtm_builtin 的 arse/artpe/appleextended .lang）經 LegacyLang 提供；新增 `assets/artpe/lang/zh_tw.json`（全部）與 en_us（1.12 缺的 2 個鍵）。
  - 世界轉換：`LegacyIds.isAeName`／`AE_TE_IDS`／`tileId`，方塊、BE、物品（含 formations / State）原樣對應。
- 與 1.12 的差異（port:，待使用者確認）：
  1. Sounder 預設聲音 `minecraft:block.note.pling` 在 1.13 改名，1.20 不存在 → **播放時**把 `minecraft:block.note.X` 轉成 `block.note_block.X`（存檔值不變）；其他改名的原版聲音未轉換。
  2. 車輛模型方塊的裁切範圍：1.12 為 INFINITE（不做視錐裁切，但只在所在區段可見時畫）→ 依車體＋轉向架幾何（+1 格餘裕）計算（同 TileEntityLight 的處理）。
- 保留的 1.12 行為：PacketArseSetSound 無權限/距離檢查；GuiSelectModelFilter 反射 `resourceState` 欄位失敗（1.12 也不存在）→ 印出 NoSuchFieldException 後由 GuiSelectModel 處理點選；
  Sounder 與 SoundRemover 範圍重疊且都作用時每 tick 互相覆寫；字串以平台預設編碼傳送（ARSE 封包）。
- 測試：`runClient -PrtmAeblockstest`（`jp.ngt.rtm.client.AeBlocksSelfTest`，已加入 tools/regress.sh）46 PASS / 0 FAIL，docs/aeblockstest_*.png；合併 master（port-ae-script、perf-10010）後 `tools/regress.sh` 全部 rc=0、Load errors 0；
  entityserver 的 load run 在累積多次測試的 run/world 上出現不定 FAIL（移動機械／貨櫃／司機），換成 master 的 run/world 新副本後 41 PASS / 0 FAIL（master 本身同樣 41/0），屬測試世界狀態，非本分支。

## 多人連線：LAN／伺服器加入者拿不到模型清單（2026-11-12，wip/mp-fix）
### 原因
- 使用者回報：開放區網後，第二位玩家加入 → 模型選擇 GUI 顯示「Can't get list」、放不出東西。
- 伺服器端同步與 1.12 相同且正常：JOIN 時（`RTMCore` 的 `ServerPlayConnectionEvents.JOIN`，條件 `isSMP() || openedLANWorld()`）
  `sendModelSetsToClient` 逐一送 `PacketModelSet`（名稱），最後 fixRTM `SentAllModels`。各執行緒的判斷實測：
  LAN 主機 Server thread `isSMP=false, openedLANWorld=true`；加入者 Render thread `isSMP=true`。
- 加入者端 `ModelPackManager#addModelSetName` 只收「自己已註冊的模型組」中找得到的名稱（`allModelSetMap.get(type).get(name)`）。
  **1.12 在主選單出現前就讀完模型包**，名稱一定找得到；本移植版的模型包在背景讀取，標題畫面先出現。
  若加入者在自己的模型包註冊完成前就連線（區網清單／伺服器清單／直接連線），伺服器只送一次的名稱全部被丟掉 →
  SMP 模型表為空：所有模型選擇 GUI「Can't get list」、物品只能用預設模型，放置的東西在客戶端查不到模型（dummy，看不見），直到重新連線。
  單人世界早已用 `ModelPackWaitScreen` 等待（WorldOpenFlowsMixin），多人連線沒有。
- 重現：加入者延後註冊模型包 90 秒（`-Drtm.mptest.packdelay`，僅測試用）→ 正式 jar LAN：加入者 SMP 表 0／4627、3 個 GUI 皆空、
  放下的列車／號誌／燈都是預設模型（3 PASS／12 FAIL）。
### 修正
- `mixin/client/ConnectScreenMixin`：`ConnectScreen.startConnecting`（伺服器清單、直接連線、區網清單、quick play 共用入口）在
  模型包建構完成前改顯示 `ModelPackWaitScreen`，完成後才連線 —— 與單人世界相同，等同 1.12「模型包讀完才能進遊戲」的時序。
  `addModelSetName`／`PacketModelSet`／`sendModelSetsToClient` 本身不變（1.12 語意）。
- `NGTUtil.openedLANWorld()`：專用伺服器上直接回傳 false（原本會載入 client 類別而丟例外；1.12 同樣會丟
  NoClassDefFoundError，但 RTM 只在 `isSMP()` 為 false 時才問，所以原本的呼叫點不受影響）。
### 多人自我測試（可重複執行）
- `sh tools/mptest.sh lan`：開發用客戶端開 rtmtest 副本並開放區網（埠 `MPTEST_PORT`，預設 25594；測試中關閉正版驗證），
  再啟動第二個客戶端（同一 JVM 參數的分身，遊戲目錄 `run_mp1`，mods 以 junction 指向主客戶端，結束後只移除 junction）加入。
- `sh tools/mptest.sh server`：`runServer -PrtmMptest`（世界 `run/mptest_world`）＋ `runClient -PrtmMptest=join` 與其分身，共 2 位加入者。
- `sh tools/mptest.sh prod-lan <遊戲目錄>`：正式 jar（`build/libs`）的無啟動器客戶端（RTM_RenderBench 的 classpath）；
  `MPTEST_PROPS=-Drtm.mptest.joinerpackdelay=90000` 讓加入者在模型包讀完前加入。
- 加入者做的事（都經由真正的客戶端操作與封包）：等 `SentAllModels` → SMP 表數量與伺服器比對 → 標記方塊 ×2 ＋ 空手右鍵建軌道 →
  列車物品開 GUI（清單數）選 TK5000、放上軌道 → 放原版石頭、號誌 GUI 選型、點石頭側面變號誌 → 燈（ModelMachine Light）GUI 選型、放置 →
  每項以 `/rtmmptest check` 由伺服器端確認。`[mptest] PASS/FAIL`，截圖 `docs/mp_<lan|server|prodlan>_*.png`。
- 已加入 `tools/regress.sh`（mptest_lan、mptest_server）。
- 專用伺服器上非 OP 玩家建軌道／放車輛會被 RTM 權限擋下（「need permission (editRail)」，1.12 行為），測試會在記憶體中給加入者
  editRail／editVehicle／changeModel／editOrnament／driveTrain（等同管理員 `/rtm permission add`，不寫入 permission.txt）。
### 結果
| 測試 | 修正前 | 修正後 |
|---|---|---|
| 開發 LAN（主機＋1 加入者，正常時序） | 模型 4627/4627、軌道、列車 PASS（號誌 FAIL 為測試本身錯誤，已修） | 全 PASS |
| 正式 jar LAN（＋MTR 4.0.5） | 15 PASS / 0 FAIL | — |
| 正式 jar LAN，加入者模型包延後 90 秒 | 3 PASS / 12 FAIL（SMP 表 0、GUI 空） | 15 PASS / 0 FAIL（等待畫面後才連線） |
| 開發專用伺服器＋2 加入者 | 加入即被踢（測試的 log 呼叫 `openedLANWorld` → client 類別例外，已修） | 伺服器 10 PASS / 0 FAIL，加入者 16＋15 PASS |
### 其他觀察（未改）
- 列車移動封包 `PacketVehicleMovement` 以 `sendToAll` 送給所有玩家（1.12 相同），遠處玩家的客戶端大量 debug log「[PVM] Entity is null or dead」。
- `NGTUtil.isSMP()` 在專用伺服器的非 Server thread／Netty 執行緒上會走 client 分支（1.12 Forge `getEffectiveSide` 同樣行為，會 NoClassDefFoundError）；目前未見觸發。
- Linux 專用伺服器若用 epoll（`use-native-transport=true`），Netty 執行緒名為「Netty Epoll Server IO」，`isServer()` 判斷為 false（1.12 Forge 同樣）。

## 多人安全性強化（wip/security，使用者決定 2026-11-12）
原則：只擋濫用，正常遊玩與 1.12 相同。程式中以 `port (security, user decision 2026-11-12):` 標註。
- PacketSyncItem（`rtm/network/PacketSyncItem#doMessage`）：唯一的送出者是 GuiSalesperson（只改自己的 ContainerNPC）。
  現在只接受「名稱＝送出者本人」、送出者正開著 ContainerNPC、且格子編號在該容器內；否則忽略（debug 記錄一次）。
  1.12 以名稱在送出者的世界找玩家，正常使用時找到的就是送出者本人，結果相同。
- PacketCollisionObj（`#accept`）：1.12 沒有 GUI，是每個客戶端在收到模型組名稱時自動送出碰撞面，伺服器採用最先送完的一組。
  現在只接受 RTM 視為 OP 的玩家（`PermissionManager#isOp`：專用伺服器的 OP；單人／區網同 1.12 全部視為 OP），且只限真實模型組、
  collisionParts 列出的零件（或 "-all"）；解碼時頂點數超過封包內容即拒絕（不再能讓網路執行緒配置巨大陣列）。
  **差異**：專用伺服器上，伺服器端的 collisionParts 碰撞要等開機後第一位 OP 進服才生效（客戶端自己的碰撞不受影響）。
- PacketMarkerRPClient（`#some`）：送出者有兩個——GuiRailMarker（右鍵標記開啟，送該標記）與 RenderMarkerBlock 拖曳錨點
  （送群組的核心標記，玩家可能離核心很遠；標記在 64 格內才會繪製、才能拖曳）。現在：目標必須是已載入區塊中的標記、
  玩家可修改（原版 mayInteract：出生點保護／世界邊界）、且未被 NGTLib 保護鎖為不可編輯；每個 RailPosition 只寫入已載入、
  可修改、位置相符、且在目標的標記群組範圍內（±2×railGeneratingDistance、高差 ≤2×railGeneratingHeight）的標記；
  玩家須在目標或其中一個標記的 72 格（64＋8 餘裕）內。不再對任意座標 getTileEntity（會載入／生成區塊）。editRail 權限照舊由 onMarkerActivated 檢查。
  客戶端 railGeneratingDistance 設得比伺服器大時，超出伺服器群組範圍的標記不會被寫入（伺服器本來也不會用它們鋪軌）。
- "getModelPack"（`ModelPackUploadThread#acceptRequest`，PacketNoticeHandlerServer 只加一個 if）：同一玩家的上傳仍在進行中、
  或距上次接受的請求未滿 5 秒時忽略。回覆仍照 1.12 協定廣播 "setConnected"／上傳給所有人。客戶端每 500 ms 重送到收到 "setConnected" 為止，所以不會卡住。
  "isConnected" 的全體廣播未改（mp-fix 負責該處理）。
- `/ngt`（`ngtlib/command/CommandNGT#canUse`）：權限 0 → 2（`/ngt <key>` 會讓伺服器在伺服器執行緒連線 Dropbox）。
  單人世界的擁有者不開作弊也可用（1.12 單人可用；`/ngt clearMedia` 本來就只在單人有效）；區網訪客需要 2。
- 新增輔助：`PacketCustom#getTargetPos`（不查方塊實體就取得座標）、`ProtectionManager#isUneditable`（不送聊天訊息的鎖定查詢）。
- 尚未處理（回報）：其他以 PacketCustom 指定方塊座標的 C→S 封包仍會對任意座標 getTileEntity（可能載入區塊）；
  "isConnected" 每次都對全體廣播；PacketCollisionObj 仍在網路執行緒寫入模型組（1.12 同）。

### 測試
- `./gradlew runServer -PrtmSectest`（新，SecurityServerSelfTest；FakePlayer，測試期間暫時 op "sectest_op"，結束時 deop）：
  26 項 PASS（連跑兩次）。濫用：改他人容器、超出範圍格子、無商人容器、非 OP 碰撞面、collisionParts 以外零件、未知模型組、偽造頂點數、
  遠距標記、未載入區塊（確認未載入）、非標記／群組外座標、保護鎖、出生點保護皆被擋；正常：自己的商人容器付款／取貨、OP 碰撞同步、
  GUI 改標記、離核心 85 格拖曳 60 格長軌另一端的錨點、OP 在出生點保護內編輯、用改過錨點的標記實際鋪軌、getModelPack 首次／他人／5 秒後重試。
- `-PrtmCommandtest`：/ngt 期望改為 0、1 無法使用，2 可用（107 PASS）。

## 免費車票與其他 C→S 封包強化（wip/vendor-sec，使用者決定 2026-11-14）
原則同 2026-11-12：只擋偽造封包，正常操作與 1.12 相同。程式中以 `port (security, user decision 2026-11-14):` 標註；
共用檢查在 `rtm/network/PacketGuard`（`canSee`＝已載入區塊且水平距離 ≤（伺服器視距＋1）×16；`inReach`＝已載入且 10 格內；
都先檢查區塊，不會因偽造座標載入／生成區塊）。
- **"vendor:ticket"／"vendor:ticketbook"**（PacketNoticeHandlerServer）：AE 行為（使用者決定，GUI 由另一個分支改），
  但只在送出者正開著 ContainerTicketVendor 且 `stillValid`（售票機方塊還在、8 格內）時才掉落；否則忽略（debug）。
  此 notice 改用 `server.execute`（與原版的關閉容器封包同一個佇列，順序不變），GUI 按鈕後立刻關閉也不會被誤擋。未加速率限制。
- **ThreadUtil 伺服器佇列**：任務丟出例外會離開 Fabric tick 事件而使伺服器當機（1.12 的 addScheduledTask 會攔截並記錄）。
  現在逐一 try/catch 並記錄。以前任何格式錯誤的封包（"setTrainTab,x"、"vendor"、未開工作台的 "StartCrafting"、
  "speaker,999,x"、沒有目標的 notice）都能讓專用伺服器停機。
- **PacketNBT（C→S）**：1.12 對任意實體（包括玩家：可改背包）、任意方塊實體（箱子內容）、任意玩家的手持物品套用客戶端 NBT。現在只接受：
  實體＝10 格內的 EntityNPC，且只套用 "menu"（GuiSalesperson 唯一改的欄位；NPC 背包、位置維持伺服器的）；
  方塊實體＝10 格內的 TileEntityPlaceable（撬棍偏移畫面）或 TileEntityMovingMachine（核心或其配對 10 格內，配對最遠 128 格）；
  手持物品＝送出者自己的、且是有設定畫面的物品（ItemWithModel、油漆工具、裝飾、MCTE painter／miniature），
  `Enchantments`/`AttributeModifiers`/`BlockEntityTag`/`EntityTag`/`Unbreakable`/`CanDestroy`/`CanPlaceOn`/`Damage` 保留伺服器原值。
- **PacketFilter（MCTE）**：未知濾鏡名稱會在找編輯器之前就編譯並執行封包內的 JavaScript（EditFilterCustom）＝任何客戶端可在伺服器執行程式。
  現在只接受送出者本人、有 MCTE 編輯器且有 useEditor 權限（1.12 沒有編輯器時本來就不會編輯）。
- **以封包內玩家名稱行動的封包**：PacketRTMKey（喇叭、ATS、升降、控制面板、開火）、PacketMCTEKey、PacketEditor、PacketResetSlot
  只接受送出者本人的名稱（名稱找不到時 1.12 傳 null，PermissionManager 會把 null 當 OP）。PacketResetSlot 另檢查格子編號。
  PacketEditorBlockData 只匯入送出者自己的編輯器。
- **PacketGenerator（MCTE）**：任何人可在任何已載入位置放任何方塊。現在需手持 MCTE generator（GuiGenerator 由使用它開啟，按鈕當下一次送完）。
- **"decoration:"**：模型名稱直接當檔名（`../../x` → 寫入伺服器任意位置的 .json）。名稱含 `/ \ :`、`..`、控制字元或超過 128 字即忽略。
- **"StartCrafting"**：須開著該工作台的 ContainerRTMWorkBench（1.12 未檢查就強制轉型）。**"setTrainTab"**：只改送出者自己。
  **"TMacro"**：司機 NPC 須在 10 格內。**"notch"／PacketSetTrainState／"DM"（DataMap）／PacketSelectResource**：目標須 `canSee`
  （客戶端只會知道視距內的列車／方塊；腳本照常）。**"speaker"**：編號 1–64。
- **PacketSignalConverter／PacketStationData／PacketArseSetSound**：目標須是對應方塊實體且在 10 格內（1.12 強制轉型、任意座標）。
  PacketMovingMachine 同上（核心或配對在 10 格內；目前 GUI 改用 PacketNBT，未送此封包）。
- **PacketFinishEditing（ARTPE）**：須開著 ContainerTrainPlacer，且其放置台方塊在 10 格內（容器本身 AE 永遠有效）。
### 需要使用者決定（未改）
- 售票機（AE 行為）與 ARTPE 放置台都會免費給物品（車票／編成物品）；只限開著容器時，但開著時可無限領取。是否加付款或速率限制？
- "speaker"：任何玩家都能改全伺服器共用的廣播音源清單（不需在喇叭旁、無權限）。
- "decoration:"：任何玩家都能以同名覆蓋他人的裝飾模型。
- MCTE：有 useEditor 權限的玩家可透過自訂濾鏡在伺服器執行任意 JavaScript（1.12 設計）；painter／generator 物品取得方式決定誰能大量改方塊。
- 撬棍偏移畫面的 PacketNBT 送整個方塊實體 NBT，因此也能改模型名稱（不檢查 changeModel 權限，1.12 相同）。
- GuiSalesperson：非擁有者按 ESC 也會送 menu（1.12 相同，仍接受）。
### 測試
- `runServer -PrtmSectest`：新增 29 項（偽造售票 notice 無容器→無物品、開著→車票＋回數券各 1、超出距離／方塊被拆→無；
  格式錯誤 notice 不中斷 tick；StartCrafting；RTM 按鍵他人名稱；NBT：NPC menu-only、遠距、箱子、原版劍附魔、油漆工具、他人手持；
  DataMap 遠距實體／未載入方塊；裝飾路徑；MCTE 濾鏡腳本未執行、generator；號誌轉換器距離；車站未載入區塊；ARTPE），
  合計 57 PASS / 0 FAIL 與 56 PASS / 1 FAIL（既有的不穩定項「marker: rail built with the edited anchors」）。

## 軌道不隨環境光變暗（2026-11-12，wip/rail-light）
- 使用者回報：高架橋下的軌道和露天處一樣亮，1.12 在陰影下會變暗（使用者截圖：左 1.12、右移植版）。
### 1.12 / KaizPatchX 的作法（兩者相同，沒有 texgen、沒有平滑光照）
- `RailPartsRenderer(Base)#tessellateParts`：整條軌道（所有段）在**一個** `PolygonRenderer.startDrawing(GL_TRIANGLES)`（＝glBegin）裡，
  每一段先 `tessellator.setBrightness(brightness[i])`（→ `GLHelper.setBrightness` → `OpenGlHelper.setLightmapTextureCoords` ＝ glMultiTexCoord2f）再畫該段的面。
  glBegin/glEnd 之間的 glMultiTexCoord 是**逐頂點屬性**，所以每段各用自己位置的光照（段內平坦、段與段之間階梯式），編進 display list。
- 每段亮度：K `getLightBrightnessForSkyBlocks(x,y,z,0)`、AE `getCombinedLight(pos,0)`（＝天光<<20|方塊光<<4，晝夜由 lightmap 貼圖處理）；
  0 時取上一格；K 另有「區塊光照未就緒就延後編譯」與 static render key（移植版已是 K 版，見 RailPartsRendererBase）。
- 重新編譯：核心位置天光每 200 tick 檢查一次，有變才重編（K/AE 相同，移植版相同；之後才蓋的屋頂要等核心天光改變或重新載入才反映，同 1.12）。
- 道碴（RenderRailBlock）：AE / 移植版為每個軌道方塊 `setBrightness`（NGTTessellator 本來就逐頂點）；K 是 ISBRH 的 `getMixedBrightnessForBlock`。未改。
### 原因（移植版）
- `LegacyGL.lightmap`（`compat/LegacyGL.java` 416–422）只改 uniform 狀態（`LegacyLightUV`）；`GL11.glBegin` 的 Mesh 沒有逐頂點 lightmap
  → 編譯 display list 時錄成「lightmap(b0)…lightmap(bn)、draw」，**整條軌道用最後一段的亮度**。
  月台屋頂下的雙線：左線最後一段在屋簷下＝整條暗、右線最後一段在外＝整條亮（docs/raillight_roof.png 中圖）。
### 修正（`compat/GL11`、`compat/LegacyGL`）
- glBegin/glEnd 之間的 `LegacyGL.lightmap` 同時寫入目前 Mesh 的逐頂點 lightmap（Mesh `brightness`，shader 走 `LegacyFlags & 2` 的 UV2），
  ＝GL 的 current texcoord 語意；狀態 uniform 照舊更新（glEnd 之後的繪製同 GL 沿用最後值）。glBegin 時以 `OpenGlHelper.lastBrightnessX/Y`
  作為 Mesh 的初始值（只有在 glBegin 內真的改了 lightmap 才切成逐頂點，否則與原本完全相同）。
- 只影響 glBegin 內改 lightmap 的繪製（軌道靜態部分；腳本若在 glBegin 內改亮度也同 1.12 變成逐頂點）。Tessellator/BufferBuilder 路徑不受影響
  （1.12 也是在 draw 時才送出，lightmap 屬於狀態）。未合併 wip/vehicle-brightness（軌道不使用 texgen 漸層）。
### 驗證（RenderBench 私有副本 p10010，yuzumi 月台屋頂下，無列車，1920×1080，正午，兩邊 gamma 同）
| 區域平均亮度（0–255） | 1.12 AE | 修正前 | 修正後 |
|---|---|---|---|
| 左線近處 | 103.3 | 52.7 | 102.0 |
| 右線近處 | 107.6 | 128.6 | 105.3 |
| 左線遠處 | 114.8 | 79.0 | 110.8 |
- 圖：`docs/raillight_roof.png`、`raillight_roof_down.png`（上：1.12、中：修正前、下：修正後）。
- FPS（15 秒，修正前 → 修正後）：rail_roof 638.7 → 626.1、rail_roof_down 320.2 → 314.3、switch_depot（軌道多）49.8 → 51.4，在誤差內
  （display list 頂點格式本來就含 UV2，沒有額外成本）。
- worktree `runClient -PrtmRailtest`、`-PrtmTraintest`、`-PrtmCulltest`、`-PrtmSignaltest`：0 FAIL（signaltest 2 PASS），Load errors 0 ×4；
  例外只有既有的（advertisement.json、minecraft:sounds.json、Lithium 類別、Swing NPE）。截圖與「同一 worktree 不含修正」的 railtest 差 0.04%（遠景）；
  與已提交的 docs/railtest.png 相比，第三軌包軌道相對道碴的位置不同，但修正前的程式也一樣（master 既有差異，非本修正）。

## 道碴／路基生成改為 KaizPatchX（使用者決定 2026-11-12：K，wip/rail-light 第 2 個 commit）
### K 與 AE 的差異（全部列出）
| # | 項目 | KaizPatchX 1.7.10 | AppleExtended 1.12（移植版至今） | 現在 |
|---|---|---|---|---|
| 1 | 佔用格（`RailMap#createRailList`）取樣 | 0..split-1 全部（split＝長度×4） | 1..split-2（頭尾各少一點） | K |
| 2 | 橫向寬度 | 中心＋左右距離 1..w 整格（w＝`ballastWidth>>1`） | 左右距離 i+0.25，i＝0..w（含 ±0.25，最遠 w+0.25） | K |
| 3 | yaw 換算 | `Math.toRadians`（double） | `NGTMath.toRadians(float)` | K |
| 4 | y | `(int) height` | `(int) height` | 兩者同；移植版用 floor（1.20 有負 y） |
| 5 | 同一欄只留最低 y、不放在起終點相鄰格、轉車台清單 | 同 | 同 | — |
| 6 | 地形轉寫（`setBaseBlock`，起點斷面沿線複製） | 只在起點標記 **Line2 開啟**時 | **每次**鋪軌 | K（含分段軌道路徑） |
| 7 | 道碴高度（`getBlockHeights`） | 軌道高度 + cant 項 **+ (Height − 0.0625)**；標記**不**抬高軌道 | 軌道高度 + cant 項；標記把軌道抬高 Height − 0.0625（`BlockMarker#onMarkerActivated` addHeight） | K |
| 8 | 坡道階梯、四角取最近點（SPLIT 128）、cant 左右 | 同 | 同 | — |
| 9 | 碰撞框 | getBlockHeights(0.0625) 平均、最低 0.0625 | 同（傳 THICKNESS） | 不變（傳 0.0625 時 K 公式加 0） |
| 10 | 繪製方式 | 每個軌道方塊各自在區塊網格畫（ISBRH），用**該方塊所屬軌道**的設定 | 軌道核心的 display list 畫自己清單上的每一格（重疊軌道會畫兩次、用畫的那條的材質） | K：核心只畫屬於自己的方塊 |
| 11 | 雪方塊道碴 | 無加厚（程式碼被註解） | +0.125 | K |
| 12 | 找不到核心／資料 | 整塊基岩方塊 | 清單位置沒有軌道 TE → 0.0625 高的平面基岩，並每 100 tick 重畫 | K：沒有核心的軌道方塊畫整塊基岩；沒有軌道方塊的位置不畫（區塊未載入時照舊稍後重畫） |
| 13 | 面、顏色、側面剔除、底面 | 側面：相鄰非不透明且非軌道才畫；底面：下方非不透明；上面必畫；0.8/0.6/1.0/0.5 | 同 | — |
| 14 | 光照 | `getMixedBrightnessForBlock` | 方塊位置的 combined light | 同值（軌道方塊不透光），不變 |
| 15 | 更新時機 | 區塊重建（旁邊放方塊立刻反映） | 核心 display list 只在重畫旗標時重建 | **未改**（需要改成區塊網格繪製，待決定） |
| 16 | canPlaceRail / breakRail / addRailBlock 規則 | 同 | 同 | breakRail 改用下述聯集清單 |
- railtest 方塊數（AE → K）：直線 48→48、曲線（1067mm_Wood）69→62、追加包曲線 32→23、分岐 112→105、坡道 12→12、高道碴直線 48→48。
### 已存在的軌道（不改世界中的方塊）
- 新增 `RailMap#getExistingRailBlockList`＝K 清單 ∪ AE 清單（`createLegacyRailList`，轉車台兩者相同、MTR 回傳空）。
  繪製（RenderRailBlock）與拆除（`breakRail`、AE 的 `clearBallast`）用聯集，只處理**屬於該核心**（或無核心）的方塊。
  - 1.7.10 KaizPatchX 轉換來的軌道（Niura／自撞／東杏）：之前用 AE 清單畫，K 才有的格子**沒畫道碴**、AE 才有的空位畫**平面基岩**並每 100 tick 重建
    display list；現在依實際方塊全部畫出、不再有假基岩。
  - 1.12.2 與移植版 ≤0.0.5 放的軌道：方塊不變，畫面相同（`-PrtmRailtestKeep`：AE 放的軌道用新程式畫，railtest/switch/slope 差異 ≤0.9%，
    全在高道碴那條），拆除時 AE 才有的格子也會清掉（不留孤兒方塊）。
  - **例外（待決定）**：Height ≠ 0.0625 的 1.12／舊移植版軌道，軌道當初已被 AE 抬高，現在道碴再加 (Height − 0.0625) → 道碴蓋過軌道
    （`docs/ballast_k_existing_height.png`，Height 0.5：道碴高 0.875、軌道被埋）。可選：維持（全 K）、或在世界轉換器標記 1.12 來源的核心沿用 AE 高度
    （移植版 ≤0.0.5 自己放的無法區分）。
  - 雪方塊道碴不再加厚 0.125（既有也一樣）。地形轉寫只影響新鋪的軌道。
- 新鋪軌道的 Height：照 K，軌道留在標記高度、道碴往上加厚；Height 大於枕木高度（約 0.3）時軌道會被埋（`docs/ballast_k_height.png` 右）。
### 驗證
- `runClient -PrtmRailtest` 新增坡道（終點高 4 格）與 Height 0.5 石頭道碴兩條、`railtest_slope.png`／`railtest_height.png`；
  `-PrtmRailtestKeep`（不清場、不鋪軌，只截圖現有軌道）。對照圖 `docs/ballast_k_{overview,switch,slope,height}.png`（左 AE、右 K）。
- 無法執行 1.7.10 客戶端；K 的對照依 KaizPatchX 原始碼（RailMap、TileEntityLargeRailBase、RenderBlockLargeRail、BlockMarker）逐行比對。
- 回歸（worktree，本 commit）：`-PrtmRailtest`、`-PrtmTraintest`、`-PrtmCulltest`、`-PrtmSignaltest`（2 PASS）0 FAIL、Load errors 0；
  `-PrtmMtrtest -PrtmWorld=<rtmtest 副本> -PmtrJar=…MTR-fabric-4.0.5+1.20.4.jar` **38 PASS / 0 FAIL**。train/cull/signal 截圖與已提交版差 ≤0.8%。

## 車體比 1.12 暗（2026-11-12，wip/vehicle-brightness）
- 使用者回報：台中捷運 yuzumi 月台的 TR-EMU845/846、10010 型，車體明顯比 1.12.2 AppleExtended 暗。
### 量測（RenderBench 私有副本 `p10010`，兩邊 gamma 0.0、正午晴天、8G；車尾端面 35×80 像素平均亮度，0–255）
| 視點 | 1.12 AE | 移植版（修正前＝K） | 移植版（`vehicleLightGradient=true`） |
|---|---|---|---|
| yuzumi_emu800 左車／右車 | 96.1 / 95.5 | 38.8 / 23.5 | 96.0 / 96.4 |
| yuzumi_10010 左車／右車 | 91.6 / 98.8 | 38.2 / 23.7 | 94.6 / 97.7 |
| emu800_far（車在均勻天光處）左／右／側面 | 93.8 / 97.2 / 70.6 | 120.7 / 123.5 / 81.5 | 95.4 / 97.6 / 68.5 |
- 圖：`docs/brightness_emu800.png`、`brightness_10010.png`、`brightness_far.png`（上：1.12、中：修正前、下：開啟漸層）。
### 原因：K/A 第 3 項「逐節光照漸層」
- AppleExtended `RenderVehicleBase.java:199,286`（`beginLightGradient` 378-460）：車體的 lightmap 座標不是單一實體亮度，而是取車頭／車尾
  （`trainDistance`，軌道高度 `floor(posY+0.5)`，`enableSmoothLight` 時 2×2 雙線性）的光照，以 lightmap 單元的 GL_EYE_LINEAR texgen
  沿車長線性內插。KaizPatchX（1.7.10）沒有漸層，整節車用實體位置的亮度；移植版依使用者決定（2026-11-11，第 3 項 K）採後者。
- yuzumi 月台：車體中心剛好在屋頂樑下（天光 9／右車 6），車端是 14 ⇒ K 整節用 9／6，比 1.12 暗很多；車在均勻光照處時反而略亮（中心 15、車端 14）。
- 其餘著色與 1.12 相同（emu800_far 開啟漸層後差 ≤2%）：MC 雙光源方向（世界固定）、環境 0.4／漫射 0.6、lightmap 取樣、法線都不是原因。
  裝飾物／設置物（月台柵欄）1.12 55.5 / 43.1、移植版 53.7 / 42.7，一致（不走漸層）。原版方塊（月台地面）1.12 96.9、1.20 87.6 是原版地形光照的差異，非 RTM 繪製，未處理。
- 注意：1.20 預設亮度（gamma）0.5、1.12 預設 0.0；比較兩邊畫面時要設成一樣。
### 修正（預設不改變行為）
- `LegacyGL.lightmapTexGen` / `lightmapTexGenPlane`：lightmap 單元的 GL_TEXTURE_GEN_S/T（GL_EYE_LINEAR，平面在呼叫時轉成 eye 座標，繪製時轉回物件座標）；
  shader `legacy_gl` LegacyFlags bit5：逐片段雙線性取樣 lightmap（＝1.12 lightmap 貼圖矩陣 1/256、+8 與 GL_LINEAR）。可錄進 display list，屬於 attrib 狀態。
- `GLHelper` 的漸層暫停／恢復（setBrightness / setLightmapMaxBrightness 暫停、enableLighting 恢復）改為實際切換 texgen（原本是 TODO 空函式）。
- `RenderVehicleBase`：移植 AE 的 `beginLightGradient` / `endLightGradient` / `isBodyMaxBright`（主體 NORMAL pass 與不亮燈的 LIGHT pass，同 AE），
  只在設定 `config/rtm.cfg` → `Model` → `vehicleLightGradient=true` 時生效（客戶端，即時）。**預設 false＝維持使用者的 K 決定**；要 1.12 的亮度請開啟，
  是否改成預設開啟待使用者決定。例外中斷時在 render 的 finally 關閉漸層，不會漏到下一個渲染器。
- 除錯：`-Drtm.debug.vehicleLight=true` 每台車每 200 幀記錄 packedLight、中心／車端光照、`getLightValue`、室內燈狀態（`[vehlight]`）。
### 測試
- 上表三個視點（1.12 / 修正前 / 修正後；開啟漸層的正式 jar 執行無新增錯誤）。
- worktree（預設設定＝漸層關閉）`runClient -PrtmTraintest`、`-PrtmModeltest`、`-PrtmOrnamenttest`、`-PrtmCulltest`、`-PrtmSignaltest`、`-PrtmGuitest`：
  0 FAIL（signaltest 2 PASS、guitest 36 PASS），Load errors 0 ×6；截圖與 master 的差異只有時序（列車位置、燈光效果）與隨機植物，亮度相同。
  例外只有既有的（authlib 401、advertisement.json、Lithium 類別、guitest 載入視窗的 Swing NPE，master 的 regress 紀錄也有）。

## 剩餘 GUI：工作台、油漆工具、裝飾方塊、相機、NGTLib 物品（wip/port-gui，2026-11-12）
- **NGTLib 配方系統**（`ngtlib.item.craft`）：1.12 把 RecipeManager 的配方註冊進原版配方表，所以 RTM 配方在原版工作台／玩家 2x2 也能合成，
  RTM 工作台（5x5）也能合成原版配方。移植：`RecipeManagerMixin` 在每次資料包載入後把 RTM 配方接在 CRAFTING 的資料包配方之後
  （同 id 的資料包配方優先，可用資料包覆寫）；序列化器 `rtm:shaped55`／`rtm:repair`（沿用 1.12 RecipeSorter 名稱）同步到客戶端。
  `ShapedRecipes55`（5x5，鏡像、位移比對同 1.12）、`RepairRecipe`（彈匣＋子彈補 1 發）、`LegacyIngredient`（每格：1.12 物品＋meta／多個 1.20 物品／物品標籤）。
  → 2026-11-23 起 RTM 自己的配方改為資料包 JSON，`RecipeManagerMixin` 只接附加模組用 `addRecipe` 註冊的配方（見「物品扁平化與配方資料包」）。
- **RTMRecipe** 移植（1.12 → 1.20 材料對照寫在類別開頭）：Blocks.STONE／DIRT 任意 meta → 扁平化後的各變種（花崗岩、粗泥土…）；
  砂岩（礦物辭典 sandstone）→ 砂岩＋紅砂岩全部；Blocks.PLANKS（plankWood）→ `#minecraft:planks`；鏡子配方的 GLASS／GLASS_PANE meta 0
  （blockGlass／paneGlass）→ 含 16 色；染料依 1.12 精確 meta（0 墨囊、4 青金石…）。煤→焦炭熔爐配方 = `data/rtm/recipes/coke.json`。
- **工作台**：ContainerRTMWorkBench（TransientCraftingContainer 5x5／5x1、64 tick 製作、生存消耗材料、軌道工作台道碴/高度/模型）、
  ContainerRecipe（客戶端：物品清單／配方頁）、GuiRTMWorkBench、SlotWorkBench、InventoryUneditable；方塊 openGui、TE startCrafting、
  PacketNotice "StartCrafting"／"workbench,..."。1.12 GUI 會把 `inventorySlots` 換成配方容器 → `client.AbstractContainerScreenAccessor`
  （@Mutable menu）；1.12 dragSplitting = 1.20 isQuickCrafting。
- **油漆工具**：PaintProperty、ItemPaintTool（潛行右鍵開 GUI、按住右鍵塗色，伺服器端）、GuiPaintTool。
- **裝飾方塊**：DecorationStore（世界 `ngt/rtm/decoration/*.json`，登入時讀取並廣播，同 1.12）、RenderDecoration（方塊＋物品）、
  GuiDecorationBlock、GuiSelectIcon、ItemDecoration 開 GUI、"decoration:" 封包。`deco*.png` 貼圖：1.12 TextureStitch 掃 mods 資料夾 →
  `client.SpriteSourceListMixin` 在方塊圖集來源清單載入時加入（RTM jar 內建 4 張直接列出）；GUI 的貼圖清單把 1.20 `block/x` 以 1.12 形式 `blocks/x` 列出。
- **相機**（view mode 4）：Camera（縮放 FOV、殘影、景深）、CameraKey/KeySet、GuiCamera、ItemCamera。1.12 的 dof.vsh/fsh 是舊 GLSL（gl_TexCoord、ftransform、ARB），
  1.20 core profile 無法編譯 → 同演算法改寫成 GLSL 150 全螢幕四邊形（深度讀回與曲線、高斯權重、8 層深度、2 pass、混合皆同 1.12），GL 綁定經 GlStateManager。
- **NGTLib 物品**：IItemRendererCustom／ItemRenderHandler（Fabric BuiltinItemRendererRegistry＋LegacyGL 區段）。ItemProtectionKey 採用 master（wip/port-net）的版本。
- 新 mixin：RecipeManagerMixin、client.AbstractContainerScreenAccessor、client.TextureAtlasAccessor、client.SpriteSourceListMixin。
  客戶端註冊集中在 `gui/RTMGuiClientInit`（RTMClient 一行）。
- 與 1.12 的差異／決定（port:）：
  - 保留 1.12 行為：同名配方後者覆蓋前者（Forge registry override）→ 補彈配方與 rtm:magazine_handgun／_rifle／_smg／_amr 同名，這 4 種彈匣在 1.12 只能補彈、不能合成（工作台清單仍列出）；alr／sr 可合成。→ 2026-11-13 使用者決定修正（補彈配方改名，見「配方調整、新配方、JEI／REI」）。
  - 保留 1.12 怪癖：RTM 工作台配方 "III/ICI/III" 的 I 未定義 → 只需正中央一個工作台（玩家 2x2 也可合成）。→ 2026-11-23 使用者決定修正（I = 鋼錠）。
  - 染料嚴格同 1.12：1.20 的藍色／黑色染料不能代替青金石／墨囊。→ 2026-11-13 使用者決定放寬（見「配方調整、新配方、JEI／REI」）。木板用 `#minecraft:planks`（含 1.20 新木材）。其他模組的礦物辭典成員不模擬。
  - 彈匣（有耐久）配方產出 3 個在 1.20 無法堆疊（平台限制，同既有耐久物品）。
  - 1.12 崩潰改為不崩潰：配方頁顯示補彈配方（1.12 null 格 NPE）、ShapelessRecipe 顯示（1.12 ClassCastException）、無 NBT 的保護鑰匙提示框（NPE）、
    deco 貼圖路徑不含 assets/（ArrayIndexOutOfBounds）。
  - 工作台在配方頁時調整視窗大小：1.12 會把配方容器設成玩家開啟的容器（之後不再同步），移植版維持工作台容器。
  - 相機：1.12 每個 RenderGameOverlayEvent.Pre（每幀約 12 個 HUD 元素）都呼叫一次殘影計數 → 以「頭盔前 2 次＋HUD 後 10 次」模擬；
    啟用中改變視窗大小時重建緩衝（1.12 會 GL 錯誤）；GL_CLAMP → CLAMP_TO_EDGE（NEAREST 下相同）。
  - 舊世界裝飾模型若引用 1.13 後改名的原版貼圖（如 `blocks/stone_granite`），顯示為缺失貼圖。
  - 1.12 FMLCommonHandler.firePlayerCraftingEvent／PlayerDestroyItemEvent（Forge 事件）無對應，略過。
- 與其他分支重疊：DecorationStore／RenderDecoration（wip/port-world 的裝飾方塊渲染也需要）、
  NGTCore／RTMCore／RTMClient／rtm.mixins.json／atlases/blocks.json／PacketNoticeHandler* 各為小幅集中修改。
- 測試：`-PrtmGuitest` 新增 30 項（GuiPortSelfTestSteps：原版 3x3／2x2 合成 RTM 配方、補彈、任意 meta 石頭、1.12 同名覆蓋、客戶端同步、
  生存模式工作台製作／取出／清單頁／配方頁／軌道工作台、油漆 GUI 與塗色、裝飾編輯器／貼圖選擇／存檔同步／放置、相機 HUD／景深／GUI、保護鑰匙），
  全部 66/66 通過，docs/guitest_gui_*.png。`tools/regress.sh`（合併 master 4597b65 後）：全部 rc=0、Load errors 0；sectest 1 FAIL
  （「marker: rail built with the edited anchors」）master 本身同樣失敗，與本分支無關。
- 修正（共用）：`NGTUtilClient.getIcon` 依 1.12 ResourceLocation 轉小寫、非法名稱回傳缺失貼圖（裝飾方塊預設模型的 "rtm:blocks/fireBrick" 曾讓物品渲染崩潰）。
- 景深效果的畫面未與 1.12 實機對照（無 1.12 參考截圖）。
## 軌道多的視點 FPS（2026-11-12，wip/rail-perf）
- 量測：RenderBench 私有副本 `switch_depot`（約 2.8 萬個 RTM 方塊實體），1920×1080、視距 12、20 秒。1.12 AE 197–217 fps，移植版 40–45 fps。
- JFR（render thread，含 native 取樣）：約 6 成時間在軌道腳本的 `renderRailDynamic` → 每個點每個零件 `glCallList` → `LegacyGL.draw`。
  1.12 的 glCallList 只是一次驅動呼叫；移植版每個網格用 `VertexBuffer#drawWithShader`：每次 glUseProgram＋上傳全部約 20 個 uniform
  （1.20 `Uniform#upload` 不看 dirty）＋以字串查 sampler 位置＋綁定／清除 sampler，結束再 `ShaderInstance#clear`（glUseProgram(0)、解綁貼圖）；
  另外每次 `LightTexture#turnOnLightLayer`（在 unit 0 綁 lightmap＋兩次 glTexParameteri）與 glBindVertexArray(0)。
- 修正（`LegacyGL.drawBound`，畫面不變）：
  - legacy_gl 程式畫完不清除；只要其間沒有別的 shader 被套用（`ShaderInstance.lastProgramId`，accessor mixin `ShaderInstanceAccessor`），
    下一次繪製只上傳**數值有變**的 uniform、經 GlStateManager 快取重綁 sampler 貼圖；否則照原本完整 `apply()`。uniform 值與 drawWithShader 相同。
    重新載入 shader（`setShader`）時先 clear，避免刪掉的程式仍為 current。
  - `turnOnLightLayer` 只在 shader texture 2 不是 lightmap 時呼叫。
  - begin()/end() 區段內不在每次繪製後解綁 VAO，區段結束與 `restoreVanillaState` 時才解綁。
- 結果（20 秒，兩次）：switch_depot 40.5／42.2 → **139.7／141.2 fps**（1.12：197–217）；rail_roof 301／348 → 689／555、rail_roof_down 351／198 → 258／245
  （輕量視點本身起伏大，修正後不低於修正前的範圍）。三個視點截圖與修正前相同（差異像素 ≤0.023%）。
- 其餘差距：每個網格仍是一次 glDrawElements（1.12 的 display list 在驅動內）；客戶端每 tick 走訪 2.8 萬個方塊實體 ticker（1.12 也有同樣的
  `update()`，1.20 每個 ticker 的額外成本較高），兩者都屬引擎差異，未改。

## 道碴隨相鄰方塊立即更新（使用者決定 2026-11-12：K 第 15 項，wip/rail-perf）
- K 的道碴在區塊網格（ISBRH）裡，區段重建時（旁邊放／拆方塊、光照變化）就重畫；移植版畫在核心的 display list。
- 作法（最便宜且觸發條件與 K 相同）：mixin `LevelRenderer#setSectionDirty(IIIZ)`（原版所有「區段需要重建」的入口：方塊變化會標記
  周圍 3×3×3 區段、光照更新也走這裡）→ `RailBallastInvalidator` 記下區段；每幀 `WorldRenderEvents.START` 時對每個區段走訪該區塊的方塊實體，
  位於該區段的軌道方塊所屬核心設 `shouldRerenderBlock`（下次繪製重建該核心的道碴 list）。軌道模型本身（K 也是 TESR）不受影響。
- 驗證：railtest 在鋪 rail 0 前於其 -X 側放一排石頭（側面被剔除），tick 190 拆掉，tick 199 檢查道碴 list 已重建
  （`[railtest] PASS ballast rebuilt after the neighbouring stone was removed (8 lists)`）；`docs/ballast_k_neighbor.png`。
- 效能：switch_depot 的 JFR 中道碴重建 1.2%（只在區段變動時）；同一時段交替量測 77.1 vs 77.5 fps（本機當時有其他負載）。
## 媒體方塊與 MSIMS（wip/port-media，2026-11-12）
- 「媒體方塊」＝內建包的 Light 機械：PictureMonitor、PictureMonitor1x1、ThinEBB、ThinMonitor、CameraMonitor、TweetMonitor
  （`_ModelMachine_MapMonitor.json` 檔名以 `_` 開頭，1.12 本來就不登錄）。方塊/TE/GUI/封包沿用既有的 Light 機械與 DataMap 編輯器，
  新移植的是腳本呼叫的 `NGTRenderer.renderPicture / renderEBB / renderMap / renderDesktop / renderWebCamera / renderTweet`
  與 `jp.ngt.ngtlib.renderer.media.*`（MediaBase、ImageBase、Picture、AnimatedPicture、GIF、ElectricBulletinBoard、MapRenderer、ScreenCapture）。
  KaizPatchX 沒有這些 API（1.7.10 呼叫會報錯），依 A 實作。
- `LegacyTextureUtil`：1.12 `TextureUtil` 的 glGenTextures / allocateTexture / uploadTexture（RGBA 儲存、只有 mip 0、GL_NEAREST、GL_REPEAT、
  ARGB int 以 GL_BGRA＋UNSIGNED_INT_8_8_8_8_REV 上傳）。偏離（平台）：不做 1.12 的 glDeleteTextures（core profile 刪除後同名無法再綁定），
  改由 glTexImage2D 重新配置，結果相同。
- MapRenderer：1.20 的 MapRenderer 以地圖 id 與 RenderType 繪製，故重現 1.12 `MapItemRenderer.Instance`：128×128 動態貼圖只在建立時依地圖顏色填一次
  （全部水色，1.12 ARGB 0xFF2D2DB4）、1.12 的 POSITION_TEX 四邊形與 blend/alpha 狀態；斷線（1.12 `clearLoadedMaps`）後貼圖變成全 0（1.12 同樣變透明）。
- ScreenCapture：macOS 上 1.20 客戶端維持 headless（見 GUI 段），`new Robot()` 丟 AWTException → 桌面螢幕不顯示（1.12 可以）。**與 1.12 的差異**。
- MSIMS：`MSIMS.registerLoadComplete()`（客戶端 CLIENT_STARTED、專用伺服器 SERVER_STARTING ≒ 1.12 FMLLoadCompleteEvent）建立 `mods/rtm/msims`；
  `TileEntityStation.setName` 在伺服器執行緒登錄車站（1.12 同樣只存不用、不移除）。
- `/ngt clearMedia` 呼叫 `MediaBase.clear()`（CommandNGT 屬 wip/port-cmd；1.12 只在非 SMP 時、在伺服器執行緒呼叫）。

### 修正（wip/media-fix，使用者決定 2026-11-13：「只加強大小限制與圖片檢查，其他不做」）
- **json `defaultData` 生效**：`ModelConfig#init` 先呼叫 `ResourceConfig#init`（1.12／AE 從未呼叫）。defaultData 只在 json 沒有 `defaultValues`
  時轉成 defaultValues（ThinEBB/ThinMonitor 不變）；`DataFormatter#initDataMap` 只補 DataMap 沒有的鍵，所以已放置的機械保留自己設定的值，
  只補上缺少的鍵（例：已設 scale 的 PictureMonitor 會多一個預設 url）。新放置的 PictureMonitor/CameraMonitor/TweetMonitor scale＝1、
  PictureMonitor1x1 UV 0–1、TweetMonitor keyword `@ngt5479`。影響所有追加包 json 的 defaultData（1.12 設計上的用途）。
  內建包 PictureMonitor／PictureMonitor1x1 json 的預設 url 原為已失效的 dropbox 連結（2026-11 為 404，依不變的重試規則會每幀重抓），使用者決定（2026-11-13）
  改為空字串 `url=(String)`：DataMap 仍有 url 鍵可在編輯器填寫；空 url 不發任何請求（腳本 `urlStr != ""` 才繪製，`Picture.create("")` 回傳 null，不快取、不重試、不崩潰）。
  CameraMonitor 通電時會顯示桌面擷取（1.12 原意；以前 scale 0 看不到）。
- **所有圖片型別都上傳**：`ImageBase` 其他型別（RGBA PNG TYPE_4BYTE_ABGR、RGB PNG／JPEG TYPE_3BYTE_BGR、灰階、16 bit…）以
  `BufferedImage#getRGB` 轉成 ARGB 上傳；TYPE_CUSTOM 只有 3 byte RGB 排列時走原本的 webcam 路徑，否則同樣用 getRGB。原有型別的路徑不變。
- **大小限制＋圖片檢查**（`MediaLimits`）：rtm.cfg 新分類 `Media`：`maxDownloadKB`（預設 4096 = 4 MB）、`maxImageSize`（寬／高上限，預設 4096 px），
  立即生效（客戶端）。Picture：先看 Content-Length，再邊讀邊數（chunked 也擋），超過即斷線；解碼前先由標頭讀寬高；
  非圖片、超過上限、解碼失敗 → 記一行警告（`[media] <url> rejected: …`），該圖片不顯示、**不崩潰**，且不再重抓（直到 `/ngt clearMedia`；
  1.12 對非圖片也只在第一幀 NPE、之後不再讀）。http GIF（.gif 圖片、EBB）同樣限制位元組數與每一幀的寬高，失敗回傳 null（AnimatedPicture 不重抓，EBB 照舊每幀重試）。
  正常圖片的解碼與 `ImageIO.read` 相同（第一個 reader、seekForwardOnly／ignoreMetadata、預設參數）。

### 保留的 1.12 行為（含安全相關，未修改）
- **網址讀取**：Picture 讀取 java.net.URL 能開的所有協定（http、https、ftp、`file:`、`jar:`）；
  GIF（.gif 圖片、EBB）以 "http" 開頭者讀網址，否則讀追加包資源。全部在**繪製執行緒同步**進行，**沒有逾時**（大小上限見上）。
  網址來自機械的 DataMap（GUI／PacketNotice 可設定），附近每個客戶端都會去抓：會洩漏客戶端 IP、可讓客戶端對其區網發 GET、慢速伺服器可讓客戶端卡住；
  `file:` 只能讀到本機並顯示給自己。
- 失敗重試：Picture 遇到 IOException（404、連不上）時貼圖 id 仍為 -1，**每一幀重新連線**（測試中 404 在約 5 秒內被請求 300–570 次）；EBB 讀取失敗也每幀重試。
- GIF：delayTime 0 → 除以零；缺 GraphicControlExtension → NumberFormatException；只取第 1 幀的延遲；忽略幀位移與 disposal；資源串流不關閉；
  幀數不限（每幀寬高與總位元組數有上限，但很多幀的大 GIF 仍可能用掉大量記憶體）。
- ScreenCapture（CameraMonitor、camera < 0、通電）每幀擷取整個桌面上傳為貼圖（只在本機顯示）。Java 17 （Windows）擷取結果的 alpha 位元組為 0，
  在 1.12 TESR 的 alpha test（GREATER 0.1）下很可能整面被捨棄；Java 8 上的 1.12 是否相同未驗證（測試刻意不把桌面畫進截圖）。
- CAMERA（網路攝影機）與 TWEET 在 AppleExtended 中 `create` 回傳 null（無函式庫），不繪製。
- MediaBase 快取（static HashMap）只由 `/ngt clearMedia` 清除；clear 從伺服器執行緒清除繪製執行緒使用中的 map（1.12 同樣無同步）。
- MapRenderer 的 render 不 push matrix，平移/縮放留給呼叫端（腳本自己 pop）。

### 測試
- `./gradlew runClient -PrtmMediatest`（`MediaRenderSelfTest`）：在 127.0.0.1 隨機埠起 HTTP 伺服器（調色盤 PNG、RGBA PNG、JPEG、內建 ebb_creeper.gif、404、文字檔）
  與 `file:` 網址，玩家在 600 格外放置 11 台機械並設定 DataMap（第 11 台 PictureMonitor 保留預設的空 url），再移過去；每張貼圖以 glGetTexImage 讀回與應上傳的圖比對。
  wip/media-fix：45 PASS / 0 FAIL：defaultData 生效（PictureMonitor scale 1＋空 url、PictureMonitor1x1 空 url＋UV 0–1、TweetMonitor scale 1＋keyword `@ngt5479`）、
  已有 scale 2.5 的 DataMap 保留 2.5 只補缺少的鍵、ThinEBB/ThinMonitor 的 defaultValues 不變；調色盤 PNG（http、file:）、RGBA PNG、JPEG、RGB PNG、
  寬 4096 的 PNG（剛好在上限）貼圖＝圖片（0 個像素不同）；寬 4097 PNG、高 4097 JPEG、4 MB+1 回應（有 Content-Length／chunked）、截斷的 PNG、文字檔
  皆被拒絕：兩次繪製都無例外、只請求 1 次；寬 4097 GIF 與非 GIF 的 .gif 網址：無幀、無例外、只請求 1 次；每個網址只抓一次；GIF 17／8 幀、250 ms、
  貼圖＝其中一幀；EBB（內建、http）；404 每幀重抓（不變）；預設空 url 的 PictureMonitor 不建立圖片媒體、不發請求；通電 TweetMonitor 無媒體；地圖全為 0xFF2D2DB4；桌面擷取（只在記憶體檢查，不截圖）；
  `MediaBase.clear` 後重新建立並再抓一次；MSIMS 資料夾與車站登錄。截圖 docs/mediatest_overview.png、_pictures（RGBA PNG／JPEG 現在有畫面）、_ebb、_map_404。
  （修正前 master 的 34 PASS 版本斷言的是 1.12 的失敗行為：RGBA/JPEG 不上傳、非圖片 NPE、沒有 defaultData。）
- 開發環境：run/mods 以 hard link 建立（不是 junction），因為 MSIMS 會在 mods 底下建立 `rtm/msims`，不應寫進主工作目錄的 mods。
  媒體機械都在內建包，所以 mods 可以是空資料夾（wip/media-fix 即如此；mods 為空時 MSIMS 資料夾建在 build/classes 底下，仍 PASS）。

## 追加包管理：載入模式與遊戲中重新載入（第 1 階段「載入核心」，wip/packmgr-1，2026-11-13）
使用者決定（2026-11-13）：新增 `config/rtm.cfg` 的 `ModelPack/packLoadMode`，預設 `mods`（與以前完全相同），`resourcepacks` 為新模式；
- 預設值改為 `resourcepacks`（使用者決定 2026-11-30，0.3.0-beta 起；原為 `mods`）。已存在的 rtm.cfg 保留原值；`fromConfig` 只有 `mods` 讀成 MODS，其餘（未知、空白）都讀成 RESOURCEPACKS。
切換立即生效（觸發重新載入，不需重開）。第 2 階段（追加包畫面、多人重送、OP 指令）會接在下列 API 上，本階段不做 UI。

### 模式
- `mods`（預設）：fixRTM `FIXFileLoader.getModsOrJars` 掃 mods/ ＋ jar-mods-cache，與 master 相同。
  驗證：固定建構順序（`-Dfixrtm.modelPackLoadSpeed=1`）下 master 與本分支的模型組 dump（LoadBench 格式，4627 組含幾何 hash）**逐位元組相同**，Load errors 0。
- `resourcepacks`：`<gameDir>/resourcepacks/rtm/` 內的 zip / jar 檔與資料夾（直接子項目，id = 檔名）。切換到此模式時、以及此模式啟動時自動建立資料夾。
  mods/ 內的追加包不載入；RTM 內建內容（BuiltinModelPack / rtm_builtin）一律載入。
- `config/rtm_modelpacks.json`：`{"version":1,"enabled":["最上面.zip", ...]}`，啟用的追加包與順序（同原版資源包畫面的「已選取」清單，第一個 = 最上面 = 優先度最高）。
  - **同名規則**：同名模型組（json 的 name）與同路徑資源（貼圖、腳本、聲音、sounds.json 以外的檔案），**較上面的包勝出**；內建內容在所有包之下（包可以蓋掉內建）。
    實作：json 登錄順序 = 內建 → 最下面的包 → … → 最上面的包（後登錄者覆蓋，同 1.12 的 map put）；資源查找（FIXFileLoader.getResource、RTMPackResources）依優先度順序，先找到者勝。
    `mods` 模式維持原本行為（掃描順序 / HashSet 順序，未改）。
  - **新發現的包預設停用**（出現在清單但不載入，直到啟用）。例外：rtm_modelpacks.json 還不存在時（第一次使用此模式）資料夾內已有的包依字母順序啟用並寫檔；
    一般情況是切換時資料夾才剛建立、是空的，所以之後放進去的包都從停用開始。
  - 清單中但檔案不存在的 id 會保留（檔案放回來就會再載入），不載入。id 不得含路徑分隔字元。
  - resourcepacks/rtm 內的 `.jar` 視為追加包（橋接到資源包），不是 Fabric 模組。
- 設定畫面（Mod Menu → RTM）：`packLoadMode` 為循環按鈕（`LegacyConfiguration.Property#setValidValues`），四語系 tooltip（`rtm.config.packLoadMode.tooltip`）。

### 遊戲中重新載入（`jp.ngt.rtm.compat.pack.RtmPackManager`）
1. 背景執行緒「RTM pack reload」：`FIXFileLoader.rescan()`（依模式重建包清單；未變更的 zip 沿用已開啟的 instance，新增／移除的檔案會被發現，
   移除或在磁碟上被改過的包先留著，等重新載入結束才關閉）→ `PackLoadReport.resetForReload()` → `ModelPackManager.beginStaging()`
   （json 登錄與失敗模型移除寫到新的暫存 map，`allModelSetMap` 照常提供目前的模型組）→ 與開遊戲相同的 `ModelPackLoadThread`（reload 模式：
   不等伺服器包、失敗不出 crash report（VirtualMachineError 例外）、不動 modelConstructed）與 fixRTM 平行建構。這段期間世界中的列車／設置物照舊用舊模型繪製與運作。
2. 提交（一步完成，`ModelPackManager.commitStaging()`：各類型的 map 以新 map 取代、`generation` +1）：
   - 單人／LAN 主機：在 client thread 上把提交丟給 integrated server thread 執行並等待（兩個執行緒都停在安全點，伺服器不會看到半套狀態；60 秒沒回應時改在 client thread 提交並記錄警告）。
   - 沒有 integrated server（標題畫面、連線到多人伺服器）：client thread。
   - 專用伺服器（`reloadServer(server, …)`）：server thread。
3. 提交後（client，`PackReloadClient.afterCommit`）：連線到多人伺服器時以伺服器送來的名稱重建 smpModelSetMap（`addModelSetName` 現在會記住名稱）；
   刪除被取代那一代的 display list（`PackGLTracker`）；包清單有變動時重建 `RTMPackResources`、釋放只由被移除的包提供的貼圖（`TextureManager.release`），
   再做一次資源重新載入（新貼圖／聲音；SoundEngine 重新初始化，停止從舊包串流的聲音）；完成後 `FIXFileLoader.closeRetired()` 關閉不再使用的包。
- 失敗時 `abortStaging()`，舊模型組保留（包清單已是新的掃描結果）。重新載入中的再次要求合併為結束後的一次。
- **物件跟上新模型組**：`ResourceSet.packGeneration`（登錄時的世代）與 `ModelPackManager.generation` 不同時，`ResourceState.getResourceSet()` 重新查找。
  沒有重新載入時 generation 永遠是 0，行為不變。軌道（`TileEntityLargeRailCore.checkPackGeneration`）在世代改變後釋放並重新編譯自己的 display list。
- **模型不見的物件**：查不到時拿到 RTM / fixRTM 的 dummy 模型組（不顯示或顯示佔位），**模型名稱不變**；伺服器端也不會改寫。檢查過的路徑：
  `ResourceState.readFromNBT`（只在 NBT 名稱非空時設定）、`getResourceSet`（從不改名稱）、`writeToNBT`（寫原名）、`ResourceStateRail` / `WithBlock` / `Signboard`
  （只呼叫 super）；其他 `setResourceName` 只出現在放置物品、舊版 NBT 轉換（NPC version<1、Connection 舊 type id、旗／號誌牌／招牌舊 key）、
  號誌設定、貨車從物品生成時（`EntityFreightCar`：新生成的貨櫃若是 dummy 才設成預設），都不依模型組是否存在而改寫已存在的物件。重新啟用包即恢復。
- `PackReloader`（標題畫面 ReLoad Packs）改走同一個重新載入（保留 1.12 Swing 進度視窗）；`-Drtm.legacyPackReload=true` 可回到 AE 的「清空再載入」。
  `AEScriptRenderSelfTest` 的「重設」檢查改為「出現新世代」。

### 釋放檔案（停用的包可在遊戲執行中刪除／改名）
- `FIXModelPack.close()`：ZipModelPack 關閉 ZipFile（關閉後查找回傳 null，不丟例外）。啟用中的包保持開啟。
- `NGTFileLoader`：json 登錄期間的 archive 索引在登錄結束且其所有串流關閉後關閉（原本等 GC 的 cleaner）；非索引的 `getStreamFromArchive`
  回傳的串流關閉時一併關閉 ZipFile（原本同樣留給 cleaner）。內容位元組不變。
- Groovy class loader：原本就在載入結束時關閉（`clearCache`）。資源包橋接本身不持有 handle。聲音串流：資源重新載入時 SoundEngine 重新初始化而關閉。

### 第 2 階段可用的 API（`RtmPackManager`）
- `listPacks()` → `PackInfo(id, file, displayName, builtin, enabled, order, present, modelCount, errorCount, failedModels)`（只列檔案，不開檔；
  modelCount 依模型組的 json 路徑歸屬、failedModels 來自 PackLoadReport）。
- `setEnabledPacks(ids 由上而下)`（不存檔不套用）、`apply(progress)` = 存 rtm_modelpacks.json + 重新載入；`reload(progress)`；`reloadServer(server, progress)`；
  回傳 `CompletableFuture<Result>`（在 client／server thread 完成），`addReloadListener`（第 2 階段：完成後重送模型清單給 LAN／伺服器玩家）、`isReloading()`、`lastResult()`。
  progress（`Status(bar, value, max, label)`）在重新載入執行緒上呼叫，UI 需自行切到 render thread。
- `onModeChanged`（由 `RTMConfig.syncConfig` 呼叫；啟動時第一次 sync 只設定模式）。

### 測試（2026-11-13）
- `runClient -PrtmPackmgrtest`（`jp.ngt.rtm.client.PackManagerSelfTest`，rtmtest 世界不存在時立即結束，25 分鐘看門狗）：
  1. mods 模式啟動：4627 組（mods/ 4346）、57 個包檔、Load errors 0；`-Drtm.packmgrtest.dump=<file> -Dfixrtm.modelPackLoadSpeed=1` 的 dump 與 master 逐位元組相同。
  2. 遊戲中把設定改為 resourcepacks：資料夾建立、mods/ 的模型組 0、只剩內建 281 組、rtm_modelpacks.json 寫出（空清單）。
  3. 從 run/mods 複製 Toukou 列車包、台鐵機械包與其相依包（ScriptsSoundLib、Wire51）：列為停用 → 啟用並 apply：模型出現、各包模型數、開啟的 zip 只有這 4 個；
     放置 TK5000-1 列車與 SignalPole_1A 號誌柱（docs/packmgr_enabled.png）。
  4. 停用列車包：列車模型組消失，伺服器實體（存檔 NBT）與 client 都保留名稱、使用 dummy；號誌柱不受影響；該 zip 在遊戲中改名／改回／刪除／放回皆成功
     （docs/packmgr_train_disabled.png）。再停用機械包：號誌柱同上，存到磁碟的 chunk 內 block entity 仍是原名稱（docs/packmgr_all_disabled.png）。
  5. 重新啟用：兩者恢復使用包內模型（docs/packmgr_reenabled.png），伺服器端模型組恢復。
  6. 連續 apply ×5：LegacyGL display list 116 → 116、追蹤中的包 list 102 → 102、貼圖數不變、開啟的包 4；被取代的模型組（408 組）GC 後全部回收（WeakReference）。
  結果：**51 PASS / 0 FAIL**。每次重新載入約 1.4–3 s（4 個包）。
- 迴歸（mods 模式預設）：`runServer -PrtmAutostop` 8 PASS / 0 FAIL、Load errors 0；`-PrtmTraintest`（TK5000-1 與 223-2000 放置、行駛、駕駛、座位正常）、`-PrtmModeltest`（done，noShader 0）、
  `-PrtmGuitest` 66 / 0、`-PrtmAEScripttest`（標題畫面 ReLoad Packs 改走新的重新載入）33 PASS / 0 FAIL，皆 Load errors 0。
- 開發環境：worktree 的 run/mods 以 hard link 建立；rtmtest 世界為主工作目錄的副本。

### 未處理／第 2 階段
- 重新載入後 heap（GC 後）每次約增加 5 MB：舊模型組都已回收，增加的是 Nashorn dynalink 的 `BiClassValue` / `ClassValue` 連結快取
  （每個新腳本引擎在長壽類別上留下的項目）與一般世界資料；需要時改為共用 Context 或釋放連結快取（會改變腳本引擎語意，需使用者決定）。
- 渲染腳本自己用 `GLHelper.generateGLList` 建的 list 不追蹤（隨舊引擎不再使用，但 LegacyGL 中仍留著；1.12 的 deleteGLList 也從未真正刪除）。
  車輛 NGTO（`vngto`）等每個實體自己的 list 不會因重新載入而重建。
- **記憶體**：遊戲中的重新載入在新模型組建好前保留舊的，峰值約為兩份模型資料（55 包約 2.8 GB × 2，-Xmx4G 不夠）。
  標題畫面（沒有世界、沒有連線）時先丟掉舊模型組再載入（同 AE；期間 modelConstructed=false，世界不會在這時開啟），-Xmx4G 下 55 包可重新載入。
  大型包組在遊戲中重新載入需要足夠的 heap；第 2 階段 UI 可在 heap 不足時提示回標題畫面再套用。
- 停用的包的物件以 fixRTM dummy 顯示（紫黑佔位方塊，與未安裝模型相同），docs/packmgr_all_disabled.png。
- 重新載入失敗時舊模型組保留，但包清單已是新掃描結果（重新載入期間舊模型組的延遲讀取會查新清單）。
- 多人：LAN／伺服器重新載入後重送模型清單給玩家（`addReloadListener` 掛點）、專用伺服器 OP 指令、client 端以 `useServerModelPack` 下載的包仍放在 mods/
  （resourcepacks 模式下不會載入）。
- 追加包畫面（原版資源包畫面樣式、拖曳排序、pack.png / 說明顯示）。

## 追加包管理 第 2 階段：畫面、多人、指令、語系（wip/packmgr-1，2026-11-13）

### 「RTM 追加包管理（ModelPackManager）」畫面（`compat.pack.gui.PackManagerScreen`）
- 版面與操作同原版資源包畫面（PackSelectionScreen / TransferableSelectionList）：左「可用」、右「已啟用（越上面越優先）」，兩個清單同為半透明面板、標題在清單上方。
  每列：32×32 圖示（滑鼠移上時顯示原版的箭頭精靈 `transferable_list/select|unselect|move_up|move_down` 及其 highlighted；左清單 → 啟用到最上面，
  右清單左半 → 停用、右上／右下 → 上移／下移），名稱（過長以「…」截斷），第 2 行模型數（左清單為「未載入」、檔案不存在為紅字），
  有失敗模型時第 3 行紅字「N 個載入失敗－點選查看詳情」：滑鼠移上列出前 10 個、點選開啟 `FailedModelsScreen`（模型、類型、檔案、原因）。
  鍵盤同原版：Enter 啟用／停用、Shift+↑／↓ 移動；雙擊在兩清單間移動。清單高度取整數列，不會有半列被切掉（其餘捲動）。
- 圖示：同原版規則讀取包根目錄的 `pack.png`（必須是正方形，否則記錄警告並用預設圖示；大小不限，畫在 32×32），在背景執行緒讀進記憶體後
  立刻關閉 zip（停用的包不會被佔用），在 render thread 註冊 DynamicTexture；畫面關閉／重新掃描時釋放。預設：`assets/rtm/icon.png`
  （注意：目前這張是 Fabric 範本的「Mod ID」圖，需要換成 RTM 圖示）。
- 下方按鈕只有：開啟資料夾（tooltip 顯示絕對路徑；標題下只顯示相對路徑 `resourcepacks/rtm/`）、重新掃描、完成、取消。
  完成 = 有變更時 `RtmPackManager.apply`，顯示 `PackReloadProgressScreen`（render thread 讀取重新載入執行緒發布的不可變狀態；
  階段名稱有翻譯，模型名稱等 1.12 進度文字照舊），結束後顯示結果並回到原畫面。進度畫面不暫停遊戲（提交需要 integrated server thread）。
- mods 模式：唯讀列出 mods 內的包，按鈕「在這裡管理追加包（resourcepacks 模式）」確認後切換設定並重新載入。
- 記憶體：在世界中、可用 heap < 目前模型資料估計（`ModelPackManager.estimateModelDataBytes`：載入的面數 × 340 bytes，依 55 包 830 萬面 ≈ 2.8 GB 校正）時，
  先警告並建議回標題畫面再套用（可選「仍要重新載入」）。
- 開啟方式：暫停選單左上「RTM 追加包」按鈕、標題畫面右上（ReLoad Packs 下方）、按鍵 `key.rtm.packmanager`（RTM 分類，預設未設定）。

### 多人
- (a) 伺服器（專用伺服器或開放 LAN 的 integrated server）的重新載入成功後，`RtmPackManager.installServerListResend` 對每位連線玩家（主機本人除外）
  重送模型清單（`sendModelSetsToClient`：count 0 清空 → PacketModelSet… → SentAllModels）。
- (b) 加入者自己重新載入後，以 PacketNotice `rtmRequestModelSets` 向伺服器要清單；伺服器每位玩家 5 秒最多受理一次（同 getModelPack 的限流），
  只在會送清單的伺服器（專用／LAN）回應。
- (c) 收到完整清單（SentAllModels）時：`ModelPackManager.resolveEpoch` +1（ResourceState 重新查找一次；軌道重編），比對伺服器的名稱與本地模型組，
  缺少的在聊天欄以黃字提示「此伺服器使用的 N 個模型未安裝：前 5 個…（完整清單見 latest.log）」，完整清單寫入 log（`type: name`）。
- `ResourceState` 改為比較 `resolveEpoch`（重新載入提交與每次完整清單時 +1；沒有這兩件事時永遠 0）。

### 伺服器指令（`compat.pack.PackCommands`，權限 2，同 `/rtm packs`）
- `/rtm packs`：載入摘要（不變）。`/rtm packs list`：模式與各包（`[*]` 內建、`[n]` 啟用順序、`[x]` mods 模式、`[ ]` 停用、`[?]` 檔案不存在）、模型數、錯誤數。
- `/rtm packs enable <pack>`（加到最上面）／`disable <pack>`：存到 rtm_modelpacks.json，以 `/rtm packs reload` 套用；mods 模式時回覆如何切換。
  `<pack>` 以 greedy string 接受含空白的檔名，Tab 補完（enable：停用中的包；disable：啟用中的包）。
- `/rtm packs reload`：專用伺服器在 server thread 提交；LAN 主機經 client 重新載入；完成後回覆時間、包數、模型組數、略過數。
- 訊息用 `Component.translatableWithFallback`（客戶端顯示翻譯，伺服器主控台顯示英文）。

### 語系
- 新增鍵（en_us / zh_tw / zh_cn / ja_jp）：`rtm.packmgr.*`、`key.rtm.packmanager`。
- 稽核（scratchpad/langaudit：REPORT.txt、matrix.tsv、hardcoded.txt）：四語系合併後的 477 個使用中的鍵，補上 en_us 115、zh_tw 12、zh_cn 28、ja_jp 8 個
  （只補程式實際用到的鍵；1.12 的 en_US.lang 多是 1.7.10 舊鍵名，所以英文缺最多），包含任何語系都沒有的 `key.rtm.pantograph`、
  `key.rtm.destination_prev/next`、`rtm.legacyWorld.backupQuestion/backupWarning`。
- 修正：zh_CN `key.rtm.chime_next/prev` 互換、zh_TW `gui.npc.can_not_sell` 仍是英文、四個 json 的 `vehicleLightGradient.tooltip` 含原始換行（改為 `\n`）。
- 保留：ngtlib en_US.lang 的 `gui.done=Apply & Done`（1.12 同，英文時原版的 Done 也顯示這個）；zh_TW `bullet.6`「40cm 彈」（1.12 原文，未確認）；
  `message.converter.mode<N>` 任何語系都沒有（1.12 同）。
- 寫死的文字：208 處，其中 200 處 1.12 / KaizPatchX 原本就寫死（指令回覆、GUI 標籤等，保留原樣），移植新增 8 處：
  CommandMCTE 的 MEGA_CITY 說明、RTMConfigGuiFactory 的 Reset / Undo / Apply globally、資源包名稱「RTM add-on packs」×2、「legacy placeholder」×2。

### 測試（2026-11-13）
- `-PrtmPackmgrtest`：第 1 階段全部項目＋空的畫面（docs/packmgr_screen_empty.png）、256×256 pack.png 顯示為圖示、非正方形用預設圖示、
  畫面開著時可刪除該 zip、暫停選單按鈕開啟畫面（docs/packmgr_screen.png）、以滑鼠點圖示箭頭停用／啟用（最上）／下移兩次（docs/packmgr_screen_moved.png）、
  完成 → 進度畫面（docs/packmgr_progress*.png）→ 重新載入成功、順序已存檔。**59 PASS / 0 FAIL**。
- `runServer -PrtmCommandtest`：新增 `/rtm packs list`（等級 1 不可用）、mods 模式 enable 回覆、Tab 補完、reload。
  128 PASS / 0 FAIL（以主工作目錄 run/world 的副本執行。在 worktree 新建的世界上 `/rtm dat` 的 formation 數檢查即使不執行 reload 也失敗，換成主工作目錄世界的副本就通過，屬於測試世界的差異）。
- mptest（tools/mptest.sh，加入者最後多做：要求伺服器重新載入 `/rtmmptest reloadpacks` → 再收到一次完整清單；自己切到 resourcepacks 模式且不啟用任何包 → 重新載入後向伺服器要清單 → 聊天提示缺少的模型）：
  lan：主機 3 PASS / 0 FAIL、加入者 17 PASS / 0 FAIL（伺服器端 5 PASS）；LAN 主機在遊戲中重新載入 55 包需要兩份模型資料，mptest 的 LAN 主機改用 -Xmx7G。
  server：伺服器 10 PASS / 0 FAIL，兩個加入者 18 / 17 PASS、0 FAIL；兩者都在伺服器重新載入後再收到清單（4627 → 4627），切換後提示缺少 4346 個模型。
- `-PrtmGuitest` 66 / 0。`-PrtmCommandtest` 的 `/usage` 期望值改為伺服器的翻譯（語系稽核把 `usage.none` 加進 en_us.json 後，伺服器端也會翻譯）。

### 發行說明用文字
- **RTM 追加包管理畫面**：暫停選單／標題畫面的「RTM 追加包」按鈕（或自訂按鍵）開啟，操作同原版資源包畫面：啟用、停用、調整順序（越上面越優先）、
  查看載入失敗的模型；按「完成」後在遊戲中直接重新載入，不需重開。
- **新的追加包載入模式**：`config/rtm.cfg` → `ModelPack` → `packLoadMode=resourcepacks`（或在畫面中切換）後，追加包改放在 `resourcepacks/rtm/`，
  只載入啟用的包；停用的包可在遊戲執行中刪除或替換。預設 `mods` 與以前相同。
- 多人：伺服器重新載入後自動重送模型清單；自己沒有安裝伺服器使用的模型時，聊天欄會提示缺少哪些。
- 伺服器指令：`/rtm packs list | enable <包> | disable <包> | reload`（OP）。
- 語系：補齊英文、繁中、簡中、日文的缺漏翻譯。

## 玩家下車位置：原地下車（使用者決定 2026-11-13，wip/dismount）
- 新設定 `config/rtm.cfg` → `entity` → `dismountInPlace`（預設 true，伺服器端，立即生效）：玩家從列車（駕駛座＝列車本體、座位＝EntityFloor）下車時
  留在原本坐的位置，由列車地板（EntityFloor／模型 collisionParts）接住。該位置（站立的玩家碰撞箱）與方塊重疊時改用 1.12 的車旁位置。
  false = 1.12 `EntityVehicleBase#fixRiderPosOnDismount`（碰撞箱 maxX+0.5／minX-0.5，依視線選邊）。
- 只影響「玩家 × 列車」：生物、NPC（EntityAITravelByTrain 的 `floor.onDismount`）、汽車／船／飛機維持 1.12。
- 用戶端不再執行玩家的位置修正（1.12 在用戶端的 removePassenger 也會跑）：由伺服器以自己的設定決定，1.20 在乘客變更封包之後立刻重送該玩家位置
  （ServerEntity#sendChanges／ServerEntityMixin），所以用戶端的設定值不影響結果。
- 調查結果：原先推測「teleportTo 的位置封包比 SetPassengers 先到，用戶端仍在騎乘而被拉回座位」**不成立**。master（d6d1221）上以真實潛行鍵下車，
  單人與專用伺服器（mptest）都確實移到車旁，用戶端＝伺服器（駕駛座離座位 3.17／4.05 格，座位 1.02～2.72 格），因為伺服器在 SetPassengers 之後
  會再送一次位置。原地下車因此是新加的行為，不是修正。
- 測試：`runClient -PrtmDismounttest`（DismountSelfTest：停止的 TK5000，駕駛座與座位，原地／座位被方塊填滿→車旁／設定 false→車旁，
  40 tick 後比較用戶端、伺服器、座位）6 PASS / 0 FAIL；`tools/mptest.sh server` 主加入者多做 4 項下車檢查（`/rtmmptest dismountmode`、`/rtmmptest pos`），
  伺服器 10 / 0，加入者 22 / 0、17 / 0。`-PrtmEntitytest` 103 / 0。`-PrtmTraintest` 正常結束（下車後的位置現在是座位）。
- 追加調查（EMU800，2026-11-13）：使用者回報的 TR-EMU845_1（[RTM] TR-EMU800 Pack_ATPver，`collisionParts: ["imr_2"]`）座位下車。
  以 master 的 `EntityVehicleBase`（d6d1221）＝ 1.12 路徑測試：空地上 22 個座位 × 左右兩個視線方向、駕駛座，全部移到車旁（車體外側 local x ±1.93），
  用戶端＝伺服器。imr_2 的尺寸箱 x ±1.43、z -10.42～5.99（地板面，y 0.18～0.25），|vec| 最大 8.5，未超過 16，沒有略過 teleport；
  座位位置是 1/16 格（seatPos 92 → 5.75 格），沒有異常的偏移。專用伺服器上單一零件的模型永遠不會算出尺寸箱（伺服器端只在 status 1 時
  initAABB，單一零件的面全是 status 2），getSizeBox() 為 null → 預設箱 ±1.5，同樣在車旁；與 AE 1.12 程式相同，不是移植錯誤。
  唯一重現「回到座位旁」的情況：車旁的 1.12 位置在方塊裡（測試：2 格高的月台，頂面高於座位）。1.12 照樣 teleport 進方塊（getDismountY 的結果
  未使用，AE 原樣），用戶端把玩家往空處推出 → 推回車內，停在座位旁 0.13 格、軌道高度。這是忠實的 1.12 行為，未修改。
  dismountInPlace=true 時 EMU845_1 的所有座位、駕駛座、方塊填滿、月台情況都在原地（或回退到車旁）正確。
  測試只載入 RTM-Toukou_Train、[RTM] TR-EMU800 Pack_ATPver、RTM-ScriptsSoundLib（兩者的聲音腳本）：`-PrtmDismounttest` 83 PASS / 0 FAIL（＋3 筆 1.12 月台 NOTE）。

## 指令 Tab 補全（wip/cmd-tab，2026-11-13）
- 問題：1.12 指令移植成 Brigadier 的 greedy string 參數後，只有 `/permit`（fixRTM）與 `/rtm packs` 有補全，其餘按 Tab 沒有任何建議。
- 作法：只加補全，指令的解析、權限、輸出完全不變。`LegacyCommand.suggestions(name, completer)` 把 1.12 式的 `getTabCompletions(source, args)`
  掛到 greedy 參數上；自訂 provider 在指令樹封包中是「ask server」，用戶端（含連到專用伺服器的一般用戶端）把輸入送到伺服器，由伺服器計算，
  用戶端不需要任何東西。completer 丟出例外時回傳空清單（不影響聊天輸入）。比對規則同 1.12 `getListOfStringsMatchingLastWord`（不分大小寫前綴）。
- 各指令補全內容（1.12 AE 只有 /permit；KaizPatchX 另有 /rtm 子指令、/mctrl 的 @a/@n/@r 與 notch/dir/dm:/state:）：
  - `/rtm`（權限 2，未達權限時不給 1.12 子指令）：door、pan、speed、delAllTrain、dat、delRidingFormation、drf、dismount、flyspeed、summon（＋既有 literal packs、mtr）；
    `door` 0–3、`pan` 0–1；`summon` → `ModelTrain:EC|DC|Test|CC|TC` → 該子類型的列車模型名（伺服器的 ModelPackManager；含空白的名稱不列，1.12 的
    split 無法傳給 summon）→ x y z。座標 = 1.12 `getTabCompletionCoordinate`：玩家視線所指的方塊（伺服器自己做射線，創造 5／其他 4.5 格）；
    沒有指到方塊時用執行者所在方塊（1.12 為 "~"，但 summon 用 Integer.parseInt，不接受相對座標）。x 位置另給 "x y z"、y 位置給 "y z"（同 1.20 方塊座標參數）。
  - `/rtm packs list|enable <停用中的包>|disable <啟用中的包>|reload`、`/rtm mtr probe`：維持原本（literal）。
  - `/mctrl`：目標 help、@a、@n、@r:，以及世界中可控制實體（任一 ModelCtrl 的對象）的名稱（不含空白）；命令 notch、dir、dm:、state:、move、addYaw、addPitch、fire；
    `dm:` → 目標實體 DataMap 的鍵（`dm:<鍵>`，目標解析同執行時，`@r:` 未完成時不列）；`state:` → 有具名狀態的類型（Door、Light、Pantograph、Role、InteriorLight）；
    值：notch -8～5、dir 0/1、`state:<類型>` 的 TrainState 名稱（如 Door_OpenAll）、fire 1。
  - `/mcte`：clear、minesweeper、tp、clr_m（clr_m 只在單人/整合伺服器，同其作用範圍）；minesweeper 難度 1–9。
  - `/ngt`：clearMedia（只在單人/整合伺服器；金鑰為自由文字）。`/permit`：沿用 fixRTM（子指令、玩家名＋-all、權限類別）。
  - 無參數可補全：`/protect <code>`（自由文字）、`/usage`、`/trec`、`/npc`（1.12 未實作，忽略參數）。
- 測試：`runServer -PrtmCommandtest` 新增「tab completion」步驟（48 項 `PASS tab:`）：各指令 args 節點有伺服器端 provider；`dispatcher.getCompletionSuggestions(parse(...))`
  在代表性游標位置的結果（子指令、前綴/大小寫、權限 1 看不到 /rtm 子指令、door/pan 值、summon 類型→模型（Toukou_TK5000-1 在 EC、不在 CC）→ 視線方塊座標／無視線時的所在方塊、
  /mctrl 目標/命令/dm: 鍵/state:/值、`@r:` 未完成不丟例外、/mcte、/ngt 在專用伺服器為空、/permit、無參數指令為空）。
  worktree 自建世界、只載入 RTM-Toukou_Train：167 PASS / 1 FAIL。FAIL 為「artillery fired」，master（ef0835f）在同一環境也同樣 FAIL（127 / 1），與本變更無關；
  另一次執行時 `/rtm dat` 的 formation 數檢查曾失敗一次（時序不定，見上方 pack manager 段落的說明），重跑通過。

## 配方調整、新配方、JEI／REI 配方查詢（使用者決定 2026-11-13，wip/recipes-jei）
- **染料放寬**（與 1.12 不同）：1.12 依精確 meta 比對染料。現在 `RTMRecipe` 的 `DYE_BLACK`＝墨囊或黑色染料、`DYE_BLUE`＝青金石或藍色染料
  （`DYE_BROWN` 可可豆／棕色、`DYE_WHITE` 骨粉／白色已備好，目前沒有配方使用）；紅／綠／黃／橘本來就是 1.20 的染料物品。舊物品仍可用。
  影響的配方：rail_marker_switch、rail_marker2_switch、connector_in（藍）；crossing_gate、ticket（黑）。
- **4 種彈匣可合成**（與 1.12 不同）：1.12 的補彈配方與 rtm:magazine_handgun／_rifle／_smg／_amr 同名，Forge registry 覆蓋後只能補彈。
  補彈配方改名 `rtm:magazine_handgun_refill`／`_rifle_refill`／`_smg_refill`／`_amr_refill`；alr／sr 沒有撞名，沿用 1.12 id。
  guitest 的「1.12 同名覆蓋」檢查改為檢查新 id。
- **新配方**（1.12 沒有，原本只有創造模式；id 一律 `rtm:port_*`，不與既有 id 衝突）。S＝鋼板（material 8）、I＝鋼錠、E＝柴油引擎（material 2）、
  W＝車輪（material 1）、A＝軸（material 0）、G＝玻璃片（車輛）／玻璃（相機）、T＝任意石頭（同 wire_pillor：石頭／花崗岩／閃長岩／安山岩含磨製）。
  車輛為 5x5（只能用 RTM 工作台／軌道工作台）；相機、油漆工具、裝飾方塊為 3x3（原版工作台、2x2 不行、RTM 工作台都可）。

  | id | 產物 | 配方 | 材料 |
  |---|---|---|---|
  | port_vehicle_car | 汽車（item_vehicle 0，預設 CV33） | ` SGS ` / `SSESS` / `WS SW` | S×8、G×1、E×1、W×2 |
  | port_vehicle_ship | 船（1，WoodBoat） | `  G  ` / `S E S` / `SSSSS` / ` SSS ` | S×10、G×1、E×1 |
  | port_vehicle_plane | 飛機（2，NGT-1） | `  G  ` / `SSESS` / `  S  ` / ` SSS ` / ` W W ` | S×8、G×1、E×1、W×2 |
  | port_vehicle_trolley | 台車（3，trolley，原版鐵軌用） | `I   I` / `SSSSS` / `W A W` | S×5、I×2、A×1、W×2 |
  | port_vehicle_lift | 電梯車廂（4，lift_1seat，滑輪機構用） | `SSSSS` / `SG GS` / `SG GS` / `SSSSS` | S×14、G×4 |
  | port_camera | 相機 | `SRS` / `SGS` / `SSS`（R＝紅石、G＝玻璃） | S×7、紅石×1、玻璃×1 |
  | port_paint_tool | 油漆工具 | ` I ` / `RSY` / ` B `（紅、黃、藍染料或青金石） | I×1、S×1、染料×3 |
  | port_decoration_block | 裝飾方塊（放置工具） | `STS` / `TIT` / `STS` | S×4、T×4、I×1 |

  參考：既有列車（diesel_car 等）＝鐵磚×6＋玻璃×4＋轉向架×2＋引擎；轉向架＝鋼板×10＋車輪×4＋軸×2；鋼板 5 片＝鋼錠 5。
  合成的車輛＝創造模式物品欄的同一個 stack（meta＝VehicleType id、無 State），第一次使用時 ItemWithModel 給該類型的預設模型（同創造模式物品）。
  注意：裝飾方塊物品放置時不會減少（1.12 行為，ItemDecoration#onItemUse 不消耗），合成一個等於無限放置。**配方平衡待使用者確認。**
- **JEI／REI**（選用，compile-only；沒裝時不載入任何相關類別）：
  - `compat.recipeview.RTMRecipeViews`：把客戶端配方管理器（伺服器同步來的，含資料包覆寫）裡的 ShapedRecipes55／RepairRecipe 轉成純資料
    （5x5 格、每格所有可用物品：標籤、礦物辭典對照、扁平化後的變種、新舊染料都列出；1.12 meta 32767 顯示為一般物品）。
    能放進 3x3 的配方用 ShapedRecipes55#matches 相同的位移／鏡像規則算出原版工作台的排列。
  - 分類：`rtm:workbench`「RTM 工作台（5x5）」＝所有 5x5 配方＋補彈（無序），工作站＝RTM 工作台與軌道工作台；`rtm:rail_workbench`「軌道工作台」＝
    rtm:rail（RTM 工作台會清空軌道產物，只有軌道工作台能做；顯示預設 1067mm_Wood 軌道與「道碴：5 個相同方塊」說明），工作站＝軌道工作台；
    能放進 3x3 的 RTM 配方另外加入原版「合成」分類（JEI：crafting category extension；REI：DefaultCustomShaped／ShapelessDisplay）。
    焦炭（coal→coke）是資料包熔爐配方，JEI／REI 原本就會顯示。
  - 1.12 的 RTM 配方 getIngredients() 為空（1.12 沒有配方書）：JEI 自己會略過；REI 的預設 filler 會為每個未知的 CraftingRecipe 產生沒有材料的顯示，
    以 visibility predicate 隱藏。RTM 物品以 damage（＝1.12 meta）區分子類型（JEI subtype interpreter／REI item comparator，耐久物品除外）：
    「軸」與「車輪」不再混在一起。
  - RTM 工作台畫面：箭頭（104,37,20,17）是 JEI／REI 的點擊區（只在合成頁）；JEI 的「+」可把材料搬進 5x5 格（JEI 的伺服器端處理，伺服器也要裝 JEI）。
    REI 沒有配方搬移（需要伺服器端 menu info）。
  - fabric.mod.json：entrypoints `jei_mod_plugin`、`rei_client`，`suggests` jei／roughlyenoughitems。build.gradle：modCompileOnly JEI 17.3.1.5（common-api、fabric-api）、
    REI 14.1.786（api、default-plugin）、architectury 11.1.17，compileOnly cloth basic-math 0.6.1；版本在 gradle.properties。
  - 共用修正 `compat.gui.GuiContainer`：renderBackground 改為經過原版 Screen#renderBackground＋renderBg（1.12 背景移到 renderBg，原版的變暗略過，
    畫面與之前相同）。原本整個覆寫，architectury 掛在 renderBg 之後的 RENDER_CONTAINER_BACKGROUND 不會觸發，REI 在所有 RTM 容器畫面都不顯示物品清單。
- 測試：`runClient -PrtmJeitest`／`-PrtmReitest`／`-PrtmRecipeviewtest`（RecipeViewSelfTest＋compat.jei.JeiSelfTestHooks／compat.rei.ReiSelfTestHooks）。
  JEI／REI jar 不是依賴，只在測試時手動放進 worktree 自己的 run/mods（JEI：jei-1.20.4-fabric；REI：RoughlyEnoughItems-fabric＋architectury-fabric＋cloth-config-fabric）。
  不載入任何列車包。檢查：外掛已註冊、分類內容＝客戶端配方管理器（102 個 RTM 配方：101 工作台、1 軌道、46 也能 3x3）、新配方 8 個都在、
  每個 RTM 配方用自己的顯示物品放進 5x5（與 3x3）時找到的正是它自己（沒有被其他配方遮蔽）、新配方產物與車輛預設模型、查詢（手槍彈匣＝合成＋補彈、
  藍色染料用途＝青金石用途、黑色染料＝墨囊、花崗岩→wire_pillor、樺木木板→軌道、軸的配方不含車輪、coal→coke）、點擊區、JEI 搬移後伺服器的樣本格＝3 支軸。
  GuiContainer 修改的回歸：`-PrtmGuitest`（只載入 RTM-Toukou_Train＋KGuiTest_DataForm）64 PASS／7 FAIL，改回舊 GuiContainer 同樣 64／7
  （7 項都是列車 customButtons，此測試環境缺少提供它的包，與本修改無關）；新舊截圖的 GUI 部分相同（差異只在世界畫面與隨機玩家外觀）。
  結果：JEI 40 PASS／REI 36 PASS／無 22 PASS，0 FAIL；docs/recipeview_{jei,rei}_{lookup,workbench,rail,crafting,workbench_screen}.png、recipeview_none_workbench_screen.png。
## AppleExtended 附加功能（wip/port-ae，2026-11-12）
範圍：`jp.apple.appleextended` 的 AppleLib、AppleSound、ats、compat、config、highlight、log、proxy、render/item、train。
（ARSE／ARTPE／車両ブロック → wip/port-ae-blocks；Groovy／GIF 腳本 API／PackReloader → wip/port-ae-script。）

### 結構
- `AppleLib`＝rtm 模組的第 4 個 main entrypoint（1.12 的 preInit＋init 依原順序）；`proxy.ClientProxy`＝client entrypoint。
  IProxy／ServerProxy（空的 init 鉤子）不需要。Mixin 集中在 `rtm.ae.mixins.json`（`jp.apple.appleextended.mixin`），不改 rtm.mixins.json。
- 翻譯放 `assets/appleextended/lang/*.json`（不動 rtm 的 lang 檔，避免合併衝突）。
- 創造分頁沿用 port-ae-blocks 的 `AppleLibContent.tabAppleLib`（不另外註冊）；車両ブロック的高亮直接用 BlockTrainModel／ItemBlockTrainModel。

### 各功能
| 原類別 | 移植 |
|---|---|
| config.AppleConfig | `config/appleextended.cfg`（1.12 檔案原樣可讀）；Forge getInt／getFloat（S: 字串）／getBoolean 的註解尾巴 `[range: …, default: …]` 與範圍夾限照做 |
| AppleConfigGui／GuiFactory／Handler／ButtonHandler | 暫停選單「AppleExtended Config」按鈕（放在最下面一顆按鈕下方 4 px；1.20 選單高度不同）→ 分類按鈕（不含 security）→ 各分類用 K 設定畫面的同一個 GuiConfig 仿製畫面（`RTMConfigGui` 加了通用建構子：標題第 2 行、同步回呼、提示文字＝Forge 格式的名稱／註解／預設值），按完成即 `AppleConfig.sync(false)` |
| log.BlockLogHandler | `AppleLib/log/blockchange-*.log`（AppleLogger，1.12 一樣在讀設定前就開檔）。放置＝Forge 的 BlockSnapshot 擷取：伺服器端 `ItemStack#useOn` 期間記錄 `Level#setBlock` 的第一個變更，結果 consumesAction 時記一筆（多格＝MultiPlaceEvent 記第一格；水桶不記）；破壞＝`PlayerBlockBreakEvents.BEFORE` |
| highlight.* | `WorldRenderEvents.LAST`，每幀掃描玩家周圍 33³（同 1.12），DEBUG_LINES 不做深度測試；車両ブロック的條目以 id `appleextended:train_model_block` 判定 |
| train.TrainSafetyManager／TrainTickHandler | 伺服器每個世界 tick 結束時：脫軌（onRail=false）的列車速度與 motion 歸零並同步，司機收到一次「§cRail not found」 |
| train.SoundBlocker | `SoundEngine#play` HEAD（PlaySoundEvent 的位置），enableJointSound／enableNotchSound 關閉時擋掉 `sounds/train/joint*`／`sounds/train/lever` |
| train.PlayerCameraTrain | `WorldRenderEvents.START`：站在車頂／車上的玩家隨列車轉向 |
| train.PlayerCameraCant | `GameRenderer#renderLevel` 在相機 pitch 旋轉前乘上 Z(roll)·X(Δpitch)，與 1.12 CameraSetup 相同的矩陣 |
| train.render.TrainFrontLightRenderer／TrainBeamState | L／H 鍵（類別 key.categories.appleextended）切換頭燈／遠近光（TrainState FrontLight／HighBeam，經 PacketSetTrainState）；`WorldRenderEvents.LAST` 的螢幕空間光照：GLSL 1.20 → 1.50 core（`assets/appleextended/shaders/core/`，數學不變）、VAO 全螢幕四邊形、深度用 glCopyTexSubImage2D 複製；1.20 把晃動放在投影矩陣，所以 view＝perspective⁻¹·projection·pose、uProj＝當幀 fov 的純透視（等同 1.12 的兩個矩陣）；Iris 光影包使用中不畫（1.12 ShadersMod 時不畫；`NGTUtilClient.usingShader`） |
| render.item.* | 每個 ItemWithModel（client 初始化時遍歷註冊表）登錄 DynamicItemRenderer；`ItemRenderer#getModel` RETURN 的 mixin 在 model 設定有 `customIconTexture` 時換成 built-in 空模型，由它畫 16×16 圖示（1.12 為 ModelBakeEvent 包一層 item overrides，結果相同） |
| ats.AtsAeTickHandler／AtsAeUtil | 全部移植。ARIS（AE 另一個 1.12 模組 jp.apple.aris，無 1.20 版、jar 無授權資訊）經 `ats.ArisBridge`：未移植時每列車都不在任何區間 → 不會制動，DataMap atsLimit／atsPattern 為 -1 |
| compat.ReplaySyncManager | 全部移植：`FabricLoader.isModLoaded("replaymod")`，ReplayModReplay.instance.getReplayHandler() 以反射取（ReplayMod 自己的名稱，正式環境不變）。兩個同步資料鍵改宣告在 EntityTrainBase／EntityCargoWithModel（`REPLAY_SYNC_MODEL`；1.12 在外部類別建立，可能撞到尚未初始化父類別的 id），仍只在有 ReplayMod 時註冊。**未以實際 ReplayMod 測試**（開發環境沒有 jar） |
| AppleSound | 註冊 `rtm:ats.chime`（sounds.json 已在 rtm_builtin） |

### 與 1.12 的差異（port:）
- 1.12 未裝 ARIS 而開啟 ATS → NoClassDefFoundError 崩潰；移植版不崩潰、ATS 不作用。
- AE 設定無法從 Mod Menu 開（Fabric 沒有 appleextended 這個模組項目）；暫停選單按鈕同 1.12。
- enableBodySway／enableSmoothLight 照讀照存但沒有效果：K 決定第 3 項（無車體搖晃、無逐節光照漸層）。PlayerCameraCant 裡 1.12 會更新搖晃狀態但不使用結果，保留。
- 頭燈：1.12 送最多 16 盞燈給長度 8 的陣列（GL 忽略超出部分）→ 最近 4 輛車亮燈，照做。

### 需要使用者知道／決定
- **TrainSafetyManager（AE 行為，已照做）**：脫軌列車會在伺服器端被停住（每 tick 只受一次重力，幾乎停在原地）並通知司機；KaizPatchX 沒有此功能（脫軌後照物理飛出／落下）。不在已記錄的 K/A 清單中，目前採 A。
- **PlayerCameraCant（AE，已照做）**：乘車時視角隨超高傾斜（enableCantCamera 預設 true）；K 無此功能，不在清單中，採 A。

### 測試
- `./gradlew runClient -PrtmAetest -PrtmWorld=<不含 entities/ 的 rtmtest 副本>`：**24 PASS / 0 FAIL**，Load errors 0。
  設定檔內容、暫停選單按鈕、分類畫面、經畫面改值後欄位與檔案、方塊紀錄 PLACE／BREAK、高亮（持絕緣子時 1 個框、空手 0）、
  頭燈 L／H 鍵處理（伺服器與客戶端狀態、光照 pass 2 盞）、超高視角角度、聲音阻擋（關→擋、開→放）、ATS（假 ARIS 區間：限速 75、型樣速度 35，關閉後 -1）、
  自訂圖示（有／無 customIconTexture 的模型）、脫軌停止＋「Rail not found」一次。截圖 docs/aetest_*.png（夜間頭燈 aetest_frontlight_high/low.png、高亮、設定畫面、熱鍵列的自訂圖示、脫軌）。

### 發佈說明用（使用者向）
- 新增 AppleExtended 附加功能：設定檔 `config/appleextended.cfg` 與遊戲內設定畫面（暫停選單「AppleExtended Config」）。
- 列車頭燈：駕駛時按 L 開關、H 切換遠近光，夜間會照亮前方。
- 乘車時視角隨軌道超高傾斜；站在車上時視角隨列車轉向。
- 可在設定中關閉 RTM 標準的接縫聲／手把操作聲，並調整行駛聲／平交道聲／喇叭聲的聽得到距離。
- 拿著絕緣子、電線、平交道、燈具、迷你模型等物品時，周圍 16 格內的對應方塊會顯示外框。
- 脫軌的列車會停住，並提示司機「Rail not found」。
- 方塊放置／破壞紀錄寫到 `AppleLib/log/`（可在設定檔 security 分類關閉）。
- 追加包模型可用 `customIconTexture` 指定物品圖示。

## 舊世界轉換收尾（wip/port-convert，2026-11-12）
### 地圖資料（`data/map_*.dat`）
- 原因有兩個（舊地圖全部變空白：東杏 37/37、台中捷運 252/252 讀取失敗 "Not a string" / "Invalid map dimension: null"）：
  1. **原版 1.20.3/1.20.4 的 bug**：沒有 DataVersion 的檔案當 1343 處理，`DataFixTypes.SAVED_DATA_MAP_DATA` 跑在整個檔案上；其中
     `MapIdFix`（1925）把輸入包成 `{data: 輸入}`，原本是給 data compound 用的 → `{data:{data:{...}}}`，欄位全找不到。
  2. Forge 存任何維度的數字 id；地圖畫工具寫不存在的維度（台中捷運全部是 dimension -128b，舊版因此永不重畫）。`parseLegacy` 只認 -1/0/1。
- `DimensionDataStorageMixin`（MixinExtras `@WrapOperation` 包 `readTagFromDisk` 的 `DataFixTypes#update`）→ `LegacyMaps.beforeFixers`：
  1925 以前的檔案交給 fixer 的是 data compound（MapIdFix 包回正確結構）；-1/0/1 以外的數字維度 → `rtm:legacy/dim<N>`（沒有這個 level：
  地圖保留原圖、不重畫＝舊版行為）。對所有 1925 以前的地圖都生效（原版 bug 的修正，port:）。
- `-PrtmWorldtest` 新增 `[worldtest] maps:` 行（載入/失敗/維度/有圖數）。
### 子彈 inTile
- 舊版以世界 Forge id 表的 id 低 8 位存落點方塊，讀回時用同一張表（模組方塊 <256 也成立）。轉換器用世界的 id 表解析（同一格舊方塊相同時取其 meta），
  寫 `inTileName`（1.20.4 方塊 id）。`EntityBullet` 存讀 `inTileName`（優先），port: 修正移植版只靠 1.12 原版 id 表時，RTM 軌道等模組方塊與
  扁平化方塊（萊姆綠羊毛讀回白羊毛）落點在存讀後遺失。K 專用的 `inData` 移除。
- 實測：自撞 4 發（3 發 air、1 發 inTile=255→該世界 255 號是模組方塊→佔位方塊）；東杏部分副本 77 發（65 發 255 號＝`MCTE:miniature`）。全部 inGround=0，實際不影響行為。
### 已轉換世界的佔位物件還原（`LegacyRestore`）
- 有轉換紀錄的世界：區塊載入 → RTM 佔位方塊（`rtm:legacy_placeholder` BE，名稱現在可轉換時）與容器 BE 的佔位物品；實體載入 → RTM 佔位實體
  （用與轉換相同的 `LegacyIds`/`LegacyNbt` 規則轉換，同 UUID 取代）、容器實體、物品展示框、掉落物、生物裝備；玩家加入 → 物品欄與終界箱；
  `ItemLegacyPlaceholder.inventoryTick` 每秒一次。仍無對應的佔位物件保持原狀。
- API：`LegacyRestore.registerItemRestorer(Function<ItemStack, ItemStack>)`（其他模組的佔位物品也能在箱子裡還原；ATSAssistMod 目前只處理玩家物品欄，
  可改用這個）。`LegacyPlaceholderStore` API 未變（ATSAssistMod / SignalControllerMod 使用）。
- 實測：以 3758f5a（實體移植前）轉換的副本再用本分支開啟：自撞 4 個佔位子彈 → 4 `rtm:bullet`；台中 5 個佔位 NPC → 5 `rtm:npc`；RTM BE 數量不變。
  物品：測試世界中沒有 RTM 佔位物品，以 `[worldtest] restore item` 自我檢查（RTM:handgun、RTM:itemVehicle:1 還原；installedObject:24＝Transponder 保持佔位）PASS。
- RTM 方塊佔位目前仍無可還原者（流體、坡道軌道、markerStraight/Void 等尚未移植），日後移植後自動還原。
### 其他模組佔位物件的通用還原（`LegacyMappings`，使用者決定 2026-11-14）
- 問題：轉換後才安裝某模組的 1.20 版，佔位方塊不會變回原方塊。現在：資料驅動對照表，所有佔位模組（含尚無 1.20 版者）都保留自動還原能力，原始資料永不刪除。
- 對照表來源（先找到的優先）：Java `LegacyRestore.registerBlockRestorer/registerEntityRestorer/registerItemRestorer` →
  `config/rtm_legacy_mappings/*.json` → 任何模組／資料包的 `data/<ns>/rtm_legacy_mappings/*.json` → `rtm.cfg` `legacy/autoRestoreSameName`（預設 false）。
  目標未註冊的對照保留不啟用（模組裝上後生效）。格式與範例：`docs/legacy-mappings.md`。
  例：`{"from": "eki:tessera@7", "block": "eki:tessera_gray_fossil", "withItem": true}`；
  `{"from": "somemod:machine", "when": {"tile": "SomeTile"}, "block": "minecraft:barrel", "properties": {"facing": "up"}, "nbt": [{"copy": "OldLock", "to": "Lock"}]}`。
- 套用：區塊載入（區段 palette 有 `rtm:legacy_block/legacy_air` 且有任何對照時才查存檔，存檔先比對 palette 名稱再解碼）、容器、物品展示框、掉落物、
  生物裝備、玩家物品欄／終界箱、佔位實體。還原的方塊條目移到存檔檔案的 `Restored` 清單（含原 TE、原因、時間）；物品／實體寫入
  `<world>/rtm_legacy/restored/items_entities.snbt`。破壞／取代佔位方塊也改為封存（以前是刪除）。ATSAssistMod / SignalControllerMod 呼叫的
  `LegacyPlaceholderStore.remove` 也變成封存，API 不變。
- 即時生效：`/rtm legacy reload`（重讀 rtm.cfg＋對照表）、原版 `/reload`、`autoRestoreSameName` 改成 true（設定畫面，或改檔後 reload）
  → 已載入區塊與線上玩家重新處理；未載入區塊在載入時處理，或 `/rtm legacy restore`。
- 指令（等級 2，Brigadier 補完）：`/rtm legacy scan`（從存檔統計，不載入區塊；`<world>/rtm_legacy/scan.tsv`）、
  `/rtm legacy restore [modid]`（先備份受影響的 `region/*.mca` 與佔位存檔到 `<world>/rtm_legacy/backup/<時間>/`，再逐 tick 載入還原；
  modid 只選擇要載入的區塊，被載入的區塊照常套用所有對照）、`/rtm legacy reload`。
- 內建對照（RTM 自己的 `data/rtm/rtm_legacy_mappings/`，模組沒裝時不啟用；放在 RTM 是因為舊 id 屬於轉換器的知識，且移植版不需要改）：
  - `eki_mod_1122.json`：Eki Mod 1.12.2-LTS（`chaos.mod`，台中世界 `eki:*`）→ Eki Mod 2.0.2 的 Fabric 移植（178 條）：建材＋樓梯（原版樓梯 meta）＋
    半磚（meta 8＝top、double）＋側半磚、琺瑯牆 top/bot/s → `<色>_top/bottom/center`、tessera 16 色、月台（`platform_edge`→`platform_common` 等 13 種）、
    車站柱、車站樓梯（gentle_bot→gentle_bottom）、燈具（四向／六向 facing）、扶手（新模型，facing 相反）、rangefinder 物品；物品同 meta。
    方向依兩版 blockstate 的模型旋轉對照（相同），材質 hash 確認 `platform_edge`＝`platform_common`、`enamel_wall_s`＝`center`。
    無法還原（1.20 版沒有）：`panel_beam_*`（台中 26 個）及其他樑、長椅、`handrail_corner`、immersive 扶手／擋土牆、舊 `retaining_wall`（1.16 改為多方塊）、
    `retaining_wall_side_slab`、鐵絲網、ticket_vendor/ticket_gate/anchor（1.12 車站資料存在世界資料與 TE anchor，與 Eki Lib 1.16 格式不同；四個世界都沒有）、ticket/wrench/station_manager。
  - `signal_controller_mod.json`：`SignalControllerMod:ATSController` / `signalcontrollermod:signalcontroller` → 方塊＋TE 原樣複製（與 SCM 自己的還原相同結果，先跑者勝）。
  - 1.7.10 NotoMod `stationsMod:NotoMod.*`（東杏／自撞）不是 Eki Mod：沒有內建對照（要不要對到 Eki 方塊需使用者決定）。
- 測試：`-PrtmLegacyrestoretest`（跑兩次，新世界，run/mods 放 Eki Mod＋Eki Lib）43/43 PASS：內建 Eki／資料包（TE 條件＋NBT 規則）自動還原、
  不符條件／無對照／無 1.20 方塊者保留、存檔封存、箱子物品、無佔位區塊 0.5 µs、只有無對照佔位的區塊 54 µs（palette 過濾）、config 對照＋reload、
  同名選項即時切換（設定畫面路徑與改檔＋reload 路徑）、scan、restore eki（未載入區塊、備份 mca＋存檔）、restore、補完。實體對照只有程式，四個世界沒有其他模組的佔位實體。
### Chisels & Bits 雕刻方塊還原（`LegacyChiselsAndBits`，wip/cnb-restore）
- 需求：裝 **Chisels & Bits for Fabric 1.20.4 1.4.157**（mod id `chiselsandbits`，需要 scena 1.0.141；C&B jar 內已含 scena 與 lz4-pure-java）。
  RTM 不依賴 C&B（不編譯 C&B 類別、不隨附 jar）；沒裝 C&B 時不註冊任何東西，佔位維持原狀。伺服器設定 `style.bit-size` 須為預設 1/16
  （其他大小時不還原並警告一次）。
- 來源：1.12.2 C&B（原版 14.x 與使用者的 14.33.1-retro）、1.7.10 Chisels & Bits: Retro（`chiselsandbitsretro`，舊 alpha 的 `chiselsandbits`）
  的 `chiseled_<材質>` 佔位方塊（14 種材質，1.12 小寫／1.7.10 原大小寫）。轉換器存下的原始 TE NBT 直接解碼，不需 C&B 1.12 類別。
- 1.12／1.7.10 格式（`LegacyCnbBlob`，純 Java）：TE `X` = zlib(varint 格式；調色盤；varint byteOffset；varint byteCount；位元串)。
  格式 0 數字 state id（1.12 `id | meta<<12`，1.7.10 Retro `id | meta<<16`，依世界 Forge id 表）；1 名稱＋meta；2 cross-world 字串
  （1.12 `minecraft%3Astone?variant=granite`，1.7.10 `name?meta=N`）＋空字串；3／4＝0／2 加 Retro 細位元段（1/32～1/128）。
  位元串：每格 max(1, bits(調色盤−1)) 位、高位先、int 由 bit 0 填起、big-endian int、省略開頭全 0 的 int；格子索引 `x | y<<4 | z<<8`。
  `v` = 更舊格式（gzip 4096 個 big-endian short 數字 id）。`b`/`lv`/`s`/`nc` 為衍生值，不使用。
- 1.20.4 格式（從 jar 反編譯）：方塊 `chiselsandbits:chiseled`（單一方塊，不分材質）、BE `chiselsandbits:chiseled_block` =
  `{version:0, data:{compressed:1b, data:<LZ4 frame>}}`（`VersionedStorageEngine.serializeNBTInto` 的外層；物品 `tag.chiseledData` 同），內容 NBT `{chiseledData:{palette:[{state:"<BlockState.CODEC json>"}…], data:long[]},
  statistics:{primary_block_information, blockStates:[{block_information,count}], column_statistics…}}`；資料位元：索引 `x*256+y*16+z`、
  每格 ceil(log2(調色盤大小)) 位、低位先（BitSet.toLongArray）。RTM 自己寫 LZ4 frame（未壓縮區塊，lz4-java 可讀）。
  statistics 寫完整（`LegacyCnbStatistics`，見下方 0.0.20.1 修正；舊版不寫 `column_statistics`/`collision_data` 讓 C&B 重算）；全部同一種狀態的方塊
  C&B 會變回該普通方塊、空的變空氣（RTM 對單一狀態直接放普通方塊，結果相同）。
- 狀態對照（與世界轉換同規則）：數字 id → 世界 id 表名稱；原版 → `LegacyBlocks`（原版 datafixer 表）；1.12 cross-world 原版狀態 →
  原版 flattening 表的舊狀態字串（`BlockStateData.upgradeBlockStateTag`）再跑後續 datafix；RTM 方塊 → `LegacyIds`；其他模組 →
  `LegacyModContent`（UpToDate 等）→ json 對照表。座標軸不變（1.12 與 1.20 都是 x 東、y 上、z 南，只有索引順序不同）。
- 物品（佔位物品）：雕刻方塊物品（`BlockEntityTag`）→ `chiselsandbits:chiseled_block`（`tag.chiseledData`，單一狀態 → 該方塊物品）；
  `block_bit`（tag `id`）→ `block_bit`（`block_information`）；鑿子 4 種、`wrench_wood`→`wrench`、`tape_measure`→`measuring_tape`。
- 限制：1.20.4 只有 1/16 位元 → Retro 細位元取每格最多的細位元（同數優先實心）；沒有 1.20.4 方塊的位元 → `minecraft:stone`
  （記錄一次、計入轉換紀錄 stats）；沒有世界 id 表的數字格式不還原；cross-world 格式的模組方塊屬性無法轉 meta（以 meta 0 對照）；
  位元袋（內容）、正／負／鏡像印、位元鋸、位元槽、Retro 文字工具與細位元佔位方塊維持佔位；亮度／防水等由 C&B 重算。
- 檢查（不開遊戲）：`tools/CnbBlobCheck.java`（classpath：`build/classes/java/main` + C&B jar 內的 `lz4-pure-java-1.8.0.jar`，參數＝世界資料夾，唯讀）：
  1.12 cnb_autotest／cnb_loadbench＋obf 測試世界、1.7.10 Retro cnb_autotest／cnb_loadbench 共 95,231 個雕刻 TE：解碼失敗 0（格式 0 與 3），
  與舊模組存的主狀態 `b` 比對 94,731 個 0 不符、側面旗標 `s`（6 面中央 7×7 實心數，檢查軸向）95,231 個 0 不符、1.20.4 打包往返 0 錯、
  lz4-java `LZ4FrameInputStream` 讀回 RTM 的 frame 正確、合成的格式 1／2／4 blob 正確 → PASS。依使用者指示未做遊戲內測試。
- **0.0.20-alpha 的錯誤（wip/cnb-fix 修正）**：寫出的 BE 少了 `{version, data}` 外層。C&B 讀到沒有 `version`（警告 "did not contain a
  versioned storage data entry"）→ 用版本 0 的處理器讀 `data`，但 `data` 是位元組陣列 → `getCompound` 得到 `{}` →
  "Received uncompressed data" → "does not contain the required data ... NBT: {}" → 空方塊 → C&B 的 `updatePrimaryState` 把它設成空氣
  （方塊消失）。另外 `be.load()`＋`setChanged()` 對已放置的 BE 會和 C&B 的非同步讀取競爭（C&B 先序列化了空的 storage）；
  改為 `BlockEntity.loadStatic`（沒有 level → C&B 只排隊）再 `setBlockEntity`（`setLevel` 時由 C&B 自己讀取），即 C&B 讀區塊的流程。
  測試者日誌的 "17064" 不是位元數，而是一個調色盤鍵（1.12 數字 state：id 680、meta 4；台中原始世界 id 表的 680 =
  `rojiuramod:tatami_double_old`，沒有 1.20.4 版 → 依設計變石頭）。現在改為以「名稱:meta (#鍵)」記錄，並在伺服器停止／restore 完成時
  輸出前 20 名（位元數、方塊數），轉換紀錄 stats 也按名稱計數。
- **已被 0.0.20-alpha 弄壞的世界（自動修復）**：舊版先放雕刻方塊才歸檔，所以封存（`Restored`）理由是
  `replaced by chiselsandbits:chiseled`（新版先歸檔，理由 `restored: chiselsandbits v2`）。伺服器啟動後在背景讀取所有封存，找出這類
  C&B 條目；所屬區塊載入時（或 `/rtm legacy redo chiselsandbits`：先備份區域檔，再逐 tick 載入區塊）從封存的原始 TE 重新轉換，
  **只在該位置仍是空氣、或仍是帶壞資料（無 `version`）的雕刻方塊時放回**；之後被玩家放了別的東西的位置不動；單一狀態（當時已正確放成普通方塊）的不動。
  每個條目處理後加上 `Redo` = 結果（`restored again`／`skipped: changed since (<方塊>)`／`skipped: plain block ...`）＋`RedoTime`，只處理一次。
  已被 C&B 改寫成空資料的雕刻方塊「物品」無法還原；仍保有舊錯誤格式（未被 C&B 碰過）的物品在容器／玩家背包等處會自動補上外層。
- 遊戲內驗證（正式版專用伺服器：Fabric 0.15.11、fabric-api 0.97.3、C&B 1.4.157 jar，cnb_autotest 1.12 副本，`forceload` 雕刻區塊；
  離線比對工具在 scratchpad `cnbfix/Verify.java`：每個原始雕刻 TE 位置的新方塊、BE 的 `version`／LZ4 內容、非空氣位元數＝原始）：
  舊 jar 重現：23 個空氣（C&B 錯誤 23 組）；新 jar 全新轉換：24/24 正確（23 個雕刻方塊位元數完全一致且已由 C&B 以自己的格式重存
  ＋1 個單一狀態普通方塊），C&B 錯誤 0；壞世界＋新 jar：區塊載入自動重還原 23/23；`/rtm legacy redo chiselsandbits`（未載入區塊、
  先備份）：22 個重還原、1 個事先放了金磚的位置保留金磚（`skipped: changed since (minecraft:gold_block)`）。
- **0.0.20.1-alpha 的碰撞箱／方塊消失（wip/cnb-collision 修正）**：
  - 原因 1（碰撞）：RTM 寫的 statistics 沒有 `column_statistics`／`collision_data`／`totalLightBlockLevel` → C&B 標記需重算；但它在
    storage 同步進來時（`syncPayloadOnGameThread` → `setChanged`）就先送出 `UpdateChiseledBlockPacket`，其中的碰撞表是惰性填的
    （常常還是空的，和 C&B 背景存檔執行緒競爭，所以只有「部分」方塊）。用戶端從不自己算碰撞位元（`getCollideableEntries` 在
    非 ServerLevel 回傳空 BitSet），得到空形狀 → `SingleBlockVoxelShapeCache` 把空碰撞變成**整格方塊**；而且
    `VoxelShapeManager` 以「位元內容」為鍵快取（所有相同內容的雕刻方塊共用），用戶端的每 BE 快取也從不在收到封包時重設 →
    玩家踩到看不見的整格方塊被卡住，直到用戶端重開。伺服器存檔中的資料是正確的（C&B 重算後自己重存；離線檢查 23/23）。
  - 原因 2（離開再回來後消失）：C&B 載入一個 BE 後會送兩次更新（同步時＋載入後步驟），還原時用戶端早已顯示該區塊，第二個封包的
    `SimpleStateEntryPalette.deserializeFrom`（先清空再填）和第一個封包的背景建模執行緒競爭 → 測試者日誌的
    "Failed to update model data ... Index 0 out of bounds for length 0"；建模讀的是即時 BE 而快取鍵是建模前的內容快照，
    半途的（空／不完整）模型會以該內容為鍵存進 `ChiseledBlockBakedModelManager` 快取 → 之後區塊重新送到用戶端時命中壞模型而看不見。
    C&B 自己的方塊兩個封包通常在用戶端還沒有該區塊時送達（被丟棄），之後只收到區塊送出時的一個封包，所以少見。
    "Empty NBT tag received, ignoring." 是 `VersionedStorageEngine` 收到空 tag（日誌中只出現一次、在轉換之前），與此無關。
  - 修正：`LegacyCnbStatistics` 依 C&B 1.4.157 `MutableStatistics.recalculate`＋`serializeNBT` 與 scena `FabricLevelBasedPropertyAccessor`
    （原版 `isRedstoneConductor`／`getLightEmission`／`getLightBlock`／`propagatesSkylightDown`／`getFriction`、草地判斷）寫出**完整**
    statistics（主狀態、數量、256 欄 column_statistics、光、collision_data 三種）→ C&B 不再重算，第一個封包就有完整碰撞表。
    `place()` 以反射設 C&B 的 `isInitialized = true`（缺欄位時略過）→ 只送載入後那一個完整封包；並立即送 `ClientboundBlockUpdatePacket`
    給追蹤該區塊的玩家，確保用戶端先有雕刻方塊再收到 C&B 封包（區塊的方塊變更要到下一個 level tick 才廣播，C&B 封包若先到，
    用戶端那格還是佔位 BE 會被丟棄）。新還原的封存理由改為 `restored: chiselsandbits v3`。
  - 既有世界：啟動時的封存掃描另外找 `restored: chiselsandbits v2`（0.0.20.1 還原）與 0.0.20.1 `Redo = restored again` 的條目，區塊載入時
    讀該 BE 目前的資料（lz4-java 經反射），用其自身位元算出完整 statistics 比對；相同 → `Stats = ok`（不動，避免多餘封包）；不同
    （仍是 RTM 不完整的或過期存檔）→ 同位元＋完整 statistics 重設 BE（`Stats = completed`）；已不是雕刻方塊 → `skipped`。各一次。
    已中毒的是**用戶端**記憶體快取：玩家需重開遊戲一次（F3+T 只清模型快取，不清碰撞快取）。
  - 驗證（不開用戶端）：`StatCheck`（scratchpad `cnbcol`）把 C&B 自己重算後存的 statistics 與 `LegacyCnbStatistics` 由同一位元算出的
    比對：23/23 完全相同（含 column_statistics、光、collision_data）。專用伺服器：壞世界（0.0.20-alpha）redo 23/23，存檔碰撞表與位元
    相符 23/23、statistics 相同 23/23；0.0.20.1 世界：檢查 ok 22＋人工刪掉一個 BE 的統計 → `completed` 1、skipped 1（單一狀態），
    之後 23/23 相符。用戶端競爭（封包／建模）無法無頭重現，需遊戲內確認。
- 還原穩定性（`LegacyRestore`）：區塊內每個 BE／儲存條目／C&B redo 各自 try/catch（一個失敗不影響其餘）；有對照卻沒還原成功（例外或
  回傳 null）的條目使該區塊在之後的 tick 重試（最多 3 次，之後警告並提示 `/rtm legacy scan`／`restore`）；沒有「已處理」旗標，
  `/rtm legacy restore [modid]` 依儲存中仍存活的條目列出區塊，任何時候都會重新處理。
### 1.7.10 實體 id（13db3f4）與 BE 數量（轉換前原始檔 vs 轉換後存檔，`cv/Count.java`，全部維度）
- 1.7.10 存的是 `RTM.RTM.E.<名>`（FML modid + 名稱），對照正確。自創二代目、自撞、Niura、台中捷運、東杏部分副本（15 個區域檔＋DIM1 1 個：
  有汽車/飛機/子彈與先前「遺失」位置）：**所有 RTM/MCTE BE 種類與 RTM 實體數量和原始檔一致**（1.7.10 TEConnector = in + out）。
  東杏副本：汽車 7 → `rtm:car` 7、飛機 2 → `rtm:plane` 2、子彈 77 → 77；台中 NPC 5 → `rtm:npc` 5；自撞子彈 4 → 4。
- 東杏先前少 31 個 BE（-367 23 -218 軌道、-2255 37 2754 閘機、463 44 -5875/-5755 平交道）：在目前程式的部分副本中這些位置的 BE 全部存在，
  無法重現（推測已被之後的 IOWorker 修正／等待模型包修正解決，或是舊 worldtest 的計數時機）。完整東杏留待總體檢驗。
### 其他
- `ItemUtil.writeToNBT` 的 TODO(port) 已過時（轉換器早已處理數字 id），改為說明。
- 未處理：`ForgeChunkManager` 的 ticket 不隨世界保存（執行期功能，不屬轉換器）；Forge 自訂維度（DIM100 等）的區塊不轉換（原版也不載入）。

## fixRTM 其餘部分、cr、main-resources（wip/port-fixrtm-mcte，2026-11-12）
`port-wip/fixrtm`、`port-wip/cr`、`port-wip/main-resources` 已清空（移入 src 或判定為無效／已被取代並刪除）。MCTE 世界類型與轉換器遺留項目改由其他分支處理。

### 設定檔 `config/fix-rtm.cfg`
- `MainConfig` 改為真的讀寫 `config/fix-rtm.cfg`（Forge 1.12 格式，經 `LegacyConfiguration`）；`ForgeConfiguration` 重現 Forge 的
  getInt（範圍夾住、`[range: a ~ b, default: x]` 註解）、getBoolean／getString（`[default: x]`）、無效值回預設；
  舊鍵 `multiThreadConstructEnabled=false` → `modelPackLoadSpeed=0` 的遷移照搬（同 1.12：之後該鍵又以預設值被重新加入）。
  1.12 伺服器的 fix-rtm.cfg 可直接放入使用。`LegacyConfiguration.Category` 增加 `remove`／`get`。
- 保留的 1.12 行為：`addModelPackInformationInAllCrashReports` 每次啟動都被重設為 false（Forge 不讀回註解，原程式以註解判斷版本）。
- 開發用 `-Dfixrtm.<名稱>=N` 現在是「本次執行覆寫 int 值（不寫入檔案）」。

### 模型磁碟快取（fixRTM caching，1.12 預設開）
- `caching/FileCache`、`ModelPackBasedCache`、`TaggedFileManager`、`CachedPolygonModel`、`ModelLoader`（fixRTM 版）照 1.12：
  `cachedPolygonModelEnabled=true`（預設）時，OBJ/MQO 模型以「`cached-model:<精度>:<位置>`」的 sha1 存在
  `<遊戲目錄>/fixrtm-cache/polygon-model/<包檔名>/`，包的 sha1 變了就整包丟棄；啟動時背景預讀全部快取。
  與 1.12 相同：快取讀出的模型 `getType()` 為 `fixrtm-cached-polygon-model-file`、沒有檔名。
- 偏離（不改結果）：(1) 序列化在呼叫端執行緒（檔案寫入仍在背景）——模型載入後立刻被 PackedGeometry 打包，背景序列化會與打包同時讀寫；
  (2) 已交出的快取值不再留在記憶體 map（1.12 整個 session 都留著，相當於每個模型多一份）；再要一次就重讀檔案（內容相同、非同一實例）；
  (3) 讀快取檔的串流會關閉（1.12 沒關，Windows 上檔案被鎖住）；快取命中時未使用的模型串流也關閉。
  (4) 快取讀出的模型也做 PackedGeometry 打包（同 MqoModel）。
- 內建資源包（rtm_builtin）的 sha1 原本是常數 "rtm-builtin"，改為 jar（或開發環境資料夾）的實際摘要——1.12 的 mod jar 本身就是一個包，摘要隨 jar 改變；
  否則更新 mod 後內建模型的快取不會失效。

### 腳本模式（`scriptingMode`）
- `use-rtm-normal`（預設，同 1.12）／`better-with-nashorn`／`cache-with-sai`（別名 `cache-with-rhino`）全部移植：
  `IScriptRuntime`、`ScriptImporter`（`//include <...>` → 匯入函式）、`nashorn/*`（每執行緒一個共用引擎、每個腳本自己的 Global）、
  `sai/*`（Rhino 分支 sai 0.0.2，編譯成類別存 `fixrtm-cache/script-compiled-class`，執行後的 scope 存 `fixrtm-cache/excluded-script`）。
  `build.gradle` 加入 `com.anatawa12.sai:sai:0.0.2`（implementation + include，MPL 2.0）。
- port：better-with-nashorn 的引擎以 mod 的 class loader 建立（同 `ScriptUtil.doScript`），因此舊類別名（NashornContextMixin）與
  SRG/MCP 成員名（LegacyMemberLinker）照常可用；選項同 1.12（不加 `-doe`/`--language=es6`）。
- port：sai 的 class loader 也回答 `LegacyClassAliases`（1.12 類別名），且所有 sai Context 都用它（1.12 只有部分 Context 設定）。
  （2026-11-30 更新）cache-with-sai 原本完全無法執行（Java 17 沒有 sai 需要的 `jdk.nashorn`），SRG/MCP 成員名轉接、`Java` 物件等
  也已補上：見文末「腳本模式 sai」。1.12 fixRTM 本身也標示此模式「不穩定」；預設不是此模式。
- `scriptRuntime` 改為 lazy（只有選到 sai 才建立 sai 的快取）；選到的 runtime 相同。

### FixRtm 生命週期（`FixRtm.construct/preInit/initClient`，由 RTMCore／RTMClient 依 1.12 順序呼叫）
- construct：FIXFileLoader、crash callable、`useThreadLocalProperties`（預設 true：`System.setProperties(ThreadLocalProperties)`，同 1.12）、腳本模式初始化。
- crash report：`RTMSmall/AllModelPackInfoCrashCallable` 經 `jp.ngt.rtm.mixin.fixrtm.CrashReportMixin` 在每份 crash report 的 System Details 加
  「RTM Model Status」（Forge ICrashCallable 的時機：寫出報告時）；Forge `TextTable` 移植為 `utils/TextTable`（同輸出格式）。
- preInit（權限登錄由 port-cmd 在 RTMCore 呼叫 `PermissionManager.registerBuiltinPermissions`）：
  `fix-rtm:test` 除錯方塊（BlockEntity 型別 `fix-rtm:test`；1.12 只在客戶端以 `minecraft:test` 登錄 TE）、登入提示
  （客戶端沒有 fixRTM 頻道 `fix-rtm:main` 時，黃字「In this server, fixRTM is enabled...」；Fabric 無 FML 模組清單，以頻道判斷）。
- 客戶端：測試列車物品貼圖產生器（`changeTestTrainTexture`：item_ec 疊上 TEST 字樣）——1.12 為虛擬資源包，port 由
  `RTMPackResources` 提供 `fix-rtm:textures/generated/items/item_test_train.png`，atlas 加一行；之前此物品是缺貼圖。
- `expandPlayableSoundCount`（預設 true）：1.12 把 paulscode 聲道設為 1024 一般／32 串流。1.20 依 OpenAL 給的 mono source 數決定
  （原版約 247／8）；`SoundLibraryMixin` 向 OpenAL 要 1056 mono＋32 stereo source，上限放寬到 1024／32；OpenAL 拒絕時照原版建立。
- `Utils.kt` 補齊：`modList`／`hasFixRTM`（以頻道判斷）、`rayTraceBothSide`（Level#clip OUTLINE、無流體）、`arrayOfItemStack`、`isItemOf`。
- `api/ApiBridge`、`ApiBridgeImpl`（`IPermissionManager`／`PermissionManager`／`CommandPermit.kt` 已由 port-cmd 移植，合併時採用其版本）、
  `OreDictionaryUtil`（1.20 無礦物辭典 → 以 item tag 編號）。

### 無效／已被取代（已刪除）
- `asm/*`：AppleExtended 的 manifest 只登錄 `FixRtmCorePlugin`（不含任何 transformer，只有 TransformerExclusions）；
  `HookingFixRtmCorePlugin`／`PatchingFixRtmCorePlugin` 未登錄 ⇒ `HookingTransformer`（EntityTrackerEntry 替換、FML readData 提示、版本檢查）、
  `PatchApplier`（bsdiff 修補 RTM 類別）在 1.12 AE 根本不執行。AE 直接改了原始碼（VehicleTrackerEntry 等），已在 src。
  `FixHooks.onFMLReadData`、`versionCheck/VersionCheck` 因此一併無效；port 本來就在模型載入完成前不載入世界。
- `DeflateByteBuf`：AE 內沒有任何呼叫者。`Deprecation.kt`、`ThreadUtil.kt`：src 已有（只有 Forge→Fabric 的改寫）。
- `rtm/RTMResourceManager.kt` 與 `port-wip/main/jp/ngt/rtm/modelpack/RTMResourceManager.java`：1.12 RTMSound 用來讀包內聲音，
  已由 `RTMPackResources`（sounds.json 合併）取代。`FIXFileLoader` 對資料夾包的 `Launch.classLoader.addURL` TODO 同理已取代。
- `port-wip/cr`：AppleExtended 的 Cleanroom（GraalJS）建置變體專用（AppleCoreMod／WorldClientTransformer 為 GraalJS 補 `getEntityByID(Object)`、
  GraalJS 版 ScriptUtil）；行為目標 Forge 1.12 版使用 Nashorn，不適用。
- main-resources：`LICENSE.txt`、`README.txt`、`NOTICE.txt`（依實際內含的 Nashorn／sai 改寫）放入 jar 根目錄；
  `mcmod.info` → fabric.mod.json；`fix-rtm_at.cfg`（AT 欄位）由 mixin／accessor 取代；`META-INF/services` 的 webp ImageIO SPI 不需要。
  語言檔與 fix-rtm 貼圖已在 `rtm_builtin`（.lang 經 ClientLanguageMixin）。
- WebP（fixRTM 內含 webp-imageio）：818 個伺服器追加包 zip 中沒有任何 .webp，且 1.20 貼圖由 NativeImage（PNG）讀取，未移植。

- 偏離（不改結果）：`fixRTMCommonExecutor` 改為 daemon 執行緒——1.12 Forge 伺服器以 System.exit 結束，Fabric 專用伺服器要等非 daemon 執行緒結束；
  cache-with-sai 模式下閒置的快取執行緒讓伺服器 stop 後不結束。

### 測試（2026-11-12）
- `FixRtmSelfTest`（開發環境 `-Drtm.selftest` 的伺服器啟動後自動執行，`[fixrtmtest] PASS/FAIL`）：設定檔（getInt 夾住、遷移、無效值、註解格式）、
  TextTable 格式、crash report 含 RTM Model Status、/permit 補完、權限清單、FileCache 往返與摘要失效、better-with-nashorn（含舊類別名與 SRG 成員）、
  cache-with-sai（含舊類別名）——16/16 PASS（三種 scriptingMode 下皆同）。
- 模型快取（全部 57 包、4627 模型組、`-Dfixrtm.modelPackLoadSpeed=1` 固定順序、LoadBench dump）：
  A 快取關 vs B 快取開（空快取，寫入 3217 檔 1.5 GB）**逐位元組相同**；C 讀快取：packcheck 3158 模型／836 萬面 0 差異，
  模型類別為 CachedModel；幾何 hash 與 A 不同者皆為 **LOW 精度模型**：`VertexShort` 以 floor(x*2000) 編碼，float 解碼後再編碼對約 1.9 萬個值會少 1
  （0.0005 單位）——fixRTM 快取格式存 float，1.12 同樣如此（行為等價）。單執行緒載入時間 A 564 s → C 388 s。
- scriptingMode：better-with-nashorn → 專用伺服器 Load errors 0、traintest（render script、駕駛台）正常；
  cache-with-sai → Load errors 62（24 個 `Java is not defined`：`Java.type` 是 Nashorn 專有、4 個 importPackage 參數為類別等，Rhino 本身的差異，1.12 同）。
- traintest 記錄 `Sounds: 0/1024 + 0/32`：OpenAL 接受擴充要求，聲道池同 1.12 fixRTM。
## 世界內容：流體、裝飾、效果、鏡子、輸送帶等（wip/port-world，2026-11-12）
範圍：rtm/block + block/tileentity、rtm/entity、渲染器綁定盤點。（GUI／相機／油漆工具／工作台 → wip/port-gui；媒體方塊／MSIMS → wip/port-media。）

### 已移植（依原類別）
- **RTMFluid / BlockLiquidBase / BlockFurnaceFire / BlockMeltedMetal**（rtm:furnace_fire、exhaust_gas、pig_iron_l、steel_l、slag，含 ItemBlock，方塊名同 1.12）：
  Fabric 沒有 Forge 流體方塊 → 一般 Block＋`meta`（= Forge LEVEL 0–15），流動邏輯照 RTM 自己的（1.12 本來就整個覆寫 Forge 的流動）。
  Forge 基底提供的部分逐項重現：無碰撞、一般射線打不到（canCollideCheck(hitIfLiquid)）、可被取代、無掉落、硬度 0、random tick 呼叫 updateTick。
  繪製：方塊帶一個只供繪製的 fluid state（`LegacyLiquidFluid`），由原版流體 renderer（Fabric FluidRenderHandler、半透明層）畫，
  高度 = Forge `getFluidHeightForRender`（meta 0 = 8/9，其餘 (8−meta)/8×8/9；meta>8 在 Forge 為負值、1.12 幾乎看不到 → 這裡畫成 0.01 高：1.20 流體 renderer 遇到負值／0 高度會崩潰），流向 = Forge `getFlowVector`。
  Material.LAVA 的三種熔融金屬加入 `minecraft:lava` 流體 tag（= 1.12 `isInLava`：岩漿傷害／著火、岩漿中移動、岩漿霧）。
  meltBlock 依 1.12 方塊材質（`MeltMaterial` 對照表：1.12 原版方塊名 → 材質；RTM 方塊用 LegacyMaterial；1.12 沒有的方塊依 1.20 tag 推定）。
- BlockFireBrick（熱風爐：產生爐火、吸收排氣）、BlockSlot（液體往上堆）、TileEntityConverterCore（吸入液態生鐵、倒出液態鋼、粒子）。
- **ParticleSpark** → 粒子型別 `rtm:spark`（`NGTParticle.spawnParticle(id 100)`，集電弓火花；貼圖 = 1.12 particles.png (0,0) = `minecraft:generic_0`，四邊形用 1.12 ActiveRenderInfo 公式）。
- **EntityMeltedMetalFX**（見下方 1.12 崩潰）。
- **DecorationStore**：模型同步（PacketNotice "decoration:"）、存檔 `<world>/ngt/rtm/decoration`、玩家登入時載入（ServerPlayConnectionEvents.JOIN）、
  `deco*.png` 加入方塊圖集：由追加包資源橋接（`RTMPackResources.GENERATED`）在每次資源重載時產生 `minecraft:atlases/blocks.json` 來源；
  `getAllIcon` 用 TextureAtlas accessor mixin（1.12 反射 mapUploadedSprites）。開發環境沒有 RTM jar 在 mods 裡，另外掃內建資源（1.12 會從 mods 裡的 RTM jar 找到）。
- **RenderDecoration**：方塊實體＋物品（Fabric BuiltinItemRenderer，取代 1.12 ItemRenderHandler 的註冊）。`NGTUtilClient.getIcon` 修正：只有 minecraft 命名空間的 `blocks/` 改成 `block/`（RTM／追加包貼圖保留 1.12 名）。
- **TileEntityEffect（原子彈）＋RenderEffect**：傷害型別 `rtm:nuclear`（is_fire tag）；1.12 的 y 0–256 限制改為世界高度範圍。手持 effect 物品時顯示紅色球。
- **RenderConverter**：照 1.12 綁定但**不畫任何東西**——1.12 的繪製方法是 1.11 以前的 `renderTileEntityAt`，在 1.12 沒有覆寫到任何方法（bytecode 確認 1.12 只有 `render(…, float alpha)`）。
- **輸送帶**（BlockScaffold／BlockScaffoldStairs 的 Forge `isEntityInsideMaterial`／`modifyAcceleration`）：`ConveyorEntityMixin` 在 1.20 水狀態更新之後
  做 1.12 `handleMaterialAcceleration` 同樣的格子掃描（實體框 grow(0,−0.4,0).shrink(0.001)）：推動實體，並設為「在水中」（1.12 一樣：水中移動、落下距離歸零、滅火、進入時水花）。
- BlockTurnstile 用車票開閘（IC 卡不消耗、用過的票掉在上方）；ItemMirror 放置鏡子／鏡面方塊（1.12 的放置音效是只在客戶端有效的多載、在伺服器上呼叫 → 1.12 沒有聲音，這裡也沒有）。
- **MirrorComponent / MirrorObject / MirrorFace**、TileEntityMirror 生命週期：**AppleExtended 1.12 的 MirrorComponent / MirrorObject 是「ダミー」空殼、
  鏡子沒有綁定 renderer → 鏡子方塊是隱形的**。本移植同 A。（KaizPatchX 1.7.10 有真正的鏡面：用 DummyRenderer/SubRenderGlobal 從鏡像相機再畫一次世界，見下方待決定。）
  RTMConfig 的 mirror texture size／rendering frequency 在 A 沒有作用（設定項目保留）。
- CollisionHelper／CollisionPartsMixin：與 wip/port-net 重複，合併時採用 master（port-net）版本；wctest 以內建 223 驗證碰撞部件有作用。
- **WeatherEffectDummy / RenderWeatherEffectDummy**：master 已由 RenderVehicleBase 本身取代（不做距離／視錐裁切、pass 1 在 LegacyTranslucentPass GLOBAL 組）；
  剩下的差異是 1.20 不畫「所在區段尚未編譯」的實體 → `VehicleChunkRenderMixin`（MixinExtras WrapOperation）對 EntityVehicleBase 略過這個檢查。兩個 1.12 類別不再需要（未移植為類別）。
- EntityRopeway：1.12 未完成也未註冊（無實體 id、無 renderer）；照樣移植為未註冊類別。
- 刪除 port-wip 中已完成的 `.rest`（Block*：FireBrick、Flag、Fluorescent、Light、MachineBase、MovingMachine、Paint、RailroadSign、Scaffold、ScaffoldStairs、SignBoard、Slot、Station、Turnstile；
  TileEntityConverterCore、TileEntityEffect；ItemBucketLiquid、ItemMirror）與重複的 RenderStation.java（src 已有 K 版）。

### 1.12 崩潰／當機 → 記錄（同既有方針）
- **EntityMeltedMetalFX**：1.12 `ClientProxy.spawnModParticle` 對 FX layer 2 的粒子呼叫 `setParticleTexture`，1.12 Particle 對 layer≠1 直接丟 RuntimeException（bytecode 確認）
  → 轉爐倒鋼時客戶端崩潰。現在同樣呼叫、例外記錄一次、粒子不加入。（KaizPatchX 1.7.10 layer 2 可設圖示，會顯示粒子。）
- **轉爐倒出液態鋼**：1.12 `while (block(x1,y1,z1) == AIR || == 液態鋼) { --y; }` 減的是 y 不是 y1 → 一進入就無窮迴圈，伺服器卡死（watchdog）。
  出口在空中時必定發生，所以 1.12 實際上從來倒不出鋼。現在記錄一次並略過該次倒出。修正方式（改成 `--y1`）待使用者決定。

### 與 1.12 的差異（平台限制，port: 註解）
- 流體角落高度用 1.20 原版平均（加權規則與 Forge 相同；Forge 的「上方有任何液體 → 1」改為「上方是同一流體」）；不同流體（爐火／排氣）之間會畫出交界面（Forge 依材質判斷）。
- 熔融金屬在 lava tag 下，1.20 岩漿會依流向推動實體（1.12 岩漿不推）；流向向量是 Forge 公式。
- 爐火內的白色霧（Forge 依流體顏色）未重現。空桶不能舀起 RTM 流體（1.12 會因屬性不符崩潰）。
- 原版方塊硬度用 1.20 值（meltBlock、原子彈）。
- `furnaceF_fire`、`steel_l`、`meltedMetal` 貼圖 AppleExtended 本來就沒有 → 與 1.12 一樣顯示缺貼圖。
- 原子彈的範圍上下限改為世界高度（1.12 0–256）。

### 渲染器綁定盤點
所有已註冊的 RTM 實體型別（23＋MCTE editor）都有 renderer。沒有綁定的方塊實體型別：TileEntityConverter（基座）、LargeRailBase／SwitchBase、
SC_RSIn/RSOut/Increment/Decrement/Wireless、Slot、TrainWorkBench、MCTE Minesweeper（1.12 都沒有 TESR，用方塊模型）、TileEntityMirror（A 沒有，見上）、
TileEntityLegacyPlaceholder（移植專用）。新綁定：Effect、ConverterCore、Decoration。

### 未完成／不在範圍
- 鏡子真實渲染（K）：需要以鏡像相機再畫一次世界到 render target（1.20 LevelRenderer 狀態與區段可見性、Sodium 都會受影響），工作量大，待決定是否要做。
  port-wip 的 DummyViewer、MirrorFrustrum 在 A 是死碼，保留未移植。
- BlockTrainWorkBench 開 GUI、ItemDecoration/ItemPaintTool/ItemCamera → wip/port-gui。
- 次要：BlockTurnstile `isSideSolid`（依 meta 的側面固體，1.20 由形狀決定）、BlockSlot `rotateBlock`（Forge 扳手 API，無 1.20 對應）、BlockPaint `isReplaceableOreGen`（Forge 礦物生成）。
- 不在此範圍但發現的缺口：ItemCrowbar（鐵塊開轉換 GUI、圓石建轉爐、清理孤立軌道底座）、ItemHacksaw（鋸鋼板）、ItemTicket 說明文字與 IC 卡光澤、
  ItemWithModel 自訂圖示（ClientIconSetup）、RenderUtil 自訂光源（車內燈）、RTMRecipe（合成表全無）。

### 測試
`./gradlew runClient -PrtmWorldcontenttest -PrtmWorld=<rtmtest 無 entities 的副本>`（原子彈會破壞方塊，務必用副本）：**31 PASS / 0 FAIL**。
  流體（流動、熱風爐由鐵礦＋焦炭產生液態生鐵、排氣與爐火交換、熔渣＋水爆炸、lava tag、實體在熔融金屬中 isInLava）、轉爐吸入、火花粒子、熔鐵粒子（記錄不崩潰）、
  裝飾模型同步／存檔／圖集（deco_*、hoge:blocks/deco_test、流體貼圖）／getAllIcon、鏡子兩種、閘機車票、手扶梯輸送、effect 標記、原子彈（爆炸、遠處不受影響、實體被推）、
  223 碰撞部件、VehicleChunkRenderMixin 已套用、renderer 綁定。截圖 docs/wctest_fluids.png、wctest_effect_marker.png、wctest_decoration.png、wctest_bomb_flash.png、wctest_bomb_cloud.png。
  過程中修正：Forge 負高度讓原版流體 renderer 崩潰（Tesselating liquid）→ 最小高度 0.01。

### 發佈說明（草稿）
- 新增：RTM 流體（爐火、排氣、液態生鐵／鋼、熔渣），熱風爐煉鐵與轉爐的吸入；熔融金屬與岩漿相同（傷害、著火）。
- 新增：裝飾方塊（decoration）的模型與貼圖、原子彈效果方塊（effect）、手扶梯／輸送帶推動實體、閘機刷車票、鏡子物品可放置（與 1.12 相同，鏡面不顯示）。
- 新增：集電弓火花粒子（雪地夜間）。
- 修正：列車所在區段剛載入、尚未編譯時不再暫時消失（同 1.12）。

## 整合分支 wip/integrate-1：port-ae＋port-convert＋port-fixrtm-mcte＋port-world（2026-11-13／14）
依序合併到 master 7165d83 之上，每次合併後建置＋相關自我測試；四個分支的 docs/WIP_STATUS.md 都在合併 commit 中刪除。
- **port-ae**：衝突只在 PORTING.md（兩邊都在尾端追加，全部保留）、build.gradle（clienttest 條件＝master 的清單＋`rtmAetest`）、
  fabric.mod.json（master 的 JEI／REI entrypoint＋AE 的 AppleLib／ClientProxy，mixins 加 rtm.ae.mixins.json）。`-PrtmAetest` 24 / 0。
- **port-convert**：只有 PORTING.md。2nd 與東杏小世界（tk）重新完整轉換，TE／實體計數與分支時的結果逐行相同，地圖 37/37（36 有圖）。
  分支註記的「delAllTrain via the 1.12 alias」FAIL **不是回歸**：同一環境的 master 也會失敗（見下），原因是時序——兩節車的編成 id 不同時，
  FormationManager 裡有該編成，但 1.20 的 setDead 立即移除實體並帶走編成，`clearFormations` 回 0；測試以刪除前的數量為期望值。未修改（待決定是否改為先數編成）。
- **port-fixrtm-mcte**：ModelPackManager 衝突（master 的 pack manager 世代／面數估計＋fixRTM 快取模型）→ 保留 master 的程式，快取讀出的
  `CachedModel` 也像 MqoModel 一樣 PackedGeometry 打包；mixins 加 rtm.fixrtm.mixins.json。伺服器測試改用空閒埠重跑（25591）：autostop、
  trainserver、entityserver、commandtest、sectest 結果與 master 相同（fixRTM 自我測試 16 PASS 計入每個伺服器測試）。
- **port-world**：裝飾方塊與 port-gui（master）重複實作 → **全部採用 master**（DecorationStore、RenderDecoration、TextureAtlasAccessor、
  NGTUtilClient.getIcon、RTMPackResources；放置消耗物品、破壞掉落帶模型的行為不變）；RTMWorldClient 不再註冊裝飾 renderer 與產生的
  atlases/blocks.json 來源。rtm.mixins.json 兩邊的 mixin 合併（TextureAtlasAccessor 只留一個）。wctest 的「hoge:blocks/deco_test 在圖集」
  一項移除：master 的裝飾實作照 1.12 從 mods 裡的 RTM jar 找 deco*.png，開發環境沒有該 jar（正式環境有）。

### 合併後發現並修正：fixRTM 模型快取讓 4 GB 客戶端記憶體不足（ce183ad）
- 現象：regress 的 aescripttest（-Xmx4G）與 mptest 加入者（4 GB）OutOfMemoryError；wip/port-fixrtm-mcte 自己的 regress 也是如此
  （當時被當成埠被占用）。LoadBench（58 個項目的 regress 包組，進入世界 400 tick 後 GC）：快取關 2937 MB、快取開 **4902 MB**。
- 原因 1：`ModelPackBasedCache` 建立時呼叫 `FileCache.loadAll()`，在背景把**所有**快取檔反序列化成未打包的模型物件，沒被要求的也一直留在 map 裡。
  → 不再預先載入；模型被要求時才讀檔（getCachedValue 本來就會讀檔，同一檔案、同樣的模型）。→ 3510 MB。
- 原因 2：1.12 的快取格式（tag 0）每個面角都存一份頂點／法線／UV，讀回時沒有共用物件，打包後的陣列也跟著變大。
  → 新格式 tag 1：不同的 Vertex／TextureCoordinate 物件（依原模型的物件身分）存成表，面只存索引，讀回後共用關係與剛解析的模型相同；
  數值同 1.12（float，再套用精度）。tag 0 的檔案（例如從 1.12 環境複製來的快取）讀取時當成未命中、重新解析並以新格式寫入。
  → **2905 MB**（快取關 2937 MB），快取目錄 1.9 GB → 1.4 GB。
- 驗證：單執行緒載入 dump（4627 模型組）與分支時的「讀 1.12 格式快取」dump 比較：只有 EMU800 系列 19 組與 PictureMonitor 2 組不同
  （這兩個包在分支之後有更新：EMU800 使用者實測、port-media），其餘逐行相同。aescripttest 33 / 0、mptest_lan 27 / 0。

### 使用者決定的兩項（2026-11-13）
- **鏡面反射：畫**（使用者決定 2026-11-13）—— 之後依使用者決定把鏡子整個刪除（方塊、物品、配方、渲染；已放置的不另外處理），實作紀錄見 git 歷史。
- **鋼水澆注：修**：1.12 的倒鋼迴圈減的是 y 不是 y1，出口在空中就無窮迴圈（伺服器卡死），所以 1.12 從來倒不出鋼。改成 KaizPatchX 1.7.10 的
  寫法：倒出點往下移到第一個不是空氣（含 cave／void air）也不是液態鋼的方塊上方；低於世界底部則不倒（1.7.10 在那裡會無窮迴圈）。
  熔鐵粒子照舊不顯示（使用者：particle 不顯）。
- 測試：`-PrtmWorldcontenttest` 新增：牆面鏡（從 framebuffer 讀回貼圖、取樣顏色數）、地面鏡與鏡面方塊截圖、高 3 格的轉爐倒鋼落到地面
  ——34 PASS（docs/wctest_mirror.png、wctest_mirror_texture.png、wctest_mirror_floor.png）。

### 測試結果（regress 同等範圍，regress 用的完整 58 項包組；同一台機器上的 master 7165d83 worktree 為對照）
- 全部 rc=0、Load errors 0。與 master 相同或 0 FAIL：autostop、trainserver×2、entityserver×2、commandtest（整合 193/0；master 176/1＝上述 delAllTrain 時序）、
  railtest、traintest、signaltest、ornamenttest、modeltest、mctetest 26、guitest 70、entitytest 104、culltest、mediatest 46、aeblockstest 47、
  packmgrtest 60、aetest 24（＋fixRTM 16）。快取修正後：aescripttest 33/0、mptest_lan 27/0、mptest_server 52/0（修正前三者 OOM）。
- sectest「marker: rail built with the edited anchors」1 FAIL：master 也會失敗（本次對照 2 次中 1 次，之前 pw_gui／master 也有記錄），未處理。
- dismounttest：完整 regress 83/0；重跑 1 次「TR-EMU845_1 inPlace seat#3 yaw -90 platform 2: did not dismount」1 FAIL（間歇，未深入）。
- wctest：完整 regress 33/1（火花粒子數 183→167：完整包組下場上粒子多、計數間歇）；重跑時（master 對照同時在跑、機器滿載）tick 60 的
  客戶端檢查時方塊尚未同步（液態生鐵、鏡子為 null，接著 getRenderer(null) NPE）——時序問題，最小包組下 34–37 / 0 多次通過。


## MCTE 世界類型：pictorial、script、MEGA_CITY 維度（wip/port-mcte-world，2026-11-13）
- 原始碼：AppleExtended `jp.ngt.mcte.world.*`、`gui.GuiCreatePictorialWorld`（1.12.2 forge jar 反編譯對照）。移植為 1.20 的 world preset／ChunkGenerator／BiomeSource：
  - **pictorial**（`mcte:pictorial`，建立世界的「世界類型」按鈕，文字沿用 1.12 語系 `generator.pictorial`）：`ChunkProviderPictorialCustom`＋`ChunkManagerPictorialCustom`。
    「自訂」＝ GuiCreatePictorialWorld（地形圖、生態域圖、底座方塊、Y 最小值、Y 倍率、海平面、顏色→生態域清單）；設定檔與圖片在建立世界時移到 `<世界>/mcte/`（同 1.12）。
    有地形圖時逐方塊重現 1.12 的 generateChunk（layout 1.12.2；新世界改用 1.7.10，見下方決定 B）：底座地形、`genBiomeTerrain`（1.12 雜訊、1.12 區塊亂數、岩床）、開啟結構時的 1.12 洞穴與峽谷（`gen.LegacyCaveCarver`；2026-11-30 淨室重寫，見文末）。
    沒有地形圖時 1.12 退回原版 1.12 地形，這裡改用 1.20 原版主世界雜訊產生器（無法逐方塊相同）。
    裝飾（礦物、樹、湖、地牢）、結構、生物生成使用 1.20 系統（1.12 BiomeDecorator／MapGenStructure 不存在）；結構限於 1.12 pictorial 世界有的種類（村莊、廢棄礦坑、要塞、沙漠神殿、叢林神廟、女巫小屋、雪屋）。
    沒有生態域圖時全部 PLAINS（1.12 GenLayerPictorialCustom），不是原版生態域。
  - **script**（`mcte:script`）：曼德盒（mandelbox）石頭 y 0–127、生態域 OCEAN、不裝飾、無結構、無生物、出生高度 150；運算與 1.12 相同（double、`MathHelper.sqrt` 的 float）。
  - **MEGA_CITY**（`mcte:mega_city`，1.12 維度 id 100，每個世界都有）：y 0 棋盤地板（(x%2)+(z%2)==1 → 石頭，其他砂岩），從 `mods/mcte/structure/*.ngto`
    隨機放置建築（`NGTObject.toTemplate`，同 1.12：各軸少最後一列、忽略空氣、不放實體）；`/mcte tp`（權限 0）。高度 0–256、地平線 16。
    1.12 的 MCTEBiome.MEGA_CITY 從未註冊（id -1 → 區塊生態域 255 → PLAINS），所以這裡固定為 plains（1.12 的 0x500000 天空從未出現）。
    死在 MEGA_CITY 時在 MEGA_CITY 重生（1.12 canRespawnHere＝true，`PlayerListRespawnMixin`）；1.20 把第 4 個維度視為「實驗性」，MEGA_CITY 不計入（`WorldDimensionsMixin`）。
- 專用伺服器：`server.properties` 的 `level-type=pictorial`／`script`（1.12 寫法，不分大小寫）→ MCTE preset（`DedicatedServerLevelTypeMixin`）。
- **舊世界**（`compat.world.convert.LegacyWorldGenerators`，`LevelStorageSourceGeneratorMixin`）：原版 WorldGenSettingsFix 會把不認得的 `generatorName` 改成預設主世界，
  所以在原版修正之後把主世界產生器換成 MCTE 的：`pictorial` → `mcte:pictorial`（options＝1.12 `generatorOptions`；layout：level.dat 有 DataVersion＝1.12 → "1.12.2"，
  沒有＝1.7.10 → "1.7.10"），`script` → `mcte:script`。第一次存檔後 level.dat 已是 1.20 格式，之後直接讀到 MCTE 產生器。
  1.12 世界的 MEGA_CITY 存在 `DIM100`：舊世界（`rtm_legacy_world.dat` 為 1.12 且 id 表有 `mcte:` 方塊）且 `dimensions/mcte/mega_city` 不存在時繼續使用 `DIM100`
  （`DimensionTypeStorageMixin`；1.7.10 的 DIM100 是別的模組的，不使用）。非原版雜訊產生器的舊區塊由原版 ChunkHeightAndBiomeFix 在 y<0 補空氣。

### 1.12 的地形圖錯誤與新世界的演算法（使用者決定 2026-11-13：B）
- **1.12 pictorial 的地形圖實際上沒有作用**：AE `setBlocksInChunk` 呼叫 `ChunkPrimer.setBlockState(i, j, k)`＝(x, y＝z 索引, z＝高度)，原始碼註解「jとk逆では?(動作未確認)」。
  1.12 的索引是 `x<<12 | z<<8 | y`，所以全部底座地形落在 y 0–15（高度 ≥16 的部分 OR 進 x 位元），形成一層 16 格厚、與圖片無關的石頭／水平板，
  再由 genBiomeTerrain 鋪上表層（截圖：`docs/mcteworld_pictorial_1122_ae.png`＝1.12、`mcteworld_pictorial_1122_port.png`＝移植版，同種子同視點）。
  KaizPatchX 1.7.10 的版本（Block[] 索引 `k + j*256 + i*4096`）是正確的：地形照圖片高度（`docs/mcteworld_gui_world_1710.png`）。
- **決定 B（與 1.12 不同）**：新建立的 pictorial 世界（建立世界畫面、GuiCreatePictorialWorld、`level-type=pictorial`）使用 KaizPatchX 1.7.10 的正確演算法，
  地形照圖片產生（preset `data/mcte/worldgen/world_preset/pictorial.json` 與 GUI 的預設 layout＝"1.7.10"）。1.7.10 轉換世界同樣使用它。
  1.7.10 版另外：不論結構設定都產生洞穴／峽谷、表層替換的是底座方塊、海平面取自 mcte.cfg（K 原樣）。
- 產生器欄位 `layout` 的 `"1.12.2"`（AE 原樣，地形在 y 0–15）只保留給 **1.12 開過的舊世界**（轉換時依 level.dat 自動選擇），讓之後的新區塊與既有區塊一致；
  不是新世界的選項。codec 預設（欄位不存在時）仍是 "1.12.2"，新世界的 level.dat 一定寫入 `layout: "1.7.10"`（已確認）。
- 其他照 1.12 保留：MapGenCaves／Ravine 的 `isTopBlock` 以 Block 與 IBlockState 比較（除海灘／沙漠（峽谷另含蘑菇島）外永遠 false）；
  pictorial 的生態域表層只有 1.12 欄位值（Hills／Taiga MEGA／SavannaM 等的變化只在原版 genTerrainBlocks，pictorial 為草／泥土）。

### 修正（範圍外的共用檔案）
- `ngtlib.io.NGTImage.Thumbnail#bindTexture`：原本直接呼叫 LWJGL glBindTexture，NGTTessellator 以 LegacyGL 記錄的貼圖繪製，
  GuiCreatePictorialWorld 的地形縮圖畫成 GUI 元件貼圖。改為經過 `compat.GL11.glBindTexture`（GuiGenerator 的縮圖同樣受益）。

### 測試（2026-11-13）
- 參考世界：`RTM_RenderBench` 的 AE 1.12.2 用戶端（bench prepare 模式）以相同種子產生的 pictorial（256×256 地形圖＋6 色生態域圖）與 script 世界。
- `runServer -PmcteWorldtest=<1.12 產生的世界> [-PmcteWorldtestLayout=1.7.10]`（`MCTEWorldSelfTest`，level-name＝同一世界在 1.12 開啟前的副本，或整個 1.12 世界的副本）：
  - pictorial 1.12.2：未被裝飾的 412 個 1.12 區塊（本身與 -x／-z 鄰區塊都未 populate；1.12 populate 會以 +8 偏移寫入鄰區塊）逐方塊相同 0 差異
    （地形、表層、岩床、洞穴、峽谷）；地形只在 y 0–15（怪癖保留）；331776 欄生態域與 1.12 區塊生態域陣列相同；1.20 區塊流程（CARVERS 狀態）＝1.12 primer；
    已裝飾區塊的差異只來自 1.12 BiomeDecorator 與 1.20 features（礦物、樹、雪等，只記錄）。15 PASS／0 FAIL。
  - pictorial 1.7.10：65181／65536 欄頂端＝圖片高度（其餘為洞穴／表層），生態域同上。14 PASS／0 FAIL。
  - script：每 8 個區塊取 1（曼德盒很慢，全部比較超過 60 秒 watchdog）170 個 1.12 區塊逐方塊相同；出生高度 150。10 PASS／0 FAIL。
  - 整個 1.12 世界的副本（Forge id 表、DIM100、已產生區塊）：轉換後產生器＝pictorial layout 1.12.2、MEGA_CITY 存在 DIM100、3×3 都已 populate 的 36 個舊區塊
    保留 1.12 方塊（0 差異、y<0 全為空氣；1.12 未 populate 的區塊被原版升級為 carvers 狀態，由 1.20 裝飾，其 features 會寫入相鄰的舊區塊，屬原版行為）；
    第二次開啟（level.dat 已是 1.20 格式）同樣通過。17 PASS／0 FAIL。
  - 每次都檢查：世界 lifecycle 為 stable、種子、MEGA_CITY 存在、高度 0–256、棋盤地板、16 區塊內有 ngto 建築、生態域 plains。
- `runClient -PmcteWorldguitest=<mcte.cfg> [-PmcteWorldguitestLayout=1.7.10]`（`client.MCTEWorldGuiSelfTest`，不使用 quick play）：標題畫面→建立新世界→世界類型 Pictorial
  （按鈕文字已翻譯）→ preset 的 layout＝"1.7.10"（決定 B）→自訂開啟 GuiCreatePictorialWorld→完成→建立；新世界使用 MCTE 產生器、layout 1.7.10，`mcte/` 有 mcte.cfg、
  terrain.png、biomes.png。9 PASS／0 FAIL。`-PmcteWorldguitestLayout=1.12.2` 以轉換器相同的方式改成 1.12 舊世界的產生器（截圖用）：9 PASS／0 FAIL。
  截圖：`docs/mcteworld_gui_editor.png`、`mcteworld_gui_world_1122.png`、`mcteworld_gui_world_1710.png`。
- 1.12 與移植版同視點截圖（RenderBench，854×480、視距 4）：`docs/mcteworld_pictorial_1122_{ae,port}.png`、`docs/mcteworld_script_{ae,port}.png`（script 兩張相同；
  pictorial 地形／表層／洞穴相同，差異只在裝飾與遠景霧）。
- 回歸（只載入需要的包：mctetest 需要 3 個 NGTO Builder 包，其餘不載入任何包）：`-PrtmMctetest` 26／0；`-PrtmWorldtest -PrtmWorldtestAll`（1.12 測試世界副本，
  4 個維度 1296 區塊，佔位方塊 0 不符）；`-PrtmModcontenttest` PASS；`-PrtmAutostop` Load errors 0。

## 模型包載入不再佔滿電腦（使用者決定 2026-11-13，wip/load-throttle）
- 問題：載入時 CPU 100%、電腦變慢；heap 不夠時 GC 反覆執行讓 CPU 一直滿載。原因：fixRTM `modelPackLoadSpeed` 預設 WorkStealing
  （`Executors.newWorkStealingPool()`＝全部邏輯處理器，一般優先權）。
- 決定 1：`config/fix-rtm.cfg` → `model_loading` → `modelPackLoadSpeed` 預設改為 **2（MultiThreaded，處理器的 1/3）**。只有新的或缺少的鍵用新預設，
  已存在的值不變；說明文字的「Default」改標在 2。沒有另外的執行緒數設定（決定 5）。
- 決定 2：載入用的執行緒一律 **低於一般優先權**（`LoadThreads.PRIORITY`＝Java 3；Windows HotSpot 3／4 → THREAD_PRIORITY_BELOW_NORMAL，
  1／2 → LOWEST；Linux／macOS 預設忽略 Java 優先權）：RTM ModelPack Load／Reload／Construct、建構池（Single／Multi 的 ThreadFactory、
  WorkStealing 改為同參數的 `ForkJoinPool`＋自訂 ForkJoinWorkerThreadFactory）、碰撞面同步執行緒（ModelPackManager／CollisionHelper）、
  追加包管理與 AppleExtended 的重新載入執行緒、`fixrtm-common-executor`（模型／腳本快取檔案）。Render thread／Server thread 不變。
  實測（Windows 11，jstack nid 對照 `Get-Process` 執行緒）：上述執行緒 BasePriority 7（BelowNormal），Render thread 8（Normal）。
- 決定 3：記憶體不足時自動放慢（`MemoryThrottle`＋`ConcurrencyGate`＋`ThrottlePolicy`，rtm/modelpack/init/LoadThrottle.kt）。
  建構工作在執行前取得許可；每 0.5 秒取樣 GC 通知（只算 heap 區的 GC 後用量、暫停時間、full GC；System.gc() 只更新用量）。
  壓力＝近 3 秒內有 GC，且（GC 後 ≥ 93% -Xmx，或 4 秒內 GC 暫停 ≥ 40% 且 GC 後 ≥ 80%，或 full GC（非 System.gc）後 ≥ 80%）→ 同時建構數減半（之後等 3 秒），
  最低 2（池比 2 小時為池大小）；GC 後 < 80% 且 GC 時間 < 15% 連續 2 秒 → 加 1，最多回到原本的池大小。變動時記錄 WARN／INFO，結束時記錄總結。
  （以上是目前的門檻＝使用者 2026-11-14 選的 option B，`ThrottlePolicy`。第一版是 ≥ 90%、≥ 30% 且 ≥ 75%、任何 full GC、最低 1，平靜 < 75%／< 10%；
  下面的量測是第一版門檻下的數字。）
  許可數最低 1、等待者只等持有者釋放，不會死結；同一批工作、同一段程式，只有同時執行的數量不同。
- 決定 4：啟動時的記憶體檢查（`PackLoadMemory`）：載入開始時以追加包檔案大小估計需要的 heap（用戶端 1 GiB＋6×包大小，
  專用伺服器 512 MiB＋2×包大小；55 包 626 MB 的測試組載入後常駐 3.3 GB、-Xmx4G 記憶體不足），-Xmx 低於估計時記錄 WARN，
  用戶端進入世界後在聊天欄提示一次（`rtm.packload.low_memory`；載入中曾被放慢則 `rtm.packload.throttled`），en_us／zh_tw／zh_cn／ja_jp。不阻止載入。
- 量測（i7-13700K 24 邏輯處理器，正式 jar，55 包 4621 模型組，G1；scratchpad/throttle_bench/run.sh＝loadbench 加上優先權傾印）：
  | | 建構完成 | Model load time | 建構池 CPU | 程序 CPU | GC 暫停 |
  |---|---|---|---|---|---|
  | wip/integrate-1 WorkStealing，-Xmx10G | 40.2 s | 26.6 s | 117 s | 322 s | 4.8% |
  | 本分支預設 MultiThreaded，-Xmx10G | 40.0 s | 25.6 s | 91 s | 323 s | 4.3% |
  | 本分支 WorkStealing，-Xmx10G | 39.4 s | 24.9 s | 111 s | 331 s | 4.6% |
  | wip/integrate-1 MultiThreaded，-Xmx5G | 42.9 s | 30.7 s | | 436 s | 19.2%（full GC 9） |
  | 本分支 MultiThreaded，-Xmx5G（放慢 4 次，最低 1，共 53 s） | 77.7 s | 58.3 s | | 371 s | 8.4%（full GC 8） |
  -Xmx10G 時不會放慢。建構本身只用約 5 個核心（24 執行緒的 WorkStealing 也一樣），所以 1/3 的預設幾乎不影響時間。
  -Xmx5G 時放慢讓 GC 時間比例從 19% 降到 8%、程序 CPU 少 15%，但載入時間變長；-Xmx4G 兩者都記憶體不足（常駐量本身就超過 heap，放慢救不了）。
- 驗證：`runServer -PrtmAutostop`（run/mods 58 個項目，57 包）整份 `/rtm packs` 摘要與 wip/integrate-1 相同（total 4627、Load errors 0），
  `[fixrtmtest]` 23 PASS／0 FAIL（新增：ThrottlePolicy 5 項、ConcurrencyGate 64 工作 8 執行緒途中降到 1、執行緒優先權 3）。
  用戶端 LoadBench dump（4621 組含幾何 hash，排序後）：integrate-1 SingleThreaded＝本分支 SingleThreaded＝integrate-1 MultiThreaded＝本分支 MultiThreaded
  逐位元組相同；WorkStealing 的 dump 每次都不同（integrate-1 也一樣，快取／共用模型的競爭，非本分支造成）。

## wip/gaps-gameplay：剩餘遊戲行為缺口（2026-11-14）
- 轉車台：`TileEntityTurnTableCore#updateTrainYaw` 照 1.12（±5 格內列車繞中心轉 ROTATION_INC、yaw 同步、`updateBogiePos(YAW)` 兩台車）。
- 撬棍（ItemCrowbar#useOn，照 1.12）：鐵塊→客戶端開模型轉換 GUI；圓石→`shouldCreateConverter`/`createConverter` 建轉爐；其他方塊→點擊高度 64×64 內 core 不存在的 LargeRailBase 清除。
- 鋼鋸：冷卻完成（meta 0）的鋼板→掉 1 鋼錠、移除、耐久 1；僅鋼板為正確採集工具；創造模式不能用來破壞方塊（1.20 canAttackBlock 只擋創造）。流體切割不變。1.12 isFull3D（手持樣式）未重現。
- 車票：回數票「剩餘次數:N」、已進站「Entered」灰字提示；IC 卡附魔光澤（isFoil）。
- 雪道碴：客戶端轉向架經過道碴為雪片（1.12 Material.SNOW = snow_layer）的軌道且列車速度≠0 時噴 ITEM_SNOWBALL（1.12 SNOW_SHOVEL）粒子（BlockLargeRailBase#entityInside；轉向架本來就呼叫 checkInsideBlocks）。
- 焦炭燃料：**1.12 AE 與 KaizPatchX 1.7.10 都沒有註冊燃燒時間**（只有礦物辭典 fuel_coke／fuelCoke），故不加 FuelRegistry（行為等價）；如要當燃料需另行決定。
- `/rtm delAllTrain`（使用者決定 2026-11-14）：編成數改為刪除前計數（1.20 setDead 會立即帶走編成，之後計數為 0）；只有回報數字改變。
- port-wip 刪除：ItemCrowbar／ItemHacksaw／ItemTicket／ItemInstalledObject／ItemWithModel 的 .rest、event/RTMEventHandler.java（皆已完整移植）。RTMEventHandlerClient／RTMTickHandlerClient 為客戶端渲染，保留。
- 測試：`-PrtmCommandtest`（只載 Toukou 包）新增撬棍／鋼鋸／車票／焦炭／轉車台與 dat 編成數檢查：181 PASS / 1 FAIL；
  FAIL 為「artillery fired: 0 bullets, ammo -1」，與本分支修改無關（只載 Toukou 包時砲台無彈藥；完整包組時 master 為 0 FAIL）。

## 用戶端剩餘缺口（wip/gaps-client，2026-11-14）
- **RenderUtil 自訂光源**（車內燈 interiorLights、`useShader` 模型、座席 RenderSeat）：1.12 是固定管線 GL_LIGHT4..7 點光源。
  LegacyGL 現在追蹤 GL_LIGHT0/1 與 GL_LIGHT4..7 的開關（屬於 attrib 狀態）、`LegacyGL.pointLight`（位置依當下 modelview 轉成眼座標，同 glLight）；
  `legacy_gl.vsh` 逐頂點計算（同 1.12 數值：全域環境 0.4、MC 光源漫射 0.6、點光源環境 0.2／漫射 0.7、鏡面＝光色×金色材質 (0.628,0.556,0.366)、
  shininess 51.2、無衰減、非區域觀察者；GL_COLOR_MATERIAL＝頂點色；先乘色再截到 1，同固定管線）。
  只有 GL_LIGHT0/1 都開且無點光源時走原本的 `minecraft_mix_light`（外觀不變）。
  每個 LegacyGL 區段開始時（beginDepth 0→1）GL_LIGHT0/1 重設為開、點光源關（1.12 由原版 enableStandardItemLighting 每次重開）。
  不另外支援腳本直接呼叫 glLight／glMaterial（1.12 只有 RenderUtil 用）。Iris 光影包下點光源不生效（見「Iris 光影包」）。
- **Swing 視窗**（顏色選擇、DataMap 編輯器、看板字型清單）：Windows／Linux 用戶端本來就可用（RTMCore 設 headless=false，guitest 驗證）。
  macOS 原本是記錄後不動作（AWT 與 GLFW 主執行緒不相容）；2026-11-14 起改由 Swing 輔助程序開同一個視窗（見下方「macOS Swing 輔助程序」）。
- **MCTE 小模型穿戴**：`InventoryArmorSlotMixin`（InventoryMenu$1#mayPlace，同 Forge SlotArmor 問 isValidArmor）→ 小模型可放頭／胸欄（腿／腳不行，Shift 點擊不會自動穿，同 1.12）。
  頭：原版 CustomHeadLayer 經 builtin item renderer 繪製（1.12 LayerCustomHead，變換相同）。胸：`MiniatureWornRenderMixin`（LivingEntityRenderer#render 開頭，
  玩家＝1.12 RenderPlayerEvent.Pre、HumanoidMobRenderer 的 Mob＝RenderLivingEvent.Specials.Pre）→ `RenderItemMiniature#renderWorn`（1.12 程式碼）。
  **與 1.12 不同**：1.12 玩家版沒有平移到玩家位置（畫在觀看者相機處，跟著看的人走）；port 畫在玩家身上（同 Mob 版）。待使用者確認。
- **Usage**：MCTETooltip 啟用（port_in/out、editor 9 行、generator、painter），MCTE 版本檢查登錄（MCTerrainEditor 2.4.12，無網址）。
- **NGTCertificate**：1.12 每次 `/ngt <key>` 在伺服器執行緒無逾時讀 Dropbox（現在 404 → message.regKey.1「無法連線」＋堆疊）。
  port：每次遊戲執行最多連一次、在背景執行緒、連線／讀取逾時各 5 秒，結果（含失敗）快取，之後不再連線；訊息同 1.12，失敗只記一行 WARN。
- 測試：`./gradlew runClient -PrtmGapstest`（只用內建模型，run/mods 空）**19 PASS / 0 FAIL**：LegacyGL 光源狀態 5、MCTE Usage 3、223-2000_Mc 夜間車內燈（有／無點光源同畫面 29.6% 像素差異 > 24）、
  NGTCertificate（3 次請求只連 1 次、伺服器執行緒呼叫 7 ms）、護甲欄規則 5、胸／頭小模型繪製。截圖 docs/gapstest_interior_light.png、gapstest_interior_nolight.png、
  gapstest_miniature_worn.png（第三人稱玩家）、gapstest_miniature_zombie.png（殭屍頭＋胸）。
- port-wip 刪除：RenderUtil、RenderVehicleBase、RailPartsRenderer2（1.12 已棄用且不繪製）、rtm ClientProxy、RTMEventHandlerClient、RTMTickHandlerClient（逐方法比對皆已移植；
  車體搖晃與 pass 分配差異是 K 決定）。過時的 TODO(port) 註解（粒子、實體／TESR 綁定、Swing、NGTCertificate、Usage、小模型穿戴）已更新。

## macOS Swing 輔助程序（wip/mac-swing，2026-11-14）
- 問題：macOS 上 AWT 與 GLFW 都要 AppKit 主執行緒（-XstartOnFirstThread），遊戲程序內開 Swing 會卡死／當掉，所以用戶端維持 headless，
  1.12 的三個 Swing 視窗（顏色選擇、DataMap 編輯器、看板字型清單）原本只記錄後不動作。使用者決定（方案 A）：用 Swing、外觀與 1.12 相同，不做 Minecraft 畫面。
- 做法：同一份 Swing 程式碼在**另一個 JVM** 開。
  - 視窗程式碼抽成不依賴 Minecraft 的類別：`jp.ngt.rtm.gui.swing.SwingWindows`（顏色選擇＝1.12 GuiSelectModel#openColorChooser、
    字型清單＝1.12 GuiSignboard#openFontGui／openListGui／ComboItemFont）、`jp.ngt.rtm.gui.DataMapEditor`（改成只收列資料、輸入候選、篩選與 OK 回呼）。
    Windows／Linux 遊戲內照舊用這些類別開視窗（行為不變：顏色每次變更即時套用、DataMap OK 仍在 Swing 執行緒寫入 DataMap、字型清單關閉鈕無作用）。
  - `jp.ngt.rtm.gui.SwingHelperClient`（遊戲端）：`useHelper()`＝`-Drtm.swingHelper=true` 或 AWT headless（macOS 用戶端一定是）。
    啟動 `ProcessHandle.current().info().command()`（＝正在跑遊戲的 java；`-Drtm.swingHelper.java` 可覆寫）＋`-Djava.awt.headless=false -Xmx256m -XX:+UseSerialGC`，
    macOS 另加 `-Dapple.awt.application.name=RealTrainMod`（**不加** -XstartOnFirstThread），classpath 只有 RTM 模組本身（FabricLoader 的 mod origin，開發環境是 classes／resources 目錄），
    主類別 `jp.ngt.rtm.gui.swing.SwingHelperMain`，只載入不依賴 Minecraft 的類別。
  - 通訊：stdin／stdout 純文字行，字串用 Base64（不需要 Gson）。顏色：每次變更送 `COLOR`，遊戲端在用戶端執行緒做 1.12 的 setColorToButton＋resetColor。
    DataMap：儲存格編輯時輔助程序送 `CHECK` 問遊戲端的 DataFormatter 篩選（同 1.12 setValueAt；例外＝拒絕；3 秒沒回答＝接受），
    OK 送回所有列，遊戲端在用戶端執行緒做 1.12 OK 的動作（dataMap.set SYNC|SAVE、argField、saveData）。字型：OK 送字型名稱 → GuiSignboard#setFont。
  - 遊戲不會被卡住：讀輔助程序輸出在背景執行緒。同一種視窗同時只有一個輔助程序（再按一次＝送 `FRONT` 叫到最前面）。
    關掉視窗＝取消（輔助程序的字型清單關閉鈕改成取消，1.12 遊戲內版本是無作用）。
  - 遊戲結束時輔助程序一定會跟著結束：stdin EOF 就自行結束、每 2 秒檢查父程序還在不在、遊戲的 shutdown hook 會 destroy。
  - 失敗：無法啟動，或在視窗出現前就結束 → WARN 記錄＋聊天欄訊息「[RTM] The … window (Swing) could not be opened …」，然後同以前不動作。
- 測試：`./gradlew runClient -PrtmMacswingtest`（run/saves/rtmtest，只用內建 ThinMonitor 機械與看板，run/mods 空）**16 PASS / 0 FAIL**：
  遊戲內路徑（Windows 預設不用輔助程序；顏色選擇 → 0x336699 到 GUI；DataMapEditor 填 999（超出 minmax 被篩掉）／48／1.5 → 伺服器 48/1.5；字型清單選字型 → 看板編輯器），
  輔助程序路徑（`rtm.swingHelper=true` 強制；輔助程序測試模式自動填值、把視窗畫到 docs/macswing_color.png／macswing_datamap.png／macswing_font.png 再按 OK：
  顏色 0x12ab34、DataMap 999 被遊戲端篩選拒絕／32／2.5 → 伺服器 32/2.5、字型 → 看板編輯器；第二次點擊不會開第二個程序；遊戲 JVM 沒開任何 Swing 視窗），
  啟動失敗（不存在的 java）→ 記錄＋聊天訊息、不動作，測試啟動的輔助程序全部已結束。
  註：單人遊戲開著 GUI 時內建伺服器是暫停的，DataMap 封包要關掉 GUI 後才會套用到伺服器（1.12 相同），測試因此先關 GUI 再讀伺服器值。
  guitest 的三個 Swing 檢查（只確認視窗有開）需要 Toukou 列車包，沒有重跑；遊戲內路徑已改由 macswingtest 用同樣的按鈕驗證，而且檢查更多（值有套用）。
- macOS 限制：**沒有在真的 Mac 上測過**（只在 Windows 強制走輔助程序測）。用的是同一個 java 執行檔，所以不會有 Gatekeeper／公證問題；
  輔助程序第一次開時 Dock 可能會多一個圖示（名稱 RealTrainMod），視窗不一定會自動跑到遊戲前面。
  每開一次視窗就多啟動一個 JVM（約 0.5–1 秒、最多 256 MB heap），視窗關掉就結束。字型清單列出的是輔助程序 JVM 看到的字型（同一台機器，與遊戲相同）。
  若某些啟動器的 java 不含 java.desktop 模組（精簡 runtime），輔助程序會啟動失敗並走上面的失敗處理。

## Iris 光影包（使用者決定 2026-11-14，wip/iris）
- 現象（修改前）：Iris 開光影包時，非 Iris 的 shader 一經 apply 就被 Iris 鎖住顏色／深度寫入（MixinShaderInstance），
  `rtm:legacy_gl` 為了效能畫完不 clear，於是從第一個 RTM 繪製起整幀都寫不進去 → 畫面只剩天空色（docs/iris_before_*.png）。
- 作法（`compat/IrisCompat`、`LegacyGL.drawIris`）：Iris 覆寫原版程式時（GameRenderer getter 回傳的不是 ShaderInstance 本身；
  不需編譯期依賴 Iris，API 用反射），LegacyGL 用 Iris 的 `rendertype_entity_cutout_no_cull`（blend 時 `entity_translucent`）
  畫同一批 VertexBuffer（NEW_ENTITY 與 entity 程式同格式），display list／VBO 快取不變。GUI、物品預覽等 Iris 不覆寫時照舊 legacy_gl。
  - ModelViewMat＝legacy 完整變換；ExtendedShader 由它導出 NormalMat／ModelViewMatInverse，物件空間法線因此正確。
  - 沒有逐頂點亮度的網格：legacy 的 uniform 光照以常數頂點屬性（UV2，`glVertexAttribI2i`）給 Iris。
  - alpha test：apply 前把 `ExtendedShader.alphaTest`（iris_currentAlphaTest）換成 legacy 狀態的參考值，車輛第 0 pass 的
    `GL_EQUAL 1.0`（只畫不透明像素）因此有效（否則車窗變不透明，docs/iris_v1_close_noalpha.png）。
  - GL_TEXTURE_2D 關閉：綁 1×1 白貼圖（Iris 程式一定取樣 albedo）。
  - 陰影：Iris 陰影 pass 本來就呼叫實體／方塊實體 renderer，getter 這時回傳陰影程式。半透明第 1 pass 在陰影 pass 不畫
    （否則被排進主 pass、套陰影矩陣）。BlockEntityCulling 在陰影 pass 不用相機視錐（畫面外的軌道／號誌也投影進畫面），
    global 清單重複項以獨立標記（`legacyCullShadowFrame`）只畫一次，不影響主 pass。
  - **大面細分**：光影包在陰影頂點著色器逐頂點做陰影扭曲（Complementary：xy / (|xy|·bias + 1 − bias)），光柵化在扭曲後線性內插；
    RTM 一個車側面常常只有一個 20 m 的四邊形，於是陰影圖裡的車身彎曲、偏移（使用者看到的「弧形、脫離車體的陰影」，車下軌道沒陰影）。
    原版幾何都是方塊大小。Iris 載入時 `LegacyGL.Mesh` 把 QUADS／TRIANGLES 切成邊長 ≤ 1 單位（`-Drtm.iris.subdivideLength`）的小面
    （屬性雙線性／重心內插，繞序不變；Iris 未載入時不切，畫面與效能完全不變）。docs/iris_shadowbefore_*／iris_shadowafter_*
    （正午，同視點；top 為俯視）、iris_lowsun_*（低太陽，參考白色方塊條的陰影落在車側）。
  - 快速路徑：同一 begin() 區段內同一 Iris 程式只完整 apply 一次（綁 framebuffer、Iris uniform／sampler／image），其後每次繪製只上傳
    ModelViewMat、ProjMat、ColorModulator、TextureMat、自算的 ModelViewMatInverse／NormalMat，albedo 以 Iris 的 bindTextureToUnit 重綁；
    `ExtendedShader.lastApplied` 不是它（中間有別的程式）或 alpha 參考值變了就完整 apply；區段結束時 clear()。`-Drtm.iris.noFastPath=true` 可對照。
- `NGTUtilClient.usingShader()`（1.12：裝了 ShadersModCore）＝Iris 光影包使用中（`IrisApi.isShaderPackInUse`，可即時切換）。
  先前只要裝了 Iris 就算，連沒開光影時車輛光效、AE 頭燈也被關掉。
- 光影包下的取捨：光照全由光影包計算 → 車內點光源（`enableCustomLighting`）、光照漸層（lightmap texgen）、AE 螢幕空間頭燈不生效；
  亮度拉滿的燈（號誌燈、LED、頭尾燈）以方塊光 15 呈現，不會有光影包的發光／泛光（試過改走 gbuffers_spidereyes：Complementary
  只寫 colortex0，燈面反而發灰，已放棄）；alpha test 只對應 GREATER／GEQUAL／EQUAL；半透明零件不投影。陰影 pass 會再畫一次 RTM 實體與
  方塊實體（traintest 每幀 legacy draw 約 3.7 萬 → 6 萬）。
- 測試：`./gradlew runClient -PrtmIristest [-PrtmIrisTag=x] [-PrtmIrisTime=6000]`（Iris／Sodium jar 與光影包需手動放進 run/mods、
  run/shaderpacks，run/config/iris.properties 開啟；不是依賴）→ traintest 場景加上原版白色方塊條（陰影參照）、俯視鏡頭、頭燈／車內燈開啟，
  docs/iris_<tag>_*.png；`-PrtmIrisArgs="-Drtm.iris.noSubdivide=true ..."` 傳除錯開關。signaltest／ornamenttest 在光影下的截圖：
  docs/iris_signal_*.png、iris_ornament_*.png（ornament 的 TaiwanRailway SignalPole 洋紅色＝worktree 未放該包，非本修改）。
- 效能（RenderBench tc_1204_prepared，正式 jar，1920×1080、視距 12、每視點 15 秒，Sodium 0.5.8 / Iris 1.7.2 / Complementary Reimagined r5.7.1 預設 HIGH）：

  | 視點 | Sodium | Iris 未開光影 | 光影（快速路徑） | 光影（每次完整 apply） | 光影、不細分 |
  |---|---|---|---|---|---|
  | station_hibiki | 53.9 | 57.9 | 30.0 | 17.0 | 31.9 |
  | mrt_viaduct_station | 227.7 | 286.6 | 99.6 | 70.9 | 100.3 |
  | switch_depot（約 2.8 萬 RTM 方塊實體） | 161.0 | 162.5 | **132.2** | 13.9 | 130.8 |
  | tra_catenary_signal | 521.6 | 582.6 | 175.1 | 154.1 | 179.4 |
  | station_yuzumi | 416.8 | 456.0 | 174.6 | 110.9 | 180.1 |
  | station_yuzumi_train | 316.6 | 353.9 | 156.8 | 90.7 | 165.9 |

  光影包本身的成本（多重 gbuffer、陰影圖、合成）佔大部分；細分在誤差內（0–6%）；快速路徑讓軌道多的 switch_depot 從 13.9 → 132 fps。
  實景截圖 docs/iris_bench_*.png。
- 未驗證：遊戲中切換光影包（已編譯 list 的頂點格式：Iris 擴充格式前 6 個元素與 NEW_ENTITY 相同，理論上兩邊都能畫）、其他光影包（BSL 等）、
  鏡子（MirrorWorldRenderer）在光影下。

## port-wip 清空、TODO(port) 收尾（wip/cleanup，2026-11-14）
- `port-wip/` 剩下的 1.12 原檔逐一與 src/main 比對方法後刪除，目錄已不存在（`tools/port.sh`／`port-gui.sh` 保留，只在重新放入原檔時使用）：
  - `RTMCore.java`：設定項（RTMConfig，同鍵名）、GUI id、按鍵 id、權限名、初始化順序、ModelPackLoadThread、MSIMS、指令、ChunkManager 全在 `RTMCore#onInitialize`。
    `RTMAdvancement.init` 在 1.12 是空的。
  - `CommonProxy.java`：preInit／complete 為空，init 的伺服器端 ModelPackLoadThread 在 `RTMCore#onInitialize`；其餘方法一致。
  - `RTMBlock.java.rest`：所有方塊註冊名、硬度／抗性（移入建構子）、方塊實體 id、方塊顏色一致；TESR 綁定在 RTMClient／RTMWorldClient／RTMGuiClientInit；
    `registerBuildinModel`／`registerBlockModel` 由 1.20 模型 JSON 取代。
  - `RTMItem.java.rest`：所有物品一致；OreDictionary `ingot_steel`／`fuel_coke` → `#rtm:steel_ingots`／`#rtm:coke`（含 c: 共通 tag）；
    `MODEL_TO_ITEM` 由 CustomIconModelHandler 處理；焦炭燃料值經 FuelRegistry。
  - `BlockTrainWorkBench`、`electric/`（BlockConnector、BlockElectricalWiring、BlockSignal、BlockSignalConverter、BlockSpeaker、
    BlockTicketVendor、TileEntityTicketVendor）：逐方法一致。TileEntityTicketVendor 1.12 的 0 格 IInventory 不重現（漏斗無法存取、比較器輸出 0，與 1.12 結果相同）。
  - `ngt/data.ngt`：NGT 開發者本機的金鑰檔（mods/ngt/data.ngt，Base64 版本＋玩家名＋develop_mode），不是資源、1.12 jar 也不含；
    讀取邏輯在 `NGTCertificate`。`pack.json`：1.12 版本檢查用的 PackInfo 範例（"TestHoge"），同樣不打包；讀取 `pack*.json` 的邏輯在 `ClientProxy`。兩者直接刪除。
- `TODO(port)` 全部清除：已完成的改為說明（CommonProxy、RTMItem 標籤、RTMConfig 槍、RenderVehicleBase 移動機械、BlockPaint、NGTUtilClient），
  RTMPacket 未使用的 `skipPacket()` 刪除；確定不做的改為 `port (limitation)` 註解。

### 已知限制（最終清單，`port (limitation)` 註解）
1. 模型包自訂 shader（ModelObject 的 vsh/fsh，ARB／舊 GLSL）不支援，走無 shader 路徑（`GLHelper.getShaderProgram` 回傳 -1）。相機景深、AE 頭燈已另行改寫為 GLSL 150。
2. `NGTUtil.getMethod` 不轉換 MCP／SRG 方法名（欄位 getField／setValueToField 有轉換）；只影響直接呼叫它的包腳本。
3. ~~sai（cache-with-sai）腳本模式沒有 SRG／MCP 成員名轉接~~（2026-11-30 已補上，見「腳本模式 sai」；該模式的繪製腳本比 Nashorn 慢 2～3 倍）。
4. NGTObject 內儲存的實體不會建立（1.20 實體需要真正的 Level）；NGTO 內的方塊實體掛在真實 client world。
5. LegacyGL 選取（picking）模式不畫、不判定 GPU 端幾何（display list／static mesh）；RTM 只用即時幾何選取。
6. LegacyBlockRenderer 不畫 ENTITYBLOCK_ANIMATED 方塊（箱子等）。NGTObjectRenderer 畫方塊失敗時記錄並略過（1.12 會崩潰）。
7. TileEntityCustom#setPos 不能移到其他座標（1.20 方塊實體座標固定）。
8. MCTE 迷你方塊：爆炸抗性／梯子／燃燒／火源不依方塊實體內容；紅石線一律連接（1.12 依輸出條件）。
9. 剪票口（Turnstile）不重現 1.12 的 isSideSolid（側面固體依 meta）；1.20 由方塊形狀決定。
10. 平台差異：有耐久的物品（鋼鋸、船槳、彈匣）不能堆疊；流體／原子彈相關差異見「與 1.12 的差異（平台限制，port: 註解）」。

## 生存模式流程（使用者決定 2026-11-14，wip/survival-test）

`./gradlew runServer -PrtmSurvivaltest`（全新平坦世界，假的生存玩家）從煤一路做到鋼錠、轉爐、電車，49 項 PASS；玩家指南草稿 `docs/survival-guide.md`。
第一根鋼錠來自 1.12 的攪煉爐（`ItemPaddle` 攪拌生鐵流體，熱源焦炭 ≥ 1500°），轉爐（104 鋼鐵材料＋撬棍）需要先有鋼。

- **風箱座標修正**：1.12 `ItemBellows#onItemUse` 寫成 `sy = x - ia[1]; sz = x - ia[2]`，只有送風口在 X = Y = Z 時才加熱得到焦炭，
  一般玩家等於煉不了鐵。改為 `y - ia[1]`、`z - ia[2]`（加熱被點的面反方向那格起往上 3 格的焦炭），其餘 1.12 條件不變
  （焦炭 300°～2000°、周圍空氣 ≤ 2 面、每次 +50°）。
- **1.20 的鐵來源**：1.12 只認鐵礦石方塊（1.20 挖鐵礦會掉粗鐵，要絲綢之觸）。新增 `#rtm:smeltable_iron`
  = 鐵礦石、深板岩鐵礦、粗鐵（＋選用 `#c:iron_ores`、`#c:raw_iron_ores`），`RTMItem.isSmeltableIron`。
  用在 `EntityFluid`（丟進熱焦炭：每個物品 1 個鐵礦石流體，熔化後 2～3 個生鐵，同 1.12）與 `BlockFurnaceFire`
  （丟進爐火：每個物品 1 單位液態生鐵、需 2 焦炭或 8 木炭，同 1.12）。鐵鋸切冷卻的鐵礦石流體仍給 `minecraft:iron_ore`。
- 測試注意：1.20 只有 128 格內有真玩家的區塊才跑隨機刻（強制載入與 FakePlayer 不算），測試對熱風爐磚／鋼板／液態鋼直接呼叫 `randomTick` 模擬。

## 遊戲內指南書 rtm:guide（Patchouli，使用者決定 2026-11-14，wip/guidebook）

選用相依 Patchouli（1.20.4 時期為 `vazkii.patchouli:Patchouli:1.20.4-85-FABRIC`；1.20.1 版用 gradle.properties 的 `patchouli_version`＝1.20.1-84.1；maven.blamejared.com，`modCompileOnly`，fabric.mod.json `suggests`），
和 JEI／REI 一樣：沒有 Patchouli 時 RTM 照常運作，不載入任何 Patchouli 類別。

- `jp.ngt.rtm.compat.patchouli.RTMGuideBook`（不碰 Patchouli）：有 Patchouli 時註冊多方塊預覽，並在玩家加入時給書一次。
  是否給過記在主世界的 SavedData `data/rtm_guide_book.dat`（UUID 清單），所以死亡、重新登入、把書丟掉都不會再給；
  書可以合成：書 ＋ 鐵錠（無序，`data/rtm/recipes/guide_book.json`，`patchouli:shapeless_book_recipe`，
  `fabric:load_conditions` = patchouli 已載入，沒有 Patchouli 時配方直接略過、不記錯誤）。
- `PatchouliHooks`：多方塊 `rtm:converter`（直接用 `BlockConverter` 的 pos_iron／pos_brick，與 `shouldCreateConverter` 同一份資料）、
  `rtm:puddling_furnace`（`ItemPaddle` FURNACE_PATTERN 方向 0 ＋ 生存測試的爐子；橘／黑地毯標示生鐵與焦炭位置，牆用任意實心方塊）。
  自測把兩者以 4 個旋轉放進世界，分別通過 `shouldCreateConverter` 與 `ItemPaddle.matchingFurnaceDirection`（新增，只檢查煙囪／天花板）。
- `Recipe55Component`（模板 `rtm:recipe55`）：RTM 配方頁，從用戶端配方管理器讀 `rtm:shaped55`／`rtm:repair`（經 `RTMRecipeViews`），
  依配方實際寬高畫格子、工作台 → 成品、可否用一般工作台。Patchouli 內建的合成頁畫不出這些配方（1.12 起 `getIngredients()` 就是空的）。
- 內容：`tools/guidebook/<lang>.txt`（zh_tw 為原文，en_us 完整翻譯，ja_jp／zh_cn 精簡版）→ `perl tools/guidebook/gen.pl`
  產生 `assets/rtm/patchouli_books/guide/<lang>/{categories,entries}`（`book.json` 在 data/，`use_resource_pack`）。
  8 類 31 篇 104 頁：入門、煉鋼（依 docs/survival-guide.md）、零件、軌道、列車、號誌與電力、車站設施、追加包。全部可見，未用進度鎖。
- 自測 `./gradlew runClient -PrtmGuidetest`（Patchouli jar 放 run/mods；不用 quick play，從標題畫面建立新的平坦世界）：
  給書一次、合成、多方塊 4 旋轉、4 種語言每篇每頁打開無 Patchouli 錯誤、實際切換遊戲語言（含沒有書資料夾的 fr_fr → en_us）後重開頁面、丟書後存檔重進不再給，`docs/guide_*.png`；
  沒有 Patchouli 時檢查沒給書、沒有配方、沒有錯誤。

## 售票機 GUI 改為 AppleExtended 行為（使用者決定 2026-11-14，wip/vendor-ae）
- 取代 2026-11-11 GUI 選擇第 8 項（售票機 K）：K 的「Ticket」/「Ticket book」會開 20 個價格按鈕的畫面，但按價格什麼都不做。
  現在照 AE 1.12（`VendorScreenSelectTicket`）：按鈕送 `PacketNotice("vendor:ticket")` / `("vendor:ticketbook")` 給伺服器，
  `PacketNoticeHandlerServer` 在玩家位置丟出免費的單程票（`ticket` meta 1）/ 回數票（`ticketBook` meta 11）；畫面維持在選擇畫面。
- 封包在售票機容器（`ContainerTicketVendor`）開著時送出（GUI 本身就是該容器畫面），與伺服器端「只在開著售票機容器且在附近時接受」的檢查相容。
- 其餘不變：容器、方塊互動、模型選擇。`VendorScreenSelectPrice` 保留但不再被開啟。
- 物品說明 `usage.item.istlobj.ticket_vendor`（en_us.json、內建 ja_JP/zh_CN/zh_TW.lang）由「未實裝」改為說明可免費取得車票/回數票。
- 測試：guitest 售票機步驟改為按「Ticket」→ 伺服器端玩家附近/物品欄出現 1 張 meta 1 車票、按「Ticket book」→ 1 本 meta 11 回數票，
  且按前檢查伺服器端玩家開著 `ContainerTicketVendor`；截圖 `guitest_ae_ticket_vendor.png`（取代 `guitest_k_ticket_price.png`）。

## 高面數列車的繪製 FPS（2026-11-14，wip/fps-highpoly）
畫面不變的前提下降低 RTM 每幀 CPU／GPU 成本。測試模型：500系（`500_full_v_v20231009.zip`，每節 MQO 9–13 MB）、E001（`[RTM]E001_v0.5_LITE.zip`＋MugenTrainSoundLib）。
使用者說的 E7 系：PrismLauncher 各 instance 的 mods／resourcepacks 內 zip（492 個不重複檔）沒有任何 trainName 含 E7／W7 的 ModelTrain，未找到。

### 量測工具
- `jp.ngt.rtm.client.bench.HighPolyBench`（`-Drtm.hpbench=true`，量測專用）：平坦世界 (6000, -6000) 用 marker 一段一段鋪直線軌道（多條平行 `rtm.hpbench.tracks`），
  依 `rtm.hpbench.models` 放一列車；固定視點（`name dx dy dz yaw pitch`），每視點依 `rtm.hpbench.modes` 輪流量測（`RenderPerf.applyMode`：`base`＝全部優化關＝舊路徑、`opt`、`opt-<名稱>`、`only-<名稱>`），
  CSV：fps、中位／p99 幀時間、RTM CPU／GPU 時間、level GPU 時間、legacy draw 數；最後每個模式各截一張圖（同一 session，腳本內的亂數狀態——例如 500系的遮陽板——相同）。
- `RenderProfiler`（`-Drtm.renderprofile=true`）：車輛 pass 0 與 LegacyTranslucentPass 區段的 CPU 時間與 GL timestamp query 的 GPU 時間。
- `-Drtm.perf.dual=true`（量測用）：display list 同時存 arena 與 VertexBuffer 兩份，`arena` 可在執行中切換。
- 腳本與工具在 scratchpad `hp/`（`hp_run.sh`：正式 jar、無啟動器 Fabric 用戶端，classpath 借用 RTM_RenderBench/fabric1204）。

### 時間花在哪（基準，500系 8 節，1920×1080，視距 12，JFR 2 ms 取樣）
- CPU 受限：幀 5–7 ms 中 RTM 約 4–5 ms，GPU（整個 level）約 2 ms。
- 繪製腳本（Nashorn，每節車每幀 NORMAL 9 材質＋TRANSPARENT 6＋LIGHT 5 ≈ 20 次 render()）約佔 render thread 45%；其中一半是 `LegacyGL.draw`：
  `glDrawElements` 與 **每個網格各自的 VAO 綁定**（`glBindVertexArray` 約 11%）各佔大頭，其餘為逐次 uniform／sampler 設定、HashMap 查 list、配置記憶體。
  callList 每幀約 1 萬次，84% 是目前材質沒有幾何的空 list。
- 另有非繪製部分（不改）：client tick 約 20%（車輛聲音腳本 SoundUpdater、500系 render 腳本寫 DataMap 造成的 PacketNotice 解析）。

### 變更（都可用 `-Drtm.perf.<名稱>=false` 關閉；畫面相同）
1. `arena`（`LegacyMeshArena`）：display list 的幾何（NEW_ENTITY、sequential index）改放進共用 32 MiB 緩衝區，一個緩衝區一個 VAO；
   繪製用 `glDrawArrays(mode, first, n)`（＝原版 identity index 的 glDrawElements），QUADS 用原版共用的 quad index buffer ＋ `glDrawElementsBaseVertex`。
   VAO 只在不是目前綁定的時候才綁（`GlStateManagerVaoMixin` 記錄 `GlStateManager._glBindVertexArray`；每個 legacy 區段開始、區段外的繪製一律重綁）。
   list 刪除時範圍歸還（first-fit＋合併），chunk 不釋放。Iris 擴充頂點格式等不符合條件的照舊用 VertexBuffer。
2. `drawpath`：list 以陣列表查（不再 boxed HashMap）；legacy_gl uniform 依 shader 實例快取（不再每次用字串查）；
   sampler 單元只在 shader 貼圖或任何貼圖綁定（`_bindTexture`／`_deleteTexture(s)` 由 mixin 計數）改變後才重綁；uniform 比較與 shader color 備份不再配置陣列。
3. `cull`：display list／static mesh 在上傳時記下物件空間包圍盒；繪製時若 8 個角都在 `ProjMat × ModelViewMat`（與 shader 用的同一組矩陣）
   同一個裁切面外（含 1e-3 餘量；GL_DEPTH_CLAMP 開啟時不用近／遠面），就不送 uniform 與 draw call——GPU 本來就會把這些圖元全部裁掉。
   只用於三角形類（線／點可比幾何寬）、只在 legacy 區段內、非 legacy 投影、非 Iris 程式。**腳本照常執行**（DataMap、動畫、聲音等副作用不變），只是不提交看不到的幾何。
4. `stream`：immediate 幾何（glBegin/glEnd、Tessellator）寫進串流緩衝區（滿了 orphan），不再每次 glBufferData＋3 次 VAO 綁定。

### 結果（同一 session 交替 base／opt，各 5 秒 ×3 輪，取第 2、3 輪平均；平均 fps）
| 情境 | close | long | cab | interior | side |
|---|---|---|---|---|---|
| 500系 8 節，原版 | 188 → 221 (+18%) | 157 → 189 (+21%) | 186 → 278 (+50%) | 158 → 191 (+20%) | 159 → 239 (+51%) |
| 500系 8 節，Sodium 0.5.8 | 215 → 255 (+18%) | 178 → 222 (+25%) | 213 → 331 (+55%) | 176 → 216 (+23%) | 180 → 276 (+54%) |
| E001 10 節，原版 | 747 → 841 (+13%) | 557 → 674 (+21%) | 959 → 1348 (+41%) | 815 → 955 (+17%) | 795 → 1215 (+53%) |
| 500系 8 節，Iris 1.7.2＋Complementary r5.7.1 | 114 → 118 (+3%) | 102 → 104 (+2%) | 119 → 120 (+1%) | 102 → 104 (+2%) | 104 → 105 (+1%) |

| 32 節（4 列平行） | many（從車尾縱看） | many_mid（側面中段） |
|---|---|---|
| 原版 | 64 → 75 (+17%) | 48 → 70 (+45%) |
| Sodium | 66 → 77 (+17%) | 49 → 73 (+47%) |
- RTM CPU（500系原版）：close 3.90 → 3.23 ms、cab 4.04 → 2.47 ms；many_mid 的 RTM GPU 14.4 → 2.2 ms（畫面外車輛不再送出）。
  全部在畫面內時 GPU 也略降（many 8.9 → 5.3 ms），應是共用緩衝區的頂點讀取較集中。
- Iris 光影下幾乎沒變：光影包本身佔大部分，Iris 程式走 `drawIris`（不做裁切），光影開啟時編譯的 list 是 Iris 頂點格式（不進 arena）。

### 畫面相同的驗證
- HighPolyBench 每個視點在同一 session 截 base、opt、再 base：原版／Sodium／E001 全部 17 個視點 base 與 opt **0 像素差異**，
  例外只有駕駛室視點擋風玻璃外遠方的原版村莊房屋（±1，base 與 base 之間、opt 與 opt 之間同樣出現，與 RTM 無關）與 E001 side 1 個像素（±1，base 對 base 也有）。
  Iris 光影本身每幀不同（base 對 base 也有大量差異），無法逐像素比對。
- 自測 traintest／modeltest／culltest／guitest／signaltest／ornamenttest：master 跑兩次（m、m2）與本分支比較，無缺少幾何；
  差異都在 master 自己兩次之間就會變的地方（列車停車位置、軌道枕木相位、植物隨機大小、手持物品動畫、GUI 背後世界），guitest 同樣 72 PASS／1 FAIL（K 車站 NBT，master 也 FAIL）、Load errors 0。

### 未做（會改變畫面或行為，需使用者決定）
- 整節車在畫面外時連腳本都不跑：可再省下腳本成本（目前 cab 視點剩下的 RTM CPU 大多是 7 節看不到的車的腳本），但腳本在 render 裡寫 DataMap、算門／遮陽板動畫時間、播聲音（500系就有），
  跳過會改變回到畫面時的狀態與多人同步——1.12 一律繪製（weather effect）。
- 依距離降低細節（LOD）、半透明 pass 對全不透明材質略過（需逐 texel 判斷，取樣邊緣可能產生中間 alpha）：會改畫面或難以保證相同，不做。
- 連續 draw 合併（相同狀態、相鄰 arena 範圍）：畫面相同，但腳本可在兩次 draw 之間直接呼叫未模擬的 LWJGL GL 函式，延後送出可能讓狀態套錯，暫不做（immediate 繪製；display list 內的合併見「Display list 合併與精簡重播」）。
- tick 端：聲音腳本、DataMap 封包字串解析約佔幀時間 1 成，屬遊戲行為，未動。

## Display list 合併與精簡重播（wip/render-opt，2026-11-22）
- 錄製：`LegacyGL` 編譯 list 時改存結構化 op（`compat.ListCompiler.Rec`：op code＋int／float／物件運算元），不再每次呼叫建一個 lambda
  （immediate 模式的 translate／color 等原本也每次配置一個 lambda，現在只是 null 判斷）。glEndList 時由 `ListCompiler` 處理：
  1. `compactlists`（`-Drtm.perf.compactlists=false` 關閉）：刪掉 list 內可證明沒有作用的狀態設定——
     (a) 設成 list 內先前已設的同一個值（進入 list 時的狀態未知，每個狀態的第一次設定一定保留；未配對的 popAttrib、巢狀 glCallList、
     貼圖 supplier 之後視為未知）；(b) 在任何讀取之前就被再設一次（讀取者：draw、矩陣 op（讀 matrix mode），以及保守地全部：
     attrib push／pop、巢狀 list、texParameter、點光源、lightmap texgen、貼圖 supplier、list 結尾）；
     (c) 本來就沒作用的 glEnable(GL_COLOR_MATERIAL／NORMALIZE／RESCALE_NORMAL／FOG)。
     重播改為 op code＋運算元陣列的直譯迴圈（`LegacyGL.run`），呼叫的方法與舊 lambda 相同（GL_COMPILE_AND_EXECUTE 中巢狀重播的行為也相同）。
  2. `merge`（`-Drtm.perf.merge=false` 關閉，需 `arena`）：QUADS／TRIANGLES 的 draw 先把頂點暫存在 CPU，list 結束時把
     「相同 modelview、中間只有被刪掉的狀態設定或還原 modelview 的 push…pop」的連續 draw（相同模式、相同頂點旗標）合成一個 arena mesh，
     畫在第一個 draw 的位置（頂點、圖元、順序、uniform 都相同；包圍盒＝聯集）。中間有其他 op（狀態改變、貼圖綁定、glNormal、
     texture／projection 矩陣、巢狀 glCallList、static mesh、點光源、texgen、attrib）就不合併。之後 push…pop 之間只剩矩陣 op 的整段刪除。
     先前「連續 draw 合併」不做的顧慮（腳本在兩次 draw 之間直接呼叫未模擬的 GL）不適用於 display list：那些呼叫在編譯時就執行、不錄進 list。
  3. `-Drtm.perf.mergebake=true`（**預設關閉**，不在 applyMode 內）：也跨 list 內的 modelview 變換合併，只限能讓 byte 法線精確對應的變換
     （平移、等比縮放、軸置換／鏡像），頂點烘焙到第一個 draw 的座標系；list 沒自己設 matrix mode 時假設 GL_MODELVIEW，在別的 mode 被呼叫時
     改用保留的未合併 op（各段以逆變換畫合併 mesh 的子範圍）。CPU 烘焙的位置與 GPU 矩陣乘法捨入不同，會有少量邊緣／共面 z 判定像素不同，所以預設不開。
- `RenderPerf.applyMode` 加入 `merge`、`compactlists`；兩者都在編譯 list 時決定，執行中切換只在 `-Drtm.perf.dual=true` 時有效
  （同時保留各種形式；合併 mesh 只放 arena，不做需要 fallback 的合併）。
- 驗證：
  - `-Drtm.perf.verifylists=true`（`ListVerifier`）：每個編譯的 list 在模擬狀態上把「錄下的 op」與「產生的程式」各跑一次（任意進入狀態、
    matrix mode GL_MODELVIEW 與 GL_TEXTURE、巢狀 list 以相同的任意變化代替），比對畫出的頂點串流（眼座標位置／法線在捨入內、其他屬性 byte、
    繪製時狀態與 texture／projection 矩陣）及結束後的狀態與矩陣堆疊。railtest＋traintest＋signaltest＋ornamenttest＋modeltest：663 個 list、1326 次比對、0 不符。
  - `-PrtmIrisArgs="-Drtm.clienttest.listmerge=true"`（clienttest 內的 `ListMergeSelfTest`）：同一 session 以兩種設定各編一份 list，同一幀畫進兩個離屏
    target 逐像素比對。9 種情形（平移、軸旋轉／鏡像／縮放、任意旋轉、狀態、巢狀 list、attrib、在 GL_TEXTURE mode 呼叫、頂點色、同矩陣）**全部 0 像素差異**；
    開 mergebake 時 5 種有 1–14 個像素不同（邊緣與共面 z 判定，最大通道差 112）。
  - 5 項自測截圖與 master 兩次執行比較：沒有缺少幾何；同一份程式碼跑兩次本身就有同等量的差異（植物大小、列車／相機位置、區塊時機），跨次比對無法逐像素證明。
- 實際效果：RTM 本身的 list（Parts 每材質一個、軌道 tessellateParts、NGTO）幾乎都只有 1 個 draw，自測場景 0 個可合併；compactlists 刪掉約 6 成的 op
  （modeltest 結束時 2717 → 1107，多半是軌道每段的 lightmap 設定與重複狀態）。合併只對自己編 list、同矩陣下多次 draw 的包腳本有用（自測 samematrix：
  200 次呼叫 4.6 → 2.8 ms）；精簡重播本身在以 draw 為主的 list 上量不出差異。

## 大型追加包貼圖不再卡住畫面（使用者決定 2026-11-14，wip/async-textures）
- 問題：模型貼圖在第一次繪製時才由 `NGTUtilClient.bindTexture` → `TextureManager#getTexture` 建 SimpleTexture，在 render thread 上
  從 zip 讀檔、解 PNG、上傳。8192×8192 的貼圖（84 MB 的 PNG）讓那一幀停 1.3 秒；F3+T 時所有已載入的包貼圖再同步讀一次（1.5 秒）。
- 作法（`compat.pack.PackTextures`、`AsyncPackTexture`、`mixin.client.GameRendererTexturePumpMixin`）：
  1. **對象**：由追加包橋接（`RTMPackResources.serves`，含內建 rtm_builtin）提供的 `.png`，`textures/gui/` 除外。其餘（原版、GUI、
     模組 jar 的貼圖、`-Drtm.texture.async=false` 時全部）照舊同步。
  2. 第一次 bind：render thread 上在原版 TextureManager 以同一名稱登錄 `AsyncPackTexture`（`release`、`getTexture(rl, null)`、
     F3+T、追加包管理的釋放都照原版流程走到它）。
  3. **背景解碼**：「RTM texture decode」執行緒（最多 2 條、處理器 1/4，`LoadThreads.PRIORITY` 低於一般、daemon）用的就是
     SimpleTexture 原本的程式 `SimpleTexture.TextureImage.load`（同一 NativeImage.read、同一 .mcmeta blur／clamp）。等待上傳的解碼結果
     超過 768 MB（`-Drtm.texture.pendingMB`）時解碼端等待。
  4. **分段上傳**：每幀開頭（GameRenderer#render HEAD）在 2 ms（`-Drtm.texture.uploadBudgetMs`）內以 2 MB 為一段
     （`-Drtm.texture.sliceKB`，8192 寬＝64 列）上傳：`TextureUtil.prepareImage(id, 0, w, h)` ＋ `NativeImage.upload(0, 0, y, 0, y, w, n, blur, clamp, false, false)`，
     與 SimpleTexture#doLoad 的呼叫相同，只是分列；無 mipmap、RGBA、NEAREST／REPEAT（或 .mcmeta 指定）。最後一段上傳完才把 id 換給貼圖物件。
  5. **載入中的替代物**：id 是共用的 1×1 透明貼圖；LegacyGL 在它綁定且 GL_TEXTURE_2D 開著時**不畫該網格**（與視錐裁切同一路徑，
     狀態照樣設定／還原），所以用到該貼圖的部分在那幾幀不出現（docs/texhitch_after_transition.png：車體尚未出現、轉向架已出現）。
     LegacyGL 以外直接拿 id 去畫的程式看到的是透明像素。這期間對它的 `glTexParameteri`／`setFilter` 記下來，上傳完成後套用在真正的貼圖上。
  6. display list 中的 `bindTexture` 改為**重播時才查 id**（`LegacyGL.bindTexture(IntSupplier)`）：載入中編譯的 list 之後會綁到載好的貼圖，
     F3+T 後也綁到目前的貼圖（1.12 是把編譯時的 id 烤進去）。
  7. **重新載入**：F3+T／追加包管理的資源重新載入呼叫 `reset` → 背景重新解碼，**舊圖保持綁定直到新圖上傳完**（不出現替代物），
     然後刪除舊的 GL 貼圖。`release`／被取代（失敗時換成 missing）→ `close` 刪除 GL 貼圖、丟棄進行中的解碼與上傳（NativeImage 一併 close）。
     讀取失敗與原版相同：記錄「Failed to load texture」並在該名稱登錄 missing 貼圖（下次 F3+T 移除後重試）。
  8. 腳本：`renderer.bindTexture`、`GLHelper`、`LegacyGui.bindTexture` 都經過 `NGTUtilClient.bindTexture`，同樣非同步；
     腳本直接用 TextureManager（1.20 沒有 1.12 的 bindTexture）或 GL id 的程式不受影響（照原版同步）。
  9. Iris：`drawIris` 前就略過，與一般路徑相同；陰影 pass 同樣不畫載入中的網格。
- **預先載入**（`config/rtm.cfg` → `Model` → `preloadTextures`，預設 false，四語系 tooltip）：模型組建構時記下所有模型貼圖、
  光源貼圖、號誌牌／旗等 TextureSetBase、車輛方向幕的名稱；開遊戲的模型包載入在建構完成後（Swing 視窗第 2 條進度「Preloading textures n/m」、
  `modelConstructed` 之前，所以世界開啟時都已在顯示記憶體）全部背景解碼＋上傳（此時每幀上傳 30 ms）。依 PNG 標頭估計大小，
  上限＝`-Drtm.texture.preloadBudgetMB`，否則專用顯示記憶體的一半（GL_NVX_gpu_memory_info／GL_ATI_meminfo），否則 2 GiB；超過時依名稱順序
  載到上限為止，其餘照常第一次使用時載入，WARN 記錄＋進入世界時聊天欄提示一次（`rtm.texpreload.over_budget`）。
  遊戲中打開會在背景預先載入；追加包管理重新載入（資源重新載入完成後）也會背景預先載入新的包。腳本自己指定的貼圖不在清單內，照常非同步。

### 量測（`./gradlew runClient -PrtmTexhitchtest`，`TexHitchSelfTest`；i7-13700K、8 GB GPU、視窗 854×480、vsync 120 fps 上限，55 包＋測試包）
測試包 `tools/testpacks/RTM_BigTextureTest`：內建 223 模型＋`tools/GenBigTexture.java` 產生的 8192×8192 PNG（223.png 放大＋固定雜訊，84 MB；gradle 產生、不入庫）。
先讓內建 223-2000_M 出現（模型建構的基準），再在鏡頭前生成 BigTex8K_M；每幀時間以 WorldRenderEvents.END 記錄。
before = 同一 jar `-Drtm.texture.async=false`（＝原本的同步載入）。

| | before（同步） | after（非同步） | after＋preloadTextures |
|---|---|---|---|
| 8K 列車生成入鏡：最長一幀 | **1323–1338 ms**（3 次） | **55–65 ms**（4 次） | 107 ms |
| 同上：> 50 ms 的幀 | 1 | 1（貼圖完成後第一次真正繪製該列車） | 1 |
| 內建 223 生成入鏡（對照，無大貼圖） | 22–43 ms | 22–44 ms | 40 ms |
| 車體不出現的幀 | 0 | 168–169 幀（1.46 s：解碼 1.27 s＋上傳） | 0 |
| F3+T（8K 列車在畫面內）：最長一幀 | 1502–1553 ms | 252–260 ms | 283 ms |
| F3+T 期間替代物幀 | 0 | 0 | 0 |
| 每幀上傳步驟最長 | — | 7.7–9.8 ms（一段 2 MB＋256 MB 的 prepareImage） | 38 ms（F3+T 重載 1732 張時） |

- after 剩下的那一幀（55–65 ms）在貼圖完成的那一幀，與 223 第一次出現的 22–44 ms 同類：該車的網格第一次真正送出（建構時被略過）＋
  驅動第一次使用 256 MB 貼圖；試過每段 glFlush／glFinish 沒有改變（52–63 ms）。
- 記憶體：heap 不變（3080 MB 前後）；8K 貼圖顯示記憶體約 270 MB（NVX 可用量），與 before 相同；解碼中的影像在 heap 外，暫存上限 768 MB。
  release 後重新載入、F3+T 後 live 統計回到同一數值（279 MB＝8K＋其他已用貼圖），無洩漏。
- **預先載入**：55 包的模型貼圖 2159 張需要 6574 MB，上限 4096 MB（8 GB 的一半）→ 預先載入 1732 張（4095 MB），**模型包載入時間 24.3 s → 26.9 s（＋2.9 s）**；
  8K 列車入鏡 0 幀替代物。107 ms 一幀推測是 4 GB 貼圖超過實際可常駐量後驅動換頁（第一次使用）。
- **畫面相同**：8K 貼圖以 glGetTexImage 讀回的 SHA-256（`6ba191c2…`）、尺寸、內部格式 RGBA、MIN／MAG NEAREST、REPEAT、MAX_LEVEL 0
  在 before／after／preload／F3+T 後**全部相同**。截圖 docs/texhitch_before_loaded.png 與 texhitch_after_loaded.png **0 像素差異**
  （兩次 after 各自與一次 before 0 像素差異；before 自己兩次之間因列車停車位置不同差 27607 像素）；F3+T 前後 0 像素差異。
  `-Drtm.texture.trace=<名稱>` 記錄某貼圖第一次 bind 的堆疊（除錯用）。
- 迴歸（本分支，55 包）：traintest（TK5000-1／223 放置、行駛、駕駛、座位）正常、modeltest done noShader 0、guitest 72 PASS／1 FAIL
  （K 車站 GUI，master 相同）、packmgrtest 59 PASS／0 FAIL（連續 apply 的貼圖數檢查通過；第一次執行在第 1 步繪製 TK5000 時
  `modelSet.modelObj` 為 null 崩潰，與貼圖無關，重跑未再出現）；各測試都沒有「Failed to load texture」。

### 已知限制
- 第一次看到某模型時，用到尚未載入貼圖的部分會缺幾幀（小貼圖 1–2 幀，8K 約 1.5 秒）；不想要可開 preloadTextures。
- 預先載入的上限是估計值（PNG 標頭 w×h×4）；顯示記憶體查不到的 GPU 用 2 GiB。不做磁碟上的解碼快取（使用者決定）。

## 列車離開視野再回來：模型 223 閃爍、幽靈車（使用者回報 2026-11-15，wip/ghost-flicker；1.12.2 同樣的錯誤）

### 原因：fixRTM 的 NotifyUntracked 與重新追蹤互相競爭
- 1.12 fixRTM：用戶端的 RTM 車輛／轉向架離開世界時（`onRemovedFromWorld`）送 `NotifyUntracked`，伺服器把該玩家從追蹤集合移除。
  原意是 1.12 用戶端會自己卸載實體（用戶端區塊卸載）而伺服器仍在追蹤（範圍 1024），之後才能再送一次生成。
- 1.20 的用戶端只會依伺服器指示移除實體（`ClientLevel#removeEntity`：移除封包，或同 id 的生成封包取代舊實體），所以這個通知只會晚到：
  1. 玩家離開範圍又在一個往返時間內回來：伺服器送「移除＋生成」，用戶端對「移除」回 NotifyUntracked，伺服器收到時已重新追蹤，
     卻把玩家移除 → 之後不再送 PacketVehicleMovement、實體資料、移除封包給該玩家 → **車停在用戶端最後看到的位置，車開走或被移除後仍留著（幽靈車）**。
  2. 下一次追蹤檢查（玩家或列車跨區段）又開始追蹤 → 生成封包以同 id 取代用戶端實體 → 新實體在 PacketNBT 到達前是預設模型（223-2000），
     被取代的實體又送 NotifyUntracked → 迴圈：**只要有東西在動，每幾幀就在 223 與選擇的模型之間閃爍**。
- 另一個次要原因：`TickProcessQueue#newEntries` 是一般 ArrayList，PacketNBT 的處理在網路執行緒加入、tick 在主執行緒取出
  → 可能遺失（該車維持 223 直到 3–4 秒後的 requestSync），或讀到 null（原碼已有「たまにnullになる」註解）。

### 修正（其他行為不變）
- 用戶端不再送 NotifyUntracked（`EntityVehicleBase.kt`／`EntityBogie.kt` 的 `onRemovedFromWorld` 改為空）。
- 伺服器忽略 NotifyUntracked（舊版用戶端仍會送）；封包仍註冊，協定相容。也因此不再有 "entry for #id not found" 錯誤日誌。
- `TickProcessQueue#newEntries` 改為同步串列，搬移時加鎖。
- 未改：重新進入範圍時，PacketNBT 到達前的第一個 tick 仍是預設模型（1.12 同樣；生成與模型狀態是兩個封包）。

### 測試 `./gradlew runClient -PrtmRetracktest`（`RetrackSelfTest`，整合伺服器，Toukou_TK5000-1 ×3 輛＋轉向架，區塊強制載入）
- 10 輪：玩家傳送 400 格外 1／2／3／5／20 tick 後回來，或伺服器在同一 tick 停止並重新追蹤（模擬真實伺服器的往返延遲）；
  回來後 45 tick 內每 5 tick 跨區塊、之後靜止，1 號車行駛 50 tick 後停車。檢查每幀模型、用戶端實體是否被重建、伺服器追蹤集合、
  車輛位置、最後離開後用戶端是否殘留車輛／轉向架。
- 修正前（fix 檔案 stash）：14 PASS／17 FAIL。第一次同 tick 重新追蹤之後的每一輪：每輛車在 140 tick 內被重建 26–39 次，
  35–80% 的幀畫成 223（全程 7736–12183 幀），9 個實體都不在伺服器的追蹤集合；離開後用戶端殘留 3 輛車＋6 個轉向架（幽靈車）。
- 修正後：31 PASS／0 FAIL，預設模型 0 幀、重建 0 次、離開後殘留 0。

## 軌道多的視點 FPS 第二輪＋電車線不再依視角消失（2026-11-15，wip/rail-fps）
### 量測（RenderBench 私有副本，正式 jar，1920×1080、視距 12；`-Drtm.renderprofile=true -Drtm.renderprofile.gpu=false`）
- RenderBench 新增同 session A/B：`-Drtm.bench.modes=<RenderPerf 模式,...>`（`opt-a+b`＝除 a、b 外全開）、`rtm.bench.rounds`、`rtm.bench.shotmodes`，
  每個視點每個模式一列寫到 `<out>.modes.csv`（fps、中位／p99、RTM 方塊實體 CPU、level GPU、用戶端 tick ms、伺服器 mspt），最後每個模式截一張圖。
  RenderProfiler 也包住傳統 TESR 的 pass 0（`rtm.renderprofile.gpu=false`＝只量 CPU，數千個軌道核心不必各下 GL query），並有子區段計時
  （SUB：0 道碴、1 靜態 list、2 動態腳本、5 draw 前段、6 drawBound 的 uniform、7 glDraw*；每 2000 幀記錄一次）。
- `-Drtm.bench.noflicker=true`（量測用 mixin `LightTextureBenchMixin`）：原版 lightmap 的方塊光閃爍每 tick 用 Math.random，同一畫面兩張截圖會在
  有光的地方差 ±1；固定為 0 後同一 session 的截圖可以逐像素比對。
- switch_depot（2.8 萬個 RTM 方塊實體，1.12 AE 約 197–217 fps）：幀 7.0 ms 中 **RTM 方塊實體 CPU 5.6 ms**，level GPU 只有 0.85 ms＝CPU 受限。
  其中分岐器軌道的 `renderRailDynamic` 腳本 5.0–5.5 ms（每幀約 5400 次 draw：每個點每段 2 個零件各一次 glCallList），道碴 0.07 ms、靜態 list 0.33 ms、
  TESR 包裝約 0.2 ms。每次 draw：drawBound 的 uniform 處理約 435 ns（IdentityHashMap 查／存＋逐一比較約 25 個 uniform）、glDrawArrays 約 130 ns。
- 另外：用戶端每 tick 走訪 2.8 萬個軌道方塊的 ticker 約 3 ms（JFR 看起來佔 4 成是取樣偏差，以實際 tick 計時為準），整合伺服器 mspt 約 5 ms。
### 變更（畫面不變；都可關閉對照）
1. `RenderPerf.uniforms`（`-Drtm.perf.uniforms=false` 關閉）：legacy_gl 已套用的程式的 uniform 以陣列（依 shader uniform 清單順序）記錄上傳值，
   不再每次 draw 對每個 uniform 做 IdentityHashMap 查詢與寫入；`Uniform` 的 dirty 旗標（set 時設、upload 時清，accessor `UniformAccessor`）為 false 的
   uniform 自上次上傳後沒被 set 過，程式裡就是這個值，直接略過比較。區段開始的完整 apply 不再為每個 uniform 配置兩份複本（陣列重用）。上傳的值與時機的判斷
   （值相同不上傳）與原本相同。
2. 軌道方塊（`TileEntityLargeRailBase`／`TileEntityLargeRailSwitchBase`，不含核心）不再有原版 ticker（`RailBaseTicking`，`-Drtm.perf.railTicker=false` 關閉）：
   1.12 的 `update()` 在伺服器端什麼都不做，用戶端只在第一次找到核心的那個 tick 標記重繪並設 `finishSetupBlockBounds`。伺服器：不註冊 ticker。
   用戶端：未完成設定的方塊放在小清單，於 `Level#tickBlockEntities` 開頭（原版方塊實體 tick 的時段，同一 tick 的實體 tick 之後；mixin `LevelRailBaseTickMixin`）
   以原版 ticker 相同條件（未移除、仍在其區塊、世界邊界內、方塊狀態符合型別）呼叫同一個 `update()`，完成後移出。
### 結果
| 同 session A/B（各 8 秒 ×2 輪平均，`opt-uniforms` → `opt`） | switch_depot | tra_catenary_signal | station_yuzumi_train | mrt_viaduct_station | station_yuzumi | station_hibiki |
|---|---|---|---|---|---|---|
| 原版 fps | 161.6 → **180.5（+12%）** | 382 → 349（雜訊，見下） | 249 → 257 | 169 → 173 | 323 → 320 | 56.1 → 55.3 |
| 原版 RTM CPU ms | 4.79 → 4.08 | 0.48 → 0.50 | 0.75 → 0.74 | 0.84 → 0.82 | 0.59 → 0.58 | 12.3 → 12.4 |
| Sodium 0.5.8 fps | 136.9 → **152.2（+11%）** | 463 → 461 | 297 → 315 | — | — | — |
| Sodium RTM CPU ms | 6.31 → 5.60 | 1.53 → 1.53 | 2.57 → 2.45 | — | — | — |
- tra_catenary_signal（400 fps 級）兩種模式交替時整段時間持續下降（opt-uniforms 406→359、opt 363→335），RTM CPU 不變，屬機器負載變動；本機量測時使用者的
  另一個 Minecraft 用戶端也在執行。station_hibiki 是其他方塊實體（每幀約 3000 次 draw）佔 12 ms，與軌道無關，見下方提案。
- 軌道 ticker（同一 jar，`railTicker=false` 與預設分兩次 session）：switch_depot 用戶端 tick **2.8–3.1 → 1.2 ms**、整合伺服器 mspt **4.9–5.7 → 2.0–2.2 ms**；
  tra_catenary_signal tick 1.6–2.3 → 0.9–1.0 ms、mspt 2.5–4.7 → 1.6–1.9 ms（專用伺服器同樣省下）。
- 跨 session（變動大，僅供參考）：master 0.0.20.1 switch_depot 130–144 fps，本分支 150–181 fps；1.12 AE 197–217 fps。剩下的差距主要是每個分岐器每幀
  數千次 draw call 的驅動成本（1.12 的 glCallList 在驅動內），要再降只能合併 draw（見提案）。
### 畫面相同的驗證
- 上表每個視點同一 session 截 opt-uniforms／opt／opt-uniforms（noflicker）：原版 6 視點、Sodium 3 視點、railTicker 關閉 3 視點，**全部 0 像素差異**；
  例外只有 mrt_viaduct_station 一塊 170×10 像素的區域（opt-uniforms 對 opt-uniforms 也差 25 像素，是會隨時間變化的看板腳本）。
- 自測（本分支）：`-PrtmRailtest` 1 PASS／0 FAIL、`-PrtmSignaltest` 2 PASS／0 FAIL、`-PrtmTraintest` 0 FAIL、`-PrtmCulltest` 全部 PASS，Load errors 0；
  截圖與已提交的 docs 差異只有生物位置與時序（軌道、道碴、號誌、電車線相同）。

## 電車線只受描繪距離限制（使用者規則 2026-11-15，wip/rail-fps）
- 現象：持有電車線的接點（礙子／Connector）不在畫面內時，整段電車線依視角消失。
- 原因（兩個）：
  1. 1.20 的全域方塊實體清單（`shouldRenderOffScreen`；Sodium 同樣）只在該 16³ 區段**編譯**時更新，而區段只在曾進入畫面後才編譯：載入世界時在背後、
     或放置時沒在看的接點，直到該區段進入畫面前都不在清單上 → 電車線中段在眼前也不畫。
  2. AppleExtended 1.12 的 `TileEntityConnectorBase#getRenderBoundingBox` 是接點周圍 ±32／±16 格，長電車線（最長 64 格）遠端那半段在框外，
     框不在視錐內就被 BlockEntityCulling 裁掉。KaizPatchX 把這個框註解掉（INFINITE）。
- 修正：`TileEntityConnectorBase#getRenderBoundingBox` 改為 INFINITE（＝K）；`RenderElectricalWiring.init`：每幀原版方塊實體 pass 之後
  （`WorldRenderEvents.AFTER_ENTITIES`），已載入、這一幀還沒被測試過的接點經 `BlockEntityRenderDispatcher.render` 繪製（`shouldRender` 的距離判斷照舊，
  `BlockEntityCulling` 的每幀標記保證一幀只畫一次）。距離上限不變：接點方塊中心到攝影機 < `getMaxRenderDistanceSquared`（＝視距×16 格，同 1.12/K）。
  `-Drtm.wire.allLoaded=false`：回到修改前（AE 的框、無補畫）。
- 測試：`-PrtmCulltest` 新增 5 個電車線視點（礙子相距 60 格，於 y 15）：wire_mid（距根端 48 格、兩端及舊框都在畫面外，根端區段未編譯）、
  wire_near_limit（距離上限內 12 格）、wire_beyond（上限外 12 格 → 不畫）、wire_mid_compiled、wire_along（在線旁沿線看、根端在背後）。
  修改前：wire_mid、wire_along **FAIL**（根端 0 次繪製）；修改後 5/5 PASS。圖：`docs/culltest_before_wire_{mid,along}.png`、`culltest_after_wire_{mid,along,beyond}.png`。
  Sodium 下未另跑 culltest（AFTER_ENTITIES 在 Sodium 也會觸發；Sodium 的 tra_catenary_signal 視點 A/B 0 像素差異）。
### 軌道 FPS 未做的部分（會改變畫面或無法保證逐像素相同，需使用者決定）
- 分岐器動態部分合併 draw：把每段的零件在 CPU 端變換後合成一個網格、或改用 instancing 每段一個矩陣：可把每幀數千次 draw 降到每個分岐器幾次，
  但頂點變換的浮點順序與 shader 中 `ProjMat * ModelViewMat * pos` 不同（驅動也可能把 uniform 運算提前），邊緣像素可能差 1，無法保證逐像素相同。
- 分岐器靜止（轉轍未動作、光照未變）時快取腳本輸出跳過腳本：腳本可讀任意狀態、無法證明輸出相同。
- 每個方塊實體區段開頭的完整 shader apply（station_hibiki 每幀約 3000 次 draw 的大宗）：只在中間有其他程式時才做，可省下大量 glUniform／sampler 設定，
  但 `ShaderInstance#apply` 也套用 shader 的 blend 設定，其他模組的方塊實體可能以 raw GL 改狀態，需要更多驗證。

## 實體 hook 效能：collisionParts／輸送帶（2026-11-15，wip/entity-mixin-perf；行為等價）
使用者 profile：Entity 自身時間以 `rtm$collisionParts`（CollisionPartsMixin → CollisionHelper.onCollison，每次玩家移動在 ±10.5 格內 Level#getEntities 全部實體）與 `rtm$conveyor`（ConveyorEntityMixin → BlockScaffold.handleConveyors，每個實體每 tick 讀框內每格方塊）為主。`jp.ngt.rtm.util.EntityPerfIndex`：
- collisionParts：每個 Level 一個 IResourceSelector 實體的 identity 集合（Entity#setLevelCallback：進入／離開實體區段管理器，伺服器與用戶端都同一路徑）。原掃描只對「框相交且快取模型組有 collisionObj」的實體有作用（applyCollison 讀 ResourceState.modelSet 欄位，不查表）；索引中沒有這種實體 → 跳過（原掃描什麼都不改）；有 → 以這些實體共同的最具體類別做 Level#getEntities(EntityTypeTest, …)：同樣的實體區段、同樣的順序，每段只走該類別的實例（ClassInstanceMultiMap 依全部實例的順序），except／NO_SPECTATORS／instanceof 照原本。有作用的實體、順序、產生的 AABB 完全相同。只對 RTM 本身 getResourceState() 是單純 getter 的類別判斷 collisionObj，其他 IResourceSelector 實體一律視為「有作用」。移動量改用 MixinExtras @Local（不再每個實體在 HEAD 寫欄位）。
- 輸送帶：每個 chunk section 一個「哪些格是 BlockScaffold／BlockScaffoldStairs」的 4096 位元表（只為有過此方塊的 section 配置；建 section／讀封包時以調色盤 maybeHas 判斷才逐格掃，LevelChunkSection#setBlockState 每次寫入都精確更新），每個 Level 一個「可能有此方塊的 chunk」集合（載入／卸載事件、LevelChunk#setBlockState；弱參照）。沒有 → 直接 false；有 → 只對位元為 1 的格做原本的 getBlockState／判斷；命中時 BlockEntity 只取一次（原本 getSpeed 與 modifyAcceleration 各取一次同一個），不再 immutable()。偵錯世界（方塊狀態不在 section 中）走原路徑。不在 LevelChunk 路徑寫入的 scaffold 狀態（proto chunk、模組直接寫 section）會永久關閉 level 層級的捷徑（位元表仍精確）。
- 驗證：`./gradlew runClient -PrtmDismounttest -PrtmEntperftest -PrtmPerfcheck`（EntPerfSelfTest：每次呼叫都跑原掃描比對：有作用實體清單（identity、順序）、AABB 清單、輸送帶推力向量、看到的 scaffold 數）；`-PrtmPerftime` 交替原／新路徑計時。-PrtmPerfcheck／-PrtmPerftime 也可加在其他測試上（伺服器停止時印 "[perfcheck]"）。
- 殘留前提：直接改寫 PalettedContainer（不經 LevelChunkSection#setBlockState）的模組會讓位元表過時；原版、RTM、WorldEdit 類工具都經過 setBlockState。

## 黑色電線（BasicWireBlack）白色部分：GL 目前法線（2026-11-16，wip/wire-render）
- 現象：內建黑色電線（`RenderBasicWire.js`）的水平帶（顏色＝`renderer.getColor(礙子)`＝ResourceState 預設 0xFFFFFF）在 port 是全白，1.12 是灰色。
- 1.12 實測（AppleExtended dev client，`RTM_RenderBench` 的 1.12 端加一個電線場景，與 `-PrtmWirerendertest` 同配置；`WirePartsRenderer#renderWire` 前讀
  `GL_CURRENT_NORMAL`）：GL_LIGHTING 開、GL_TEXTURE_2D 由腳本關，NGTTessellator 這次 draw 沒有法線陣列 → 用 GL「目前法線」＝前一個 draw（礙子模型，
  法線陣列）最後一個頂點的法線 (0, -0.99, 0)，兩道 MC 光都背光 → 只剩環境光 0.4：上看、下看都是 (100,100,100)（白 × 0.4 × lightmap 251）。
- 原因：LegacyGL 的 `Mesh` 對沒給法線的頂點固定用 (0, 1, 0)（向上、兩道光都照到 → 1.0 全白），不是 GL 的目前法線。
- 修正（LegacyGL／GL11）：State 加目前法線（GL 預設 0,0,1，push/popAttrib 一起存）；`glNormal3f`（glBegin 外）設定它並可錄進 display list；
  有逐頂點法線的 mesh 畫完（立即、display list 重播、StaticMesh）把最後一個法線設為目前法線；沒有法線的頂點用 mesh 建立時的目前法線
  （display list 內無法線的 mesh 取編譯當下的值，非重播當下：近似）。`glGetFloat(GL_CURRENT_NORMAL)` 回傳這個值。
- 結果：黑色電線上看／下看 (100,100,100)＝1.12 逐像素相同；SimpleCatenary（同樣無法線的 tessellator）一起修正；IronWire（MQO 有法線）不變。
  同一修正也讓看板文字（FontImage，無法線）從 (0,0,76) 變成 (0,0,190)＝1.12 實測值（1.12 端同場景放看板量測）。ornamenttest 其他畫面只有動畫／生物差異。
- 測試：`./gradlew runClient -PrtmWirerendertest [-PrtmWirerenderTag=before]`（只用內建內容）→ `docs/wirerender_<tag>_*.png`
  （side／above／below／angle／angle_below／close／close_above／close_below／close_below_angle）。


## 1.20.1／Architectury（使用者決定 2026-11-21，wip/1201-arch）
目標改為 **Minecraft 1.20.1**，以 Architectury 分成 `common`（與載入器無關）＋各載入器子專案；第 1 階段只做 `fabric`，第 2 階段加 `forge`（Forge 47，兼顧 NeoForge 1.20.1）。
1.20.4 版保留在分支 `mc1.20.4`。版本 0.1.3-beta，成品 `fabric/build/libs/rtm-fabric-1201-<版本>.jar`。

### 第 0 階段：移除（行為其餘不變）
- **MCTE：使用者改變決定（2026-11-21），已還原**（`git revert 607f5e4` 後依 1.20.1／Architectury 移植，見下方「MCTE 還原」）。以下為當時移除的內容：
- ~~MCTE 全部移除~~：`jp.ngt.mcte`、其 assets／data／內建素材、`mcte.mixins.json`、fabric.mod.json 的 provides／入口、`SlotAccessor`、
  atlas／tags／world preset 的 mcte 項目、`-PrtmMctetest`／`-PmcteWorld*`、`tools/gen-mcte-assets.sh`。
  RTM 內的參照：AE 縮圖方塊高亮、PacketNBT 物品白名單、聲音命名空間判斷、fixRTM `useEditor` 權限（1.12 也只在 MCTE 載入時登錄）、
  舊 level.dat 的 MCTE 世界類型（`LegacyWorldGenerators`）、各自我測試的 MCTE 部分。舊世界轉換把 MCTE 的方塊／物品／TE 當成其他模組內容（佔位物件）。
  - 影響：NGTO Builder 的 Liner 工具腳本呼叫 MCTE 的腳本 API（`MCTE` 未定義）→ 每次載入 2 個模型組失敗（`Load errors: 2`，用戶端）。
  - 1.20.4 移植版建立的世界 level.dat 內有 `mcte:mega_city` 維度；1.20.1 本來就不能開 1.20.4 世界，所以不另外處理。
- **外部軌道掛鉤 `jp.ngt.rtm.rail.ext` 移除**（ExternalRailProvider／ExternalRails／ExternalRailCore、`rtm:rail_ext` 入口），所有呼叫點回到沒有 provider 時的 RTM 路徑；
  `getRtmRailFromCoordinates` 併回 `getRailFromCoordinates`。RTMR MTR Compat 不再打包。

### 結構
- `common/`：全部原始碼、Kotlin（fixRTM）、資源、mixin 設定（refmap `rtm-common-refmap.json` 由 Loom 自動寫入）。編譯時只有 Minecraft、fabric-loader（`@Environment`、Mixin）、Architectury API，**沒有 Fabric API**。
- `fabric/`：`jp.ngt.rtm.fabric.RTMFabric`／`RTMFabricClient`（依 1.20.4 fabric.mod.json 的入口順序呼叫 RTMCore、RTMConfig、AppleLib／RTMClient、各 bench、AE ClientProxy）、
  `jp.ngt.rtm.platform.(client.)fabric.*`、fabric.mod.json、Mod Menu、開發用執行設定（`runDir` 仍是根目錄的 `run/`，`-PrtmRunDir` 也相對於根目錄）。
- 版本：Architectury Loom 1.6.422、architectury-plugin 3.4.162、Gradle 8.8／JDK 17、Architectury API 9.2.14、Fabric Loader 0.15.11、
  Fabric API 0.92.3+1.20.1（0.92.4 起需要 Loader 0.16.10）、FLK 1.10.17+kotlin.1.9.22；編譯用 Mod Menu 7.2.2、JEI 15.20.0.106（common-api）、REI 12.1.785、Patchouli-xplat 1.20.1-84.1。
- 玩家需要多裝 Architectury API（package_release.sh 一併放入）。

### Fabric API → Architectury／`jp.ngt.rtm.platform`
原則：Architectury 的事件在 Fabric 上由同一個 Fabric API 事件觸發時才用它；觸發點不同或沒有的，改用 `jp.ngt.rtm.platform` 的 `PlatformEvent`（名稱與 Fabric 相同），
由 `jp.ngt.rtm.platform.fabric.FabricPlatformEvents`／`client.fabric.FabricClientPlatformEvents` 從原本的 Fabric API 事件觸發 → Fabric 上時機完全相同。
- Architectury：tick（Client/ServerTickEvents → ClientTickEvent／TickEvent）、伺服器生命週期（**Fabric SERVER_STARTING ＝ Architectury SERVER_BEFORE_START**；
  Architectury 的 SERVER_STARTING 在 DedicatedServer#initServer 尾端，看門狗已啟動，等模型包會被判定當機）、level load／unload、指令、按鍵、render layer、顏色、
  實體／方塊實體 renderer、model layer、粒子、實體屬性、燃料、創造分頁、reload listener、HUD、左鍵方塊、物品屬性、網路（SimpleNetworkWrapper → NetworkManager，同樣在網路執行緒處理）、
  登錄（`RtmRegistry` → RegistrarManager；Fabric 上立即登錄、順序不變）、`Platform`（取代 FabricLoader）。
- `PlatformEvent`：ServerPlayConnectionEvents.JOIN（Architectury PLAYER_JOIN 較晚）、Server/ClientChunkEvents、Server/ClientEntityEvents、資料包重新載入結束、
  UseBlockCallback（需要擊中座標）、PlayerBlockBreakEvents.BEFORE、WorldRenderEvents＋WorldRenderContext、ClientPlayConnectionEvents、ClientReceiveMessageEvents、ScreenEvents／Screens。
- `@ExpectPlatform`（`RtmPlatform`／`RtmClientPlatform`）：fake player／連線、追蹤中的玩家、實體類型建構（FabricEntityTypeBuilder 的參數）、路徑節點類型、
  built-in 物品 renderer、盔甲 renderer、流體貼圖、core shader、按鍵目前綁定、畫面按鈕、per-screen afterRender、game instance、mod 來源路徑。

### 1.20.4 → 1.20.1 API 差異與處理
- 配方：RecipeHolder（1.20.2）→ Recipe#getId；`LegacyRecipe#getId` ＝ registry name；serializer 回到 `fromJson`（資料包同類型配方以 JsonParseException 拒絕）／
  `fromNetwork(id, buf)`（用戶端收到的配方帶 id）；JEI 15（每個配方一個 extension）、REI 12。
- SavedData.Factory（1.20.2）→ `jp.ngt.ngtlib.world.SavedDataFactory`（computeIfAbsent(load, create, name)）；地圖舊資料 mixin 改用檔名 `map_*`（1.20.1 全部是 SAVED_DATA）。
- NbtIo：Path 版 → File 版，`NbtAccounter.UNLIMITED`。
- 實體：`lerpTo` 多一個 teleport 參數（忽略，同 1.20.4）；AbstractArrow 建構子；`getCloneItemStack(BlockGetter…)`；沒有 `Block#codec`。
- GUI：1.20.1 的 `Screen#render` 不畫背景 → 原本靠它畫背景的三個畫面自己呼叫 `renderBackground(g)`；GuiContainer 不再需要跳過原版變暗（1.20.1 AbstractContainerScreen 直接呼叫 renderBg）；
  `mouseScrolled(x, y, delta)`；清單元件（y0／y1／setLeftPos／render，關掉 1.20.1 的上下泥土帶）；GUI sprites（1.20.2）→ `resource_packs.png`／`inventory.png` 的 UV（1.20.1 原版程式碼）；
  `PauseScreen#showPauseMenu` accessor；`InventoryScreen.renderEntityInInventory`；toast id；除錯畫面 `options.renderDebug`；`clearLevel`。
- 1.12 GUI 貼圖：1.20.1 原版仍有 1.12 配置的 `widgets.png`、`stats_icons.png`，直接使用（1.20.4 版從 sprites 重組）；分頁 `tabs.png` 在 1.20.1 是 26 px 寬，
  從原版圖拉成 1.12 的 28 px 版放在 `rtm:textures/gui/legacy/creative_tabs_1_12.png`（不能蓋掉原版：原版創造模式畫面還在用）。
- 資源包：PackMetadataSection（Component, format）、`Pack.ResourcesSupplier` 只有 `open(id)`。
- Mixin：level.dat 讀取（`readLevelData` ＋ `PrimaryLevelData#parse` 的 Player tag，取代 readLevelDataTagFixed）、聽者位置（setListenerPosition）、
  atlas 來源（SpriteResourceLoader）、開世界流程（WorldOpenFlows#doLoadLevel，取消回到上一個畫面）、鏡子（renderChunkLayer）、車輛區段判斷（isChunkCompiled）。
  其他 mixin 目標以 1.20.1 位元組碼逐一核對過。
- `rtm/mojmap-index.txt.gz` 以 1.20.1 對應表重新產生（59084 個成員）。

### 開發執行（Architectury transformer）
- common 的類別與資源在開發執行時來自 `%TEMP%` 下的一個轉換後 jar：FIXFileLoader／NGTFileLoader 把它當成正式版放在 mods/ 的 jar 掃描（內建模型），但不把 `%TEMP%` 當 mods 資料夾；
  什麼都找不到時用遊戲的 mods 資料夾。
- transformer 留下非 daemon 執行緒池，遊戲結束後 JVM 不會結束 → `DevExitGuard`（只在開發環境）在啟動執行緒與 Server thread 都結束後結束 JVM。
- 測試世界：1.20.1 不能開 1.20.4 的 `rtmtest`；以同樣設定（superflat 預設層、平原、種子 -8694851867024856911、和平）重新產生；伺服器測試的 `run/world` 以相同種子重新產生。

### 測試（2026-11-21，開發執行；對照：同一台機器上 d2c273c 的 1.20.4 regress）
| 測試 | 1.20.1 | 1.20.4 | 差異原因 |
|---|---|---|---|
| autostop（腳本／Groovy 自我測試、載入報告） | 31 PASS，資源 4627，錯誤 0 | 31，4627，0 | — |
| trainserver ×2 | 31／32 | 31／32 | — |
| entityserver ×2 | 52／73 | 52／73 | — |
| commandtest | 209／0 | 212／0 | 移除的 3 個 /mcte 檢查 |
| sectest | 84／1 | 89／0 | 4 個 MCTE 檢查移除；1 FAIL：60 格軌道分段後哪端是 core 取決於 `searchAllMarker` 以 identity hashCode 排序（1.12 原樣），測試只看 a／b 端 |
| railtest／traintest／signaltest／ornament／model／cull／media／entitytest | 全過，截圖與 1.20.4 相同（動畫、生物除外） | 同 | 用戶端 `Load errors: 2`＝NGTO Builder Liner 需要 MCTE |
| guitest | 72／1 | 72／1 | 同一個 K station 檢查；新產生世界第一次跑時區塊尚未生成會連鎖失敗 |
| aescripttest | 32／0 | 32／0 | — |
| mptest lan／server | 27／0、48／4 | 27／0、52／0 | server：用戶端少 1 個模型組（NGTOBuilder_Liner，MCTE） |
| nettest ×2 | 28／1、16／1 | （未在對照中執行） | usage 文字在專用伺服器已被翻成英文：Fabric API 0.92 的伺服器端語言含模組 en_us |
| minitest、tickettest ×2、survivaltest、packmgrtest、recipeviewtest（無 JEI／REI）、guidetest（無 Patchouli）、gapstest、retracktest、worldcontenttest | 全過（packmgr 1 FAIL＝載入錯誤 2，MCTE） | — | — |
| aetest | 23／1 | — | 再上車在 `stopRiding` 後 61 tick，原版 boardingCooldown 60 tick：時間邊緣 |

### MCTE 還原（使用者決定 2026-11-21）
- `jp.ngt.mcte`、資源、`mcte.mixins.json`、`SlotAccessor`、fabric.mod.json（provides `mcte`）、atlas／tags／world preset／語系、測試參數、
  RTM 端參照（AE 縮圖高亮、PacketNBT、fixRTM `useEditor`、舊世界 MCTE 世界類型、轉換器把 MCTE 內容對回 MCTE）全部回來；rail.ext 與 AppleLibs 方塊仍移除。
- `MCTE#onInitialize` 由 `RTMFabric` 在 RTMConfig 之後、AppleLib 之前呼叫（1.20.4 的 main 入口順序）。Fabric API 呼叫同 RTM 改成 Architectury／`jp.ngt.rtm.platform`；
  TOOLS_AND_UTILITIES 分頁加項目改用 `CreativeTabRegistry.modifyBuiltin`（Fabric 上即 ItemGroupEvents.modifyEntriesEvent）。
- 1.20.1 差異：`MiniatureServerLevel` 不再覆寫 `tickRateManager`（1.20.3 才有）；舊 level.dat 的 pictorial／script 世界類型改在
  `LevelStorageSource#getLevelData` 的讀取 lambda（`method_29582`）呼叫 `readWorldGenSettings` 前套用（1.20.4：readLevelDataTagFixed 回傳時）。
  其餘 MCTE mixin 目標已對 1.20.1 位元組碼核對（DedicatedServerProperties$WorldDimensionData#create、DimensionType#getStorageFolder、InventoryMenu$1#mayPlace、
  PlayerList#respawn、WorldDimensions#checkStability／bake、ClientLevelData#getHorizonHeight、WorldCreationUiState）。

### 自我測試串接（2026-11-21，開發用）
- 目的：全部測試只要兩次啟動。`-PrtmAll`（或同時給多個 `-Prtm...test`）時 fabric/build.gradle 設 `-Drtm.chain=<步驟>`，
  `jp.ngt.rtm.devtest.SelfTestChain` 依序執行各驅動；沒有這個屬性時（正式版一律如此）每個註冊點跟原本的 `if (flag) X.register()` 相同。
- 驅動本身不改邏輯：註冊點改成 `SelfTestChain.add(名稱, flag, 類別, X::register)`，輪到時才註冊；用戶端驅動的 `mc.stop()` 改成
  `SelfTestChainClient.quit(mc)`（不在串接中＝`mc.stop()`）。一個驅動結束時，移除它註冊的事件監聽器（Architectury Event／PlatformEvent，
  依監聽器類別名稱判斷），靜態欄位回到第一次執行前的值（存檔／讀檔兩段的測試第二次執行時如同新的 JVM）。
- 用戶端（`runClient -PrtmAll`）：等標題畫面，每步之前離開世界、還原 options.txt／HUD／視角，載入該步的世界（rtmtest；entitytest／aetest 為不含
  entities 的副本，worldcontenttest 為副本；guidetest 從標題畫面自己建世界），最後一步後結束。guitest 的「啟動時的載入視窗」檢查在串接中由
  RTMClient 於用戶端初始化時就開始觀察視窗。
- 專用伺服器（`runServer -PrtmAll`）：每步是同一 JVM 內再呼叫一次 `net.minecraft.server.Main#main`（`fabric/.../devtest/DevServerChain`，由
  DevExitGuard 在伺服器執行緒結束後呼叫）。只在開發＋串接時套用的 mixin（`rtm.devtest.mixins.json`，plugin 檢查）：第二次起不再執行 Fabric 的
  模組初始化（Hooks.startServer）、換掉 Fabric 記住的舊伺服器（Hooks.setGameInstance）、停止時不關閉 Util 共用執行緒池。survivaltest 用新的平坦
  世界（暫時改 server.properties 的 level-type，結束後還原）；mptest 用 `mptest_world`（rtmtest 副本）並啟動一個加入用的開發用戶端子程序（它再開
  自己的分身，同 tools/mptest.sh server）；mptest_lan 啟動 LAN 主機用戶端子程序（同 tools/mptest.sh lan）。子程序用 runClient 的 classpath
  （gradle 寫到 run/mp/client.classpath）。
- `sh tools/regress.sh chain`：兩次啟動，日誌 run/regress/chain_client.log、chain_server.log（以 `[chain] ===== step` 分段）。

### 串接測試結果（2026-11-21，兩次啟動；對照 d2c273c 的 1.20.4 regress）
| 測試 | 1.20.1 | 1.20.4 | 差異 |
|---|---|---|---|
| autostop（腳本自我測試、Load errors） | 31／0，0 | 31／0，0 | — |
| trainserver ×2、entityserver ×2 | 31、32／52、73 | 同 | — |
| commandtest | 212／0 | 212／0 | — |
| sectest | 56／0（done 行） | 57／0 | ARTPE 放車方塊檢查：AppleLibs 方塊已移除（00653d5） |
| nettest ×2 | 60／1、48／1 | 未在對照中 | usage 文字在伺服器被翻成英文（Fabric API 0.92） |
| minitest、tickettest ×2、survivaltest | 全過 | 未在對照中 | minitest 多了 MCTE 縮圖紅石檢查 |
| mptest server／LAN | 52／0、27／0 | 52／0、27／0 | — |
| rail／train／signal（含 placetest、wiretest）／ornament／model／cull 5／media 45／entity 103 | 全過 | 同 | — |
| mctetest | 26／0 | 26／0 | — |
| guitest | 71／2 | 72／1 | K station 同；另 1 個為串接造成（啟動時載入視窗），已修正為初始化時觀察，尚未重跑 |
| aescripttest 32／0、packmgr 59／0、gaps 19／0、retrack 31／0、recipeview 22／0、guide 4／0、worldcontent 34／0 | 全過 | aescript 同 | — |
| aetest | 23／1 | 未在對照中 | 與單獨執行相同（"Rail not found" 一次） |
| clienttest、wirerendertest | 截圖 | 未在對照中 | — |

## Forge 47（使用者決定 2026-11-21，wip/forge47）
- 目標：同一份 common 在 Forge 47.x（Minecraft 1.20.1）執行，行為與 Fabric 版相同；NeoForge 1.20.1 可載入 Forge 47 模組。
  `forge/`：`architectury { forge() }`、`META-INF/mods.toml`（`rtm`＋空的 `mcte` 模組＝Fabric 的 `"provides": ["mcte"]`）、
  `pack.mcmeta`，jar `forge/build/libs/rtm-forge-1201-<版本>.jar`。Forge 47.3.0、Kotlin for Forge 4.11.0（mods.toml 必要相依 `kotlinforforge [4.10,)`）、
  MixinExtras 0.3.5（jar-in-jar；`rtm.forge.mixins.json` 的 plugin 啟動）。
- 初始化順序與執行緒同 Fabric：Fabric 在主執行緒依序執行所有模組的 main 入口、再依序執行 client 入口；FML 在工作執行緒平行建構模組。
  因此 `RTMForge` 的建構子只登記 mod bus（Architectury、FluidType 登錄、設定畫面），RTM 的初始化放在 `FMLConstructModEvent#enqueueWork`：
  所有模組建構完後在主執行緒執行（登錄事件之前），依序 RTMCore、RTMConfig、MCTE、AppleLib，用戶端再 `RTMForgeClient`（RTMClient、bench 工具、AE ClientProxy）。
  （先前放在建構子裡時，用戶端初始化在 FML 的平行工作執行緒上執行，和模型包載入執行緒同時讀同一個 MS932 zip 而壞掉：ZipCoder 的解碼器不是執行緒安全。）
  KaizPatchX 設定畫面＝模組清單的「設定」（`ConfigScreenHandler`，Fabric 是 Mod Menu）。
- 登錄：RTM 在初始化時建立並立刻使用方塊／物品（配方的 ItemStack、`Block#asItem`、腳本讀的 static 欄位），1.12 與 Fabric 都是當場登錄。
  `RtmRegistry` 改為兩邊都當場登錄（Fabric：`Registry#register`，與 Architectury 的 Fabric 登錄相同；Forge：`ForgeRegistry#register`）；
  Forge 版在 RTM 初始化期間解除 vanilla 登錄的凍結、結束後再凍結（`RTMForge#openRegistries`，1.12 Forge 在 preInit 的 GameRegistry 也是如此）。
  方塊物品改經 `RtmRegistry#registerBlockItem`（Forge 自己在登錄時填 `Item.BY_BLOCK`）。
- 平台事件（`jp.ngt.rtm.platform`）：
  | 事件 | Forge 來源 | 時機與 Fabric 的差異 |
  |---|---|---|
  | WorldRenderEvents START／AFTER_SETUP／AFTER_ENTITIES／AFTER_TRANSLUCENT／LAST／END | mixin，Fabric API WorldRendererMixin 的同一位置 | 無（Forge 的 RenderLevelStageEvent 階段位置不同，不用） |
  | ServerEntityEvents LOAD／UNLOAD、ClientEntityEvents LOAD | mixin：`EntityCallbacks#onTrackingStart` 結尾／`onTrackingEnd` 開頭 | 無（Forge 的 EntityJoinLevelEvent 在實體加入前） |
  | DataPackReloadEvents.END | mixin：`reloadResources` 的 future 完成時（含成功與否） | 無（Forge 沒有含成功旗標的事件） |
  | ServerPlayConnectionEvents.JOIN | PlayerLoggedInEvent | 同在 `PlayerList#placeNewPlayer` 結尾；sender 參數為 null（RTM 未使用） |
  | ServerChunkEvents、ClientChunkEvents | ChunkEvent.Load／Unload（LevelChunk） | 同在 ChunkMap 完整區塊升級／卸載、ClientChunkCache 收到／丟棄時 |
  | UseBlockCallback | PlayerInteractEvent.RightClickBlock | 非 PASS＝取消並回傳該結果；用戶端 Forge 一樣會送封包 |
  | PlayerBlockBreakEvents.BEFORE | BlockEvent.BreakEvent | false＝取消破壞 |
  | ClientPlayConnectionEvents JOIN／DISCONNECT | ClientPlayerNetworkEvent.LoggingIn／LoggingOut | DISCONNECT 在 `Minecraft#clearLevel`（Fabric：連線處理器 onDisconnect），略晚 |
  | ClientReceiveMessageEvents.GAME | ClientChatReceivedEvent.System | 同在 `ChatListener#handleSystemMessage`（含 overlay） |
  | 1.12 RenderGameOverlayEvent.Pre(HELMET)（Fabric：`GunHudMixin`） | RenderGuiOverlayEvent.Pre：SPYGLASS 畫、HELMET 取消 | 同位置（VIGNETTE 之後）；ForgeGui 不執行 `Gui#render` |
  | ScreenEvents.AFTER_INIT／afterRender | ScreenEvent.Init.Post／Render.Post | 畫面的 afterRender 在下次 init 前清除（同 Fabric） |
  | 核心 shader | RegisterShadersEvent | 每次資源重新載入（同 CoreShaderRegistrationCallback） |
- `@ExpectPlatform` 服務（`platform/**/forge`）：假玩家＝`FakePlayerFactory`（與 Fabric 同一個 "[Minecraft]" profile）、假連線＝Forge 假玩家自己的處理器、
  實體類型＝Forge EntityType 建構子（追蹤距離 (方塊+15)/16、更新間隔、速度更新、可否召喚，同 FabricEntityTypeBuilder）、追蹤中的玩家＝ChunkMap 的 seenBy、
  路徑節點、物品內建渲染、盔甲渲染＝與 Fabric API 同位置的 mixin（WalkNodeEvaluator、BlockEntityWithoutLevelRenderer、HumanoidArmorLayer）、按鍵＝`KeyMapping#getKey`。
- 流體：Forge 每個流體都要 FluidType。1.12 Material.LAVA 的三種（在 `minecraft:lava` 標籤）用岩漿的屬性與推力，`Entity#isInLava` 也算它們（mixin；Forge 只看 LAVA_TYPE，
  Fabric 看標籤）；furnace_fire／exhaust_gas 不推、不游、不溺、不滅火，與 Fabric 上實體忽略它們相同。貼圖＝`registerFluidSprites` 的 still／flow。
- 方塊被玩家破壞（1.12 Forge `removedByPlayer`）：Fabric 換掉 `removeBlock`；Forge 換掉 Forge 自己的 `onDestroyedByPlayer`（伺服器 willHarvest 同 Fabric 的計算、用戶端 false）。
  兩個 mixin 從 common 移到各載入器（`rtm.fabric.mixins.json`／`rtm.forge.mixins.json`）。
- Nashorn：Forge 自帶 Nashorn 15.3（JS coremod）在較低的模組層，第二個 `org.openjdk.nashorn` 模組會被拒絕，而且那份無法被 mixin 改寫
  （`NashornContextMixin`：追加包腳本的 1.7.10／1.12 類別名）。根本解：`rtm-nashorn` 把 Nashorn 15.4 搬到 `jp.ngt.rtm.libs.nashorn`（含模組描述、
  relocator 看不到的字串常數），兩個載入器都用這份；Forge 上是遊戲層的具名模組（FMLModType GAMELIBRARY），`RtmModuleReads` 讓它讀取 Mixin 與 RTM 模組
  （mixin 放進 Context 的程式用到）。Groovy／sai 同樣以 GAMELIBRARY 放進 jar。
- `@ModifyArgs`（NVD 顏色）改為 `@WrapOperation`：Forge 上 Mixin 產生的 Args 類別在模組類別載入器找不到。結果相同。
- Iris／Oculus：以 API 類別檔判斷（Forge 在 Minecraft 建構子建立主畫面緩衝時模組清單還不存在）。
- 開發執行：Forge 的模組內容 URL 是 `union:`（`FIXFileLoader`／`BuiltinModelPack` 解析）；遊戲資料夾是 `.`，截圖目錄改用正規化的上一層；
  mixin 設定寫在 jar manifest（`MixinConfigs`，開發時 `src/main/resources/META-INF/MANIFEST.MF`），不用 loom 的 `-mixin.config`（啟動時看不到 common 的 jar）；
  Kotlin for Forge 的內嵌 kffmod／kfflang／kfflib 在開發時放到類別路徑。串接的伺服器重啟：Forge 在 `Main#main` 載入模組（`ServerModLoader.load`），
  開發用 mixin 讓第二次起略過（`rtm.forge.devtest.mixins.json`）。DevExitGuard／DevServerChain 移到 common。
- 未涵蓋：Lithium 的 @Pseudo mixin 目標是 Lithium 的類別名（Forge 1.20.1 只有移植版 Radium 等，類別名不同者不套用）；ReplayMod 1.20.1 沒有 Forge 版。

### Forge 47 測試（2026-11-21 最終：`sh tools/regress.sh chain fabric`／`chain forge` 各一次，世界與 run_srv 包皆重置）
| 測試 | Forge | Fabric | 1.20.4 基準 | 說明 |
|---|---|---|---|---|
| autostop、trainserver ×2 | 31、31／32 | 同 | 同 | — |
| entityserver ×2 | 52／71（2 失敗） | 52／71（2 失敗） | 52／73 | 兩邊相同：重新載入後鋼水／焦炭溫度 0。串接每次從 `run/world` 複製新世界，流體區在 y=60 挖開；y=64、52 時通過 → 依世界（推測含水層的水冷卻），非載入器差異，未改 |
| commandtest | 212／0 | 212／0 | 212／0 | 焦炭燃燒時間改讀 `FuelRegistry.get` 後 Forge 通過 |
| sectest | 87／1 | 87／1 | 89／0（當時 57 項；ARTPE 已移除） | 已知的 identity hash 順序 |
| nettest ×2 | 60／1、48／1 | 同 | 未在對照中 | usage 文字被翻成英文（同前） |
| minitest | 62／0 | 62／0 | 未在對照中 | — |
| tickettest ×2 | 全過 | 載入回合 1 失敗 | 未在對照中 | Fabric：重啟後第 20 tick 時列車實體尚未從磁碟載入（實體區段非同步讀取，與用戶端串接同時跑）；先前 Fabric 串接皆通過 |
| survivaltest | 80／3 | 80／3 | 未在對照中 | 兩邊相同（熔爐站位、鐵礦流體），平行負載下不穩定 |
| mptest server／LAN | 52／0、27／0 | 52／0、27／0 | 52／0、27／0 | — |
| rail／train／signal／ornament／model／cull 5／media 45／entity 103／mcte 26／aescript 32／gaps 19／retrack 31／recipeview 22 | 全過 | 全過 | 全過（media 46、entity 104） | — |
| packmgrtest、guidetest | 59／0、4／0 | 59／0、4／0 | — | 遊戲資料夾正規化、說明書配方 `forge:mod_loaded` 後 Forge 通過 |
| worldcontenttest | 34／0 | 33／1 | — | Fabric：spark 粒子數量（不穩定） |
| aetest | 23／1 | 23／1 | — | "Rail not found" 一次（同單獨執行） |
| guitest | 70／3 | 72／1 | 72／1 | 共同 1 項：K station——相機在 11.3 格外，超過站台封包的 10 格範圍檢查（2026-11-14 安全性決定後的測試位置問題，未改）。Forge 另 2 項：相機模式（見下），已修正、未重跑 |

- guitest 鐵軌（先前 Forge 54／33）：Forge 世界載入較慢（1989 vs 812 ms），標記與啟用在同一個伺服器 tick 執行，標記的 `rp` 還是 null。
  啟用步驟改為等到兩個標記都有 `getMarkerRP()`（最多 200 tick）；兩邊都形成鐵軌。
- 相機模式（Forge guitest 2 項）：1.12 RenderGameOverlayEvent.Pre(HELMET) 的位置在 Fabric 是 vanilla `Gui#render` 的 mixin（`GunHudMixin`），
  但 ForgeGui 覆寫 `render`、不執行原本的 `Gui#render`，所以 Forge 上狙擊鏡／夜視／相機覆蓋層都沒畫（`Camera#render` 未執行 → 模式未啟用、DOF shader 未編譯）。
  `GunHudMixin` 移到 `rtm.fabric.mixins.json`；Forge 用 `RenderGuiOverlayEvent.Pre`（`RTMForgeClient`）：SPYGLASS（VIGNETTE 之後，即 Fabric 的注入點）畫 RTM 覆蓋層，
  HELMET 在 RTM 視角模式時取消（＝1.12 取消 HELMET 事件、Fabric 的南瓜檢查 redirect；其他模組的頭盔覆蓋層也略過，與 1.12 相同）。
- MS932 包的 zip 競爭：JDK 17 讓同一檔案的 ZipFile 共用中央目錄與第一個開啟者的 ZipCoder，非 UTF-8 的 CharsetDecoder 不是執行緒安全，而每個 ZipFile 只鎖自己；
  模型包載入執行緒（FIXFileLoader）和 `ClientProxy#versionCheck`（NGTFileLoader）同時讀同一個包時會壞（"FLUSHED"）。`SharedZipFile`：非 UTF-8 的封存每檔一個
  參照計數的 ZipFile（檔案時間或大小改變就另開），名稱解碼都在該物件的鎖內；UTF-8 照舊各自開。讀什麼、何時讀不變，沒有全域鎖。

### 串接加速（2026-11-21）
- 用戶端與伺服器串接同時跑（`sh tools/regress.sh chain [fabric|forge]`）：伺服器在 `run_srv/`（`run/mods` 的複本；junction 不會被掃描），各 `-Xmx6G`，
  LAN 步驟（7 GB 主機＋分身）等用戶端串接結束才開始；兩個 gradle 同時執行時不重建 `rtm-nashorn`（遊戲鎖住 jar）；測試用伺服器關閉 watchdog
  （兩邊搶 CPU 時一次區塊存檔超過 60 秒）。
- 模型包視窗的廣告：開發串接加 `-Drtm.noAds=true`（MPLAdButton 不連網）；dropbox 回應慢時 aescripttest 的包重新載入卡 5 分鐘。
- 量測（Fabric）：之前兩次啟動依序 18 分 26 秒＋13 分 43 秒（約 34 分）；之後用戶端 13 分 37 秒、伺服器 13 分 21 秒＋LAN 3 分 45 秒同時跑（約 19 分）。
  最慢 5 項 之前：aescripttest 5:29、entitytest 2:33、retracktest 1:44、guitest 1:39、packmgrtest 1:30／mptest 4:11、mptest_lan 3:52、survivaltest 1:12；
  之後：entitytest 2:33、retracktest 1:45、guitest 1:40、packmgrtest 1:29、aescripttest 0:32／mptest 4:17、mptest_lan 3:45、survivaltest 1:22。
  最終（2026-11-21，含建置）：Fabric 19 分 10 秒（用戶端 908 s、伺服器 1143 s，LAN 步驟含等待用戶端）、Forge 19 分 26 秒（922 s、1157 s）。
- 未改：驅動內固定的 tick 時間表（改成條件等待會改變檢查時點，保持相同）；重用已載入的世界（每步只省約 1 秒的載入，卻改變驅動的起始狀態）；
  降低描繪／模擬距離（截圖依賴描繪距離；伺服器測試在出生點附近，世界生成不受影響）。

## 模型包記憶體：上傳後釋放幾何、延遲建構、跨包去重（使用者核准 A／B／D 2026-11-22，wip/mem-opt）
目標：降低模型包佔用的用戶端 heap。三項都可個別關閉以便對照；A、D 預設開（行為不變），B 預設關（選項）。

### D：相同幾何只存一份（`tw.com.c_trec.rtmr.ngtlib.renderer.model.GeometryInterner`，`-Drtm.mem.dedupe=false` 關閉）
- `PackedGeometry` 的陣列（模型的頂點／UV 值、每個 group 的面陣列 `Packed`）建好後不再改變；打包後以**內容**（`Arrays.equals` 逐元素比對，不只比 hash）查表，
  已有相同內容的陣列就改用那一份。對象：不同包／不同路徑放了同一個模型檔、各車型複製同一個轉向架檔等（同路徑的檔案原本就經 modelCache 共用）。
- 只共用陣列：每個模型仍有自己的 PolygonModel、GroupObject、FaceList，以及自己的 inflate 物件（`vObj`／`tObj`），所以腳本改某個模型的 Face／Vertex 仍只影響那個模型（同前）。
- 表為弱參照：重新載入後沒有模型使用的陣列照常回收。fixRTM 快取讀出的模型（float 值）與剛解析的模型（MEDIUM 精度值）內容不同，不會被合併（同前）。
- 未做：相同檔案的**解析**本身仍各做一次（只省記憶體；跳過解析需要複製 MqoModel 的所有欄位，風險高而只省 CPU）。
  貼圖去重：pack 貼圖的像素在 NativeImage（off-heap）並在上傳後關閉，heap 上沒有可省的；共用 GL 貼圖還會讓 `TextureManager.release`（停用包）釋放到別的包仍在用的貼圖，未做。

### A：上傳到 GPU 後釋放幾何陣列（`GeometryRelease`，`-Drtm.mem.releaseUploaded=false` 關閉、`-Drtm.mem.releaseDelay=<秒>` 預設 60）
- `Parts` 編譯完某模型的 display list 後，該模型成為候選；背景執行緒「RTM geometry release」把 **releaseDelay 秒內沒有被讀取**的候選模型的陣列
  寫到本程序的暫存檔（`<遊戲目錄>/rtm-cache/geometry-<pid>.bin`，Deflate＋CRC32；寫完立刻讀回逐元素比對，相同才釋放），再從 heap 丟掉。
  一個模型只寫一次（陣列不變）。結束時刪除；當掉留下的檔案下次啟動時刪除。寫入失敗時之後一律留在 heap（行為同關閉）。
- 所有讀取陣列的地方都經 `PackedGeometry#data()`：display list 重新編譯（F3+T／資源重新載入的 `GLHelper.initGLList`、追加包重新載入、同模型的其他材質或其他 Parts、
  別的模型組共用同一模型）、inflate（腳本、collisionParts、ActionParts 外框、軌道 renderer）、裁切範圍——先從暫存檔讀回（同一份值），所以行為與從未釋放相同。
  每次讀取更新 lastUse；每幀都直接從陣列畫（不經 display list）的模型、或 list 一直重編的模型因此不會被釋放。
- **留在 heap 的**：已 inflate 的 group 的 Face／Vertex 物件（腳本、碰撞、外框、軌道 renderer 持有它們）；未打包的模型（未經 fixRTM 快取的 OBJ、NGTO／NGTZ、class 模型）；
  只在外層 display list 編譯時直接畫的模型（軌道 static list 在亮度等改變時重編，`GLHelper.isCompiling()` 路徑不算「上傳」）；面數（`size()` 不需要陣列）；快取的裁切範圍；
  碰撞（`CollisionObj` 在 finishConstruct 時已複製成 ColFace）。
- 讀回在需要的執行緒上同步進行（通常是 render thread 重新編譯 list 時，幾 ms）。暫存檔在程序執行中一直開著（Windows 上無法被刪除）；讀回失敗（檔案被外力破壞）會丟例外，不會畫出錯的幾何。
- 追加包重新載入：舊世代的模型被回收；暫存檔中的舊資料成為無用空間，直到程序結束。

### B：延遲建構（選項，預設關；`config/rtm.cfg` ModelPack／`lazyModelConstruct=false`，測試用 `-Drtm.mem.lazyConstruct=true`；`tw.com.c_trec.rtmr.modelpack.LazyConstruct`）
- 開啟時用戶端載入照常登錄所有 json（名稱、設定、清單、指令、多人模型清單、存檔不變），但 `ModelSetBase` 不在載入時 construct（解析模型、ModelObject／渲染腳本、
  GUI／聲音腳本、碰撞面）；第一次需要時才 construct（`ResourceSet.lazyState`，其他執行緒等它完成）：
  - `ModelPackManager#getResourceSet`（放置的物件、物品、實體、腳本查找；單人世界的伺服器執行緒也是）。此時失敗的模型組與載入時失敗相同：記錄（/rtm packs、latest.log）、
    從清單移除，呼叫者拿到 dummy（同未安裝）。
  - `getModelList` 會 construct 整個清單（呼叫者可能讀任何欄位）；模型選擇畫面與軌道創造模式分頁改用 `getModelListUnconstructed`，按鈕畫出時才 construct 該模型組（失敗者不畫）。
  - 多人用戶端收到伺服器模型清單時送 collisionParts 碰撞面給伺服器（同前）：有 collisionParts 的模型組為此在背景執行緒 construct；沒有 collisionParts 的本來就不送。
  - 延遲建構的模型組之間照樣共用同一模型檔（`lazyModelCache`：依世代＋名稱、弱參照，等同載入時 modelCache 的共用）。
- 不受影響：專用伺服器（constructOnServer）、dummy 模型組、`TextureSet*`。關閉時這段程式完全不執行，載入與現在相同。
- 與立即建構的差異（選項本身的性質）：第一次出現的模型在當下 construct（短暫停頓）；`preloadTextures` 只預載當時已 construct 的模型組的貼圖；壞掉的模型在第一次使用時才被發現。
- 設定畫面 tooltip：`rtm.config.lazyModelConstruct.tooltip`（四語系）。下次載入追加包時生效（重新啟動或重新載入追加包）。

### 量測（`-PrtmBench -PrtmWorld=rtmtest -PrtmBenchArgs="-Xms10G -Xmx10G -Drtm.bench=false -Drtm.loadbench=true -Drtm.loadbench.world=true ..."`，run/mods 58 項，fixRTM 快取已建立）
| 設定 | 建構完成後 heap（GC 後） | 世界 400 tick 後 | 備註 |
|---|---|---|---|
| 全關（`-Drtm.mem.dedupe=false -Drtm.mem.releaseUploaded=false`，= master 行為） | 3297 MB | 3478 MB | 第一次（fixRTM 快取尚未建立）3335／3514 MB |
| 只有 D | 2896 MB（−401） | 3076 MB（−402） | 32,815 個陣列共用，403 MB 不再重複；14,571 個唯一 |
| 只有 A（`releaseDelay=5`） | 3305 MB | 3479 MB | rtmtest 世界中只有 5 個模型以 display list 畫出 → 釋放 5 MB（雜訊內） |
| A＋D（預設，`releaseDelay=5`） | 2898 MB | 3071 MB（−407） | |
| A＋D＋B（`-Drtm.mem.lazyConstruct=true`） | 675 MB | 946 MB（−2532） | 5754 組延後（含同名被覆蓋的組），世界中 construct 5 組；建構完成 23.5 s（全關 51–91 s） |
- A 的效果與畫面上以 display list 畫過的模型量成正比：traintest＋ornamenttest＋modeltest 串接中釋放 21–23 個模型（8 MB 陣列，暫存檔 2 MB），
  F3+T 後讀回 5 次以上。大量列車／設置物的世界、或開過模型選擇畫面（每個按鈕預覽都會編譯 list）後才明顯。
- 雜訊：同設定兩次的 heap 差約 ±10 MB。

### 驗證
- `-Drtm.packcheck=true`（固定建構順序）：3147 模型／41,092 group／834 萬面，renderer 呼叫、裁切範圍、inflate 物件圖，加上**暫存檔格式的讀寫往返**：0 差異。
- 固定建構順序的模型組 dump（4627 組，含全部幾何 hash）全關 vs A＋D：幾何 hash 全部相同；差異只有 (1) 部分轉向架在全關那次是剛解析的 MqoModel、
  另一次是 fixRTM 快取讀出的 CachedModel（快取在前一次才寫入，hash 相同）、(2) ft1 轉向架 ObjModel（未打包、本分支不碰）的既有不定性（見「載入結果的不定性」）。
- 去重只在 `Arrays.equals` 相同時共用，執行中寫入暫存檔的資料一律讀回逐元素比對後才釋放。
- 截圖（`-PrtmTraintest -PrtmOrnamenttest -PrtmReloadtest -PrtmModeltest` 串接；A 以 `releaseDelay=1` 讓模型在測試中被釋放，F3+T 後讀回）：
  這組測試本身每次執行就不相同（全關兩次也有 24 張不同：鐵軌兩端哪個是 core 由 `BlockMarker#searchAllMarker` 以 RailPosition 的 identity hash 排序決定
  ——1.12 原有——進而改變列車位置；植物搖動、旗幟動畫、列車移動中的位置）。場景狀態相同的組合：全關 vs A（traintest_close 差 1 像素、ride 120）、
  全關 vs A＋D＋B（ride 0、close 1）、D vs A＋D（traintest、close 0）、A＋D 兩次（close、ride 0）。ornamenttest 的 *_reload（F3+T 後由暫存檔讀回幾何重編）
  與全關的差異只在搖動的植物上，包的電線桿等模型逐像素相同。
- `runServer -PrtmCommandtest`（regress 的 world 複本）183 PASS / 0 FAIL；`-PrtmPackmgrtest` 預設（A 以 1 秒釋放，重新載入 ×N 間有釋放與讀回）59 / 0，
  加上延遲建構也是 59 / 0；`-PrtmGuitest`（延遲建構＋A）72 / 1（K station，已知，同 master）；`:forge:compileJava` 通過。皆 Load errors 0。
- 延遲建構時 Swing 載入視窗偶爾出現一次 `BasicProgressBarUI` NPE（AWT 執行緒，建構階段太快時不定進度條的競爭；JDK 的 Swing，無影響）。
- 開發用：`-PrtmMemArgs="..."` 把 `-Drtm.mem.*` 傳給任何 runClient（A/B 對照）；LoadBench 進世界的記錄加上去重／釋放／延遲建構的統計。

## 物品扁平化與配方資料包（使用者決定 2026-11-23，wip/flatten）
計畫、決定與實作細節在 `docs/ItemFlattening.md`（第 10–12 節）；玩家與附加模組作者的說明在 `docs/RELEASE_0.1.8-beta.md`。
- 以 Damage 分種類的 13 個物品（家族；非方塊 8、方塊 5）改為每種一個 id，共 89 個種類（`tw.com.c_trec.rtmr.item.flattening.ItemFlattening` 的表；
  2026-11-23 時是 14 個、98 種，鏡子物品 item_mirror 的 9 種已在 2026-11-28 隨鏡子移除）；舊 id＋Damage 在 `ItemStack#of`、
  `ItemUtil.readFromNBT`、舊世界轉換器換成新 id，8 個舊的非方塊 id 保留為隱藏的安全網物品。`ItemUtil.create／getMetadata` 依家族換算，1.12 依 meta 分支的程式不變；
  身分比對改用 `ItemFlattening.isFamily／sameFamily`；腳本的 `getItem()` 回傳家族代表、`getItemDamage()` 回傳舊 meta。
- **配方**：上面「NGTLib 配方系統」「RTMRecipe 移植」寫的程式配方已移除。RTM 的 103 個配方是 `common/src/main/resources/data/rtm/recipes/*.json`
  （`rtm:shaped55`／`rtm:repair` 的 `fromJson`，1.12 → 1.20 材料對照直接寫在 JSON 的 `key`），資料包可依 id 覆寫。`RTMRecipe.init()` 只剩序列化器與工作台配方頁的 1.12 順序；
  `RecipeManager.addRecipe`／`RecipeManagerMixin` 保留給附加模組。工作台配方 `I` = 鋼錠、新增 `ammo_handgun_9mm`、`magazine_rifle` 拿掉沒用的鍵、`rail` 輸出不帶 Damage。
- 測試：`-PrtmFlattentest`（伺服器：表、轉換、配方 JSON；用戶端：物品模型與名稱）。

## 精簡 AppleExtended 與可站立地板重做（使用者決定 2026-11-28）
### 移除
- **AE ATS**（`AtsAeTickHandler`／`AtsAeUtil`／`ArisBridge`、`rtm:ats.chime`、`EntityTrainBase` 的 AE 制動欄位）：需要 ARIS（無 1.20 版），
  不會動作；RTM 原本的 ATS（號誌 1 計數停車）不變。
- **車體搖晃**（`TrainBodySway`，K 決定後已無作用）與設定 `enableBodySway`（舊設定檔讀取時刪除）。
- **`GuiAppleListSelector`**（已被 K 的 `GuiScrollingListBox` 取代）。
- **Groovy 腳本**（`GroovyScriptEngine` 等、`GroovyLegacyNames`、jar 內 Groovy 4.0.27 約 7.7 MB）：`.groovy` 腳本路徑以「不支援」載入失敗，
  模型組照一般載入錯誤略過並列入報告。測試實例 234 包無一使用。
- 鏡子、屏障（建立模式物品欄）見上一節之後的提交。
### 改變
- 方塊變更紀錄 `enableBlockChangeLog` 預設改為 false（已有的設定檔不改）；紀錄器在讀完設定後才啟動（設定畫面打開時也會啟動），關閉時不建立 `AppleLib/`。
- 出軌保護（`TrainTickHandler`）：改為記住各維度已載入的列車（實體載入／卸載事件），不再每 tick 走訪全部實體；處理的列車相同。
- `Rail/disableAutoSplitByDefault`（rtm.cfg，預設 false）：只決定玩家沒選過的軌道物品是否勾「Disable Auto Split」。
  `ResourceStateRail.autoSplitChosen`：只有選過才寫入 `AutoSplit` NBT；伺服器值以 `PacketServerSettings` 在加入時（及設定變更時）送到用戶端。
  舊版存的物品一律有 `AutoSplit`（以前每次都寫），視為已選。
### 可站立地板（`tw.com.c_trec.rtmr.train.standing`，取代 AE 的 `TrainPlatformHandler`／`PlayerCameraTrain`）
- 站在車上的實體以「車廂模型座標」記錄（`Standing`，存在 Entity 上的欄位），位置每 tick 由車廂姿態（`CarPose` = 描繪時的
  平移＋Y(yaw) X(-pitch) Z(roll)）換回世界座標；模型 y = 0 為地板（＝ AE 地板高度 rail + TRAIN_HEIGHT + 升起量）。
- 移動（`Entity#move`，mixin `EntityStandingMixin`）在車廂座標中進行：水平輸入只依車廂 yaw 換算、重力沿車廂上下；只和車廂自己的形狀碰撞
  （`CarShape`：地板＋`collisionParts` 面的方塊（同 `ColFace#toBox`）、尊重 `exclusionParts`）；不碰世界方塊、不窒息、不被推出方塊。
- 對象：玩家、生物、掉落物、經驗球（不含乘客、載具、投射物）。生物在車上時 `Mob#serverAiStep` 後停止尋路與移動輸入（使用者決定）。
- 側面整面可走出；走出／被推出時帶走車廂在該點的速度（使用者決定 2b／3b）；連結的車之間地板延伸 1.2 m，走過即換車。
- 地板長寬：用戶端取模型外形；專用伺服器沒有模型，用 `trainDistance`（連結距離的一半）。
- 執行端：自己的玩家由用戶端模擬並回報（`PacketStandingReport`，變動時才送、至少每秒一次）；伺服器檢查範圍後採用，移動封包比照乘客
  （只取視角、不檢查移動、不判浮空）。其他實體由伺服器模擬。`ServerEntity` 比照乘客不送位置，改送 `PacketStandingSync`
  （每節車只送有變動者，每秒一次完整更新），其他用戶端用自己的車廂位置擺放，高速時不會在車內前後滑動。
- 視角（`StandingCamera`）：看的方向記在車廂座標，滑鼠在車內轉；車廂的 yaw／坡度／超高一起轉動視角，玩家 yaw／pitch 設為實際看的方向，
  剩下繞視線的旋轉作為畫面傾斜。`enableCantCamera` 關閉時只跟 yaw。座位與駕駛席仍用 AE 的 `PlayerCameraCant`。
- 伺服器負擔：每節車每 tick 一次區域實體查詢（找上車的生物／物品），站著的實體每 tick 一次座標換算；不再有 AE 的雙端大範圍搜尋。
- 走出地板（2026-11-30 修正，使用者回報會沉進方塊）：車上不碰世界方塊，走出的那一刻落點可能在方塊裡（比地板高一點的月台、牆）。離開時檢查落點：被方塊佔住但頂面在一步高度內（`maxUpStep`，玩家 0.6）就站上去；否則不離開、退回這一步（當作牆）。從地板下掉出不受影響。1.12 AE 的 `TrainPlatformHandler` 一直帶著世界碰撞移動玩家，所以也不會卡進方塊。standingtest 加月台（半磚高 0.25）與牆兩個情境（41／0）。
- 座椅（`EntityFloor`）沒有碰撞箱＝ 1.12 AE（`getCollisionBoundingBox` 回傳 null）；1.7.10 KaizPatchX 的座椅是實心的、會擋住走路。使用者 2026-11-30 確認保留可穿過座椅（正式行為）。
- 玩家模型隨超高傾斜（使用者決定 2026-11-30，1.12 是直立）：站在車上或坐在座位／駕駛席時，`PlayerCantRenderMixin` 以腳底（坐著為座位點）為中心、沿車廂長度軸套用車廂的 roll（身體與頭一起；不含坡度）；臥鋪（seatType 3）維持自己的姿勢。

## 本體程式整理（使用者核准 2026-11-28）
- **開發用測試／量測工具移出正式 jar**：80 個自我測試、測試驅動、串接與基準工具搬到 `common/src/dev`（與遊戲程式一起編譯，開發執行不變），
  fabric／forge 的 shadowJar 排除它們（`gradle/rtm-devclasses.gradle`；建置後檢查正式 jar 的每個 class 都沒有直接引用它們，否則建置失敗）。
  遊戲程式原本登錄測試的地方改為 `DevHooks.site("名稱")`（時機、監聽器順序不變），由 `devtest.DevSites` 以名稱接上；正式 jar 少 138 個 class。
  留在正式 jar 的開發用小件：`DevHooks`、`RenderProfiler`（`-Drtm.renderprofile`，渲染路徑上的計時點）、`LightTextureBenchMixin`、loader 的 devtest mixin（只在 `-Drtm.chain` 的開發執行套用；沒有開發用程式時不打包，fabric.mod.json／MixinConfigs 也不列出）。
- **刪除已驗證完的新舊對照路徑**（預設路徑不變）：`EntityPerfIndex` 的 `-Drtm.entperf.legacy`／`-Drtm.perfcheck`（`CollisionHelper`、`BlockScaffold` 只留索引路徑；`EntPerfSelfTest`）、
  display list 雙重編譯 `-Drtm.perf.dual`（`GpuMesh.Dual`）、`ListVerifier`（`-Drtm.perf.verifylists`）、`PackCheck`（`-Drtm.packcheck`）、`-Drtm.iris.noFastPath`、
  `-Drtm.sound.noLegacyAttenuation`、`-Drtm.wire.allLoaded=false`。
- **保留的開關**：`-Drtm.perf.<名稱>=false`（`ListMergeSelfTest` 以它比對合併前後的 list，也是 `HighPolyBench` 的切換；arena／merge／compactlists 只影響之後才編譯的 list）、
  `-Drtm.perf.mergebake`（預設關的選項）、`-Drtm.perf.railTicker`、`-Drtm.mem.*`、`-Drtm.texture.async`、`-Drtm.cullmode=1.12`、`-Drtm.perftime`、`-Drtm.renderprofile`：
  都是一個布林值的關閉／量測開關，留作疑難排解。
- **死碼**：`tw.com.c_trec.rtmr`（mixin 以外）沒有未使用的私有成員與註解掉的程式區塊；`jp.ngt.*` 內約 50 行註解掉的程式是原作者的 1.12 原始碼，保留以便對照。
  `jp.ngt.*` 的私有成員不刪（附加模組會以 `NGTUtil.getField` 反射讀取）。
- **文件**：本檔刪除 1.20.4 時期的重複副本（約 600 行）；MTR 相容、Groovy、鏡子等已移除功能的段落縮成一行。
- 測試（Fabric 開發執行）：clienttest＋listmerge（0 失敗）、traintest、ornamenttest、wirerendertest、standingtest 34／0、worldcontenttest 29／0（乾淨世界副本；
  `run/saves/rtmtest` 的 12.12 區域存有以前測試留下的列車，以它複製的副本放車會被擋住，與本次無關）、entityservertest 20／0＋41／0、tmhookstest 46／0、fixrtmtest 23／0、
  survivaltest 51／0 ×2（另一次 49／2、改動前 50／1：掉落物散落位置與熔化數量是隨機的）。

## 行駛中列車的準星點選（2026-11-30，wip：台車／座位在高速時點不到）
- 原因（用戶端）：準星點選（`GameRenderer#pick` → `ProjectileUtil#getEntityHitResult`）用實體碰撞箱＝上一個 tick 結束時的位置；畫面則在兩個 tick 之間內插（partial tick）。
  RTM 在一個 tick 內不同時間擺放車廂的零件：台車在車廂移動前（`EntityTrainBase#onVehicleUpdate` → `BogieController#updateBogies`，之後才
  `EntityVehicleBase#updatePosAndRotationClient`），地板／座位在自己的 tick（車廂移動後）。所以台車碰撞箱落後畫出來的台車 `pt × v`，座位碰撞箱超前
  `(1 − pt) × v`（v＝每 tick 行駛距離：100 km/h 1.39 格、200 km/h 2.78 格），而碰撞箱只有 2.75（台車）／1.0（座位）寬。1.12（AE）與 1.7.10（K）程式順序相同，同樣有此偏差。
- 修正（`tw.com.c_trec.rtmr.client.VehiclePick`，mixin `GameRendererVehiclePickMixin`＋`ProjectileUtilVehiclePickMixin`）：只在準星點選期間，RTM 車輛本體、
  跟著車的台車、零件（座位／地板／貨物）以「這一幀畫的位置」測試（與 `RenderVehicleBase`／`RenderBogie`／`EntityVehiclePart#updatePartPos` 相同算式、帶 partial tick），
  並把畫的位置可能進入搜尋範圍的這些實體加入候選。實體位置、碰撞箱、碰撞、伺服器都不變；靜止時偏移 0（與以前相同）；投射物等其他呼叫不受影響。
- 伺服器端（使用者決定 2026-11-30 放寬）：用戶端畫的列車比伺服器晚約 6 tick（AE 的快照內插 `RENDER_DELAY_TICKS = 6`＋延遲；實測伺服器實體領先 6／7 tick（座位車體／台車）），
  原版伺服器檢查互動（`ServerGamePacketListenerImpl#handleInteract`：眼睛到伺服器碰撞箱 < 6 格；Forge 47：`canReach(entity, 3.0)`＝碰撞箱加點選半徑、實體觸及距離＋3）。
  站在車外的玩家點行駛中的列車，約 60–90 km/h 以上（依碰撞箱大小與站位）會被伺服器默默拒絕（1.12 同樣：`processUseEntity` 玩家到實體中心 < 6，延遲相同；1.7.10 K 約 3 tick）。
  放寬（`tw.com.c_trec.rtmr.train.VehicleInteractReach`，mixin：Fabric `ServerGamePacketListenerInteractMixin` 包 `AABB#distanceToSqr`，Forge 同名 mixin 包 `canReach`）：
  - 對象只限 RTM 車輛本體（`EntityVehicleBase` 與子類）、跟著車的台車（非 detached）、跟著車的零件（非 independent 的座位／地板／貨物）；原版判定不過時才另外檢查。
  - 把目標的碰撞箱沿「它的車在本伺服器上實際走過的路徑」往回移（`EntityVehicleBase#positionTrail`＝`VehicleTrail`，每個伺服器 tick 記一次車的位置，留 24 個），
    往回 `N = min(renderDelayTicks + 2 + min(ceil(延遲 ms / 50), 8), 16)` tick（火車 6＋2＋延遲，最多 16 tick；`EntityCar` 的 renderDelay 是 1），每兩個 tick 之間每 0.5 格取樣；
    任一位置在同一個觸及距離內（原版 6 格／Forge 同 `canReach`）即接受。上限：位移最多 64 格，兩 tick 之間跳超過 16 格（傳送）就停止。
  - 不變：其他實體、所有其他檢查（世界邊界、目標實體、互動本身）、坐在／站在 RTM 車上的玩家（伺服器上隨伺服器的車移動，原本就準；放寬反而會讓車上的人點到前方遠處的座位，所以不套用）、停著的車（位移 0）。
- 測試：`-PrtmPickspeedtest`（`PickSpeedSelfTest`，乾淨世界副本）36／0（Fabric；Forge 只建置）。站在車外 2.9 格、車經過時點畫面上 2.8 格內的車體／台車／座位
  （與 `Minecraft#startUseItem` 相同的封包，伺服器接受與否由 `InteractionEvent.INTERACT_ENTITY` 看，取消互動）：100 km/h 放寬前 3／13（座位 0／10）、放寬後 13／13；
  200 km/h 放寬前 0／13、放寬後 13／13；接近中 24–40 格與通過後 40 格以上的點擊 0／4（放寬前後都拒絕）；站在 200 km/h 的車上點 15.9 格外的座位仍拒絕、身旁的座位接受。

## 分岐器（轉轍器）繪製效能（使用者核准提案 1／3／4，2026-11-30，wip/switch-perf）
### 調查（摘要）
- 分岐器核心每幀比一般軌道核心貴約 40 倍：一般軌道是 1 個快取的 display list；分岐器的可動部分每幀由包腳本畫（內建 `LibRenderRail.js` 的
  `renderRailDynamic2` → `renderPoint` → `renderRailMapDynamic`／`renderer.renderRailMapStatic`，許多包是修改過的複本），每半格一段，每段 2–3 次
  `Parts.render`＝每次一個 glCallList。switch_depot：22 個分岐器每幀約 5300 次 callList／draw、6.3 ms（每個約 0.29 ms）；朋友的筆電約 0.86 ms／個。
- 1.12 AE／1.7.10 K 做的事相同（同一個腳本、同樣每段一次 glCallList、同樣每幀呼叫 renderRailDynamic；K 的 static 路徑與移植版相同），沒有被停用的快取。
  差別在每次 callList 的成本：1.12 是驅動內的 display list，移植版是模擬的 draw（state → RenderSystem、uniform 比較上傳、glDrawArrays），約一半時間；
  另一半是 Nashorn 與 RailMap 計算（BezierCurve#getSlope 的 atan2）。
- 量測工具（dev）：`RenderBench` 的 `rtm.bench.modes` 每個模式另記 `[bench] mode prof`（`BenchProf`：RenderProfiler 的 SUB、各方塊實體類別、腳本、
  draw／callList，以該模式的錄製幀數平均）；每個視點的 settle 階段記 `[bench] settle prof`。

### 提案 3：RailMap 取樣記憶（`tw.com.c_trec.rtmr.rail.RailSampleMemo`，`-Drtm.perf.railsamples=false` 關閉）
- `RailMapBasic`／`RailMapSwitch` 的 `getRailPos／getRailHeight／getRailYaw（＝getRailRotation）／getRailPitch／getRailRoll(split, index)`：
  在用戶端 render thread 上，0 ≤ index ≤ split ≤ 4096 時，把第一次算出的值（同一段程式、同一個 double／float）依 split 存起來，之後直接回傳；
  `getRailPos` 每次仍回傳新的陣列（`LinePosPool.get`，與原本相同，腳本拿到的陣列互不共用）。其他執行緒（伺服器等）與其他 RailMap 子類別照舊計算
  （`RailMapTurntable` 會換線，不使用）。
- 失效：每次使用前比對取樣依賴的全部輸入——`lineHorizontal／lineVertical`（同一物件）、起終點 `posY`、`cantEdge`（起／終）、`cantCenter`、
  `cantRandom`（位元相同）；任一不同就清掉重算。
- 記憶體：每個 RailMap 最多 4 種 split、全部 RailMap 合計最多 262144 個取樣（約 10 MB）；超過時先釋放 200 tick 未用的，仍不夠就不記（照舊計算）；
  每 600 tick 也釋放一次閒置的。
- 結果（同 session A/B，`opt-railsamples` ↔ `opt` 各 10 秒 ×2 輪，renderprofile、noflicker、10G）：見下方總表；畫面 0 像素差異
  （switch_depot、beitun_depot、railtest 分岐器視點，各 3 張：關／開／關）。

### 提案 4：軌道靜態幾何的快取（`tw.com.c_trec.rtmr.render.RailGeometryCache`，`-Drtm.perf.railgeom=false` 關閉）
- `RailPartsRendererBase#createRailGeometry`（K 的取樣：全部 RailMap 的 `createRailPos`＋分段計畫）在要求重繪時每幀算 2–3 次
  （`areRailBrightnessPositionsLoaded`、`shouldRefreshDisplayList`、編譯）；光照尚未就緒（取樣點的區塊未載入／區段未亮）的軌道每幀都要求重繪（K 相同），
  所以一直重算。現在把結果存在軌道核心（`TileEntityLargeRailCore#railGeometryCache`），輸入不變就沿用；幾何與軌道索引無關（副軌道共用）。
- 鍵（每次使用前比對）：核心座標、`railPositions[0]`（物件、block x／z、pos x／z）、minimumSplit、endOffset、RailMap 數；每個 RailMap：物件本身、
  取樣讀到的東西——`lineHorizontal／lineVertical`（同一物件，新增 `RailMapBasic#getLineHorizontal／getLineVertical`）、起終點 RailPosition（物件；posY、
  cantEdge、cantCenter、cantRandom 位元相同）；分段軌道另加分段起點 RailPosition（物件、posY）與來源 RailMap。腳本 RailMap（`RailMapCustom`）、轉車台
  與其他類別不快取；只用於 `createRailPos` 未被覆寫的 renderer（`RailPartsRenderer`、`BasicRailPartsRenderer`）。亮度、顯示清單、腳本呼叫不變。
- 量測：RenderProfiler `SUB[11]`＝實際重算的次數（BenchProf 以每幀次數列出）。beitun_depot 平時就有 **每幀 65 次**重算（光照未就緒的軌道），
  開啟後 0 次，靜態部分（SUB[1]）每幀 1.11–1.12 → 0.79 ms（兩次 session 一致）；switch_depot 平時 0 次（沒有差別）。剛傳送到視點時（settle，
  區塊載入中）的 SUB[1] 主要是編譯本身，差別在雜訊內（switch_depot 1.54 → 1.22 ms、beitun 2.48 → 2.84 ms）。
- 畫面 0 像素差異（switch_depot、beitun_depot、railtest 分岐器視點，關／開／關，兩次 session）。

### 提案 1：重複 draw 的快速路徑（`LegacyGL#fastDraw`，`-Drtm.perf.fastdraw=false` 關閉）
- 分岐器等腳本每個方塊實體重播數百個小 list，相鄰的 draw 之間通常只有 modelview（與其法線矩陣）、lightmap 座標不同。完整路徑每次 draw 都對
  約 20 個 uniform 做 set、再逐一比較上傳值（`RenderPerf.uniforms`）。
- 快速路徑：上一個走完整路徑的 draw 之後記下所有 uniform 的「輸入」（`recordFast`）；下一個 draw 若同一個 shader、仍是目前的 GL 程式、在同一個
  legacy 區段內已套用過、uniform 陣列屬於它、沒有 legacy 投影、沒有 lightmap texgen／點光源，且以下輸入逐值相同——LegacyFlags、光源遮罩、alpha 參考值與
  函式、legacy 貼圖矩陣、RenderSystem 的投影／反視角旋轉／貼圖矩陣、shader 顏色、glint alpha、霧起點／終點／顏色／形狀、遊戲時間、視窗大小——
  就只設定並比較上傳 ModelViewMat、LegacyNormalMat、LegacyLightUV、Light0／1_Direction 這五個（與完整路徑相同的比較：值不同才上傳）；其他 uniform
  在完整路徑也會被設成程式裡已有的值而不上傳。固定管線狀態（blend、深度、cull、colorMask…）、貼圖、sampler 重新綁定照舊每次處理。
  不靠「狀態變更計數」：每次都直接比較輸入值；區段開始／結束、換 shader、Iris draw、`restoreVanillaState` 時丟棄記錄。上傳到 GL 的值與時機與完整路徑相同。
- Iris：run/mods 沒有 Iris／Sodium，未測（Iris draw 走 `drawIris`，快速路徑不適用並丟棄記錄）。

### 結果（同一 session A/B，各模式 10 秒 ×2 輪平均；開發用戶端、10G、1920×1080、視距 12、renderprofile（只 CPU）、noflicker；
`base3`＝`opt-railsamples+railgeom+fastdraw`＝三項全關＝本次之前）
| | switch_depot（24 個分岐器） | beitun_depot（29 個分岐器、約 198 個一般軌道） |
|---|---|---|
| 分岐器核心 ms／幀（base3 → 只關 fastdraw → 全開） | 5.76 → 5.62 → **5.11**（每個 0.240 → 0.213） | 7.09 → 6.67 → **6.12**（每個 0.244 → 0.211） |
| 一般軌道核心 ms／幀 | 0.39 → 0.38 → 0.38 | 1.53 → 1.10 → 1.10（railgeom） |
| draw 路徑 SUB5+6+7 ms（只關 fastdraw → 全開） | 3.17 → 2.71（97% 的 draw 走快速路徑） | 4.62 → 4.12 |
| 靜態 SUB[1] ms／幾何重算次數 | 0.28 → 0.27／0 | 1.45 → 0.80／每幀 65 → 0 |
| RTM CPU ms／fps | 6.35 → 5.69／118.6 → **129.7**（+9%） | 9.92 → 8.50／78.5 → **88.7**（+13%） |
- 提案 3 單獨（另一 session）：switch_depot 分岐器 5.41 → 5.30 ms（−2%）；beitun 雜訊大於差異。
- 每次 draw 的 uniform 處理（SUB6）約 2.0 → 1.08 ms，但快速路徑的輸入比較算在 SUB5（0.38 → 0.88 ms），淨省約 0.45–0.5 ms；
  剩下的是 glUniformMatrix（ModelViewMat／法線）與 glDrawArrays 本身，要再降只能合併 draw（提案 2，另議）。
- 畫面：switch_depot、beitun_depot、railtest 分岐器視點，base3／只關 fastdraw／全開／base3 四張兩兩 **0 像素差異**；各提案自己的 A/B 也都 0。
- 自測（`run_sw` 副本，串接 clienttest＋listmerge、railtest、traintest、ornamenttest、wirerendertest）：全開與三項全關各跑一次，12 PASS／0 FAIL，Load errors 0；
  例外只有既有的（authlib 401、advertisement.json、fix-rtm:test 模型、traintest 故意的錯誤腳本）。這些測試的截圖跨 session 不固定
  （同一程式重跑兩次也差數千像素：雲、實體、時間），所以畫面比對用 bench 的 noflicker 截圖。
- 建置：`:fabric:build :forge:build` 成功（Forge 未執行）。

### 提案 2：依序合併 draw（`LegacyGL.Batch`，`-Drtm.perf.batch=false` 關閉；使用者核准 2026-11-30）
- 走快速路徑（提案 1）的 draw 改為先記下（arena 靜態網格範圍、modelview、法線矩陣、lightmap 座標），在同一個 legacy 區段內累積，之後依記錄順序
  用 `glMultiDrawArraysIndirect`／`glMultiDrawElementsIndirect` 一次畫出（每個 draw 一個 indirect 指令，順序不變）。
- 雙胞胎程式：`legacy_gl.vsh` 只把 `ModelViewMat`、`LegacyNormalMat`、`LegacyLightUV` 三個 uniform 換成從 uniform block（std140，每 draw 128 bytes，
  以 `gl_DrawIDARB` 取）讀出的同名區域變數，其餘原文不變（`#version 150` ＋ `#extension GL_ARB_shader_draw_parameters`）；片段 shader 原文；
  屬性位置照 legacy_gl 程式。其他 uniform 以 `glProgramUniform` 設成 legacy_gl 程式目前持有的值（UP_LAST，有變才上傳）；光源方向在記錄時須等於
  程式持有的值，否則該 draw 不合併。合併的 draw 用記錄時的固定管線狀態（blend、深度、cull、polygon offset、colorMask）、貼圖、頂點陣列畫，畫完照
  draw() 的方式還原。
- 先畫掉累積的 draw（flush）的時機（保守）：下一個 draw 的固定管線狀態／shader／lightmap 不同、或不能合併（慢路徑、Iris、非 arena 網格、串流網格、
  不同 arena chunk、不同貼圖、光源方向不同、累積 4096 個）、legacy 區段開始／結束、換 shader、`restoreVanillaState`、GL_SELECT、display list
  編譯開始／結束／刪除、未追蹤的 glEnable、**任何不是 LegacyGL 自己發出的 GlStateManager 呼叫**（新 mixin `GlStateManagerBatchMixin`，涵蓋 GlStateManager
  的全部 void 方法：狀態、貼圖、buffer、framebuffer、shader、uniform、讀回）、RTM 的原生 GL 呼叫處（`ModelObject` ARB shader、`TrainFrontLightRenderer`、
  `Camera`、compat `GlStateManager.viewport`、RenderProfiler GPU timestamp）、以及**腳本含 GL11 以外的 OpenGL 呼叫**的模型（`ScriptRawGl`：腳本與其
  //include 中有 `GL12+.glXxx`、`GL11C`、`ARB/EXT/NV/AMD/KHR.glXxx`、`Java.type("org.lwjgl...")` 等；這種腳本每次呼叫前先 flush、執行期間不合併；
  讀不到腳本也視為有）。
- 少於 16 個（`-Drtm.perf.batch.min`）的累積 draw 不用 indirect，而是以 legacy_gl 程式逐一畫（與快速路徑相同的 uniform 上傳與 draw）：一次 indirect
  呼叫的固定成本約等於十幾個單一 draw，第一版沒有這個門檻時一般軌道（每核心 1 個 draw）與 station_hibiki（每個方塊實體幾個 draw）反而變慢。
  uniform block／indirect 指令資料寫在各自的環狀 buffer（4 MB／1 MB，滿了才 orphan）。
- 能力條件：Minecraft 要的是 3.2 core context（GL_VERSION 維持 3.2），新功能要以擴充提供：multi draw indirect（OpenGL 4.3，或 `ARB_multi_draw_indirect`
  ＋`ARB_draw_indirect`，且函式指標存在）、`ARB_shader_draw_parameters`、`glProgramUniform`（OpenGL 4.1 或 `ARB_separate_shader_objects`）、
  `glBindBufferRange`；雙胞胎程式編譯／連結失敗也關閉。任一不符即照舊走快速路徑（log：`[LegacyGL] draw batching ...`）。本機 NVIDIA：全部符合。
  macOS（4.1、無 `ARB_shader_draw_parameters`）不會啟用。
- 結果（同 session A/B，`opt-batch` ↔ `opt`，各 10 秒 ×2 輪，條件同上）：
| | switch_depot | beitun_depot | station_hibiki | station_yuzumi_train | railtest 分岐器 |
|---|---|---|---|---|---|
| 分岐器核心 ms／幀 | 5.16 → **3.85**（每個 0.215 → 0.160） | 6.22 → **4.54**（每個 0.214 → 0.157） | — | — | 0.242 → 0.207 |
| 一般軌道核心 ms | 0.35 → 0.33 | 1.03 → 0.98 | — | — | — |
| draw 路徑 SUB5+6+7 ms | 2.79 → 1.60 | 4.20 → 2.70 | 2.88 → 2.78 | 0.62 → 0.65 | — |
| 合併的 draw／flush／indirect 呼叫（每幀） | 5234／76／24 | 6543／182／29 | 2038／552／19 | 354／86／0 | 167／1／1 |
| RTM CPU ms | 5.68 → **4.35** | 8.49 → **6.74** | 7.65 → 7.37 | 2.65 → 2.66 | 2.06 → 1.98 |
| fps | 130.9 → **161.9（+24%）** | 89.0 → **106.6（+20%）** | 92.8 → 96.3 | 218.7 → 220.0 | 326 → 340 |
- 列車（station_yuzumi_train）大多不走快速路徑（每個材質／pass 換狀態），幾乎不合併，維持原狀。
- 畫面：上表五個視點各 3 張（關／開／關）兩兩 **0 像素差異**（第一版與加上門檻後的版本各一次 session）。
- 最終版（uniform block 一律綁定整個宣告大小的範圍，避免部分驅動不接受較小的範圍；另一次 session）：switch_depot 分岐器 4.92 → 3.78 ms、
  fps 135.9 → 164.2、RTM CPU 5.45 → 4.28；beitun_depot 5.97 → 4.61 ms、fps 90.7 → 103.7、RTM CPU 8.26 → 6.90；railtest 分岐器 0.249 → 0.222 ms；
  三個視點 0 像素差異。
- 自測（`run_sw`，串接 clienttest＋listmerge、railtest、traintest、ornamenttest、wirerendertest）：合併開／關各一次 12 PASS／0 FAIL，Load errors 0，
  例外只有既有的。建置：`:fabric:build :forge:build` 成功（Forge 未執行）。
- 風險（剩下的）：(1) 畫面相同依賴「雙胞胎程式與 legacy_gl 對同樣的值算出同樣的結果」，本機 NVIDIA 已以 0 像素確認，AMD／Intel 未驗證；
  (2) 不經 GlStateManager 的原生 GL 呼叫：RTM 本身的已加 flush；pack 腳本以文字比對判斷（GL11 以外的 OpenGL 類別），用反射或字串組類別名等
  間接方式呼叫者偵測不到；其他模組在 RTM 方塊實體繪製當中直接呼叫原生 GL 的情況也看不到。有疑慮時 `-Drtm.perf.batch=false` 回到提案 1 的路徑。

## 跨方塊實體合併 draw（`RenderPerf.crossbatch`，使用者核准「提案 1」2026-11-30，wip/cross-batch）
- 提案 2（`LegacyGL.Batch`）只在一個 legacy 區段（＝一個方塊實體）內合併；一般軌道核心每個 1 個 draw、電桿／礙子每個幾個，數量多但各自
  不到門檻，等於沒合併。現在**方塊實體 pass 內、不透明**的合併 draw 可以留到下一個方塊實體，接上它的 draw 一起畫（記錄順序不變，仍是同一套
  雙胞胎程式／indirect 呼叫）。腳本照舊每幀、同順序、同樣呼叫；只有送 GPU 的方式不同。`-Drtm.perf.crossbatch=false` 回到提案 2。
- 範圍：只有 `TileEntitySpecialRenderer` 的 pass 0 區段（`LegacyGL.begin(pose, true)`，之後一定是 `end()`＋`restoreVanillaState()`），
  且在 level 的方塊實體迴圈內（新 mixin `LevelRendererBlockEntityPassMixin`：實體迴圈結束的 `endLastBatch` 前——Sodium 在其後的
  `checkPoseStack` 畫方塊實體——與 `"blockentities"` 開始，到 `"destroyProgress"`；`renderLevel` 結尾也結束）。實體（列車）、pass 1、GUI、
  物品、其他地方的區段照舊。Iris 光影包使用中（迴圈開始時判斷）不跨區段。
- 區段結束時留下的條件：outermost 區段、累積的 draw 不透明（無 blend、深度測試開、深度寫入開）、沒有在錄 display list、不是 GL_SELECT、沒有
  執行含原生 GL 的腳本（`batchSuppress`）、batch／fastdraw 開。`end()` 的 `releaseVao`、`restoreVanillaState()` 的狀態重設照舊做（標為
  LegacyGL 自己的 GL，不觸發 flush），flush 畫完這些 draw 後再把 `restoreVanillaState` 的狀態（無 VAO、深度測試／寫入、LEQUAL、cull、無 blend／
  offset）放回去——也就是不合併時，之後的 GL 呼叫看到的狀態。若之後又接了新區段的 draw，最後一個 draw 是新區段的，flush 後留下的是它的狀態（與不合併相同）。
- 下一個區段的 draw 怎麼接上：原本每個區段的第一個 draw 一定走完整路徑（`appliedInSection`）。現在快速路徑另有「跨區段」入口：同一個 shader、
  所有 uniform 輸入與上一次完整 draw 記下的逐值相同（與提案 1 同一個比較：LegacyFlags、光源遮罩、alpha、貼圖矩陣、投影、反視角旋轉、shader 顏色、
  glint、霧、遊戲時間、視窗大小；光源方向須等於程式持有的值）、不透明、outermost 方塊實體區段、vanilla 記錄的上一個程式（`lastProgramId`）仍是
  legacy_gl（之後任何別的程式都經 GlStateManager → 先 flush），就只記錄進 batch，不畫。記下的輸入因此不再在區段開始／結束時丟棄（只在 crossbatch
  開時；一般快速路徑仍要求 `appliedInSection`）。這種 draw 在 flush 逐一畫時先 `glUseProgram(legacy_gl)`（它沒在這區段套用過程式）。
- 先畫掉（flush）的時機：提案 2 的全部（下一個 draw 的狀態／shader／lightmap 不同、不能合併的 draw、換 shader、`restoreVanillaState`（區段中途）、
  GL_SELECT、display list 編譯／刪除、**任何非 LegacyGL 的 GlStateManager 呼叫**（`GlStateManagerBatchMixin`：vanilla 的方塊實體／緩衝 draw、
  `endBatch`、貼圖上傳…）、RTM 的原生 GL 呼叫處、含原生 GL 的腳本），加上：非方塊實體區段的開始、巢狀區段、不能留下時的區段結束、方塊實體迴圈的
  開始／結束、`renderLevel` 結尾、arena 網格釋放（`LegacyMeshArena.Range#close`）。順序永遠是記錄的順序，所以不透明與否都不會改變畫面；只合併
  不透明是保守的範圍限制。
- 能力條件：與提案 2 相同（multi draw indirect、`ARB_shader_draw_parameters`、`glProgramUniform`）；不符時提案 2 也關閉，什麼都不改。
  （2026-11-30 起：沒有 multi draw indirect 時改用 instanced 備援，跨方塊實體合併同樣有效，見「macOS：instanced 合併備援」。）
- 量測：`BenchProf` 多了 crossDraws（跨區段入口記錄的 draw）、carriedFlushes、flushBy（flush 原因：0 狀態、1 貼圖／chunk／滿、2 GlStateManager、
  3 區段開始、4 區段結束、5 vanilla 還原、6 迴圈開始／結束、7 不合併的 draw、8 其他）、crossMiss（跨區段 draw 因哪個輸入不同而走完整路徑）、
  各類別的最遠距離；`census`：視距內已載入的 RTM 方塊實體數（依距離）；`rtm.bench.metrics`：在 bench 內錄 vanilla 的 F3+L profiler（10 秒）。
  RenderProfiler 把區段外的 flush 時間也算進 RTM CPU（`SUB[12]`）。

### 依狀態分組（`RenderPerf.crossgroup`，**預設關閉**，`-Drtm.perf.crossgroup=true`）
- 順序不變時，相鄰方塊實體貼圖不同（電桿、礙子、軌道交錯）batch 就斷（flushBy[1]）。分組：不透明的 draw 依「固定管線狀態＋shader＋arena chunk＋
  貼圖」各放一組，最多 16 組，flush 時逐組畫（最新 draw 的那組最後）。會改變不同組之間的先後，**深度完全相同**處的像素會不同：
  switch_depot 1 px、beitun_depot 4 px（散點，色差 ≤ 63）、beitun_rd32 22 px（≤ 93）；station_hibiki、yuzumi_train、railtest 0 px。
  所以預設關閉，只供比較。

### 結果（同一 session A/B，各模式 10 秒、輪流；開發用戶端、10G、1920×1080、renderprofile（只 CPU）、noflicker；`off`＝`opt-crossbatch`）
視距 12（c2tc，2 輪平均；beitun 第 2 輪 on 被干擾〔分岐器核心也慢了 23%〕，表中另列第 1 輪）：
| | switch_depot | beitun_depot | station_hibiki | station_yuzumi_train | railtest 分岐器 |
|---|---|---|---|---|---|
| fps off → on | 154.7 → **161.0（+4%）** | 101.9 → 91.4（第 1 輪 102.1 → 102.5） | 111.0 → **132.5（+19%）** | 307.2 → 290.2（−6%） | 雜訊內（只有 1 個分岐器） |
| RTM CPU ms | 4.70 → 4.58 | 7.14 → 7.99（第 1 輪 7.18 → 7.10） | 6.06 → **5.01** | 1.84 → 1.98 | — |
| 電桿／礙子 ms | — | 0.70 → 0.37／0.03 | 2.01 → **1.15**／0.74 → 0.67 | 0.14 → 0.08／0.06 | — |
| 一般軌道核心 ms | 0.33 → 0.41 | 1.01 → 1.68 | 0.22 → 0.22 | 0.12 → 0.14 | — |
| 分岐器核心 ms | 4.20 → 3.88 | 4.93 → 5.31 | 0.31 → 0.23 | — | 0.25 → 0.18（雜訊） |
| draw 路徑 SUB5+6+7 ms | 1.77 → 2.19 | 2.90 → 4.26 | 2.99 → 3.55 | 0.62 → 0.99 | — |
| 合併 draw／flush／indirect 呼叫（每幀） | 5234／76／24 → 5282／106／24 | 6543／182／29 → 6926／351／33 | 2038／847／19 → 2741／767／32 | 354／182／0 → 439／223／0 | 167／1／1（不變） |
- SUB5 在 on 時包含跨區段入口的比較與 tryAppend 內觸發的 flush（與 SUB7 重複計算），所以 SUB 合計變大不代表變慢；看 RTM CPU 與 fps。
- 一般軌道核心變貴、電桿變便宜：前一個方塊實體留下的 draw 常在下一個（貼圖不同的）方塊實體的第一個 draw 時畫掉，時間算到後者。順序不變的前提下，
  相鄰方塊實體貼圖不同時 batch 很小（beitun：flushBy[1] 每幀 243），幾乎沒有收益，小視點（yuzumi_train，300 fps）甚至多約 0.1–0.15 ms。
- 畫面：五個視點（c1tc、c2tc、c3rt 三次 session，各 off／on／off）兩兩 **0 像素差異**。

### 使用者指定視點：北屯機廠 RD 32（`beitun_rd32`：5960 123 −2318、yaw 219、pitch 20，視距 32；`run_cx/vp_rd32.txt`，世界另做 prepare）
- 使用者實機（正式版 0.2.3-beta＋Sodium 0.5.13＋Sodium Extra，背景有開發用戶端在跑）：67 fps（min 59、avg 64）。目標本機 75–100 fps、朋友筆電 ≥ 60。
- 視距內的 RTM 方塊實體（census，已載入區塊）：一般軌道核心 347（0–128 m：73、–256：183、–384：60、–512：26、>512：5）、分岐器核心 47、
  轉轍點 53、電桿 630（全部 128–384 m）、礙子 32、其他 ~70。全部都在各自的最大繪製距離內（軌道 = 視距×32 格，其他 = 視距×16 格），
  所以 **RD 32 會把 RTM 方塊實體畫到 512 格**；實際每幀畫的是視錐內的：一般軌道 261、分岐器 32、轉轍點 38、電桿 631、礙子 32，
  最遠 441 m（一般軌道）、376 m（分岐器）、354 m（電桿）。
- Sodium 0.5.13（開發用戶端以 `-Dfabric.addMods` 載入，與使用者相同版本；r32s2，3 輪，第 3 輪全部模式都被干擾，表中用第 1–2 輪）：
| | off | on | 分組（crossgroup） |
|---|---|---|---|
| fps（第 1–2 輪） | 108.4／112.0 → **110.2** | 114.3／126.2 → **120.2（+9%）** | 122.5／124.9 → 123.7 |
| 幀時間中位數 ms | 9.03／8.75 | 8.30／7.74 | 7.80／7.61 |
| RTM CPU ms | 7.05／6.92 | 6.53／6.07 | 6.07／5.99 |
| 分岐器核心（32 個） | 3.70／3.62 | 3.58／3.39 | 3.57／3.56 |
| 一般軌道核心（261） | 1.17／1.15 | 1.61／1.46 | 1.22／1.18 |
| 電桿（631） | 1.75／1.73 | 0.84／0.78 | 0.87／0.85 |
| 分岐器腳本 SUB[2] ms | 3.40／3.35 | 3.56／3.37 | 3.48／3.47 |
| 腳本合計 ms（1174 次） | 5.04／4.97 | 4.43／4.17 | 4.30／4.28 |
| draw／合併／flush／indirect | 8992／7961／982／31 | 8992／8818／1190／37 | 8991／8817／298／42 |
- vanilla F3+L profiler（同一 session，profiler 本身拖慢約 10%，off／on 交替 2 次）：off 98.2／100.4 fps、on 117.4／118.3 fps；
  `blockentities` 8.09／8.09 → **6.80／6.76 ms**，其他全部 < 0.5 ms（entities 0.3、terrain 0.19（Sodium）、particles 0.19、translucent 0.08、
  tick 0.3）。也就是 Sodium 下這個視點的 CPU 幀時間約 85% 是 RTM 方塊實體。
- 不用 Sodium（vanilla 地形，r32a，off／on 各 2 輪）：44.0／57.1 → 60.0／61.3 fps；vanilla profiler：`blockentities` 11.5 → 11.2 ms、
  `terrain` 3.6–4.2 ms、translucent 1.1、string（tripwire）0.7–0.8 ms。
- 剩下的大項（Sodium、on）：分岐器核心 3.4–3.6 ms（32 個，幾乎全是 `renderRailDynamic` 腳本與 RailMap 計算，每個 0.11 ms）、一般軌道核心 1.5 ms
  （261 個，含前一個方塊實體留下的 flush）、電桿 0.8 ms（631 個）、draw 路徑本身約 1.5–2 ms。跨方塊實體合併後，再減只能從腳本（分岐器）下手，
  或讓遠處的方塊實體不畫／少畫（會改變畫面，需使用者決定）。
- 朋友的筆電（每個 draw 約慢 2 倍）：本機 on ≈ 8.3 ms／幀，其中 RTM 6–6.5 ms；換算約 14–15 ms ≈ 65–70 fps（粗估，未實測）。
- 自測（`run_cx`，串接 clienttest＋listmerge、railtest、traintest、ornamenttest、wirerendertest）：crossbatch 開／關各一次 12 PASS／0 FAIL，
  Load errors 0，例外只有既有的（authlib 401、fix-rtm:test 模型、traintest 故意的錯誤腳本）。建置：`:fabric:build :forge:build` 成功（Forge 未執行）。
- 風險：(1) 與提案 2 相同（雙胞胎程式的結果相同只在本機 NVIDIA 確認；不經 GlStateManager 的原生 GL 看不到）；跨方塊實體後「看不到的原生 GL」
  範圍變大：方塊實體迴圈內其他模組的 BER 若直接呼叫原生 GL（不經 RenderSystem／GlStateManager），會排在留下的 draw 之前。有疑慮時
  `-Drtm.perf.crossbatch=false`。(2) Sodium 以外的 BE 迴圈替換（Embeddium／其他）若在 `endLastBatch` 與 `"destroyProgress"` 以外的地方畫
  方塊實體，只是不跨區段（照提案 2），不會錯。(3) Forge 端的 `endLastBatch`／`"destroyProgress"` 注入點是 `require = 0`，找不到時由
  `"blockentities"` 與 `renderLevel` 結尾代替。

## macOS：instanced 合併備援（`RenderPerf.instanced`，rtm.cfg `Render/instancedBatchFallback`，2026-11-30，worktree-agent-a3e9ee3ed9c4ff5b8）
### 背景
- macOS（Apple M5，OpenGL 4.1 on Metal）沒有 multi draw indirect 也沒有 `ARB_shader_draw_parameters`，提案 2（`LegacyGL.Batch`）與跨方塊實體合併
  都不會啟用，所有 draw 走快速路徑逐一畫。使用者在 Mac 上量到基準場景每幀約 9000 個 draw、每個約 1.5 µs CPU，RTM 的 draw 路徑約佔 RTM CPU
  23 ms 中的 16 ms；29.3 fps（遠處軌道節流關）／36.6 fps（開）。Mac 有 `glProgramUniform`（4.1）、`glBindBufferRange`、UBO 與
  `glDrawArraysInstanced`／`glDrawElementsInstancedBaseVertex`（3.1／3.2 core）。
### 做法（`LegacyGL.Batch`，只在 multi draw indirect 路徑不能用時）
- 路徑選擇（`Batch.twin()`）：multi draw indirect 條件成立且其雙胞胎程式建得起來 → 照舊用它（**畫面與行為完全不變**）；否則若有
  `glProgramUniform`＋`glBindBufferRange`＋instanced draw 且 `RenderPerf.instanced` 開 → instanced 備援；都不行 → 快速路徑逐一畫（與以前相同）。
  開發用 `-Drtm.perf.forceInstanced=true`（或 bench 模式後綴 `@forceInstanced`）在有 multi draw indirect 的 GPU 上強制走備援，只供比較。
- 記錄、flush 時機、狀態／貼圖／頂點陣列、跨方塊實體合併全部與提案 2 共用；只有 flush 的畫法不同（`drawInstanced`）：
  每個 draw 的記錄（std140 128 bytes：modelview、法線矩陣三欄、lightmap 座標）照舊寫進同一個環狀 uniform buffer，但以
  `perCall`（= `GL_MAX_UNIFORM_BLOCK_SIZE`／128，最多 512）筆為一窗，每窗從 `GL_UNIFORM_BUFFER_OFFSET_ALIGNMENT` 對齊的位置開始，
  以 `glBindBufferRange` 綁定整個宣告大小。
- 第二個雙胞胎程式：與提案 2 相同的 `legacy_gl.vsh` 改寫，只是不加擴充（`#version 150` core 原樣），記錄索引改為
  `LegacyBase + gl_InstanceID`（`uniform int LegacyBase`＝這次呼叫第一筆在窗內的位置）。
- 依記錄順序畫：**連續同一個網格範圍**（模式、元素／陣列、起點、數量都相同，只有每個 draw 的記錄不同）合成一次
  `glDrawArraysInstanced`／`glDrawElementsInstancedBaseVertex`（instance 依序畫，等同依序的多次 draw）；其他每個 draw 一次呼叫，
  只在 `LegacyBase` 改變時 `glUniform1i`，不再每個 draw 上傳 modelview／法線矩陣／lightmap 座標。其他 uniform 照提案 2 以
  `glProgramUniform` 同步成 legacy_gl 程式持有的值。少於 4 個（`-Drtm.perf.batch.instmin`）的累積 draw 照快速路徑逐一畫。
- 失敗處理：雙胞胎程式編譯／連結失敗、找不到 `LegacyDraws`／`LegacyBase`、`GL_MAX_UNIFORM_BLOCK_SIZE` 小於 16 筆（2 KB）→ 記錄一次 log，
  該路徑之後不再使用（`Twin.broken`），draw 走快速路徑。multi draw indirect 的雙胞胎程式失敗時（以前整個合併關閉）現在會改試 instanced 備援。
- 診斷：`LegacyGL.batchStatus()`（bench 的 `batch=[...]`、RenderProfiler 每 2000 幀的記錄）寫出目前路徑與原因及 GL 能力
  （`[mdi …, sso …, sdp …, ubo range …, instanced …]`），並附上視窗大小（screen coordinates）、framebuffer 大小（pixels）、content scale、
  GUI 倍率；客戶端啟動時（`ClientLifecycleEvent.CLIENT_STARTED`）記錄一次 `[LegacyGL] display: …`（含 GL_VERSION／RENDERER）與
  `[LegacyGL] draw batching …`。統計：`LegacyMeshArena.rangeCalls`（實際的 GL draw 呼叫數）、`LegacyGL.INST_MULTI`（畫多個 instance 的呼叫）、
  `INST_BASE_SETS`（`LegacyBase` 上傳次數），BenchProf 印出 `glCalls`／`instMulti`／`instBaseSets`。
### 驗證（本機 RTX 3070 Ti，dev 用戶端，tc_1201_prepared 7 個視點，1920×1080，視距 12，renderprofile（只 CPU）、noflicker；同 session
`opt`（multi draw indirect）／`opt@forceInstanced`（備援）／`opt-batch`（不合併＝目前 Mac 的路徑）各 6 秒，截圖 opt／備援／不合併／opt）
- 畫面：6 個視點三種模式兩兩 **0 像素差異**（station_hibiki、switch_depot、tra_catenary_signal、station_yuzumi、station_yuzumi_train（列車）、
  beitun_depot）。mrt_viaduct_station 有 1–23 px 差（色差 ≤ 2），全部在畫面中央的原版農田作物上（不是 RTM 的東西），兩張 `opt` 之間也有
  （1 px），與以前記錄的這個視點的雜訊相同。
- 呼叫數與 CPU（每幀；備援 vs 不合併）：
| | 範圍 draw | GL draw 呼叫：不合併 → 備援（MDI） | 多 instance 呼叫 | RTM CPU ms：不合併 → 備援（MDI） | fps：不合併 → 備援 |
|---|---|---|---|---|---|
| beitun_depot | 6045 | 6045 → **5586**（548） | 78 | 8.74 → **6.85**（4.46） | 73.3 → 90.5 |
| switch_depot | 5371 | 5371 → 5119（233） | 65 | 3.86 → 3.69（2.91） | 179.4 → 186.3 |
| station_hibiki | 2961 | 2961 → **1973**（776） | 132 | 7.51 → **6.05**（5.71） | 93.7 → 112.1 |
| mrt_viaduct_station | 984 | 984 → 801（262） | 38 | 2.92 → 2.22（2.01） | 206.3 → 248.8 |
| station_yuzumi_train | 576 | 576 → 476（293） | 34 | 2.53 → 2.02（1.70） | 214.6 → 274.5 |
| station_yuzumi | 491 | 491 → 392（209） | 34 | 1.38 → 1.30（1.33） | 雜訊內 |
| tra_catenary_signal | 197 | 197 → 160（197） | 7 | 1.15 → 1.16（1.11） | 雜訊內 |
- 解讀：連續同一網格的 draw 不多（分岐器腳本每個核心畫不同部件），呼叫數只少 5–33%；省下的主要是每個 draw 的 uniform 設定與上傳
  （3 個 uniform 的 Java 比較／上傳 → 1 個 `glUniform1i`）。本機每個 draw 約省 0.3 µs；Mac 每個 draw 的成本約 1.5 µs，實際效果要在 Mac 上量。
  有 multi draw indirect 的本機仍以 MDI 最快，所以備援只在 MDI 不能用時啟用。
- 可能的下一步（未做，會增加 GPU 工作，需另外決定）：`glMultiDrawArrays`／`glMultiDrawElementsBaseVertex`（GL 1.4／3.2 core，Mac 有）一次畫多個
  不同網格，著色器以 `gl_VertexID`（含 first／basevertex）在 uniform 表中二分搜尋自己屬於哪一筆記錄，可以把不同網格也合成一次呼叫。
- guitest（rtmtest 副本）：設定畫面 Render 列含 `instancedBatchFallback`（B、預設 true、四語提示、立即生效）PASS；唯一的 FAIL 是既有的 K station GUI NBT。
- 建置 `:fabric:build :forge:build` 成功，正式 jar 不含開發類別。Mac 上的 GLSL 編譯（`#version 150` core，UBO 陣列以 uniform＋`gl_InstanceID`
  索引）未能在本機驗證；若 Mac 編譯失敗，log 會有 `[LegacyGL] draw batching: instanced fallback twin program failed …`，並照舊逐一畫。

### Mac 實測與預設值（2026-11-30）
- Mac（Apple M5，GL 4.1 Metal - 90.5，北屯視距 32，道岔節流開，視窗 1920x921、framebuffer 3840x1842，Sodium 0.5.13，3 輪 × 15 s）：
  備援開 25.38 fps、關 29.84 fps，**開反而慢約 15%**；分析器下 RTM CPU 31.4 ms 對 26.3 ms。GL 呼叫只從 9835 降到 8777（-11%），
  `instBaseSets` 7291：幾乎每個 draw 仍要設一次 `LegacyBase` uniform，再加上 uniform buffer 視窗綁定與分組，在 Metal 上比省下的呼叫還貴。
  雙胞胎程式在 Mac 上編譯、連結都成功，畫面無異常。
- 因此 `instancedBatchFallback` 預設改為 **false**（實驗性選項，提示文字註明 M5 上較慢），`RenderPerf.instanced` 只在 `-Drtm.perf.instanced=true`
  或 rtm.cfg 打開時啟用；bench 的 `opt`（＝預設值）不再包含它，要量時用 `opt@instanced`。
- 要真正減少 Mac 的呼叫次數，下一步是不同網格也合成一次呼叫（`glMultiDrawArrays`／`glMultiDrawElementsBaseVertex`，以 `gl_VertexID`
  查每筆紀錄），尚未實作，待使用者決定。（2026-12-01 已實作，見下一節。）

## macOS：multi draw 合併備援與網格存放區（`RenderPerf.multidraw`，2026-12-01，使用者要求）
### multi draw 備援（`LegacyGL.Batch#drawMulti`）
- instanced 備援打開時（`RenderPerf.instanced`）改走這條路：一次 flush 的 draw 依記錄順序分成數次呼叫，
  - 同一網格範圍連續重複：一次 instanced 呼叫（同以前）；
  - 其他：同種類（陣列／四邊形索引）、頂點範圍互不重疊的連續 draw 合成一次 `glMultiDrawArrays`／`glMultiDrawElementsBaseVertex`
    （GL 1.4／3.2 core，Mac 有）。multi draw 的各個 draw 依序畫，等同逐一畫。
- 每次呼叫有自己的 uniform buffer 視窗（`glBindBufferRange`），視窗內的紀錄依起始頂點排序，`light.z` 是該 draw 頂點範圍的結尾、
  `light.w` 是視窗內的紀錄數；第三個雙胞胎程式在頂點著色器開頭以二分搜尋找出「範圍結尾大於 `gl_VertexID` 的第一筆」，再加
  `gl_InstanceID`。不再有每個 draw 的 uniform 上傳（舊 instanced 備援在 Mac 上就是輸在每個 draw 一次 `LegacyBase`）。
- 同一網格在同一次呼叫中再出現（下一個方塊實體的同一部件）時，用它在同一塊存放區裡的頂點副本（`LegacyMeshArena.aliasFirst`，
  GPU 端 `glCopyBufferSubData`，第一次需要時建立），所以每個 draw 都有自己的頂點範圍；頂點資料相同，畫面相同。只複製 16384 個頂點
  以下的網格，全部副本合計最多 200 萬個頂點（約 72 MB）；網格（或其 view 的父網格）釋放時副本一起釋放。基準世界整輪跑完共 470 份、
  93312 個頂點（約 3.4 MB）。
- `gl_VertexID` 必須包含 first／base vertex（GL 規格如此）：建立程式前以 transform feedback 畫 4 個點實際檢查一次
  （`vertexIdCheck`）；不符或程式建不起來 → log 一次、改用舊的 instanced 備援。
- `-Drtm.perf.multidraw=false`（bench `opt-multidraw@instanced`）回到舊的 instanced 備援。啟用條件仍是 `instancedBatchFallback`
  （rtm.cfg，預設關）；Mac 實測後再決定預設值。

### 網格存放區只用一塊（`LegacyMeshArena.Chunk#grow`，影響所有平台）
- 以前一塊（32 MiB）滿了就開新的一塊，各塊有自己的 VAO。量到：在同一個 session 先看過其他視點後，機廠道岔與北屯的 draw 幾乎每個
  都在兩塊之間交替（同一個腳本的部件是不同時間編譯的），`flushBy[1]`（不同塊）每幀 5085／6266 次，等於完全沒合併——連 Windows 的
  multi draw indirect 也是（switch_depot GL 呼叫 5719／5738 個 draw）。只跑那兩個視點時不會發生，所以以前的量測沒看到。
- 現在滿了就把那塊放大（新 buffer，GPU 端複製舊內容，VAO 指向新 buffer；範圍的起點不變），每次至少多 32 MiB 或四分之一，
  最大 512 MiB，超過才開新的一塊。基準世界跑完全部 7 個視點：3 塊（約 1.4 GB 的頂點資料，模型本身就這麼多）。
- 靜態塊保留 1/16（最多 100 萬個頂點）不給新網格用，留給上面的副本（滿到上限的塊也能建副本）。

### 結果（本機 RTX 3070 Ti，dev 用戶端，tc_1201_prepared 7 個視點依序，1920×1080，視距與模擬距離 32，renderprofile（只 CPU）、noflicker；
同一 session 各模式 8 秒 × 2 輪；`MD` = `opt@forceInstanced@instanced`，即 Mac 會走的路徑，在本機強制使用）
| | GL 呼叫：不合併／MD／MDI | RTM CPU ms：不合併／MD／MDI | fps：不合併／MD／MDI |
|---|---|---|---|
| beitun_depot | 7607／**774**／784 | 6.84／4.98／4.88 | 79.9／97.0／97.9 |
| switch_depot | 5739／**368**／287 | 4.55／3.69／3.59 | 109.1／124.3／124.7 |
| station_hibiki | 2960／**642**／777 | 7.28／6.04／5.93 | 78.0／87.3／88.2 |
| mrt_viaduct_station | 1142／**330**／420 | 3.62／2.63／2.57 | 119.8／140.3／141.6 |
| tra_catenary_signal | 1118／574／702 | 4.28／4.20／4.07 | 103.9／105.5／107.6 |
| station_yuzumi_train | 808／393／526 | 3.59／3.43／3.33 | 105.7／107.8／110.2 |
- 舊 instanced 備援（同條件、存放區修正前）：beitun 7024、switch_depot 5465 個 GL 呼叫，幾乎沒少。
- 存放區修正對 MDI 本身：switch_depot GL 呼叫 5719 → 287、beitun 7405 → 784。
- 畫面：7 個視點，MD／MDI／不合併三者兩兩 **0 像素差異**（修正前後各一次 session）。
- Mac 上的實際效果待實測（每個呼叫的成本與 NVIDIA 不同）。

### Mac 實測（2026-12-01，ca88828c）
- 條件同上次（Apple M5，GL 4.1 Metal - 90.5，beitun_rd32，視距 32，Sodium 0.5.13，8G，noflicker，道岔節流開，視窗 1920x921、
  framebuffer 3840x1842；用電池、低耗電模式，三種模式相同），同一 session 輪流三種模式。
| | fps（3 輪 × 15 s 平均） | RTM CPU ms（分析器 2 輪） | GL 呼叫 | sub7（flush）ms |
|---|---|---|---|---|
| `opt`（不合併，目前 Mac 預設） | 30.82 | 25.89 | 9833 | 13.95（逐一畫） |
| `opt@instanced`（multi draw 備援） | **45.32（+47%）** | **17.77** | **877** | 9.26 |
| `opt-multidraw@instanced`（舊 instanced 備援） | 29.56 | 29.63 | 8773 | 18.79 |
- 三種模式的截圖 md5 相同（逐像素 0 差異）；`gl_VertexID` 檢查通過，沒有程式建立失敗。存放區 1 塊（放大 8 次），副本 466 份、85788 個頂點。
- 預設值（使用者決定 2026-12-01）：沿用 `instancedBatchFallback` 這個名稱，預設改回 **true**（`RenderPerf.instanced` 也預設開，
  bench 每個模式從啟動值開始，`opt-instanced` 關閉）；設定說明與四語提示改寫。有 multi draw indirect 的環境不受影響。
  之前版本寫入 `false` 的設定檔會保留 false（README 註明要在設定畫面打開）。guitest 的設定畫面列 PASS（B=true）。

## 腳本模式 sai（fixRTM `cache-with-sai`，預設關閉；2026-11-30，wip/sai-scripting）
### 原本的狀態
- `cache-with-sai` 自移植以來沒有能用的狀態：sai 0.0.2 是給 Java 8 建的，它的 `WrapFactory` 對每個包裝的 Java 物件檢查
  `jdk.nashorn.api.scripting.JSObject`，Java 17 沒有 `jdk.nashorn` → 腳本第一次碰到 Java 物件就 `NoClassDefFoundError`。
  dev 實測（全部 58 個包）：Load errors 213（16 個包；194 個 JSObject、12 個「Program too complex: too big jump offset」、
  6 個 `Java is not defined`（TR-TIDS）、1 個 `importPackage` 參數是類別（hi03 TrainDetector））；其餘模型雖建立了，
  但 render／init 每次呼叫都失敗（1198 種腳本錯誤，全部只記錄、遊戲照常，沒有崩潰）。軌道、列車都畫不出來。
- 1.12 fixRTM 的 sai 也沒有 `Java` 物件與 SRG／MCP 成員名轉接（後者是 RTMR 的 Nashorn 路徑才有）。

### 修正（行為以 Nashorn 路徑為準）
- `rtm-sai/`（新子專案，同 `rtm-nashorn` 的做法）：把 sai 0.0.2 的 `jdk.nashorn.api.scripting` 重新定位到
  `jp.ngt.rtm.libs.nashorn.api.scripting`（RTM 內含的 Nashorn 15.4 有同樣的 `JSObject`／`AbstractJSObject`），
  manifest 加 `FMLModType: GAMELIBRARY`；Fabric／Forge 都以此 jar 做 jar-in-jar（取代原本的 `com.anatawa12.sai:sai:0.0.2`）。
- `tw.com.c_trec.rtmr.compat.script.SaiCompat`（新類別）：
  - WrapFactory（所有 sai Context 使用）：Java 字串／數字／Boolean 是 JS 原始值（Nashorn 相同；1.12 只在 invokeFunction 裡切換）；
    有舊成員名稱的物件／類別包成 `LegacyJavaObject`／`LegacyJavaClass`，先查 `LegacyMembers` 表、再（正式版）查 `MojmapIndex`，
    最後才是 sai 自己的成員——與 dynalink `LegacyMemberLinker` 排在 bean linker 之前的順序相同。Rhino 分不出「讀屬性」與「呼叫」，
    同名的欄位與方法都存在時取欄位（Nashorn 的純讀取規則）。
  - `Java` 物件：`type`（與腳本自己的 `Packages.x.y.Z` 是同一個物件）／`from`／`to`／`extend`（經 Rhino `JavaAdapter`）／
    `isType`／`isJavaObject`／`typeName`。
  - 每個腳本的全域 scope（`ScriptScope`）：mozilla_compat 的 `importPackage`／`importClass`——依匯入順序找、第一個符合者勝
    （Rhino 原本在兩個套件都有時丟 ambiguous 錯誤）、接受字串、非套件參數（類別）像 Nashorn 一樣被忽略而非丟錯；找到的類別存回全域；
    只在全域與 base scope 都沒有該名稱時才查（同 `__noSuchProperty__`）。
  - 引擎交還 Java 的值：undefined → null、JS 字串（ConsString）→ String、包裝的 Java 物件解開；`invokeFunction` 以全域鏈找函式、
    找不到丟 `NoSuchMethodException`（同 Nashorn），`this` 是全域。`engine.put` 的值同樣經 WrapFactory 包裝。
- `ScriptCompiledClassCache`：太大的腳本（JVM 方法跳躍距離超過 32K，EMU3000 render、SuperRailBuilder3）改用 sai 直譯器執行
  （Rhino `compileString` 本身也是這樣處理；1.12 是該模型失敗），同一 session 只編譯一次、不寫磁碟；class loader 記住找不到的類別名
  （同 `ScriptClassLookup`，`importPackage` 大多是找不到的名稱），編譯出的腳本類別不記。
- `usingContext`：執行緒有了 sai Context 之後就一直保留（1.12 每次腳本呼叫都新建／釋放一個 Context）。
- fixRTM 的「執行後 scope 快取」（`fixrtm-cache/excluded-script`，下次啟動不再執行腳本頂層程式碼）預設關閉
  （`-Dfixrtm.sai.scopeCache=true` 才開）：還原的 scope 不會重做頂層的副作用、只留可序列化的東西，與 Nashorn 行為不同。
  編譯後類別的快取（`fixrtm-cache/script-compiled-class`，全部包 463 個類別、16 MB）照常。
- `ScriptGifRenderer.setGif`：sai 的 JS 陣列是 `java.util.List`（Nashorn 是 ScriptObjectMirror），兩者都接受。
- 設定：`config/fix-rtm.cfg` `model_loading` 的 `S:scriptingMode`（`use-default`＝`use-rtm-normal`（預設）／`better-with-nashorn`／
  `cache-with-sai`（別名 `cache-with-rhino`）），重新啟動才生效；註解補上 RTMR 的實測說明。RTM 設定畫面（Mod Menu／Forge 模組清單的
  Config）最後一列加入 `scriptingMode`（循環按鈕、紅色 * 需重新啟動），滑鼠提示有 zh_tw／zh_cn／ja_jp／en_us 說明；Done 同時寫入
  rtm.cfg 與 fix-rtm.cfg。開發用：`-Dfixrtm.scriptingMode=<值>` 只覆寫該次執行（不存檔）。
- 自測：`ScriptSelfTest` 的全部案例（伺服器 29 個＋客戶端 7 個，舊類別名、SRG／MCP 成員、1.7.10 API、`Java.extend` 覆寫 SRG 名稱等）
  另以 sai 執行一次，與 Nashorn 的結果逐字比對（`[selftest] SAI OK／ERR`），再加 4 個 sai 專用案例（Java 字串是 JS 字串、
  importPackage 字串／順序／類別參數、`Java.from`／`Java.to`、importClass）。

### 測試（run_sai 副本，58 個包，串接 clienttest＋listmerge、railtest、traintest、ornamenttest、wirerendertest）
| | use-rtm-normal | better-with-nashorn | cache-with-sai（修正前） | cache-with-sai（修正後） |
|---|---|---|---|---|
| Load errors | 0 | 0 | 213 | **0** |
| 自測 | 12 PASS／0 FAIL | 12／0 | — | 12／0 |
| 腳本錯誤（除了 traintest 故意的 `bad`） | 0 | 0 | 1198 種 | **0** |
| SAI 對照 | — | 40/40 相同 | — | 40/40 相同 |
- bench 的四個視點（下方）在三種模式下都沒有任何腳本錯誤。仍走 Nashorn 的：`RailMapCustom`（K 的軌道形狀腳本）、MCTE 篩選器
  （直接呼叫 `ScriptUtil.doScript`，1.12 fixRTM 也沒改它們）。

### 量測（dev 用戶端、10G、1920×1080、視距 12、renderprofile（只 CPU）、noflicker、無 JFR；各 10 秒 ×2 輪；
執行環境無法在同一 session 切換，所以是「同設定、不同 session」：normal、sai 各兩次交錯，better-with-nashorn 一次）
| 視點 | 項目 | use-rtm-normal | cache-with-sai | better-with-nashorn |
|---|---|---|---|---|
| switch_depot | 腳本 ms／幀 | 4.03／3.91 | 13.35／10.63 | 3.83 |
| | 分岐器核心 ms | 3.99／3.87 | 13.20／10.85 | 3.81 |
| | RTM CPU ms／fps | 4.45／4.27、165／174 | 13.83／11.38、62／74 | 4.19、176 |
| beitun_depot | 腳本 ms | 5.62／5.57 | 17.82／15.16 | 5.39 |
| | 分岐器核心 ms | 4.53／4.48 | 14.81／12.52 | 4.40 |
| | RTM CPU ms／fps | 6.87／6.74、109／110 | 19.10／16.79、45／51 | 6.54、113 |
| station_hibiki | 腳本 ms | 4.66／4.55 | 9.78／9.98 | 3.75 |
| | RTM CPU ms／fps | 6.81／6.52、104／108 | 11.89／12.08、67／66 | 5.60、123 |
| station_yuzumi_train | 腳本 ms | 1.54／1.57 | 3.49／3.17 | 1.14 |
| | RTM CPU ms／fps | 2.10／2.09、277／286 | 4.15／3.74、164／185 | 1.63、350 |
- **cache-with-sai 的繪製腳本慢 2～3 倍**。JFR（switch_depot，1 ms 取樣）：sai 每次 Java 呼叫都走 `NativeJavaMethod.callMethod`——
  以參數類別查多載快取（每次配置 `ClassList`）、每個參數 `jsToJava`（內部 `MethodHandle.asType`、裝箱）、`Method.invoke` 反射、
  回傳值每次新建 `NativeJavaObject`／`NativeJavaList`；Nashorn 的呼叫點連結一次後是直接的 MethodHandle 並可內聯。RTM 的軌道／
  架線柱腳本幾乎都是 Java 呼叫（`renderer.*`、`GL11.*`、RailMap），所以 sai 的「編譯成類別」在這裡贏不回來。相容層本身
  （`SaiCompat` 的包裝與舊名稱查詢）在 profile 中約 2%。要追上 Nashorn 得改 sai 的 Java 呼叫機制（呼叫點快取、MethodHandle），
  不在這次範圍。
- 載入（LoadBench，同一 tcbench、10G；建構＝constructed−registered）：
| | 建構 s | 建構執行緒 CPU s | 載入後常駐 heap | 進世界 400 tick 後 heap |
|---|---|---|---|---|
| use-rtm-normal（兩次） | 21.2／19.5 | 104.7／87.6 | 2829／2826 MB | 3046／3045 MB |
| cache-with-sai 冷（無類別快取） | 12.5 | 53.4 | 1827 MB | 2097 MB |
| cache-with-sai 熱 | **8.1** | 45.4 | **1809 MB** | **2032 MB** |
| better-with-nashorn | 16.7 | 60.8 | 2159 MB | 2392 MB |
  sai 省下約 1 GB 常駐記憶體與一半以上的建構時間（每個模型不再各自有一個 Nashorn 引擎與它編譯的類別）。
- 畫面（bench noflicker 截圖，四個視點）：同模式跨 session 本來就有差異（normal1↔normal2：beitun 138、switch 296、
  yuzumi_train 3429 px；sai1↔sai2 相近），兩兩比對後每個 sai session 都有一個 normal session 與它 0～7 px（normal2↔sai2：
  beitun／switch／hibiki 0 px；normal1↔sai1：beitun 7、switch 1、hibiki／yuzumi_train 0 px）；better-with-nashorn 同樣。
  **沒有可歸因於 sai 的差異**（同樣的腳本算出同樣的值）。

### 結論與啟用方式
- 預設不變（`use-rtm-normal`）。`cache-with-sai` 現在能正常執行全部 58 個包的腳本（與 Nashorn 結果相同），適合記憶體吃緊、
  載入慢的環境；代價是繪製腳本慢 2～3 倍（分岐器多的場景 fps 減半以上），**不是**加速選項。實測 `better-with-nashorn`
  反而兩邊都不差：記憶體少約 670 MB、建構快約 15%，繪製腳本持平或較快（hibiki 4.6 → 3.75 ms、列車 1.55 → 1.14 ms）。
- 啟用：設定畫面最後一列 `scriptingMode`，或 `config/fix-rtm.cfg` 的 `S:scriptingMode=cache-with-sai`，重新啟動。
- 風險：(1) Forge 未實際執行（建置成功；sai 為 GAMELIBRARY 自動模組，讀取重新定位的 Nashorn 模組）；(2) 正式版（intermediary／SRG 名稱）
  的 Mojang 名稱備援走 `MojmapIndex`，只在 dev 測過（dev 索引為空）；(3) Rhino 無法區分讀取與呼叫，舊名稱表中同名的欄位與方法並存時
  只能當欄位用；(4) sai 的 JSObject 鏡像（`ScriptableMirror`）需要進入的 Context，所以交還 Java 的 JS 物件是 sai 原生物件
  （陣列＝List、物件＝Map），期待 `ScriptObjectMirror` 的 Java 端程式（目前只有 `ScriptGifRenderer`，已處理）在 sai 下要另外接受。

## 繪製設定（A／C）與遠處軌道腳本節流（C）（使用者決定 2026-11-30，wip/rail-throttle）
### 使用者決定
- A＝跨方塊實體合併 draw（`RenderPerf.crossbatch`）：改成 RTM 設定（rtm.cfg、RTM 設定畫面），預設開。
- B＝`scriptingMode better-with-nashorn`：已在設定畫面（fix-rtm.cfg），預設維持 `use-rtm-normal`，不變。
- C＝新增：遠處分岐器（軌道）的繪製腳本不再每幀執行，限制它們每幀的成本；設定選項，預設開，參數可調。**這是相對 1.12 的行為變更（已核准）**：1.12 每幀執行 `renderRailDynamic`。
  使用者核准「2＋3 混合」：錄製／重播＋（狀態改變優先、時間預算內輪流、最長過期時間）。近距離預設 **64 格**（使用者 2026-11-30 改定，原提案 128）。

### 設定（rtm.cfg `Render` 類別，設定畫面自動列出，滑鼠提示 zh_tw／zh_cn／ja_jp／en_us；客戶端，按 Done 立即生效）
| 鍵 | 預設 | 內容 |
|---|---|---|
| `crossBlockEntityBatching` | true | A（`RenderPerf.crossbatch`） |
| `instancedBatchFallback` | false | 實驗性：沒有 multi draw indirect 時的 instanced 合併（`RenderPerf.instanced`，見「macOS：instanced 合併備援」；2026-11-30 加入，Mac 實測較慢故預設關） |
| `distantRailScriptThrottle` | true | C 開關（`RailScriptThrottle.enabled`） |
| `distantRailScriptNear` | 64 | 這個距離（格，鏡頭到軌道核心渲染包圍盒）內一律每幀執行 |
| `distantRailScriptBudgetMs` | 1.5 | 每幀輪流執行遠處腳本的時間預算（毫秒，System.nanoTime 量上次執行的時間；每幀至少一個） |
| `distantRailScriptMaxStaleMs` | 1000 | 紀錄最多沿用多久（毫秒），超過就優先重新執行 |
- 套用：`RTMConfig#syncConfig` → `tw.com.c_trec.rtmr.render.RenderConfig#apply`（只在客戶端）。排查用的 JVM 參數照舊有效且優先於設定檔：
  `-Drtm.perf.crossbatch=true|false`、`-Drtm.perf.railthrottle=true|false`、`-Drtm.perf.railthrottle.near=<格>`、`.budget=<ms>`、`.stale=<ms>`。
  bench 的模式名 `railthrottle`（`opt-railthrottle`＝只關 C）。伺服器端不受影響（只有繪製）。

### C 的做法
- 範圍：只有軌道核心的 `renderRailDynamic`（`RailPartsRendererBase#renderRailDynamic` → 腳本），也就是分岐器（及其他在 dynamic 畫東西的軌道）；
  列車、號誌、電桿不變。一般軌道的 dynamic 腳本多半什麼都不畫（`renderRailDynamic2` 在非分岐器直接 return），它們的紀錄是 0 個 draw，重播＝省下一次 Nashorn 呼叫。
- 錄製（`tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder`）：腳本執行時，每個經 `LegacyGL.draw` 的 draw 記下：網格（顯示清單／靜態網格）、mesh flags、
  完整固定管線狀態（`LegacyGL.State`：顏色、lightmap 座標、貼圖、blend／深度／cull／alpha…，相鄰相同者共用）、legacy modelview（16 float＋JOML properties：
  決定法線矩陣走「正交」還是「反轉置」的捷徑，必須一起還原，否則光照會差 1 個色階）、貼圖矩陣；以及呼叫前的狀態／矩陣／堆疊深度與呼叫後的狀態、
  `OpenGlHelper.lastBrightness`、shadeModel。
- 重播：檢查呼叫前狀態（全部欄位逐位元）、堆疊深度、matrix mode、shader 與紀錄相同、網格都還活著（新增 `GpuMesh#live`：關閉過的 arena 範圍／VBO
  不會重播）；逐一設回狀態與矩陣後呼叫**同一個 `LegacyGL.draw`**（所以照樣走快速路徑與合併 draw、跨方塊實體合併、視錐剔除），最後留下呼叫後的狀態。
  鏡頭與錄製時相同（起始矩陣逐位元相同、方塊偏移相同）時矩陣原樣放回＝與腳本畫的逐位元相同；鏡頭移動後以 double 算「相對起始矩陣」的變換，
  再乘上這一幀的起始矩陣與偏移差（`Matrix4d`），每幀用新的鏡頭變換。
- 重播的快速通道（`LegacyGL#appendLikeTail`）：下一個 draw 的狀態物件、貼圖矩陣與上一個重播 draw 相同，且上一個 draw 剛被放進合併 batch 的末尾
  （之後什麼都沒發生），則 `draw()` 一定走同一條快速路徑進同一個 batch key：直接算 modelview／法線、做視錐測試、放進 batch（beitun_rd32：每幀約 6400 個重播 draw 中約 5200 個走這條）。
- 不錄（照舊每幀執行）的情況：立即幾何（glBegin／Tessellator：串流緩衝會被重用）、顯示清單編譯／刪除、任何非 LegacyGL 自己的 GlStateManager 呼叫
  （原版繪製、貼圖參數、RTM 回報的原生 GL）、`ScriptRawGl` 判定含原生 GL 的腳本、巢狀 legacy 區段、`restoreVanillaState`、換 shader、GL_SELECT、
  legacy 投影、點光源／光照 texgen（eye space，隨鏡頭變）、glLineWidth、載入中的追加包貼圖（placeholder）、呼叫後堆疊／matrix mode 不平衡、腳本錯誤
  （`callScript` 照舊回報一次並還原狀態，紀錄丟棄）、Iris 光影包使用中、pass 1。連續 3 次錄不起來的核心 10 秒內不再嘗試（照舊每幀執行）。
- 何時執行（`tw.com.c_trec.rtmr.render.RailScriptThrottle`，每個核心每幀決定一次，子軌道各有紀錄）：
  1. 鏡頭到核心渲染包圍盒的距離 ≤ `distantRailScriptNear`：每幀執行，與現在相同（不錄）。
  2. 較遠：沒有紀錄／重播被拒、分岐器狀態改變或轉換中（`SwitchType` 物件與每個 `Point#getMovement` 和紀錄時不同）→ 立即執行並重錄（不等預算）。
  3. 紀錄超過 `distantRailScriptMaxStaleMs` → 優先執行。
  4. 其餘依「最久沒執行」輪流：每幀開始時（`LevelRenderer#renderLevel` HEAD）把上一幀看到的遠處核心依上次執行時間排序，取上次執行成本加總在預算內的
     （至少一個）為本幀應更新者；執行時再以本幀已用時間檢查預算（優先項目也算入）。
  5. 視錐外的核心照舊不畫也不執行；第一次看到（沒有紀錄）就執行。
- 亮度、腳本內的時間／鏡頭距離 LOD 等「分岐器狀態以外」的變化，最晚 `distantRailScriptMaxStaleMs`（通常更早，輪流）後才反映——這是核准的行為差異。

### 量測（beitun_rd32：5960 123 −2318、yaw 219、pitch 20，視距 32，2560×1440，Sodium 0.5.13，A 開；同 session A/B `opt-railthrottle`（C 關）↔ `opt`（C 開））
- fps（renderprofile 關，各 15 秒 ×3 輪，同 session 輪流）：
| | C 關（`opt-railthrottle`） | C 開（`opt`） |
|---|---|---|
| fps 第 1／2／3 輪 | 94.9／99.0／98.6（平均 **97.5**） | 136.1／137.9／138.3（平均 **137.4，+41%**） |
| 幀時間中位數 ms | 10.31／9.90／9.95 | 7.20／7.09／7.12 |
- 分項（renderprofile 開，各 10 秒 ×2 輪）：
| | C 關 | C 開 |
|---|---|---|
| fps | 81.6／85.8 | 116.1／118.4 |
| RTM CPU ms | 9.77／9.29 | 6.37／6.31 |
| 分岐器核心 ms（33 個） | 6.18／5.79 | **2.88／2.83** |
| dynamic 步驟 SUB[2] ms | 6.14／5.74 | 2.99／2.96 |
| 腳本合計 ms（呼叫數） | 7.52（1176）／7.09 | **3.10（807）**／3.05（810） |
| 一般軌道核心 ms（262 個） | 1.71／1.67 | 1.71／1.72 |
| 每幀：近距離執行／輪流執行／重播 | — | 2／65–67／366–369 |
| 每幀重播的 draw（其中走快速通道） | — | 6352–6407（5127–5166） |
| 遠處腳本實際用掉的時間（預算 1.5 ms） | — | 1.66 ms（含錄製；超出部分是「至少一個」與單次執行的粒度） |
| 錄製失敗／重播被拒 | — | 0／0 |
- 這個視點 33 個畫出的分岐器核心只有少數在 64 格內（每幀近距離執行 2 次，含一般軌道）；census：分岐器核心 47（0–128 m：7）。
- 剩下的分岐器核心時間 ≈ 輪流預算（約 1.6 ms）＋重播（約 6400 個 draw）。預算越小越快、遠處亮度等更新越慢；預算 0 時每幀只更新 1 個。
- 第一版（沒有快速通道）同條件：分岐器核心 6.1 → 3.4 ms、fps +27%；快速通道後 → 2.8 ms、+35%（profile 開）。
- 其他視點（視距 12、1920×1080，renderprofile 開，各 8 秒 ×2 輪）：beitun_depot 119.3／119.1 → **162.0／158.8 fps**（分岐器核心 4.07 → 2.05 ms）；
  switch_depot 183.9／177.6 → 185.4／182.2（分岐器大多在 64 格內：每幀 36 次近距離執行）；station_hibiki、station_yuzumi_train 不變
  （遠處核心少，全部在預算內每幀輪到＝照舊每幀執行）。
- 畫面（bench noflicker 截圖，關／開／關，兩兩比較）：beitun_rd32（三次 session）、switch_depot、beitun_depot、station_hibiki、station_yuzumi_train
  **全部 0 像素差異**（靜止場景：紀錄都在同一個鏡頭錄的，重播與腳本逐位元相同）。

### 測試
- railtest 新增的節流檢查（`RailRenderSelfTest`，同一 session 內以 `RailScriptThrottle.enabled` 開關比較；測試區的生物移除、水填掉、預算暫設 0
  讓遠處核心大多重播）：
  - 遠景（約 95 格，超過 64）：重播 vs 每幀執行 **0 px**（10 tick 內 708–767 次重播）。
  - 鏡頭剛移動（0.4 格、轉 0.7°）的下一個 tick：用舊鏡頭紀錄的重播（這一幀的鏡頭變換）vs 每幀執行：0 px／4 px（兩次執行；分岐器邊緣幾個像素，
    double 重算與腳本 float 運算順序不同的捨入；1 秒內被重錄，靜止後為 0）——記為 INFO。
  - 遠處（>64 格）分岐器轉換（伺服器 API `setApiPointPosition`，4 秒動畫）：畫面上的狀態每一幀都跟上（最晚 0 ms，上限 1000 ms；動畫期間 80 次
    「狀態改變」執行），轉換後重播 vs 每幀執行 0 px（轉換本身改變 40–188 px）。
  - 近處（64 格內）轉換回來：每幀執行（約 530 次近距離執行），延遲 0 ms。
- 串接自測（`run/t`：主 checkout 的 run/mods，rtmtest 副本；clienttest＋listmerge、railtest、traintest、ornamenttest、wirerendertest）：
  C 開 16 PASS（原有 12＋節流 4）＋1 INFO／0 FAIL；C 關（`-Drtm.perf.railthrottle=false`）12 PASS／0 FAIL；Load errors 0；例外只有既有的
  （authlib 401、fix-rtm:test 模型、traintest 故意的錯誤腳本）。
- guitest：設定畫面 Render 五列（型別、預設值、提示、非重啟項目）PASS、Done 立即套用（near 100、crossbatch 關）PASS、還原預設 PASS、
  最後一列仍是 scriptingMode PASS；唯一的 FAIL（K station GUI 的 NBT）是既有的（其他 worktree 的 guitest 同樣失敗）。
- 建置：`:fabric:build :forge:build` 成功（Forge 未執行；共用 mixin `LevelRendererBlockEntityPassMixin` 多一個 `renderLevel` HEAD 注入）。

### 風險
- 只在本機 NVIDIA 確認；重播走原本的 draw 路徑，雙胞胎程式等風險與提案 2／跨方塊實體合併相同。
- 腳本若讀取 LegacyGL 以外的狀態並據此改變畫面（系統時間動畫、鏡頭距離 LOD、`renderer.setData` 計數器、粒子／音效等副作用），遠處時最多延遲
  `distantRailScriptMaxStaleMs` 或依輪流頻率（核准的行為變更）；分岐器轉換本身一律立即。
- 無法辨識的「看不到的 GL」：以反射或其他間接方式呼叫原生 GL、且不經 GlStateManager 的腳本，錄製偵測不到（與合併 draw 的風險相同）；
  有疑慮時 `distantRailScriptThrottle=false` 或 `-Drtm.perf.railthrottle=false`。
- 紀錄記憶體：每個 draw 約 100 byte（beitun_rd32 全部約 1 MB）。

## MCTE 地形雜訊與洞穴／峽谷的淨室重寫（2026-11-30）
- 原因：`mcte.world.gen.LegacyNoise`／`LegacyMapGen` 是 Mojang 1.12.2 程式（MathHelper、NoiseGeneratorSimplex／Perlin、MapGenCaves／Ravine）的逐行複製，
  不能放在本專案。改為新類別 `LegacyTerrainNoise`（表格 sin／cos、floor、2D simplex、octave 合成、舊 improved-noise 建構子的亂數消耗、生態域溫度雜訊）與
  `LegacyCaveCarver`（洞穴、峽谷、方塊身分輔助），兩個舊檔案已刪除。
- 作法：另一人先從舊程式寫出功能規格（`cleanroom/MCTE_terrain_spec.md`，不在 repo），實作者只看規格與公開演算法說明（Gustavson 的 simplex），
  未看舊檔案或任何 Minecraft 原始碼。`ChunkProviderPictorialCustom` 只改 import 與呼叫名稱，輸出不變（1.12.2／1.7.10 兩種 layout 都逐方塊相同）。
- 驗證（`runServer -PrtmMcteTerrainTest`，`MCTETerrainSelfTest`，黑箱、只用公開 API）：刪除前新舊類別並排執行，79 組全部相同：全部 2^32 個 float 位元樣式的
  sin／cos、floor 特殊值＋1000 萬亂數、45 個種子建構後的 Random 狀態、simplex／octave 取值與 region（含非正方形尺寸、重用陣列、9 參數）、呼叫端的石頭雜訊
  （區塊 [-200,200]² 與 ±1,875,000）、溫度雜訊、方塊輔助（所有 BlockState）、25 個種子 51,700 個合成 primer 的洞穴＋峽谷（逐格比較，含未設定 vs 空氣），
  合計約 153 億個值。另以舊類別擷取 `generatePrimer(x, z, true)` 的參考（3 種地形設定 × 2 layout × 6 種子 × 300 區塊）。三次執行結果相同，
  摘要值存於 dev 專用的 `MCTETerrainReference`（約 6 KB），刪除後的新版 115 組全部等於參考值。
- 唯一的差異來源是測試本身：無限大／NaN 輸入的 octave 取值，舊類別在直譯與 JIT 編譯時給出不同的 NaN 位元（Java 不固定 NaN 的位元），比較時把 NaN 視為同一值；
  實作沒有因比對結果做任何修改。

## 腳本 API 缺口：getTileData、glGetBoolean、GL13、getStateId、ITileEntityProvider、TextureUtil、編成 ID（使用者核准 2026-11-30，wip/script-gaps）
先前調查（KaizPatchX 人格可行性）找到的、不論人格都會讓腳本出錯的 1.12／KaizPatchX API 缺口。行為以 1.12 AppleExtended（含 Forge 1.12.2）為準，`RTMCore.VERSION` 對所有包仍是 "2.4.24"。

### 修正
| 缺口 | 誰用 | 原因 | 修正 |
|---|---|---|---|
| `TileEntity#getTileData()` | SuperRailBuilderX（v0.4.0／v1.1.0）AppleExtended 路徑：路基所有權（`SRBXEndpointRoadbedLoan`、`SRBXPromotedRoadbed`） | 1.20 沒有 Forge 的每個 TE 自由 compound | `ForgeTileData`：Forge 上用 Forge 1.20 自己的 `getPersistentData`，Fabric 由 `BlockEntityForgeDataMixin`（`saveAdditional`／`load`，鍵 "ForgeData"，存成複本）提供；腳本名 `getTileData`（Forge 方法，沒有 SRG 名）。1.12 沒有自動同步，但 `writeInternal` 屬於每次 `writeToNBT`，而 RTM 的 TE 以整份 `writeToNBT` 當更新標籤／封包，所以客戶端也拿得到；移植版 `TileEntityCustom#writeToNBT`／`readFromNBT` 改為經 `BlockEntity#saveAdditional`／`load`，同樣把 ForgeData（以及 Forge 的 ForgeCaps）放進存檔與更新標籤。舊世界轉換本來就整份複製 RTM TE 的 NBT，ForgeData 保留 |
| `GL11.glGetBoolean(int, ByteBuffer)` | SRBX 工具 GUI（`SRBXToolGui.js` 每幀存／還原 GL 狀態） | 只有單值版本 | LWJGL2 語意：buffer 至少 16 個剩餘位元組（否則 IllegalArgumentException）、自 position 寫入、position 不動；`GL_COLOR_WRITEMASK`／`GL_DEPTH_WRITEMASK` 與舊 GL 層自己保管的能力（TEXTURE_2D、BLEND、DEPTH_TEST…）取舊 GL 狀態（GL 本身只在繪製時才設定），其他問 GL。單值版本同樣改取舊 GL 狀態 |
| LWJGL2 `GL13`（新發現） | SRBX 工具 GUI：上一項修好後才走到 | 腳本拿到 LWJGL3 的 GL13；core profile 沒有 `glMultiTexCoord*`，LWJGL 直接讓 JVM 中止（實測 entitytest 騎上建造車即崩潰） | `GL13` 替身（別名）：`glActiveTexture` 只記在 `GlStateManager`（同 `OpenGlHelper#setActiveTexture`，GL 不切換；`glGetInteger(GL_ACTIVE_TEXTURE)` 回答它）；`glMultiTexCoord*`：單元 0 → 目前貼圖座標、光照貼圖單元 → 光照貼圖座標（1.12 `setLightmapTextureCoords` 就是 glMultiTexCoord2f）；`GL11.glGetFloat(GL_CURRENT_TEXTURE_COORDS)` 依目前單元回答（以前 GL_INVALID_ENUM、buffer 留著舊內容，還原時會把光照貼圖座標設成顏色值）。所有包中只有 SRBX 用 GL13 |
| `Block.func_176210_f` | SRBX AppleExtended 路徑（升格的路基記下原本的 metadata） | 1.12 SRG `Block#getStateId` 沒有對應 | `getStateId` = `getIdFromBlock + (meta << 12)`，加上反向 `func_176220_d`／`getStateById`。另外：沒有扁平化前 ID 的方塊（RTM 自己的方塊、其他模組、1.13 以後的方塊）以前 `getIdFromBlock` 回 -1、`getBlockById` 找不到，SRBX 還原升格路基時會放不回去；現在給它們 256＋方塊登錄 ID（< 4096，與 1.12 相同不超過 12 位元），可來回轉換。順帶補 1.20 方塊上的 `getStateFromMeta`（`func_176203_a`）與 `getDefaultState`（`func_176223_P`） |
| `net.minecraft.block.ITileEntityProvider` | SRBX mc1710／mc1122 的 `RTMApiCompat#hasTileEntity` | 類別不存在（`Packages...` 變成套件物件，instanceof 拋錯被 catch，所有方塊都當成沒有 TE） | 別名 → 1.20 `EntityBlock`；`Blocks.xxx`（`LegacyBlock`）補 `hasTileEntity(state | meta)` |
| `TextureUtil.func_110996_a`／`func_110987_a`、`TextureManager.func_110577_a`／`func_110578_a`、`new DynamicTexture(BufferedImage)` | E259 `lib_CustomTexture`（捲簾貼圖） | 類別／成員都沒有（`TextureUtil` 是 1.20 的另一個類別；`DynamicTexture` 名稱與 1.20 相同但沒有 BufferedImage 建構子） | `LegacyTextureUtil`（`glGenTextures`、`uploadTextureImage`：依圖片大小重新配置、ARGB 上傳、GL_NEAREST、GL_REPEAT、上傳後保持綁定，`deleteTexture`）；`LegacyDynamicTexture`（1.12 建構子）；`bindTexture(ResourceLocation)` 綁到舊 GL 狀態、`getDynamicTextureLocation` → `dynamic/<名稱>_<n>`（路徑轉小寫同 1.12） |
| E259 `formation.getEntry(entity)` 為 null（`entryId` TypeError，每幀） | E259 render | **不是同步時機**：兩列車在同一毫秒放置（traintest 同一 tick 放兩列），`getNewFormationId()` = `System.currentTimeMillis()` 給出相同 ID，第二個編成在 `FormationManager` 中取代第一個；客戶端收到第一列車的 NBT 時 `readFormationData` 把它 `setTrain` 進「同 ID」的另一個編成，第二列車的編成就沒有它自己的 entry。1.12 程式相同，所以 1.12 在同一毫秒放兩列時也一樣（伺服器存檔的編成資料也只留下一個） | `getNewFormationId` 仍是目前毫秒，但同一毫秒（或該 ID 已在使用）時取下一個（與 1.12 只差在原本會撞號的情況；1.12 撞號時編成資料損壞） |

### 測試
- 新的 `ScriptGapsSelfTest`（traintest 經 `ScriptSelfTest.runClient` 執行；JS 案例同時在 sai 比對）：`getTileData`（腳本、存檔、更新標籤、無 ForgeData 的標籤保留、未碰過的 TE 不寫、原版告示牌、1.12 世界轉換）、SRBX 自己的 `SRBXRoadbedOwnership.js` 在 traintest 實際軌道上 transfer → 存檔／更新標籤讀回 → release → promotion（區塊 ID 來回）並還原世界、`glGetBoolean`、`GL13`、`getStateId`、`ITileEntityProvider`、貼圖上傳（從 GL 讀回像素、filter、wrap）、編成 ID、E259 腳本走 1.12 分支。
- run_w（主 checkout 的 58 包＋E259-1.7.10.zip＋SuperRailBuilderX-v1.1.0-nosplit.zip）：traintest（`-Drtm.traintest.model=E259-1`）＋entitytest（`-Drtm.entitytest.extraCars=` SRBX 三種建造車，生成、騎乘、下車）：selftest 全 OK（0 ERR、SAI 對照全同）、entitytest 38 PASS／0 FAIL、腳本錯誤只有 traintest 故意的 `bad`；E259 的 `entryId`、貼圖錯誤消失（兩列車的編成 ID 不同）；SRBX GUI 的 GL 狀態存／還原正常（日誌 entry／exit 相同），不再 JVM 中止，沒有 GL 錯誤。
- 串接 clienttest、railtest、traintest、ornamenttest、guitest、wirerendertest（同 run_w）：Load errors 0；selftest 0 ERR（E259 沒有放的 traintest 記 INFO）、SAI 對照全同；guitest 76 PASS／1 FAIL（K station GUI 的 NBT，既有）；railtest 3 PASS／2 FAIL（節流「遠景重播 vs 每幀執行」差數十到數千 px）——在同一 run_w 以修正前的程式（d30d1892）跑兩次同樣 FAIL（58／76 px、1985／4312 px），是這個執行環境本來的差異，不是本次變更。
- `:fabric:build :forge:build` 成功（Forge 未執行）。
- 修正前（同包組）：E259 `entryId of null` 每幀、`TextureUtil.func_110996_a`／`texManager.func_110577_a` 每幀；SRBX 三種建造車 render `glGetBoolean` 每幀；修好 glGetBoolean 後騎上建造車 JVM 中止（GL13）。

### 風險
- 1.20 方塊的 `getIdFromBlock` 數字是「這次遊戲」的（登錄 ID＋256），不是舊世界的 1.12 數字：腳本把它存進 NBT（SRBX 升格紀錄）後換了模組組合會對不上；1.12 的數字本來就是每個世界各自的。
- `GL13.glActiveTexture` 不再切換 GL 本身（只有 SRBX 用）；`GL14.glBlendFuncSeparate` 等仍直接呼叫 GL（不崩潰，但繞過舊 GL 層）。
- Forge 只建置未執行；Forge 上 ForgeData 由 Forge 自己存讀。

## 每包 KaizPatchX 人格（使用者決定 2026-11-30，wip/kpx-persona）
### 使用者決定
- B1：只對指定的追加包，讓它的腳本讀 `RTMCore.VERSION` 得到 "2.4.24 KaizPatchX/1.10.4"（含 "2.4"／"2.4.24"／"KaizPatch"，不含 "1.7.10"），走包內的 KaizPatchX 分支；其他包與所有 Java 呼叫端照舊 "2.4.24"。預設只有 E259（SRBX 要等 B3 的 KaizPatchX 軌道 API 完成才加入預設）。
- B2：介面兩個入口、四種語言；「KaizPatchX 相容」畫面只自動列出腳本裡有 KaizPatchX 判斷的已安裝包，每包一個「1.12／KaizPatchX」切換，已驗證有益的包標「建議」，不用打字。存在 rtm.cfg（包檔名）。
- B3：SRBX 的 KaizPatchX 路徑（K 的軌道 API）——**尚未實作**，見下方「B3 範圍」。

### 設定
- rtm.cfg `Script/kaizPatchXPersonaPacks`（字串，預設 `E259-1.7.10*`）：包的檔名或資料夾名（mods/ 或 resourcepacks/rtm/ 中的名稱＝fixRTM `FIXModelPack#file` 的名稱），逗號分隔，`*`／`?`，不分大小寫。
- 入口 1：RTM 設定畫面（Mod Menu／Forge 模組清單 Config）中這一列是「設定…」按鈕，開啟 `KaizPatchXScreen`；該列的「預設」鈕直接寫回預設清單。
- 入口 2：追加包管理畫面（`PackManagerScreen`）中，腳本有 KaizPatchX 判斷的包在名稱右側有 `[1.12]`／`[KaizPatchX]` 切換（滑鼠提示說明），按 Done 時寫入 rtm.cfg。
- 列出哪些包：`KaizPatchXPacks` 讀每個包的 .js（zip／jar／資料夾；檔名非 UTF-8 時以 MS932 再試），有含 "KaizPatch" 的字串常值即列入（依路徑、大小、時間快取）。「建議」：目前只有 E259。
- 生效時機：腳本「建立時」依清單決定，所以變更在下次載入追加包時生效（重新啟動或重新載入追加包），畫面上寫明。
- 伺服器與客戶端一致：兩邊都跑腳本。伺服器在玩家加入時以 `PacketServerSettings` 送出自己的清單（加在原有欄位之後；舊伺服器沒有這欄則客戶端用自己的）；客戶端在連線期間以伺服器清單為準（之後重新載入追加包時套用），與自己的清單判定不同的包會在聊天欄列出（已載入的腳本仍是本機設定，重新載入後以伺服器為準）；離開伺服器即恢復本機清單。單人／區網主機同一份設定，不提示。專用伺服器只改設定檔。

### 怎麼決定「呼叫的腳本屬於哪個包」
- 腳本建立時標記它的 global：`ScriptUtil#doScript(s, fileName)`（use-rtm-normal）以檔名經 fixRTM 的 `FIXFileLoader` 找到讀出該檔的包；fixRTM 的 `getScriptAndDoScript`（better-with-nashorn／cache-with-sai）在 `runtime.exec` 期間以執行緒區域變數傳入 `resource.pack`。Nashorn：引擎的 `Global`（經 `ScriptObjectMirror#callMember` 在該 global 中取 `Context.getGlobal()`；`ScriptUtils.unwrap` 只在該 global 為目前 global 時才拆開，第一版因此全部失敗）；sai：腳本自己的 `ScriptScope`。弱參照表，腳本消失即移除。
- 讀取時：`RTMCore.VERSION` 放進舊名稱 static 表（`LegacyMembers.ScriptStatic`），兩種執行環境都先查這張表。Nashorn：`LegacyMemberLinker` 每次讀取時問目前 global（better-with-nashorn 一個編譯好的腳本在多個 global 執行，呼叫點共用，所以不能在連結時決定）；sai：類別包裝的頂層 scope（`Packages`／`Java.type`／`importPackage` 每個腳本各有一份）。
- `//include`：被引入的腳本在引入者的 global 中執行（use-rtm-normal 直接貼上；fixRTM 的匯入函式以引入者的 scope 評估），所以**由引入者的包決定**，不管被引入的檔案來自哪個包。
- 開發用：`-Drtm.persona.kpx=true|false` 全部／全不，`-Drtm.persona.kpx.version=<字串>`。

### B3 範圍（SRBX 的 KaizPatchX 路徑，未實作，回報）
- SRBX 依 `RTMCore.VERSION.indexOf("KaizPatch")` 選路徑：`__targets__/kaizpatch`（v1.1.0 6 檔約 4800 行）＋`__targets__/mc1710`。需要的不只是三個區段軌道類別的別名：整條路徑用的是 K 1.7.10 的軌道編輯 API——`RailProperty`（31 處，含 5 參數建構子、`readFromNBT`／`writeToNBT` 的 K 格式）、`core.getProperty()`（23 處，1.12 是 `ResourceStateRail`）、`core.subRails` 當成 `RailProperty` 清單（51 處，公開欄位，要一個雙向轉換的即時清單）、`addSubRail(RailProperty)`、`RailMap#getRailBlockList(RailProperty)`（1 參數）、`ItemRail.getProperty(stack)`、`RailMaker(world, RailPosition[], version)`、`BlockMarker.createRail(...)` 的 K 簽名（11 處）、區段核心的 `getRailGroupId`，以及 1.7.10 欄位名（`field_145851_c` 等 21 處，多數已有）。
- 路基所有權的存放位置不同：KaizPatchX 路徑存在世界資料 `SRBXRoadbedOwnership_<維度>`（`MapGenStructureData`，以座標＋stamp 為鍵），AppleExtended 路徑存在 TE 的 `ForgeData`。使用者的主世界（1.7.10 KaizPatchX，Toukou）`world/data/SRBXRoadbedOwnership_0.dat` 有 6.8 KB 紀錄；RTMR 現在 SRBX 走 AppleExtended 路徑，轉換後的世界裡這些紀錄**不會被讀到**（只影響 SRBX 的復原／所有權移轉，不影響軌道本身）。切換路徑前必須兩邊都讀或做一次搬移。
- 實際規模估計：介面轉接約 400～600 行＋路基資料雙向讀取／搬移約 150 行，加上以腳本函式直接驅動 SRBX 建造／分割／復原流程的動態驗證；約 1.5～3 天，遠多於「半天」，依指示先停下回報。

### 測試（run_w：58 包＋E259＋SRBX v1.1.0）
- `ScriptGapsSelfTest` 的人格案例：清單比對（glob、大小寫、逗號／分號、畫面切換的加入／移除不重複）；Nashorn（頂層、`Packages`、`Java.type`、`importPackage`、之後的呼叫）、fixRTM Nashorn 執行環境（同一個編譯好的腳本在 E259 與其他包的 global 各自正確）、sai——E259 讀到人格、其他包與無包讀到 "2.4.24"、Java 是常數；E259 的腳本檔由檔案載入器找到 `E259-1.7.10.zip`；E259 實際的 render／sound 腳本 `isKaizPatch` true、煞車段數 9／9。
- 畫面：KaizPatchX 相容畫面列出 61 包中的 14 包（都確實有判斷）、E259 標「建議」、SRBX 不標；切換關／開；追加包管理畫面點 E259 列的切換改變工作清單；儲存寫入 rtm.cfg；伺服器清單在連線期間優先（測試後設定還原）。
- traintest（E259）selftest 0 ERR、腳本錯誤只有故意的 `bad`；guitest 76 PASS／1 FAIL（既有的 K station）；packmgrtest 59 PASS／0 FAIL；`:fabric:build :forge:build` 成功。
- 第一版的錯誤：`ScriptUtils.unwrap` 拿不到 Global（只在該 global 為目前 global 時才拆開）→ Nashorn 全部讀到 "2.4.24"（sai 正常）；單人遊戲時整合伺服器送來的清單蓋過畫面上的變更 → 單人／區網主機不採用伺服器清單。

### 風險
- 已載入的腳本不會即時改變（頂層常把 `isKaizPatch` 存成變數），一定要重新載入追加包。
- 偵測是字串比對：註解中的 "KaizPatch" 字串常值也會讓包出現在清單（只影響列不列出，預設不開）。
- 伺服器清單只在玩家已加入後提示；客戶端改過但伺服器不同時，以伺服器為準。

## 舊世界轉換：SuperRailBuilderX 的路基所有權紀錄（1.7.10 KaizPatchX → AppleExtended 路徑，使用者決定 2026-11-30）
SRBX 在 RTMR 走 AppleExtended 路徑（不給 SRBX KaizPatchX 人格）。在 1.7.10 KaizPatchX 上它走 KaizPatchX 路徑，紀錄存在別處，轉換後的世界原本讀不到。

### 兩種格式（v0.4.0 與 v1.1.0 的 `SRBXKaizRoadbedData.js`、`SRBXRoadbedOwnership.js` 逐字相同；以實際的 .dat 確認）
- KaizPatchX 路徑：世界資料 `data/SRBXRoadbedOwnership_<維度>.dat`（`MapGenStructureData`；1.7.10 的 mapStorage 全部在主世界的 data/）：`data.Features` = `{"x,y,z": {stamp, data}}`。
  stamp＝寫入當時該格 TE 的身分：`core:x,y,z`（軌道核心）／`section:<群組 UUID>`（區段核心）／`base:<起點 x,y,z>`（軌道基座＝它目前的擁有者）；讀取時 stamp 與 TE 現況不同就當作沒有（`get()` 回空的 compound）。
- AppleExtended 路徑：同一個 `data` compound 放在那個 TE 的 Forge `getTileData()`（ForgeData）。內容相同：基座上的 `SRBXEndpointRoadbedLoan`（`x/y/z/key`，經 `previous` 串成鏈）、核心上的 `SRBXPromotedRoadbed`（`block/metadata/key/tile`，經 `nextPromotion` 串成鏈）；`key` 兩條路徑都是 `core:x,y,z`／`section:<UUID>`（轉換保留座標與 `RailSection` 的群組 ID）。
- 差異只在升格紀錄內：`block` 是 1.7.10 世界的數字方塊 ID（Toukou：411＝`RTM:LRBase`），`tile` 是 1.7.10 的 `writeToNBT`＋`SRBXRoadbedData`（AppleExtended 路徑是 `writeToNBT`，ForgeData 在其中）。

### 搬移（`LegacySrbxRoadbed`）
- 伺服器啟動前讀世界 `data/` 下的 `SRBXRoadbedOwnership_<n>.dat`（只讀，不改不刪；0／-1／1 對應主世界／地獄／終界，其他維度記一行不搬）。沒有這個檔案時完全不動作（與以前相同）。
- 紀錄所在的區塊載入時（區塊轉換之後）：該格轉換後 TE 的 stamp（同 SRBX 的算法）與紀錄相同才搬，否則記為過期（SRBX 自己也會忽略）；空的 `data` 不用搬。`data` 的每個標籤放進該 TE 的 ForgeData，升格紀錄（整條鏈）先換算：`block` → 該方塊在 RTMR 給腳本的 ID（`getIdFromBlock`，`LegacyBlocks.scriptBlockId`），`tile` → 經轉換器的 TE 轉換、`SRBXRoadbedData` 改放 ForgeData。TE 上已有同名標籤（SRBX 已在 AppleExtended 路徑寫過）時不覆寫。
- 一次性：做過的座標（搬了／空／過期）記在 `data/rtmr_srbx_roadbed.dat`，之後不再處理——重複轉換或重開世界都不會重複。
- 以前的 RTMR 已轉換過的世界：用同一條路徑。區塊早已是 1.20 格式，紀錄照樣在區塊載入時搬，不另外處理（選這個做法是因為轉換本來就是「區塊載入時」逐塊進行，兩種情況在那個時點完全相同）。
- 開發用：`-Drtm.srbxroadbed.off=true` 模擬沒有這個功能的 RTMR。

### 驗證（使用者主世界 Toukou 的副本：level.dat＋`SRBXRoadbedOwnership_0.dat`＋紀錄所在的 15 個 region；專用伺服器、只裝 SRBX v0.4.0；`SrbxRoadbedSelfTest`，`-PrtmServerArgs="-Drtm.srbxroadbedtest=true"`）
- .dat 共 534 筆：468 筆 `data` 是空的（只有 stamp）、66 筆有資料（42 筆基座借用、24 筆升格）。對照原始 1.7.10 region：其中 22 筆的位置已經沒有 TE、29 筆的 TE 身分與 stamp 不同（例如基座已換擁有者），SRBX 在 1.7.10 上也讀不到；**有效 15 筆**（11 筆借用、4 筆升格）。
- 第一次：搬移 15 筆（基座 11、核心 4）、過期 51、空 468；15 筆的 ForgeData 與 .dat 相同（借用原樣；升格的 block 換成 RTMR ID、tile 為轉換後的 NBT 且 ForgeData＝原 `SRBXRoadbedData`）；以 SRBX 自己的 `SRBXRoadbedOwnership.promotions()` 讀 4 個核心的鏈長與 .dat 相同，11 筆借用經 `getTileData` 讀到的 key 與 .dat 相同。存檔後停止。
- 第二次（同一世界重開）：534 筆全部「已處理」，沒有任何重複搬移，資料原樣讀回（同樣的比對全 PASS）。
- 以前的 RTMR 轉換過的世界（`-Drtm.srbxroadbed.off=true` 先轉換一次，之後正常啟動）：同樣搬移 15 筆、全 PASS。
- 原始 .dat 前後 MD5 相同。沒有 .dat 的世界：沒有任何 SRBX 紀錄的日誌、不產生 `rtmr_srbx_roadbed.dat`。

### 風險
- 只在載入過的區塊搬移；從未載入的區塊等到載入時才搬（日誌在伺服器停止時列出尚未處理的筆數）。
- 升格紀錄中的方塊 ID 是「這次遊戲」的 RTMR ID（見「腳本 API 缺口」的風險）。

## 舊世界轉換：其他模組內容只保留佔位（UpToDate 除外；使用者決定 2026-11-30）
### 決定
- 其他模組的方塊／物品／方塊實體／實體一律走既有的佔位路徑（`LegacyPlaceholderStore`／`LegacyPlaceholders`，保留原始資料），之後可以用
  `LegacyMappings`（內建／資料包／`config/rtm_legacy_mappings` 的 JSON 對照與 Java 掛鉤）或同名自動還原（`Legacy/autoRestoreSameName`）還原。
- **只有 UpToDate（`uptodate`）**照舊轉成原版 1.20 內容。RTM／NGTLib／MCTE／AppleExtended／KaizPatchX 本身的轉換不變。
- 不再刪除任何模組：以前的移除清單（`chisel`、`asphaltmod`，數量過大而轉成空氣，2026-11-11）取消，改為佔位。

### 變更
- `LegacyModContent`：只剩 UpToDate 表（方塊 183 個名稱／1113 筆（名稱, meta）對照、物品 197 個名稱／1115 筆、方塊實體替身 1 個：`uptodate.barrel` → 箱子 → `minecraft:barrel`），
  連同它需要的機制（原版替身 id＋原版升級、升級後換成另一個方塊、樓梯／柵欄／牆的鄰居形狀更新佇列、方塊實體替身改名）——這些都只被 UpToDate 使用，全部保留。
  移除：移除清單（2 筆：`chisel`、`asphaltmod`）與 `remove`／`isRemoved`、`LegacyWorld#isRemovedBlock`、轉換器的「刪除方塊／物品」分支，以及額外對照檔
  `config/rtm_legacy_mod_content.txt`（`block`／`item`／`remove`／`keep` 行；可加任何模組的對照）——舊設定檔若存在，啟動時記一行「不再使用」後忽略，不報錯。
  對照表的新增方法改為 private（沒有外部呼叫者）。內建程式碼中原本就沒有 UpToDate 以外模組的對照（那些模組本來就是佔位）。
- 其他模組的**實體**：以前直接刪除（`dropped entity`），現在變成佔位實體（`rtm:legacy_placeholder`，保留整份原始 NBT，騎乘者也在其中），可由 `LegacyMappings`／註冊的還原器還原。
- 仍會「丟棄」的只剩：fixRTM 測試方塊、沒有方塊的 RTM 方塊實體、方塊不是其他模組方塊（原版方塊上）的其他模組方塊實體、對照為 DROP 的 RTM 實體、未知的 DataMap 項目。
- 使用者看得到的字串：啟動橫幅改為「UpToDate 方塊與物品變成對應的原版方塊；其他所有模組的方塊、物品、方塊實體與實體都保留為帶原始資料的佔位物，之後可由對照或同名選項還原」，並把 1.20.4 改為 1.20.1（橫幅、`converting ... to 1.20.1`、`ConversionStats` 的說明、C&B 的「沒有 1.20.1 方塊」）；
  `dropped` 的說明改為「RTM 測試內容或方塊／擁有者已不存在的資料」。C&B（`LegacyChiselsAndBits`）的方塊內位元仍用 UpToDate 表對照，其他照舊。

### 測試
- `-PrtmModcontenttest`：PASS；對照表只含 UpToDate；其他模組全部為佔位（chisel 39,965,773、asphaltmod 21,015,791 等）；其他模組實體 → 佔位實體 PASS；舊的 `rtm_legacy_mod_content.txt` 只記一行。
- `-PrtmWorldtest -PrtmWorldtestAll`：
  - 台中捷運（1.12.2，RenderBench pristine 副本）118,542 區塊 204 秒：chisel 39,965,773 個方塊成為佔位（以前轉成空氣），佔位方塊 40,007,434＝儲存區記錄，0 不符；沒有任何 `dropped` 記錄、0 ERROR。
  - 自撞地圖（1.7.10，伺服器世界的 6 個 region 副本）6,673 區塊：UpToDate 28,539,572 個方塊照舊轉成原版（木桶方塊實體 27 個照舊經替身轉換）、asphaltmod 629,993 個成為佔位（以前刪除），佔位 640,543＝儲存區，0 不符；其他模組方塊實體全部隨佔位保存。
- `-PrtmLegacyrestoretest`（兩次，新世界）：26 PASS／20 FAIL——FAIL 全部是需要 Eki Mod 的項目（沒有 1.20.1 版的 Eki Mod／Eki Lib 可放進 run/mods，現有的是 1.20.4 版）；資料包對照、設定檔對照＋`/rtm legacy reload`、同名選項即時切換、未對照者保留、掃描、指令補全全部 PASS。
- `:fabric:build :forge:build` 成功。

## SuperRailBuilder3／SuperRailBuilderX／NGTO Builder 實際操作檢查（2026-12-01）
使用者要求檢查這三個以腳本為主的工具包。以前只測過「生成、騎乘、下車」與幾個 API 缺口，實際建軌、放置從沒有跑過；這次像玩家一樣把每個工具用一遍。

### 測試方法
- 包：SuperRailBuilder3_v1.5、SuperRailBuilderX-v1.1.0-nosplit（RTMR 走 AppleExtended 路徑）、NGTOBuilder2.3.1、NGTO Builder_v1.12（只載入這 4 個）。
- 新的 entitytest 段落 `srb3`／`srbx`／`ngto`（`-PrtmEntitytest -PrtmEntitytestOnly=srb3,srbx,ngto`；沒有該包時整段略過）：從物品放置工具車、右鍵成為主機（工具跟著玩家），
  以模擬的 LWJGL2 鍵盤／滑鼠（新的 `Keyboard.setSimulatedKey`，與既有的 `Mouse.setSimulatedButton` 同樣只給腳本輪詢）與準星對準世界上的點操作；
  檢查伺服器腳本寫回 DataMap 的 `...Result`（SRBX 每個請求）、世界上的軌道核心（AppleExtended 自動分段的 section core 以邏輯軌道計）、方塊數、方塊朝向、絕緣子數；
  截圖 docs/entitytest_srb3_*.png／srbx_*.png／ngto1_*.png／ngto2_*.png。NGTO 段落在 y=64（工具以 1.12 的世界高度從 y=255 往下找地面，負的 y 找不到）。
- SRB3：直線（兩點＋Enter）、經過中點的曲線、從既有軌道端點延伸、Ctrl＋右鍵分割、從選取的軌道做分岐、Delete 刪除、I（軌道下放方塊）、Q 結束。
- SRBX：レール生成A（直線、Ctrl+Z、從軌道端點接出的曲線）、Tab 工具輪（打開、方向鍵選下一個、放開 Tab 切換成レール生成B）、レール生成B（長度、Enter、Ctrl+Z）、
  複線コピー、線路分割、レール移動、カント整形、分岐生成、組ホーム（都含 Ctrl+Z）、渡り線生成。
- NGTO Builder 2：ライン設置（NGTO 沿兩點的線、Ctrl+Z）、プロップ設置（原木橫放＋樓梯的 NGTO：放置後朝向不變；轉 90° 後原木與樓梯一起轉；Ctrl+Z）、
  プロップ配列設置（主物品欄的 NGTO）、草木ブラシ、積雪ブラシ、ワイヤー設置、計測、地面設置、山脈生成（都含 Ctrl+Z）；ビーム／架線設置只測啟動與選點（需要支柱／軌道）。
- NGTO Builder 1.12：ライン設置（MCTE API）、プロップ設置、ワイヤー設置、計測；架線設置（Wire2）只測啟動。

### 發現的問題與修正（都在相容層，沒有針對單一包的特例）
1. **SRBX 的 AppleExtended 路徑完全不能建軌**：每個建軌請求都是 `create_failed`，日誌 `[SuperRailBuilderX AE] creation exception: java.lang.ClassNotFoundException: net.minecraft.world.World`。
   SRBX 以 `java.lang.Class.forName("net.minecraft.world.World", false, loader)` 反射 `BlockMarker#createRail(World, …)`；1.12 Forge 以 MCP 類別名執行，這個名字存在。
   修正（`LegacyMappingsExtra#classForName`）：腳本的 `java.lang.Class.forName(name[, init, loader])` 先查 `LegacyClassAliases`（與 Java.type／Packages／importPackage 相同），其餘照舊交給 `Class.forName`（找不到時同樣拋 ClassNotFoundException）。
   sai：舊成員表的 Java 呼叫拋出受檢例外時改包成 `WrappedException`（與 sai 自己的 Java 呼叫相同；以前 `ClassCastException`），`SaiCompat.LegacyFunction`。
   修正後 SRBX 9 種工具的建立／Undo 請求全部 `ok`／`undo_ok`。
2. **SRBX 工具 GUI 看不到**：GUI 是在工具的實體繪製中以 `glMatrixMode(GL_PROJECTION); glLoadIdentity(); glOrtho(…)` 畫，事後以 `glLoadMatrix` 放回存下的投影（不 push：「RTM 的 renderer 中投影／貼圖堆疊可能已滿」）。
   `LegacyGL` 把投影堆疊的底層視為「原版的投影」，只有 push 過才用腳本的投影，所以這些改動被忽略：GUI 以世界的透視投影繪製並被視錐剔除。
   修正（`LegacyGL#touchProjectionBase`／`customProjection`）：在底層投影上做的矩陣操作讓底層成為腳本的投影（非載入類操作先取原版投影當底，同 1.12 乘在目前投影上），直到載回與原版相同的矩陣或 legacy 區段結束；原本判斷「`PROJECTION.size() > 1`」的地方（投影、modelview 疊加、Iris、視錐剔除、batch／快速路徑、錄製、GL_SELECT）改用 `customProjection()`。有 push 的既有用法（模型選擇畫面預覽等）不變。
   同一個 GUI 還有兩處：（a）`glDisable(GL_FOG)` 被忽略（`LegacyGL` 把 GL_FOG 當成「由 shader 處理」），GUI 在眼座標 z=-1001，整個被霧蓋成天空色——
   修正：`State#fog`（glEnable／glDisable／glIsEnabled，屬於 attrib 狀態、可錄進 display list），關閉時 `legacy_gl` 的 LegacyFlags bit6 不套霧；每個 legacy 區段開始時回到開啟（1.12 原版每個世界 pass 都重開霧）；`ListCompiler` 不再把 GL_FOG 當成無作用而丟掉。
   （b）文字（`FontRenderer` 經 1.20 Font）照舊用原版的投影與 modelview，畫在 GUI 後面被深度擋掉——修正：程式自己的投影生效時，文字用同一組投影與 legacy modelview（1.12 的 FontRenderer 就是用目前的 GL 矩陣）。
3. **legacy 貼圖矩陣完全沒有作用**：`legacy_gl` 的 `TextureMat` uniform 與原版 `TEXTURE_MATRIX` 同名，`draw()` 先寫入 legacy 貼圖矩陣，`drawBound()` 又以 RenderSystem 的（單位矩陣）覆蓋。
   影響所有 `glMatrixMode(GL_TEXTURE)`（`GLHelper.preMoveTexUV` 的貼圖捲動、SRBX GUI 以貼圖矩陣縮放的圖示與 GUI 底圖：工具輪的圖示都變成單色方塊）。修正：legacy_gl 的 draw 以 legacy 貼圖矩陣上傳（`LegacyGL#drawBound`）。
4. **工具車每 tick 一行伺服器 ERROR**「Invalid entity rotation: NaN, discarding.」（每個放著的工具 20 行／秒）：工具車 maxSpeed 0，`EntityVehicle#updateMotion` 的 `speed / maxSpeed` = 0/0。
   1.12 存成 NaN（送給客戶端時變 0，工具腳本又設回 0）；1.20 的 setYRot 拒絕並記錄。修正：轉向量不是有限值時不轉（＝1.20 拒絕後的結果，但不記錄），`EntityVehicle#updateMotion`。
5. **NGTO Builder 2 旋轉／放置 NGTO 一律例外**（ライン設置、プロップ設置、プロップ配列、草木ブラシ、ワイヤー設置都生成不了；伺服器與客戶端每幀「instanceof must be called with a javascript or java object」）：
   `lib_RotatableBlockObject`／`lib_BlockBuilder` 依 `instanceof BlockStairs/BlockDoor/BlockFenceGate/BlockLog/BlockLadder/BlockButton/BlockDoublePlant` 轉 metadata，這些 1.12 類別沒有別名；v1 プロップ設置「BlockStairs is not defined」。
   修正（`LegacyBlockMappings`）：別名到 1.20 的 StairBlock／DoorBlock／FenceGateBlock／LadderBlock／ButtonBlock／DoublePlantBlock（1.12 類別的方塊＝這些 1.20 類別的方塊）；
   1.12 `BlockLog` 只有 log／log2，1.20 的原木與乾草塊、石英柱、紫珀柱、骨塊同為 RotatedPillarBlock，所以用標記類別 `LegacyInstanceof.BlockLog`，判斷以舊方塊名（石英柱等若被當成原木，旋轉會改壞 metadata）。
   新的 `LegacyInstanceof`（Nashorn：`NashornInstanceofMixin` 攔 `ScriptRuntime.INSTANCEOF`；sai：`SaiCompat.LegacyJavaClass#hasInstance`）：標記類別用自己的判斷；`LegacyBlock`（Blocks.xxx、getBlock() 給的 1.12 方塊）以其 1.20 方塊判斷 `instanceof 方塊類別／Minecraft 介面`，`Blocks.oak_stairs instanceof BlockStairs`、`Blocks.chest instanceof ITileEntityProvider` 與 1.12 相同。
6. **NGTO 放的方塊朝向全部變成預設**：腳本以 `BlockUtil.setBlock(world, x, y, z, block, meta)` 放置；`BlockUtil.getStateFromMeta` 對原版方塊忽略 meta（`getMetadata` 卻回 1.12 meta，兩者不對稱），旋轉過的樓梯、橫放的原木、門的上下半都放成預設狀態。
   修正：原版方塊取該 1.12 meta 的展平狀態（與 `BlockSet#toBlockState` 原本的規則相同：結果須是同一個方塊，否則預設狀態；white_wool＋meta 5 仍是白羊毛），`BlockSet#toBlockState` 改呼叫它。
7. **腳本的 1.12 方塊（LegacyBlock）不能傳給 Java 的 Block 參數**：地面設置、山脈生成「Cannot cast LegacyBlocks$LegacyBlock to Block」（`new BlockSet(Blocks.stone, 0)`）；SRB3 的 I（軌道下放 `Blocks.wool`）在伺服器腳本例外、軌道也不生成；600VsBlockSetter 的 `BlockUtil.setBlock(…, Block.getBlockById(id), …)` 同樣。
   修正：`BlockSet` 與 `BlockUtil.setBlock` 加 LegacyBlock 多載（取該方塊與 meta 的確切狀態，＝1.12 getStateFromMeta）。
8. **腳本的 `BlockUtil.getBlock` 與 `Blocks.air` 不相等**：它回 1.20 方塊，`World.getBlock`／`IBlockState.getBlock`／`Blocks.xxx` 卻是 LegacyBlock，`getBlock(..) === Blocks.air` 永遠為假：積雪ブラシ找地面、草木ブラシ「地面不是草／土」、只放空氣的判斷都錯。
   修正：腳本呼叫的 `BlockUtil.getBlock` 回同一種方塊物件（`LegacyBlocks.legacyBlockOrModern`，舊成員表的靜態方法）。
9. **Forge 的 `Block#isLeaves(state, world, pos)`、`Block#canPlaceBlockAt(world, pos)`**（積雪ブラシ）缺少：isLeaves＝葉子標籤（1.12 Material.LEAVES 的方塊）；canPlaceBlockAt＝1.20 canSurvive＋該格可被取代（1.12 預設只看可取代；雪等覆寫只看下方——積雪ブラシ只在空氣格呼叫，結果相同）。

### 不是問題（與 1.12 相同）
- SRBX 在 AppleExtended 路徑照 AE 的自動分段：跨區塊的軌道成為多個 section core（nosplit 修改只作用在 KaizPatchX 路徑，讀我檔已說明）。
- NGTO ライン／プロップ以選到的地面方塊那一格為基準（第一層取代地面）；v1 ライン／ワイヤー手持 NGTO／電線時右鍵被忽略（`ignoreItemList`），要先空手選點再換手持物。
- 計測的 Enter（マーカー確定）會在現地留下計測用的車實體。
- SRB3 用沒有 NBT 的軌道物品時，客戶端腳本第一幀「NBTTagCompound is not defined」（客戶端腳本沒有 import，1.12 相同；伺服器腳本補上 NBT 後就沒有）。

### 結果（run_srb：只放這 4 個包；`-PrtmTraintest -PrtmEntitytest -PrtmEntitytestOnly=srb3,srbx,ngto` 一次串接）
- entitytest 167 PASS／0 FAIL（srb3 12、srbx 66、ngto 89）；ScriptSelfTest 36 OK＋SAI 48 OK、0 ERR（新增 Class.forName、1.12 方塊類別 instanceof／BlockSet／getStateFromMeta／isLeaves 兩個案例，Nashorn 與 sai 結果相同）。
- 修正前（同一組測試）：SRBX 每個建立請求 `create_failed`（9 種工具全滅）；NGTO 2 ライン／プロップ／配列／草木／積雪／ワイヤー／地面設置全部 0 方塊並每幀報錯；v1 プロップ「BlockStairs is not defined」；
  放置的方塊朝向全是預設；SRBX 工具 GUI 不見、工具輪圖示是單色方塊；工具每 tick 一行 NaN ERROR。
- traintest 截圖與修正前相同（貼圖矩陣、霧、投影的修改不影響一般繪製）；日誌沒有 GL 錯誤、沒有逐幀錯誤，腳本錯誤只有 selftest 故意的 `bad`。
- `:fabric:build :forge:build` 成功（正式 jar 沒有引用開發用類別）；遊戲內測試只在 Fabric 上跑。

### 沒有測到／不確定
- 與 1.12 AE 實機逐畫面比對沒有做（RenderBench 的 AE 環境是量測用，沒有操作工具的驅動）；SRBX GUI 現在畫得出來（工具輪圖示與文字、上方工具列、右側狀態欄），但配色與位置只對照了腳本程式碼。
- ビーム設置／架線設置（v2）與 v1 架線設置只測了啟動與選點（需要支柱或軌道才能生成）；SRBX 的 N 鍵原生位置吸附、渡り線的各模式、カント整形實際寫入的 cant 值沒有逐一驗證（只看結果 `ok`／`undo_ok`）。
- `ListMergeSelfTest`（display list 合併，含 GL_TEXTURE 模式的矩陣操作）沒有重跑：它需要 TK5000 的模型包，這次的包組沒有；合併本身會追蹤矩陣模式（非 modelview 的操作不併入幾何）。
- 多人（專用伺服器＋客戶端）沒有跑；工具的資料都經 DataMap 同步，與單人走同一條路，但沒有實測。
- `canPlaceBlockAt` 的 1.20 對應多檢查了「該格可被取代」：1.12 的雪等方塊只看下方。積雪ブラシ只在空氣格呼叫，結果相同；其他腳本在非空氣格呼叫時可能不同。
- `BlockLog` 只認 1.12 的 log／log2：1.20 才有的原木（櫻花、紅樹林、去皮原木…）不算原木，NGTO 旋轉時不換軸（1.12 沒有這些方塊，所以沒有對照）。

## MCTE 縮小方塊：物品顯示位置與縮小方塊內的光照（2026-12-01）
### 問題 1：沒有 NBT 的縮小方塊（「缺模型」石頭）偏離物品格中心
- 原因：`RenderItemMiniature#render` 用 1.20 方塊渲染器（`renderSingleBlock`）畫 1.12 `renderBlockBrightness(STONE)` 的石頭，
  少了 1.12 `BlockModelRenderer#renderModelBrightness` 內部的 `rotate(90, Y)`。方塊中心在顯示座標 (-0.5, -0.425, -0.5)，1.12 是 (-0.5, -0.425, +0.5)；
  經 GUI 的 225° 旋轉後，1.12 的偏移只落在視線方向（看起來置中），移植版則向右約 7 px、向下約 4 px（16 px 一格），壓到格子框線。
  手持（左右手）、第三人稱、掉落物、物品展示框、頭／胸穿戴都偏同樣的 0.5 格。有 NBT 的縮小方塊（含偏移／縮放）與 1.12 一致，沒有問題。
- 修正：回到 1.12 的流程，在 `renderItem(item, type)` 的 LegacyGL 區段內呼叫 `LegacyBlockRenderer.renderBlockBrightness(STONE, 玩家亮度)`
  （已含 90° 旋轉；亮度 = 1.12 `Entity#getBrightness`：玩家眼睛位置的光）。胸部穿戴沒有 NBT 的縮小方塊時 1.12 也畫石頭，移植版原本跳過，一併恢復。
### 問題 1b：LegacyGL 在 GUI 物品圖示中的法線（光照上下顛倒）
- 原因：`GuiGraphics#renderItem` 以 `mulPoseMatrix(scaling(1, -1, 1))` 翻轉 y，只改 pose、不改法線矩陣，`Lighting#setupFor3DItems` 的燈光方向是配合
  那個法線矩陣設的；LegacyGL 一律由 pose 取法線矩陣（含翻轉），所以 GUI 中用 LegacyGL 畫的物品（縮小方塊、`ItemRenderHandler` 的物品如裝飾方塊）
  頂面變暗、底面變亮。改用 LegacyGL 畫石頭後這個差異才在縮小方塊上看得出來。
- 修正：`LegacyGL.begin(pose, vanillaNormal)` 記下「原版法線矩陣 × pose 法線矩陣的反矩陣」，各繪製路徑與給原版渲染器的 PoseStack
  （`LegacyGL.normalMatrix`：`draw`、批次／快速路徑、`LegacyVanillaBridge`、`NGTObjectRenderer`）都套用；物品渲染器傳入 `poseStack.last().normal()`。
  其他區段（方塊實體、實體）pose 與法線一致，修正矩陣為單位矩陣，結果不變。
### 問題 2：縮小方塊內的光照
- 已修正：1.12 `NGTWorld#getLightValue` 以 `posY < 0` 判斷「沒有世界座標」（模型、物品：兩參數建構子傳 -1），此時整個假世界亮度 15。
  1.12 世界從 y 0 開始，所以放置的縮小方塊／移動機械永遠不會符合；1.20 世界往下到 -64，放在 y < 0 的縮小方塊被當成模型，
  遮蔽處（洞穴、室內）一律全亮。改為 `noWorldPos`：兩參數建構子為 true，有座標時為「低於世界最低高度」。
- 縮小方塊內的方塊實體查錯世界（使用者決定 2026-12-01：選項 B，含一項經使用者同意、偏離 1.12 的地方）：
  - 原因：1.12 縮小方塊內方塊實體的 `getWorld()` 是假世界（NGTWorld）；移植版的 NGTWorld 不是 `Level`，它們的 level 是真實客戶端世界，
    光照與連接查詢落在真實世界「縮小方塊內局部座標」（世界原點附近）。鐵軌（`RailPartsRendererBase#getWorldBrightness`）查到未載入的區塊 → 亮度 0 → 全黑；
    號誌底座方塊（`RenderSignal#renderBaseBlock`）、電線桿連接（`RenderConnectablePole.js` 的 `BlockLinePole.isConnected(world, …)`）也查錯世界。
  - 修正（依 1.12）：`tw.com.c_trec.rtmr.ngtlib.world.FakeWorldClientLevel`——NGTWorld 的客戶端 `Level` 視圖（`ClientLevel` 子類別，
    以 Unsafe 建立，同 `MiniatureServerLevel`）：方塊、方塊實體、光照（1.12 NGTWorld 規則：`getBrightness`／`getRawBrightness`／
    `getMaxLocalRawBrightness`）、`isLoaded`（1.12 `isBlockLoaded` = 結構內）來自假世界；時間、維度、登錄表、光照引擎來自真實世界；聲音、粒子、事件、實體為空。
    `NGTWorld#getTileEntityLevel` 在客戶端回傳這個視圖（由 NGTLib 客戶端初始化設定 `NGTWorld.clientLevelView`，common 類別不直接引用客戶端類別），
    `MCTEWorld` 在伺服器仍用 `MiniatureServerLevel`。鐵軌亮度的「位置已載入」判斷遇到視圖時用 1.12 `isBlockLoaded`（`FakeWorldLevel#isFakeBlockLoaded`）。
    `Level#isClientSide`／`random` 以 `LevelRandomAccessor` 設定。
  - **偏離 1.12（使用者同意）**：`NGTObjectRenderer#renderTileEntities` 在每個方塊實體前後 `LegacyGL.pushAttrib`／`popAttrib`，每個都從呼叫者設定的
    GL 狀態（光照圖座標、光照、顏色）開始。1.12 依序直接畫，鐵軌渲染留下最後一段的亮度（超出縮小方塊範圍 → 0），之後畫的電線桿、號誌柱變黑。
  - 另外與 1.12 不同（既有的 K 行為，未改）：鐵軌超出縮小方塊範圍的那一段沿用前一段的亮度（移植版的 K 規則），1.12 該段為黑色。
### 測試
- `./gradlew :fabric:runClient -PrtmMinirendertest`（新，`common/src/dev`；只用內建模型，不需要包）：4×4×4 場景（鐵軌、3color 號誌、電線桿、日光燈、轉轍器、
  玻璃／金塊／樓梯）做成 0.25 與 1.0 的縮小方塊；放置、展示框、掉落物、雙手、頭／胸、物品欄；截圖 `docs/minirender_*.png`（修正前 `docs/minirender_before/`）。
  檢查：無 NBT 石頭與石頭方塊圖示的平均 RGB 差（< 20；修正後 5.7）、y -63 暗處縮小方塊的遮蔽方塊取得世界光（修正前 15）、無座標假世界仍為 15、縮小方塊內 14 個方塊實體的 level 都是假世界視圖、鐵軌核心的光照來自假世界（非 0）。
- 1.12.2 對照：RTM_RenderBench 的 AppleExtended perf-baseline 複本（scratchpad）加同場景 harness `MiniRender1122`（`-Drtm.minirender=true`，超平坦新世界）。

## 光影（Iris／Oculus）下的方塊實體繪製（2026-12-01）
### 量測條件（使用者決定 2026-12-01：之後的效能測試一律視距與模擬距離 32）
- RenderBench（`RTM_RenderBench/run_1201dev.sh`，`-Drtm.bench.rd` 預設改為 32，新增 `-Drtm.bench.sd`＝模擬距離，預設同視距；HighPolyBench 同）。
  1920×1080、Complementary Reimagined r5.7.1 預設設定；Fabric：Iris 1.7.6＋Sodium 0.5.13（mc1.20.1）；Forge：Oculus 1.8.0＋Embeddium 0.3.31。
- 修正前，同條件光影開／關（Fabric）：響站 43 → 135 fps，RTM CPU 18.3 → 5.6 ms。方塊實體的呼叫次數兩邊相同（Complementary 的
  `shadowBlockEntities=false`，陰影 pass 不畫方塊實體），光影包本身只多約 3 ms；差距在 RTM 走 Iris 程式的繪製路徑。
- JFR（正式量測區段）：每個方塊實體一次 `ExtendedShader.apply`／`clear`（`glBindFramebuffer` 兩次，單獨約 11%）；`NGTTessellator`
  的即時幾何每幀細分＋Iris 擴充頂點格式（逐頂點切線）重建與上傳（鐵路標誌每幀 1.5 ms，光影關閉 0.43 ms）。
### 變更（都可用 `-Drtm.perf.<名稱>=false` 關閉；`RenderPerf`）
1. `iriscarry`：方塊實體 pass（`LevelRendererBlockEntityPassMixin`）中，一個 RTM 方塊實體區段結束時不 `clear` 它最後用的 Iris 程式
   （`LegacyGL#irisCarry`），下一個 RTM 方塊實體直接走 `drawIris` 的快速路徑（只上傳逐次的矩陣等）。任何不是 RTM 自己的 GlStateManager
   呼叫（`GlStateManagerBatchMixin` → `onExternalGl`，在該呼叫執行前）、其他種類的區段開始、下一個 draw 不是 Iris draw、方塊實體 pass
   結束時照舊 `clear`。`restoreVanillaState` 的原版預設狀態在保留期間以 RTM 自己的呼叫設定（不結束保留）。
2. `iristhrottle`：遠處軌道腳本降頻（`RailScriptThrottle`／`LegacyDrawRecorder`）在光影下也生效（之前一律每幀執行）。重播呼叫同一個
   `LegacyGL.draw`，所以同樣走 Iris 程式；陰影 pass 與主畫面的鏡頭矩陣不同時用既有的「鏡頭移動後」相對變換。
3. `iriscache`（`compat/RawMeshCache`）：光影下 `NGTTessellator#draw` 的輸入（原始頂點資料、屬性旗標、沒有法線時的目前法線）
   3 秒內第二次相同時，把建好的網格留成靜態網格（`Mesh#endStatic`），之後同一輸入直接畫它（同一個 `LegacyGL.draw`、同樣的 mesh flags、
   之後設定目前法線，與 `end()` 相同）。只出現一次的輸入（每幀變化的幾何）照舊即時建立；3 秒沒用到的釋放；最多 4096 筆。
4. `drawIris` 快速路徑：`ModelViewMatInverse`／`NormalMat` 依程式快取（不再每次以名稱查）；投影矩陣、ColorModulator、貼圖矩陣與第 0
   單元的貼圖和該程式上次的值相同時不再上傳／綁定（完整 apply 時記下；貼圖綁定以 `texEpoch` 判斷其間是否有其他綁定）。
### 結果（同一 session 交替，各 15 秒 ×2 輪平均；fps，括號內為 RTM CPU ms）
| 視點 | Fabric＋Iris 修正前 | Fabric＋Iris 修正後 | Forge＋Oculus 三項關閉 | Forge＋Oculus 修正後 |
|---|---|---|---|---|
| station_hibiki | 44.7 (17.8) | 77.1 (8.5) | 42.4 (18.5) | 77.9 (8.2) |
| mrt_viaduct_station | 78.4 (9.2) | 153.5 (3.3) | 76.9 (9.2) | 158.7 (3.2) |
| switch_depot | 96.3 (7.3) | 113.6 (5.8) | 87.4 (8.1) | 109.9 (5.9) |
| tra_catenary_signal | 75.8 (9.9) | 135.9 (4.2) | 64.0 (11.6) | 122.4 (4.4) |
| station_yuzumi | 106.1 (6.2) | 171.6 (2.8) | 90.6 (7.0) | 145.3 (3.1) |
| station_yuzumi_train | 91.1 (7.4) | 140.2 (3.8) | 86.3 (7.7) | 131.3 (3.8) |
| beitun_depot | 55.8 (13.8) | 86.4 (7.8) | 52.5 (14.5) | 80.5 (8.2) |
- Fabric「修正前」＝`opt-iriscarry` 那一輪（`iristhrottle`／`iriscache` 尚未加入）；各項單獨：`iriscarry` 為主要成效；`iristhrottle`
  只有 beitun_depot +4%（道岔的成本在每幀約 5000 次繪製本身，不在腳本）；`iriscache` tra_catenary_signal +52%、station_yuzumi +20%、
  station_hibiki +12%（鐵路標誌 1.75 → 0.14 ms）。
- 畫面：每個 A/B 的兩張截圖逐像素比對，差 > 24 色階的像素 ≤ 0.25%、平均差 0.3–1.0，散佈於整個畫面（原版地形、樹葉；光影每幀的時間性
  雜訊），沒有集中在 RTM 物件。
- 剩下的成本：Iris 程式每次 `glDrawElements` 的驅動成本（JFR 約 9%）；光影關閉時同狀態的繪製會合併成少數 indirect 呼叫，Iris 程式不能
  合併，要再降需減少繪製次數。
### 測試環境
- Fabric：Iris／Sodium jar 放進 run/mods（平常不放：`run/_iris_test_jars/` 保存），光影包在 run/shaderpacks，run/config/iris.properties。
- Forge（新，開發用）：`-PrtmForgeDevMods="<oculus.jar>;<embeddium.jar>"`（Loom 重新映射，`modLocalRuntime`）＋
  `-PrtmForgeDevLibs="<jcpp-1.4.14-gamelib.jar>"`：Oculus 自己在執行時載入 `META-INF/jars/jcpp`，開發環境不會，需另外放上 classpath，
  且 manifest 要加 `FMLModType: GAMELIBRARY`（否則遊戲層看不到）；run/config/oculus.properties。不是建置的依賴，正式 jar 不含。
- 未測：其他光影包（BSL 等、`shadowBlockEntities=true` 的包：陰影 pass 也畫方塊實體）、遊戲中切換光影包、多人。

## 大量列車的繪製（使用者決定 2026-12-01：A1＋A3、C1、B2、C2、C3、動畫平滑；B1 不做；A2 未決定）
### 起因與量測（RD／SD 32，`HighPolyBench`，平坦世界）
- 朋友實機（診斷版 `diag/perf-log` 的 `logs/rtmr-perf.log`）：北屯機廠＋34 節 Meridian 包中捷（`Taiwan_Taichung_Green_No00`），
  Haswell 4 執行緒、GTX 1660 SUPER、Sodium＋Iris、4 GB heap：不開光影約 14 fps（RTM 47–53 ms：列車 36–42 ms＝每節約 1.1 ms，
  道岔 23 個約 8 ms，腳本 41–47 ms／約 420 次呼叫），開光影約 6 fps（列車每節畫 3 次，腳本約 100 ms，合併為 0）。
- 本機同款 34 節：110 fps、RTM 7.3 ms（每節約 0.2 ms）；朋友那台約慢 5 倍，主因 CPU，不是車款。
- 本機其他（Sodium）：500系 8 節 RTM 4.1 ms（腳本 4.1 ms／166 次）、32 節 17–23 ms（腳本 18.4 ms）、E001 10 節 0.6 ms；
  500系＋Iris：腳本 8.0 ms／267 次（陰影 pass 再跑一次）。JFR：列車時間幾乎全在腳本本身的 JS（Nashorn 產生的類別在 JFR 中看不到）、
  其次腳本寫 DataMap（送封包）與 callList；RTM 的呼叫開銷（`invokeFunction`→`callMember`）不到 render thread 的 1%（→ B1 不做）。
- 標準中捷包（`Taiwan_TaichungMRT_Green`）：車體有光照漸層（lightmap texgen）的 draw 全部不走快速路徑（每幀約 1800 個），
  每節車區段結束就 flush（十幾個，不到門檻 16），GL 呼叫＝draw 數（→ C2）。

### A1＋A3：列車車體的錄製重播（`tw.com.c_trec.rtmr.render.VehicleRenderCache`，rtm.cfg `Render/vehicleRenderReplay`，預設開）
- 單位：`RenderVehicleBase#renderBody` 的一次 `modelObj.renderWithTexture`（一個 RenderPass 的全部材質＝腳本每材質一次）。
  以 `LegacyDrawRecorder` 錄製（新的「車輛模式」：光照漸層平面與點光源位置是車輛 renderer 依當下相機算好的，不進紀錄，腳本不得改動，
  重播時沿用當下的值；`State#sameExceptEye`／`setExceptEye`）。腳本的即時幾何（`NGTTessellator`，中捷車內時鐘等）在錄製中改走
  `RawMeshCache` 的靜態網格（第一次就建；紀錄持有 entry，重播時 `touch`），靜態網格改放共用 arena（可合併）。
- A1：連續 2 次執行錄到的內容相同（`LegacyDrawRecorder#sameOutput`：網格、旗標、狀態、貼圖矩陣、相對起始矩陣的 modelview〔同起始矩陣時
  逐 bit，否則 1e-4〕、結束狀態）、簽章不變（模型組、DataMap 版本〔新增 `DataMap#version`，值真的改變才加〕、車門／集電弓／座椅／
  方向幕／車輪、速度、燈、乘客、顏色）、靜止（速度 0、位置與角度不變、動畫值未變），且上次執行未超過重新確認間隔 → 重播；
  否則執行並重新比對。腳本執行中改變 DataMap 值（`DataMap#changedWhileCapturing`）的不重播。
- 重新確認間隔（使用者決定 2026-12-01，朋友 diag2：每幀約 6 次確認、約 5 ms）：從 1 秒（`recheckMs`）開始，每次確認結果仍相同就加倍，
  最長 8 秒（`maxRecheckMs`，`-Drtm.perf.trainreplay.recheck`／`.maxrecheck`）；確認時輸出不同、或簽章改變，回到 1 秒。
  簽章改變（車門、燈、資料等）照舊立即重跑，與間隔無關。
- A3：光影包使用中，同一幀的陰影 pass 與主 pass 共用一次執行（另一個 pass 這一幀錄的紀錄，簽章相同即重播）。
- 退讓：靜止但一直不穩定（輸出改變或寫 DataMap）連續 4 次 → 5 秒不錄製（500系 這類每幀寫入會變動 DataMap 的腳本：開關前後相同）；
  錄製失敗連續 3 次 → 10 秒；行駛中且無光影 → 不錄製。
- 與 1.12 的差異（使用者已接受）：重播中的車不呼叫腳本，腳本自己的狀態（`renderer.setData`、全域變數）更新頻率降低（穩定時最長 8 秒一次）。

### C1：列車區段在實體迴圈內延續（`RenderPerf.vehiclecarry`）
- `LevelRendererBlockEntityPassMixin` 在 `"entities"` 開始標記實體迴圈（`LegacyGL#beginEntityPass`），迴圈結束（endLastBatch 前、
  `"blockentities"`、renderLevel 結尾）結束；`RenderVehicleBase` 的主 pass 區段改用 `begin(pose, true)`。迴圈內車輛區段比照方塊實體：
  光影下延續 Iris 程式（iriscarry），無光影時延續不透明的合併 draw（crossbatch）。任何非 RTM 的 GL 呼叫照舊結束延續。

### C2：光照漸層／點光源的 draw 走快速路徑與合併（`RenderPerf.texgenfast`）
- 快速路徑記下完整繪製時的漸層表與點光源（`fastLightingEqual`），相同才走；漸層平面是每個 draw 的物件空間值（`Mᵀ·p_eye`），
  快速路徑自己算並上傳（`FAST_GS／FAST_GT`）。合併紀錄 128 → 160 bytes（多 genS／genT），雙胞胎著色器改由紀錄讀取，
  逐一畫／MDI／instanced／multi draw 四種畫法與重播的 `appendLikeTail` 都帶上。

### B2：DataMap 的重複送出（`DataMap#set`，client）
- 有同步旗標的寫入，新值等於本地值、也等於這個 DataMap 上次送出的值時不再送（伺服器已有）。其餘照舊（含送出中尚未回傳、
  伺服器或其他人改過的情況）。

### C3：空的 display list（`LegacyGL#callList`）直接返回。
- `Parts.render` 前後的 `glShadeModel` 照舊（1.12 的副作用）。

### 動畫平滑（`tw.com.c_trec.rtmr.render.AnimSmoothing`，rtm.cfg `Render/smoothVehicleAnimation`，預設開；使用者決定）
- 車門 `doorMoveL/R`、集電弓 `pantograph_F/B`、車輪 `wheelRotationR/L`、座椅 `seatRotation`、方向幕 `rollsignAnimation` 每 tick
  才前進一步，腳本照原值畫 → 動畫每秒只有 20 格。現在每個 client tick 前記下前一個值（`captureAnimationPrev`），
  `GameRenderer#render` 期間（含光影的陰影 pass）在 render thread 上依該幀 partial tick 內插；其他執行緒與 tick 中照舊整數。
- 腳本讀 `entity.doorMoveL` 等時拿到內插值：新增同名 bean getter（Nashorn 優先用 getter 而非同名欄位）；`getSeatRotation`／
  `getRollsignAnimation` 原本就是 getter，改為內插；`VehiclePartsRenderer#getDoorMovement` 等輔助方法也改用 getter。
  端點（0／60 等）仍為精確整數；已安裝追加包的腳本只以 `== 0`／`!= 0` 判斷，行為相同（掃描開發環境的 56 個包）。
  動畫進行中的車視為「行駛中」，不會被 A1 重播。guitest 新增兩項檢查。

### 近距離道岔的錄製重播（`RailScriptThrottle#nearReplay`，rtm.cfg `Render/nearRailScriptReplay`，預設開；使用者決定 2026-12-01）
- 起因：朋友 diag2（RD 16、換了位置）道岔核心 23 個每幀 13–18 ms，是 RTM 裡最大的一項；`distantRailScriptNear`（64 格）以內的
  道岔原本每幀執行腳本，不受遠處降頻影響。
- 64 格以內的核心改比照列車 A1：每次執行都錄製（同 `LegacyDrawRecorder`，與遠處相同的非車輛模式），每條軌道連續
  `NEAR_STABLE`（2）次輸出相同（`sameOutput`）且分岐狀態不變才重播。分岐轉換或移動（`Point#getMovement`）時當幀立即執行，
  其餘至少每 `nearRecheckMs`（1000 ms，`-Drtm.perf.railthrottle.nearrecheck`）執行一次。近處的執行不計入遠處的每幀時間預算。
- 自己會動畫的腳本（輸出一直改變）或執行中寫 DataMap 值的腳本：分岐靜止時連續不同 4 次（×軌道數）→ 5 秒照舊每幀執行，不錄製。
- 與 1.12 的差異（使用者已接受）：亮度變化等最多晚 1 秒顯示；腳本自己的狀態更新頻率降低。關閉＝之前的行為（近處每幀執行）。
- 切換：`-Drtm.perf.railnear=false`，RenderPerf 名稱 `railnear`；統計 `RailScriptThrottle#stats` 的 `near(plain/run/replay)`。
- railtest：近處道岔轉換後仍是當幀顯示（延遲 0 ms）；靜止時重播與每幀執行的截圖比較，道岔本身 0 差異（場景的草地在任兩張截圖間
  都有 ±1 色階的雜訊，另計）。
- RenderBench（RD／SD 32，`opt` 對 `opt-railnear`，各 10 秒 × 2 輪，fps 與 RTM CPU ms 兩輪平均）：switch_depot 92.7／4.13 → 106.7／3.34
  （+15%，近處軌道腳本 2.67 → 1.95 ms）；station_hibiki 65.1／7.63 → 69.8／6.82；其餘 5 個視點在雜訊範圍內。截圖：差異只有 ±1–3 色階、
  散在路燈光束與遠景（兩種模式交替本來就有），道岔本身相同。

### 光影下列車 draw 的合併（評估後未做，2026-12-01）
- 構想：不改 Iris 的著色器，重播時把連續、modelview／狀態／貼圖矩陣都相同的 draw 合成一次 multi draw。
- 量測（Meridian 中捷 34 節，Iris＋Complementary，北屯視點）：每幀約 2850 個列車 draw，其中與前一個 draw 矩陣和狀態都相同、
  理論上可合併的只有約 276 個（約 10%）；且光影下網格以 Iris 的擴充頂點格式建立，不在共用 arena（各自一個 VAO），
  要合併還得先讓 arena 收 Iris 格式。效益太小，程式已移除。真正減少 draw 需要每個 draw 的矩陣由著色器讀取（改寫 Iris 產生的程式），
  或降低每個 Iris draw 的 CPU 成本，另行評估。

### 結果（本機 RTX 3070 Ti、i7-13700K，RD／SD 32，各模式 6 秒 × 2 輪）
| | 全開 | 關錄製重播 | 關 C1 | 都關（＝0.3.2） |
|---|---|---|---|---|
| Meridian 中捷 34 節，Sodium | 395–409 fps／RTM 1.4 ms | 107–111／7.2–7.6 | 372–403／1.4 | — |
| 同上，Iris＋Complementary | 86.2／3.51 | 54.3／13.4 | 80.4／3.82 | 51.0／14.4 |
- 列車部分截圖：開關錄製重播 0 差異（只有遠方原版村莊 ±1，同模式兩次也有）。
- C2（標準中捷 34 節，關重播比較 C2 開／關）：GL 呼叫 1564 → 920–1289，fps 約 +2%（繪製路徑本來就小）。
- 500系 32 節：錄製重播開關相同（退讓後）；B2 使 RTM 約 −8～10%（與 B2 前的另一次 session 比較）。
- 一般場景 7 個視點（`RenderBench`，`opt` 對 `opt-trainreplay+vehiclecarry`）：方塊實體部分無退步；yuzumi_train（有列車）
  RTM 3.55 → 2.96 ms；截圖 5 個視點 0 像素，hibiki 3 px／viaduct 12 px（≤3 級，畫面右緣的既有雜訊）。

## 光影（Iris／Oculus）PBR：追加包貼圖的 `_n`／`_s`（2026-12-01，使用者回報）
- 原因：(1) Iris 只為「類別完全相同」的 `SimpleTexture`／`TextureAtlas` 載入 PBR，RTM 的追加包貼圖是 `AsyncPackTexture`（非同步載入），
  而且它的 GL id 在背景上傳完成後才換上，Iris 的 TextureTracker 不知道；(2) `LegacyGL#drawIris` 的快速路徑換貼圖時只重綁單元 0，
  法線／高光取樣器只有完整 apply 才會換。
- 修正（`compat.IrisPbr`，反射＋動態代理，不需編譯期依賴）：向 `PBRTextureLoaderRegistry` 登記 `AsyncPackTexture` 的載入器
  （同 SimplePBRLoader：`<路徑>_n.png`／`_s.png`）；上傳完成時 `TextureTracker#trackTexture`；快速路徑在換貼圖且 pipeline 的
  current normal／specular 不同時改走完整 apply。`-Drtm.iris.nopbr=true` 回到修正前，`-Drtm.iris.pbrlog=true` 記錄每次查找。
- 驗證：500系 的 `_s`（`500_exterior_s.png` 等）被 Iris 載入；Complementary seuspbr／labPBR 模式下車體材質隨之改變（seuspbr 把該包
  B 通道當發光，車體變白——包的貼圖格式與光影設定的問題，不是錯誤）；預設 Integrated PBR+ 不讀資源包 PBR，畫面不變。

## 追加包管理畫面：搜尋框、標籤與捲軸（2026-12-02，使用者要求）
- 搜尋框（`PackManagerScreen#search`）：在四個按鈕正上方，左右邊緣與按鈕列對齊（EditBox 的外框畫在邊界外 1 px）；
  同時過濾左右清單（顯示名稱或檔名，不分大小寫），重新 init 時保留內容。清單高度因此少一列（1080p 自動縮放：5 → 4 列）。
- 搜尋中上下移動：越過被過濾掉的包，移到相鄰可見包的另一側（`shownNeighbor`），被過濾的包彼此順序不變。
- `[1.12]`／`[KaizPatchX]` 標籤與包名的右端改在捲軸左方 2 px（`PackList#textRight`，沒有捲軸時也保留），點擊範圍同步。
- 語系鍵 `rtm.packmgr.search`（四語）。`-PrtmPackmgrtest` 59 PASS／0 FAIL。

## 鏡頭移動時道岔重播全部被拒絕（2026-12-02，朋友 diag4 紀錄）
- 現象：近處道岔的重播（`nearRailScriptReplay`）在鏡頭移動時幾乎全部被拒絕（REFUSED[0]，重播前狀態不同），每幀退回執行腳本；
  本機沒有列車的場景重現不了。diag4 的欄位差異幾乎只有 `eye`（以眼座標存的光照資料），少數另有 `lightTable`。
- 原因：列車繪製留下的、已經不起作用的眼座標資料被帶進後面的方塊實體：
  1. 車內燈（`RenderUtil#enableCustomLighting`）關掉後，點光源位置 `pointPos` 仍留在 `LegacyGL.state`；
  2. 列車光照漸層結束後，texgen 平面 `lightGenS/T` 與資料表仍留著。
  兩者都以眼座標存放，鏡頭一動就變，道岔重播比對的「重播前狀態」永遠不相等。
- 修正（根本原因）：
  - `LegacyGL.begin`（beginDepth 1，點光源全部重設為關閉之處）把 `pointPos`／`pointSpec` 清為 0。所有呼叫者都先設位置再開燈。
  - `LegacyGL.endLightmapTexGen`：光照漸層結束（非 GLHelper 暫停）時關 texgen 並清平面與資料表；只有 RTM 的列車繪製會打開 texgen，
    且一定經過 `lightmapTexGenTable`／`lightmapTexGenPlane` 重設。`RenderVehicleBase`（兩處）、`LegacyTranslucentPass` 改用它。
- 重現與量測（`RenderBench` 新增 `-Drtm.bench.sway=<格>` 鏡頭左右擺動，視點新增 `trainsnear <模型> <半徑> <數量>` 在附近直線軌道上放車）：
  北屯機廠道岔區、23 節 Taiwan_Taichung_Green_No00、擺動 6 格、RD／SD 32：拒絕 19177 → 13（整段），每幀道岔重播 44 → 112，
  RTM CPU 5.37 → 3.88 ms，86 → 103 fps。只清漸層平面時拒絕數不變（主因是點光源位置）。
- 自我測試：traintest／signaltest 無 FAIL、docs 截圖逐位元組不變；railtest 的「far view … replayed vs run」兩項 FAIL 在修正前
  同樣出現（像素數每次不同，既有問題，與本修正無關）。

## 光影效能：主畫面剔除、重播烘焙、光影切換後網格重建（2026-12-02，朋友 diag5 紀錄，使用者決定）
- 背景：diag5 確認道岔重播拒絕已修好（走動時 0 次），無光影 24 → 39 fps；有光影 14 → 15 fps，瓶頸是 Iris 逐筆繪製
  （每幀約 1.3 萬次，每次上傳 ModelViewMat／逆矩陣／NormalMat 再 draw），道岔約 17–19 ms。
- **光影切換後網格格式（修正）**：Iris 使用光影包且要求擴充格式時，BufferBuilder 把 NEW_ENTITY 換成 `IrisVertexFormats.ENTITY`
  （切線、mc_midTexCoord、實體 ID；`MixinBufferBuilder#iris$extendFormat`）。RTM 的靜態網格保留建立當時的格式：開光影進遊戲後關掉，
  網格仍是 Iris 格式，arena 不收（`LegacyMeshArena.upload` 只收 NEW_ENTITY）→ 不能合併繪製（朋友紀錄 45 → 21–30 fps，arena 繪製
  12500 → 68）；反之關光影進遊戲後打開，網格缺光影包要的屬性（切線，法線／PBR 貼圖）。
  `LegacyGL#checkMeshFormat`（每個 level pass 開始，beginEntityPass／beginBlockEntityPass）比對 `IrisCompat#extendsEntityFormat`
  （isShaderPackInUse ＋ WorldRenderingSettings.shouldUseExtendedVertexFormat，反射），改變時與資源重載相同：`GLHelper.initGLList`
  （NGT 顯示清單、軌道、腳本清單重建）、`ModelListCache.clear`、`RawMeshCache.clear`、錄製 epoch++、`ReplayBake.freeAll`。
- **光影主畫面剔除**（`RenderPerf.iriscull`，rtm.cfg `Render/shaderPackViewCulling`，預設開）：原本視錐剔除只用在 legacy_gl。
  現在 Iris 程式也在主（gbuffers）pass 用同一個測試（drawIris 上傳的 ProjMat × TMP_MV），邊界放寬 5 %（光影包的 TAA 抖動）；
  影子 pass 照舊全畫（影子圖範圍與鏡頭方向無關，且光影包在影子頂點著色器扭曲座標），所以鏡頭後方物件的影子不會消失。
  被剔除的繪製不 clearIris（Iris 程式保持 apply 狀態）。Iris 格式網格原本沒有 bounds（`GpuMesh.boundsOf` 只認 NEW_ENTITY），
  改為接受第一個元素是 ELEMENT_POSITION 的格式。
- **重播烘焙**（`ReplayBake`，`RenderPerf.replaybake`，rtm.cfg `Render/bakeReplayedDraws`，預設開；使用者決定）：
  重播的紀錄（遠近道岔、停放列車）在第 2 次重播時，把「狀態／貼圖矩陣／mesh flags／頂點格式／圖元相同的連續繪製」合成一個網格：
  從 GPU 讀回各網格頂點（`GpuMesh#readVertices`：arena 範圍、Vb 用 `VertexBufferAccessor` 取 VBO），依各繪製相對起點的 modelview
  轉換位置；整段以「起點 × 第一筆的旋轉 B」畫，旋轉與 B 相同的繪製法線／切線位元組原封不動（光照不變），旋轉不同才轉換後重新量化。
  只烘焙剛體變換（正交、行列式 +1），其他照錄製畫。NEW_ENTITY 進 arena（可合併繪製），Iris 格式放自己的 VAO／VBO（`ReplayBake.OwnVb`）。
  - 沿用：紀錄被替換時（`LegacyDrawRecorder#supersede`，RailScriptThrottle／VehicleRenderCache），新紀錄的網格、flags、狀態、貼圖矩陣
    相同且相對 modelview 扣掉區塊偏移後在 1e-4 內就沿用烘焙（`sameBakeInput`，與烘焙當時的資料比，不會累積誤差）；否則釋放。
    軌道腳本先平移鏡頭相對偏移，相對 modelview 隨鏡頭移動（擺動 6 格時差到 7），所以烘焙記住自己的偏移（`Baked#ox`），
    重播時以「起點 × T(現在偏移 − 烘焙偏移) × B」畫。沒扣偏移前每秒重烘約 27 次、每幀多 2.5 ms，光影下反而變慢（76.8 → 67.8 fps）。
  - 每個 pass 烘焙時間上限 2 ms（`-Drtm.perf.replaybake.budgetMs`），總量上限 256 MB（`-Drtm.perf.replaybake.maxMB`）；
    被丟棄的紀錄由 WeakReference 佇列回收其網格。
  - 畫面：位置預先算好，捨入與 GPU 不同，railtest 近處道岔特寫有 2 個邊緣像素不同（最大 33 階）；與 `mergebake` 同類，使用者決定仍預設開。
    railtest 的「差一階」像素（數千～數萬）在關閉烘焙時同樣出現（草地光照，測試本身不穩定），與本功能無關。
- 量測（本機 RTX 3070 Ti，tcbench 北屯機廠 depot_sway，23 節列車，鏡頭擺動 6 格，RD／SD 32，`RenderBench` 模式）：

  | | 皆關 | 只剔除 | 只烘焙 | 皆開 |
  |---|---|---|---|---|
  | Complementary r5.7.1 fps | 70.5 | 78.5 | 77.0 | 99.4 |
  | RTM CPU (ms) | 8.82 | 7.88 | 5.87 | 4.97 |
  | Iris 繪製／幀 | 7200 | 6485 | 2639 | 2160 |

  無光影（無 Sodium）：烘焙 85.0 → 93.1 fps，arena 繪製 5984 → 2259／幀。開光影進遊戲後關掉：arena 繪製 2240／幀（與未開時相同）。
- `RenderBench` 新增：模式字尾 `#shaders`／`#noshaders`（IrisApi 設定切換光影，切換後等 8 s）、`-Drtm.bench.daytime`；
  BenchProf 記 irisCulled、meshFormatChanges、bake 統計（含 supersede 分類）。
- 自我測試：traintest、signaltest、culltest 全通過，docs 截圖逐位元組不變；railtest 見上。

## 設定開關：原本只能用 JVM 參數開的效能選項（2026-12-02，使用者要求）
- rtm.cfg Render 新增（RTM 設定畫面，四語說明）：`mergeTransformedListDraws`（`RenderPerf.mergebake`，預設關）、
  `groupBlockEntityDrawsByState`（`RenderPerf.crossgroup`，預設關）、`shaderPackViewCulling`（iriscull，預設開）、
  `bakeReplayedDraws`（replaybake，預設開）。`RenderConfig.apply` 套用；啟動時給的 `-Drtm.perf.*` 仍優先。
- mergebake 在清單編譯時決定，變更時 `LegacyGL#requestMeshRebuild`（下個 pass 開始重建，同光影切換）；
  replaybake 關閉時釋放所有烘焙。forceInstanced、rtm.iris.nopbr 等開發／除錯開關不放進設定。

## Blockbench 模型（.bbmodel）直接讀取（2026-12-04，使用者決定規格）
- 範圍（使用者決定）：v1 只做幾何與旋轉中心；動畫之後再說（已決定的只有「由 JS 逐部件套用」）；不做 bbmodel → OBJ 轉換工具。
  使用說明寫在 `docs/BBModel.md`。
- 載入：`modelFile` 為 `.bbmodel` 時走原本的 `ModelPackManager#loadModel0` → `ModelLoader`，產生
  `tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModel`（PolygonModel），之後的 `PackedGeometry.pack`、批次、烘焙、剔除照舊套用。
  fixRTM 的 `CachedPolygonModel` 不處理 bbmodel（直接解析，檔案本身就是 JSON）。
- 語意依 Blockbench 5.2.4 原始碼（app.asar 的 bundle.js）實作，不憑記憶：
  - 旋轉 ZYX（Rz·Ry·Rx），java_block 與 image 以外的格式群組變換逐層相乘（bone_rig）；
  - 方塊角點、膨脹、零厚度軸 +0.001、面角點表與 UV 旋轉、Box UV 版面（mirror 交換東西面，modded_entity 以外尺寸取整）、
    面向內縮 1/64 px（Blockbench 自己的繪製），`texture: null` 的面不畫；
  - 網格四邊形依 `getSortedVertices` 的順序切三角形，五點以上的面略過；
  - 單貼圖格式（modded_entity、skin、bedrock、bedrock_old）一律用預設貼圖，逐貼圖 uv_width／uv_height 只用於 free、
    optifine_entity、image；舊版格式的升級（< 4.5 的 shade:false → mirror、< 3.2 的群組 z 反向、無 model_format）。
- 部件：最內層群組名，根元素用自己的名字，同名群組合併；export 關閉的群組／元素、定位點、空物件略過。
- 方向：預設繞 Y 轉 180 度（Blockbench −Z 正面 → RTM +Z），16 px = 1 格，java_block 先水平移 −8；`ModelSource#bbmodelRotation`
  可覆寫（寫了就不自動轉）。不同旋轉是不同模型：快取鍵為 `檔名#bbrot:x,y,z`（`BBModel#loadKey`），`ModelPackManager` 拆開。
- 貼圖（`BBModelTextures`）：內嵌 PNG 以 SHA-1 註冊成 `rtm:bbmodel/<sha1>`，第一次 bind（`PackTextures#bindId`）時做成
  DynamicTexture；相同圖片共用。json `textures` 以貼圖名（可省 `.png`）或 `default` 覆寫，路徑留空只套用選項。
  沒有任何來源的貼圖若有面使用就警告一次，改用 `rtm:bbmodel/missing`（黑紫格子，不再讓 MC 去讀 `minecraft:` 目錄）；
  單貼圖格式裡沒有面使用的其他貼圖不警告。
- JS（使用者決定：不必宣告，直接用 renderer）：`PartsRenderer#getPivot(群組名)` 傳回換算後的旋轉中心（同名取第一個），
  `PartsRenderer#rotate(角度, 軸, 群組名)` 以它為中心呼叫原本的 `rotate(角度, 軸, x, y, z)`；找不到時 null／不轉動並警告一次，
  不丟例外。實作在 `tw.com.c_trec.rtmr.api.model.BBModels`（`pivot(renderer|model, 群組名)`、`isBBModel`，其他模組也可用）。
- 測試（`-PrtmBbmodeltest`，開發用 `BBModelRenderSelfTest`，測試包 `tools/testpacks/RTM_BBModelTest`；最小執行目錄 run_bb）：
  - 自製模型 bbtest.bbmodel（逐面／Box／鏡像 UV、UV 旋轉、旋轉與膨脹方塊、巢狀旋轉群組、交叉順序的網格四邊形、定位點、
    export 關閉、無貼圖面、兩張內嵌貼圖）：13 項檢查全通過（群組、同名合併、旋轉中心與 Blockbench 讀出的值、內嵌／json 貼圖）。
  - 遊戲內多邊形（`bbmodeltest_*.txt`）與 Blockbench 匯出的 OBJ 逐面比對（位置、UV、繞行方向）：bbtest 原方向與預設方向
    皆 52/52；MTR 4.0.5 內建模型（modded_entity＋Box UV）sp1900 1758/1758、r211 1560/1560、bogie_1 24/24、minecart 30/30。
    MTR 模型只放在 run_bb 的暫存包，不進 repo。
  - `-PrtmBbmodelExtra=名稱,...` 可再放其他 Light 裝置並各拍一張、各輸出多邊形。
