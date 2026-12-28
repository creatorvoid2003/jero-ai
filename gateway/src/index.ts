export interface Env {
  SUPABASE_URL: string;
  SUPABASE_ANON_KEY: string;
  SUPABASE_SERVICE_ROLE_KEY: string;
  AI_PROVIDER_BASE_URL: string;
  AI_PROVIDER_API_KEY: string;
  AI_CHAT_MODEL: string;
  AI_EMBEDDING_MODEL: string;
  DAILY_REQUEST_LIMIT?: string;
  ALLOWED_ORIGIN?: string;
}

const JSON_HEADERS = { "content-type": "application/json; charset=utf-8" };
const MAX_BODY_BYTES = 64 * 1024;
const MAX_AUTH_RESPONSE_BYTES = 64 * 1024;
const MAX_UPSTREAM_RESPONSE_BYTES = 4 * 1024 * 1024;
const MAX_MESSAGES = 40;
const MAX_TEXT_CHARS = 20_000;

function json(data: unknown, status = 200, extra: Record<string, string> = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...JSON_HEADERS, ...extra }
  });
}

function corsHeaders(request: Request, env: Env): Record<string, string> {
  const origin = request.headers.get("Origin");
  const allowed = env.ALLOWED_ORIGIN;
  if (origin && allowed && origin !== allowed) return {};
  return {
    "access-control-allow-origin": allowed || "*",
    "access-control-allow-methods": "POST, OPTIONS",
    "access-control-allow-headers": "authorization, content-type",
    "vary": "Origin"
  };
}

async function authenticate(request: Request, env: Env): Promise<string | null> {
  const header = request.headers.get("Authorization") || "";
  if (!header.startsWith("Bearer ")) return null;
  const token = header.slice(7).trim();
  if (!token) return null;

  const response = await fetch(`${env.SUPABASE_URL.replace(/\/$/, "")}/auth/v1/user`, {
    headers: {
      apikey: env.SUPABASE_ANON_KEY,
      Authorization: `Bearer ${token}`
    },
    signal: AbortSignal.timeout(10_000)
  });
  if (!response.ok) return null;

  const rawUser = await readLimitedResponse(response, MAX_AUTH_RESPONSE_BYTES);
  if (rawUser === null) return null;
  try {
    const user = JSON.parse(rawUser) as { id?: unknown };
    return typeof user.id === "string" && user.id.length > 0 && user.id.length <= 128
      ? user.id
      : null;
  } catch {
    return null;
  }
}

export function validateEnvironment(env: Env): boolean {
  const parseHttpsUrl = (value: unknown): URL | null => {
    if (typeof value !== "string" || !value.trim()) return null;
    try {
      const url = new URL(value);
      if (url.protocol !== "https:" || !url.hostname || url.username || url.password) return null;
      return url;
    } catch {
      return null;
    }
  };

  const supabaseUrl = parseHttpsUrl(env.SUPABASE_URL);
  const providerUrl = parseHttpsUrl(env.AI_PROVIDER_BASE_URL);
  if (!supabaseUrl || !providerUrl) return false;
  if (supabaseUrl.pathname !== "/" || supabaseUrl.search || supabaseUrl.hash) return false;
  if (!providerUrl.pathname.replace(/\/$/, "").endsWith("/v1") ||
      providerUrl.search || providerUrl.hash) return false;

  if (env.ALLOWED_ORIGIN !== undefined) {
    const allowedOrigin = parseHttpsUrl(env.ALLOWED_ORIGIN);
    if (!allowedOrigin || allowedOrigin.origin !== env.ALLOWED_ORIGIN ||
        allowedOrigin.pathname !== "/" || allowedOrigin.search || allowedOrigin.hash) return false;
  }

  return [env.SUPABASE_ANON_KEY, env.SUPABASE_SERVICE_ROLE_KEY,
    env.AI_PROVIDER_API_KEY, env.AI_CHAT_MODEL, env.AI_EMBEDDING_MODEL]
    .every(value => typeof value === "string" && value.trim().length > 0);
}

function dailyRequestLimit(value?: string): number {
  const parsed = Number(value ?? 50);
  if (!Number.isFinite(parsed) || !Number.isInteger(parsed)) return 50;
  return Math.max(1, Math.min(500, parsed));
}

async function consumeQuota(userId: string, env: Env): Promise<boolean> {
  const response = await fetch(
    `${env.SUPABASE_URL.replace(/\/$/, "")}/rest/v1/rpc/jero_consume_ai_quota`,
    {
      method: "POST",
      headers: {
        apikey: env.SUPABASE_SERVICE_ROLE_KEY,
        Authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
        "content-type": "application/json"
      },
      body: JSON.stringify({
        p_user_id: userId,
        p_daily_limit: dailyRequestLimit(env.DAILY_REQUEST_LIMIT)
      }),
      signal: AbortSignal.timeout(10_000)
    }
  );
  if (!response.ok) throw new Error("Quota service unavailable");
  return (await response.json()) === true;
}

async function readLimitedBody(request: Request): Promise<string | null> {
  if (!request.body) return null;
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > MAX_BODY_BYTES) {
        await reader.cancel();
        return null;
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder().decode(bytes);
}

