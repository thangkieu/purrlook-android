# Google Drive Backup in Purr apps

What the Google Drive Backup part of Settings does, in the same words and the same order in every Purr app. Copy this file into the app's repository, replace `<App>` and `<what's kept>`, and build to it. This is for apps with backup and restore only, such as Purr Widgets and Purrlight; apps that also sync follow Purrdo. Purr Widgets is the working example: [`DriveBackup.kt`](../app/src/main/java/com/thangkieu/purrlook/data/DriveBackup.kt), [`Vault.kt`](../app/src/main/java/com/thangkieu/purrlook/data/Vault.kt), [`Lock.kt`](../app/src/main/java/com/thangkieu/purrlook/data/Lock.kt), [`Drive.kt`](../app/src/main/java/com/thangkieu/purrlook/data/Drive.kt), [`BackupWorker.kt`](../app/src/main/java/com/thangkieu/purrlook/work/BackupWorker.kt) and [`BackupSettings.kt`](../app/src/main/java/com/thangkieu/purrlook/ui/BackupSettings.kt).

## The box, top to bottom

| Part | Words | What it does |
|---|---|---|
| Title | Google Drive Backup | |
| Account | *name*, *email*, "Last Drive backup: Wednesday, Dec 23, 2026 • 11:58 pm • 3 backups from this phone" (or "No Drive backup yet") | Shows whose Drive it is, when a backup last reached it, and how many this phone has there. |
| Account button | Sign out | Asks first, then leaves the account. See Sign out. |
| Encryption | End-to-end encrypted on device | Always on; there is no switch. |
| Encryption button | Change | Sets a new backup password. Screen readers hear "Change backup password". |
| Switch | **Auto Backup** "Backs up to Google Drive once a week, if anything changed" | On by default. |
| Switch | **Back up over Wi-Fi only** "Backups pause on mobile data and resume automatically on Wi-Fi" | On by default. |
| Main button | Back up to Google Drive | Backs up now. An app whose content is one kind of thing adds the number, such as "(361)" journal entries. Purr Widgets holds a mix, so it shows none. |
| Second button | Restore from Google Drive | Lists the backups to choose from. See Restore. |
| Footer | Keeps the latest 5 backups from each phone | |
| Footer button, red | Delete all backups | Asks first, then empties the app's Drive folder. |

A **Go back** box shows below, after the backup file box, once there is a restore to undo. See Go back.

Signed out, the box holds only one line on what is kept ("Keeps your `<what's kept>` in a `<App>` backups folder in your Google Drive, locked with a password you choose. `<App>` can only see the files it makes there.") and **Sign in with Google**.

While something runs, every button and switch waits and a progress bar shows with "Backing up…", "Looking for backups…", "Opening the backup…", "Restoring…" or "Deleting backups…". Closing Settings doesn't stop it. If something fails, the reason stays in the box until the next try. Say what to do about it: a full Drive, a missing permission, no connection, a busy Drive, a file that is gone and a key Google doesn't know each have their own words.

## Behaviour

### Sign in

1. Google's account picker opens. Ask only for the `drive.file` permission, which covers the files the app makes and nothing else in the Drive.
2. Name and email come from Drive's `about.get`, which that same permission allows, so no profile permission is needed.
3. If the account already holds a backup, ask before anything is written: "Backup found", with its date and phone, **Restore it** and **Keep this phone's data**. Neither touches other phones' backups.
4. If not, or if they keep this phone's data, ask for a new password, typed twice, then back up. An app with nothing in it signs in without making a backup.
5. The account is saved only once a password is set. Cancelling before that leaves the person signed out.

Stay with the picked account in later runs by naming it in each request, or a phone with two accounts could back up to the wrong one.

### Sign out

Asks: "Sign out of Google Drive? Backups stop on this phone, and the ones in Google Drive stay there. You'll need your backup password to restore them."

Stops all scheduled backups and forgets the account, the password's key and the last backup time. Nothing in Drive is deleted. The switches keep their positions. Don't revoke the Google permission.

### Encryption and the password

- Everything is locked on the phone before it is sent: content, photos and other files. Only the install id, the phone's name, the time, and the salt and rounds needed to turn the password into a key can be read in Drive.
- Key: PBKDF2-HMAC-SHA256, 600,000 rounds, random 16-byte salt, password in Unicode NFC, 8 characters or more. Data: AES-256-GCM with a random 12-byte nonce, and the file's name or header as associated data so files can't be swapped.
- The key stays in the app's private storage so Auto Backup can run, and is left out of Android's own backup. The password itself is never stored.
- Nobody can reset the password, and the dialog says so: "Nobody can reset it: if you forget it and lose this phone, the backup can't be opened."
- **Change** makes a new salt and key and backs up again at once. When that backup is in, those this phone locked with the old password are deleted, so one password opens everything this phone has there. Other phones keep their own password and backups. If it has to wait for Wi-Fi, the old backups and old password stay valid until then.

### Auto Backup

Backs up once a week, when something changed since the last one, so identical backups don't push out older ones. The job looks every day whether a backup is due, so a day without Wi-Fi puts it off by a day and not by a week. It waits while the battery is low.

It never backs up an app with nothing in it: a new or emptied phone mustn't push out the backups someone may need. Settings such as the theme don't count as something. The button still does what it says.

