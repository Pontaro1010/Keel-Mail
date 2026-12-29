# Keel Mail

Keel Mail is an Android email and calendar app that brings IMAP mail and calendar events together.

Keel Mail は、IMAPメールとカレンダーの予定をまとめて扱うAndroidアプリです。

## Features / 主な機能

- Multiple IMAP accounts, inbox organization, and SMTP replies.
- Device calendars and CalDAV calendars, with month, year, and day views.
- Event reminders, selectable calendar colors, and configurable week/month presentation.
- Mail and calendar home-screen widgets with card, minimal, and compact styles; widget colors follow the app theme.
- 日本語・英語を含む複数言語に対応しています。

## Requirements / 動作要件

- Android 8.0 (API 26) or later.
- Android SDK Platform 37 to build the current project configuration.
- Android Studio with a compatible bundled JDK, or a compatible local Java/Android SDK setup.

## Build and test / ビルドとテスト

Open the project in Android Studio, or run these commands from the repository root:

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

`local.properties` is machine-specific and ignored by Git. Android Studio can generate it for the local SDK installation. Runtime permissions for calendar access and notifications are requested by the app when needed.

## Security / セキュリティ

Use your own mail and CalDAV credentials. Do not commit credentials, signing keys, `local.properties`, or production secrets. Report security issues privately to the repository maintainer rather than including account details or server logs in a public issue.

メール／CalDAVの認証情報は各自のものを使用してください。認証情報、署名鍵、`local.properties`、本番用シークレットはコミットしないでください。公開Issueにはアカウント情報やサーバーログを記載しないでください。

## License / ライセンス

No license has been selected yet. Until a `LICENSE` file is added, reuse and redistribution are not granted by this repository. Choose and add a license before inviting contributions.

ライセンスは未設定です。`LICENSE` ファイルが追加されるまでは、再利用・再配布の許諾はありません。コントリビューションを受け付ける前にライセンスを選択してください。