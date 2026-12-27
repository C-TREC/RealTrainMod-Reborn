# アドオン Mod

前のページ：[よくある質問](faq.md) ｜ [ホームに戻る](../../README.ja.md) ｜ 次のページ：[設定一覧](config.md)

RTMR だけでも遊べますが、信号や自動運転、景観づくりにもっとこだわりたい方は、こちらの Mod もご覧ください。

多くは、1.7.10 や 1.12.2 の時代におなじみだった Mod です。RTM を新しいバージョンに移すのに、列車と線路だけでは足りません。そこで、それぞれのライセンスに従って一緒に移植しました。

以下の Mod はどれも Minecraft 1.20.1 の Fabric と Forge に対応しています。サーバーで使うときは、サーバーとプレイヤーの両方に入れてください。使っているローダーに合ったファイルをダウンロードして、`mods` に入れます。\
移植版の不具合はそれぞれのリポジトリに報告し、原作者への問い合わせはご遠慮ください。

## 信号と運転

次の Mod には、RTMR と Architectury API が必要です。

### ATSAssistMod

線路に地上子を置いて、ATC、TASC、ATO や各種の保安装置を組める Mod です。列車が自動で加速し、自動でホームに停まるようになります。\
条件に応じて動作を実行する IFTTT ブロックもあります。

- 原作：Kaiz_JP
- ライセンス：GPL-3.0
- 必要なもの：RTMR 0.3.6-beta 以降
- [ダウンロード](https://github.com/C-TREC/RTMR-ATSAssistMod/releases) ｜ [説明](https://github.com/C-TREC/RTMR-ATSAssistMod#日本語)

一つ注意点があります。原作の設計を引き継いでいるため、どのプレイヤーでも地上子の設定を変更でき、IFTTT ブロックの JavaScript はサーバー上で実行されます。信頼できるサーバーで使ってください。

### SignalControllerMod

信号制御ブロックを使う Mod です。次の信号機の現示を読み取って、この信号機に何を表示するかを自動で決めます。自分でたくさん配線する必要はありません。

- 原作：masa300
- ライセンス：GPL-3.0
- 必要なもの：RTMR 0.3.5-beta 以降
- [ダウンロード](https://github.com/C-TREC/RTMR-SignalControllerMod/releases) ｜ [説明](https://github.com/C-TREC/RTMR-SignalControllerMod#日本語)

一つ注意点があります。原作の設計を引き継いでいるため、設定のときに権限の確認がなく、どのプレイヤーでも制御ブロックを変更できます。信頼できるサーバーで使ってください。

### WebCTC

ブラウザーを開くだけで、路線、列車、信号の状態を見られます。自分だけの操作盤も作れて、運転指令所にいるような気分になれます。

- 原作：Kaiz_JP、masa0300
- ライセンス：AGPL-3.0
- 必要なもの：RTMR 0.3.5-beta 以降。Forge 版は Forge 47.1 以降
- [ダウンロード](https://github.com/C-TREC/RTMR-WebCTC/releases) ｜ [説明](https://github.com/C-TREC/RTMR-WebCTC#日本語)

ウェブページは、初期設定で 8080 番ポートを使います。外部の人が接続できるようにする場合は、サーバーのファイアウォールの設定を各自で確認してください。

## 景観づくり

これらは RTMR 専用ではなく、RTMR がなくても使えます。ただ、鉄道を作るときには特に重宝します。

### H10BuildingMaterial

Ha10gen 氏の建築材料 Mod で、MinatoC.C. 氏の addBlocks も含んでいます。\
この移植版は、原作の[利用規約](https://sites.google.com/view/h10bm/terms)に従い、改造品として公開しています。使う前に規約をお読みください。

- 必要なもの：Fabric Loader 0.15.11 以降と Fabric API、または Forge 47
- [ダウンロード](https://github.com/C-TREC/H10BuildingMaterial-1.20.1/releases) ｜ [説明](https://github.com/C-TREC/H10BuildingMaterial-1.20.1#日本語)

### EkiMod

ChAoSUnItY 氏の駅の装飾 Mod です。ホーム、擁壁、駅の建材、照明、有刺鉄線、距離計があります。\
同じ作者の EkiLib が必要で、そちらには駅名標、自動改札機、券売機が入っています。

- 原作：ChAoSUnItY
- ライセンス：MIT
- 必要なもの：EkiLib 1.0.21 以降、Architectury API。Fabric 版は Fabric API も必要
- [EkiMod のダウンロード](https://github.com/C-TREC/EkiMod-1.20.1/releases) ｜ [EkiMod の説明](https://github.com/C-TREC/EkiMod-1.20.1#日本語) ｜ [EkiLib のダウンロード](https://github.com/C-TREC/EkiLib-1.20.1/releases) ｜ [EkiLib の説明](https://github.com/C-TREC/EkiLib-1.20.1#日本語)

こちらも原作の設計を引き継いでいて、EkiLib の駅リストには権限の確認がありません。どのプレイヤーでも駅を追加、変更、削除できます。

## 古いワールドにこれらのブロックがある場合

1.7.10 や 1.12.2 のワールドを変換すると、ATSAssistMod と SignalControllerMod のブロックは、いったんプレースホルダーとして保存されます。対応する Mod を入れると、設定ごと元に戻ります。1.12.2 のワールドにある EkiMod のブロックも元に戻せます。\
詳しくは[古いワールドの変換](world-conversion.md#元に戻せる-mod)をご覧ください。

## 自分で作ってみる

RTMR のアドオン Mod を作ってみたい方は、[アドオン Mod の開発](addon-dev.md)をご覧ください。完成したら、ぜひ [Discord](https://discord.gg/3qvEsjW64r) で教えてください。
