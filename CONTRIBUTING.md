# Contributing to Keel-Mail / Keel-Mail への貢献

Thank you for contributing to Keel-Mail.

Keel-Mail への貢献ありがとうございます。

## Bug reports and feature requests / バグ報告・機能要望

- Search existing issues first to avoid duplicates.
  まず既存の Issue を検索し、重複がないか確認してください。
- Include your device, Android version, app version, and steps to reproduce in bug reports.
  バグ報告には、端末・Android バージョン・アプリのバージョン・再現手順を含めてください。
- **Never put personal information or credentials (email addresses, passwords, app passwords, or message contents) in an issue.** Always redact logs before posting them.
  **メールアドレス、パスワード、アプリパスワード、メール本文などの個人情報・認証情報は Issue に書かないでください。** ログを貼る場合は必ずマスクしてください。
- Report security issues privately following [SECURITY.md](SECURITY.md), not in a public issue.
  セキュリティ上の問題は公開 Issue ではなく [SECURITY.md](SECURITY.md) の手順で報告してください。

## Development environment / 開発環境

- Android Studio (latest version recommended / 最新版推奨)
- JDK 25 (as specified in `gradle/gradle-daemon-jvm.properties` / `gradle/gradle-daemon-jvm.properties` の指定)
- Android SDK Platform 37

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

## Pull requests / Pull Request

1. Fork the repository and create a working branch.
   リポジトリをフォークし、作業ブランチを作成してください。
2. Keep changes small and explain their purpose in the PR description.
   変更は小さく保ち、目的を PR 説明に書いてください。
3. Make sure `assembleDebug` and the unit tests pass (CI also runs them).
   `assembleDebug` と単体テストが通ることを確認してください（CI でも実行されます）。
4. Never commit secrets such as keystores, passwords, or API keys.
   keystore、パスワード、API キー等のシークレットをコミットしないでください。

## License / ライセンス

By contributing, you agree that your code will be published under the [MIT License](LICENSE).

貢献いただいたコードは [MIT License](LICENSE) の下で公開されることに同意したものとみなします。
