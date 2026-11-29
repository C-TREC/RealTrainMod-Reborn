# RealTrainMod:Reborn

RealTrainMod（RTM，以 KaizPatchX／AppleExtended 1.12.2 為基礎）移植到 **Minecraft 1.20.1** 的版本，
以 **Architectury** 分成共用部分與各載入器部分：**Fabric** 與 **Forge 47**（Minecraft 1.20.1；NeoForge 1.20.1 也可載入 Forge 47 的模組）。
目標是讓 1.7.10／1.12.2 的 RTM 追加包（車輛、軌道、號誌、腳本）可以直接在 1.20.1 使用。移植的細節與決策見 [PORTING.md](PORTING.md)。

---

## 建構環境

| 項目 | 版本 | 備註 |
|---|---|---|
| JDK | **17** | 編譯與執行都用 17。**不要用 21 以上的 JDK 跑 Gradle**。 |
| Gradle | 8.8 | 由 `gradlew` 自動下載，不需要另外安裝。 |
| Architectury Loom | 1.6.422 | 對應 Fabric Loom 1.6；新版 Loom 需要更新的 Gradle／Java。 |
| architectury-plugin | 3.4.162 | |
| Minecraft | 1.20.1 | |
| Architectury API | 9.2.14 | |
| Fabric Loader | 0.15.11 | |
| Fabric API | 0.92.3+1.20.1 | 0.92.4 以後需要 Fabric Loader 0.16.10。 |
| Kotlin | 1.9.22（fabric-language-kotlin 1.10.17） | |

版本設定都在 [`gradle.properties`](gradle.properties)。

所有相依套件都從 Maven 自動下載（Architectury、Fabric、Nashorn、Rhino 分支 sai、Mod Menu／JEI／REI／Patchouli 的 API），不需要手動放 jar。
Nashorn、sai 會被打包進成品 jar（jar-in-jar）；Mod Menu、JEI、REI、Patchouli 只在編譯時使用，執行時不需要安裝。

---

## 建置

```bash
git clone https://github.com/C-TREC/RealTrainMod-Reborn.git
cd RealTrainMod-Reborn
```

指定 JDK 17 後建置：

```bash
# Windows（Git Bash）
JAVA_HOME="/c/Program Files/Java/jdk-17.0.18" ./gradlew build -x test

# Linux／macOS
JAVA_HOME=/path/to/jdk-17 ./gradlew build -x test
```

```bat
:: Windows（cmd）
set JAVA_HOME=C:\Program Files\Java\jdk-17.0.18
gradlew.bat build -x test
```

成品：

- `fabric/build/libs/rtm-fabric-1201-<版本>.jar`：Fabric 版本體
- `forge/build/libs/rtm-forge-1201-<版本>.jar`：Forge 版本體
- `*-sources.jar`：原始碼

第一次建置會下載 Minecraft 與相依套件，需要幾分鐘。

### 打包發布

```bash
sh tools/package_release.sh
```

會建置並把本體 jar 與執行時需要的 Fabric API、Architectury API、fabric-language-kotlin 一起放到 `release/<版本>/mods/`。
腳本裡的 `JAVA_HOME` 是寫死的 Windows 路徑，在其他環境請先修改。

---

## 執行環境需求（玩家端，Fabric）

放進 `mods` 資料夾：

