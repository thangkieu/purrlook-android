# Google Drive Backup in Purr apps

What the Google Drive Backup part of Settings does, in the same words and the same order in every Purr app. Copy this file into the app's repository, replace `<App>` and `<what's kept>`, and build to it. Purr Widgets is the working example: [`DriveBackup.kt`](../app/src/main/java/com/thangkieu/purrlook/data/DriveBackup.kt), [`Vault.kt`](../app/src/main/java/com/thangkieu/purrlook/data/Vault.kt), [`Lock.kt`](../app/src/main/java/com/thangkieu/purrlook/data/Lock.kt), [`Drive.kt`](../app/src/main/java/com/thangkieu/purrlook/data/Drive.kt), [`BackupWorker.kt`](../app/src/main/java/com/thangkieu/purrlook/work/BackupWorker.kt) and [`BackupSettings.kt`](../app/src/main/java/com/thangkieu/purrlook/ui/BackupSettings.kt).

## The box, top to bottom

| Part | Words | What it does |
|---|---|---|
| Title | Google Drive Backup | |
| Account | *name*, *email*, "Last Drive backup: Wednesday, Dec 23, 2026 • 11:58 pm" (or "No Drive backup yet") | Shows whose Drive it is and when a backup last reached it. |
| Account button | Sign out | Asks first, then leaves the account. See Sign out. |
| Encryption | End-to-end encrypted on device | Always on; there is no switch. |
| Encryption button | Change | Sets a new backup password. Screen readers hear "Change backup password". |
| Switch | **Auto Backup** "Automatically backs up changes to Google Drive, once a day" | On by default. |
| Switch | **Back up over Wi-Fi only** "Backups pause on mobile data and resume automatically on Wi-Fi" | On by default. |
| Main button | Back up to Google Drive | Backs up now. An app whose content is one kind of thing adds the number, such as "(361)" journal entries. Purr Widgets holds a mix, so it shows none. |
| Second button | Restore from Google Drive | Lists the backups to choose from. |
| Footer | Keeps latest 3 backups automatically | |
| Footer button, red | Delete all backups | Asks first, then empties the app's Drive folder. |

Signed out, the box holds only one line on what is kept ("Keeps your `<what's kept>` in a private folder in your Google Drive, locked with a password you choose.") and **Sign in with Google**.

While something runs, every button and switch waits and a progress bar shows with "Backing up…", "Looking for backups…", "Restoring…" or "Deleting backups…". Closing Settings doesn't stop it. If something fails, the reason stays in the box until the next try.

## Behaviour

### Sign in

1. Google's account picker opens. Ask only for the `drive.appdata` permission, which covers the app's own hidden folder and nothing else in the Drive.
2. Name and email come from Drive's `about.get`, which that same permission allows, so no profile permission is needed.
3. If the account already holds a backup, ask before anything is written: "Backup found", with **Restore it** and **Replace it with this phone**.
4. If not, ask for a new password, typed twice, then back up.
5. The account is saved only once a password is set. Cancelling before that leaves the person signed out.

Stay with the picked account in later runs by naming it in each request, or a phone with two accounts could back up to the wrong one.

### Sign out

Asks: "Sign out of Google Drive? Backups stop on this phone, and the ones in Google Drive stay there. You'll need your backup password to restore them."

Stops all scheduled backups and forgets the account, the password's key and the last backup time. Nothing in Drive is deleted. The switches keep their positions. Don't revoke the Google permission.

### Encryption and the password

- Everything is locked on the phone before it is sent: content, photos and other files. Only the install id, the time, and the salt and rounds needed to turn the password into a key can be read in Drive.
- Key: PBKDF2-HMAC-SHA256, 600,000 rounds, random 16-byte salt, password in Unicode NFC, 8 characters or more. Data: AES-256-GCM with a random 12-byte nonce, and the file's name or header as associated data so files can't be swapped.
- The key stays in the app's private storage so Auto Backup can run, and is left out of Android's own backup. The password itself is never stored.
- Nobody can reset the password, and the dialog says so: "Nobody can reset it: if you forget it and lose this phone, the backup can't be opened."
- **Change** makes a new salt and key and backs up again at once. When that backup is in, those locked with the old password are deleted, so one password opens everything that's left. If it has to wait for Wi-Fi, the old backups and old password stay valid until then.

### Auto Backup

Runs once a day when the battery isn't low. It skips a day when nothing changed, so identical backups don't push out older ones. An app may run more often; change "once a day" in the words to match.

### Back up over Wi-Fi only

- "Wi-Fi" means a connection Android calls unmetered. A phone hotspot counts as mobile data.
- It covers the button too. On mobile data the box shows "Waiting for Wi-Fi. The backup starts by itself." and the backup runs once Wi-Fi is there. Turning the switch off starts a waiting backup right away.
- Restoring, looking for backups and deleting work on any connection, because the person has just asked for them.

### Restore

1. Lists up to 3 backups by date and time, newest picked. A damaged one is left out if another can be read.
2. Warns that the backup replaces what's on the phone.
3. Asks for the password only if the phone doesn't have the right key.
4. Downloads and checks everything first. The phone changes only when all of it is there.
5. Then backs up once, so this phone carries on from there.

### Keeping the latest 3

- Upload the new backup first, then delete. A backup that is cut off leaves the old ones whole.
- Keep the new one and the 2 newest before it that the current password opens.
- Files such as photos are stored once and shared. Delete one only when none of the kept backups uses it.
- If the older backups can't be read because the connection dropped, delete nothing and tidy up next time.

### Delete all backups

Asks: "Delete all backups? Every `<App>` backup in this Google account is deleted, from other phones too, and can't be brought back. What's on this phone stays. Auto Backup is turned off."

Deletes the backups first and their files after, so one that is cut off never leaves a backup without its files; trying again finishes it. Auto Backup goes off, or the next run would put back what was just deleted. The account stays signed in. Afterwards the box says "All backups deleted. Auto Backup is off."

### Two phones, one account

Each install has a random id, written in its backups. A phone that finds the newest backup came from another install asks before replacing it, and Auto Backup stops with a message instead of overwriting it.

### Big files

Cover videos are about 15 MB each, up to 12 of them.

- Google's one-request upload takes 5 MB. Above that, use the resumable upload: ask for a place, then send the file there.
- Upload the files before the backup that lists them. A save that is cut off then carries on next time with the files that are still missing.
- Leave out of the "has anything changed" check whatever changes by itself, such as which cover is on show. Otherwise covers that take turns make a new backup each day and push the older ones out.
- Android's own backup stops at 25 MB per app, so keep these files out of it. After it restores, drop entries whose files are missing.

## Setting up a new app

1. In Google Cloud, turn on the Google Drive API, fill in the consent screen with the `drive.appdata` scope, and publish it.
2. Create an Android OAuth client with the app's package name and the SHA-1 of the key that signs its releases. No client id goes in the code.
3. Each app needs its own OAuth client. If apps share one Google Cloud project, check with a test account whether they also share the hidden folder before both write to it, and give each app its own file names either way.
4. Leave secrets and phone-only state out of the backup, such as API keys and widget layouts, and say so on the screen.

## Checks before release

- [ ] Sign in, back up, and see the right name, email and time.
- [ ] Back up 4 times with changes: 3 are listed, and the oldest of them restores with its files.
- [ ] Change the password, then restore on a clean install: the new one works and the old one doesn't.
- [ ] Back up on mobile data with Wi-Fi only on: it waits, then runs on Wi-Fi.
- [ ] Sign out, then sign in: Google asks which account.
- [ ] Delete all: Restore finds nothing, and nothing goes up the next day.
