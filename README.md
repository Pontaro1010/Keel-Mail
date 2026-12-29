# Keel Mail

[![Android APK](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml/badge.svg)](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Keel Mail is an Android email and calendar app that brings IMAP mail and calendar events together.

Keel Mail は、IMAPメールとカレンダーの予定をまとめて扱うAndroidアプリです。

## Download / ダウンロード

APK は [GitHub Releases](https://github.com/Pontaro1010/Keel-Mail/releases) から取得できます。`SHA256SUMS.txt` でチェックサムを確認してください。debug 署名と明記された APK は正式配布用ではありません。

## Features / 主な機能

- Multiple IMAP accounts, inbox organization, and SMTP replies.
- Device calendars and CalDAV calendars, with month, year, and day views.
- Event reminders, selectable calendar colors, and configurable week/month presentation.
- Mail and calendar home-screen widgets with card, minimal, and compact styles; widget colors follow the app theme.
- 日本語・英語を含む複数言語に対応しています。

## Requirements / 動作要件

- Android 8.0 (API 26) or later.
- Android SDK Platform 37 to build the current project configuration.
- JDK 25 (see `gradle/gradle-daemon-jvm.properties`).

## Build and test / ビルドとテスト

Open the project in Android Studio, or run these commands from the repository root:

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

`local.properties` is machine-specific and ignored by Git. Android Studio can generate it for the local SDK installation. Runtime permissions for calendar access and notifications are requested by the app when needed.

## Release / リリース手順

`v*` タグを push すると GitHub Actions が APK をビルドし、GitHub Release に添付します。Actions タブから手動実行 (`workflow_dispatch`) もでき、タグを指定すれば Release を作成、空欄なら Artifact のみ作成します。

```sh
git tag v0.2.0
git push origin v0.2.0
```

署名付き release APK にするには、リポジトリの Settings > Secrets and variables > Actions に `ANDROID_KEYSTORE_BASE64` / `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD` を登録してください。未登録の場合は debug 署名 APK が添付され、Release ノートにその旨が明記されます。

## Security / セキュリティ

Use your own mail and CalDAV credentials. Do not commit credentials, signing keys, `local.properties`, or production secrets. Report security issues privately (see [SECURITY.md](SECURITY.md)) rather than including account details or server logs in a public issue.

メール／CalDAVの認証情報は各自のものを使用してください。認証情報、署名鍵、`local.properties`、本番用シークレットはコミットしないでください。公開Issueにはアカウント情報やサーバーログを記載しないでください。

## Contributing / 貢献

[CONTRIBUTING.md](CONTRIBUTING.md) を参照してください。

## License / ライセンス

This project is licensed under the [MIT License](LICENSE).

本プロジェクトは [MIT License](LICENSE) の下で公開されています。
