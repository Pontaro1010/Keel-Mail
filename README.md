# Keel Mail

[![Android APK](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml/badge.svg)](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Keel Mail は、IMAPメールとカレンダーの予定をまとめて扱うAndroidアプリです。

## ダウンロード

APK は [GitHub Releases](https://github.com/Pontaro1010/Keel-Mail/releases) から取得し、`SHA256SUMS.txt` でチェックサムを確認してください。debug 署名と明記された APK は正式配布用ではありません。

## 主な機能

- 複数のIMAPアカウント、受信トレイの整理、SMTPでの返信に対応しています。
- 端末内カレンダーとCalDAVカレンダーに対応し、月・年・日表示ができます。
- 予定のリマインダー、カレンダー色の選択、週／月表示の設定ができます。
- メールとカレンダーのホーム画面ウィジェット（カード／ミニマル／コンパクト）があり、色はアプリのテーマに追従します。
- 日本語・英語を含む複数言語に対応しています。

## 動作要件

- Android 8.0 (API 26) 以降。
- 現在のプロジェクト構成をビルドするには Android SDK Platform 37 が必要です。
- JDK 25（`gradle/gradle-daemon-jvm.properties` を参照）。

## ビルドとテスト

Android Studio でプロジェクトを開くか、リポジトリのルートで次のコマンドを実行してください:

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

`local.properties` は環境固有のファイルで、Git の管理対象外です。ローカルSDK向けの内容は Android Studio が生成できます。カレンダーアクセスや通知の実行時権限は、アプリの利用時に必要に応じて確認してください。

## メールOAuth

OutlookアカウントはOAuth 2.0 Authorization Code + PKCEで追加できます。Gmail OAuthは実験中のため通常のアカウント追加画面には表示されません。**設定 → アプリ情報**でバージョンを10回タップして開発者設定を表示し、そこからGmailでサインインしてください。Keel MailはリフレッシュトークンをAndroid Keystoreで暗号化して保存し、IMAPとSMTPにはXOAUTH2を使用します。

GmailのOAuth同意画面は現在「テスト中」です。テストユーザーに登録されていないアカウントではGoogleによりサインインがブロックされます。Google Android OAuthは逆順クライアントIDの `com.googleusercontent.apps.645719227584-5gtlg8fcf1umuj1mr83p4q8jjms6lpa7:/oauth2redirect` を使います。`Error 400: invalid_request`（“Custom URI scheme is not enabled for your Android client”）が出た場合は、ブラウザでGoogle Cloud Consoleを開き、**Google Auth Platform → Clients** からアプリのAndroid OAuthクライアントを選択し、**Advanced settings → Enable custom URI scheme** を有効にして保存してください。この修正にWeb OAuthクライアントの作成やリダイレクトURIの登録は不要です。Microsoftは登録済みの `msauth://top.shotaro.keel/E6PJyYFPEYxke1YVh1jxuafgKFI%3D` と `common` authorityを使います。

## リリース手順

`v*` タグを push すると GitHub Actions が APK をビルドし、GitHub Release に添付します。Actions タブから手動実行（`workflow_dispatch`）して、タグ名を入力することもできます。

```sh
git tag v0.2.0
git push origin v0.2.0
```

署名付きリリースAPKをビルドするには、リポジトリの Actions シークレットに `ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` を登録してください。シークレットが未登録の場合、ワークフローは debug 署名の APK を生成し、その旨をリリースノートに明記します。

## 貢献とセキュリティ

貢献方法は [CONTRIBUTING.md](CONTRIBUTING.md)、脆弱性の報告方法は [SECURITY.md](SECURITY.md) を参照してください。

## ライセンス

[MIT License](LICENSE)

---

Keel Mail is an Android email and calendar app that brings IMAP mail and calendar events together.

## Download

Download the APK from [GitHub Releases](https://github.com/Pontaro1010/Keel-Mail/releases) and verify it against `SHA256SUMS.txt`. APKs marked as debug-signed are not official distribution builds.

## Features

- Multiple IMAP accounts, inbox organization, and SMTP replies.
- Device calendars and CalDAV calendars, with month, year, and day views.
- Event reminders, selectable calendar colors, and configurable week/month presentation.
- Mail and calendar home-screen widgets with card, minimal, and compact styles; widget colors follow the app theme.
- Available in multiple languages, including English and Japanese.

## Requirements

- Android 8.0 (API 26) or later.
- Android SDK Platform 37 to build the current project configuration.
- JDK 25 (see `gradle/gradle-daemon-jvm.properties`).

## Build and test

Open the project in Android Studio, or run these commands from the repository root:

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

`local.properties` is machine-specific and ignored by Git. Android Studio can generate it for the local SDK. Check calendar and notification runtime permissions as needed when using the app.

## Mail OAuth

Outlook accounts can be added with OAuth 2.0 Authorization Code + PKCE. Gmail OAuth is experimental and hidden from normal account setup; open **Settings → App info** and tap the version ten times to reveal the developer options, then start Gmail sign-in there. Keel Mail stores refresh tokens encrypted with Android Keystore and uses XOAUTH2 for IMAP and SMTP.

Gmail's OAuth consent screen is currently in Testing. Google blocks sign-in for accounts that are not listed as test users. Google Android OAuth uses the reverse-client-ID redirect `com.googleusercontent.apps.645719227584-5gtlg8fcf1umuj1mr83p4q8jjms6lpa7:/oauth2redirect`. To fix `Error 400: invalid_request` (“Custom URI scheme is not enabled for your Android client”), open Google Cloud Console in a browser, go to **Google Auth Platform → Clients**, select the app's Android OAuth client, enable **Advanced settings → Enable custom URI scheme**, and save. No separate Web OAuth client or redirect-URI registration is needed for this fix. Microsoft uses the registered `msauth://top.shotaro.keel/E6PJyYFPEYxke1YVh1jxuafgKFI%3D` redirect and the `common` authority.

## Release

Pushing a `v*` tag builds the APK with GitHub Actions and attaches it to a GitHub Release. You can also run the workflow manually from the Actions tab (`workflow_dispatch`) and enter a tag name.

```sh
git tag v0.2.0
git push origin v0.2.0
```

To build a signed release APK, add `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` as repository Actions secrets. If the secrets are missing, the workflow builds a debug-signed APK and says so in the release notes.

## Contributing and security

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to contribute and [SECURITY.md](SECURITY.md) for how to report vulnerabilities.

## License

[MIT License](LICENSE)
