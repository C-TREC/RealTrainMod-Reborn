# コマンドと権限

前のページ：[設定一覧](config.md) ｜ [ホームに戻る](../../README.ja.md) ｜ 次のページ：[サーバーの構築](server.md)

レベルとは、バニラの OP レベルのことです。0 なら誰でも使えます。

## 列車

これらのコマンドにはレベル 2 が必要です。

| コマンド | 働き |
|---|---|
| `/rtm door <0～3>` | 16 ブロック以内にいるすべての列車のドアを開閉 |
| `/rtm pan <0 または 1>` | 16 ブロック以内にいるすべての列車のパンタグラフを上げ下げ |
| `/rtm speed <数値>` | 16 ブロック以内にいるすべての列車の速度を設定（km/h） |
| `/rtm drf` | 乗っている列車を編成ごと削除 |
| `/rtm dat` | 今いるワールドで読み込まれている列車をすべて削除。使うときは十分注意してください |
| `/rtm summon <種類> <モデル> <x> <y> <z>` | 線路の上に列車を設置 |
| `/rtm dismount` | 強制的に降りる |
| `/rtm flyspeed <0.1～10>` | 自分の飛行速度を変更 |
| `/mctrl <対象> <コマンド> <数値>` | 列車と大砲を制御。`/mctrl help` で説明が見られます |

`drf` と `dat` は、`delRidingFormation` と `delAllTrain` とも書けます。

## 追加パック

| コマンド | レベル | 働き |
|---|---|---|
| `/rtm packs` | 2 | 読み込み状態、数、エラー |
| `/rtm packs list` | 2 | 追加パックを一覧表示 |
| `/rtm packs enable <名前>`、`disable <名前>` | 2 | 有効化、無効化。名前を `all` にするとすべてが対象になります |
| `/rtm packs reload` | 2 | 再読み込み。`full` を付けると完全再読込になります |
| `/rtm serverpack reload` | 3 | `rtm_server_packs` を読み直し、オンラインのプレイヤーに送る |
| `/rtm serverpack enable <名前>`、`disable <名前>` | 3 | サーバーの追加パックの有効化、無効化 |

`enable` と `disable` は、そのあとに `reload` しないと反映されません。`serverpack` のほうは自動で読み込み直します。

## 古いワールド

レベル 4 が必要です。

| コマンド | 働き |
|---|---|
| `/rtm legacy scan` | 残っているプレースホルダーと、今戻せるものを集計し、記入用のブロック一覧を更新 |
| `/rtm legacy restore [Mod]` | 戻せるプレースホルダーをすぐに元に戻す。影響するファイルは先に自動でバックアップします |
| `/rtm legacy reload` | 対応表を読み直す |
| `/rtm legacy redo chiselsandbits` | 0.0.20-alpha で正しく変換されなかった彫刻ブロックを復元し直す |

## 誰でも使えるもの

| コマンド | 働き |
|---|---|
| `/rtm driverheight [1.7.10 または 1.12.2]` | 自分の運転席の高さを確認、切り替え |
| `/rtmrender` | 自分の描画の最適化を切り替え。[設定一覧](config.md#表示の問題を調べる)をご覧ください |
| `/trec` | 運転操作の記録を開始、終了 |
| `/usage` | 手に持ったアイテムや乗っている車両の説明を表示 |
| `/mcte minesweeper` | これが何かは、試してみれば分かります |

`/mcte clear` と `/mcte tp` にはレベル 2 が必要です。

## RTM の権限

OP レベルとは別に、RTM には独自の権限があります。\
**サーバーでは、OP でないプレイヤーは初期設定で何もできません。** 運転すらできないので、みんなに遊んでもらう前に必ず設定してください。

| 権限 | できること |
|---|---|
| `driveTrain` | 列車の運転 |
| `editVehicle` | 列車の設置と編集 |
| `editRail` | レールの敷設と編集 |
| `editOrnament` | 装飾や信号などの編集 |
| `changeModel` | モデルの変更 |
| `useGun`、`useCannon`、`useRazer` | 銃、大砲、レーザーの使用 |
| `fixrtm.all_permit` | 上記のすべて |

設定には `/permit` を使います。レベル 3 が必要です。

```
/permit add プレイヤー名 driveTrain
/permit add -all driveTrain
/permit remove プレイヤー名 driveTrain
/permit list
```

`-all` は全プレイヤーを表します。

特定の人だけ禁止したいときは、`negative.` を付けます。ほかの設定より優先され、OP にも適用されます。

```
/permit add プレイヤー名 negative.editRail
```

このほか、`/protect <コード>`（レベル 3）で保護用の鍵を入手でき、レールなどの設備をロックできます。
