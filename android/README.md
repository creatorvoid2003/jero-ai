# JERO AI for Android

Native Android application for the JERO AI personal assistant.

## Approved feature scope

1. Floating assistant bubble
2. Offline AI chat
3. Persistent local memory
4. Voice interaction
5. Document intelligence
6. Personal knowledge base
7. Online AI connection
8. Device dashboard

## Current implementation

Version 0.3.0 is an early Android foundation built with Kotlin and Jetpack Compose.

- The home screen shows the eight approved feature areas.
- Local memory lets the user save and delete notes in private app storage. Notes do not require internet access.
- The floating assistant can request Android's display-over-other-apps permission, launch a foreground service, show a movable bubble, expand to a small panel, and stop from its close control.
- The floating panel is a shell only. It does not yet run AI chat or connect to the local memory screen.
- Offline model inference, voice, document import, online providers and device monitoring are not implemented yet.

## Build

The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Jetpack Compose and Java 17. Build a debug APK with:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds the debug APK and publishes it as the `jero-ai-debug-apk` workflow artifact. The workflow retries the build to handle temporary Maven dependency rate limits.

## Architecture and next steps

- UI: Jetpack Compose
- Local persistence: currently SharedPreferences for a small first-stage note store; migrate to Room when structured searchable memory is added
- Document import: Android Storage Access Framework
- Overlay: user-granted `SYSTEM_ALERT_WINDOW` permission and a user-visible foreground service
- Offline inference: evaluate a small quantized model and supported Android runtime only after checking physical RAM, free storage, heat and response speed on the target phone
- Voice: Android speech APIs, with offline availability depending on installed language services
- Online AI: optional provider adapter; credentials must not be embedded in the APK

## Privacy and resource rules

- Do not request broad storage access; use Android's document picker.
- Keep local memories on-device and provide review/delete controls.
- Make online processing opt-in and disclose what is sent.
- Do not keep the microphone active invisibly.
- Respect Android background execution, battery and thermal limits.
- The user can stop the floating assistant from its expanded panel or Android's app controls.
