# Purr Widgets

Home-screen widgets for Android: your stocks, your photos, and the next buses where you are.

- **Stocks:** tickers you pick from London (.L), SGX (.SI), Vietnam's HOSE (.VN) and the US. Make as many watchlists as you like; the widget shows one list at a time, and the arrows at its top right, beside refresh, change list. A list with one ticker, or a small widget, shows a big price with today's chart. A wide widget (three columns or more) gives each ticker its own row and chart. Prices are delayed about 15 minutes and come from Yahoo Finance's free feed, which isn't an official API.
- **Photos:** a slideshow of photos you pick with Android's photo picker. Purr Widgets keeps a smaller copy of each, so the widget stays fast. Tap the photo for the next one, which slides in from the side. With "Slide by itself" on, it also moves on every 12 seconds while the widget is on screen. Tapping a photo no longer opens Purr Widgets; open the app from its icon. Each widget can show its own album.
- **Trains and buses:** live next-bus times at stops you choose (or find near you), in two columns on a wide widget (with several stops, each stop gets a column with its buses under it, and a short stop leaves room for the next one below), and MRT line disruption alerts for the lines you pick (none picked, no alerts shown). Each widget can show its own place, like Home or Office, or **Near me**: tapping ↻ on it reads where the phone is (only on that tap, never in the background) and shows the closest stops. Needs your own free LTA DataMall key, which you paste into the app; it never leaves the phone.

