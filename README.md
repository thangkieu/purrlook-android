# Purr Widgets

Home-screen widgets for Android: your stocks, your photos, and the next buses where you are.

- **Stocks:** tickers you pick from London (.L), SGX (.SI), Vietnam's HOSE (.VN) and the US. Make as many watchlists as you like; the widget shows one list at a time, and the arrows at its top right, beside refresh, change list. A list with one ticker, or a small widget, shows a big price with today's chart. Prices are delayed about 15 minutes and come from Yahoo Finance's free feed, which isn't an official API.
- **Photos:** a slideshow of photos you pick with Android's photo picker. Purr Widgets keeps a smaller copy of each, so the widget stays fast. Tap the photo for the next one, which slides in from the side. With "Slide by itself" on, it also moves on every 12 seconds while the widget is on screen. Tapping a photo no longer opens Purr Widgets; open the app from its icon. Each widget can show its own album.
- **Trains and buses:** live next-bus times at stops you choose (or find near you), in two columns on a wide widget (with several stops, each stop gets a column with its buses under it, and a short stop leaves room for the next one below), and MRT line disruption alerts for the lines you pick (none picked, no alerts shown). Each widget can show its own place, like Home or Office, or **Near me**: tapping ↻ on it reads where the phone is (only on that tap, never in the background) and shows the closest stops. Needs your own free LTA DataMall key, which you paste into the app; it never leaves the phone.

- **Lock screen:** a one-tap widget that locks the phone. It uses Android's device admin with one power only, lock the screen (an accessibility service would be blocked by Play Protect for sideloaded apps in Singapore). Switch it on once in the app; after a widget lock, the next unlock asks for your PIN, pattern or password rather than fingerprint or face. Switch it off in the app before uninstalling.

- **Lịch âm (lunar calendar):** today's Vietnamese lunar date (like "Mùng 6 tháng 11", năm Bính Ngọ) with this week or this month, Mùng 1 and Rằm marked with a light-red dot and the Buddhist commemorations with a red dot, and the days to keep in the next 30 days. Four designs by size: small, wide (this week), tall (with the list) and large (a month you can page through; tap a date to see it in the header, tap it again or ↺ to come back). All in Vietnamese, offline, no permissions. It uses Android's built-in ICU Chinese calendar, worked out for UTC+8 (China and Singapore); Vietnam's calendar uses UTC+7 and very rarely starts a month a day apart. A table covering 2024 to early 2037 is the fallback, and a test checks it against ICU for every day of 2024 to 2036. It redraws itself just after midnight.

- **Tic-tac-toe:** a game played on the widget itself. Choose the phone (easy plays at random, hard never loses) or 2 players when you add it, and change it later in the widget's settings, which starts a new game and clears the score. Against the phone you are X. The starting player alternates each game, and each widget keeps its own game and score. The Board setting also offers 6 × 6, where 4 in a row wins. It needs a 4×4 widget or bigger, so its squares stay large enough to tap; on a smaller one it asks you to resize. There, easy misses some of your threes and hard plans several moves ahead. Whoever starts on 6 × 6 can force a win, so against hard you always start.

- **Pet:** a small pet, such as a cat, a dog or a marimo (a little moss ball), that lives on the home screen. Tap Feed, Play or Clean, whose rings show how full each need is, or tap the pet to stroke it. Now and then Play starts a game of hide and seek: tap the box, cup or pot you think it hides in. Pets that live in water have a fish bowl. Every size from 2×2 to 4×4 has its own layout, and the taller ones add a shelf with the last gifts it brought you. From 18 December to 1 January the room is decorated for Christmas; a switch in the pet's settings turns that off.

**Widget setup:** adding a stocks, photo, trains-and-buses or tic-tac-toe widget opens its setup screen, and holding the widget and choosing its settings opens it again. It has a preview, a carousel to pick the list, album, place or opponent, and the widget's own style: for photos, Fit (Fill or Whole photo), Next photo (On tap or Every 12 s) and Order (Shuffle or As added); for stocks, buses and tic-tac-toe, Look (Phone, Light or Dark) and Background (Solid or See-through). The Photos tab's switches set where a new photo widget starts.

