# 設定總表

上一頁：[附屬模組](addons.md) ｜ [回到首頁](../../README.md) ｜ 下一頁：[指令與權限](commands.md)

先說結論：預設值就是我們建議的設定，一般不需要更改。\
這一頁是給想調整，或是正在排查問題的人看的。

## 在哪裡設定

- Fabric：安裝 Mod Menu，從模組清單打開 RTM 的設定
- Forge：模組清單裡的「設定」按鈕
- 遊戲中：按鍵設定裡的「RTM 設定」，預設沒有綁定

選項在畫面左側分成幾類，點選後只顯示那一類，fixRTM 與 AppleExtended 的選項各自一類。右上角可以搜尋，選項的名稱和說明都找得到，也可以按 Ctrl＋F。游標移到選項上會顯示說明，按住 Shift 可以看更詳細的內容。\
標示 * 的選項需要重新啟動。沒有列在畫面上的，可以直接修改 `config` 資料夾裡的檔案：

| 檔案 | 內容 |
|---|---|
| `rtm.cfg` | RTM 與 RTMR 的設定 |
| `fix-rtm.cfg` | fixRTM 的設定 |
| `appleextended.cfg` | AppleExtended 的設定 |

下表的「對象」指的是由哪一邊決定：玩家表示只影響自己，伺服器表示以伺服器的設定為準，各自則是玩家和伺服器分別使用自己的設定。

## 大家比較常改的

| 設定 | 預設 | 對象 | 說明 |
|---|---|---|---|
| `newModelScreen` | `true` | 玩家 | 使用新的列車選擇介面，關閉則使用 RTM 原本的 |
| `snowOnRoadbed` | `true` | 玩家 | 軌道積雪與雪霧 |
| `snowFadeDistance` | `3` | 玩家 | 有雪和沒雪的交界要用幾格慢慢變稀疏，0～16，0 是整齊的邊界 |
| `driverHeight` | `1.12.2` | 玩家 | 駕駛座高度，可以改成 `1.7.10` |
| `dismountInPlace` | `true` | 伺服器 | 下車時留在原本的位置，關閉則移到車旁 |
| `GeneratingDistance` | `64` | 伺服器 | 鋪軌道的最遠距離，建議不超過 256 |
| `GeneratingHeight` | `8` | 伺服器 | 鋪軌道的最大高低差，建議不超過 256 |

## 追加包與記憶體

| 設定 | 預設 | 對象 | 說明 |
|---|---|---|---|
| `packLoadMode` | `resourcepacks` | 各自 | 追加包的位置，`resourcepacks` 是 `resourcepacks/rtm`，`mods` 是 `mods` 資料夾 |
| `lazyModelConstruct` | `true` | 玩家 | 模型第一次用到時才建立。關閉的話載入較久、記憶體較多 |
| `idleModelUnloadMinutes` | `10` | 玩家 | 幾分鐘沒用到的模型從記憶體卸下，最多 1440，0 是不卸下 |
| `releaseIdleModelGeometry` | `true` | 玩家 | 暫時用不到的形狀資料改放在暫存檔 `rtm-cache` |
| `preloadTextures` | `false` | 玩家 | 載入時就準備好所有貼圖，會多用顯示記憶體 |
| `modelPackLoadSpeed` | `2` | 各自 | 載入時用多少處理器。0 是原版方式，1 是單一執行緒，2 是三分之一，3 是全部。3 最快，但載入時電腦會變慢 |
| `scriptingMode` | `use-default` | 各自 | 腳本的執行方式，需要重新啟動，見下方說明 |
| `cachedPolygonModelEnabled` | `true` | 各自 | 快取讀取過的模型，第二次啟動會比較快 |
| `kaizPatchXPersonaPacks` | `E259-1.7.10*` | 伺服器 | 哪些追加包要當成在 KaizPatchX 上執行 |
| `dummyModelPackEnabled` | `true` | 各自 | 缺少的模型使用 fixRTM 的替代模型 |

`scriptingMode` 可以填這些：

- `use-default`：目前等於 `better-with-nashorn`
- `better-with-nashorn`：腳本共用引擎，記憶體較少、載入較快
- `use-rtm-normal`：和 RTM 相同，每個腳本一個引擎。追加包跑不動時可以試試
- `cache-with-sai`：記憶體最少、載入最快，但畫面上的腳本會慢 2～3 倍，部分追加包無法執行

