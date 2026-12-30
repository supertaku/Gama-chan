# Task 14 hand-over: app lock, hidden amounts, backup and restore, export, quick-add widget

Committed on `main`, not pushed. **Nothing was compiled or tested**, the new tests included: the code was only read
closely. No new libraries. The one new permission is `USE_BIOMETRIC`. The database is still version 3. Its step from
2 to 3 now also adds `lastBackupOn`, `appLock` and `hideAmounts` to `settings`. `3.json` is still to be written by
the first build.

## What is where

- `data/BackupContents.kt`: **the one list** of every table and column a backup holds. `BackupTablesTest` fails when
  the database has one that is not in it.
- `files/`: `BackupFile` (encryption), `Backup` (what is inside, and the checks), `Export` (CSV and JSON),
  `FilesController` and `FilesScreens` (the three screens), `Documents` (reading and writing picked files),
  `BackupReminder` (the line on Home). The file pickers are registered in `MainActivity`.
- `lock/`: `AppLock` (when it is locked), `PhoneLock` (Android's question), `LockScreen`, `BlankPreview`.
- `ui/Money.kt`: `amountsHidden`, and the only places money is written. `MoneyShownTest` fails when a screen goes
  around them.
- `widget/`: the widget, and an invisible screen that passes the press on to `MainActivity`.
- Settings has new "Privacy" and "Backup" cards. Home has an eye button. Setup offers "restore" on a new phone.

## The backup file (layout version 1)

Numbers are big-endian.

| Bytes | What |
| --- | --- |
| 8 | `GAMACHAN` |
| 1 | layout version, 1 |
| 4 | PBKDF2-HMAC-SHA256 rounds (600,000 now) |
| 16 | random salt |
| 12 | random nonce |
| 4 | length of the locked part |
| n | AES-256-GCM of the contents, ending in its 16-byte tag |
| 32 | SHA-256 of everything before it, to tell a damaged file from a wrong password |

The first 45 bytes are also authenticated by GCM. The contents are JSON: app, database version, time made, number
of entries, the id counters, and every row of every table (money in centavos, days as days since 1970-01-01).

**When the database goes to version 4**, `readBackupBytes` must upgrade the contents of a version 3 backup. A file
from a newer database is refused.

## Choices made

- **Password:** at least 8 characters, typed twice, kept in memory only. The screen says it cannot be recovered.
- **Checks before saving:** the contents are loaded into a throwaway database first, so a backup that could not be
  restored is not made. The written file is read back and compared. Only then is the date saved.
- **Restore** checks the whole file the same way, shows its date and number of entries, then replaces everything in
  one transaction. It can turn the app lock on, never off.
- **Export** puts an apostrophe before text starting with `= + - @`, tab or line break. Amounts stay numbers.
- **Lock** asks at start and after 30 seconds away. Turning it on or off asks too. It takes a strong fingerprint or
  the screen lock, and falls back to the screen lock if the fingerprint question fails.
- **Screen lock removed later:** the app opens without asking, keeps the setting, and says so on Home and in
  Settings. Removing a screen lock takes knowing it, and staying shut would cut the owner off from their records.
- **Recent apps:** Android 13 and newer turns off only that picture. Android 10 to 12 marks the window secure, which
  **also blocks screenshots and screen recording**.
- **Hidden amounts** show as `₱•••`, the minus sign kept. What is being typed stays visible, the split screen's pay
  and what is left included.
- **Widget:** if a form is open and being filled in, it is left as it is and the log bar is not opened.

## Known limits

- With amounts hidden, a form opened on a saved record (edit, pay a bill, budget, goal, cushion) still has the
  amount in its field, and chart bars and calendar shading still show relative size.
- A screen reader reads `₱•••` as peso and bullets.
- The lock covers the screen. The database is not encrypted; it sits in the app's private storage.
- Reminder notifications name bills (no amounts) even while the app is locked.
- Exported files are not encrypted, and the screen says so.

## To check in the first build

1. Compile and all tests. `BlankPreviewTest` makes Robolectric fetch Android 10, 12 and 13 images.
2. The migration from a version 2 database that has records.
3. Back up, clear the app, restore from setup. Try a wrong password. Time the 600,000 rounds.
4. Lock: leave for more than 30 seconds and watch that no record flashes before the lock screen. Rotate while the
   question is up. Cancel it. Try Android 10 if an image is at hand (its fallback path differs).
5. The recent apps picture, on the owner's phone too: some phone makers may ignore the Android 13 switch. If so, use
   the secure window on every version.
6. The widget: press it with the app closed, open and locked. The keyboard should come up.
7. Hide amounts and walk every screen, Gama-chan's lines and the calendar included.

## For task 15 (receipt camera)

- Treat the camera like the file picker: register the launcher in `MainActivity`, keep the result outside the
  screens. After 30 seconds in the camera the app comes back locked, and must still have the photo.
- Use the phone's camera app, without declaring the `CAMERA` permission.
- A new table or column must go into `BACKUP_TABLES`. Photos kept as files would **not** be in a backup: decide that
  first. A photo of a receipt shows amounts, so decide what hiding does to it.
- Amounts read from a receipt and being checked are typed amounts: `formatTypedPesos`, and add the file to
  `MoneyShownTest`.

## Open questions, with a recommended answer

- Should forms on saved records cover amounts too? No: a field should show what will be saved.
- Should charts go flat when amounts are hidden? No for now: they show no figures.
- Is 30 seconds the right grace time? Keep it.
- Is losing screenshots on Android 10 to 12 acceptable? Yes, for the blank preview.
