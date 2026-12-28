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

## Neural Core foundation

The first central-intelligence foundation is implemented in `app/src/main/java/com/jeroai/assistant/core/`.

- `NeuralCoreModels.kt`: knowledge-node models, node types, provider contracts and the 10^21 initial logical capacity target.
- `NeuralCoreDatabase.kt`: app-private SQLite persistence for knowledge nodes, optional embedding blobs and feedback records.
- `NeuralCoreEngine.kt`: node creation, updates, retrieval, cosine similarity when embeddings exist, lexical fallback, feedback capture and model-provider interfaces.
- `NeuralCorePanel.kt`: on-device interface for adding and searching knowledge.
- `MainActivity.kt`: hosts the Neural Core panel alongside the existing Android foundation.

The 10^21 figure is a logical architecture target, not a claim that those records are physically stored. The Android phone stores only the knowledge actually added to it. Larger deployments will require external distributed storage and indexing.

## Important implementation boundary

The current build is a knowledge and retrieval foundation, not a trained general-purpose AI model. No embedding model or reasoning model is bundled yet. Until providers are connected, recall uses transparent lexical matching; cosine-similarity search activates only for records with compatible embeddings. The interfaces are designed to connect providers without putting API secrets in the APK.

Feedback is recorded for later evaluation; it does not automatically retrain model weights. The system must not describe itself as self-learning until a measured training or model-update pipeline exists.

## Build

The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Jetpack Compose and Java 17. Build a debug APK with:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds the debug APK and publishes it as the `jero-ai-debug-apk` workflow artifact.

## Architecture and next steps

- UI: Jetpack Compose
- Local persistence: SQLite, with a migration path for richer structured storage
- Retrieval: lexical fallback on-device; pluggable embeddings and vector index
- Reasoning: pluggable language-model interface; no model is active until configured
- Document import: Android Storage Access Framework
- Overlay: user-granted `SYSTEM_ALERT_WINDOW` permission and a user-visible foreground service
- Offline inference: evaluate a small quantized model only after checking physical RAM, free storage, heat and response speed on the target phone
- Voice: Android speech APIs, with offline availability depending on installed language services
- Online AI: optional provider adapter; credentials must not be embedded in the APK

## Privacy and resource rules

- Do not request broad storage access; use Android's document picker.
- Keep local memories on-device and provide review/delete controls.
- Make online processing opt-in and disclose what is sent.
- Do not keep the microphone active invisibly.
- Respect Android background execution, battery and thermal limits.
- The user can stop the floating assistant from its expanded panel or Android's app controls.

## Online gateway and account sessions

The online adapter is split into three layers:

- `SupabaseAuthClient.kt` signs in with Supabase Auth and stores the returned user session encrypted with an AES-GCM key held by Android Keystore.
- `NeuralGatewayProvider.kt` sends authenticated chat and embedding requests to the JERO gateway. Provider credentials remain on the server.
- `NeuralGatewayConfig.kt` validates the HTTPS gateway address and model aliases.

Session refresh is serialized so simultaneous requests do not race rotating refresh tokens. A refresh-token rejection (HTTP 400/401) clears the unusable local session; temporary network or service failures preserve the encrypted session for a later retry. Authentication response bodies are capped at 256 KiB.

All blocking network calls must run on `Dispatchers.IO`. The UI must not claim that online AI is live merely because account sign-in succeeded: the gateway must also be deployed, configured and reachable.