## 列車

| 設定 | 預設 | 對象 | 說明 |
|---|---|---|---|
| `jumpDoorKeys` | `true` | 玩家 | 用跳躍＋A／D 開關車門 |
| `notchRepeatInterval` | `1` | 玩家 | 按住按鍵時，每隔幾刻切換一段，1～20 |
| `trainControllerButtons` | （見[操作與按鍵](controls.md#用搖桿駕駛)） | 玩家 | 搖桿的按鈕各做什麼。在設定畫面按「設定…」修改 |
| `showControlSource` | `true` | 玩家 | 自動系統介入時，在畫面上顯示是誰在控制 |
| `controlSourceDetail` | `decimal` | 玩家 | 兩段之間的顯示方式，`decimal`、`steps`、`percent`、`none` |
| `driverOverridesAuto` | `false` | 伺服器 | 自動運轉中，司機把把手扳到加速段就接手駕駛 |
| `chunkPreloadSeconds` | `20` | 伺服器 | 提前載入列車幾秒後會到達的區塊，0 是關閉 |
| `formationToolMaxCars` | `32` | 伺服器 | 一次最多能放幾節，1～128 |
| `enableCantCamera` | `true` | 玩家 | 視角隨軌道傾斜 |
| `allowPlacingVehiclesOnProtectedRail` | `true` | 伺服器 | 可以在上鎖的軌道上放車 |

## 軌道與標記

| 設定 | 預設 | 對象 | 說明 |
|---|---|---|---|
| `MarkerDisplayDistance` | `100` | 玩家 | 標記預覽線最遠顯示到幾格 |
| `disableAutoSplitByDefault` | `false` | 伺服器 | 長軌道預設不自動分段 |
| `showRailLength` | `true` | 玩家 | 在預覽線中央顯示軌道長度 |
| `markerDistancesMoreRealPosition` | `true` | 玩家 | 標記的刻度畫在較準確的位置 |
| `mergeMarker` | `true` | 玩家 | 創造模式物品欄只顯示一種標記 |
| `connector search range` | `32` | 伺服器 | 接線的最遠距離 |

## 聲音

| 設定 | 預設 | 對象 | 說明 |
|---|---|---|---|
| `sound train`、`sound gun` | `100` | 玩家 | 列車、槍砲的音量 |
| `enableJointSound` | `true` | 玩家 | 標準的軌道接縫聲 |
| `enableNotchSound` | `true` | 玩家 | 標準的控制器切換聲 |
| `runningSoundRange` | `16` | 玩家 | 行駛聲聽得到的距離 |
| `hornSoundRange` | `16` | 玩家 | 警笛聽得到的距離 |
| `crossingSoundRange` | `64` | 玩家 | 平交道警報聽得到的距離 |
| `expandPlayableSoundCount` | `true` | 玩家 | 增加可以同時播放的聲音數量 |

## 視覺效果

這一段全部是玩家自己的設定，變更後立即生效。\
軌道積雪的選項在上面的[常改項目](#大家比較常改的)。

| 設定 | 預設 | 說明 |
|---|---|---|
| `smoothVehicleAnimation` | `true` | 車門、集電弓等動畫平滑顯示 |
| `vehicleLightGradient` | `true` | 車體亮度從車頭到車尾漸變，關閉則整節相同 |
| `enableSmoothLight` | `true` | 搭配上一項，讓亮度變化更平滑 |
| `do smoothing` | `true` | 內建模型使用平滑陰影 |
| `distantHorizonsFarView` | `true` | 在 Distant Horizons 的遠景中顯示 RTM 的內容 |

## 優化

這一段全部是玩家自己的設定，變更後立即生效。

| 設定 | 預設 | 說明 |
|---|---|---|
| `replayUnchangedModels` | `true` | 沒有變化的模型沿用上次的畫面，不再每幀執行腳本 |
| `replayRegionMerge` | `true` | 上面那些模型以 16×16 格合併繪製，使用光影包時特別有效 |
| `bakeReplayedDraws` | `true` | 把零碎的小零件合併，會多用一些顯示記憶體 |
| `crossBlockEntityBatching` | `true` | 把相鄰方塊的模型合併繪製 |
| `instancedBatchFallback` | `true` | 上一項在 macOS 等環境使用的替代方式 |
| `shaderPackViewCulling` | `true` | 使用光影包時，不畫視野外的模型，影子仍會保留 |
| `distantRailScriptThrottle` | `true` | 遠處的分岐器不再每幀執行腳本 |
| `distantRailScriptNear` | `64` | 多遠算是遠處（格） |
| `distantRailScriptBudgetMs` | `1.5` | 每幀用來更新遠處分岐器的時間（毫秒） |
| `distantRailScriptMaxStaleMs` | `1000` | 遠處分岐器最久多久更新一次（毫秒） |
| `railListPrewarm` | `true` | 提前準備還沒看到的軌道，避免轉身時卡頓 |
| `railListPrewarmBudgetMs` | `2.0` | 每幀用來準備的時間（毫秒） |
| `mergeTransformedListDraws` | `false` | 進一步合併移動過的零件，邊緣可能有少數像素不同 |
| `groupBlockEntityDrawsByState` | `false` | 進一步分組繪製，重疊的面可能顯示成另一面 |

`distantHorizonsFarTrainRange`（預設 16384 格）由伺服器決定，是告訴玩家遠方列車位置的最遠距離。不想公開列車位置的話，可以調小或設為 0。

## 伺服器

伺服器追加包的設定請見[伺服器架設](server.md#把追加包傳給玩家)。

| 設定 | 預設 | 說明 |
|---|---|---|
| `vehicleMovementBatching` | `true` | 合併列車的位置封包，列車多時 ping 不會飆高 |
| `dataMapSkipUnchangedSync` | `true` | 腳本重複寫入相同的資料時不再傳送 |
| `fastChunkBookkeeping` | `true` | 減少大量區塊保持載入時的負擔 |
| `addAllowAllPermission` | `true` | 使用 `fixrtm.all_permit` 權限 |
| `addNegativePermission` | `true` | 使用 `negative.` 開頭的禁止權限 |
| `enableBlockChangeLog` | `false` | 記錄方塊的變更 |

## 相容與轉換

| 設定 | 預設 | 說明 |
|---|---|---|
| `offThreadBlockEntityFix` | `true` | 避免和 CB Multipart 一起使用時卡死（Forge） |
| `projectRedWireFix` | `true` | 修正訊號源已經關閉，ProjectRed 的導線和束線卻在區塊重新載入後又有電的問題（Forge） |
| `autoRestoreSameName` | `false` | 舊世界的佔位物，名稱相同就直接還原 |

## 其他

| 設定 | 預設 | 對象 | 說明 |
|---|---|---|---|
| `Gun Break Block` | `true` | 伺服器 | 槍砲的子彈可以破壞方塊 |
| `delete bat` | `false` | 伺服器 | 不生成蝙蝠 |
| `version check` | `true` | 玩家 | 啟動時檢查 RTM 和追加包的新版本 |
| `maxDownloadKB`、`maxImageSize` | `4096` | 玩家 | 從網址載入圖片時的大小上限（KB、像素） |
| `actionPartsImprovements` | `true` | 玩家 | 距離太遠的車內開關無法點擊 |
| `changeTestTrainTexture` | `true` | 玩家 | 測試列車的圖示加上 TEST 字樣 |
| `useThreadLocalProperties` | `true` | 各自 | 修正與 CustomNPCs 的問題，需要重新啟動 |
| `reduceConstructModelLog` | `true` | 各自 | 不在 log 寫入每個模型的建立訊息 |
| `addModelPackInformationInAllCrashReports` | `false` | 各自 | 在崩潰報告附上所有追加包資訊，每次啟動會回到關閉 |

## 排查畫面問題

不確定是哪一項優化造成的，可以在遊戲中用 `/rtmrender` 暫時開關：

| 指令 | 作用 |
|---|---|
| `/rtmrender` | 列出所有開關 |
| `/rtmrender trainreplay off` | 關閉其中一項，多個名稱用 `+` 連接 |
| `/rtmrender all off` | 全部關閉 |
| `/rtmrender all on` | 回到設定檔的狀態 |
| `/rtmrender info` | 顯示開關、光影包和顯示卡驅動 |

關閉期間左上角會有提示。這些變更不會儲存，重新啟動就會恢復。\
也可以在啟動參數加上 `-Drtm.perf.trainreplay=false` 這樣的寫法，會優先於設定檔。
