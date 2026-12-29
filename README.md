# Keel Mail

[![Android APK](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml/badge.svg)](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Keel Mail is an Android email and calendar app that brings IMAP mail and calendar events together.

Keel Mail は、IMAPメールとカレンダーの予定をまとめて扱うAndroidアプリです。

## Download / ダウンロード

Download the APK from [GitHub Releases](https://github.com/Pontaro1010/Keel-Mail/releases) and verify it against `SHA256SUMS.txt`. APKs marked as debug-signed are not official distribution builds.

APK は [GitHub Releases](https://github.com/Pontaro1010/Keel-Mail/releases) から取得し、`SHA256SUMS.txt` でチェックサムを確認してください。debug 署名と明記された APK は正式配布用ではありません。

## Features / 主な機能

- Multiple IMAP accounts, inbox organization, and SMTP replies.
  複数のIMAPアカウント、受信トレイの整理、SMTPでの返信に対応しています。
- Device calendars and CalDAV calendars, with month, year, and day views.
  端末内カレンダーとCalDAVカレンダーに対応し、月・年・日表示ができます。
- Event reminders, selectable calendar colors, and configurable week/month presentation.
  予定のリマインダー、カレンダー色の選択、週／月表示の設定ができます。
- Mail and calendar home-screen widgets with card, minimal, and compact styles; widget colors follow the app theme.
  メールとカレンダーのホーム画面ウィジェット（カード／ミニマル／コンパクト）があり、色はアプリのテーマに追従します。
- Available in multiple languages, including English and Japanese.
  日本語・英語を含む複数言語に対応しています。

## Requirements / 動作要件

- Android 8.0 (API 26) or later. / Android 8.0 (API 26) 以降。
- Android SDK Platform 37 to build the current project configuration.
  現在のプロジェクト構成をビルドするには Android SDK Platform 37 が必要です。
- JDK 25 (see `gradle/gradle-daemon-jvm.properties`).
  JDK 25（`gradle/gradle-daemon-jvm.properties` を参照）。

## Build and test / ビルドとテスト

Open the project in Android Studio, or run these commands from the repository root:

Android Studio でプロジェクトを開くか、リポジトリのルートで次のコマンドを実行してください:

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

`local.properties` is machine-specific and ignored by Git. Android Studio can generate it for the local SDK installation. Runtime permissions for calendar access and notifications are requested by the app when needed.

`local.properties` は環境固有のファイルで、Git の管理対象外です。ローカルSDK向けの内容は Android Studio が生成できます。カレンダーアクセスや通知の実行時権限は、必要なタイミングでアプリが要求します。

## Release / リリース手順

Pushing a `v*` tag builds the APK with GitHub Actions and attaches it to a GitHub Release. You can also run the workflow manually (`workflow_dispatch`) from the Actions tab: providing a tag creates a Release, while leaving it empty creates only an artifact.

`v*` タグを push すると GitHub Actions が APK をビルドし、GitHub Release に添付します。Actions タブから手動実行（`workflow_dispatch`）もでき、タグを指定すれば Release を作成し、空欄なら Artifact のみ作成します。

```sh
git tag v0.2.0
git push origin v0.2.0
```

To build a signed release APK, add `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` under Settings > Secrets and variables > Actions. Without them, a debug-signed APK is attached and the release notes say so.

署名付き release APK にするには、Settings > Secrets and variables > Actions に `ANDROID_KEYSTORE_BASE64` / `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD` を登録してください。未登録の場合は debug 署名 APK が添付され、Release ノートにその旨が明記されます。

## Security / セキュリティ

Use your own mail and CalDAV credentials. Do not commit credentials, signing keys, `local.properties`, or production secrets. Report security issues privately (see [SECURITY.md](SECURITY.md)) rather than including account details or server logs in a public issue.

メール／CalDAVの認証情報は各自のものを使用してください。認証情報、署名鍵、`local.properties`、本番用シークレットはコミットしないでください。セキュリティ上の問題は、公開Issueにアカウント情報やサーバーログを書かず、[SECURITY.md](SECURITY.md) の手順で非公開に報告してください。

## Contributing / 貢献

See [CONTRIBUTING.md](CONTRIBUTING.md).

[CONTRIBUTING.md](CONTRIBUTING.md) を参照してください。

## License / ライセンス

This project is licensed under the [MIT License](LICENSE).

本プロジェクトは [MIT License](LICENSE) の下で公開されています。
