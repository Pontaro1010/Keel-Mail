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

## Mail OAuth / メールOAuth

Outlook accounts can be added with OAuth 2.0 Authorization Code + PKCE. Gmail OAuth is experimental and hidden from normal account setup; open **Settings → App info** and tap the version ten times to reveal the developer options, then start Gmail sign-in there. Keel Mail stores refresh tokens encrypted with Android Keystore and uses XOAUTH2 for IMAP and SMTP.

Gmail's OAuth consent screen is currently in Testing. Google blocks sign-in for accounts that are not listed as test users. Google Android OAuth uses the reverse-client-ID redirect `com.googleusercontent.apps.645719227584-5gtlg8fcf1umuj1mr83p4q8jjms6lpa7:/oauth2redirect`. To fix `Error 400: invalid_request` (“Custom URI scheme is not enabled for your Android client”), open Google Cloud Console in a browser, go to **Google Auth Platform → Clients**, select the app's Android OAuth client, enable **Advanced settings → Enable custom URI scheme**, and save. No separate Web OAuth client or redirect-URI registration is needed for this fix. Microsoft uses the registered `msauth://top.shotaro.keel/E6PJyYFPEYxke1YVh1jxuafgKFI%3D` redirect and the `common` authority.

Gmail OAuthは実験中のため通常のアカウント追加画面には表示されません。**設定 → アプリ情報**でバージョンを10回タップして開発者設定を表示し、そこからGmailでサインインしてください。OAuth同意画面が「テスト中」のため、テストユーザーに登録されていないアカウントではGoogleによりサインインがブロックされます。Google Android OAuthは逆順クライアントIDの `com.googleusercontent.apps.645719227584-5gtlg8fcf1umuj1mr83p4q8jjms6lpa7:/oauth2redirect` を使います。`Error 400: invalid_request`（“Custom URI scheme is not enabled for your Android client”）が出た場合は、ブラウザでGoogle Cloud Consoleを開き、**Google Auth Platform → Clients** からアプリのAndroid OAuthクライアントを選択し、**Advanced settings → Enable custom URI scheme** を有効にして保存してください。この修正にWeb OAuthクライアントの作成やリダイレクトURIの登録は不要です。Microsoftは登録済みの `msauth://top.shotaro.keel/E6PJyYFPEYxke1YVh1jxuafgKFI%3D` と `common` authorityを使います。

## Security / セキュリティ

Use your own mail and CalDAV credentials. Do not commit credentials, signing keys, `local.properties`, or production secrets. Report security issues privately to the repository maintainer rather than including account details or server logs in a public issue.

メール／CalDAVの認証情報は各自のものを使用してください。認証情報、署名鍵、`local.properties`、本番用シークレットはコミットしないでください。公開Issueにはアカウント情報やサーバーログを記載しないでください。

## License / ライセンス

No license has been selected yet. Until a `LICENSE` file is added, reuse and redistribution are not granted by this repository. Choose and add a license before inviting contributions.

ライセンスは未設定です。`LICENSE` ファイルが追加されるまでは、再利用・再配布の許諾はありません。コントリビューションを受け付ける前にライセンスを選択してください。