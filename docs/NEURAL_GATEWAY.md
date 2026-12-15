# JERO Neural Gateway

JERO Android uses a provider-neutral HTTPS gateway. The Android app speaks one
stable JSON contract; the gateway chooses and authenticates the upstream AI
provider. This keeps JERO independent of any single model vendor.

## Security boundary

- Never put upstream API keys in Kotlin source, Gradle files, APK resources,
  SharedPreferences, GitHub Actions artifacts, or the Git repository.
- Store provider credentials only as server-side environment secrets.
- The Android client sends requests to the gateway URL over HTTPS.
- The gateway must enforce authentication, per-user rate limits, request-size
  limits, timeouts, and usage limits before forwarding requests.
- Do not expose an unauthenticated public proxy. Add user authentication before
  enabling this endpoint for real users.

## API contract

POST /v1/chat/completions

Request:
    {"model":"default","messages":[{"role":"system","content":"..."},{"role":"user","content":"..."}]}

Response:
    {"choices":[{"message":{"content":"Assistant response"}}]}

POST /v1/embeddings

Request:
    {"model":"default","input":"Text to embed"}

Response:
    {"data":[{"embedding":[0.12,-0.03,0.44]}]}

The gateway maps this stable contract to the selected upstream provider and
returns normalized responses. Use the same embedding model/version for stored
knowledge and queries. If the embedding model changes, re-embed stored nodes.

## Current implementation boundary

The Android adapter and request/response contract are implemented. A deployed
gateway URL, server-side provider configuration, user authentication, and
background-thread integration are still required before live model calls are
enabled. No API key is required in the APK.


## Android authentication integration

The Android source now includes `SupabaseAuthClient`. Configure it with the
JERO Supabase project URL and its public anon/publishable key, then sign in
with the user's email and password on a background dispatcher. Sessions are
encrypted with an AES-GCM key held by Android Keystore and refreshed when
needed.

Construct the gateway adapter with the session token supplier:

```kotlin
val auth = SupabaseAuthClient(
    context,
    SupabaseAuthConfig(projectUrl = JERO_SUPABASE_URL, anonKey = JERO_SUPABASE_PUBLIC_KEY)
)
val provider = NeuralGatewayProvider(
    NeuralGatewayConfig(baseUrl = JERO_GATEWAY_URL),
    accessTokenProvider = auth::getValidAccessToken
)
```

All network calls must run off the main thread. The Android sign-in UI and the
project-specific public configuration still need to be connected before live
requests can be made. A public anon/publishable key is not a service-role key;
never ship the latter in the APK.
