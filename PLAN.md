# Hushline: plan

An Android app that turns away calls by country code or number prefix, before the phone rings.

**Status (2026-12-24):** version 1 (all nine items below) was finished in 0.4.0, 0.5.0 added the blocking extras from
[POST_MVP.md](POST_MVP.md), 0.6.0 its call history editor, and 0.7.0
its text editor. 0.7.1 is a new design with Status, Rules, Log and Tools tabs, and 0.8.0 (2026-12-14) splits the app into a `play` edition without the phone-log editors and a `full` sideload edition with them. 0.8.1 (2026-12-24) starts `play` with an empty list and shows the privacy policy in the app. All are tested on the emulator, and the owner has tried the call history editor on the phone. The owner's phone has had Hushline since 0.3.0, with screening
on and battery use Unrestricted. The phone tests wait until the owner can borrow a second phone.
The project was first called Doorkeeper, and its folder still is.

## The problem

Scammers call the owner almost every day for a couple of seconds, each time from a different number but always from
**+213** (Algeria). Blocking numbers one by one does not work. This looks like the "Wangiri" missed-call scam, which
tries to get people to ring back an expensive number.

The owner gets no genuine calls from +213, so **the whole code is to be blocked**.

## Version 1

Build the first two items first and get them onto the phone. That alone solves the problem.

1. **Block by prefix.** `+213` is already in the list on first launch. Matching calls are rejected before the phone rings.
2. **Setup & health check.** One button to make Hushline the call-screening app, and a clear on/off status. Warn on the
   main/setup view if `ROLE_CALL_SCREENING` is lost, if Samsung battery optimization is restricting the app (with a
   one-tap shortcut to set it to Unrestricted), or if Pause is active (with a countdown).
3. **Rules.** Add, edit, switch off and delete prefixes. Accept a country code (`+213`) or something longer (`+21355`),
   plus an optional short note/label (e.g., "Wangiri scam"). A country picker fills in the code.
4. **Always allow.** Specific numbers that get through even when a rule matches, with an optional short note/label
   (e.g., "Bank fraud desk") so entries stay recognizable without `READ_CONTACTS`.
5. **Blocked log.** Number, country, time and the rule that matched, with "Always allow this number" on each entry.
   Also capture and show (on expand) the raw carrier `tel:` handle alongside the normalized number so carrier
   formatting can be verified from real calls. Kept only on the phone, and can be cleared.
6. **Pause.** For 1 hour, until midnight, or until switched back on.
7. **Block all foreign numbers** except contacts. Off by default. Home country is Zimbabwe (`+263`), changeable.
8. **Notification for blocked calls.** Off by default.
9. **Number tester.** A built-in "Test a number" simulator where typing or pasting any number shows how it is
   normalized, which rule matches, and whether it would be blocked or allowed.

### Not in version 1

WhatsApp or other internet calls (Android does not pass these to us), RCS, SMS blocking, shared spam lists, caller ID,
accounts, cloud sync, Play Store release. Opt-in system Call Log and plain-SMS Log editing (and other enhancements)
are planned for Version 2 in [POST_MVP.md](POST_MVP.md).

## How it works

Android's `CallScreeningService`, with the `ROLE_CALL_SCREENING` role requested through `RoleManager`. No root.
These points were checked in the Android 37 source (`CallScreeningService.java`):

- We must call `respondToCall` within **5 seconds**, or the call goes through as normal.
- **Saved contacts are not sent to us unless the app holds `READ_CONTACTS`.** So do not request that permission:
  contacts then always get through, with no code and no access to the address book.
- Only calls with a `tel:` handle are sent to us.
- To block: `setDisallowCall(true)` and `setRejectCall(true)`. `setSkipNotification(true)` hides the missed-call notice.
- `setSkipCallLog`: leave this false, so blocked calls should still show in the phone's own history. Check on the device.

Android starts the service when a call arrives, so there is no permanent background service.

### Rules for the code

- **If anything goes wrong, let the call through.** An error must never block a genuine call.
- **Decision order:** outgoing call -> allow; paused -> allow; always-allow number -> allow; prefix rule -> block;
  foreign-numbers switch -> block if neither the home country nor a trusted one; otherwise allow.
- **Normalise numbers before matching.** `+213...` and `00213...` are the same. Strip spaces, dashes and brackets.
  A single leading zero is a national number and takes the home code: `077...` is `+26377...`, and `0213...` is
  `+263213...`. Do **not** treat bare `213...` or `0213...` as Algeria, because they could be local numbers. Change this
  only if the log of a real call shows the network sends them that way.
