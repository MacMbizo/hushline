# Hushline: post-MVP (version 2)

Planned enhancements after Version 1 in [PLAN.md](PLAN.md) is built and blocking `+213` calls reliably on the phone.

## Guiding rules for Version 2

- **Never compromise Version 1 screening.** Call screening must stay fail-open, fast on cold start, and functional even
  if none of the Version 2 modules are enabled.
- **Still no `INTERNET` and no `READ_CONTACTS`.** Saved contacts continue to bypass `CallScreeningService` automatically
  without exposing the address book.
- **Extra permissions are strictly opt-in.** `READ_CALL_LOG`, `WRITE_CALL_LOG`, `ROLE_SMS`, and `READ_SMS` are never
  requested at startup — only when the owner opens or enables the Call Log or SMS Log editor.
- **Local snapshot/undo.** Always save a local backup snapshot of affected entries before applying edits or bulk deletes
  to system logs, so mistakes can be undone on-device.

---

## 1. System Call Log Editor (`CallLog.Calls`)

Full read/write management of Android's cellular call history (Samsung Phone Recents) without root.

### Capabilities

- **Browse, search, and filter** call log entries by number, prefix, date range, call type, or SIM slot.
- **Edit any entry:** phone number, date/time, duration, call type (Incoming, Outgoing, Missed, Rejected, Blocked,
  Voicemail), and SIM/account slot where exposed.
- **Create / insert** a new call log entry with custom fields.
- **Delete:** single entry, multi-select, or bulk delete by number, prefix, or date range.
- **Local snapshot & undo** before edits or bulk deletes.

### Implementation notes

- **Permissions:** `READ_CALL_LOG` and `WRITE_CALL_LOG` requested at runtime only when entering the editor. Because the
  app is sideloaded via `adb` rather than distributed on the Play Store, Google Play's call-log policy does not apply.
- **Preserve Samsung vendor fields:** Update only the targeted standard `CallLog.Calls` columns (`NUMBER`, `DATE`,
  `DURATION`, `TYPE`, etc.) so Samsung-specific VoLTE or call-recording metadata remains untouched.
- **Scope:** Covers standard cellular/SIM calls only; does not cover call logs inside WhatsApp, Telegram, or other VoIP
  apps.

### Phone tests (Galaxy S25 Ultra)

1. Edit, insert, and delete call log entries across both SIMs and verify changes show cleanly in Samsung Phone Recents.
2. Verify `CallScreeningService` still lets saved contacts bypass screening untouched while `READ_CALL_LOG` /
   `WRITE_CALL_LOG` are granted.

---

## 2. Plain-SMS Log Editor (`Telephony.Sms`)

Since Android 4.4 (including Android 17), only the active Default SMS App (`ROLE_SMS`) can write to Android's SMS/MMS
database. To avoid accidentally leaving the app as the daily messaging handler, SMS editing uses a guided **Edit
Session** flow.

### Guided Edit Session flow

1. Tap **Start SMS Edit Session** — record the current default SMS app and request `ROLE_SMS` via `RoleManager`.
2. While `ROLE_SMS` is active, show a persistent in-app banner and ongoing notification reminder.
3. **Full plain-SMS actions:**
   - **Browse, search, and filter** threads and messages by number, message text, date, or folder.
   - **Edit any SMS:** body text, date, sent timestamp, address/number, type/folder (Inbox, Sent, Draft, Outbox, Failed),
     and read/seen status.
   - **Create / insert** a new SMS (received or sent) into an existing or new thread with custom text and timestamp.
   - **Delete:** single message, multi-select, whole thread, or bulk delete by prefix (plus basic MMS deletion where
     supported).
   - **Local JSON backup & undo** of touched messages before saving changes.
4. **Incoming SMS safety net:** If a real SMS arrives during an active edit session, persist it cleanly into
   `Telephony.Sms.Inbox` so no text is ever lost.
5. Tap **Finish & Restore Default SMS App** — open Android's Default SMS App chooser to hand `ROLE_SMS` straight back to
   Google Messages or Samsung Messages.

### Required `ROLE_SMS` components & platform limits

- **Manifest components:** Android requires a `ROLE_SMS` holder to declare minimal `SMS_DELIVER` receiver,
  `WAP_PUSH_DELIVER` receiver, `RESPOND_VIA_MESSAGE` service, and `ACTION_SENDTO` activity stubs.
- **Plain SMS only (no root):** Limit MMS support to viewing/deleting (raw MIME-part editing is fragile).
- **No RCS or third-party chats:** Cannot edit RCS threads inside Google Messages (and briefly switching `ROLE_SMS` away
  from Google Messages may cause it to re-verify RCS when restored). Cannot edit WhatsApp, Telegram, or Signal.

### Phone tests (Galaxy S25 Ultra)

1. Start an SMS Edit Session, edit an existing plain SMS, insert a new SMS, and delete a test message/thread; confirm
   changes reflect in the messaging app after restoring `ROLE_SMS`.
2. Send a real SMS to the phone while an edit session is active and confirm it is saved cleanly to `Inbox`.
3. Restore Google Messages / Samsung Messages and verify normal SMS delivery and RCS recovery.

---

## 3. Other Version 2 candidates (blocking & UX upgrades)

- **Trusted countries / prefixes allow-list:** Pair with "Block all foreign numbers" so specific foreign codes (e.g.,
  `+27`, `+44`) can still get through without whitelisting every individual caller.
- **Per-rule action (Reject vs. Silence):** Option to use `setSilenceCall(true)` instead of `setRejectCall(true)`.
- **Quick Settings pause tile:** Pause for 1 hour or resume directly from the notification shade.
- **Local JSON export / import:** Backup and restore rules and always-allow lists via Android's system file picker
  (Storage Access Framework — zero extra permissions).
- **Blocked log auto-prune:** Keep only the last N entries or N days so cold starts stay fast.
- **STIR/SHAKEN verification logging:** Record `getCallerNumberVerificationStatus()` in the log (no extra permission) to
  see whether the carrier supplies verification data.

### Ruled out (checked 2026-12-04 in the Android 37 source)

- **Hiding blocked calls with `setSkipCallLog(true)`:** Android ignores it unless the app comes from the carrier or the
  system. Also tried on the emulator: the call was still logged, as type Blocked. Removing those entries afterwards would
  need `WRITE_CALL_LOG`, so it belongs with the Call Log Editor in section 1.
- **Blocking withheld, private or unknown numbers:** Android never passes these calls to a screening app. Samsung's Phone
  app has its own setting for them.
- **Logging the SIM, or rules per SIM:** a screening app is only promised the number, direction, times and verification
  status. `getAccountHandle()` is not on that list.
