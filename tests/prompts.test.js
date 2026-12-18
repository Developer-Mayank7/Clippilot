const P = require('../prompts.js'); const assert = require('assert'); let n = 0;
const t = (name, fn) => { fn(); n++; console.log('ok -', name); };
t('cleanMessages merges, drops leading model, needs final user', () => {
  assert.deepStrictEqual(P.cleanMessages([{ role: 'model', text: 'x' }, { role: 'user', text: 'a' }, { role: 'user', text: 'b' }]), [{ role: 'user', text: 'a\nb' }]);
  assert.strictEqual(P.cleanMessages([{ role: 'user', text: 'a' }, { role: 'model', text: 'b' }]), null);
  assert.strictEqual(P.cleanMessages([]), null); assert.strictEqual(P.cleanMessages([{ role: 'bad', text: 'a' }]), null);
});
t('parseGemini hides thinking parts, reports blocks', () => {
  assert.strictEqual(P.parseGemini({ candidates: [{ content: { parts: [{ text: 't', thought: true }, { text: 'ok' }] } }] }).text, 'ok');
  assert.ok(P.parseGemini({ promptFeedback: { blockReason: 'SAFETY' } }).error.includes('SAFETY'));
});
t('explainHttp gives actionable messages', () => {
  assert.strictEqual(P.explainHttp(429, {}, 'm').status, 429);
  assert.ok(P.explainHttp(404, {}, 'm1').error.includes('m1')); assert.ok(P.explainHttp(400, { error: { message: 'API key not valid' } }, 'm').error.includes('key'));
});
t('parseAnalyst drops invented evidence ids and downgrades confidence', () => {
  const raw = JSON.stringify({ summary: 's', patterns: [{ finding: 'f', evidenceVideoIds: ['a', 'zzz'] }], recommendations: [
    { idea: 'I1', titles: ['t1', ''], reason: 'r', evidenceVideoIds: ['a', 'b'], confidence: 'high' },
    { idea: 'I2', reason: 'r', evidenceVideoIds: ['fake'], confidence: 'high' }, { notIdea: 1 }], caveats: ['c'] });
  const r = P.parseAnalyst('```json\n' + raw + '\n```', ['a', 'b']);
  assert.strictEqual(r.recommendations.length, 2); assert.deepStrictEqual(r.recommendations[0].evidenceVideoIds, ['a', 'b']);
  assert.strictEqual(r.recommendations[0].confidence, 'high'); assert.strictEqual(r.recommendations[1].confidence, 'low');
  assert.strictEqual(r.droppedEvidence, 2); assert.deepStrictEqual(r.recommendations[0].titles, ['t1']);
  assert.ok(P.parseAnalyst('not json', []).error); assert.ok(P.parseAnalyst('{"recommendations":[]}', []).error);
});
t('analyst prompt forbids unanalysed things and demands evidence', () => {
  const s = P.SYSTEM.analyst; assert.ok(/evidenceVideoIds/.test(s) && /NOT analysed/.test(s) && /Never invent/.test(s));
});
console.log(n + ' prompt tests passed');
