# Hushline Privacy Policy

**Effective date:** 2026-12-14

Hushline is built to work offline on your phone. Nothing leaves your device.

## Google Play edition (`com.macdonald.hushline`)

### Data we collect or share

**None.** Hushline does not collect, transmit, sell, or share any personal data, usage analytics, crash reports, or advertising identifiers.

### Permissions and how Android features are used

- **Internet access:** Not requested (`INTERNET` permission is absent). Hushline cannot connect to any server.
- **Contacts:** Not requested (`READ_CONTACTS` permission is absent). Android automatically lets calls from your saved contacts ring through before Hushline's `CallScreeningService` is asked.
- **Call-screening role (`ROLE_CALL_SCREENING`):** Used strictly on-device when an incoming call arrives to check the number against the prefix rules, always-allow list, and foreign-number setting you configured.
- **Notifications (`POST_NOTIFICATIONS`, optional):** Requested only if you turn on notifications for blocked calls.

### On-device storage and deletion

- Your rules, always-allowed numbers, settings, and blocked-call log are stored solely on your phone in a local database.
- Cloud backup and automatic data extraction are disabled (`allowBackup="false"`).
- You can clear the blocked-call log inside the app at any time, export or restore your rules manually via a local JSON file you choose, or remove all data by uninstalling the app.

---

## Full edition (`com.macdonald.hushline.full`, not distributed on Google Play)

The sideloaded Full edition includes opt-in phone-log editors and history tidying that are not included in the Google Play build:

- **Call log (`READ_CALL_LOG` / `WRITE_CALL_LOG`):** Requested only if you open the Call history editor or turn on removing rejected calls from the phone's history. All reads, edits, deletions, and local undo snapshots stay on the device.
- **SMS (`ROLE_SMS` / `READ_SMS`):** Requested only during a guided text-editing session so Android lets you edit or delete plain SMS entries locally. Hushline does not request `SEND_SMS`.
- Like the Google Play edition, the Full edition never requests `INTERNET` or `READ_CONTACTS`.

---

## Contact

Source code and issue tracker: <https://github.com/MacMbizo/hushline>
