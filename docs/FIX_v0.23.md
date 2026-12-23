# FIX v0.23.0 — 書体を Zen Maru Gothic に（2026-12-23）

- 本人の決定: Regular と Bold の両方を入れる
- 入手元: https://github.com/google/fonts の `ofl/zenmarugothic`（commit 92503f07b74eab956c1abf4956fbf46170716caa）。中身は加工していない
- 利用条件: SIL Open Font License 1.1。全文を `app/src/main/assets/licenses/ZenMaruGothic-OFL.txt` に同梱した
- 大きさ: デバッグ版の APK が約12.3 MBから約16.6 MBになった（約4.3 MB増）
- 設定: 2ファイルを `res/font/zen_maru_gothic.xml` にまとめ、`styles.xml` の文字の階層とテーマから参照する
- テスト: `DesignScreensTest` で、画面に出る文字がすべてこの書体かを調べる
