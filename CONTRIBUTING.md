# Keel Mail への貢献

Keel Mail への貢献ありがとうございます。

## バグ報告・機能要望

- まず既存の Issue を検索し、重複がないか確認してください。
- バグ報告には、端末・Android バージョン・アプリのバージョン・再現手順を含めてください。
- **メールアドレス、パスワード、アプリパスワード、メール本文などの個人情報・認証情報は Issue に書かないでください。**ログを貼る場合は必ずマスクしてください。
- セキュリティ上の問題は公開 Issue ではなく [SECURITY.md](SECURITY.md) の手順で報告してください。

## 開発環境

- Android Studio（最新版推奨）
- JDK 25（`gradle/gradle-daemon-jvm.properties` の指定）
- Android SDK Platform 37

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

## Pull Request

1. リポジトリをフォークし、作業ブランチを作成してください。
2. 変更は小さく保ち、目的を PR 説明に書いてください。
3. `assembleDebug` と単体テストが通ることを確認してください（CI でも実行されます）。
4. keystore、パスワード、API キー等のシークレットをコミットしないでください。

## ライセンス

貢献いただいたコードは [MIT License](LICENSE) の下で公開されることに同意したものとみなします。

---

# Contributing to Keel Mail

Thank you for contributing to Keel Mail.

## Bug reports and feature requests

- Search existing issues first to avoid duplicates.
- Include your device, Android version, app version, and steps to reproduce in bug reports.
- **Never put personal information or credentials (email addresses, passwords, app passwords, or message contents) in an issue.** Always redact logs before posting them.
- Report security issues privately following [SECURITY.md](SECURITY.md), not in a public issue.

## Development environment

- Android Studio (latest version recommended)
- JDK 25 (as specified in `gradle/gradle-daemon-jvm.properties`)
- Android SDK Platform 37

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

## Pull requests

1. Fork the repository and create a working branch.
2. Keep changes small and explain their purpose in the PR description.
3. Make sure `assembleDebug` and the unit tests pass (CI also runs them).
4. Never commit secrets such as keystores, passwords, or API keys.

## License

By contributing, you agree that your code will be published under the [MIT License](LICENSE).
