# Purrlook

Home-screen widgets for Android: your stocks, your photos, and the next buses where you are.

- **Stocks:** tickers you pick from London (.L), SGX (.SI), Vietnam's HOSE (.VN) and the US. Make as many watchlists as you like; the widget shows one list at a time, and the arrows at its top right, beside refresh, change list. A list with one ticker, or a small widget, shows a big price with today's chart. Prices are delayed about 15 minutes and come from Yahoo Finance's free feed, which isn't an official API.
- **Photos:** a slideshow of photos you pick with Android's photo picker. Purrlook keeps a smaller copy of each, so the widget stays fast. Tap the photo for the next one, which slides in from the side. With "Slide by itself" on, it also moves on every 12 seconds while the widget is on screen. Tapping a photo no longer opens Purrlook; open the app from its icon. Each widget can show its own album.
- **Trains and buses:** live next-bus times at stops you choose (or find near you), in two columns on a wide widget (with several stops, each stop gets a column with its buses under it, and a short stop leaves room for the next one below), and MRT line disruption alerts for the lines you pick (none picked, no alerts shown). Each widget can show its own place, like Home or Office, or **Near me**: tapping ↻ on it reads where the phone is (only on that tap, never in the background) and shows the closest stops. Needs your own free LTA DataMall key, which you paste into the app; it never leaves the phone.

- **Lock screen:** a one-tap widget that locks the phone. It uses Android's device admin with one power only, lock the screen (an accessibility service would be blocked by Play Protect for sideloaded apps in Singapore). Switch it on once in the app; after a widget lock, the next unlock asks for your PIN, pattern or password rather than fingerprint or face. Switch it off in the app before uninstalling.

- **Lịch âm (lunar calendar):** today's Vietnamese lunar date (like "Mùng 6 tháng 11", năm Bính Ngọ) with this week or this month, Mùng 1 and Rằm marked with a light-red dot and the Buddhist commemorations with a red dot, and the days to keep in the next 30 days. Four designs by size: small, wide (this week), tall (with the list) and large (a month you can page through; tap a date to see it in the header, tap it again or ↺ to come back). All in Vietnamese, offline, no permissions. It uses Android's built-in ICU Chinese calendar, worked out for UTC+8 (China and Singapore); Vietnam's calendar uses UTC+7 and very rarely starts a month a day apart. A table covering 2024 to early 2037 is the fallback, and a test checks it against ICU for every day of 2024 to 2036. It redraws itself just after midnight.

- **Tic-tac-toe:** a game played on the widget itself. Choose the phone (easy plays at random, hard never loses) or 2 players when you add it, and change it later in the widget's settings, which starts a new game and clears the score. Against the phone you are X. The starting player alternates each game, and each widget keeps its own game and score.

**Widget setup:** adding a stocks, photo, trains-and-buses or tic-tac-toe widget opens its setup screen, and holding the widget and choosing its settings opens it again. It has a preview, a carousel to pick the list, album, place or opponent, and the widget's own style: for photos, Fit (Fill or Whole photo), Next photo (On tap or Every 12 s) and Order (Shuffle or As added); for stocks, buses and tic-tac-toe, Look (Phone, Light or Dark) and Background (Solid or See-through). The Photos tab's switches set where a new photo widget starts.

The app and the widgets follow a Light, Dark or System theme you pick in Settings (the gear on each screen). The look follows the design page: a warm off-white ground, white cards with rounded corners, one teal accent, Space Grotesk for titles and big numbers and Inter for text (both under the SIL Open Font License, in `app/src/main/assets/licenses`). Up is blue with ▲ and down is orange with ▼.

Widgets update about every 15 minutes (Android's shortest interval), and the ↻ button on a widget updates it now. Bus times on the widget are clock times, because a widget can't count down between updates; the app shows minutes.

Built with Kotlin, Jetpack Compose, Glance, WorkManager and DataStore.

**Google Drive backup:** turn it on in Settings and sign in with Google. Once a day Purrlook saves your watchlists, places, favourite buses, photo albums, pets, vegetarian days, lunar events and theme to its own hidden folder in your Drive; its permission covers that folder and nothing else in the Drive. Everything in it is locked on the phone (AES-256-GCM, with a key made from your password by PBKDF2) before it goes to Drive. You choose the password when you turn it on, and nobody can reset it: if you forget it and lose the phone, the backup can't be opened. Back up now, Restore and Change password are in the same place. The LTA key, the widgets on the home screen and the tic-tac-toe scores aren't in it. If the account already holds a backup from another phone or an earlier install, Purrlook asks before replacing it. To delete the backup, open Google Drive on the web, then Settings, Manage apps, Purrlook, Delete hidden app data. It works only in builds whose signing key is registered for `com.thangkieu.purrlook` in the Google Cloud project.

**Backup file:** Export in Settings saves the same things as one zip, photos included, wherever you choose; Import reads it back on any phone. It needs no Google account. The zip isn't locked with a password.

## Install on your phone

1. On your phone, open this repository's **Releases** page (signed in to GitHub) and download **purrlook.apk** from the newest release, called latest.
2. Open the downloaded file. Android asks whether to allow installing apps from that source. Allow it, then tap **Install**.
3. Long-press your home screen, tap **Widgets**, find **Purrlook**, and drag out Stocks, Photos, Transport, Lịch âm, Tic-tac-toe or Lock screen.

Each new build is signed with the same key, so later versions install over the old one and keep your settings.

## Build it yourself

```
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 17 and the Android SDK (API 35).

## Copyright

© 2026 thangkieu. All rights reserved. See LICENSE.
