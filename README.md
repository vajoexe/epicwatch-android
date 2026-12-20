<div align="center">
  <img src="./app/src/main/assets/branding/epicwatch-icon.svg" alt="EpicWatch" width="180">

  <h1>EpicWatch</h1>

  <p>Track free games on the Epic Games Store.</p>

  <h2><a href="https://github.com/vajoexe/epicwatch-android/releases">Download</a></h2>
</div>

## Features

- Tracks active Epic Games Store giveaways worldwide.
- Sends notifications for newly available giveaways.
- Optionally sign in to filter games already in your library.
- Browse current offers and open their Epic Store pages to claim them.
- Checks for new offers in the background.

## Privacy

Sign-in uses Epic's own hosted login page. EpicWatch does not ask for or handle your Epic password. Your refresh token is encrypted with Android Keystore and stored on your device.

EpicWatch does not claim games automatically. You always claim them through the Epic Games Store.

## Install

Download the APK from [GitHub Releases](https://github.com/vajoexe/epicwatch-android/releases) and install it on your Android device.

Android 8.0 or newer is required. Android 13 and newer require notification permission for giveaway alerts.

## Build

A self-contained build script is provided for Linux x86_64. It downloads its own JDK, Gradle and Android SDK into the project directory; Android Studio and system-wide SDK configuration are not required.

Install `curl`, `unzip`, `tar`, `sha256sum` and `python3`, then run:

```bash
bash ./build.sh
```

Accept the Android SDK licences when prompted. The script runs unit tests and builds a debug APK at `EpicWatch.apk` in the repository root.

## License

EpicWatch is licensed under the [GNU General Public License v3.0 only](./LICENSE).

## Notes

Epic's promotions and library endpoints are undocumented and may change. Android may also delay background checks to manage battery usage; the 15-minute WorkManager interval is a minimum, not a schedule guarantee.

EpicWatch is an independent project and is neither affiliated with nor endorsed by Epic Games.
