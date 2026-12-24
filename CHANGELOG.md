# Changelog

Newest first. Versions 0.1.0 to 0.7.1 were all built on 2026-12-04, 0.8.0 on 2026-12-14 and 0.8.1 on 2026-12-24.

## 0.8.1

- `play` starts with no blocked prefixes. `full` still starts with `+213`.
- The privacy policy can be read in the app, under Tools, without internet.
- Release builds no longer include details of the source commit they were built from.

## 0.8.0

- Two editions. `play` (`com.macdonald.hushline`) is for Google Play: screening, rules, log, number tester, backup and the quick settings tile, with no call log, SMS or battery-exemption permissions.
- `full` (`com.macdonald.hushline.full`, shown as Hushline Full) is for sideloading and keeps the call history and text editors and the removal of blocked calls from the history.
- In `play`, the battery card opens the app's settings page so the owner can choose Unrestricted there.
- Privacy policy in [PRIVACY.md](PRIVACY.md).
- CI builds and tests both editions, and fails if the `play` build asks for a restricted permission.

## 0.7.1

- New design with Status, Rules, Log and Tools tabs, and the number tester on the first screen.
- The notice that Hushline is the messaging app shows on every tab.
- Plain words in place of technical ones.

## 0.7.0

- Text editor: search, edit, add and delete plain texts (SMS), with undo.
- Save stays above the keyboard in the call history editor.

## 0.6.0

- Call history editor: search, edit, add and delete calls, with undo.
- Rejected calls can be removed from the phone's history.

## 0.5.0

- Countries to let through when all foreign numbers are blocked.
- Silence instead of reject, for each prefix.
- Pause button in quick settings.
- Backup and restore.
- Old entries in the blocked calls list can be cleared automatically.

## 0.4.0

- Block all foreign numbers.
- Notifications for blocked calls.
- Number tester.

## 0.3.0

- New icon and main screen.
- Pause, and numbers that always get through.

## 0.2.0

- Add, edit, switch off and delete blocked prefixes, with a country picker and undo.

## 0.1.0

- Blocks calls by prefix before the phone rings, with `+213` blocked from the start.
- List of blocked calls, kept on the phone.
