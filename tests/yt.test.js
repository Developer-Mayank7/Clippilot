const YT = require('../yt.js'), AN = require('../analyst.js'); const assert = require('assert'); let n = 0;
const t = async (name, fn) => { await fn(); n++; console.log('ok -', name); };
const DAY = 864e5, NOW = Date.parse('2026-12-17T06:00:00Z');

(async () => {
await t('channel input forms', () => {
  assert.deepStrictEqual(YT.parseChannelInput('@MySpaceName'), { type: 'handle', value: '@MySpaceName' });
  assert.deepStrictEqual(YT.parseChannelInput('https://www.youtube.com/@abc.def?si=1'), { type: 'handle', value: '@abc.def' });
  assert.deepStrictEqual(YT.parseChannelInput('https://youtube.com/channel/UCabcdefghijklmnopqrstuv'), { type: 'id', value: 'UCabcdefghijklmnopqrstuv' });
  assert.deepStrictEqual(YT.parseChannelInput('UCabcdefghijklmnopqrstuv').type, 'id');
  assert.strictEqual(YT.parseChannelInput('youtube.com/user/old').type, 'user'); assert.strictEqual(YT.parseChannelInput('youtube.com/c/Name').type, 'custom');
  assert.strictEqual(YT.parseChannelInput('  ').type, 'bad'); assert.strictEqual(YT.parseChannelInput('two words').type, 'bad');
});
await t('durations', () => { assert.strictEqual(YT.parseDuration('PT45S'), 45); assert.strictEqual(YT.parseDuration('PT1H2M3S'), 3723); assert.strictEqual(YT.parseDuration('P0D'), 0); assert.strictEqual(YT.parseDuration('PT10M'), 600); });
await t('client sync: resolves handle, pages uploads, batches videos, normalises', async () => {
  const calls = [];
  const fakeFetch = async (url) => {
    calls.push(url); const u = new URL(url), p = u.searchParams, path = u.pathname.split('/').pop();
    const ok = j => ({ ok: true, status: 200, json: async () => j });
    assert.strictEqual(p.get('key'), 'KEY');
    if (path === 'channels') return ok({ items: [{ id: 'UC1', snippet: { title: 'Chan', customUrl: '@chan', publishedAt: '2020-01-01T00:00:00Z' }, statistics: { subscriberCount: '120', viewCount: '5000', videoCount: '120' }, contentDetails: { relatedPlaylists: { uploads: 'UU1' } } }] });
    if (path === 'playlistItems') { const tok = p.get('pageToken'); const start = tok ? 50 : 0, end = tok ? 120 : 50; const items = []; for (let i = start; i < end; i++) items.push({ contentDetails: { videoId: 'v' + i } }); return ok({ items, nextPageToken: tok ? undefined : 'T2' }); }
    if (path === 'videos') { const ids = p.get('id').split(','); assert.ok(ids.length <= 50); return ok({ items: ids.map(id => ({ id, snippet: { title: 'T ' + id, publishedAt: '2026-01-01T00:00:00Z', description: 'd', tags: ['x'], thumbnails: { medium: { url: 'u' } } }, contentDetails: { duration: 'PT30S' }, statistics: { viewCount: '10', likeCount: '2' } })) }); }
    throw new Error('unexpected ' + path);
  };
  const r = await YT.client('KEY', fakeFetch).sync('@chan', 500);
  assert.strictEqual(r.channel.title, 'Chan'); assert.strictEqual(r.channel.subscribers, 120); assert.strictEqual(r.videos.length, 120);
  assert.strictEqual(r.videos[0].durationSec, 30); assert.strictEqual(r.videos[0].comments, null); assert.strictEqual(r.videos[0].likes, 2);
  assert.strictEqual(calls.filter(c => c.includes('/videos?')).length, 3); assert.ok(calls[0].includes('forHandle=%40chan'));
});
await t('errors become readable', async () => {
  const bad = (status, body) => async () => ({ ok: false, status, json: async () => body });
  await assert.rejects(YT.client('k', bad(403, { error: { errors: [{ reason: 'quotaExceeded' }] } })).resolveChannel('@a_b'), /quota/);
  await assert.rejects(YT.client('k', bad(400, { error: { message: 'API key not valid. Please pass a valid API key.' } })).resolveChannel('@a_b'), /not valid/);
  await assert.rejects(YT.client('k', bad(403, { error: { message: 'YouTube Data API v3 has not been used in project 1 before or it is disabled.' } })).resolveChannel('@a_b'), /Turn on/);
  await assert.rejects(YT.client('k', async () => ({ ok: true, status: 200, json: async () => ({ items: [] }) })).resolveChannel('@a_b'), /No channel/);
  await assert.rejects(YT.client('k').resolveChannel('two words'), /Enter a channel/);
});
await t('analytics parsing', () => {
  const m = YT.parseAnalytics({ columnHeaders: [{ name: 'video' }, { name: 'views' }, { name: 'estimatedMinutesWatched' }, { name: 'averageViewDuration' }, { name: 'averageViewPercentage' }, { name: 'subscribersGained' }], rows: [['a', 100, 50, 20, 61.5, 3]] });
  assert.deepStrictEqual(m.a, { views: 100, watchMinutes: 50, avgViewSec: 20, avgViewPct: 61.5, subsGained: 3 });
  assert.ok(YT.analyticsUrl('2020-01-01', '2026-12-17').includes('channel%3D%3DMINE'));
});

/* ---- analysis on a synthetic channel with planted patterns ---- */
function channel(seed) {
  let s = seed; const rnd = () => (s = (s * 1664525 + 1013904223) % 4294967296) / 4294967296;
  const vids = [];
  for (let i = 0; i < 60; i++) {
    const age = 3 + i * 7 + rnd() * 3, num = i % 3 === 0, fruit = i % 4 === 0;
    const title = (num ? 'Top 5 ' : 'Epic ') + (fruit ? 'Dragon Fruit ' : 'Sword ') + 'clip ' + String.fromCharCode(97 + (i % 26)) + String.fromCharCode(97 + Math.floor(i / 26));
    const exposure = 1 - Math.exp(-age / 40);
    const views = Math.round(2000 * exposure * (num ? 2 : 1) * (fruit ? 1.5 : 1) * (0.8 + rnd() * 0.4));
    vids.push({ id: 'v' + i, title, publishedAt: new Date(NOW - age * DAY).toISOString(), durationSec: 40, views, likes: Math.round(views * 0.05), comments: 3, tags: [], live: 'none' });
  }
  return vids;
}
await t('index is age-fair: a video does not win just by being old', () => {
  const A = AN.analyze(channel(7), NOW);
  const ranked = A.mature.filter(v => v.index != null);
  const mean = a => a.reduce((x, y) => x + y, 0) / a.length;
  const ages = ranked.map(v => v.ageDays), idx = ranked.map(v => v.index), ma = mean(ages), mi = mean(idx);
  const corr = mean(ranked.map((v, i) => (ages[i] - ma) * (idx[i] - mi))) / (Math.sqrt(mean(ages.map(a => (a - ma) ** 2))) * Math.sqrt(mean(idx.map(x => (x - mi) ** 2))));
  assert.ok(Math.abs(corr) < 0.35, 'index vs age correlation ' + corr);
  const rawCorr = (() => { const vv = ranked.map(v => v.views), mv = mean(vv); return mean(ranked.map((v, i) => (ages[i] - ma) * (vv[i] - mv))) / (Math.sqrt(mean(ages.map(a => (a - ma) ** 2))) * Math.sqrt(mean(vv.map(x => (x - mv) ** 2)))); })();
  assert.ok(Math.abs(corr) < Math.abs(rawCorr), 'index must be less age-biased than raw views (' + corr + ' vs ' + rawCorr + ')');
});
await t('new videos are not judged', () => {
  const A = AN.analyze(channel(7), NOW);
  assert.ok(A.sample.tooNewOrEarly >= 1); assert.ok(A.videos.filter(v => v.status !== 'mature').every(v => v.index == null));
  assert.ok(!A.top.concat(A.weakest).some(v => v.status !== 'mature'));
});
await t('planted patterns are found: numbers help, "fruit" topic is strong', () => {
  const A = AN.analyze(channel(7), NOW), f = A.titleFeatures.find(x => x.feature === 'number');
  assert.ok(f && f.ratio > 1.4, JSON.stringify(f)); assert.ok(f.nWith >= 4 && f.nWithout >= 4);
  assert.ok(A.topicsStrong.some(x => x.word === 'fruit' || x.word === 'dragon'), JSON.stringify(A.topicsStrong));
  assert.ok(A.top.filter(v => /Top 5/.test(v.title)).length >= 3);
});
await t('tiny channel: no fake patterns', () => {
  const A = AN.analyze(channel(3).slice(0, 5), NOW); assert.strictEqual(A.titleFeatures.length, 0); assert.strictEqual(A.weakest.length, 0);
  const S = AN.summary(A, { title: 'c', subscribers: null }); assert.ok(S.warning); assert.strictEqual(AN.analyze([], NOW).sample.analysed, 0);
});
await t('momentum uses real snapshots; retention only when provided; summary is compact and title-only', () => {
  const vids = channel(7), v0 = {}, v1 = {}; vids.forEach(v => { v0[v.id] = v.views - 10; v1[v.id] = v.views; }); v1.v5 += 500;
  const A = AN.analyze(vids, NOW, { snapshots: [{ t: NOW - 3 * DAY, v: v0 }, { t: NOW, v: v1 }] });
  assert.strictEqual(A.momentum.top[0].v.id, 'v5'); assert.strictEqual(A.momentum.days, 3);
  assert.strictEqual(AN.analyze(vids, NOW).momentum, null); assert.strictEqual(AN.analyze(vids, NOW).retention, null);
  const an = {}; A.mature.forEach((v, i) => an[v.id] = { avgViewPct: 20 + i, watchMinutes: 5 });
  const B = AN.analyze(vids, NOW, { analytics: an }); assert.strictEqual(B.retention.best.length, 5);
  const S = AN.summary(B, { title: 'c', subscribers: 5, totalViews: 9, videoCount: 60 });
  assert.ok(JSON.stringify(S).length < 22000, 'summary size ' + JSON.stringify(S).length); assert.ok(!('description' in S.topVideos[0])); assert.strictEqual(S.audienceRetention.available, true);
  assert.ok(AN.summary(A, { title: 'c' }).notAnalysed.some(x => /retention/.test(x)));
});
console.log(n + ' youtube/analysis tests passed');
})().catch(e => { console.error(e); process.exit(1); });
