[日本語版はこちら / Japanese README](README-ja.md)

# Keel Mail

**Your mail and your calendar, in one calm place — on your phone and your tablet.**

[![Android APK](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml/badge.svg)](https://github.com/Pontaro1010/Keel-Mail/actions/workflows/android-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/Pontaro1010/Keel-Mail)](https://github.com/Pontaro1010/Keel-Mail/releases/latest)

Keel Mail is a free, open-source Android app that brings your IMAP email and your calendar together. No account with us, no ads, no tracking — just your mail, your events, and an interface that gets out of the way.

<p>
  <img src="docs/screenshots/phone-en-inbox.jpg" width="220" alt="Unified inbox on a phone">
  <img src="docs/screenshots/phone-en-message.jpg" width="220" alt="Reading a message">
  <img src="docs/screenshots/phone-en-calendar.jpg" width="220" alt="Calendar month view">
</p>

## Install

Download the latest APK from [GitHub Releases](https://github.com/Pontaro1010/Keel-Mail/releases/latest) and verify it against `SHA256SUMS.txt`.

[![Add to Obtainium](https://img.shields.io/badge/Add%20to-Obtainium-7C4DFF?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Pontaro1010/Keel-Mail)

With [Obtainium](https://github.com/ImranR98/Obtainium) you get update notifications straight from GitHub Releases — tap the badge above on your phone and you're done.

> APKs marked as debug-signed are not official distribution builds.

## Why Keel Mail?

Most mail apps want you inside *their* service. Keel Mail works with the mail you already have:

- **Any IMAP account** — multiple accounts in one unified inbox, with SMTP sending, folders, search, and rich-text composing.
- **Mail + calendar together** — device calendars and CalDAV calendars with year, month, and day views, reminders, and per-calendar colors. Check your schedule without leaving your inbox.
- **Made for tablets too** — a real two-pane layout on large screens: message list on the left, the open message on the right.
- **Private by design** — no ads, no analytics, no crash-reporting SDKs. Cleartext traffic and app backup are disabled, tracking images are only loaded after you confirm, and you can block screenshots of the app.
- **Yours to tune** — Material You dynamic colors, pure-black OLED theme, accent colors, text sizes, list spacing, swipe actions, and home-screen widgets for mail and calendar (card, minimal, or compact).
- **Speaks your language** — Japanese, English, Chinese, Korean, and Spanish.
- **Open source (MIT)** — read the code, build it yourself, or contribute.

<p>
  <img src="docs/screenshots/tablet-en-inbox.jpg" width="640" alt="Two-pane inbox on a tablet">
</p>

## Requirements

- Android 10 (API 29) or later
- Building from source: Android SDK Platform 37 and JDK 25 (see `gradle/gradle-daemon-jvm.properties`)

## Build and test

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

`local.properties` is machine-specific and ignored by Git; Android Studio can generate it for your local SDK.

## Release

Pushing a `v*` tag builds the APK with GitHub Actions and attaches it to a GitHub Release. You can also run the workflow manually from the Actions tab (`workflow_dispatch`), enter a tag name, and write the release notes (what changed) in the **release notes** field — they are included in the published release.

```sh
git tag v0.2.0
git push origin v0.2.0
```

To build a signed release APK, add `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` as repository Actions secrets. If the secrets are missing, the workflow builds a debug-signed APK and says so in the release notes.

## Contributing and security

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to contribute and [SECURITY.md](SECURITY.md) for how to report vulnerabilities.

## License

[MIT License](LICENSE)
