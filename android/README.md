# JERO AI Trading Desk for Android

Native Android companion app built with Kotlin and Jetpack Compose.

## Product boundaries

JERO AI is an educational market-analysis and paper-trading companion. It does not connect to a broker, submit orders, or execute real-money trades. Market information and AI analysis must show their data source and timestamp when connected; the app must never invent live prices.

## Current build

Version 0.3.1 is an early trading-desk foundation.

Implemented:
- Dark trading-desk home screen with Overview, Risk Lab and Journal sections.
- Educational risk/reward calculator using user-entered simulation values.
- Offline learning coach with a small built-in library covering market structure, support/resistance, indicators, risk/reward, journaling and backtesting.
- Local paper-trading lab with long/short example validation, hypothetical R-multiple calculations, outcome records and basic review counts.
- Local CSV historical simulator for a basic long-only moving-average crossover, with configurable periods and assumed per-side fee, closed-trade counts, net change and observed drawdown.
- Screenshot preview checks for a newly saved image while the desk is open.
- Local paper-trade journal stored in app-private preferences.
- User-enabled floating bubble and companion panel, with an explicit stop control.
- Android MediaProjection screen-sharing session, started only after the Android system consent prompt.
- During an approved session, one latest screenshot is saved locally every 15 seconds, for up to 10 minutes. A persistent notification provides Stop Sharing.
- Screen capture is downscaled before image buffering and stored as a compressed JPEG in app-private storage. It is not uploaded.
- Live watchlist values are intentionally absent until a verified data provider is connected.

Not yet implemented:
- AI chart interpretation and a connected online AI service.
- Verified live market data and source/staleness indicators.
- Expanded backtesting (more strategies, full OHLC execution modelling, slippage/spread/tax models, robust out-of-sample testing) and richer performance analytics.
- Searchable knowledge base, document import and learning resources.
- Automated screenshot preview refresh and chart-specific cropping/OCR.
- Device-level runtime verification on supported phones.

## Build

The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Jetpack Compose and Java 17.

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds a debug APK and publishes it as the `jero-ai-debug-apk` artifact.

## Architecture

- UI: Jetpack Compose.
- Floating overlay: user-granted `SYSTEM_ALERT_WINDOW` and a visible foreground service.
- Screen sharing: Android MediaProjection consent, a visible media-projection foreground service, a persistent stop notification, and a bounded session.
- Local journal: app-private SharedPreferences for the current small dataset.
- Future structured data: use Room with migrations and explicit export/delete controls.
- Online AI: use a backend proxy; provider credentials must never be embedded in the APK.
- Market data: use a documented provider adapter; retain provider, instrument, timestamp, and stale-data status with every quote.

## Privacy and resource rules

- Screen capture is user-initiated, system-approved, visible, stoppable, time-limited, and local-only in this version.
- Never capture other apps invisibly or start screen sharing at boot.
- Do not request broad storage access; use Android's document picker for future imports.
- Keep user notes and journal entries in app-private storage and provide clear/delete controls.
- Make any future cloud processing opt-in and disclose what leaves the device.
- Do not keep the microphone active invisibly.
- Respect Android background execution, battery, memory and thermal limits.
- Do not implement broker order placement or real-money execution.
