# JERO AI — Online Trading Companion

JERO AI is an Android trading-analysis companion designed to stay accessible in a user-granted floating overlay above other apps. The user independently reviews information and executes any real trades in their chosen trading app.

## Current foundation

- **Trading Desk:** overview, watchlist placeholders, Risk Lab, and local paper-trade journal.
- **Floating companion:** movable J bubble and compact companion panel, enabled only after the user grants Android's display-over-other-apps permission.
- **Execution boundary:** no broker connection, no order placement, modification, or closing.
- **Market data:** no prices are fabricated. A verified provider is required before live market data can be displayed.

## Online AI architecture (next milestone)

The app is intended to connect to an online AI service. Provider credentials must stay on a secured backend, not inside the APK. Requests should be user-initiated, clearly show connection/data status, and disclose what chart or text is sent. Do not upload screenshots or trading-account data without explicit user action.

## Roadmap

1. Build and verify overlay + Trading Desk on a physical Android device.
2. Add a user-controlled online AI chat/API gateway with secure server-side credentials.
3. Add explicit screenshot/chart sharing and explainable analysis.
4. Add verified market-data source, timestamps and stale-data indicators.
5. Add technical studies, manual annotations, strategy testing and paper-trade simulation.
6. Improve local journal, privacy controls and reliability.

## Safety, privacy and reliability

- The floating companion does not control or automate trading apps.
- No broker credentials or order APIs are included.
- Analysis is informational, may be wrong or delayed, and is not a guarantee of results.
- The user chooses what information to share with online services.
- Risk calculations are educational and depend on user-entered values.

## Build configuration

Kotlin + Jetpack Compose, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compileSdk/targetSdk 35, minSdk 26, Java 17, Gradle 8.9.
