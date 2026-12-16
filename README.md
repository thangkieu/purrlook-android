# Purrlook

Home-screen widgets for Android: your stocks, your photos, and the next buses where you are.

- **Stocks:** tickers you pick from London (.L), SGX (.SI), Vietnam's HOSE (.VN) and the US. Make as many watchlists as you like; the widget shows one list per card, and you swipe the cards up or down to change list. A list with one ticker, or a small widget, shows a big price with today's chart. Prices are delayed about 15 minutes and come from Yahoo Finance's free feed, which isn't an official API.
- **Photos:** a slideshow of photos you pick with Android's photo picker. Purrlook keeps a smaller copy of each, so the widget stays fast. It slides by itself every 12 seconds or with the arrows. Each widget can show its own album.
- **Trains and buses:** live next-bus times at stops you choose (or find near you), and MRT line disruption alerts. Each widget can show its own place, like Home or Office. Needs your own free LTA DataMall key, which you paste into the app; it never leaves the phone.

- **Lock screen:** a one-tap widget that locks the phone like the power button, so fingerprint and face unlock keep working. It uses an accessibility service that listens to nothing and only presses lock. Setting it up once: on Android 13 and later, allow restricted settings in Purrlook's App info; switch on "Purrlook lock" under Accessibility; set Purrlook's battery use to Unrestricted, because some phones' battery savers stop the service. Tapping the widget before that opens these steps in the app.

The app and the widgets follow a Light, Dark or System theme you pick in Settings (the gear on each screen). The look follows the design page: a warm off-white ground, white cards with rounded corners, one teal accent, Space Grotesk for titles and big numbers and Inter for text (both under the SIL Open Font License, in `app/src/main/assets/licenses`). Up is blue with ▲ and down is orange with ▼.

Widgets update about every 15 minutes (Android's shortest interval), and the ↻ button on a widget updates it now. Bus times on the widget are clock times, because a widget can't count down between updates; the app shows minutes.

Built with Kotlin, Jetpack Compose, Glance, WorkManager and DataStore.

## Install on your phone

1. On your phone, open this repository's **Releases** page (signed in to GitHub) and download **purrlook.apk** from the newest release, called latest.
2. Open the downloaded file. Android asks whether to allow installing apps from that source. Allow it, then tap **Install**.
3. Long-press your home screen, tap **Widgets**, find **Purrlook**, and drag out Stocks, Photos or Trains and buses.

Each new build is signed with the same key, so later versions install over the old one and keep your settings.

## Build it yourself

```
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 17 and the Android SDK (API 35).
