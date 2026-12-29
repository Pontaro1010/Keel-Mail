# Security Policy / セキュリティポリシー

## Reporting a vulnerability / 脆弱性の報告

Keel-Mail handles email account credentials. If you find a security issue, **do not post it in a public issue**; report it privately via GitHub [Private vulnerability reporting](https://github.com/Pontaro1010/Keel-Mail/security/advisories/new).

Keel-Mail はメールアカウントの認証情報を扱うアプリです。セキュリティ上の問題を見つけた場合は、**公開 Issue には書かず**、GitHub の [Private vulnerability reporting](https://github.com/Pontaro1010/Keel-Mail/security/advisories/new) から非公開で報告してください。

Please include the following in your report:

報告には以下を含めてください:

- A summary of the issue and its impact / 問題の概要と影響範囲
- Steps to reproduce (without credentials or personal information) / 再現手順（認証情報や個人情報は含めないでください）
- Affected version, device, and Android version / 対象バージョン・端末・Android バージョン

## Supported versions / サポート対象

Only the latest release is supported.

最新リリースのみをサポート対象とします。

## Notes for users / 利用者への注意

- Download APKs from this repository's Releases and verify them against `SHA256SUMS.txt`.
  APK は本リポジトリの Releases から取得し、`SHA256SUMS.txt` でチェックサムを確認してください。
- APKs marked as debug-signed are not official distribution builds.
  debug 署名と明記された APK は正式配布用ではありません。
- Use an app password for your mail account where possible.
  メールアカウントには、可能であればアプリパスワードを使用してください。
