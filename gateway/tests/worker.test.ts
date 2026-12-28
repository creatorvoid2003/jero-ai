import test from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.ts";

const env = {
  SUPABASE_URL: "https://example.supabase.co",
  SUPABASE_ANON_KEY: "public-test-key",
  SUPABASE_SERVICE_ROLE_KEY: "server-test-key",
  AI_PROVIDER_BASE_URL: "https://provider.example/v1",
  AI_PROVIDER_API_KEY: "provider-test-key",
  AI_CHAT_MODEL: "configured-chat",
  AI_EMBEDDING_MODEL: "configured-embedding",
  DAILY_REQUEST_LIMIT: "50",
  ALLOWED_ORIGIN: "https://app.example"
};

function chatRequest(headers: Record<string, string> = {}) {
  return new Request("https://gateway.example/v1/chat/completions", {
    method: "POST",
    headers: {
      "content-type": "application/json",
      authorization: "Bearer valid-user-token",
      origin: "https://app.example",
      ...headers
    },
    body: JSON.stringify({
      messages: [{ role: "user", content: "Hello" }]
    })
  });
}

function installFetch(t: any, handler: (url: string, init?: RequestInit) => Promise<Response>) {
  t.mock.method(globalThis, "fetch", (input: RequestInfo | URL, init?: RequestInit) => {
    return handler(String(input), init);
  });
}

function authOk() {
  return new Response(JSON.stringify({ id: "user-123" }), {
    status: 200,
    headers: { "content-type": "application/json" }
  });
}

function quotaOk(allowed = true) {
  return new Response(JSON.stringify(allowed), {
    status: 200,
    headers: { "content-type": "application/json" }
  });
}

test("rejects a missing bearer token without contacting Supabase", async (t) => {
  installFetch(t, async () => {
    assert.fail("fetch must not be called for a missing token");
  });
  const response = await worker.fetch(chatRequest({ authorization: "" }), env);
  assert.equal(response.status, 401);
});

test("returns 401 when Supabase rejects the user token", async (t) => {
  installFetch(t, async (url) => {
    assert.equal(url, "https://example.supabase.co/auth/v1/user");
    return new Response("unauthorized", { status: 401 });
  });
  const response = await worker.fetch(chatRequest(), env);
  assert.equal(response.status, 401);
});

test("returns 503 when the Supabase authentication service fails", async (t) => {
  installFetch(t, async () => {
    throw new Error("network detail must not escape");
  });
  const response = await worker.fetch(chatRequest(), env);
  assert.equal(response.status, 503);
  assert.doesNotMatch(await response.text(), /network detail/);
});

test("rejects a disallowed origin before authentication", async (t) => {
  installFetch(t, async () => {
    assert.fail("fetch must not be called for a disallowed origin");
  });
  const response = await worker.fetch(chatRequest({ origin: "https://attacker.example" }), env);
  assert.equal(response.status, 403);
  assert.equal(response.headers.get("access-control-allow-origin"), null);
});

test("answers allowed CORS preflight requests", async (t) => {
  installFetch(t, async () => {
    assert.fail("preflight must not contact upstream services");
  });
  const response = await worker.fetch(new Request("https://gateway.example/v1/chat/completions", {
    method: "OPTIONS",
    headers: { origin: "https://app.example" }
  }), env);
  assert.equal(response.status, 204);
  assert.equal(response.headers.get("access-control-allow-origin"), "https://app.example");
});

test("rejects disallowed CORS preflight requests", async (t) => {
  installFetch(t, async () => {
    assert.fail("disallowed preflight must not contact upstream services");
  });
  const response = await worker.fetch(new Request("https://gateway.example/v1/chat/completions", {
    method: "OPTIONS",
    headers: { origin: "https://attacker.example" }
  }), env);
  assert.equal(response.status, 403);
});

test("returns 429 when the daily quota is exhausted and does not call the provider", async (t) => {
  installFetch(t, async (url) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) return quotaOk(false);
    assert.fail("provider must not be called after quota exhaustion");
  });
  const response = await worker.fetch(chatRequest(), env);
  assert.equal(response.status, 429);
});

test("returns 503 when the quota service is unavailable", async (t) => {
  installFetch(t, async (url) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) return new Response("private quota error", { status: 500 });
    assert.fail("provider must not be called when quota service fails");
  });
  const response = await worker.fetch(chatRequest(), env);
  assert.equal(response.status, 503);
  assert.doesNotMatch(await response.text(), /private quota error/);
});

test("maps provider failures to 502 without leaking the provider body", async (t) => {
  installFetch(t, async (url) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) return quotaOk(true);
    if (url === "https://provider.example/v1/chat/completions") {
      return new Response("secret upstream diagnostic", { status: 500 });
    }
    assert.fail("unexpected URL: " + url);
  });
  const response = await worker.fetch(chatRequest(), env);
  assert.equal(response.status, 502);
  assert.doesNotMatch(await response.text(), /secret upstream diagnostic/);
});

test("rejects non-JSON provider responses safely", async (t) => {
  installFetch(t, async (url) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) return quotaOk(true);
    return new Response("not-json", {
      status: 200,
      headers: { "content-type": "text/plain" }
    });
  });
  const response = await worker.fetch(chatRequest(), env);
  assert.equal(response.status, 502);
});

test("rejects malformed JSON from the provider safely", async (t) => {
  installFetch(t, async (url) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) return quotaOk(true);
    return new Response("{broken", {
      status: 200,
      headers: { "content-type": "application/json" }
    });
  });
  const response = await worker.fetch(chatRequest(), env);
  assert.equal(response.status, 502);
});

test("returns a valid provider response and applies allowed CORS headers", async (t) => {
  installFetch(t, async (url) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) return quotaOk(true);
    return new Response(JSON.stringify({ choices: [{ message: { content: "Hello from JERO" } }] }), {
      status: 200,
      headers: { "content-type": "application/json" }
    });
  });
  const response = await worker.fetch(chatRequest(), env);
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("access-control-allow-origin"), "https://app.example");
  const data = await response.json() as { choices: Array<{ message: { content: string } }> };
  assert.equal(data.choices[0].message.content, "Hello from JERO");
});
