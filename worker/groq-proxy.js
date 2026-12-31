/**
 * Proxy Groq pour KINTANA (Cloudflare Workers, offre gratuite).
 *
 * La clé Groq reste uniquement dans le secret `GROQ_API_KEY` du Worker :
 * aucun APK ne la contient. Chaque requête est authentifiée par le jeton
 * Firebase ID du compte KINTANA connecté (projet `kintana-c2d21`), vérifié
 * avec les clés publiques de Google, et doit remplir les mêmes conditions que
 * Firestore : e-mail vérifié et claim personnalisé `famille == true`. La
 * version minimale de l'application et le quota par compte sont aussi contrôlés.
 *
 * Routes autorisées (POST) :
 *   /chat/completions
 *   /audio/transcriptions
 *
 * Secrets / variables attendus :
 *   GROQ_API_KEY         (secret) : clé générée sur console.groq.com
 *   FIREBASE_PROJECT_ID  (var, défaut "kintana-c2d21")
 *   MIN_CLIENT_VERSION   (var, défaut "10415") : versionCode minimal accepté
 *   RATE_LIMIT_PER_MIN   (var, défaut "30") : requêtes/min et par UID
 *   RATE_LIMIT_KV        (binding KV facultatif) : quota partagé entre isolates
 */

const JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const GROQ_BASE = "https://api.groq.com/openai/v1";
const ALLOWED_PATHS = new Set(["/chat/completions", "/audio/transcriptions"]);
const DEFAULT_RATE_LIMIT = 30;
const RATE_WINDOW_MS = 60_000;
const MAX_BODY_BYTES = 18 * 1024 * 1024;
// Modèles chat autorisés via le proxy : identification audio (sans outil web)
// et recherche web intégrée Groq (Browser Search, modèles GPT-OSS uniquement).
const ALLOWED_CHAT_MODELS = new Set([
  "llama-3.3-70b-versatile",
  "openai/gpt-oss-120b",
  "openai/gpt-oss-20b",
]);
const WEB_SEARCH_MODELS = new Set(["openai/gpt-oss-120b", "openai/gpt-oss-20b"]);
const ALLOWED_WHISPER_MODEL = "whisper-large-v3-turbo";
const MAX_CHAT_COMPLETION_TOKENS = 4096;
const DEFAULT_MIN_VERSION = 10415;
const DEFAULT_PROJECT_ID = "kintana-c2d21";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, Content-Type, X-Kintana-Version",
  "Access-Control-Max-Age": "86400",
};

let cachedJwks = { keys: [], fetchedAt: 0 };

// Repli en mémoire par isolate quand aucun binding KV `RATE_LIMIT_KV` n'est configuré
// (limite approximative multi-isolates ; le KV n'est pas strictement atomique non plus).
const buckets = new Map();

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8", ...extraHeaders },
  });
}

// Limite distribuée si le binding KV `RATE_LIMIT_KV` est configuré dans wrangler.jsonc ;
// sinon repli sur la limite en mémoire par isolate (approximative).
async function checkRateLimit(env, uid, maxPerMin) {
  const kv = env.RATE_LIMIT_KV;
  if (!kv) return checkMemoryRateLimit(uid, maxPerMin);
  try {
    const windowId = Math.floor(Date.now() / RATE_WINDOW_MS);
    const key = `rate:${uid}:${windowId}`;
    const current = Number((await kv.get(key)) || 0);
    if (!Number.isFinite(current) || current >= maxPerMin) return false;
    await kv.put(key, String(current + 1), { expirationTtl: 120 });
    return true;
  } catch {
    return checkMemoryRateLimit(uid, maxPerMin);
  }
}

function base64UrlToBytes(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const pad = normalized.length % 4 ? "=".repeat(4 - (normalized.length % 4)) : "";
  const binary = atob(normalized + pad);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function decodeBase64UrlJson(segment) {
  const text = new TextDecoder().decode(base64UrlToBytes(segment));
  return JSON.parse(text);
}

async function getJwks(force = false) {
  const age = Date.now() - cachedJwks.fetchedAt;
  if (!force && age < 50 * 60_000 && cachedJwks.keys.length > 0) return cachedJwks.keys;
  const response = await fetch(JWKS_URL);
  if (!response.ok) throw new Error("Impossible de récupérer les clés publiques Firebase");
  const data = await response.json();
  cachedJwks = { keys: data.keys || [], fetchedAt: Date.now() };
  return cachedJwks.keys;
}

async function verifyFirebaseToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Jeton invalide");
  const header = decodeBase64UrlJson(parts[0]);
  if (header.alg !== "RS256" || !header.kid) throw new Error("Algorithme de jeton non autorisé");

  let keys = await getJwks();
  let jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) {
    keys = await getJwks(true);
    jwk = keys.find((k) => k.kid === header.kid);
  }
  if (!jwk) throw new Error("Clé de signature inconnue");

  const publicKey = await crypto.subtle.importKey(
    "jwk",
    { kty: jwk.kty, n: jwk.n, e: jwk.e, alg: "RS256", use: "sig" },
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const signedData = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    publicKey,
    base64UrlToBytes(parts[2]),
    signedData,
  );
  if (!valid) throw new Error("Signature du jeton invalide");

  const payload = decodeBase64UrlJson(parts[1]);
  const now = Math.floor(Date.now() / 1000);
  if (
    !payload.sub ||
    payload.iss !== `https://securetoken.google.com/${projectId}` ||
    payload.aud !== projectId ||
    !payload.exp ||
    payload.exp <= now
  ) {
    throw new Error("Jeton expiré ou incorrect");
  }
  // Mêmes conditions que les règles Firestore : e-mail vérifié et claim famille.
  if (payload.email_verified !== true) {
    throw new Error("Adresse e-mail non vérifiée");
  }
  if (payload.famille !== true) {
    throw new Error("Compte non autorisé (accès famille requis)");
  }
  return payload;
}

