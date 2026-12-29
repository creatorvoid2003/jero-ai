# JERO AI Trading Desk for Android

Native Android educational trading companion built with Kotlin and Jetpack Compose.

## Product boundaries

JERO AI is an educational market-analysis and paper-trading companion. It does not connect to a broker, submit orders, or execute real-money trades. It must not fabricate prices or claim AI analysis is connected when no backend is configured.

## Current development release

Version 0.5.7 (development line; check Gradle versionCode/versionName for the exact APK build).

Implemented in the Android client:
- Dark trading desk with Overview, Risk Lab, Journal, Offline Coach, Paper Lab, Backtest, Online AI and Market Data sections.
- Educational risk/reward calculator using hypothetical values, with a clearly qualified theoretical unit estimate and illustrative reward amount.
- Local journal and long/short paper-trade examples stored in app-private preferences, with bounded history, user-entered realized R outcomes, win rate, total/average R and observed drawdown summaries.
- Offline learning library for market structure, support/resistance, indicators, risk/reward, journaling and backtesting.
- Local CSV moving-average crossover backtest using close prices, configurable periods and an assumed fee per side. Reports closed trades, wins/losses, hypothetical net change and closed-trade drawdown.
- User-started floating companion overlay with explicit stop control.
- Android MediaProjection screenshot session only after Android system consent; Android 13+ notification permission is requested before starting foreground capture/overlay services; in-app and persistent-notification stop controls are available; session stops after 10 minutes and stale active state is recovered after unexpected service termination.
- One latest full-screen screenshot saved locally every 15 seconds, downscaled and JPEG-compressed through a temporary file to avoid partial previews. It is never uploaded automatically.
- Screenshot preview refresh while the desk is open.
- Configurable HTTPS online AI client. API-provider secrets are not stored in the APK.
- Educational AI orchestration core with a model-adapter interface, bounded in-memory conversation context, prompt policy, input-size checks and a conservative response guard. The core is connected to the Online AI chat flow; it still requires a real configured backend/model and does not itself contain an LLM.
- User-initiated voice dictation and tap-to-read speech output through Android speech services; JERO does not listen or speak in the background.
- Personal knowledge base for up to 10 small text-based documents, with offline search, individual deletion and optional one-time AI explanation after confirmation.
- Optional one-time screenshot submission for chart explanation, only after an explicit confirmation dialog. Screenshot size is limited and the user is warned to hide account/personal information.
- Configurable HTTPS market-data client. Quotes are shown only when the backend returns valid prices, a provider name and an ISO-8601 timestamp; stale timestamps are flagged.
- Manual device dashboard showing system-reported physical RAM, storage and battery snapshots; no continuous monitoring or device identifiers.
- Private chart-observation journal with instrument, timeframe, trend, structure, levels, invalidation notes, individual deletion and a 50-entry cap.
- User-triggered JSON export and explicit-confirmation restore of local journals, chart notes, knowledge documents and endpoint URLs through Android's document picker; screenshots are excluded.
- Clear controls for configured AI and market-data endpoints and in-memory chat history.

Not yet connected or verified:
- A real online AI provider/backend. The client needs an HTTPS endpoint that implements the contract below.
- A real market-data provider/backend. The client needs an HTTPS endpoint that implements the quote contract below.
- Live AI chart interpretation until a compatible backend is configured and validated.
- Expanded backtesting with full OHLC fill modelling, spread/slippage/tax modelling, multiple strategies, robust out-of-sample testing and richer metrics.
- Full PDF/Word document extraction and export; the current knowledge importer supports small text, Markdown, CSV and JSON documents only. Backup/restore covers the app's local JSON data.
- Advanced device analytics beyond the current manual RAM, storage and battery snapshot.
- Runtime testing on physical devices, including Android 15 and low-memory devices.

## Backend contracts

### AI endpoint

Configure an HTTPS URL in the Online AI section. The app sends a POST request with JSON.

Chat request:
```json
{
  "message": "Explain the difference between support and resistance",
  "client": "jero-android",
  "mode": "educational"
}
```

Chart-review request (sent only after the user confirms):
```json
{
  "client": "jero-android",
  "mode": "educational_chart_review",
  "prompt": "Explain visible chart structure and indicators for learning. Describe uncertainty and missing context. Do not make trade recommendations.",
  "mime_type": "image/jpeg",
  "image_base64": "BASE64_ENCODED_JPEG"
}
```

Both requests expect a JSON response containing a non-empty `reply` string. The backend must keep provider credentials in server-side secrets, validate request size, rate-limit callers, and avoid retaining screenshots unless the user has been told and has consented.

### Market-data endpoint

Configure an HTTPS URL in the Market Data section. The app sends GET with a `symbols` query parameter containing the requested instruments. Expected response:
```json
{
  "provider": "Your documented data provider",
  "timestamp": "2026-12-10T14:30:00Z",
  "quotes": [
    { "symbol": "EUR/USD", "price": 1.08 }
  ]
}
```

The provider field and timestamp are mandatory. Quotes older than two minutes or materially ahead of the device clock are flagged as stale. This timestamp threshold is a client-side warning, not a guarantee that the provider itself is accurate.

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
- Screen sharing: Android MediaProjection consent, visible foreground service, persistent stop notification and bounded session.
- Local small datasets: app-private SharedPreferences.
- Online AI and quotes: HTTPS backend adapters. No provider secret is embedded in the app.
- CSV import: Android document picker; processing is local and does not upload the file.

## Privacy and resource rules

- Screen capture is user-initiated, system-approved, visible, stoppable, time-limited and local-only by default.
- Never capture other apps invisibly or start screen sharing at boot.
- A screenshot is transmitted only after the user explicitly confirms the one-time chart review.
- Do not request broad storage access; use Android's document picker for future imports.
- Keep notes and journal entries in app-private storage and provide clear/delete controls.
- Make cloud processing opt-in and disclose what leaves the device.
- Do not keep the microphone active invisibly.
- Respect Android background execution, battery, memory and thermal limits.
- Do not implement broker order placement or real-money execution.
