# Muwani

A simple, offline money tracker for Android. Built with Kotlin, Jetpack Compose and Material 3.

| Home | Insights | Add | Pay debt | Dark |
|---|---|---|---|---|
| ![](app/screenshots/1_home.png) | ![](app/screenshots/2_insights.png) | ![](app/screenshots/3_add.png) | ![](app/screenshots/12_pay_debt.png) | ![](app/screenshots/5_home_dark.png) |

## Download
Get the APK from the [latest release](https://github.com/dimadisaputra/muwani/releases/latest) and open it on your phone (Android 8.0 or newer).
Android will ask you to allow installing apps from your browser or file manager the first time.
Installing a newer version over an older one keeps your data. Export a backup first to be safe: an older version can't open data or backups from a newer one.

## Features
- **Fast entry:** the amount field is focused right away and adds thousands separators as you type. Pick a category from the grid, then save. Account, date, quantity and note sit in one card below it with sensible defaults, starting on the account you used last. Set a quantity and the amount becomes the unit price, with the total shown live.
- **Home:** total balance (cash and bank accounts; card spending only lowers it once you pay the debt), this month's income and expenses, and transactions grouped by day. Swipe left to delete, with undo. Your total debt sits in the summary, and a row of cards below shows each account's balance. Tap a card to see that account's transactions.
- **Insights:** a donut chart and per-category breakdown for each month, for expenses or income. Tap a category to see the transactions behind it.
- **Categories:** add, rename, recolor or change the icon, and drag them by the handle so the ones you use sit first. If you delete a category, its transactions become "Uncategorized"; nothing else is deleted.
- **Accounts:** cash, bank, credit card and pay later, each with its own balance. Expenses on a card raise its debt, "Pay debt" moves money from cash or bank to the card without counting as spending again, and deleting an account leaves its transactions in place, unassigned.
- **Dates and times:** pick the day, and the hour and minute in the same dialog when you need them.
- **Settings:** currency (any ISO currency), light/dark/system theme, Material You dynamic color on Android 12 and up.
- **Backup:** export and import JSON. Import shows a preview and asks you to confirm before it replaces your data. You can also export CSV for spreadsheets.

## Privacy
Your data stays on your phone. The app has **no INTERNET permission**, and Android cloud backup and device transfer are switched off
(`allowBackup=false` + `data_extraction_rules.xml`). The only way to move your data is an export file you create yourself.

## Tech
- Room (SQLite) for storage, DataStore for settings, kotlinx.serialization for backups
- Amounts are stored as `Long` hundredths, so there are no floating-point rounding errors. IDR is shown without decimals.
- minSdk 26, target/compile SDK 35

## Build
Requires JDK 17+ and the Android SDK (set `sdk.dir` in `local.properties` or `ANDROID_HOME`).

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # minified, signed with the debug key (replace before publishing)
./gradlew testDebugUnitTest    # unit + Robolectric tests
./gradlew testDebugUnitTest -Proborazzi.test.record=true   # regenerate screenshots
```