The app and the widgets follow a Light, Dark or System theme you pick in Settings (the gear on each screen). The look follows the design page: a warm off-white ground, white cards with rounded corners, one teal accent, Space Grotesk for titles and big numbers and Inter for text (both under the SIL Open Font License, in `app/src/main/assets/licenses`). Up is blue with ▲ and down is orange with ▼.

Widgets update about every 15 minutes (Android's shortest interval), and the ↻ button on a widget updates it now. Bus times on the widget are clock times, because a widget can't count down between updates; the app shows minutes.

Built with Kotlin, Jetpack Compose, Glance, WorkManager and DataStore.

**Google Drive backup:** turn it on in Settings and sign in with Google. Once a day Purr Widgets saves your watchlists, places, favourite buses, photo albums, pets, vegetarian days, lunar events and theme to its own hidden folder in your Drive; its permission covers that folder and nothing else in the Drive. Everything in it is locked on the phone (AES-256-GCM, with a key made from your password by PBKDF2) before it goes to Drive. You choose the password when you turn it on, and nobody can reset it: if you forget it and lose the phone, the backup can't be opened. Back up now, Restore and Change password are in the same place. The LTA key, the widgets on the home screen and the tic-tac-toe scores aren't in it. If the account already holds a backup from another phone or an earlier install, Purr Widgets asks before replacing it. To delete the backup, open Google Drive on the web, then Settings, Manage apps, Purr Widgets, Delete hidden app data. It works only in builds whose signing key is registered for `com.thangkieu.purrlook` in the Google Cloud project.

**Backup file:** Export in Settings saves the same things as one zip, photos included, wherever you choose; Import reads it back on any phone. It needs no Google account. The zip isn't locked with a password.

## Install on your phone

1. On your phone, open this repository's **Releases** page (signed in to GitHub) and download **purrlook.apk** from the newest version, such as v1.0.0 (or from **latest**, the newest test build, until the first version is out).
2. Open the downloaded file. Android asks whether to allow installing apps from that source. Allow it, then tap **Install**.
3. Long-press your home screen, tap **Widgets**, find **Purr Widgets**, and drag out Stocks, Photos, Transport, Lịch âm, Tic-tac-toe, Pet or Lock screen.

Each new build is signed with the same key, so later versions install over the old one and keep your settings.

## Add a pet

1. Put its pictures in `app/src/main/res/drawable-nodpi`, named `pet_<species>_<age>_<picture>.webp`: 74 for each age, called the same as the cat's. Start with the baby. Until an older age has its own, the pet keeps the drawings of the age before. The build stops and lists the files if an age is incomplete.
2. Add one entry at the end of `Species` in `core/Pet.kt`: its label, home, what it chases and what it hides in. Never rename or remove a species, because saved pets use the name.
3. Only for a new home, thing to chase or hiding place: add it to `Home`, `Chase` or `HidingPlace` in the same file, then its picture and sizes where the compiler asks for them.

The tests go through every species, age and picture by themselves.

## Add a festive room

1. Add an entry to `Festival` in `core/Festival.kt`: the holiday's treat, whose date it uses, and how many days before and after to decorate.
2. Add its pictures. The wall, skirting, floor, rug, big corner piece, string, window and fish bowl's garland are `.webp` files in `drawable-nodpi`. All but the bowl's come in a light and a dark version. Name them, except the window and the bowl's, in `values/drawables.xml` and `values-night/drawables.xml`.
3. Give its wall colour and pictures in `widgets/PetDecor.kt`, where the compiler asks for them, and update the text of the switch in `widgets/PetSetupActivity.kt`.

To see a room on any day, tap the title "Pet" in the pet's settings seven times, then "Festive room".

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
- Every push to main still updates the rolling `latest` test build.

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
