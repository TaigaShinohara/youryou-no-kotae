# アプリのアイコン（v0.24.1・2026-12-24）

アイコンが未設定で、ホーム画面と起動画面に Android の初期画像が出ていた。「容量の輪」を設定した。

- `mipmap-anydpi-v26/ic_launcher.xml`（背景・絵・単色）。対応OSが Android 11 以上なので、画像版は置かない
- 絵は `drawable/ic_launcher_foreground.xml`、単色は `drawable/ic_launcher_monochrome.xml`
- 絵は端末がどの形に切り抜いても欠けない範囲（中央の直径66）に収めた
- 明るいテーマの起動画面では端末がアイコンの地を省き、輪の白が抜けた。地の色を指定して残した
