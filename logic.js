/* ClipPilot pure logic: no DOM, no storage. Shared by the app and the Node tests. */
(function (root) {
  'use strict';
  var CP = {};
  var pad = function (n) { return String(n).padStart(2, '0'); };

  /* ---------- dates (all local time, keys are YYYY-MM-DD) ---------- */
  CP.dateKey = function (d) { return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); };
  CP.parseKey = function (k) { var p = k.split('-').map(Number); return new Date(p[0], p[1] - 1, p[2]); };
  CP.addDays = function (k, n) { var d = CP.parseKey(k); d.setDate(d.getDate() + n); return CP.dateKey(d); };
  CP.diffDays = function (a, b) { return Math.round((CP.parseKey(b) - CP.parseKey(a)) / 86400000); };
  CP.weekStart = function (k) { var wd = (CP.parseKey(k).getDay() + 6) % 7; return CP.addDays(k, -wd); }; // Monday
  CP.monthKey = function (k) { return k.slice(0, 7); };
  CP.daysInMonth = function (mk) { var p = mk.split('-').map(Number); return new Date(p[0], p[1], 0).getDate(); };
  CP.addMonths = function (mk, n) { var p = mk.split('-').map(Number); var d = new Date(p[0], p[1] - 1 + n, 1); return d.getFullYear() + '-' + pad(d.getMonth() + 1); };
  CP.isKey = function (k) { return typeof k === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(k); };
  // One Date is stepped forward instead of re-parsing every key; the last result is reused (callers only read it).
  var lastRange = { f: '', t: '', v: [] };
  CP.range = function (from, to) {
    if (lastRange.f === from && lastRange.t === to) return lastRange.v;
    var out = [], d = CP.parseKey(from), k = from;
    while (k <= to) { out.push(k); d.setDate(d.getDate() + 1); k = CP.dateKey(d); }
    lastRange = { f: from, t: to, v: out }; return out;
  };

  /* ---------- counts ----------
     A clip: {id, title, platform, editedDate|null, uploadedDate|null}
     edited and uploaded are counted separately, each on its own date. */
  CP.dayCounts = function (clips) {
    var m = {};
    clips.forEach(function (c) {
      if (c.editedDate) { (m[c.editedDate] = m[c.editedDate] || { edited: 0, uploaded: 0 }).edited++; }
      if (c.uploadedDate) { (m[c.uploadedDate] = m[c.uploadedDate] || { edited: 0, uploaded: 0 }).uploaded++; }
    });
    return m;
  };
  CP.metric = function (counts, k, mode) { var c = counts[k]; return c ? (mode === 'edited' ? c.edited : c.uploaded) : 0; };
  CP.firstDate = function (clips, txs) {
    var ds = [];
    clips.forEach(function (c) { if (c.editedDate) ds.push(c.editedDate); if (c.uploadedDate) ds.push(c.uploadedDate); });
    (txs || []).forEach(function (t) { ds.push(t.date); });
    return ds.length ? ds.sort()[0] : null;
  };
  CP.totals = function (clips) {
    return {
      edited: clips.filter(function (c) { return c.editedDate; }).length,
      uploaded: clips.filter(function (c) { return c.uploadedDate; }).length,
      queue: clips.filter(function (c) { return c.editedDate && !c.uploadedDate; }).length
    };
  };

  /* ---------- streaks and completion ----------
     A missed day only ends a streak. It never deletes anything.
     Today is not counted as a miss until it is over. */
  CP.streaks = function (counts, today, min, mode, first) {
    if (!first || first > today) return { current: 0, best: 0 };
    var days = CP.range(first, today), best = 0, run = 0, runEndingYesterday = 0, runEndingToday = 0;
    days.forEach(function (k) {
      if (CP.metric(counts, k, mode) >= min) run++; else run = 0;
      if (run > best) best = run;
      if (k === today) runEndingToday = run;
    });
    var todayMet = CP.metric(counts, today, mode) >= min;
    if (todayMet) return { current: runEndingToday, best: best };
    // today still open: streak runs through yesterday
    var r = 0, k2 = CP.addDays(today, -1);
    while (k2 >= first && CP.metric(counts, k2, mode) >= min) { r++; k2 = CP.addDays(k2, -1); }
    runEndingYesterday = r;
    return { current: runEndingYesterday, best: best };
  };
  CP.completion = function (counts, today, min, ideal, mode, first) {
    if (!first) return { rate: null, idealRate: null, days: 0, met: 0, idealMet: 0 };
    var last = CP.metric(counts, today, mode) >= min ? today : CP.addDays(today, -1);
    if (last < first) return { rate: null, idealRate: null, days: 0, met: 0, idealMet: 0 };
    var days = CP.range(first, last), met = 0, idealMet = 0;
    days.forEach(function (k) { var v = CP.metric(counts, k, mode); if (v >= min) met++; if (v >= ideal) idealMet++; });
    return { rate: met / days.length, idealRate: idealMet / days.length, days: days.length, met: met, idealMet: idealMet };
  };

  /* ---------- earnings ----------
     A transaction: {id, date, amount, status:'pending'|'received', note}
     "Earned" counts every transaction by its date; status only says whether it was paid yet. */
  CP.sum = function (txs, pred) { return txs.reduce(function (a, t) { return pred(t) ? a + (Number(t.amount) || 0) : a; }, 0); };
  CP.earnings = function (txs, today) {
    var mk = CP.monthKey(today);
    var inMonth = function (t) { return CP.monthKey(t.date) === mk; };
    return {
      lifetime: CP.sum(txs, function () { return true; }),
      received: CP.sum(txs, function (t) { return t.status === 'received'; }),
      pending: CP.sum(txs, function (t) { return t.status === 'pending'; }),
      today: CP.sum(txs, function (t) { return t.date === today; }),
      month: CP.sum(txs, inMonth),
      monthReceived: CP.sum(txs, function (t) { return inMonth(t) && t.status === 'received'; }),
      monthPending: CP.sum(txs, function (t) { return inMonth(t) && t.status === 'pending'; })
    };
  };
  CP.monthlySeries = function (txs, today, n) {
    var out = [], mk = CP.monthKey(today);
    for (var i = n - 1; i >= 0; i--) {
      var k = CP.addMonths(mk, -i);
      out.push({ key: k, value: CP.sum(txs, function (t) { return CP.monthKey(t.date) === k; }) });
    }
    return out;
  };

  /* ---------- reports (computed from recorded data only) ---------- */
  CP.report = function (clips, txs, from, to, min, ideal, mode, precounted) {
    var counts = precounted || CP.dayCounts(clips), days = CP.range(from, to), r = {
      from: from, to: to, days: days.length, edited: 0, uploaded: 0, activeDays: 0, metMin: 0, metIdeal: 0,
      earned: 0, received: 0, pending: 0, bestDay: null
    };
    days.forEach(function (k) {
      var c = counts[k] || { edited: 0, uploaded: 0 }, v = mode === 'edited' ? c.edited : c.uploaded;
      r.edited += c.edited; r.uploaded += c.uploaded;
      if (c.edited || c.uploaded) r.activeDays++;
      if (v >= min) r.metMin++;
      if (v >= ideal) r.metIdeal++;
      if (v > 0 && (!r.bestDay || v > r.bestDay.value)) r.bestDay = { date: k, value: v };
    });
    var inR = function (t) { return t.date >= from && t.date <= to; };
    r.earned = CP.sum(txs, inR);
    r.received = CP.sum(txs, function (t) { return inR(t) && t.status === 'received'; });
    r.pending = CP.sum(txs, function (t) { return inR(t) && t.status === 'pending'; });
    r.completionRate = r.days ? r.metMin / r.days : null;
    return r;
  };
  CP.bestWeek = function (counts, mode, first, today) {
    if (!first) return null;
    var best = null, ws = CP.weekStart(first);
    while (ws <= today) {
      var total = 0; CP.range(ws, CP.addDays(ws, 6)).forEach(function (k) { total += CP.metric(counts, k, mode); });
      if (total > 0 && (!best || total > best.value)) best = { start: ws, value: total };
      ws = CP.addDays(ws, 7);
    }
    return best;
  };
  CP.bestDay = function (counts, mode) {
    var best = null;
    Object.keys(counts).forEach(function (k) { var v = CP.metric(counts, k, mode); if (v > 0 && (!best || v > best.value)) best = { date: k, value: v }; });
    return best;
  };

  /* ---------- levels and achievements ---------- */
  CP.LEVELS = [
    [0, 'Rookie'], [10, 'Clipper'], [30, 'Editor'], [60, 'Regular'], [100, 'Pro'],
    [175, 'Veteran'], [275, 'Machine'], [400, 'Expert'], [600, 'Master'], [1000, 'Legend']
  ];
  CP.level = function (uploaded) {
    var i = 0;
    for (var j = 0; j < CP.LEVELS.length; j++) if (uploaded >= CP.LEVELS[j][0]) i = j;
    var next = CP.LEVELS[i + 1];
    return { level: i + 1, name: CP.LEVELS[i][1], base: CP.LEVELS[i][0], next: next ? next[0] : null, nextName: next ? next[1] : null };
  };
  CP.achievements = function (s) {
    // s: {uploaded, lifetimeEarned, bestStreak, bestDay, bestWeek}
    var out = [];
    [1, 10, 25, 50, 100, 250, 500, 1000].forEach(function (n) {
      out.push({ group: 'Clips', id: 'clips' + n, title: n + (n === 1 ? ' clip uploaded' : ' clips uploaded'), done: s.uploaded >= n, have: s.uploaded, need: n });
    });
    [1000, 5000, 10000, 25000, 50000, 100000].forEach(function (n) {
      out.push({ group: 'Earnings', id: 'earn' + n, title: 'Earned ' + n.toLocaleString('en-IN'), done: s.lifetimeEarned >= n, have: s.lifetimeEarned, need: n });
    });
    [3, 7, 14, 30, 60, 100].forEach(function (n) {
      out.push({ group: 'Consistency', id: 'streak' + n, title: n + '-day streak', done: s.bestStreak >= n, have: s.bestStreak, need: n });
    });
    return out;
  };

  /* ---------- motivation (fixed local messages, not AI) ---------- */
  CP.MESSAGES = [
    'Consistency beats intensity. Show up today.',
    'One clip at a time. Minimum first, then see how you feel.',
    'A small clip uploaded today is worth more than a perfect one planned.',
    'You are building a habit, not chasing a single big day.',
    'Missed yesterday? It is gone. Today is a fresh record.',
    'Progress is quiet. The numbers add up if you keep logging.',
    'Edit one, upload one. Momentum does the rest.',
    'Your future self will thank you for the clips you finish now.',
    'Do the boring part first: open the editor.',
    'Finish what is in the queue before starting something new.'
  ];
  CP.motivation = function (today) {
    var n = today.split('-').reduce(function (a, b) { return a * 31 + Number(b); }, 7);
    return CP.MESSAGES[n % CP.MESSAGES.length];
  };

  /* ---------- reminders (foreground nudges) ----------
     Stops at the ideal target, never more than maxPerDay, spaced out, respects snooze. */
  CP.shouldNudge = function (o) {
    if (!o.enabled) return false;
    if (o.progress >= o.ideal) return false;
    if (o.shownToday >= o.maxPerDay) return false;
    if (o.snoozeUntil && o.now < o.snoozeUntil) return false;
    if (o.lastNudge && o.now - o.lastNudge < o.minGapMs) return false;
    return true;
  };
  CP.nudgeText = function (o) {
    // o: {uploaded, edited, queue, min, ideal}
    if (o.uploaded === 0 && o.edited === 0) return 'Nothing logged yet today. Start with one clip.';
    if (o.queue > 0 && o.uploaded < o.min) return 'You have ' + o.queue + ' edited clip' + (o.queue > 1 ? 's' : '') + ' ready. Upload one to get closer to ' + o.min + '.';
    if (o.uploaded < o.min) return o.uploaded + ' of ' + o.min + ' minimum uploaded. ' + (o.min - o.uploaded) + ' to go.';
    return 'Minimum done. ' + (o.ideal - o.uploaded) + ' more for the ideal ' + o.ideal + '.';
  };

  /* ---------- AI context ----------
     The only thing sent to the AI. Built from recorded data, never includes clip titles,
     channel/account details, or the connection URL/token. Saved notes are text the user wrote or chose to save. */
  CP.buildContext = function (clips, txs, settings, today, notes) {
    var md = settings.countMode, min = settings.dailyMin, ideal = settings.dailyIdeal;
    var counts = CP.dayCounts(clips), first = CP.firstDate(clips, txs), tot = CP.totals(clips);
    var st = CP.streaks(counts, today, min, md, first), comp = CP.completion(counts, today, min, ideal, md, first);
    var e = CP.earnings(txs, today), c0 = counts[today] || { edited: 0, uploaded: 0 };
    var slim = function (r) { return { from: r.from, to: r.to, days: r.days, edited: r.edited, uploaded: r.uploaded, daysAtMinimum: r.metMin, daysAtIdeal: r.metIdeal, earned: r.earned, pending: r.pending }; };
    var weeks = [], ws = CP.weekStart(today), i;
    for (i = 0; i < 4; i++) { var w = CP.addDays(ws, -7 * i); weeks.push(slim(CP.report(clips, txs, w, i === 0 ? today : CP.addDays(w, 6), min, ideal, md, counts))); }
    var months = [], mk0 = CP.monthKey(today);
    for (i = 0; i < 3; i++) {
      var mk = CP.addMonths(mk0, -i);
      months.push(slim(CP.report(clips, txs, mk + '-01', i === 0 ? today : mk + '-' + String(CP.daysInMonth(mk)).padStart(2, '0'), min, ideal, md, counts)));
    }
    var dim = CP.daysInMonth(mk0), goal = Number(settings.monthlyTarget) || 0;
    return {
      today: today,
      weekday: CP.parseKey(today).toLocaleDateString('en-US', { weekday: 'long' }),
      currency: settings.currency,
      dataStartsOn: first || null,
      targets: { dailyMinimum: min, dailyIdeal: ideal, dailyTargetCountsClipsThat: md, monthlyIncomeGoal: goal },
      todayStatus: { edited: c0.edited, uploaded: c0.uploaded, editedAndWaitingToUpload: tot.queue },
      lifetime: { edited: tot.edited, uploaded: tot.uploaded, earned: e.lifetime, received: e.received, pending: e.pending },
      streak: { current: st.current, best: st.best },
      completionSinceStart: { daysMeasured: comp.days, daysAtMinimum: comp.met, daysAtIdeal: comp.idealMet },
      thisMonth: { earned: e.month, received: e.monthReceived, pending: e.monthPending, goal: goal, remainingToGoal: Math.max(0, goal - e.month), daysLeftIncludingToday: dim - Number(today.slice(8)) + 1 },
      last14Days: CP.range(CP.addDays(today, -13), today).map(function (k) { var c = counts[k] || { edited: 0, uploaded: 0 }; return { date: k, edited: c.edited, uploaded: c.uploaded }; }),
      weeksNewestFirst: weeks,
      monthsNewestFirst: months,
      savedNotes: (notes || []).slice(-8).map(function (n) { return { savedOn: n.date, text: String(n.text).slice(0, 1500) }; })
    };
  };

  /* A weekly report is due 7 days after the last one (or after the first recorded day). */
  CP.reportDue = function (today, lastReportDate, firstDate) {
    var ref = lastReportDate || firstDate;
    return !!ref && CP.diffDays(ref, today) >= 7;
  };

  /* ---------- backup ---------- */
  CP.makeBackup = function (clips, txs, settings, notes, reports) {
    return { app: 'ClipPilot', version: 1, exportedAt: new Date().toISOString(), clips: clips, txs: txs, settings: settings, notes: notes || [], reports: reports || [] };
  };
  CP.validateBackup = function (b) {
    if (!b || b.app !== 'ClipPilot' || !Array.isArray(b.clips) || !Array.isArray(b.txs)) return 'This file is not a ClipPilot backup.';
    if (b.notes !== undefined && !Array.isArray(b.notes)) return 'Saved notes are invalid.';
    if (b.reports !== undefined && !Array.isArray(b.reports)) return 'Saved reports are invalid.';
    for (var i = 0; i < b.clips.length; i++) {
      var c = b.clips[i];
      if (typeof c !== 'object' || c === null) return 'Clip #' + (i + 1) + ' is invalid.';
      if (c.editedDate && !CP.isKey(c.editedDate)) return 'Clip #' + (i + 1) + ' has a bad edited date.';
      if (c.uploadedDate && !CP.isKey(c.uploadedDate)) return 'Clip #' + (i + 1) + ' has a bad upload date.';
    }
    for (var j = 0; j < b.txs.length; j++) {
      var t = b.txs[j];
      if (typeof t !== 'object' || t === null || !CP.isKey(t.date) || !isFinite(Number(t.amount))) return 'Payment #' + (j + 1) + ' is invalid.';
      if (t.status !== 'pending' && t.status !== 'received') return 'Payment #' + (j + 1) + ' has a bad status.';
    }
    return null;
  };

  // Intl formatters are slow to create, so build each once.
  var NF0 = null, NF2 = null;
  CP.money = function (n, cur) {
    var v = Number(n) || 0, neg = v < 0; v = Math.abs(v);
    var nf = v % 1 ? (NF2 || (NF2 = new Intl.NumberFormat('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 }))) : (NF0 || (NF0 = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 })));
    return (neg ? '-' : '') + (cur || '') + nf.format(v);
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = CP; else root.CP = CP;
})(typeof self !== 'undefined' ? self : this);
