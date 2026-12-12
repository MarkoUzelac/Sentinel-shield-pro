const JWKS_URL = "https://firebaseappcheck.googleapis.com/v1/jwks";
const JWKS_CACHE_KEY = "https://sentinel-shield.internal/firebase-app-check-jwks";
const ALLOWED_RADIOS = new Set(["GSM", "UMTS", "LTE", "NR", "CDMA"]);

function json(data, status) {
  return new Response(JSON.stringify(data), {
    status: status || 200,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff"
    }
  });
}

function decodeBase64Url(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, "=");
  const binary = atob(padded);
  return Uint8Array.from(binary, function (character) {
    return character.charCodeAt(0);
  });
}

function decodeJsonPart(value) {
  return JSON.parse(new TextDecoder().decode(decodeBase64Url(value)));
}

async function getJwks() {
  const cache = caches.default;
  const cacheKey = new Request(JWKS_CACHE_KEY);
  const cached = await cache.match(cacheKey);
  if (cached) return cached.json();

  const response = await fetch(JWKS_URL, {
    headers: { "Accept": "application/json" }
  });
  if (!response.ok) throw new Error("FIREBASE_JWKS_UNAVAILABLE");

  const body = await response.json();
  await cache.put(cacheKey, new Response(JSON.stringify(body), {
    headers: {
      "Content-Type": "application/json",
      "Cache-Control": "public, max-age=21600"
    }
  }));
  return body;
}

async function verifyAppCheckToken(token, env) {
  if (!token || token.length > 8192 || !env.FIREBASE_PROJECT_NUMBER || !env.FIREBASE_APP_ID) {
    return false;
  }

  const parts = token.split(".");
  if (parts.length !== 3) return false;

  let header;
  let claims;
  try {
    header = decodeJsonPart(parts[0]);
    claims = decodeJsonPart(parts[1]);
  } catch {
    return false;
  }

  if (header.alg !== "RS256" || header.typ !== "JWT" || typeof header.kid !== "string") {
    return false;
  }

  const projectNumber = String(env.FIREBASE_PROJECT_NUMBER);
  const expectedIssuer = "https://firebaseappcheck.googleapis.com/" + projectNumber;
  const audience = Array.isArray(claims.aud) ? claims.aud : [claims.aud];
  const now = Math.floor(Date.now() / 1000);

  if (claims.iss !== expectedIssuer) return false;
  if (!audience.includes("projects/" + projectNumber) && !audience.includes(projectNumber)) return false;
  if (claims.sub !== env.FIREBASE_APP_ID) return false;
  if (typeof claims.exp !== "number" || claims.exp <= now) return false;
  if (typeof claims.iat !== "number" || claims.iat > now + 60 || claims.iat <= 0) return false;

  const jwks = await getJwks();
  const jwk = Array.isArray(jwks.keys)
    ? jwks.keys.find(function (candidate) {
        return candidate.kid === header.kid && candidate.kty === "RSA" && candidate.use !== "enc";
      })
    : null;
  if (!jwk) return false;

  const publicKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );

  return crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    publicKey,
    decodeBase64Url(parts[2]),
    new TextEncoder().encode(parts[0] + "." + parts[1])
  );
}

function parseInteger(value, minimum, maximum) {
  const parsed = typeof value === "number" ? value : Number(value);
  if (!Number.isSafeInteger(parsed) || parsed < minimum || parsed > maximum) return null;
  return parsed;
}

