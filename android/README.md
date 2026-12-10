# JERO AI for Android

Native Android application for the JERO AI personal assistant.

## Feature scope

1. Floating assistant bubble
2. Offline AI chat
3. Persistent local memory
4. Voice interaction
5. Document intelligence
6. Personal knowledge base
7. Online AI connection
8. Device dashboard

## Current status

Version 0.1.0 is the initial Compose application shell. It displays the eight approved feature areas. The feature cards are roadmap indicators, not claims that those integrations are already operational.

## Build

The project uses Kotlin, Jetpack Compose, Android Gradle Plugin 8.7.3 and Java 17. Build a debug APK with:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Architecture plan

- UI: Jetpack Compose
- Local persistence: Room + DataStore (next implementation stage)
- Document import: Android Storage Access Framework
- Overlay: user-granted `SYSTEM_ALERT_WINDOW` permission
- Offline inference: evaluate a small quantized model and a supported Android inference runtime after checking the target device's physical RAM and available storage
- Voice: Android speech APIs, with offline availability depending on installed language services
- Online AI: optional provider adapter; credentials must not be embedded in the APK

## Privacy and resource rules

- Do not request broad storage access; use Android's document picker.
- Keep local memories on-device and provide review/delete controls.
- Make online processing opt-in and disclose what is sent.
- Do not keep the microphone active invisibly.
- Respect Android background execution, battery and thermal limits.