function checkMemoryRateLimit(uid, maxPerMin) {
  const now = Date.now();
  const entry = buckets.get(uid);
  if (!entry || now >= entry.reset) {
    buckets.set(uid, { count: 1, reset: now + RATE_WINDOW_MS });
    if (buckets.size > 500) {
      for (const [key, value] of buckets) if (now >= value.reset) buckets.delete(key);
    }
    return true;
  }
  if (entry.count >= maxPerMin) return false;
  entry.count += 1;
  return true;
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS });
    }
    if (request.method !== "POST") {
      return json({ error: "Méthode non autorisée" }, 405);
    }

    const url = new URL(request.url);
    if (!ALLOWED_PATHS.has(url.pathname)) {
      return json({ error: "Route inconnue" }, 404);
    }

    const minVersion = Number(env.MIN_CLIENT_VERSION || DEFAULT_MIN_VERSION);
    const clientVersionHeader = request.headers.get("X-Kintana-Version");
    const clientVersion = Number(clientVersionHeader);
    if (!clientVersionHeader || !Number.isFinite(clientVersion) || clientVersion < minVersion) {
      return json({ error: "Mets à jour KINTANA pour continuer à utiliser Groq." }, 426);
    }

    if (!env.GROQ_API_KEY) {
      return json({ error: "Proxy non configuré (GROQ_API_KEY manquant)" }, 503);
    }

    const authorization = request.headers.get("Authorization") || "";
    const token = authorization.startsWith("Bearer ") ? authorization.slice(7).trim() : "";
    if (!token) {
      return json({ error: "Connexion Compte KINTANA requise" }, 401);
    }

    let payload;
    try {
      const projectId = env.FIREBASE_PROJECT_ID || DEFAULT_PROJECT_ID;
      payload = await verifyFirebaseToken(token, projectId);
    } catch (error) {
      return json({ error: `Authentification refusée : ${error.message}` }, 401);
    }

    const rateLimit = Number(env.RATE_LIMIT_PER_MIN || DEFAULT_RATE_LIMIT);
    if (!(await checkRateLimit(env, payload.sub, rateLimit))) {
      return json({ error: "Trop de requêtes, réessaie dans une minute." }, 429);
    }

    const contentLength = Number(request.headers.get("Content-Length") || 0);
    if (contentLength > MAX_BODY_BYTES) {
      return json({ error: "Fichier trop volumineux" }, 413);
    }

    const headers = new Headers();
    headers.set("Authorization", `Bearer ${env.GROQ_API_KEY}`);
    const contentType = request.headers.get("Content-Type");
    if (contentType) headers.set("Content-Type", contentType);

    try {
      let bodyBuffer = await request.arrayBuffer();
      if (bodyBuffer.byteLength > MAX_BODY_BYTES) {
        return json({ error: "Fichier trop volumineux" }, 413);
      }

      // Validation stricte du corps : modèles et outils autorisés, plafond de tokens.
      if (url.pathname === "/chat/completions") {
        let parsed;
        try {
          parsed = JSON.parse(new TextDecoder().decode(bodyBuffer));
        } catch {
          return json({ error: "Requête JSON invalide" }, 400);
        }
        if (!ALLOWED_CHAT_MODELS.has(parsed.model)) {
          return json({ error: "Modèle Groq non autorisé via le proxy KINTANA" }, 403);
        }
        const tools = Array.isArray(parsed.tools) ? parsed.tools : [];
        const badTool = tools.some((tool) => tool?.type !== "browser_search");
        if (badTool) {
          return json({ error: "Outil Groq non autorisé via le proxy KINTANA" }, 403);
        }
        if (tools.length > 0 && !WEB_SEARCH_MODELS.has(parsed.model)) {
          return json({ error: "La recherche web Groq exige un modèle GPT-OSS" }, 403);
        }
        if (parsed.response_format && tools.length > 0) {
          return json({ error: "Le mode structuré est incompatible avec la recherche web Groq" }, 400);
        }
        const requestedTokens = Number(parsed.max_completion_tokens || 0);
        if (!Number.isFinite(requestedTokens) || requestedTokens > MAX_CHAT_COMPLETION_TOKENS) {
          parsed.max_completion_tokens = MAX_CHAT_COMPLETION_TOKENS;
          bodyBuffer = new TextEncoder().encode(JSON.stringify(parsed)).buffer;
        }
      } else if (url.pathname === "/audio/transcriptions") {
        const head = new TextDecoder("latin1").decode(
          new Uint8Array(bodyBuffer, 0, Math.min(4096, bodyBuffer.byteLength)),
        );
        const modelMatch = head.match(/name="model"\r\n\r\n([^\r\n]+)/);
        if (!modelMatch || modelMatch[1].trim() !== ALLOWED_WHISPER_MODEL) {
          return json({ error: "Modèle de transcription non autorisé via le proxy KINTANA" }, 403);
        }
      }
      const groqResponse = await fetch(`${GROQ_BASE}${url.pathname}`, {
        method: "POST",
        headers,
        body: bodyBuffer,
      });
      const body = await groqResponse.arrayBuffer();
      const responseHeaders = { ...CORS };
      const responseType = groqResponse.headers.get("Content-Type");
      if (responseType) responseHeaders["Content-Type"] = responseType;
      return new Response(body, { status: groqResponse.status, headers: responseHeaders });
    } catch (error) {
      return json({ error: `Groq inaccessible : ${error.message}` }, 502);
    }
  },
};
