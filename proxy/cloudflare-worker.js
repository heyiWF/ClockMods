/**
 * Optional QWeather signing proxy for ClockMods Web.
 *
 * Deploy this if you would rather not put the Ed25519 private key in a browser,
 * or if the QWeather host does not send CORS headers for your account. The
 * browser then calls `<worker-url>/weather/v1/current/39.92/116.41?localTime=true` with no credentials and
 * the worker signs the request server-side.
 *
 * Deploy (Cloudflare Workers):
 *   1. npx wrangler init clockmods-weather --no-git
 *   2. replace src/index.js with this file
 *   3. npx wrangler secret put QWEATHER_PRIVATE_KEY     (PKCS#8 Base64, one line)
 *      npx wrangler secret put QWEATHER_CREDENTIAL_ID
 *      npx wrangler secret put QWEATHER_DEVELOPER_ID
 *      npx wrangler secret put QWEATHER_PROJECT_ID
 *      set QWEATHER_API_HOST to your dedicated hostname (no scheme or path)
 *      (optional) set ALLOWED_ORIGIN to the clock origin
 *   4. npx wrangler deploy
 *   5. paste the worker URL into ClockMods → 设置 → 天气 → 代理地址
 *
 * The same handler runs unmodified on Vercel/Netlify edge functions and Deno
 * Deploy; only the export wrapper differs.
 */

/** Only sign the endpoints used by ClockMods, never arbitrary upstream paths. */
function allowedPath(path) {
  if (path === '/geo/v2/city/lookup') return true;
  const match = path.match(/^\/(?:weather\/v1\/(?:current|daily|hourly)|(?:airquality|weatheralert)\/v1\/current)\/(-?\d{1,2}(?:\.\d{1,2})?)\/(-?\d{1,3}(?:\.\d{1,2})?)$/);
  return match && Math.abs(Number(match[1])) <= 90 && Math.abs(Number(match[2])) <= 180;
}

export default {
  async fetch(request, env) {
    const origin = env.ALLOWED_ORIGIN || '*';
    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders(origin) });
    }
    if (request.method !== 'GET' && request.method !== 'HEAD') {
      return json({ code: '405' }, 405, origin);
    }

    const url = new URL(request.url);
    const path = url.pathname + url.search;
    if (request.method === 'HEAD' && url.pathname === '/') {
      return new Response(null, { status: 204, headers: corsHeaders(origin) });
    }
    if (!allowedPath(url.pathname)) {
      return json({ code: '404' }, 404, origin);
    }

    // A HEAD request with no path is the time-source probe: answer it directly so
    // the Date header comes from the edge rather than from QWeather.
    if (request.method === 'HEAD') {
      return new Response(null, { status: 204, headers: corsHeaders(origin) });
    }

    const host = (env.QWEATHER_API_HOST || '').trim();
    if (host.length > 253 || !/^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+qweatherapi\.com$/i.test(host)) {
      return json({ code: '500', error: 'Configure a dedicated QWEATHER_API_HOST' }, 500, origin);
    }
    if (!env.QWEATHER_CREDENTIAL_ID || !env.QWEATHER_DEVELOPER_ID ||
        !env.QWEATHER_PROJECT_ID || !env.QWEATHER_PRIVATE_KEY) {
      return json({ code: '500', error: 'Weather proxy signing is not configured' }, 500, origin);
    }

    // Resolve the signing time for each upstream request, including legacy city lookups.
    const get = async (route) => {
      let token;
      try {
        token = await createToken(
          env.QWEATHER_CREDENTIAL_ID,
          env.QWEATHER_DEVELOPER_ID,
          env.QWEATHER_PROJECT_ID,
          env.QWEATHER_PRIVATE_KEY,
          Math.floor(Date.now() / 1000)
        );
      } catch {
        return json({ code: '500', error: 'Weather proxy signing is not configured' }, 500, origin);
      }
      return fetch('https://' + host + route, {
        headers: { Authorization: 'Bearer ' + token },
        redirect: 'error',
      });
    };
    const upstream = await get(path);
    const body = await upstream.text();
    return new Response(body, {
      status: upstream.status,
      headers: {
        ...corsHeaders(origin),
        'content-type': upstream.headers.get('content-type') || 'application/json',
        // Let the browser reuse a response for a minute; the app schedules its own
        // refreshes well above that.
        'cache-control': upstream.ok ? 'public, max-age=60' : 'no-store',
      },
    });
  },
};

function corsHeaders(origin) {
  return {
    'access-control-allow-origin': origin,
    'access-control-allow-methods': 'GET, HEAD, OPTIONS',
    'access-control-allow-headers': 'content-type',
    'access-control-max-age': '86400',
    'access-control-expose-headers': 'date',
    date: new Date().toUTCString(),
  };
}

function json(payload, status, origin) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { ...corsHeaders(origin), 'content-type': 'application/json' },
  });
}

// ---- JWT signing (same claims as the in-browser signer) ----

async function createToken(credentialId, developerId, projectId, privateKeyBase64, nowSeconds) {
  const header = JSON.stringify({ alg: 'EdDSA', kid: credentialId });
  const issuedAt = nowSeconds - 30;
  const payload = JSON.stringify({ iss: developerId, sub: projectId, iat: issuedAt, exp: issuedAt + 900 });
  const encoder = new TextEncoder();
  const signingInput = `${base64Url(encoder.encode(header))}.${base64Url(encoder.encode(payload))}`;
  const key = await crypto.subtle.importKey(
    'pkcs8',
    decodeBase64(privateKeyBase64),
    { name: 'Ed25519' },
    false,
    ['sign']
  );
  const signature = await crypto.subtle.sign('Ed25519', key, encoder.encode(signingInput));
  return `${signingInput}.${base64Url(new Uint8Array(signature))}`;
}

function base64Url(bytes) {
  let binary = '';
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function decodeBase64(value) {
  const cleaned = value
    .replace(/-----[A-Z ]+-----/g, '')
    .replace(/\s+/g, '')
    .replace(/-/g, '+')
    .replace(/_/g, '/');
  const binary = atob(cleaned.padEnd(Math.ceil(cleaned.length / 4) * 4, '='));
  const bytes = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index++) bytes[index] = binary.charCodeAt(index);
  return bytes;
}