function corsHeaders() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, X-Firebase-AppCheck",
    "Access-Control-Max-Age": "86400"
  };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders() });
    }

    if (url.pathname !== "/v1/cell/lookup") {
      return json({ error: "NOT_FOUND" }, 404);
    }
    if (request.method !== "POST") {
      return json({ error: "METHOD_NOT_ALLOWED" }, 405);
    }

    const contentLength = Number(request.headers.get("content-length") || "0");
    if (contentLength > 2048) return json({ error: "PAYLOAD_TOO_LARGE" }, 413);

    const appCheckToken = request.headers.get("X-Firebase-AppCheck");
    if (!appCheckToken) return json({ error: "APP_CHECK_REQUIRED" }, 401);

    try {
      const validApp = await verifyAppCheckToken(appCheckToken, env);
      if (!validApp) return json({ error: "APP_CHECK_REJECTED" }, 401);
    } catch (error) {
      console.error(JSON.stringify({
        event: "app_check_verification_failed",
        reason: error instanceof Error ? error.message : "UNKNOWN"
      }));
      return json({ error: "APP_CHECK_VERIFICATION_UNAVAILABLE" }, 503);
    }

    if (!env.OPENCELLID_API_KEY) {
      return json({ error: "OPENCELLID_NOT_CONFIGURED" }, 503);
    }

    if (!request.headers.get("content-type")?.toLowerCase().includes("application/json")) {
      return json({ error: "CONTENT_TYPE_MUST_BE_JSON" }, 415);
    }

    let body;
    try {
      body = await request.json();
    } catch {
      return json({ error: "INVALID_JSON" }, 400);
    }
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return json({ error: "INVALID_JSON_OBJECT" }, 400);
    }

    const mcc = parseInteger(body.mcc, 100, 999);
    const mnc = parseInteger(body.mnc, 0, 999);
    const lac = parseInteger(body.lac, 0, 16777215);
    const cellid = parseInteger(body.cellid, 0, Number.MAX_SAFE_INTEGER);
    const radio = String(body.radio || "").toUpperCase();

    if (mcc === null || mnc === null || lac === null || cellid === null) {
      return json({ error: "INVALID_CELL_PARAMETERS" }, 400);
    }
    if (radio && !ALLOWED_RADIOS.has(radio)) {
      return json({ error: "INVALID_RADIO_TYPE" }, 400);
    }

    const upstreamUrl = new URL("https://opencellid.org/cell/get");
    upstreamUrl.searchParams.set("key", env.OPENCELLID_API_KEY);
    upstreamUrl.searchParams.set("mcc", String(mcc));
    upstreamUrl.searchParams.set("mnc", String(mnc));
    upstreamUrl.searchParams.set("lac", String(lac));
    upstreamUrl.searchParams.set("cellid", String(cellid));
    upstreamUrl.searchParams.set("format", "json");
    if (radio) upstreamUrl.searchParams.set("radio", radio);

    const controller = new AbortController();
    const timeoutId = setTimeout(function () { controller.abort(); }, 8000);

    try {
      const upstream = await fetch(upstreamUrl.toString(), {
        method: "GET",
        headers: { "User-Agent": "SentinelShield-PRO/1.0" },
        signal: controller.signal
      });

      if (upstream.status === 429) return json({ error: "OPENCELLID_RATE_LIMITED" }, 429);
      if (!upstream.ok) {
        console.error(JSON.stringify({
          event: "opencellid_upstream_failure",
          status: upstream.status
        }));
        return json({ error: "OPENCELLID_UPSTREAM_ERROR" }, 502);
      }

      const result = await upstream.json();
      if (result && result.error) {
        return json({ error: "CELL_NOT_IN_OPENCELLID" }, 200);
      }

      const lat = Number(result && result.lat);
      const lon = Number(result && result.lon);
      if (!Number.isFinite(lat) || !Number.isFinite(lon) || lat < -90 || lat > 90 || lon < -180 || lon > 180) {
        return json({ error: "CELL_NOT_IN_OPENCELLID" }, 200);
      }

      const range = Number(result.range);
      const samples = Number(result.samples);
      return json({
        lat: lat,
        lon: lon,
        range: Number.isFinite(range) && range >= 0 ? range : 1500,
        samples: Number.isSafeInteger(samples) && samples >= 0 ? samples : null
      }, 200);
    } catch (error) {
      console.error(JSON.stringify({
        event: "opencellid_request_failed",
        reason: error instanceof Error ? error.name : "UNKNOWN"
      }));
      return json({ error: "OPENCELLID_NETWORK_ERROR" }, 502);
    } finally {
      clearTimeout(timeoutId);
    }
  }
};
