const CP = require('../logic.js');
const assert = require('assert');
let n = 0;
const t = (name, fn) => { fn(); n++; console.log('ok -', name); };
const clip = (e, u) => ({ editedDate: e, uploadedDate: u });

t('date helpers cross month/year and week start (Monday)', () => {
  assert.strictEqual(CP.addDays('2026-12-31', 1), '2027-01-01');
  assert.strictEqual(CP.addDays('2026-03-01', -1), '2026-02-28');
  assert.strictEqual(CP.weekStart('2026-12-17'), '2026-12-14'); // Thursday -> Monday
  assert.strictEqual(CP.weekStart('2026-12-20'), '2026-12-14'); // Sunday
  assert.strictEqual(CP.addMonths('2026-12', 1), '2027-01');
  assert.strictEqual(CP.daysInMonth('2028-02'), 29);
});

t('edited and uploaded counted separately, each on own date', () => {
  const c = CP.dayCounts([clip('2026-12-15', '2026-12-16'), clip('2026-12-16', null), clip(null, '2026-12-16')]);
  assert.deepStrictEqual(c['2026-12-15'], { edited: 1, uploaded: 0 });
  assert.deepStrictEqual(c['2026-12-16'], { edited: 1, uploaded: 2 });
  assert.deepStrictEqual(CP.totals([clip('a', null), clip('b', 'c')]), { edited: 2, uploaded: 1, queue: 1 });
});

t('new day starts at 0 and old days are untouched (midnight rollover)', () => {
  const clips = [clip('2026-12-16', '2026-12-16'), clip('2026-12-16', '2026-12-16'), clip('2026-12-16', '2026-12-16')];
  const c = CP.dayCounts(clips);
  assert.strictEqual(CP.metric(c, '2026-12-16', 'uploaded'), 3);
  assert.strictEqual(CP.metric(c, '2026-12-17', 'uploaded'), 0);
  assert.strictEqual(clips.length, 3);
});

t('streak: today open does not break it', () => {
  const clips = [];
  ['2026-12-14', '2026-12-15', '2026-12-16'].forEach(d => { for (let i = 0; i < 3; i++) clips.push(clip(d, d)); });
  const c = CP.dayCounts(clips);
  assert.deepStrictEqual(CP.streaks(c, '2026-12-17', 3, 'uploaded', '2026-12-14'), { current: 3, best: 3 });
  clips.push(clip('2026-12-17', '2026-12-17'), clip('2026-12-17', '2026-12-17'), clip('2026-12-17', '2026-12-17'));
  assert.deepStrictEqual(CP.streaks(CP.dayCounts(clips), '2026-12-17', 3, 'uploaded', '2026-12-14'), { current: 4, best: 4 });
});

t('streak: a missed day ends the run but best is kept', () => {
  const clips = [];
  ['2026-12-01', '2026-12-02', '2026-12-03', '2026-12-04', '2026-12-06'].forEach(d => { for (let i = 0; i < 3; i++) clips.push(clip(d, d)); });
  const c = CP.dayCounts(clips);
  const s = CP.streaks(c, '2026-12-06', 3, 'uploaded', '2026-12-01');
  assert.deepStrictEqual(s, { current: 1, best: 4 });
  assert.deepStrictEqual(CP.streaks(c, '2026-12-07', 3, 'uploaded', '2026-12-01'), { current: 1, best: 4 });
  assert.deepStrictEqual(CP.streaks(c, '2026-12-08', 3, 'uploaded', '2026-12-01'), { current: 0, best: 4 });
});

t('completion rate ignores unfinished today', () => {
  const clips = [clip('2026-12-15', '2026-12-15'), clip('2026-12-15', '2026-12-15'), clip('2026-12-15', '2026-12-15')];
  const c = CP.dayCounts(clips);
  const r = CP.completion(c, '2026-12-17', 3, 5, 'uploaded', '2026-12-15');
  assert.strictEqual(r.days, 2); assert.strictEqual(r.met, 1); assert.strictEqual(r.rate, 0.5);
  assert.strictEqual(CP.completion({}, '2026-12-17', 3, 5, 'uploaded', null).rate, null);
});

t('earnings split by status, day, month, lifetime', () => {
  const txs = [
    { date: '2026-12-17', amount: 100, status: 'received' },
    { date: '2026-12-10', amount: 250.5, status: 'pending' },
    { date: '2026-11-30', amount: 400, status: 'received' }
  ];
  const e = CP.earnings(txs, '2026-12-17');
  assert.strictEqual(e.lifetime, 750.5); assert.strictEqual(e.received, 500); assert.strictEqual(e.pending, 250.5);
  assert.strictEqual(e.today, 100); assert.strictEqual(e.month, 350.5); assert.strictEqual(e.monthPending, 250.5);
  const s = CP.monthlySeries(txs, '2026-12-17', 3);
  assert.deepStrictEqual(s.map(x => x.key), ['2026-10', '2026-11', '2026-12']);
  assert.deepStrictEqual(s.map(x => x.value), [0, 400, 350.5]);
});

t('report totals and best day', () => {
  const clips = [clip('2026-12-14', '2026-12-14'), clip('2026-12-14', '2026-12-14'), clip('2026-12-14', '2026-12-14'), clip('2026-12-15', null)];
  const r = CP.report(clips, [{ date: '2026-12-14', amount: 50, status: 'received' }], '2026-12-14', '2026-12-20', 3, 5, 'uploaded');
  assert.strictEqual(r.uploaded, 3); assert.strictEqual(r.edited, 4); assert.strictEqual(r.metMin, 1);
  assert.strictEqual(r.activeDays, 2); assert.strictEqual(r.earned, 50); assert.strictEqual(r.bestDay.date, '2026-12-14');
  assert.strictEqual(r.days, 7);
});

