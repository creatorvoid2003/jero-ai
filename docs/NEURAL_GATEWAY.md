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
