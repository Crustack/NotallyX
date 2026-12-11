---
title: Contributing
description: How to report bugs, propose features, translate NotallyX, or contribute code.
---

# Contributing

NotallyX is open-source and welcomes contributions from developers, translators, and users alike.

## Ways to Contribute

- **Report bugs & suggest features**: Open an issue on [GitHub Issues](https://github.com/Crustack/NotallyX/issues/new/choose) using the provided templates.
- **Translate the app**: Help localize NotallyX across 30+ languages (see below).
- **Improve documentation**: Use the **Edit this page on GitHub** link at the bottom of any docs page.
- **Contribute code**: Fix open bugs, add features, or expand automated test coverage.

## Local Development Setup

1. Fork and clone [NotallyX on GitHub](https://github.com/Crustack/NotallyX):
   ```bash
   git clone https://github.com/YOUR_USERNAME/NotallyX.git
   ```
2. Open the project in [Android Studio](https://developer.android.com/studio) (JDK 17/21 required) and let Gradle sync.
3. Run the Desktop app locally with `./gradlew :desktopApp:run`, or deploy `:app` to an Android emulator/device.
4. Before submitting a Pull Request:
   - Format Kotlin files: `./gradlew ktfmtFormat`
   - Run automated tests:
     ```bash
     ./gradlew :shared:desktopTest :composeApp:desktopTest :composeApp:testAndroidHostTest :app:testDebugUnitTest
     ```

For Desktop Kotlin Multiplatform architecture and testing details, see [Desktop Architecture (KMP)](/settings/about/kmp-desktop).

## Contributing Translations

1. Download the current [translations.xlsx](https://github.com/Crustack/NotallyX/raw/refs/heads/main/app/translations.xlsx).
2. Open it in Excel or LibreOffice and fill in missing entries (highlighted in red; leave gray non-translatable rows unchanged).
3. Submit your updated spreadsheet via an [Update Translations Issue](https://github.com/Crustack/NotallyX/issues/new?assignees=&labels=translations&projects=&template=translation.md&title=%3CINSERT+LANGUAGE+HERE%3E+translations+update).

## Code of Conduct

Keep discussions welcoming, respectful, constructive, and inclusive for everyone in the community.
