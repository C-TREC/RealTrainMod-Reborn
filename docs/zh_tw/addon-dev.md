# 附屬模組開發

上一頁：[追加包製作](pack-making.md) ｜ [回到首頁](../../README.md) ｜ 下一頁：[相容性與已知問題](compatibility.md)

給想用 Java 或 Kotlin 製作附屬模組的人。\
提供給外部使用的類別都在 `tw.com.c_trec.rtmr.api`。目前仍是 beta 版，之後可能還會變動，請先有心理準備。

## 列車自動控制

`tw.com.c_trec.rtmr.api.train.TrainControl`

ATS、ATC、ATO 這類系統可以送出自己的指令，不需要去動司機的把手。實際的指令由把手和各系統的要求綜合決定，緊急煞車最優先。\
追加包的腳本也能使用。

完整說明請見 [TrainControl](../TrainControl.md#繁體中文)。

## 其他掛鉤

| 類別 | 用途 |
|---|---|
| `api.train.TrainSpawner` | 取得列車清單、用程式放置列車 |
| `api.train.TrainEvents` | 列車放置、拆除、點擊、生成等事件 |
| `api.train.TrainPowerHooks` | 控制電源與牽引、煞車倍率 |
| `api.train.BogieMaintenance` | 轉向架的分離、裝回與頂升 |
| `api.rail.RailLayer` | 用程式鋪設直線軌道 |
| `api.rail.LoadedRailBlocks` | 取得已載入區塊中的軌道 |
| `api.RtmSteelmaking` | 停用 RTM 的煉鋼 |
| `api.model.BBModels`、`BBAnimator` | 使用 Blockbench 模型與動畫 |

`TrainSpawner`、`TrainEvents`、`TrainPowerHooks`、`BogieMaintenance`、`RailLayer` 和 `RtmSteelmaking` 的用法請見[附屬模組掛鉤](../AddonHooks_TM.md#繁體中文)，Blockbench 的部分請見 [Blockbench 模型](../BBModel.md#繁體中文)。

## 編譯

目前還沒有放上 Maven，請下載對應載入器的 jar 當作依賴。\
`rtmr-universal` 的類別放在內層的 jar，不能用來編譯，請使用 `rtmr-fabric` 或 `rtmr-forge`。

## 授權

RTMR 以 LGPL 3.0 公開。附屬模組的授權由你決定，但如果複製或修改了 RTMR 的程式碼，請遵守[授權說明](license.md)。
