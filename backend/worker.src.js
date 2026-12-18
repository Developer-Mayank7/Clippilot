/* ClipPilot AI proxy (Secure mode): a Cloudflare Worker that keeps your Gemini key off the phone.
   GENERATED: edit backend/worker.src.js or prompts.js, then run  node backend/build.js
   Variables (Cloudflare dashboard > your Worker > Settings > Variables and Secrets):
     GEMINI_API_KEY  (secret)  your Google AI Studio key
     APP_TOKEN       (secret)  a long random string; the app sends it in X-App-Token
     ALLOWED_ORIGIN  (text)    where your app is hosted, e.g. https://clippilot-yourname.netlify.app
     GEMINI_MODEL    (text, optional)  defaults to the model named in DEFAULT_MODEL
*/
const MAX_BODY = 130000;

export default {
  async fetch(req, env) {
    const P = globalThis.CPP;
    const origin = req.headers.get('Origin') || '';
    const allowed = String(env.ALLOWED_ORIGIN || '').split(',').map(s => s.trim()).filter(Boolean);
    const cors = {
      'Access-Control-Allow-Origin': allowed.includes(origin) ? origin : 'null',
      'Access-Control-Allow-Methods': 'POST, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type, X-App-Token',
      'Access-Control-Max-Age': '86400',
      'Vary': 'Origin'
    };
    const send = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: { ...cors, 'Content-Type': 'application/json' } });

    if (req.method === 'OPTIONS') return new Response(null, { status: 204, headers: cors });
    if (req.method !== 'POST') return send({ error: 'Use POST.' }, 405);
    if (!allowed.length) return send({ error: 'Server setup: ALLOWED_ORIGIN is not set.' }, 500);
    if (!allowed.includes(origin)) return send({ error: 'This origin is not allowed.' }, 403);
    if (!env.APP_TOKEN || !safeEqual(req.headers.get('X-App-Token') || '', env.APP_TOKEN)) return send({ error: 'Wrong app token.' }, 401);

    const raw = await req.text();
    if (raw.length > MAX_BODY) return send({ error: 'Request too large.' }, 413);
    let body; try { body = JSON.parse(raw); } catch (e) { return send({ error: 'Bad JSON.' }, 400); }
    const model = env.GEMINI_MODEL || P.DEFAULT_MODEL;

    if (body && body.ping) return send({ ok: true, geminiKeyConfigured: !!env.GEMINI_API_KEY, model });
    if (!env.GEMINI_API_KEY) return send({ error: 'Server setup: GEMINI_API_KEY is not set.' }, 500);

    const mode = body && body.mode ? body.mode : 'coach';
    if (!P.SYSTEM[mode]) return send({ error: 'Unknown mode.' }, 400);
    const msgs = P.cleanMessages(body.messages);
    if (!msgs) return send({ error: 'Messages are invalid.' }, 400);
    if (!body.context || typeof body.context !== 'object') return send({ error: 'Context is missing.' }, 400);
    const ctxText = JSON.stringify(body.context);
    if (ctxText.length > P.LIMITS[mode]) return send({ error: 'Context is too large.' }, 413);

    let up;
    try {
      up = await fetch(P.endpoint(model), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'x-goog-api-key': env.GEMINI_API_KEY },
        body: JSON.stringify(P.geminiBody(mode, msgs, ctxText))
      });
    } catch (e) { return send({ error: 'Could not reach Gemini.' }, 502); }

    const data = await up.json().catch(() => ({}));
    if (!up.ok) { const e = P.explainHttp(up.status, data, model); return send({ error: e.error, detail: e.detail }, e.status); }
    const r = P.parseGemini(data);
    return r.error ? send({ error: r.error }, 502) : send({ reply: r.text });
  }
};

function safeEqual(a, b) {
  if (a.length !== b.length) return false;
  let r = 0; for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return r === 0;
}
