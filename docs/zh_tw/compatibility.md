# 相容性與已知問題

上一頁：[附屬模組開發](addon-dev.md) ｜ [回到首頁](../../README.md) ｜ 下一頁：[授權、致謝與建置](license.md)

## 搭配過的模組

這些是開發時實際一起使用過的版本，其他版本通常也沒有問題。

| 模組 | 版本 |
|---|---|
| Mod Menu | 7.2.2 |
| JEI／REI | 15.20.0.106／12.1.785 |
| Patchouli | 1.20.1-84.1 |
| Sodium | 0.5.13 |

Iris（Fabric）和 Oculus（Forge）的光影也可以使用。

## 不能一起用

- VulkanMod，以及其他會把 OpenGL 換掉的模組。RTM 直接使用 OpenGL 繪製，這一點沒有辦法避免。

## 需要留意

- Chisel Reborn 無法還原舊世界的 Chisel 方塊，請改用 Chisel Modern
- RTM 的列車不能行駛在 MTR 的軌道上

## macOS

可以執行，但我們的測試還不夠充分。\
macOS 的 OpenGL 比較舊，所以改用另一種合併方式繪製，畫面相同。

## 已知問題

- Distant Horizons 的遠景不會顯示軌道上的雪
- 轉車台不會被雷雨的厚雪蓋住
- 模型還在背景建立時，雨雪可能會短暫落進車廂
- 模型第一次出現時會晚一點，這是為了節省記憶體，可以[關閉](packs.md#模型比較晚才出現)

這裡沒有寫到的，請到 [Issues](https://github.com/C-TREC/RealTrainMod-Reborn/issues) 告訴我們。
