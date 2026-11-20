# RealTrainMod:Reborn

RealTrainMod（RTM，以 KaizPatchX／AppleExtended 1.12.2 為基礎）移植到 **Minecraft 1.20.4 Fabric** 的版本。
目標是讓 1.7.10／1.12.2 的 RTM 追加包（車輛、軌道、號誌、腳本）可以直接在 1.20.4 使用。移植的細節與決策見 [PORTING.md](PORTING.md)。

---

## 建構環境

| 項目 | 版本 | 備註 |
|---|---|---|
| JDK | **17** | 編譯與執行都用 17。**不要用 21 以上的 JDK 跑 Gradle**。 |
| Gradle | 8.8 | 由 `gradlew` 自動下載，不需要另外安裝。 |
| Fabric Loom | 1.6-SNAPSHOT | **不要升級**：新版 Loom 需要 Java 25。 |
| Minecraft | 1.20.4 | |
| Fabric Loader | 0.15.11 | |
| Fabric API | 0.97.3+1.20.4 | |
| Kotlin | 1.9.22（fabric-language-kotlin 1.10.17） | |

版本設定都在 [`gradle.properties`](gradle.properties)。

所有相依套件都從 Maven 自動下載（Fabric、Nashorn、Rhino 分支 sai、Groovy 4、Mod Menu／JEI／REI／Patchouli 的 API），不需要手動放 jar。
Nashorn、sai、Groovy 會被打包進成品 jar（jar-in-jar）；Mod Menu、JEI、REI、Patchouli 只在編譯時使用，執行時不需要安裝。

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

成品在 `build/libs/`：

- `rtm-fabric-1204-<版本>.jar`：放進 `mods` 資料夾的本體
- `rtm-fabric-1204-<版本>-sources.jar`：原始碼

第一次建置會下載 Minecraft 與相依套件，需要幾分鐘。

### 打包發布

```bash
sh tools/package_release.sh
```

會建置並把本體 jar 與執行時需要的 Fabric API、fabric-language-kotlin 一起放到 `release/<版本>/mods/`。
如果旁邊的資料夾有附屬模組（`../ATSAssistMod_Fabric1204`、`../RTMR_MTR_Compat` 等）的建置結果，會一併放進 `release/<版本>/optional/`。
腳本裡的 `JAVA_HOME` 是寫死的 Windows 路徑，在其他環境請先修改。

---

## 執行環境需求（玩家端）

放進 `mods` 資料夾：

- `rtm-fabric-1204-<版本>.jar`
- [Fabric API](https://modrinth.com/mod/fabric-api) 0.97.3+1.20.4 以上
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) 1.10.17+kotlin.1.9.22
  （Fabric Loader 0.15 系列請用這個版本；更新的 Kotlin 版本需要較新的 Loader）

選用：Mod Menu（設定畫面）、JEI 或 REI（配方查詢）、Patchouli（遊戲內說明書）。

---

## 開發

### IDE（IntelliJ IDEA）

1. **File → Open**，選專案根目錄的 `build.gradle`，以 Gradle 專案開啟。
2. **Settings → Build, Execution, Deployment → Build Tools → Gradle**：Gradle JVM 選 **JDK 17**。
3. **File → Project Structure**：Project SDK 選 JDK 17。
4. 匯入完成後，Loom 會產生 `Minecraft Client`／`Minecraft Server` 的執行設定。
5. 需要看 Minecraft 原始碼時執行 `./gradlew genSources`。

對應表使用 Mojang 官方對應（`loom.officialMojangMappings()`），類別與方法名稱是 Mojang 的命名。

### 開發用客戶端

```bash
JAVA_HOME="/c/Program Files/Java/jdk-17.0.18" ./gradlew runClient
```

- 遊戲資料夾是 `run/`（不在版本控制內，第一次執行會自動建立）。
- 追加包放在 `run/mods/`（預設的 `packLoadMode=mods`），或放在 `run/resourcepacks/rtm/` 並把 `config/rtm.cfg` 的 `packLoadMode` 改成 `resourcepacks`。
- `-PrtmRunDir=<資料夾>` 可以改用其他遊戲資料夾。

`build.gradle` 裡有許多 `-Prtm...` 開頭的開發用自動測試參數（例如 `-PrtmRailtest`、`-PrtmTraintest`、`-PrtmSignaltest`），會建好測試場景、截圖到 `docs/` 並自動結束。說明寫在 `build.gradle` 各參數旁的註解。

### 開發附屬模組

附屬模組（RTMR MTR Compat、RTMR:RealityCatenary 等）編譯時需要這個本體的 jar。先在這裡建置，再在附屬模組的專案指定：

```bash
./gradlew build -PrtmJar=<本專案路徑>/build/libs/rtm-fabric-1204-<版本>.jar
```

---

## 專案結構

| 路徑 | 內容 |
|---|---|
| `src/main/java/jp/ngt/rtm` | RTM 本體 |
| `src/main/java/jp/ngt/ngtlib` | NGTLib（含舊 GL 模擬層 `renderer/compat`） |
| `src/main/java/jp/ngt/rtm/compat` | 追加包相容層（腳本、資源橋接、JEI／REI／Patchouli） |
| `src/main/resources` | 資源、mixin 設定、內建素材 |
| `tools/` | 建置、打包、測試輔助腳本 |
| `docs/` | 測試截圖與文件 |
| `PORTING.md` | 移植筆記 |