t('levels and achievements', () => {
  assert.strictEqual(CP.level(0).name, 'Rookie'); assert.strictEqual(CP.level(10).name, 'Clipper');
  assert.strictEqual(CP.level(5000).next, null);
  const a = CP.achievements({ uploaded: 12, lifetimeEarned: 1200, bestStreak: 4 });
  assert.ok(a.find(x => x.id === 'clips10').done); assert.ok(!a.find(x => x.id === 'clips25').done);
  assert.ok(a.find(x => x.id === 'earn1000').done); assert.ok(a.find(x => x.id === 'streak3').done);
});

t('nudge rules: stops at ideal, spaced, capped, snooze', () => {
  const base = { enabled: true, progress: 1, ideal: 5, shownToday: 0, maxPerDay: 3, now: 1e9, lastNudge: 0, snoozeUntil: 0, minGapMs: 3600e3 };
  assert.ok(CP.shouldNudge(base));
  assert.ok(!CP.shouldNudge({ ...base, progress: 5 }));
  assert.ok(!CP.shouldNudge({ ...base, shownToday: 3 }));
  assert.ok(!CP.shouldNudge({ ...base, lastNudge: base.now - 1000 }));
  assert.ok(!CP.shouldNudge({ ...base, snoozeUntil: base.now + 1 }));
  assert.ok(!CP.shouldNudge({ ...base, enabled: false }));
});

t('backup round trip and validation', () => {
  const b = CP.makeBackup([clip('2026-12-01', null)], [{ date: '2026-12-01', amount: 5, status: 'pending' }], { dailyMin: 3 });
  assert.strictEqual(CP.validateBackup(JSON.parse(JSON.stringify(b))), null);
  assert.ok(CP.validateBackup({}));
  assert.ok(CP.validateBackup({ ...b, txs: [{ date: 'x', amount: 1, status: 'pending' }] }));
  assert.ok(CP.validateBackup({ ...b, txs: [{ date: '2026-12-01', amount: 1, status: 'weird' }] }));
});

t('money formatting', () => { assert.strictEqual(CP.money(1234567, '₹'), '₹12,34,567'); assert.strictEqual(CP.money(10.5, '₹'), '₹10.50'); });

console.log('\n' + n + ' tests passed');

/* ---- AI context ---- */
const ctxSettings = { dailyMin: 3, dailyIdeal: 5, monthlyTarget: 10000, currency: '₹', countMode: 'uploaded' };
t('AI context: real numbers only, no titles, empty state is explicit', () => {
  const empty = CP.buildContext([], [], ctxSettings, '2026-12-17', []);
  assert.strictEqual(empty.dataStartsOn, null); assert.strictEqual(empty.lifetime.uploaded, 0);
  assert.strictEqual(empty.completionSinceStart.daysMeasured, 0);
  const clips = [{ title: 'SECRET TITLE', platform: 'YT', editedDate: '2026-12-16', uploadedDate: '2026-12-16' }, { title: 'x', editedDate: '2026-12-17', uploadedDate: null }];
  const txs = [{ date: '2026-12-16', amount: 200, status: 'pending' }];
  const c = CP.buildContext(clips, txs, ctxSettings, '2026-12-17', [{ date: '2026-12-10', text: 'Goal: 4 clips a day' }]);
  assert.ok(!JSON.stringify(c).includes('SECRET TITLE'));
  assert.strictEqual(c.weekday, 'Thursday'); assert.strictEqual(c.todayStatus.edited, 1); assert.strictEqual(c.todayStatus.editedAndWaitingToUpload, 1);
  assert.strictEqual(c.thisMonth.earned, 200); assert.strictEqual(c.thisMonth.pending, 200); assert.strictEqual(c.thisMonth.remainingToGoal, 9800);
  assert.strictEqual(c.thisMonth.daysLeftIncludingToday, 15); assert.strictEqual(c.last14Days.length, 14);
  assert.strictEqual(c.last14Days[12].uploaded, 1); assert.strictEqual(c.weeksNewestFirst.length, 4); assert.strictEqual(c.monthsNewestFirst.length, 3);
  assert.strictEqual(c.savedNotes[0].text, 'Goal: 4 clips a day');
  assert.ok(JSON.stringify(c).length < 8000);
});
t('backup carries notes', () => {
  const b = CP.makeBackup([], [], {}, [{ date: '2026-12-01', text: 'g' }]);
  assert.strictEqual(CP.validateBackup(JSON.parse(JSON.stringify(b))), null);
  assert.ok(CP.validateBackup({ ...b, notes: 'x' }));
});
console.log(n + ' tests passed (total)');

t('weekly report is due 7 days after the last report, or after the first recorded day', () => {
  assert.ok(!CP.reportDue('2026-12-17', null, null));
  assert.ok(!CP.reportDue('2026-12-17', null, '2026-12-12')); assert.ok(CP.reportDue('2026-12-17', null, '2026-12-10'));
  assert.ok(!CP.reportDue('2026-12-17', '2026-12-11', '2026-01-01')); assert.ok(CP.reportDue('2026-12-18', '2026-12-11', '2026-01-01'));
});
t('range reuse is safe and correct across DST-free local dates', () => {
  const a = CP.range('2026-12-28', '2027-01-03'); assert.strictEqual(a.length, 7); assert.strictEqual(a[6], '2027-01-03');
  const b = CP.range('2026-12-28', '2027-01-03'); assert.strictEqual(a, b); assert.strictEqual(CP.range('2026-12-28', '2026-12-28').length, 1);
  assert.strictEqual(CP.range('2026-03-01', '2026-03-01')[0], '2026-03-01'); assert.strictEqual(CP.range('2026-12-02', '2026-12-01').length, 0);
});
console.log(n + ' tests passed (total, with v3)');
