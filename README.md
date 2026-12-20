# EpicWatch

![Android CI](https://github.com/vajoexe/epicwatch-android/actions/workflows/android-ci.yml/badge.svg)

A native Android app that watches Epic Games Store giveaways for Slovakia and filters notifications against your Epic library.

## What it does

- Signs in through Epic's own hosted account login page.
- Exchanges the one-time authorization code using the same Epic OAuth flow used by Legendary.
- Encrypts the Epic refresh token with an Android Keystore AES-GCM key.
- Reads Epic's public storefront promotions feed for **Slovakia (SK)**.
- Retrieves the signed-in account's library from Epic's library service, including every cursor page.
- Compares the catalog product IDs inside each storefront offer with owned library catalog item IDs. It does not confuse the storefront offer ID with a catalog item ID, and checks every product in bundle offers.
- Checks in the background with WorkManager (15-minute minimum interval).
- Shows newly available, unowned giveaways as rich notifications with cover artwork.
- Provides a live in-app list of currently free, unowned games.
- Opens the official Epic Store product page to complete claiming.

## Account and privacy

EpicWatch does not ask for or handle your Epic password. Sign-in is displayed on Epic's own HTTPS login page; EpicWatch reads only the one-time authorization response needed to obtain tokens. The refresh token is encrypted using a key held by Android Keystore. Access tokens are requested when needed and are not persisted.

Disconnecting removes the locally stored refresh token and account label. EpicWatch does not claim games automatically.

The OAuth client identifier and secret are the public Epic Games Launcher client credentials used by Legendary; they are embedded client credentials, not private credentials belonging to the user.

## Build locally (Linux x86_64)

The repository includes a self-contained build bootstrap. You do **not** need Android Studio, a system-wide Java switch, a preinstalled Gradle, or a writable system Android SDK.

Install the small host utilities if they are not already present:

- `curl`
- `unzip`
- `tar`
- `sha256sum`
- `python3`

Then run:

```bash
bash ./build.sh
```

On its first run, the script downloads and keeps everything under `.epicwatch-build/` inside this checkout:

- Eclipse Temurin JDK 17 (verified against Adoptium's published SHA-256)
- Gradle 8.13 (verified against Gradle's published SHA-256)
- Android command-line tools, Android SDK Platform 36, and Build Tools 35.0.0

The script asks you to accept Google's Android SDK licenses on the first run, installs the required SDK packages, runs JVM unit tests, builds the debug APK, and copies it to **`EpicWatch.apk`** in the repository root. Later builds reuse the downloaded toolchain and Gradle dependency cache.

The script temporarily points Gradle at its project-local SDK and restores any existing `local.properties` when it exits. It does not use sudo or modify system Java/Android SDK installations. Delete `.epicwatch-build/` if you want to remove the downloaded toolchain and start fresh.

## Continuous integration

GitHub Actions runs on pushes and pull requests targeting `main`. It sets up Java 17 and Android SDK 36, runs JVM unit tests, builds the debug APK, and uploads it as a 14-day workflow artifact. Successful pushes to `main` also update the rolling **Latest Build** GitHub Release.

## Important limitations

- Epic's promotions and library endpoints are undocumented service APIs and may change without notice.
- The library response is paginated; a failed page causes the whole check to fail rather than treating a partial library as complete.
- The ownership filter compares catalog item IDs exposed by the storefront offer and library response. Epic may represent some editions or bundles through related catalog products that are not directly listed in the promotion payload; those cases may need a deeper catalog ownership lookup.
- Without a signed-in Epic account, EpicWatch displays promotions but does not send notifications, because it cannot safely determine ownership.
- WorkManager's 15-minute interval is a minimum, not a punctuality guarantee. Android battery management can defer jobs.
- Android 13+ requires notification permission.
- The first successful account-aware poll silently records currently active unowned giveaways, avoiding a burst of old notifications.
- CI verifies compilation and unit tests, but physical-device testing is still required, especially for Epic's login flow and library response.

## Storefront feed

`https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=SK&allowCountries=SK`

## Library service

`https://library-service.live.use1a.on.epicgames.com/library/api/public/items?includeMetadata=true`
