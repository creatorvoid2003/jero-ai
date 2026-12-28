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

## GitHub Actions deployment (manual)

A guarded manual deployment workflow is available at
`.github/workflows/gateway-deploy.yml`. It runs the type-check and Worker
build before configuring Worker secrets and deploying. It does not run on
ordinary pushes.

To use it, a repository administrator must add these Actions secrets under
**Settings → Secrets and variables → Actions**:

- `CLOUDFLARE_API_TOKEN` — token restricted to the target account and Worker
  deployment permissions.
- `CLOUDFLARE_ACCOUNT_ID` — target Cloudflare account identifier.
- `JERO_SUPABASE_URL` — the JERO Supabase project URL.
- `JERO_SUPABASE_ANON_KEY` — the project's public anon/publishable key.
- `JERO_SUPABASE_SERVICE_ROLE_KEY` — server-only service-role key.
- `JERO_AI_PROVIDER_BASE_URL` — HTTPS base URL ending in `/v1`.
- `JERO_AI_PROVIDER_API_KEY` — server-only upstream provider credential.

Then open **Actions → Deploy JERO Neural Gateway → Run workflow**. Never put
these values in source files, APKs, issues, or chat messages. The service-role
and provider keys are especially sensitive. Any provider account or billing
setup should be handled with an authorized adult; do not create a paid account
or enter payment details to complete this project.

The workflow stores the supplied values as Cloudflare Worker secrets and
deploys only after the source passes its checks. A successful workflow is
required before the Android app can use a live gateway.

## Automated checks

The gateway CI workflow runs the TypeScript check, the built-in Node.js test
suite, and a Wrangler dry-run build. Run the same checks locally from this
directory with:

```sh
npm install
npm run check
npm test
npm run build
```

The tests cover configured model selection, chat role and message-count
validation, token bounds, embedding input validation, upstream response-size
guards, Worker authentication, CORS allow/deny behavior, daily quota exhaustion,
quota-service failures, invalid quota configuration fallback, provider errors,
malformed provider responses, embedding route success/failure, unsupported
routes and methods, and successful mocked requests through the Worker handler. They use
Node.js 22's built-in test runner and require no separate test framework.
