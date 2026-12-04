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

### Phone test (Galaxy S25 Ultra)

The owner added, edited, deleted and restored a made-up call on 2026-12-04, and it all worked.

---

## 2. Text editor (`Telephony.Sms`): built in 0.7.0

Only the phone's messaging app (`ROLE_SMS`) may change texts, so Hushline takes that role for an editing session.

- **Search and filter** by words, sender, `+code`, type, date, SIM and conversation. `+code` looks only at the sender.
- **Edit** sender, words, type, date, time, SIM and read or unread. **Add** a text. **Delete** one text or many.
- **Undo** for the last 20 changes, newest first, also in a later session.
- **Start editing** asks Android for the role. **Finish** hands it back in one tap, then a notification says where it went.
- Texts that arrive during a session are saved and shown, also when Hushline is not running.
- A reminder notification repeats about every 10 minutes until the session ends.

### How it works, and why

- **An edit adds a corrected copy and deletes the original.** Google Messages keeps its own copy of every text. It notices
  texts that come and go, but not changed words, even after a full sync.
- **Ids are not trusted.** Android gives the id of a deleted text to a later one. Before anything is deleted, its time,
  sender and words are compared, and a saved text loses its id as soon as it has been deleted.
- **The parts of a messaging app are switched off outside a session** (`TextSession`), so Android never offers Hushline for
  sending. Switching them off is also how Finish works: Android then gives the role to the messaging app that came with the
  phone, about 0.06 s later on the emulator, and stops Hushline. If the owner's app did not come with the phone, Finish
  opens Android's settings instead. If messaging ends up somewhere else, a notification says so.
- **There is no `SEND_SMS`**, and nothing is ever put in the outbox, where a messaging app might send it.
- Ask `RoleManager` whether Hushline holds the role. `getDefaultSmsPackage` gave a wrong answer just after the change.

### Good to know

- During a session texts cannot be sent, "decline with a message" does not send, and picture messages are not fetched.
- Chat messages (RCS) and WhatsApp, Telegram and other apps are not covered. Neither are picture messages.
- Names come from the call history, if Hushline may read it, because it never reads contacts.
- Android's question mentions Camera, Contacts and more for every messaging app. Hushline does not declare those.
- Putting back 1,200 deleted texts took about 100 s on the emulator. If it is interrupted, the rest can still be undone.
- **On the Android 17 emulator, Google Messages cannot sync any new conversation**, with or without Hushline
  (`Unrecognized URI: content://mms-sms/threads`). Use the Android 16 emulator, where it works.

### Phone tests (Galaxy S25 Ultra)

1. Add a made-up text, finish, and see it in the messaging app. Then edit it, finish and look again. Then delete it.
2. Receive a real text during a session, and see it in the messaging app afterwards.
3. After Finish, check that the right app has messaging again, and that texts and chats can be sent.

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
