# JERO Neural Gateway (Cloudflare Worker)

This is the server-side, provider-neutral API bridge for JERO Android. It
exposes OpenAI-compatible chat and embedding routes while keeping upstream
provider credentials in Cloudflare Worker secrets.

## Required services

- A Cloudflare account to deploy the Worker.
- A Supabase project for JERO user authentication and the quota ledger.
- An upstream AI provider with an OpenAI-compatible API endpoint. The provider
  can be changed through server-side environment configuration; the Android
  app does not need provider-specific code.

## Deploy

1. Apply `supabase/migrations/202612150001_jero_ai_gateway_usage.sql` to the
   JERO Supabase project's SQL editor.
2. Install Wrangler and authenticate with Cloudflare.
3. From this directory, run `wrangler deploy`.
4. Set non-secret Worker variables:
   - `SUPABASE_URL`
   - `SUPABASE_ANON_KEY`
   - `AI_PROVIDER_BASE_URL` (base URL ending in `/v1`)
   - `AI_CHAT_MODEL`
   - `AI_EMBEDDING_MODEL`
   - `DAILY_REQUEST_LIMIT` (optional; default 50, maximum 500)
5. Set secrets using Wrangler secrets (never commit these):
   - `SUPABASE_SERVICE_ROLE_KEY`
   - `AI_PROVIDER_API_KEY`
6. Keep the Worker private to authenticated JERO users. The Worker validates
   every Supabase access token against Supabase Auth before it proxies a call.

## Routes

- `POST /v1/chat/completions`
- `POST /v1/embeddings`

Both routes require `Authorization: Bearer <Supabase access token>`.
The Worker ignores client-supplied model names and selects configured model
aliases server-side. It enforces payload limits and a per-user daily request
quota before forwarding requests upstream.

## Provider neutrality

The first adapter targets the widely used OpenAI-compatible HTTP contract.
To change providers, configure `AI_PROVIDER_BASE_URL`, `AI_PROVIDER_API_KEY`,
`AI_CHAT_MODEL`, and `AI_EMBEDDING_MODEL` as Worker variables/secrets.
Providers with a different wire protocol can be added as separate server-side
adapters without changing the Android contract.

## Important setup boundary

The source is ready to deploy, but no live gateway exists until a Cloudflare
Worker and Supabase project are configured. Do not put service-role keys or
provider keys in the Android app, GitHub, or this repository. Do not enable
model calls until the app's sign-in flow supplies a real Supabase access token.
