# 指令與權限

上一頁：[設定總表](config.md) ｜ [回到首頁](../../README.md) ｜ 下一頁：[伺服器架設](server.md)

等級指的是原版的 OP 等級，0 表示所有人都能使用。

## 列車

這些指令需要等級 2。

| 指令 | 作用 |
|---|---|
| `/rtm door <0～3>` | 開關 16 格內所有列車的車門 |
| `/rtm pan <0 或 1>` | 升降 16 格內所有列車的集電弓 |
| `/rtm speed <數值>` | 設定 16 格內所有列車的時速（km/h） |
| `/rtm drf` | 刪除正在搭乘的整列車 |
| `/rtm dat` | 刪除所在世界目前載入的所有列車，請小心使用 |
| `/rtm summon <種類> <模型> <x> <y> <z>` | 在軌道上放置列車 |
| `/rtm dismount` | 強制下車 |
| `/rtm flyspeed <0.1～10>` | 調整自己的飛行速度 |
| `/mctrl <對象> <命令> <數值>` | 控制列車與大砲，`/mctrl help` 可以看說明 |

`drf` 和 `dat` 也可以寫成 `delRidingFormation` 和 `delAllTrain`。

## 追加包

| 指令 | 等級 | 作用 |
|---|---|---|
| `/rtm packs` | 2 | 載入狀態、數量與錯誤 |
| `/rtm packs list` | 2 | 列出追加包 |
| `/rtm packs enable <名稱>`、`disable <名稱>` | 2 | 啟用、停用，名稱填 `all` 就是全部 |
| `/rtm packs reload` | 2 | 重新載入，加上 `full` 則是完整重新載入 |
| `/rtm serverpack reload` | 3 | 重新讀取 `rtm_server_packs`，並傳給線上的玩家 |
| `/rtm serverpack enable <名稱>`、`disable <名稱>` | 3 | 開關伺服器追加包 |

`enable` 和 `disable` 之後要再 `reload` 才會生效，`serverpack` 則會自己重新載入。

## 舊世界

需要等級 4。

| 指令 | 作用 |
|---|---|
| `/rtm legacy scan` | 統計剩下的佔位物，以及目前有哪些可以還原，並更新待填的方塊清單 |
| `/rtm legacy restore [模組]` | 立刻還原可以還原的佔位物，會先自動備份受影響的檔案 |
| `/rtm legacy reload` | 重新讀取對照表 |
| `/rtm legacy redo chiselsandbits` | 重新還原 0.0.20-alpha 時轉換錯誤的雕刻方塊 |

## 所有人都能用的

| 指令 | 作用 |
|---|---|
| `/rtm driverheight [1.7.10 或 1.12.2]` | 查看或切換自己的駕駛座高度 |
| `/rtmrender` | 開關自己的繪製優化，見[設定總表](config.md#排查畫面問題) |
| `/trec` | 開始或結束錄製駕駛操作 |
| `/usage` | 顯示手上物品或乘坐車輛的說明 |
| `/mcte minesweeper` | 至於這是什麼，試了就知道 |

`/mcte clear` 和 `/mcte tp` 需要等級 2。

## RTM 的權限

除了 OP 等級，RTM 還有自己的一套權限。\
**在伺服器上，不是 OP 的玩家預設什麼都不能做**，連開車也不行，所以開放給大家玩之前一定要設定。

| 權限 | 可以做的事 |
|---|---|
| `driveTrain` | 駕駛列車 |
| `editVehicle` | 放置與編輯列車 |
| `editRail` | 鋪設與編輯軌道 |
| `editOrnament` | 編輯裝飾、號誌等 |
| `changeModel` | 更換模型 |
| `useGun`、`useCannon`、`useRazer` | 使用槍、大砲、雷射 |
| `fixrtm.all_permit` | 以上全部 |

用 `/permit` 設定，需要等級 3：

```
/permit add 玩家名稱 driveTrain
/permit add -all driveTrain
/permit remove 玩家名稱 driveTrain
/permit list
```

`-all` 代表所有玩家。

想單獨禁止某個人，可以加上 `negative.`，它會優先於其他設定，連 OP 也適用：

```
/permit add 玩家名稱 negative.editRail
```

另外，`/protect <代碼>`（等級 3）可以取得保護用的鑰匙，把軌道等設施上鎖。
