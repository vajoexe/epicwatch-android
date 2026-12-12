# EpicWatch

![Android CI](https://github.com/vajoexe/epicwatch-android/actions/workflows/android-ci.yml/badge.svg)

A native Android app that watches Epic Games Store giveaways for the Slovakia storefront and surfaces new offers with their cover art.

## What it does

- Reads Epic's public storefront promotions feed for **Slovakia (SK)**.
- Filters promotions by their actual start/end window and zero-price discount.
- Checks in the background with WorkManager (15-minute minimum interval).
- Shows new giveaways as rich notifications with cover artwork.
- Provides a live in-app list of currently free games.
- Opens the official Epic Store product page from **Claim on Epic**.
- Includes pause/resume monitoring and a manual check.

## App design

EpicWatch uses a dark, low-glare interface with a purple accent, compact monitoring controls, and artwork-led game cards. It includes a custom launcher icon and a dedicated notification glyph.

## Build locally

1. Install Android Studio and JDK 17.
2. Open this repository in Android Studio.
3. Allow Gradle sync to finish.
4. Run the `app` configuration on an Android 8.0+ device or emulator.

The project currently uses Android Gradle Plugin 8.13.2, Kotlin 2.2.21, Gradle 8.13, and Android SDK 36.

## Continuous integration

GitHub Actions runs on pushes and pull requests targeting `main`. It:
1. Sets up Java 17, Gradle 8.13, and Android SDK 36.
2. Runs the JVM unit tests.
3. Builds the debug APK.
4. Uploads the APK as a 14-day workflow artifact.

## Important limitations

- The promotions endpoint is an undocumented Epic storefront endpoint and may change without notice.
- WorkManager's 15-minute interval is a minimum, not a punctuality guarantee. Android battery management can defer jobs.
- Android 13+ requires notification permission.
- The first successful background poll silently records giveaways already active at install time, avoiding a burst of old notifications.
- Claiming is completed on Epic's official website. EpicWatch does not collect passwords, scrape login pages, or store Epic session credentials.
- This repository contains source code. A debug APK is produced by CI; no signed release build is configured yet.
- CI verifies compilation and unit tests, but it does not replace testing on a physical Samsung device.

## Storefront feed

`https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=SK&allowCountries=SK`
