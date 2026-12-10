# JERO AI — Android Assistant

JERO AI is a native Android personal assistant built with Kotlin and Jetpack Compose.

## Android application

All application source code and build configuration live in `android/`.

- **Floating assistant:** user-enabled overlay bubble and compact panel.
- **Local memory:** private on-device notes with save, view and delete controls.
- **Offline AI chat:** planned; no on-device language model is integrated yet.
- **Voice interaction, document intelligence, knowledge base, online AI and device dashboard:** planned.

## Build

The project uses Gradle, Android Gradle Plugin, Kotlin and Java 17. Open the `android/` directory in Android Studio, or use the GitHub Actions workflow at `.github/workflows/android.yml` to build a debug APK.

## Current status

The Android foundation and initial floating overlay implementation are in progress. The APK build must pass and the app must be tested on a physical device before the overlay is considered verified.

The floating panel is currently a UI shell; it does not yet run an AI model or connect to local memory. The saved notes feature is local storage, not AI-powered persistent memory.

## Device constraints

The first target device has limited physical RAM, so offline model selection will prioritize small quantized models and CPU-friendly inference. Virtual RAM is not treated as a substitute for physical RAM.

## Privacy and security

- Local notes are stored in app-private storage.
- Overlay permission is requested from the user and is optional.
- Online AI integration will be opt-in.
- Provider secrets must never be embedded in the APK.

## Roadmap

1. Complete and verify the Android foundation.
2. Finish and test the floating assistant overlay.
3. Add a lightweight offline inference engine after device-capability checks.
4. Connect local memory and a searchable knowledge base.
5. Add on-demand voice and document features.
6. Add optional online AI providers securely.
7. Add a device and resource dashboard.
8. Test, document and release the APK.