export async function readLimitedResponse(
  response: Response,
  maxBytes = MAX_UPSTREAM_RESPONSE_BYTES
): Promise<string | null> {
  if (!response.body) return null;
  const declaredLength = Number(response.headers.get("content-length") || 0);
  if (declaredLength > maxBytes) {
    await response.body.cancel();
    return null;
  }

  const reader = response.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel();
        return null;
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }

  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
}

export function validateChat(body: any, env: Env): { model: string; messages: Array<{role:string;content:string}>; max_tokens: number } | null {
  if (!body || !Array.isArray(body.messages) || body.messages.length < 1 || body.messages.length > MAX_MESSAGES) return null;
  const messages = [];
  for (const message of body.messages) {
    if (!message || !["system", "user", "assistant"].includes(message.role) ||
        typeof message.content !== "string" || message.content.length > MAX_TEXT_CHARS) return null;
    messages.push({ role: message.role, content: message.content });
  }
  const requestedTokens = body.max_tokens === undefined ? 1024 : Number(body.max_tokens);
  if (!Number.isFinite(requestedTokens) || !Number.isInteger(requestedTokens) || requestedTokens < 1) return null;
  return {
    model: env.AI_CHAT_MODEL,
    messages,
    max_tokens: Math.max(64, Math.min(2048, requestedTokens))
  };
}

export function validateEmbedding(body: any, env: Env): { model: string; input: string } | null {
  if (!body || typeof body.input !== "string" || !body.input.trim() ||
      body.input.length > MAX_TEXT_CHARS) return null;
  return { model: env.AI_EMBEDDING_MODEL, input: body.input };
}

async function proxy(path: string, payload: unknown, env: Env): Promise<Response> {
  const base = env.AI_PROVIDER_BASE_URL.replace(/\/$/, "");
  const upstream = await fetch(`${base}/${path}`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${env.AI_PROVIDER_API_KEY}`,
      "content-type": "application/json",
      Accept: "application/json"
    },
    body: JSON.stringify(payload),
    signal: AbortSignal.timeout(45_000)
  });

  if (!upstream.ok) {
    await upstream.body?.cancel();
    return json({ error: "The configured AI provider could not complete the request." }, 502);
  }
  const contentType = upstream.headers.get("content-type") || "";
  if (!contentType.toLowerCase().includes("application/json")) {
    await upstream.body?.cancel();
    return json({ error: "The AI provider returned an unsupported response." }, 502);
  }

  try {
    const rawResponse = await readLimitedResponse(upstream);
    if (rawResponse === null) {
      return json({ error: "The AI provider response exceeded the allowed size." }, 502);
    }
    const data = JSON.parse(rawResponse);
    return json(data, 200);
  } catch {
    return json({ error: "The AI provider returned an invalid response." }, 502);
  }
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const cors = corsHeaders(request, env);
    if (request.method === "OPTIONS") {
      if (request.headers.get("Origin") && !cors["access-control-allow-origin"]) {
        return json({ error: "Origin not allowed." }, 403);
      }
      return new Response(null, { status: 204, headers: cors });
    }
    if (request.method !== "POST") return json({ error: "Method not allowed." }, 405, cors);

    const url = new URL(request.url);
    const isChat = url.pathname.endsWith("/v1/chat/completions");
    const isEmbedding = url.pathname.endsWith("/v1/embeddings");
    if (!isChat && !isEmbedding) return json({ error: "Not found." }, 404);

    if (!validateEnvironment(env)) {
      return json({ error: "JERO gateway configuration is incomplete or invalid." }, 503);
    }

    const origin = request.headers.get("Origin");
    if (origin && env.ALLOWED_ORIGIN && origin !== env.ALLOWED_ORIGIN) {
      return json({ error: "Origin not allowed." }, 403);
    }

    const length = Number(request.headers.get("content-length") || 0);
    if (length > MAX_BODY_BYTES) return json({ error: "Request too large." }, 413, cors);

    let userId: string | null;
    try {
      userId = await authenticate(request, env);
    } catch {
      return json({ error: "JERO authentication is temporarily unavailable." }, 503, cors);
    }
    if (!userId) return json({ error: "A valid JERO user session is required." }, 401, cors);

    let body: any;
    try {
      const rawBody = await readLimitedBody(request);
      if (rawBody === null) return json({ error: "Request too large or empty." }, 413, cors);
      body = JSON.parse(rawBody);
    } catch {
      return json({ error: "Invalid JSON request." }, 400, cors);
    }
    const payload = isChat ? validateChat(body, env) : validateEmbedding(body, env);
    if (!payload) return json({ error: "Request fields are invalid or exceed limits." }, 400, cors);

    try {
      const allowed = await consumeQuota(userId, env);
      if (!allowed) return json({ error: "Daily AI request limit reached." }, 429, cors);
      const response = await proxy(
        isChat ? "chat/completions" : "embeddings",
        payload,
        env
      );
      const headers = new Headers(response.headers);
      for (const [key, value] of Object.entries(cors)) headers.set(key, value);
      return new Response(response.body, { status: response.status, headers });
    } catch {
      return json({ error: "JERO gateway is temporarily unavailable." }, 503, cors);
    }
  }
};