- **Lịch âm (lunar calendar):** today's Vietnamese lunar date (like "Mùng 6 tháng 11", năm Bính Ngọ) with this week or this month, Mùng 1 and Rằm marked with a light-red dot and the Buddhist commemorations with a red dot, and the days to keep in the next 30 days. Lunar events you add on the Lịch âm tab, such as a giỗ, are marked and listed there too, on the solar day they fall on each year; in a year with a leap month they use the regular month, unless the event is set to include the leap one. "Sync lunar events" in Settings also copies them into the phone's own calendar app: a separate calendar named Lunar events, with an all-day event on each solar day they fall on, for this year and the next 10. It follows every change you make, fills in a new year when one comes, and asks for calendar access when you turn it on. It stays on the phone (it isn't sent to a Google account), Purr Widgets touches no other calendar, and turning the switch off removes it. Do that before uninstalling, or the calendar stays behind. Four designs by size: small, wide (this week), tall (with the list) and large (a month you can page through; tap a date to see it in the header, tap it again or ↺ to come back). All in Vietnamese, offline, no permissions. It uses Android's built-in ICU Chinese calendar, worked out for UTC+8 (China and Singapore); Vietnam's calendar uses UTC+7 and very rarely starts a month a day apart. A table covering 2024 to early 2037 is the fallback, and a test checks it against ICU for every day of 2024 to 2036. It redraws itself just after midnight.

- **Tic-tac-toe:** a game played on the widget itself. Choose the phone (easy plays at random, hard never loses) or 2 players when you add it, and change it later in the widget's settings, which starts a new game and clears the score. Against the phone you are X. The starting player alternates each game, and each widget keeps its own game and score. The Board setting also offers 6 × 6, where 4 in a row wins. It needs a 4×4 widget or bigger, so its squares stay large enough to tap; on a smaller one it asks you to resize. There, easy misses some of your threes and hard plans several moves ahead. Whoever starts on 6 × 6 can force a win, so against hard you always start.

**Widget setup:** adding a stocks, photo, trains-and-buses or tic-tac-toe widget opens its setup screen, and holding the widget and choosing its settings opens it again. It has a preview, a carousel to pick the list, album, place or opponent, and the widget's own style: for photos, Fit (Fill or Whole photo), Next photo (On tap or Every 12 s) and Order (Shuffle or As added); for stocks, buses and tic-tac-toe, Look (Phone, Light or Dark) and Background (Solid or See-through). The Photos tab's switches set where a new photo widget starts.

The app and the widgets follow a Light, Dark or System theme you pick in Settings (the gear on each screen). The look follows the design page: a warm off-white ground, white cards with rounded corners, one teal accent, Space Grotesk for titles and big numbers and Inter for text (both under the SIL Open Font License, in `app/src/main/assets/licenses`). Up is blue with ▲ and down is orange with ▼.

Widgets update about every 15 minutes (Android's shortest interval), and the ↻ button on a widget updates it now. Bus times on the widget are clock times, because a widget can't count down between updates; the app shows minutes.

Built with Kotlin, Jetpack Compose, Glance, WorkManager and DataStore.

**Your own cover:** tap the painted cat at the top of any tab, or Cover in Settings, to put a photo or a short video there. As in Purrdo, it then fills the whole top of the app, under the status bar, with the title and buttons on it, and folds to a slim bar as you scroll. You can move, zoom, dim and blur it, let the app take its colours from it, keep up to 12, tap for the next one, and let them change on open, hourly or daily. A long press on it opens your covers, where you hold a picture and drag it to change the order, and where Undo brings back one you removed. With TalkBack, the cover has a "Next cover" action and each picture "Move earlier" and "Move later". A video becomes a silent copy of at most 30 seconds and 720p. It plays only while the app is open and the cover is in view, and a still picture shows instead on Battery Saver or with Android's animations off. Purr Widgets keeps its own copies on the phone, and its Google Drive backup and backup file include them, with their positions and settings. Android's own backup leaves the pictures out, because it stops at 25 MB per app. Widgets on the home screen don't show it.

**Google Drive backup:** sign in with Google in Settings. Once a week, if anything changed, Purr Widgets saves your watchlists, places, favourite buses, photo albums, covers, vegetarian days, lunar events and theme to a "Purr Widgets backups" folder in your Drive; its permission (`drive.file`) covers only the files it makes itself. Everything in them is locked on the phone (AES-256-GCM, with a key made from your password by PBKDF2) before it goes to Drive; only the time and the phone's name can be read there. You choose the password when you sign in, and nobody can reset it: if you forget it and lose the phone, the backup can't be opened. Settings also has switches for Auto Backup and for backing up over Wi-Fi only, and buttons to back up now, restore, change the password, sign out, and delete all backups. Each phone keeps its own latest 5 backups, marked with its name, and never touches another phone's. A phone with nothing in the app is never backed up by itself. A restore first shows when the backup was made and what's in it, and Go back undoes each of the last 5 restores. This is a backup, not a sync: phones don't share changes. The LTA key, the widgets on the home screen, the tic-tac-toe scores and whether lunar events are copied to the phone's calendar aren't in it. Versions up to 1.3 backed up to a hidden folder instead; Restore can still look for those. It works only in builds whose signing key is registered for `com.thangkieu.purrlook` in the Google Cloud project. Each photo or video goes up once from each phone, however many of its backups use it. A cover video is about 15 MB at most, so 12 of them make a backup of about 200 MB; if you swap all 12 between backups, the 5 kept backups can reach about 1 GB. How each part behaves is written up for all Purr apps in [docs/drive-backup-spec.md](docs/drive-backup-spec.md).

**Backup file:** Export in Settings saves the same things as one zip, photos and cover videos included (about 200 MB with 12 full-length videos), wherever you choose; Import shows what's in it, then reads it back on any phone. It needs no Google account. The zip isn't locked with a password.

## Install on your phone

1. On your phone, open this repository's **Releases** page (signed in to GitHub) and download **purrlook.apk** from the newest version, such as v1.0.0 (or from **latest**, the newest test build, until the first version is out).
2. Open the downloaded file. Android asks whether to allow installing apps from that source. Allow it, then tap **Install**.
3. Long-press your home screen, tap **Widgets**, find **Purr Widgets**, and drag out Stocks, Photos, Transport, Lịch âm or Tic-tac-toe.

Each new build is signed with the same key, so later versions install over the old one and keep your settings.

## The pet widget

It is now its own app, [Purr Pet](https://github.com/thangkieu/purrpet-android). To move your pets, export a backup file in Purr Widgets' Settings and import it in Purr Pet. Purr Widgets no longer shows them, but it keeps the pets it had, and its backups still carry them, so you can do this after updating too.

## Make a release

Push a tag with the version number to a commit on main. GitHub Actions tests it, builds the signed release APK and publishes it under that tag.

```
git tag v1.4.0
git push origin v1.4.0
```

- `v1.4.0` becomes a normal release, and the app shows version 1.4.0. A tag with a suffix, like `v1.4.0-beta.1`, is a test build and is marked pre-release.
- The APK is always called `purrlook.apk`.
- `versionCode` is the Build workflow's run number, so it goes up with every build. Keep the workflow in `build.yml`: a new workflow file would start again from 1, and phones refuse to go down.
- For custom release notes, add `.github/release-notes/v1.4.0.md` before tagging.
- Every push to main still updates the rolling `latest` test build, and the app shows its number, like "build 171".

### The signing key

The key is not in the repo. The workflow reads it from two repository secrets, `PURRLOOK_KEYSTORE_BASE64` (a PKCS12 keystore as base64, with the key named `purrlook`) and `PURRLOOK_KEYSTORE_PASSWORD`. Up to build 93 the app was signed with an older key, so each build also carries proof that the old key handed over to the new one. That is how phones with the old app can update without losing data. Once a phone has a build with the new key, it refuses builds signed with only the old one.

`SIGNER_SHA256` in `build.yml` pins the new key's certificate. Builds of main and tags stop before publishing if the key is missing or different. Keep a private backup of the keystore and password: without them the app can't be updated in place.

## Build it yourself

```
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 17 and the Android SDK (API 35). A build made this way is signed with your own computer's debug key, so it can't install over a downloaded Purr Widgets.

## Copyright

© 2026 thangkieu. All rights reserved. See LICENSE.
