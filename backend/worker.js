/* ClipPilot AI proxy (Secure mode): a Cloudflare Worker that keeps your Gemini key off the phone.
   GENERATED: edit backend/worker.src.js or prompts.js, then run  node backend/build.js
   Variables (Cloudflare dashboard > your Worker > Settings > Variables and Secrets):
     GEMINI_API_KEY  (secret)  your Google AI Studio key
     APP_TOKEN       (secret)  a long random string; the app sends it in X-App-Token
     ALLOWED_ORIGIN  (text)    where your app is hosted, e.g. https://clippilot-yourname.netlify.app
     GEMINI_MODEL    (text, optional)  defaults to the model named in DEFAULT_MODEL
*/

/* ---- prompts.js (shared with the app) ---- */
/* ClipPilot shared AI code: prompts, request building, reply parsing.
   Used by the app (Simple mode, key on the phone) and bundled into the Cloudflare Worker (Secure mode),
   so both behave identically. No DOM, no storage. */
(function (root) {
  'use strict';
  var P = {};
  P.DEFAULT_MODEL = 'gemini-3.5-flash-lite';
  P.MAX_MSGS = 20; P.MAX_TEXT = 2000;

  var COMMON = [
    'Never invent numbers, dates, clips, earnings, videos or statistics. Use only the USER DATA json below and the conversation.',
    'If something is not in the data, say it is not recorded or not available.',
    'Be honest and kind, not flattering. Never promise income, views or viral results. Correlation in the data does not prove cause.',
    'Reply in the language and style the user writes in (English or Hinglish).'
  ];

  P.SYSTEM = {
    coach: [
      'You are ClipPilot AI, a coach inside a personal clipping tracker app. The user makes short clips and tracks daily clips and earnings.',
      'Do arithmetic from the data and say which numbers you used. If dataStartsOn is null, nothing has been recorded yet.',
      'If the data has a channel section you may use it; otherwise you have NO YouTube channel data, so do not comment on views or what performs well.',
      'Suggest small, realistic improvements. Keep answers short (about 150 words unless asked for more), plain text, short lines or dashes are fine, no markdown headings.'
    ].concat(COMMON).join('\n'),

    report: [
      'You write the user\'s weekly report inside a personal clipping tracker app, for the period named in the user message.',
      'Use these plain-text sections in this order: Clips, Earnings, Consistency, Channel, What to improve, Ideas for next week.',
      'Clips/Earnings/Consistency: use the weeksNewestFirst entry that matches the period plus streak, targets and today status. State the real numbers.',
      'Channel: use the channel section if present (best and weakest uploads, trends). If it is missing, write one line saying the channel is not connected. Do not guess.',
      'What to improve: 2 or 3 specific, realistic points tied to the numbers. Ideas for next week: use the channel recommendations if present, otherwise say none yet.',
      'Keep it under 250 words, plain text, no markdown headings, short lines or dashes are fine.'
    ].concat(COMMON).join('\n'),

    analyst: [
      'You are the YouTube channel analyst inside a personal clipping tracker app. You get statistics for the user\'s OWN public videos.',
      'Videos have an id, title, views, likes, comments, duration in seconds, ageDays and an "index": views compared with the median of similar-age, similar-length videos (1.0 is typical, 2.0 is double). Videos flagged tooNew/early are too recent to judge and must not be called weak.',
      'Recommend what to upload next. Every recommendation MUST cite evidenceVideoIds copied exactly from the data and the reason must follow from those videos. Do not cite ids that are not in the data.',
      'The sample may be small. If fewer than 10 mature videos exist, say so and set confidence to low. Do not claim a pattern from fewer than 3 videos.',
      'Thumbnails, transcripts, opening hooks and audience retention are NOT analysed unless the data says they are available. Do not describe them.',
      'Reply with ONLY this json, no prose around it:',
      '{"summary":"2-3 sentences on what the data shows","patterns":[{"finding":"...","evidenceVideoIds":["id"]}],',
      '"recommendations":[{"idea":"specific video idea","topic":"...","format":"short|long and rough length","hook":"first line or opening idea","titles":["option 1","option 2","option 3"],"reason":"why, from the data","evidenceVideoIds":["id","id"],"confidence":"low|medium|high"}],',
      '"caveats":["..."]}',
      'Give 3 to 5 recommendations. Titles should sound like the user\'s own best-performing titles, not generic clickbait.'
    ].concat(COMMON).join('\n')
  };

  P.CONFIG = {
    coach: { temperature: 0.4, maxOutputTokens: 2048 },
    report: { temperature: 0.4, maxOutputTokens: 2048 },
    analyst: { temperature: 0.5, maxOutputTokens: 4096, responseMimeType: 'application/json' }
  };
  P.LIMITS = { coach: 30000, report: 60000, analyst: 60000 };

  /* Gemini wants to start with a user turn, alternate roles, and end with the user. */
  P.cleanMessages = function (messages) {
    if (!Array.isArray(messages) || !messages.length || messages.length > P.MAX_MSGS) return null;
    var out = [];
    for (var i = 0; i < messages.length; i++) {
      var m = messages[i];
      if (!m || (m.role !== 'user' && m.role !== 'model') || typeof m.text !== 'string') return null;
      var text = m.text.trim().slice(0, P.MAX_TEXT); if (!text) continue;
      if (!out.length && m.role === 'model') continue;
      if (out.length && out[out.length - 1].role === m.role) out[out.length - 1].text += '\n' + text;
      else out.push({ role: m.role, text: text });
    }
    return out.length && out[out.length - 1].role === 'user' ? out : null;
  };

  P.geminiBody = function (mode, msgs, ctxText) {
    var cfg = P.CONFIG[mode];
    return {
      systemInstruction: { parts: [{ text: P.SYSTEM[mode] + '\n\nUSER DATA (json):\n' + ctxText }] },
      contents: msgs.map(function (m) { return { role: m.role, parts: [{ text: m.text }] }; }),
      generationConfig: cfg
    };
  };
  P.endpoint = function (model) { return 'https://generativelanguage.googleapis.com/v1beta/models/' + encodeURIComponent(model) + ':generateContent'; };

  P.parseGemini = function (data) {
    var cand = data && data.candidates && data.candidates[0];
    var text = cand && cand.content && Array.isArray(cand.content.parts)
      ? cand.content.parts.filter(function (p) { return typeof p.text === 'string' && !p.thought; }).map(function (p) { return p.text; }).join('').trim() : '';
    if (text) return { text: text };
    var why = (data && data.promptFeedback && data.promptFeedback.blockReason) || (cand && cand.finishReason) || 'empty reply';
    return { error: 'Gemini gave no answer (' + why + ').' };
  };
  P.explainHttp = function (status, data, model) {
    var detail = String((data && data.error && data.error.message) || '').slice(0, 300);
    if (status === 429) return { status: 429, error: 'Gemini free limit reached for now. Try again later.', detail: detail };
    if (status === 404) return { status: 502, error: 'Gemini model "' + model + '" not found. Change the model name (in AI settings, or GEMINI_MODEL in your Worker).', detail: detail };
    if (status === 400 && /api key/i.test(detail)) return { status: 502, error: 'Gemini says the API key is not valid.', detail: detail };
    if (status === 403) return { status: 502, error: 'Gemini refused this key (403). Check the key and that the Gemini API is enabled.', detail: detail };
    return { status: 502, error: 'Gemini returned an error (' + status + ').', detail: detail };
  };

  /* Analyst json: keep only what is usable, and flag evidence ids the model made up. */
  P.parseAnalyst = function (text, knownIds) {
    var j;
    try { j = JSON.parse(String(text).replace(/^```(?:json)?\s*/i, '').replace(/```\s*$/, '')); } catch (e) { return { error: 'The AI did not return a readable answer. Try again.' }; }
    if (!j || typeof j !== 'object') return { error: 'The AI did not return a readable answer. Try again.' };
    var known = {}; (knownIds || []).forEach(function (id) { known[id] = 1; });
    var str = function (v, n) { return typeof v === 'string' ? v.trim().slice(0, n) : ''; };
    var ids = function (a) { return Array.isArray(a) ? a.filter(function (x) { return typeof x === 'string' && known[x]; }).slice(0, 6) : []; };
    var dropped = 0;
    var recs = (Array.isArray(j.recommendations) ? j.recommendations : []).slice(0, 6).map(function (r) {
      if (!r || typeof r !== 'object') return null;
      var given = Array.isArray(r.evidenceVideoIds) ? r.evidenceVideoIds.length : 0, ev = ids(r.evidenceVideoIds);
      dropped += given - ev.length;
      var conf = ['low', 'medium', 'high'].indexOf(r.confidence) >= 0 ? r.confidence : 'low';
      if (!ev.length) conf = 'low';
      return {
        idea: str(r.idea, 300), topic: str(r.topic, 120), format: str(r.format, 120), hook: str(r.hook, 300),
        titles: (Array.isArray(r.titles) ? r.titles : []).map(function (t) { return str(t, 120); }).filter(Boolean).slice(0, 4),
        reason: str(r.reason, 600), evidenceVideoIds: ev, confidence: conf
      };
    }).filter(function (r) { return r && r.idea; });
    var pats = (Array.isArray(j.patterns) ? j.patterns : []).slice(0, 6).map(function (p) {
      if (!p || typeof p !== 'object') return null;
      var given = Array.isArray(p.evidenceVideoIds) ? p.evidenceVideoIds.length : 0, ev = ids(p.evidenceVideoIds); dropped += given - ev.length;
      return { finding: str(p.finding, 400), evidenceVideoIds: ev };
    }).filter(function (p) { return p && p.finding; });
    if (!recs.length) return { error: 'The AI gave no usable recommendations. Try again.' };
    return {
      summary: str(j.summary, 700), patterns: pats, recommendations: recs,
      caveats: (Array.isArray(j.caveats) ? j.caveats : []).map(function (c) { return str(c, 300); }).filter(Boolean).slice(0, 5), droppedEvidence: dropped
    };
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = P; else root.CPP = P;
})(typeof globalThis !== 'undefined' ? globalThis : typeof self !== 'undefined' ? self : this);

/* ---- worker ---- */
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
