# EpicWatch

A native Android app that monitors Epic Games Store giveaways for the Slovakia storefront.

## Features
- Polls Epic's public storefront promotions feed.
- Filters currently active 100%-discount promotions.
- Uses WorkManager for periodic background checks (15-minute minimum interval).
- Establishes a quiet first-run baseline to avoid old giveaway notification spam.
- Downloads game cover artwork and displays it in expanded notifications.
- Notification **Claim** action opens the official Epic Store product page.
- Enable/pause toggle and manual check button.

## Build
Open this repository in Android Studio, allow Gradle sync, and run the `app` configuration.
The project uses JDK 17, Android Gradle Plugin 8.13.2, Kotlin 2.2.21, and compile SDK 36.

## Notes and limitations
- The promotions endpoint is an undocumented public storefront endpoint and may change.
- WorkManager does not guarantee exact 15-minute execution; Android can defer background work.
- Android 13+ requires notification permission.
- This starter does not collect Epic passwords, scrape login pages, or automate account actions.
  The user completes claiming on Epic's official store page.
- This repository contains source code, not a signed APK. It has not yet been built or device-tested.

## Feed endpoint
`https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=SK&allowCountries=SK`