### Back up over Wi-Fi only

- "Wi-Fi" means a connection Android calls unmetered. A phone hotspot counts as mobile data.
- It covers the button too. On mobile data the box shows "Waiting for Wi-Fi. The backup starts by itself." and the backup runs once Wi-Fi is there. Turning the switch off starts a waiting backup right away.
- Restoring, looking for backups and deleting work on any connection, because the person has just asked for them.

### Restore

1. Lists every phone's backups by date and time, each with the phone's name ("This phone" for its own), newest picked.
2. Asks for the password only if the phone doesn't have the right key.
3. Shows the date, the phone and what's in it, such as "2 watchlists (5 stocks), 1 place, 14 photos", and asks before anything changes. The counts are locked with the rest, so they show only after the password. A damaged backup says so here, and another can be picked.
4. Downloads and checks everything first. The phone changes only when all of it is there. Files that are missing from Drive are left out, and the message afterwards says how many.
5. Keeps a copy of what the phone had. See Go back. If there is no room for it, nothing is restored.
6. Replaces what's on the phone, then backs up once, so this phone carries on from there with backups of its own.

A phone without a password goes on with the one that opened the backup. A phone that has its own keeps it.

### Go back

Each restore, from Drive or from a file, first keeps a copy of what the phone had. The last 5 copies stay. **Go back** shows the copy's date and counts, asks, brings back the newest copy and uses it up, so doing it again goes back to before the restore before that.

A copy only lists its photos and covers. Their files stay on the phone as long as a copy names them, also when the person deletes them in the app meanwhile. The copies stay out of Android's own backup.

### The folder

- "`<App>` backups", in plain sight in the person's Drive. Files carry private labels (Drive's `appProperties`) with the app, the install, the phone's name and whether it is a backup. Find files by label and not by folder or name, so renaming or moving the folder breaks nothing and Purr apps in one Google Cloud project never take each other's files.
- Backups are named after their time, such as `purr-widgets-backup-2026-12-26-2130.locked`.

### Backups from the hidden folder

Purr Widgets up to 1.3 kept its backups in Drive's hidden app folder (`drive.appdata`). They stay there and still open: Restore has **Look for backups from older versions**, which asks for that permission only then, and only reads. Delete all backups leaves them alone and says so. New apps don't need this.

### Keeping the latest 5 of each phone

- Upload the new backup first, then delete. A backup that is cut off leaves the old ones whole.
- Keep the new one and this phone's 4 newest before it that the current password opens.
- A phone deletes only files it made itself. Backups from other phones, or from an earlier install, stay until Delete all.
- Files such as photos are stored once for each phone and shared by its backups. Delete one only when none of the kept backups uses it.
- If the older backups can't be read because the connection dropped, delete nothing and tidy up next time.

### Delete all backups

Asks: "Delete all backups? Every backup in the `<App>` backups folder is deleted, from other phones too, and can't be brought back. What's on this phone stays. Auto Backup is turned off." Purr Widgets adds that backups older versions made stay.

Deletes the backups first and their files after, so one that is cut off never leaves a backup without its files; trying again finishes it. Auto Backup goes off, or the next run would put back what was just deleted. The account stays signed in. Afterwards the box says "All backups deleted. Auto Backup is off."

### Two phones, one account

Each install has a random id, written on its files, and keeps its own 5 backups beside the others'. Two phones back up without asking about or touching each other's. Nothing is merged: this is backup, not sync.

### Big files

Cover videos are about 15 MB each, up to 12 of them.

- Google's one-request upload takes 5 MB. Above that, use the resumable upload: ask for a place, then send the file there.
- Upload the files before the backup that lists them. A save that is cut off then carries on next time with the files that are still missing.
- Leave out of the "has anything changed" check whatever changes by itself, such as which cover is on show. Otherwise covers that take turns make a new backup each week and push the older ones out.
- Android's own backup stops at 25 MB per app, so keep these files out of it. After it restores, drop entries whose files are missing.

## Setting up a new app

1. In Google Cloud, turn on the Google Drive API, fill in the consent screen with the `drive.file` scope, and publish it. Purr Widgets also needs `drive.appdata`, for its old backups.
2. Create an Android OAuth client with the app's package name and the SHA-1 of the key that signs its releases. No client id goes in the code.
3. Each app needs its own OAuth client. Apps that share one Google Cloud project can see each other's files, so each needs its own app label, folder and file names.
4. Leave secrets and phone-only state out of the backup, such as API keys and widget layouts, and say so on the screen.

## Checks before release

- [ ] Sign in, back up, and see the right name, email and time.
- [ ] Back up 6 times with changes: 5 are listed with this phone's name, and the oldest of them restores with its files.
- [ ] Find the folder in Google Drive, rename it, and back up again: it goes to the same folder.
- [ ] Restore: the date and counts show first. Restore a second backup, then Go back twice: the phone is as it was.
- [ ] Sign in on a second phone with nothing in the app: no backup is made. Restore the first phone's, and see both phones in the list.
- [ ] Change the password, then restore on a clean install: the new one works and the old one doesn't.
- [ ] Back up on mobile data with Wi-Fi only on: it waits, then runs on Wi-Fi.
- [ ] Sign out, then sign in: Google asks which account.
- [ ] Delete all: Restore finds nothing, and nothing goes up the next week.
