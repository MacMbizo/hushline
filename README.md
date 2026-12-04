# Hushline

An Android app that turns away calls by country code or number prefix, before the phone rings.

It uses Android's own call-screening role: no root, no internet access, and no access to contacts or call history.
Saved contacts always get through. If anything goes wrong while checking a call, the call is let through.

**Status:** 0.5.0. Everything planned for version 1 is built, and testing on a real phone is under way.

- Blocks any country code or longer prefix you add. `+213` (Algeria) is there from the start.
- Can block all foreign numbers, except countries you choose to let through.
- Rejects matching calls, or only silences them, for each prefix.
- Always lets chosen numbers through, and lists the calls it turned away.
- Pauses for a while, from the app or from a quick settings button.
- Tests any number against your rules, and saves rules and settings to a backup file.

See [PLAN.md](PLAN.md) for how it works and [POST_MVP.md](POST_MVP.md) for what comes next.

## Build and install

Needs the Android SDK (platform 37.0) and a JDK; Android Studio's bundled one works.

```
./gradlew testDebugUnitTest
./gradlew assembleRelease
adb install -r --user 0 app/build/outputs/apk/release/app-release.apk
```

Then open Hushline and tap **Turn on screening** and **Set to Unrestricted**.

## Signing

Debug and release builds use one key, described by a `keystore.properties` file in the project root with `storeFile`,
`storePassword`, `keyAlias` and `keyPassword`. Neither that file nor the key is in git. Keep a backup of both: an update
signed with a different key cannot be installed without first removing the app and its rules.

## Licence

[AGPL-3.0](LICENSE)