- `rtm-fabric-1201-<版本>.jar`
- [Fabric API](https://modrinth.com/mod/fabric-api) 0.92.3+1.20.1 以上
- [Architectury API](https://modrinth.com/mod/architectury-api) 9.2.14 以上（Fabric 版）
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) 1.10.17+kotlin.1.9.22
  （Fabric Loader 0.15 系列請用這個版本；更新的 Kotlin 版本需要較新的 Loader）

選用：Mod Menu（設定畫面）、JEI 或 REI（配方查詢）、Patchouli（遊戲內說明書）。

## 執行環境需求（玩家端，Forge）

放進 `mods` 資料夾：

- `rtm-forge-1201-<版本>.jar`
- Forge 47（1.20.1）以上，或 NeoForge 1.20.1
- [Architectury API](https://modrinth.com/mod/architectury-api) 9.2.14 以上（Forge 版）
- [Kotlin for Forge](https://modrinth.com/mod/kotlin-for-forge) 4.10 以上（4.x 系列）

Nashorn、MixinExtras 已包含在 jar 內。設定畫面在模組清單的「設定」按鈕；選用：JEI 或 REI、Patchouli。

---

## 開發

### IDE（IntelliJ IDEA）

1. **File → Open**，選專案根目錄的 `build.gradle`，以 Gradle 專案開啟。
2. **Settings → Build, Execution, Deployment → Build Tools → Gradle**：Gradle JVM 選 **JDK 17**。
3. **File → Project Structure**：Project SDK 選 JDK 17。
4. 匯入完成後，Loom 會產生 `fabric` 的 `Minecraft Client`／`Minecraft Server` 執行設定。
5. 需要看 Minecraft 原始碼時執行 `./gradlew :common:genSources`。

對應表使用 Mojang 官方對應（`loom.officialMojangMappings()`），類別與方法名稱是 Mojang 的命名。

### 開發用客戶端

```bash
JAVA_HOME="/c/Program Files/Java/jdk-17.0.18" ./gradlew :fabric:runClient
```

- 遊戲資料夾是專案根目錄的 `run/`（不在版本控制內，第一次執行會自動建立）。
- 追加包放在 `run/mods/`（預設的 `packLoadMode=mods`），或放在 `run/resourcepacks/rtm/` 並把 `config/rtm.cfg` 的 `packLoadMode` 改成 `resourcepacks`。
- `-PrtmRunDir=<資料夾>` 可以改用其他遊戲資料夾（相對於專案根目錄）。

`gradle/rtm-devruns.gradle`（Fabric、Forge 共用）裡有許多 `-Prtm...` 開頭的開發用自動測試參數（例如 `-PrtmRailtest`、`-PrtmTraintest`、`-PrtmSignaltest`），會建好測試場景、截圖到 `docs/` 並自動結束。說明寫在各參數旁的註解。`tools/regress.sh` 依序執行主要的測試。`-PrtmAll`（或同時給多個測試參數）會把測試串在同一次啟動裡依序執行：`./gradlew :fabric:runClient -PrtmAll` 跑全部用戶端測試，`./gradlew :fabric:runServer -PrtmAll` 跑專用伺服器與多人測試（`sh tools/regress.sh chain [fabric|forge]` 兩者同時跑，共兩次啟動）。Forge 版用 `:forge:runClient` 等。

### 開發附屬模組

附屬模組編譯時需要這個本體的 jar。先在這裡建置，再在附屬模組的專案指定：

```bash
./gradlew build -PrtmJar=<本專案路徑>/fabric/build/libs/rtm-fabric-1201-<版本>.jar
```

---

## 專案結構

| 路徑 | 內容 |
|---|---|
| `common/src/main/java/jp/ngt/rtm` | RTM 本體（與載入器無關） |
| `common/src/main/java/jp/ngt/ngtlib` | NGTLib（含舊 GL 模擬層 `renderer/compat`） |
| `common/src/main/java/jp/ngt/mcte` | MCTE（MCTerrainEditor：編輯器、縮圖、世界類型；modid `mcte`，由 rtm 提供） |
| `common/src/main/java/jp/ngt/rtm/compat` | 追加包相容層（腳本、資源橋接、JEI／REI／Patchouli） |
| `common/src/main/java/jp/ngt/rtm/platform` | 載入器介面：Architectury 沒有的事件（`PlatformEvent`）與 `@ExpectPlatform` 服務 |
| `common/src/main/kotlin` | fixRTM |
| `common/src/main/resources` | 資源、mixin 設定、內建素材 |
| `fabric/src/main/java/jp/ngt/rtm/fabric` | Fabric 入口 |
| `fabric/src/main/java/jp/ngt/rtm/platform/**/fabric` | `jp.ngt.rtm.platform` 的 Fabric 實作 |
| `fabric/src/main/resources` | `fabric.mod.json` |
| `forge/src/main/java/jp/ngt/rtm/forge` | Forge 入口、FluidType、mixin（Fabric API 事件點的對應） |
| `forge/src/main/java/jp/ngt/rtm/platform/**/forge` | `jp.ngt.rtm.platform` 的 Forge 實作 |
| `forge/src/main/resources` | `META-INF/mods.toml`、`pack.mcmeta` |
| `rtm-nashorn` | Nashorn 15.4 搬到 `jp.ngt.rtm.libs.nashorn`（兩個載入器共用；Forge 自帶的 Nashorn 15.3 不能再有第二份同名模組） |
| `gradle/rtm-devruns.gradle` | 兩個載入器共用的開發執行設定（`-Prtm...` 測試、串接） |
| `tools/` | 建置、打包、測試輔助腳本 |
| `docs/` | 測試截圖與文件 |
| `PORTING.md` | 移植筆記 |

---

## 授權與致謝

- **NGTLib／RTM／MCTE 的原始程式碼與資源**：著作權屬 [NGT-5479](https://twitter.com/ngt5479)，不在下方授權範圍內；本專案經 NGT-5479 同意散布（含公開發佈），在此致謝。
- **其餘檔案**（AppleExtended、KaizPatchX、fixRTM 與本專案的修改）：GNU LGPL 3.0，附「RTM 原作者例外」，見 [LICENSE](LICENSE)、[LICENSE-GPL-3.0.txt](LICENSE-GPL-3.0.txt)、[LICENSE-FOR-ORIGINAL-AUTHOR.txt](LICENSE-FOR-ORIGINAL-AUTHOR.txt)。
- 著作權：(c) C-TREC 2026（本專案）、(c) Applepie 2026（[AppleExtended](https://github.com/ringo-1234/AppleExtended)）、(c) Kaiz_JP 2021（[KaizPatchX](https://github.com/Kai-Z-JP/KaizPatchX)）、(c) anatawa12 2020（[fixRTM](https://github.com/fixrtm/fixRTM)）。
- 模組 jar 內附的第三方函式庫（Nashorn：GPL v2 附 Classpath Exception；Sai：MPL 2.0）見 `common/src/main/resources/NOTICE.txt`。
- 散布 jar 或整合包時，請一併提供對應的原始碼（或取得方式），並保留上述授權檔。