- **Missing or hidden numbers** are allowed in version 1.
- Keep the matching logic in plain Kotlin with no Android imports, so it can be unit tested.
- **In a rule, bare digits mean a country code:** typing `213` saves `+213`. The editor refuses prefixes that match no country
  code, so a half-typed `+2` cannot block most of Africa.
- Rules must load quickly from a cold start, since the app may not be running when a call arrives.

### Privacy

No `INTERNET`, `READ_CONTACTS` or `READ_CALL_LOG` permission in Version 1. `POST_NOTIFICATIONS` is requested only if the
owner turns notifications on. Exclude the log from cloud backup. Version 2 log editors ([POST_MVP.md](POST_MVP.md))
request their extra call-log or SMS permissions strictly opt-in, and still never request `INTERNET` or `READ_CONTACTS`.

## Tools

- Kotlin and Jetpack Compose (Material 3), one small native app. Room for rules, log and settings.
- `minSdk` 29 (needed for the role), `compileSdk` 37.
- Application id: `com.macdonald.hushline`. Do not change it, as that would make it a different app.
- On this PC: Android SDK in `%LOCALAPPDATA%\Android\Sdk` (platform 37.0, build-tools 36.0.0 and 37.0.0), and
  `JAVA_HOME` set to Android Studio's bundled JDK (Java 25). The Gradle wrapper fetches
  Gradle 9.9.3. Compose BOM 2026.12.00 needs SDK 37.1, so it stays at 2026.09.00 until that platform is installed.

## Design

Calm and clear, with a purposeful geometric mark. No generic icons such as a star or a stock shield.
Light and dark themes. The owner chose the "Prefix" icon and the "Status first" main screen on 2026-12-04. The spare
"Open H" mark is kept in [design/](design/README.md) for when the app does more.

## Installing and testing

- **Phone:** Galaxy S25 Ultra (SM-S938B), Android 17, two SIMs. Test on it rather than the emulator for final checks.
- **Use wireless debugging.** The USB-C port is faulty. The phone and laptop must be on the same Wi-Fi.
  Run `adb devices -l`; the phone normally appears by itself once wireless debugging is on. The port number changes.
- Install with `adb install -r --user 0 <apk>`.
- Do not change the signing key between installs, or the app has to be removed and its rules are lost.

**Tests**

1. Unit tests: `+213`, `00213`, spaces and dashes, local `0213...`, `+263`, hidden numbers, always-allow, pause, and
   longer prefixes.
2. Emulator: simulate calls with `adb emu gsm call <number>` from +213 and from a local number.
3. Phone: temporarily add a rule for a second phone that is **not** in contacts and call from it. It must not ring.
   Remove the rule and call again. It must ring.
4. Phone: the same test with that number saved as a contact. It must ring.
5. Phone: repeat test 3 on each SIM, after a restart, and after the app has been unused overnight, in case Samsung
   puts it to sleep. If it does, set its battery use to Unrestricted.
6. Done when a real +213 call appears in the blocked log and the phone never rang.

## Good to know

- Only one app can hold the call-screening role. Hushline replaces Truecaller or similar in that role.
- A caller who hangs up before Android finishes screening can still leave a missed-call entry, though the phone never
  rang. Seen on a slow, freshly started emulator; check how the phone behaves.
- Android gives the whole check 5 seconds, and an unanswered call rings. On the emulator the check normally takes about
  0.3 s, but just after a restart Android took up to 3.6 s before it even reached Hushline. One +213 call did ring in those
  first minutes, without Android ever starting Hushline. It did not happen again in 26 further calls, so the cause is
  likely but not proven. Nothing in the app can change it.
- After raising the Room version, run `./gradlew testDebugUnitTest` before any release task. Building both at once makes
  them write the new schema file at the same time, and the build fails.
- "Foreign" compares whole calling codes, so +1 876 (Jamaica) is foreign to a +1 home. Numbers sent without + or 00 are
  never treated as foreign.
- Holding the call-screening role also grants the notification permission, so Android often does not ask.
- After a restart, Hushline cannot screen calls until the phone is first unlocked.
- A scammer who fakes a local number will get past a country rule.
- Never ring back an unknown +213 number.

## Next steps

1. Run phone tests 3 to 5, then wait for a real +213 call (test 6).
2. Run the text editor phone tests in [POST_MVP.md](POST_MVP.md), section 2.
