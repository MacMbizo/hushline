<div align="center">

<img src="design/prefix/icon.svg" width="96" alt="Hushline icon">

# Hushline

**An Android app that turns away calls by country code or number prefix, before the phone rings.**

[![CI](https://github.com/MacMbizo/hushline/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/MacMbizo/hushline/actions/workflows/ci.yml)
[![Version](https://img.shields.io/badge/version-0.8.1-1F4E78)](CHANGELOG.md)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](#build-and-install)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](#built-with)
[![Internet access: none](https://img.shields.io/badge/internet%20access-none-0D9488)](#privacy)
[![Licence: AGPL-3.0](https://img.shields.io/badge/licence-AGPL--3.0-blue)](LICENSE)

[Features](#features) · [Privacy](PRIVACY.md) · [Build and install](#build-and-install) · [Changelog](CHANGELOG.md) · [Security](SECURITY.md)

</div>

<p align="center">
  <img src="docs/screenshots/status.png" width="24%" alt="Status tab: protection is active, and a tested +213 number would be blocked">
  <img src="docs/screenshots/rules.png" width="24%" alt="Rules tab: the +213 Algeria rule and the switch for all foreign numbers">
  <img src="docs/screenshots/log.png" width="24%" alt="Log tab: blocked calls, one opened to show when it came and why it was blocked">
  <img src="docs/screenshots/status-dark.png" width="24%" alt="Status tab in dark mode">
</p>

## Features

**Blocking**

- Blocks any country code or longer prefix you add (`+213` is preloaded in the `full` edition; `play` starts empty).
- Can block all foreign numbers, except countries you choose to let through.
- Rejects matching calls, or only silences them, for each prefix.
- Always lets saved contacts and chosen numbers through.

**Control**

- Lists the calls it turned away, and why.
- Pauses for a while, from the app or from a quick settings button.
- Tests any number against your rules.
- Saves rules and settings to a backup file.

**Phone logs (opt-in, `full` edition only)**

- Searches, edits, adds and deletes calls in the phone's own history.
- Can remove the calls it rejects from that history, so they show only in Hushline.
- Searches, edits, adds and deletes plain texts (SMS). Hushline is the phone's messaging app while you do this.
- Each editor can undo its last 20 changes.

## Editions

- **`play` (`com.macdonald.hushline`):** Google Play edition with call screening, rules, blocked log, number tester, backup/restore, and quick settings tile. Holds no Call Log, SMS, or battery-exemption permissions.
- **`full` (`com.macdonald.hushline.full`):** Personal sideload edition that adds the opt-in Call history and Texts editors.

## Privacy

Hushline uses Android's own call-screening role and needs no root. See the full [Privacy Policy](PRIVACY.md).

| Access | `play` | `full` |
| --- | --- | --- |
| Internet | Never. | Never. |
| Contacts | Never. Android lets saved contacts through before Hushline is asked. | Never. |
| Sending texts | Never. | Never. |
| Call history | Never. | Only if you open Call history or enable removing blocked calls from history. |
| Reading texts | Never. | Only while you edit them. |

If anything goes wrong while checking a call, the call is let through.

## Build and install

Needs the Android SDK (platform 37.0) and a JDK; Android Studio's bundled one works.

```sh
./gradlew testPlayDebugUnitTest testFullDebugUnitTest
./gradlew bundlePlayRelease      # Play Store AAB: app/build/outputs/bundle/playRelease/app-play-release.aab
./gradlew assembleFullRelease    # Full sideload APK: app/build/outputs/apk/full/release/app-full-release.apk
adb install -r --user 0 app/build/outputs/apk/full/release/app-full-release.apk
```

Then open Hushline and tap **Turn on screening** (and choose **Unrestricted** under Battery settings).

### Signing

Debug and release builds use one key, described by a `keystore.properties` file in the project root with `storeFile`,
`storePassword`, `keyAlias` and `keyPassword`. Neither that file nor the key is in git. Without them a release build is
unsigned and cannot be installed. Keep a backup of both: an update signed with a different key cannot be installed
without first removing the app and its rules.

## Built with

Kotlin, Jetpack Compose with Material 3, Room and coroutines. Every push is tested, linted and built by
[GitHub Actions](.github/workflows/ci.yml).

| Folder in `app/src/main/java/com/macdonald/hushline` | What it does |
| --- | --- |
| `core` | The blocking rules and number handling |
| `screening` | Answers Android when a call comes in, notifications and the pause button |
| `data` | The database, backups, and changes to calls and texts |
| `texts` | Takes over messaging for an editing session and hands it back |
| `ui` | The screens |

## Documentation

- [PLAN.md](PLAN.md): how it works, and its status
- [POST_MVP.md](POST_MVP.md): the editors, and ideas considered
- [PRIVACY.md](PRIVACY.md): privacy policy for Play Store and full editions
- [CHANGELOG.md](CHANGELOG.md): what changed in each version
- [SECURITY.md](SECURITY.md): how to report a problem privately
- [design](design/README.md): the icon and its colours

## Licence

[AGPL-3.0](LICENSE)
