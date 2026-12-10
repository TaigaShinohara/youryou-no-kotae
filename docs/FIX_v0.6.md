# 容量のこたえ v0.6.0 修正記録（実装UX審査 v2 の指摘12件・全件対応）

日付: 2026-12-02
対象: v0.6.0（versionCode 6）／前版 v0.5.0（versionCode 5）
発端: docs/UX_REVIEW_v2_IMPL.md（条件付き合格、指摘12件＝重大2／中4／軽6）。本人が「合格条件＋中・軽も全部直す」を選択し、UX-03 も改訂込みで解消した
正本: docs/CONCEPT_v3.md、docs/FLOW_v2.md（本修正で改訂）、design/DESIGN_A_M3.md（本修正でラベル追随）
審査記録（UX_REVIEW_v2_IMPL.md）は履歴として無変更

## 指摘ごとの対応

### UX-01（重大・合格条件）→ 解消
- 採った案: **(b)**。「本当に空いた」を **「このアプリでゴミ箱へ移した量」**（累計・端末内記録）に置き換え、定義は画面のラベルそのものにした。「実際に空いた量」とは言わない（ゴミ箱の中身は OS のゴミ箱に残っており、そちらは第2の数字「ゴミ箱の中」が担う。2数字の分離は維持）
- 書き手の実装: 手動・おまかせ共通。`launchTrash`／`launchOmakase` が移動量を `pendingTrashBytes` に控え、OS ダイアログ承認（RESULT_OK）時にだけ `MainActivity.addTrashedByApp` が加算する。加算ロジックは `CandidateLogic.newTrashedTotal` に分離し単体テスト対象にした。キャンセル時は加算しない
- 保存キー: 新規 `trashedTotalBytes`。旧 `freedBytes`（v0.4 以前の「完全削除で空いた量」）は定義が違うため引き継がない（旧キーは読まない）
- テスト: `trashedTotalAccumulatesAcrossMoves`（手動→おまかせの順で累積）／`trashedTotalNeverShrinks`、画面テストで新ラベルの存在と旧ラベル「本当に空いた」の不在を検証

### UX-02（重大・合格条件）→ 解消
- `MediaStoreRepository.loadTrashed()` に **Downloads コレクションの照会を追加**（MATCH_ONLY trashed）。件数・容量・一覧・復元はこの一覧が正なので、インストーラを含む全種別が「空いた」画面に出るようになった
- 写像を純関数 `MediaStoreRepository.trashedCandidates(images, videos, downloads)` に分離：ダウンロードの `.apk` は INSTALLER、それ以外は OLD_DOWNLOAD、画像は LARGE_PHOTO、動画は LARGE_VIDEO
- テスト: 新規 `TrashedMappingTest`（3件）— おまかせ対象のインストーラがゴミ箱データに INSTALLER として現れ、件数・容量に含まれることを担保

### UX-03（中）→ 解消（案 (a)+(b) 併用、本人の「全部直す」選択により FLOW_v2 改訂込み）
- おまかせ確認シートに **種別内訳**（インストーラ○件・スクショ○件・古いダウンロード○件）を追加（(b)）
- **「中身を見る」導線**を追加：押すと対象の名前一覧がその場で開く（再押下で閉じる）。初期状態は閉じており、主の流れ（2タップ）は変えていない（(a)）
- FLOW_v2 の「合計だけ」記述をこの形に改訂した
- テスト: `omakaseSheetShowsBreakdownAndPeekableNames` — 内訳の表示、名前一覧が初期は GONE でトグル後に VISIBLE になること、完全削除の不在を検証

### UX-04（中）→ 解消
- MacSouji の補助ルールを移植：`CharacterLogic.moodFor(totalBytes, freeRatio)` を追加。端末の空き割合が **10%未満**の逼迫時は、候補総量だけでは LIGHT にせず最低 NORMAL に留める。逼迫だけでは HEAVY にはしない。空き割合が読めない時は候補総量のみで従来通り
- MainActivity は `StatFs`（データ領域）の availableBytes / totalBytes から割合を渡す
- テスト: `squeezedDeviceNeverReadsLight`／`pressureBoundaryAndNullFreeRatio`（10%ちょうどは逼迫扱いしない、null は従来動作）／`pressureAloneNeverMakesHeavy`

### UX-05＋UX-12（中・軽、一体で）→ 解消
- ［残す］済み候補は **詳細のカテゴリ行・件数から除外**（`CandidateLogic.activeItems` で組む）。残した分は詳細の末尾 **「残したもの」一覧** に寄せ、決めたことが画面に残る形にした
- 残したカードの段階チップは **「残した」** に変わる（`CandidateLogic.tierChipText`）。「A・おまかせ対象」とは出ない（UX-12）
- 残した一覧では ［もどす］ で残すを取り消せる。カテゴリ画面側は未決定の候補だけを表示する
- テスト: `keptItemsLeaveCategoryCounts`（件数除外と残した一覧の両方）／`keptCardChipSaysKeptNotOmakaseTarget`

