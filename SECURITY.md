# セキュリティポリシー

## 脆弱性の報告

Keel Mail はメールアカウントの認証情報を扱うアプリです。セキュリティ上の問題を見つけた場合は、**公開 Issue には書かず**、GitHub の [Private vulnerability reporting](https://github.com/Pontaro1010/Keel-Mail/security/advisories/new) から非公開で報告してください。

報告には以下を含めてください:

- 問題の概要と影響範囲
- 再現手順（認証情報や個人情報は含めないでください）
- 対象バージョン・端末・Android バージョン

## サポート対象

最新リリースのみをサポート対象とします。

## 利用者への注意

- APK は本リポジトリの Releases から取得し、`SHA256SUMS.txt` でチェックサムを確認してください。
- debug 署名と明記された APK は正式配布用ではありません。
- メールアカウントには、可能であればアプリパスワードを使用してください。

---

# Security Policy

## Reporting a vulnerability

Keel Mail handles email account credentials. If you find a security issue, **do not post it in a public issue**; report it privately via GitHub [Private vulnerability reporting](https://github.com/Pontaro1010/Keel-Mail/security/advisories/new).

Please include the following in your report:

- A summary of the issue and its impact
- Steps to reproduce (without credentials or personal information)
- Affected version, device, and Android version

## Supported versions

Only the latest release is supported.

## Notes for users

- Download APKs from this repository's Releases and verify them against `SHA256SUMS.txt`.
- APKs marked as debug-signed are not official distribution builds.
- Use an app password for your mail account where possible.
