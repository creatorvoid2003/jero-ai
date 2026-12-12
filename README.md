# JERO AI — Android Learning & Paper-Trading Companion

JERO AI is an Android educational market-analysis companion with a user-enabled floating panel. It helps users study charts, learn market concepts, calculate hypothetical risk/reward, test simple strategies on local historical data, and keep a private learning journal.

**JERO AI is a learning and simulation app. It does not connect to broker accounts, place orders, modify orders, close positions, or automate trading apps.** Any real-world financial decision remains outside the app. Its examples are educational and do not promise results.

## Implemented modules

- **Trading Desk:** overview, starter watchlist placeholders, feature navigation and status.
- **Floating companion:** movable J bubble and compact panel. Requires Android's explicit display-over-other-apps permission.
- **Screen capture:** user starts a MediaProjection session through Android's consent screen. A persistent notification provides a stop action. Capture is limited to 10 minutes, saves the latest compressed image privately on-device, and does not upload it automatically.
- **Risk Lab:** hypothetical balance, risk percentage, entry, stop and target calculations for long/short examples. It explicitly warns that contract size, pip value, conversion, spreads and fees are not modelled.
- **Offline Learning Coach:** built-in explanations of market structure, support/resistance, indicators, risk/reward, journaling and backtesting. This is a small local lesson library, not a general-purpose offline language model.
- **Paper Trading Lab:** hypothetical long/short scenarios and local outcome records. No live account or order functionality.
- **Historical Backtest Lab:** imports a local CSV containing a `close` column and runs two long-only teaching examples: SMA crossover and RSI. It reports closed-trade statistics, assumed fees, net change and observed closed-trade drawdown.
- **Online AI Lab:** optional HTTPS chat endpoint, voice input started by the user, spoken replies, and optional screenshot review after a separate confirmation.
- **Market Data Lab:** optional HTTPS quote endpoint. Quotes are shown only when the response contains a provider name and parseable timestamp; stale data is flagged.
- **Chart Notes:** manual chart-observation journal stored locally.
- **Knowledge Base:** imports small text-based files, supports offline search, and can send a selected excerpt to the configured AI endpoint only after confirmation.
- **Device Dashboard:** displays basic battery, memory and storage information.
- **Backup & Restore:** exports and restores selected local journals, notes, knowledge documents and endpoint URLs through Android's document picker. Screenshots are excluded.

## External service contracts

No AI or market-data provider is bundled or configured by default. The app does not contain provider API keys. Keep provider credentials on a secured server you control.

### Online AI

Configure an HTTPS endpoint in the Online AI screen.

- Chat request: `POST` JSON `{ "message": "...", "client": "jero-android", "mode": "educational" }`.
- Chart review request: `POST` JSON with `prompt`, `mime_type`, `image_base64`, and `mode`.
- Expected response: JSON `{ "reply": "..." }`.

The app limits chart images to 2 MB before encoding and caps backend response reads at 64 KB. Chat and image review are user-initiated. A screenshot is not sent until the user confirms the upload dialog. Knowledge-base explanations also require confirmation and send only a bounded excerpt.

### Market data

Configure an HTTPS endpoint in the Market Data screen. JERO sends a GET request with a `symbols` query parameter. The expected JSON shape is:

```json
{
  "provider": "Your data provider",
  "timestamp": "2026-12-10T15:30:00Z",
  "quotes": [
    { "symbol": "EUR/USD", "price": 1.08 }
  ]
}
```

The provider and timestamp are required. A timestamp more than two minutes from the device clock is marked stale. The endpoint must return valid data; the app does not invent or interpolate quotes.

## Important simulation limitations

- The risk calculator's theoretical units assume a 1:1 price-value relationship; actual instrument contract specifications and currency conversion are not modelled.
- Backtests use close-price fills, full-notional compounding and long-only examples. They do not model spreads, slippage, taxes, intrabar fills, funding, or open positions at the end of the dataset. CSV parsing is intentionally basic and expects a simple header row with a `close` column.
- Historical results are not forecasts. Avoid overfitting and validate any educational experiment on separate data.
- Online AI output and third-party market data can be incorrect, delayed or unavailable. Check the named source and timestamp independently.

## Privacy and permissions

- Overlay access is requested through Android settings and can be revoked by the user.
- Screen capture starts only after the user grants MediaProjection consent. Android displays an ongoing notification with a stop action. Sessions time out after 10 minutes.
- Screenshots remain in app-private storage unless the user separately confirms sending one to their configured HTTPS AI backend.
- Voice recognition starts only when the user taps the voice-input control; JERO does not listen in the background.
- Imported documents and journals are stored locally. Backups are created only when the user chooses a destination in Android's document picker.
- Configured endpoint URLs are stored locally. Do not place secret API keys in endpoint URLs.

## Build configuration

- Kotlin + Jetpack Compose
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Gradle 8.9
- compileSdk / targetSdk 35
- minSdk 26
- Java 17

## Verification

GitHub Actions runs `testDebugUnitTest` and `assembleDebug`, then publishes the debug APK as a workflow artifact. Automated tests cover indicator calculations (including rising, falling, flat and invalid-data cases), hypothetical risk calculations (long/short orientation, invalid values and overflow), and historical backtest statistics and fee handling. The floating overlay, MediaProjection lifecycle, voice features, backend integrations and device-specific behavior still require physical-device testing.

## Development status

Implemented code is not the same as a connected service: AI and quote endpoints remain user-configured integrations. Do not describe online AI or live quotes as operational until a real endpoint is configured and verified. The app remains simulation-only and has no broker execution path.
