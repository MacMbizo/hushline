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

## 1. Call history editor (`CallLog.Calls`): built in 0.6.0

- **Search and filter** by name, number, `+code`, type, date and SIM. **Edit** number, type, date, time, duration and SIM.
  **Add** a call. **Delete** one call or many.
- **Undo** for the last 20 changes, newest first. Edits and deletions are saved before they are made. Undoing a delete gives
  the call a new id, and skips calls that were never deleted. The list can be erased for good.
- **Remove blocked calls from the phone's history** (a switch, off by default). It removes only calls Hushline rejected
  after the switch was turned on. They stay in Hushline's own list, cannot be undone, and the switch is not in backups.

### Good to know

- An edit writes only the columns that changed, so Samsung's own columns stay as they are. A changed number also clears
  the remembered name; a changed type clears the blocking details.
- If the phone refuses some of its own columns when a deleted call is put back, only the standard ones are restored.
- Only this phone's history changes. The network's records and the bill do not, and neither does history already copied
  to another device or account.
- WhatsApp, Telegram and other internet calls are not covered.
- The Phone app may rewrite remembered names by itself when contacts change.
- Rotating the phone closes an open edit without saving it.
- Voicemail entries are not offered as a type.
- Blocking works the same with the permission refused, granted or taken away, and contacts still ring (emulator).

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

## 3. Blocking extras

### Built in 0.5.0

- **Countries to let through** when "All foreign numbers" is on. A blocked prefix still beats them.
- **Reject or silence**, per prefix. A silenced call shows on screen and leaves a missed call. The most specific prefix decides.
- **Quick settings button** that pauses for 1 hour or resumes.
- **Backup and restore** through Android's file picker, as readable JSON. It leaves out the blocked-call list and any pause.
  Restoring adds to the lists and replaces the settings. Every entry is checked as strictly as in the editors.
- **Automatic tidying** of the blocked-call list after 30 days, 90 days or 1 year. Off by default.

### Not planned

- **Recording the carrier's caller verification (STIR/SHAKEN):** possible, but it would not change what gets blocked.

### Ruled out (checked 2026-12-04 in the Android 37 source)

- **Hiding blocked calls with `setSkipCallLog(true)`:** Android ignores it unless the app comes from the carrier or the
  system. Also tried on the emulator: the call was still logged, as type Blocked. Removing those entries afterwards would
  need `WRITE_CALL_LOG`, so it belongs with the Call Log Editor in section 1.
- **Blocking withheld, private or unknown numbers:** Android never passes these calls to a screening app. Samsung's Phone
  app has its own setting for them.
- **Logging the SIM, or rules per SIM:** a screening app is only promised the number, direction, times and verification
  status. `getAccountHandle()` is not on that list.
