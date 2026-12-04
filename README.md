# Hushline

An Android app that turns away calls by country code or number prefix, before the phone rings.

It uses Android's own call-screening role: no root, no internet access, and no access to contacts or call history.
Saved contacts always get through. If anything goes wrong while checking a call, the call is let through.

**Status:** 0.4.0, with everything planned for version 1 built. It blocks any country code or longer prefix you add (`+213`, Algeria, is there from the start), lists the
calls it turned away, always lets chosen numbers through, and can be paused. It can also block all foreign numbers, show a
silent notification for each blocked call, and test any number against the rules. Testing on a real phone is under way. See
[PLAN.md](PLAN.md) and [POST_MVP.md](POST_MVP.md).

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
