import test from "node:test";
import assert from "node:assert/strict";
import { readLimitedResponse, validateChat, validateEmbedding, validateEnvironment } from "../src/index.ts";

const env = {
  SUPABASE_URL: "https://example.supabase.co",
  SUPABASE_ANON_KEY: "public-test-key",
  SUPABASE_SERVICE_ROLE_KEY: "server-test-key",
  AI_PROVIDER_BASE_URL: "https://provider.example/v1",
  AI_PROVIDER_API_KEY: "provider-test-key",
  AI_CHAT_MODEL: "configured-chat",
  AI_EMBEDDING_MODEL: "configured-embedding"
};

test("gateway environment accepts complete HTTPS configuration", () => {
  assert.equal(validateEnvironment(env), true);
});

test("gateway environment rejects missing secrets and invalid provider endpoints", () => {
  assert.equal(validateEnvironment({ ...env, AI_PROVIDER_API_KEY: "" }), false);
  assert.equal(validateEnvironment({ ...env, AI_PROVIDER_BASE_URL: "http://provider.example/v1" }), false);
  assert.equal(validateEnvironment({ ...env, AI_PROVIDER_BASE_URL: "https://provider.example/openai" }), false);
  assert.equal(validateEnvironment({ ...env, SUPABASE_URL: "not-a-url" }), false);
});

test("gateway environment rejects decorated Supabase URLs and unsafe CORS origins", () => {
  assert.equal(validateEnvironment({ ...env, SUPABASE_URL: "https://example.supabase.co/path" }), false);
  assert.equal(validateEnvironment({ ...env, SUPABASE_URL: "https://example.supabase.co?next=/admin" }), false);
  assert.equal(validateEnvironment({ ...env, SUPABASE_URL: "https://user:pass@example.supabase.co" }), false);
  assert.equal(validateEnvironment({ ...env, ALLOWED_ORIGIN: "http://app.example" }), false);
  assert.equal(validateEnvironment({ ...env, ALLOWED_ORIGIN: "https://app.example/path" }), false);
  assert.equal(validateEnvironment({ ...env, ALLOWED_ORIGIN: "https://user:pass@app.example" }), false);
  assert.equal(validateEnvironment({ ...env, ALLOWED_ORIGIN: "https://app.example" }), true);
});

test("chat validation uses the configured model and clamps token requests", () => {
  const result = validateChat({
    model: "untrusted-client-model",
    messages: [{ role: "user", content: "Hello JERO" }],
    max_tokens: 99999
  }, env);
  assert.ok(result);
  assert.equal(result.model, "configured-chat");
  assert.equal(result.max_tokens, 2048);
});

test("chat validation rejects unsupported roles and oversized message lists", () => {
  assert.equal(validateChat({ messages: [{ role: "tool", content: "x" }] }, env), null);
  assert.equal(validateChat({
    messages: Array.from({ length: 41 }, () => ({ role: "user", content: "x" }))
  }, env), null);
});

test("chat validation rejects invalid token limits", () => {
  assert.equal(validateChat({
    messages: [{ role: "user", content: "x" }],
    max_tokens: -1
  }, env), null);
  assert.equal(validateChat({
    messages: [{ role: "user", content: "x" }],
    max_tokens: 1.5
  }, env), null);
});

test("embedding validation rejects blank and oversized input", () => {
  assert.equal(validateEmbedding({ input: "  " }, env), null);
  assert.equal(validateEmbedding({ input: "x".repeat(20_001) }, env), null);
  assert.deepEqual(validateEmbedding({ input: "remember this" }, env), {
    model: "configured-embedding",
    input: "remember this"
  });
});

test("upstream response reader accepts responses within the byte limit", async () => {
  const response = new Response(JSON.stringify({ ok: true }));
  assert.equal(await readLimitedResponse(response), '{"ok":true}');
});

test("upstream response reader rejects oversized streamed responses", async () => {
  const large = new Uint8Array(4 * 1024 * 1024 + 1);
  const response = new Response(large);
  assert.equal(await readLimitedResponse(response), null);
});
