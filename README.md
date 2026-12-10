# JERO AI — Trading Desk

JERO AI is a mobile-first trading analysis and practice workspace. The user remains responsible for all trading decisions and execution.

## Product boundaries

- Analysis and education workspace; it does not promise profitable results.
- No broker connection and no real order placement, modification, or closing.
- Paper-trading records are simulations, not real fills or account balances.
- Market prices must come from a clearly identified data source; the app must never invent or silently imply live prices.

## Current Android build

Native Android app built with Kotlin, Jetpack Compose, Gradle and Java 17. Open `android/` in Android Studio or use the GitHub Actions workflow at `.github/workflows/android.yml` to build a debug APK.

## Current screens

- **Overview:** workspace status, starter watchlist placeholders and roadmap.
- **Risk Lab:** educational risk amount and reward-to-risk calculator using user-entered values.
- **Journal:** local paper-trade notes saved in app-private storage.

## Roadmap

1. Verify the Android build and test the screens on a physical device.
2. Add a chart workspace and manual market-structure annotations.
3. Add transparent market-data integration with source, timestamp and stale-data indicators.
4. Add indicator calculations and explainable analysis; avoid presenting outputs as certainty.
5. Build a paper-trading simulator with explicit simulated fills and fees.
6. Add strategy backtesting with realistic assumptions and clear limitations.
7. Add trade journal analytics and review tools.
8. Add optional AI explanations for charts and strategies, with privacy controls.

## Safety, privacy and reliability

- Real execution is deliberately out of scope. No broker credentials or order APIs.
- Risk calculations are educational and depend on user-entered values; they do not determine whether a trade should be taken.
- Journal entries are stored locally in app-private preferences.
- No live prices are displayed until a verified data provider is integrated.
- Provider keys must not be embedded in the APK.

## Build configuration

- Kotlin + Jetpack Compose
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- compileSdk / targetSdk 35
- minSdk 26
- Java 17, Gradle 8.9
