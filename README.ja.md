# Quest Library Backoff 1.1.1

[v1.1.1 の APK をダウンロード](https://github.com/KeisXR/quest-library-backoff/releases/download/v1.1.1/QuestLibraryBackoff.apk) · [English](README.md)

Meta アカウント未設定時、Quest のシステムバーがユーザー ID を取得できないまま
再試行を繰り返す問題を軽減し、標準ライブラリにローカルアプリを表示する Vector モジュールです。
[Prism の調査](https://github.com/MIXIDtheSilly/Prism/blob/ae6b15429bb977a715cd90337f5a95a5e1a07364/docs/m1-progress.md#L312-L323)
と [WAIT_FOR_USER_ID](https://github.com/MIXIDtheSilly/Prism/blob/ae6b15429bb977a715cd90337f5a95a5e1a07364/tools/compat.py#L355-L388)
を参考に、実機の DEX に合わせて Java で実装しました。

## 対応範囲

- 実機確認は Quest 3、Vector 2.2 (3080)、Library 1049.0.0.221.539 (723601519)。
- OCMS は 1049.0.0.226.1665 (585115580)。確認した OCMS.apk の SHA-256 は
  `DE5C98C4AA5F1804C71B16804543B2BB83C430D090A50E9C0C682C9954DC3FD4`。
- 対象はユーザー 0 の `com.oculus.panelapp.library` と `com.oculus.ocms` のメインプロセス。
  標準 APK、アカウント、system_server、他の Vector モジュールには変更を加えません。
- 確認した Library APK の SHA-256 は `503D99AC863CEF5BACEED6338AB9908414585AB959FD00263EF2CBF8DADE7F36`。
  実行時に classes.dex のサイズと CRC32、コンストラクターとインターフェースの型を確認します。
  OTA で DEX が変わると該当プロセスの処理をスキップするため、負荷や表示問題が再発する可能性があります。

この版の X.0DQ.invokeSuspend はバイト位置 0x0cc8 から A04.invoke() を呼び出し、
null または長さゼロの場合に同じ位置へ戻ります。ActiveImmersiveRepositoryImpl の
コンストラクターの第8引数 (X.0H9) をラップし、ID が空のときだけ呼び出し元の
ワーカースレッドで 1000 ms 待機します。待機中はこのワーカーを占有し、ログイン直後の
ID 反映が最大で約1秒遅れる場合があります。ID の保存、偽装、ログ出力は行いません。

## 標準ライブラリへの登録

[Prism の OCMS 対策](https://github.com/MIXIDtheSilly/Prism/blob/ae6b15429bb977a715cd90337f5a95a5e1a07364/tools/compat.py#L179-L350)
を参考に、端末上の LocalAppDataRepository の初回スキャン完了後、
インストール済みのサイドロードアプリと指定したシステムアプリを AppManagerProxy.A08 に渡します。
MDM 経由の項目は追加対象から除外します。標準 Library の UID からの照会に限り、
ブラウザなどの未分類のシステムアプリを通常の一覧に含めます。アプリの購入権限は付与しません。
エラーのない空の Store 取得結果は、完了処理に渡すコピーのみ取得済みとして扱います。

今回の端末は WAITING_FOR_USER_LOGIN のままでもローカル一覧が表示されました。
ストア照会の結果や OVRLibrary の個別問い合わせは空のままの場合があります。
ストア連携やログイン必須アプリの利用を保証するものではありません。

## v1.1.1 のシステムアプリ選定

再試行の抑制とローカルアプリの登録は、MIXIDtheSilly 氏の Prism の調査と実装に着想を得ています。
旧版では Prism の一覧を使用していました。v1.1.1 では Quest 3 実機（ビルド `53145330044500520`）で
次の2つのコマンドを実行し、有効なシステムアプリとランチャー登録のあるアプリを照合して選び直しました。

```sh
adb shell pm list packages -s -e --user 0
adb shell cmd package query-activities --user 0 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER
```

該当した10件から Android の画面2件、標準タイルで表示済みのチャット・カメラ・ファイル・設定の4件、
アプリ本体を含まない仮パッケージ1件を除きました。以下の3件を固定リストにしています。

| アプリ | パッケージ | 起動用 Activity |
| --- | --- | --- |
| ブラウザ | `com.oculus.browser` | `.OculusLauncherActivity` |
| ギャラリー | `com.oculus.hzosgallery` | `.HzOSGalleryActivity` |
| ストア | `com.oculus.store` | `.StoreActivity` |

サイドロードアプリの選別条件は変えていません。ストアを表示できても、利用にはログインが必要な場合があります。
v1.1.1 は端末の登録内容との照合、JVM テスト、APK 署名検証まで実施しました。以下の表示確認と負荷の実測値は旧版のものです。

## 導入

root と Vector が動作する端末が対象です。事前に ADB からモジュールを無効化できることを確認してください。
v1.1.1 は v1.1 と同じ Android デバッグ鍵で署名しています。設定画面はありません。
ダウンロードした APK のあるフォルダーで次のコマンドを実行します。

```powershell
adb install -r QuestLibraryBackoff.apk
```

Vector Manager で Quest Library Backoff を有効にし、Library と OCMS の両方を選択してください。
CLI で設定する場合は以下を使用します。CPU 対策のみの場合は下の「CPU 対策だけ残す」を参照してください。

```powershell
adb shell "su -c '/data/adb/modules/zygisk_vector/cli scope set dev.keixr.librarybackoff com.oculus.panelapp.library/0 com.oculus.ocms/0'"
adb shell "su -c '/data/adb/modules/zygisk_vector/cli modules enable dev.keixr.librarybackoff'"
```

以前に Library を無効化していた場合のみ、`adb shell pm default-state --user 0 com.oculus.panelapp.library` で戻します。
Vector が読み込まれた状態で OCMS、Library の順でプロセスを再起動し、Meta ボタンから標準ライブラリを確認します。

## ソースからのビルド

Windows、JDK 17 (JAVA_HOME)、Android SDK 34、Build Tools 35.0.0、標準の Android
デバッグ鍵を使用します。初回ビルドで Xposed API 82 を取得し SHA-256 を照合します。
API はコンパイル専用です。build.ps1 は JVM テストと署名検証も実行します。

```powershell
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\build.ps1
adb install -r out/QuestLibraryBackoff.apk
```

署名鍵が違う APK には上書きできません。配布版から自前ビルドに切り替える場合は先に配布版をアンインストールしてください。
インストール後は上記の Vector 設定を行います。

## 動作確認
Meta ボタンからライブラリとシステムバーを開き、閉じてから以下で確認できます。
ログはプロセス起動直後に確認してください。計測には Python 3 と root 権限が必要です。

```powershell
adb logcat -d -s QuestLibBackoff
python measure.py "SERIAL" --seconds 30
```

`SERIAL` は `adb devices` に表示される対象端末の識別子に置き換えてください。

## 2027-01-01 実機テスト（1.1）

OCMS と Library を順に再起動し、RinCast のプロセスを維持した状態で確認しました。
OCMS の起動時スキャンは14件、登録処理は14件。標準ライブラリの問い合わせに対して
通常枠で3件（ブラウザを含む）、提供元不明で11件（RinCast を含む）が返りました。
表示段階では「すべて」に多数のアプリが並び、「提供元不明」には1件のみ残りました。
ユーザーが RinCast とブラウザの両方の表示を確認しました。

併用中の [QuestNavigatorMods](https://github.com/OrfiDev/QuestNavigatorMods) 1.0.171 は
起動ショートカットのあるアプリを「すべて」に移す機能があります。
実機のユーザーアプリ11件中、起動用 Activity がないのは本モジュールだけでした。
UX Patcher と Navigator Mods を外した場合の表示は未検証です。

初回の操作前後30.15秒の Library 発通信は83.22件/秒。続く安定時30.16秒では
30件（0.99件/秒）、Library CPU は1コアの0.07%、system_server は0.83%でした。
テストは未ログインの実機で行いました。本体再起動、ログイン後の同期、空の Store 取得結果の
コールバック、表示された全アプリの起動は未検証です。Lightning Launcher の自動起動は維持しました。

## 2027-01-01 実機テスト（1.0、CPU 対策のみ）

フックの登録、プロバイダーの置換、空 ID での待機をログで確認しました。
ユーザーが標準ライブラリとシステムバーの両方を表示できることを確認しました。
メニューの表示・復帰を含む最初の30.22秒間は 63.30 件/秒でした。
次の表は RinCast 207 Hz の安定区間で、前回の記録と比較しています。

| 指標 | 前回の未修正 | 今回の適用後 |
| --- | ---: | ---: |
| Library 発の BC_TRANSACTION / 秒（全宛先） | 6,398 | 1.06 |
| Library CPU（1コア比） | 25.71% | 0.07% |
| system_server CPU（1コア比） | 56.82% | 1.13% |
| 本体 CPU | 56.09% | 37.86% |

適用後の計測は30.17秒で、Binder 件数は 6,454 から 6,486 に増加しました。
VrApi の前後31サンプルは 207〜209 FPS。給電中のためアカウント管理 API 単独の
統計は更新されません。画面内容を固定した同時比較ではなく、本体 CPU の差すべてを
モジュールの効果とは断定できません。再起動後の動作と長時間の安定性は未検証です。

## CPU 対策だけ残す

次の設定を反映後、OCMS と Library のプロセスを再起動します。OCMS 側だけ無効になります。
再度有効にする場合は導入手順の scope set で両パッケージを指定します。

```powershell
adb shell "su -c '/data/adb/modules/zygisk_vector/cli scope set dev.keixr.librarybackoff com.oculus.panelapp.library/0'"
```

## アンインストール

Vector で無効化してからモジュールを削除し、OCMS と Library のプロセスを再起動してください。
未ログイン状態では高負荷や一覧の欠落が再発する可能性があります。

```powershell
adb shell "su -c '/data/adb/modules/zygisk_vector/cli modules disable dev.keixr.librarybackoff'"
adb uninstall dev.keixr.librarybackoff
```

## ライセンス

Quest Library Backoff は [MIT ライセンス](LICENSE) で公開しています。Copyright (c) 2027 KeisXR.
Prism などの第三者のプロジェクトには、それぞれのライセンスが適用されます。
