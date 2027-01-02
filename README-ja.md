[English README](README.md)

# Keel Mail

**メールも予定も、ひとつの落ち着いた場所に。スマホでもタブレットでも。**

[![Android APK](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml/badge.svg)](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/Pontaro1010/Keel-Mail)](https://github.com/Pontaro1010/Keel-Mail/releases/latest)

Keel Mailは、IMAPメールとカレンダーをまとめて扱える、無料・オープンソースのAndroidアプリです。専用アカウントも広告もトラッキングもありません。あるのはあなたのメールと予定、そして邪魔をしない画面だけです。

<p>
  <img src="docs/screenshots/phone-ja-inbox.jpg" width="220" alt="スマホの統合受信トレイ">
  <img src="docs/screenshots/phone-ja-message.jpg" width="220" alt="メール本文の表示">
  <img src="docs/screenshots/phone-ja-calendar.jpg" width="220" alt="カレンダーの月表示">
</p>

## インストール

[GitHub Releases](https://github.com/Pontaro1010/Keel-Mail/releases/latest)から最新のAPKをダウンロードし、`SHA256SUMS.txt`でチェックサムを確認してください。

[![Obtainiumに追加](https://img.shields.io/badge/Add%20to-Obtainium-7C4DFF?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Pontaro1010/Keel-Mail)

[Obtainium](https://github.com/ImranR98/Obtainium)を使えば、GitHub Releasesから直接アップデート通知を受け取れます。スマホで上のバッジをタップするだけで登録できます。

> debug署名と明記されたAPKは正式配布用ではありません。

## Keel Mailが他と違うところ

多くのメールアプリは、自社のサービスの中に閉じ込めようとします。Keel Mailは、今お使いのメールをそのまま使えます。

- **どんなIMAPアカウントでも** — 複数アカウントをひとつの受信トレイに統合。SMTP送信、フォルダー、検索、リッチテキスト作成に対応しています。
- **メールとカレンダーが一緒** — 端末内カレンダーとCalDAVカレンダーに対応し、年・月・日表示、リマインダー、カレンダーごとの色分けができます。受信トレイを離れずに予定を確認できます。
- **タブレットでも本気** — 大画面では2ペイン表示になり、左に一覧、右に開いたメールが並びます。
- **プライバシー重視** — 広告・解析・クラッシュ収集SDKは一切なし。平文通信とアプリバックアップは無効化され、追跡画像は確認してから読み込み、アプリ画面のスクリーンショット禁止も設定できます。
- **自分好みに調整可能** — Material Youの色、OLED向け完全な黒テーマ、アクセントカラー、文字サイズ、一覧の間隔、スワイプ操作、メールとカレンダーのホーム画面ウィジェット（カード／ミニマル／コンパクト）。
- **多言語対応** — 日本語・英語・中国語・韓国語・スペイン語。
- **オープンソース（MIT）** — コードを読んで、自分でビルドして、貢献もできます。

<p>
  <img src="docs/screenshots/tablet-ja-message.jpg" width="640" alt="タブレットの2ペイン表示">
</p>

## 動作要件

- Android 10（API 29）以降
- ソースからビルドする場合：Android SDK Platform 37とJDK 25（`gradle/gradle-daemon-jvm.properties`を参照）

## ビルドとテスト

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

`local.properties`は環境固有のファイルでGitの管理対象外です。Android StudioがローカルSDK向けに生成できます。

## リリース手順

`v*`タグをpushするとGitHub ActionsがAPKをビルドし、GitHub Releaseに添付します。Actionsタブから手動実行（`workflow_dispatch`）してタグ名を入力し、**release notes**欄に更新内容を書くこともできます。書いた内容は公開されるリリースに含まれます。

```sh
git tag v0.2.0
git push origin v0.2.0
```

署名付きリリースAPKをビルドするには、リポジトリのActionsシークレットに`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`を登録してください。シークレットが未登録の場合、ワークフローはdebug署名のAPKを生成し、その旨をリリースノートに明記します。

## 貢献とセキュリティ

貢献方法は[CONTRIBUTING.md](CONTRIBUTING.md)、脆弱性の報告方法は[SECURITY.md](SECURITY.md)を参照してください。

## ライセンス

[MIT License](LICENSE)
