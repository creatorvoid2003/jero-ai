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

test("rejects malformed, missing-id, and oversized Supabase user responses", async (t) => {
  installFetch(t, async () => new Response("{broken", {
    status: 200,
    headers: { "content-type": "application/json" }
  }));
  const malformed = await worker.fetch(chatRequest(), env);
  assert.equal(malformed.status, 401);

  installFetch(t, async () => new Response(JSON.stringify({ email: "no-id@example.test" }), {
    status: 200,
    headers: { "content-type": "application/json" }
  }));
  const missingId = await worker.fetch(chatRequest(), env);
  assert.equal(missingId.status, 401);

  installFetch(t, async () => new Response("x".repeat(64 * 1024 + 1), {
    status: 200,
    headers: { "content-type": "application/json" }
  }));
  const oversized = await worker.fetch(chatRequest(), env);
  assert.equal(oversized.status, 401);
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


function embeddingRequest(input: unknown) {
  return new Request("https://gateway.example/v1/embeddings", {
    method: "POST",
    headers: {
      "content-type": "application/json",
      authorization: "Bearer valid-user-token",
      origin: "https://app.example"
    },
    body: JSON.stringify({ model: "client-selected-model", input })
  });
}

test("embedding route uses the configured model and returns provider embeddings", async (t) => {
  let providerPayload: any = null;
  installFetch(t, async (url, init) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) return quotaOk(true);
    assert.equal(url, "https://provider.example/v1/embeddings");
    providerPayload = JSON.parse(String(init?.body));
    return new Response(JSON.stringify({
      object: "list",
      data: [{ object: "embedding", index: 0, embedding: [0.1, 0.2, 0.3] }]
    }), { status: 200, headers: { "content-type": "application/json" } });
  });

  const response = await worker.fetch(embeddingRequest("JERO memory text"), env);
  assert.equal(response.status, 200);
  assert.equal(providerPayload.model, "configured-embedding");
  assert.equal(providerPayload.input, "JERO memory text");
  assert.equal(providerPayload.model === "client-selected-model", false);
  const data = await response.json() as { data: Array<{ embedding: number[] }> };
  assert.deepEqual(data.data[0].embedding, [0.1, 0.2, 0.3]);
});

test("embedding route rejects invalid input before quota or provider calls", async (t) => {
  installFetch(t, async (url) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    assert.fail("invalid embedding input must not consume quota or call provider: " + url);
  });
  const response = await worker.fetch(embeddingRequest("   "), env);
  assert.equal(response.status, 400);
});

test("embedding provider failures are safely mapped to 502", async (t) => {
  installFetch(t, async (url) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) return quotaOk(true);
    return new Response("private embedding provider error", { status: 503 });
  });
  const response = await worker.fetch(embeddingRequest("safe test input"), env);
  assert.equal(response.status, 502);
  assert.doesNotMatch(await response.text(), /private embedding provider error/);
});

test("rejects incomplete gateway configuration before contacting external services", async (t) => {
  installFetch(t, async () => {
    assert.fail("invalid server configuration must fail before external requests");
  });
  const response = await worker.fetch(
    chatRequest(),
    { ...env, AI_PROVIDER_API_KEY: "" }
  );
  assert.equal(response.status, 503);
  assert.match(await response.text(), /configuration is incomplete or invalid/);
});

test("unsupported methods and routes are rejected", async (t) => {
  installFetch(t, async () => {
    assert.fail("unsupported requests must not contact external services");
  });
  const methodResponse = await worker.fetch(new Request(
    "https://gateway.example/v1/chat/completions",
    { method: "GET" }
  ), env);
  assert.equal(methodResponse.status, 405);

  const routeResponse = await worker.fetch(new Request(
    "https://gateway.example/v1/not-a-route",
    {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: "{}"
    }
  ), env);
  assert.equal(routeResponse.status, 404);
});


test("invalid daily quota configuration safely falls back to the default", async (t) => {
  let quotaBody: any = null;
  installFetch(t, async (url, init) => {
    if (url.endsWith("/auth/v1/user")) return authOk();
    if (url.endsWith("/rpc/jero_consume_ai_quota")) {
      quotaBody = JSON.parse(String(init?.body));
      return quotaOk(false);
    }
    assert.fail("provider must not be called when quota is exhausted");
  });
  const response = await worker.fetch(
    chatRequest(),
    { ...env, DAILY_REQUEST_LIMIT: "not-a-number" }
  );
  assert.equal(response.status, 429);
  assert.equal(quotaBody.p_daily_limit, 50);
});
