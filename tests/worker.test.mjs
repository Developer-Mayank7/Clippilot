import worker from '../backend/worker.js';
import assert from 'assert';
const env = { GEMINI_API_KEY: 'k', APP_TOKEN: 'tok123', ALLOWED_ORIGIN: 'https://app.example' };
let n = 0; const t = async (name, fn) => { await fn(); n++; console.log('ok -', name); };
const call = (body, { origin = 'https://app.example', token = 'tok123', method = 'POST', e = env } = {}) =>
  worker.fetch(new Request('https://w.example/chat', { method, headers: { 'Content-Type': 'application/json', Origin: origin, 'X-App-Token': token }, body: method === 'POST' ? (typeof body === 'string' ? body : JSON.stringify(body)) : undefined }), e);
let seen; globalThis.fetch = async (url, init) => { seen = { url, init, body: JSON.parse(init.body) }; return new Response(JSON.stringify(globalThis.__up || { candidates: [{ content: { parts: [{ text: 'hi there' }] } }] }), { status: globalThis.__status || 200 }); };
const ok = { messages: [{ role: 'user', text: 'How was my week?' }], context: { today: '2026-12-17' } };

await t('preflight allowed only for your origin', async () => {
  const r = await call(null, { method: 'OPTIONS' }); assert.strictEqual(r.status, 204); assert.strictEqual(r.headers.get('Access-Control-Allow-Origin'), 'https://app.example');
  const r2 = await call(null, { method: 'OPTIONS', origin: 'https://evil.example' }); assert.strictEqual(r2.headers.get('Access-Control-Allow-Origin'), 'null');
});
await t('wrong origin and wrong token are refused before Gemini is called', async () => {
  seen = null;
  assert.strictEqual((await call(ok, { origin: 'https://evil.example' })).status, 403);
  assert.strictEqual((await call(ok, { token: 'nope' })).status, 401);
  assert.strictEqual((await call(ok, { e: { ...env, ALLOWED_ORIGIN: '' } })).status, 500);
  assert.strictEqual(seen, null);
});
await t('ping checks setup without calling Gemini', async () => {
  seen = null; const j = await (await call({ ping: true })).json(); assert.strictEqual(j.ok, true); assert.strictEqual(j.geminiKeyConfigured, true); assert.strictEqual(seen, null);
});
await t('valid chat forwards key in header, system prompt with data, and returns reply', async () => {
  const r = await call(ok); const j = await r.json(); assert.strictEqual(j.reply, 'hi there');
  assert.ok(seen.url.includes('/models/gemini-3.5-flash-lite:generateContent')); assert.ok(seen.body.systemInstruction.parts[0].text.includes('ClipPilot AI, a coach')); assert.strictEqual(seen.init.headers['x-goog-api-key'], 'k');
  assert.ok(seen.body.systemInstruction.parts[0].text.includes('"today":"2026-12-17"')); assert.ok(seen.body.systemInstruction.parts[0].text.includes('Never invent'));
  assert.deepStrictEqual(seen.body.contents, [{ role: 'user', parts: [{ text: 'How was my week?' }] }]);
});
await t('history is cleaned: leading model turn dropped, same roles merged, must end with user', async () => {
  await call({ context: {}, messages: [{ role: 'model', text: 'old' }, { role: 'user', text: 'a' }, { role: 'user', text: 'b' }, { role: 'model', text: 'c' }, { role: 'user', text: 'd' }] });
  assert.deepStrictEqual(seen.body.contents.map(c => [c.role, c.parts[0].text]), [['user', 'a\nb'], ['model', 'c'], ['user', 'd']]);
  assert.strictEqual((await call({ context: {}, messages: [{ role: 'user', text: 'a' }, { role: 'model', text: 'b' }] })).status, 400);
});
await t('size and shape limits', async () => {
  assert.strictEqual((await call({ ...ok, context: { x: 'a'.repeat(31000) } })).status, 413);
  assert.strictEqual((await call({ messages: [], context: {} })).status, 400);
  assert.strictEqual((await call('not json')).status, 400);
  assert.strictEqual((await call({ messages: ok.messages })).status, 400);
  assert.strictEqual((await call(null, { method: 'GET' })).status, 405);
});
await t('Gemini errors become clear messages; thought parts are hidden', async () => {
  globalThis.__status = 429; globalThis.__up = { error: { message: 'quota' } };
  let r = await call(ok); assert.strictEqual(r.status, 429); assert.ok((await r.json()).error.includes('free limit'));
  globalThis.__status = 404; r = await call(ok); assert.ok((await r.json()).error.includes('GEMINI_MODEL'));
  globalThis.__status = 200; globalThis.__up = { candidates: [{ content: { parts: [{ text: 'secret thinking', thought: true }, { text: 'Answer' }] } }] };
  assert.strictEqual((await (await call(ok)).json()).reply, 'Answer');
  globalThis.__up = { candidates: [{ finishReason: 'SAFETY' }] }; r = await call(ok); assert.strictEqual(r.status, 502);
});
await t('modes: analyst asks for json and gets a bigger context allowance; unknown mode refused', async () => {
  globalThis.__status = 200; globalThis.__up = undefined;
  await call({ mode: 'analyst', messages: [{ role: 'user', text: 'go' }], context: { videos: 'v'.repeat(40000) } });
  assert.strictEqual(seen.body.generationConfig.responseMimeType, 'application/json'); assert.ok(seen.body.systemInstruction.parts[0].text.includes('channel analyst'));
  assert.strictEqual((await call({ mode: 'coach', messages: ok.messages, context: { x: 'a'.repeat(31000) } })).status, 413);
  assert.strictEqual((await call({ mode: 'hax', messages: ok.messages, context: {} })).status, 400);
  await call({ mode: 'report', messages: ok.messages, context: {} }); assert.ok(seen.body.systemInstruction.parts[0].text.includes('weekly report'));
});
console.log(n + ' worker tests passed');