### UX-06（中）→ 解消
- 「見えている範囲」を許可の組み合わせで出し分け（純関数 `ScopeLogic.textFor`）：
  - API 33+：画像のみ→「写真」、動画のみ→「動画」、両方→「写真・動画」。**ダウンロードは言わない**（メディア許可だけでは他アプリのダウンロードは見えないため）
  - API 30–32：従来ストレージ許可がある時は「写真・動画・ダウンロード」（この許可はダウンロードもカバーする）
  - 許可なし→「まだ許可がありません」
- テスト: `scopeTextNamesOnlyCoveredRanges`（5組み合わせ）

### UX-07（軽）→ 解消
- おまかせシートの文言を「ゴミ箱へ移すだけです。**30日は戻せます**」に統一（手動シートの「30日は復元できます」と期限の明示を揃えた）
- テスト: おまかせシート検証に「30日は戻せます」を追加

### UX-08（軽）→ 解消
- safe 0件時の一言を理由別に分けた（`CandidateLogic.omakaseEmptyLine`）：
  - 残したものだけが残っている →「残したものだけが、残っているよ」
  - 未決定が写真・動画・重複ばかり →「写真と動画は、ここでは動かさないよ」
  - それ以外（バックアップなしで B に落ちた A 種別など）→「おまかせで空けられるものは、今はないよ」
- テスト: `omakaseEmptyLineSplitsByReason`（3ケース）

### UX-09（軽）→ 解消（文書のみ、実装は変えていない）
- FLOW_v2 の「数字はこの画面（空いた）だけ」を **「いま画面に数字は置かない（数字は詳細・空いたの奥。詳細の件数・容量とカードの容量チップは判断材料として出す）」** に修正。あわせて UX-01 の新ラベルと UX-03 のシート改訂も FLOW_v2 に反映した

### UX-10（軽）→ 解消
- OS 確認ダイアログのキャンセル時（おまかせ／手動ゴミ箱／復元 共通）に Snackbar で **「やめておいたよ」** を出す。累計カウンタは加算しない（UX-01 と整合）

### UX-11（軽）→ 解消
- DESIGN_A_M3.md のナビラベルを v3 の **「いま／詳細／空いた」** に更新（他画面の列挙にある「仕分け」も「詳細」に追随）

## テスト・ビルド結果

- 単体テスト **35件全合格**（JUnitCore 直接実行方式）：CandidateLogicTest 21件（旧15＋UX-01×2・UX-05・UX-12・UX-08・UX-06）／CharacterLogicTest 6件（旧3＋UX-04×3）／MainActivityTest 5件（UX-01 ラベル・UX-03 シートに更新）／TrashedMappingTest 3件（新規・UX-02）。検証を消して通した箇所はない（おまかせシートの「名前は出ない」検証は、UX-03 の仕様変更に合わせ「初期は隠れている→トグルで見える」検証に置き換えた）
- assembleDebug / assembleRelease 成功（lintVital は既知問題のため従来通り除外）
- APK: 容量のこたえ_6.apk（versionCode 6 / versionName 0.6.0、aapt 検証済み）。署名証明書 SHA-256 は v0.5 と同一（d700d3c9…a74ea）＝上書きインストール可能。交付コピーはビルド成果物と md5 一致

## 守ったもの

- コンセプト v3 の核：完全削除なし（不在テスト継続）、おまかせは safe のみ、禅のいま画面（数字・候補リストなし）
- minimal 削減結果：追加した文言は内訳・一言とも短文のみで、重複表示は増やしていない
- M3 の語彙：新しい色・形・フォントは追加していない（「残したもの」行・一覧は既存の行／カード様式の流用）

## 未確認事項（実機確認は引き続き未実施）

- 実機での見え方・実挙動は v0.5 から引き続き未確認：キャラ描画と空き割合ルールの体感、おまかせシートの内訳＋中身一覧の混み具合、Downloads のゴミ箱照会・復元の実挙動、権限の組み合わせごとの可視範囲（UX-06 は文言側の正直化までで、可視範囲そのものの実機確認は未実施）
- 累計カウンタは端末内記録ベース：アプリのデータ消去や再インストールで 0 に戻る（定義上「このアプリで移した量」の記録であり、OS 側の実空き量ではない）
- 人間の初見検証（3秒／無読／親指テスト）は未実施
