/* ClipPilot v1: UI + IndexedDB storage. All logic lives in logic.js. */
(function () {
  'use strict';

  const DEFAULTS = { dailyMin: 3, dailyIdeal: 5, monthlyTarget: 10000, currency: '₹', countMode: 'uploaded', platform: 'YouTube Shorts', nudges: true, nudgesPerDay: 3 };
  const S = {
    clips: [], txs: [], settings: Object.assign({}, DEFAULTS), view: 'home', today: CP.dateKey(new Date()),
    calMonth: null, calSel: null, clipFilter: 'today', statsPeriod: 'week', showAllClips: false, showAllTxs: false,
    nudge: { day: '', shown: 0, last: 0, snoozeUntil: 0, active: null }, lastBackup: null, storageOk: true,
    chat: [], notes: [], ai: { mode: 'direct', url: '', token: '', key: '', model: '', consent: false }, aiBusy: false, draft: '',
    rev: 0, reports: [], reportBusy: false, reportTried: false,
    yt: { input: '', apiKey: '', clientId: '', consent: false, aiConsent: false, lastSync: 0 }, channel: null, videos: [], snaps: [], recs: null,
    analytics: { t: 0, map: null }, gToken: null, sync: { busy: false, error: '' }, recsBusy: false
  };
  S.calMonth = CP.monthKey(S.today);

  /* ---------------- storage ---------------- */
  let db = null;
  function openDB() {
    return new Promise((res, rej) => {
      if (!window.indexedDB) return rej(new Error('no indexedDB'));
      const r = indexedDB.open('clippilot', 2);
      r.onupgradeneeded = () => {
        const d = r.result;
        if (!d.objectStoreNames.contains('clips')) d.createObjectStore('clips', { keyPath: 'id', autoIncrement: true });
        if (!d.objectStoreNames.contains('txs')) d.createObjectStore('txs', { keyPath: 'id', autoIncrement: true });
        if (!d.objectStoreNames.contains('kv')) d.createObjectStore('kv', { keyPath: 'key' });
        if (!d.objectStoreNames.contains('videos')) d.createObjectStore('videos', { keyPath: 'id' });
      };
      r.onsuccess = () => res(r.result);
      r.onerror = () => rej(r.error);
    });
  }
  function idb(store, mode, fn) {
    return new Promise((res, rej) => {
      if (!db) return res(undefined);
      const t = db.transaction(store, mode);
      const req = fn(t.objectStore(store));
      t.oncomplete = () => res(req ? req.result : undefined);
      t.onerror = () => rej(t.error);
      t.onabort = () => rej(t.error);
    });
  }
  const fail = e => { console.error(e); toast('Could not save. Export a backup soon.'); };
  const kvSet = (key, value) => idb('kv', 'readwrite', s => s.put({ key, value })).catch(fail);

  let memId = 1;
  async function saveItem(store, list, item) {
    const isNew = item.id == null;
    if (!db) { if (isNew) item.id = memId++; }
    else { const k = await idb(store, 'readwrite', s => s.put(item)).catch(fail); if (isNew) item.id = k; }
    if (isNew) list.push(item);
    S.rev++;
  }
  async function deleteItem(store, list, id) {
    await idb(store, 'readwrite', s => s.delete(id)).catch(fail);
    const i = list.findIndex(x => x.id === id); if (i >= 0) list.splice(i, 1);
    S.rev++;
  }
  const saveClip = c => saveItem('clips', S.clips, c);
  const saveTx = t => saveItem('txs', S.txs, t);
  const saveSettings = () => kvSet('settings', S.settings).then(() => pushNative());
  const saveNudge = () => kvSet('nudge', S.nudge);
  const saveAI = () => kvSet('ai', S.ai);
  const saveChat = () => kvSet('chat', S.chat.slice(-40));
  const saveNotes = () => kvSet('notes', S.notes);
  const saveReports = () => kvSet('reports', S.reports);

  async function replaceAll(clips, txs, settings, notes, reports) {
    if (db) {
      await new Promise((res, rej) => {
        const t = db.transaction(['clips', 'txs', 'kv'], 'readwrite');
        t.objectStore('clips').clear(); t.objectStore('txs').clear();
        clips.forEach(c => t.objectStore('clips').put(c));
        txs.forEach(x => t.objectStore('txs').put(x));
        if (settings) t.objectStore('kv').put({ key: 'settings', value: settings });
        t.objectStore('kv').put({ key: 'notes', value: notes || [] });
        t.objectStore('kv').put({ key: 'reports', value: reports || [] });
        t.oncomplete = res; t.onerror = () => rej(t.error); t.onabort = () => rej(t.error);
      });
      S.clips = await idb('clips', 'readonly', s => s.getAll());
      S.txs = await idb('txs', 'readonly', s => s.getAll());
    } else { S.clips = clips; S.txs = txs; }
    if (settings) S.settings = Object.assign({}, DEFAULTS, settings);
    S.notes = notes || []; S.reports = reports || []; S.rev++;
  }

  /* ---------------- tiny DOM helpers ---------------- */
  function add(n, c) {
    if (c == null || c === false) return;
    if (Array.isArray(c)) c.forEach(x => add(n, x));
    else n.appendChild(typeof c === 'object' ? c : document.createTextNode(String(c)));
  }
  function el(tag, p, ...kids) {
    const n = document.createElement(tag);
    for (const k in (p || {})) {
      const v = p[k];
      if (k === 'class') n.className = v;
      else if (k === 'text') n.textContent = v;
      else if (k.slice(0, 2) === 'on') n.addEventListener(k.slice(2), v);
      else if (k === 'value') n.value = v;
      else if (v !== false && v != null) n.setAttribute(k, v === true ? '' : v);
    }
    kids.forEach(c => add(n, c));
    return n;
  }
  const money = n => CP.money(n, S.settings.currency);
  const pct = r => r == null ? 'n/a' : Math.round(r * 100) + '%';
  const DF_DAY = new Intl.DateTimeFormat('en-IN', { weekday: 'short', day: 'numeric', month: 'short' }), DF_MONTH = new Intl.DateTimeFormat('en-IN', { month: 'long', year: 'numeric' });
  const fmtDate = k => DF_DAY.format(CP.parseKey(k));
  const fmtMonth = mk => DF_MONTH.format(CP.parseKey(mk + '-01'));
  let toastTimer;
  function toast(msg) {
    document.querySelectorAll('.toast').forEach(t => t.remove());
    const t = el('div', { class: 'toast', text: msg }); document.body.appendChild(t);
    clearTimeout(toastTimer); toastTimer = setTimeout(() => t.remove(), 2400);
  }
  function sheet(title, build) {
    const bg = el('div', { class: 'sheet-bg', onclick: e => { if (e.target === bg) close(); } });
    const sh = el('div', { class: 'sheet' }, el('h3', { text: title }));
    const close = () => bg.remove();
    build(sh, close);
    bg.appendChild(sh); document.body.appendChild(bg);
  }
  const field = (label, input) => el('div', { class: 'f' }, el('label', { text: label }), input);
  function confirmSheet(title, text, okLabel, onOk) {
    sheet(title, (sh, close) => {
      sh.appendChild(el('p', { class: 'sub', text }));
      sh.appendChild(el('div', { class: 'row' },
        el('button', { class: 'btn sec', text: 'Cancel', onclick: close }),
        el('button', { class: 'btn danger', text: okLabel, onclick: () => { close(); onOk(); } })));
    });
  }

  /* ---------------- derived data ---------------- */
  const mode = () => S.settings.countMode;
  // Cached per data revision: computed once per change instead of several times per screen.
  let _c = { rev: -1 };
  const memo = () => { if (_c.rev !== S.rev) _c = { rev: S.rev, counts: CP.dayCounts(S.clips), first: CP.firstDate(S.clips, S.txs) }; return _c; };
  const counts = () => memo().counts;
  const first = () => memo().first;
  const todayVal = () => CP.metric(counts(), S.today, mode());

  /* ---------------- clip actions ---------------- */
  async function addEdited(day) {
    await saveClip({ title: '', platform: S.settings.platform, editedDate: day, uploadedDate: null });
  }
  async function addEditedQuick() { await addEdited(S.today); afterChange(); }
  async function removeEditedQuick() {
    const c = S.clips.filter(c => c.editedDate === S.today && !c.uploadedDate).sort((a, b) => b.id - a.id)[0];
    if (!c) return toast('No edited-only clip from today to remove');
    await deleteItem('clips', S.clips, c.id); afterChange();
  }
  async function addUploaded(day) {
    const q = S.clips.filter(c => c.editedDate && c.editedDate <= day && !c.uploadedDate).sort((a, b) => a.editedDate.localeCompare(b.editedDate) || a.id - b.id)[0];
    if (q) { q.uploadedDate = day; await saveClip(q); }
    else await saveClip({ title: '', platform: S.settings.platform, editedDate: day, uploadedDate: day, auto: true });
  }
  async function addUploadedQuick() { await addUploaded(S.today); afterChange(); }
  async function removeUploadedQuick() {
    const c = S.clips.filter(c => c.uploadedDate === S.today).sort((a, b) => b.id - a.id)[0];
    if (!c) return toast('Nothing uploaded today to remove');
    if (c.auto && !c.title) { await deleteItem('clips', S.clips, c.id); }
    else { c.uploadedDate = null; await saveClip(c); }
    afterChange();
  }
  function afterChange() { checkNudge(); render(); }

  /* ---------------- reminders (foreground nudges) ---------------- */
  function nudgeInfo() {
    const c = counts()[S.today] || { edited: 0, uploaded: 0 };
    const queue = S.clips.filter(x => x.editedDate && !x.uploadedDate).length;
    return { uploaded: c.uploaded, edited: c.edited, queue, min: S.settings.dailyMin, ideal: S.settings.dailyIdeal };
  }
  function checkNudge() {
    const n = S.nudge;
    if (n.day !== S.today) { n.day = S.today; n.shown = 0; n.last = 0; n.snoozeUntil = 0; n.active = null; saveNudge(); }
    if (todayVal() >= S.settings.dailyIdeal && n.active) { n.active = null; saveNudge(); return; }
    if (n.active) return;
    const ok = CP.shouldNudge({
      enabled: S.settings.nudges, progress: todayVal(), ideal: S.settings.dailyIdeal, shownToday: n.shown,
      maxPerDay: S.settings.nudgesPerDay, now: Date.now(), lastNudge: n.last, snoozeUntil: n.snoozeUntil, minGapMs: 2 * 3600e3
    });
    if (!ok) return;
    n.active = CP.nudgeText(nudgeInfo()); n.shown++; n.last = Date.now(); saveNudge();
    if (window.Notification && Notification.permission === 'granted' && document.visibilityState !== 'visible' && navigator.serviceWorker) {
      navigator.serviceWorker.ready.then(r => r.showNotification('ClipPilot', { body: n.active, icon: 'icon-192.png', tag: 'clippilot-nudge' })).catch(() => {});
    }
  }

  /* ---------------- charts ---------------- */
  const NS = 'http://www.w3.org/2000/svg';
  function svg(tag, attrs, text) {
    const n = document.createElementNS(NS, tag);
    for (const k in attrs) n.setAttribute(k, attrs[k]);
    if (text != null) n.textContent = text; return n;
  }
  function barChart(values, labels, opts) {
    opts = opts || {};
    const W = 320, H = 140, L = 6, R = 6, T = 14, B = 20, n = values.length;
    const max = Math.max(1, ...values, ...(opts.lines || []).map(l => l.v));
    const bw = (W - L - R) / n, root = svg('svg', { viewBox: '0 0 ' + W + ' ' + H, width: '100%', role: 'img' });
    const y = v => T + (H - T - B) * (1 - v / max);
    (opts.lines || []).forEach(l => {
      root.appendChild(svg('line', { x1: L, x2: W - R, y1: y(l.v), y2: y(l.v), stroke: l.color, 'stroke-dasharray': '4 3', 'stroke-width': 1 }));
    });
    values.forEach((v, i) => {
      const h = (H - T - B) * (v / max), x = L + i * bw + bw * 0.15;
      root.appendChild(svg('rect', { x, y: H - B - h, width: bw * 0.7, height: Math.max(h, v > 0 ? 1 : 0), rx: 3, fill: opts.color || '#5b8cff' }));
      if (n <= 14 && v > 0) root.appendChild(svg('text', { x: x + bw * 0.35, y: H - B - h - 3, 'text-anchor': 'middle' }, opts.fmt ? opts.fmt(v) : v));
      if (n <= 8 || i % 2 === 0) root.appendChild(svg('text', { x: x + bw * 0.35, y: H - 6, 'text-anchor': 'middle' }, labels[i]));
    });
    return root;
  }

  /* ---------------- sheets ---------------- */
  function clipSheet(c) {
    const isNew = !c;
    c = c || { title: '', platform: S.settings.platform, editedDate: S.today, uploadedDate: null };
    sheet(isNew ? 'Add clip' : 'Edit clip', (sh, close) => {
      const title = el('input', { type: 'text', placeholder: 'Clip title (optional)', value: c.title || '', maxlength: 140 });
      const dl = el('datalist', { id: 'plats' }, ['YouTube Shorts', 'YouTube', 'Instagram Reels', 'TikTok', 'Facebook'].map(p => el('option', { value: p })));
      const plat = el('input', { type: 'text', list: 'plats', value: c.platform || '', maxlength: 40 });
      const ed = el('input', { type: 'date', value: c.editedDate || '' });
      const up = el('input', { type: 'date', value: c.uploadedDate || '' });
      sh.append(field('Title', title), field('Platform', plat), dl, field('Edited on (clear if not edited yet)', ed), field('Uploaded on (clear if not uploaded)', up));
      sh.appendChild(el('div', { class: 'row' },
        !isNew && el('button', { class: 'btn danger', text: 'Delete', onclick: () => confirmSheet('Delete clip?', 'This removes the clip from your history.', 'Delete', async () => { await deleteItem('clips', S.clips, c.id); close(); afterChange(); }) }),
        el('button', {
          class: 'btn', text: 'Save', onclick: async () => {
            if (!ed.value && !up.value) return toast('Set an edited or uploaded date');
            if (ed.value && up.value && up.value < ed.value) return toast('Upload date is before edit date');
            c.title = title.value.trim(); c.platform = plat.value.trim(); c.editedDate = ed.value || null; c.uploadedDate = up.value || null;
            delete c.auto; await saveClip(c); close(); afterChange();
          }
        })));
    });
  }
  function txSheet(t) {
    const isNew = !t;
    t = t || { date: S.today, amount: '', status: 'received', note: '' };
    sheet(isNew ? 'Add payment' : 'Edit payment', (sh, close) => {
      const amt = el('input', { type: 'text', inputmode: 'decimal', placeholder: '0', value: t.amount === '' ? '' : String(t.amount) });
      const date = el('input', { type: 'date', value: t.date });
      const st = el('select', null, el('option', { value: 'received', text: 'Received' }), el('option', { value: 'pending', text: 'Pending' }));
      st.value = t.status;
      const note = el('input', { type: 'text', placeholder: 'Source or note (optional)', value: t.note || '', maxlength: 140 });
      sh.append(field('Amount (' + S.settings.currency + ')', amt), field('Earned on', date), field('Status', st), field('Note', note));
      sh.appendChild(el('div', { class: 'row' },
        !isNew && el('button', { class: 'btn danger', text: 'Delete', onclick: () => confirmSheet('Delete payment?', 'This removes it from your earnings history.', 'Delete', async () => { await deleteItem('txs', S.txs, t.id); close(); render(); }) }),
        el('button', {
          class: 'btn', text: 'Save', onclick: async () => {
            const a = parseFloat(String(amt.value).replace(',', '.'));
            if (!isFinite(a) || a <= 0) return toast('Enter an amount above 0');
            if (!date.value) return toast('Pick a date');
            t.amount = Math.round(a * 100) / 100; t.date = date.value; t.status = st.value; t.note = note.value.trim();
            await saveTx(t); close(); render();
          }
        })));
    });
  }
  /* ---------------- views ---------------- */
  function viewHome() {
    const s = S.settings, c = counts(), tot = CP.totals(S.clips), e = CP.earnings(S.txs, S.today);
    const v = todayVal(), st = CP.streaks(c, S.today, s.dailyMin, mode(), first());
    const cc = c[S.today] || { edited: 0, uploaded: 0 };
    const status = v >= s.dailyIdeal ? 'Ideal target reached.' : v >= s.dailyMin ? 'Minimum done. ' + (s.dailyIdeal - v) + ' more for the ideal.' : (s.dailyMin - v) + ' more to reach the minimum.';
    const out = [];
    out.push(el('div', { class: 'top' }, el('div', null, el('h1', { text: 'ClipPilot' }), el('div', { class: 'sub', text: fmtDate(S.today) })),
      el('div', { class: 'chip', text: 'Streak ' + st.current + (st.current === 1 ? ' day' : ' days') })));
    if (S.nudge.active) {
      out.push(el('div', { class: 'card nudge' }, el('div', { text: S.nudge.active }),
        el('div', { class: 'row', style: 'margin-top:10px' },
          el('button', { class: 'btn sec sm', text: 'Snooze 1h', onclick: () => { S.nudge.snoozeUntil = Date.now() + 3600e3; S.nudge.active = null; saveNudge(); render(); } }),
          el('button', { class: 'btn sec sm', text: 'Dismiss', onclick: () => { S.nudge.active = null; saveNudge(); render(); } }))));
    }
    out.push(el('div', { class: 'card' },
      el('div', { class: 'sub', text: s.countMode === 'edited' ? 'Clips edited today' : 'Clips uploaded today' }),
      el('div', { class: 'big' }, String(v), el('small', { text: ' / ' + s.dailyIdeal })),
      el('div', { class: 'bar' }, el('i', { style: 'width:' + Math.min(100, v / s.dailyIdeal * 100) + '%' }), el('b', { style: 'left:calc(' + (s.dailyMin / s.dailyIdeal * 100) + '% - 1px)' })),
      el('div', { class: 'barlabels' }, el('span', { text: '0' }), el('span', { text: 'Min ' + s.dailyMin }), el('span', { text: 'Ideal ' + s.dailyIdeal })),
      el('div', { style: 'margin-top:8px;font-weight:600', text: status }),
      el('div', { class: 'sub', text: 'Edited today: ' + cc.edited + '  |  Waiting to upload: ' + tot.queue }),
      ctl('Edited', cc.edited, removeEditedQuick, addEditedQuick),
      ctl('Uploaded', cc.uploaded, removeUploadedQuick, addUploadedQuick, true),
      el('div', { class: 'note', text: 'Uploading takes the oldest edited clip from your queue. Add titles in the Clips tab.' })));
    out.push(el('div', { class: 'grid' },
      stat(String(tot.uploaded), 'Total uploaded'), stat(money(e.today), 'Earned today'),
      stat(money(e.month), 'Earned this month'), stat(String(st.best), 'Best streak (days)')));
    const lastRep = S.reports[S.reports.length - 1];
    if (lastRep && CP.diffDays(lastRep.date, S.today) <= 2) out.push(el('div', { class: 'card nudge', onclick: () => reportSheet(lastRep) }, el('b', { text: 'Your weekly report is ready' }), el('div', { class: 'sub', text: fmtDate(lastRep.from) + ' to ' + fmtDate(lastRep.to) + '. Tap to read.' })));
    else if (reportDue()) out.push(el('div', { class: 'card nudge', onclick: () => generateReport(true) }, el('b', { text: 'Weekly report is due' }), el('div', { class: 'sub', text: 'Tap to write it now. It is also written automatically when the app opens.' })));
    out.push(el('h2', { text: 'AI tools' }));
    out.push(el('div', { class: 'card ' + (aiReady() ? '' : 'lock'), onclick: () => { S.view = 'ai'; render(); window.scrollTo(0, 0); } },
      el('b', { text: 'AI Assistant' }), !aiReady() && el('span', { class: 'tag', text: 'Needs setup' }), el('div', { class: 'sub', text: 'Ask about your week, earnings and plan.' })));
    out.push(el('div', { class: 'card ' + (channelReady() ? '' : 'lock'), onclick: () => { S.view = 'channel'; render(); window.scrollTo(0, 0); } },
      el('b', { text: 'Channel Analyst' }), !channelReady() && el('span', { class: 'tag', text: 'Needs setup' }),
      el('div', { class: 'sub', text: channelReady() && S.videos.length ? S.videos.length + ' videos analysed. See what to publish next.' : 'What to publish next, based on your own videos.' })));
    out.push(el('div', { class: 'quote', text: CP.motivation(S.today) }));
    return out;
  }
  const stat = (b, s) => el('div', { class: 'stat' }, el('b', { text: b }), el('span', { text: s }));
  function ctl(label, n, minus, plus, primary) {
    return el('div', { class: 'ctl' }, el('label', { text: label }),
      el('div', { class: 'grp' }, el('button', { text: '−', 'aria-label': 'Remove one ' + label.toLowerCase(), onclick: minus }), el('span', { class: 'n', text: String(n) }),
        el('button', { class: primary ? 'plus' : '', text: '+', 'aria-label': 'Add one ' + label.toLowerCase(), onclick: plus })));
  }

  function clipRow(c) {
    return el('div', { class: 'item', onclick: () => clipSheet(c) },
      el('div', null, el('div', { class: 't', text: c.title || 'Untitled clip' }),
        el('div', { class: 'm', text: [c.platform, c.editedDate && 'Edited ' + fmtDate(c.editedDate), c.uploadedDate && 'Uploaded ' + fmtDate(c.uploadedDate)].filter(Boolean).join('  |  ') })),
      el('span', { class: 'badge ' + (c.uploadedDate ? 'up' : 'ed'), text: c.uploadedDate ? 'Uploaded' : 'In queue' }));
  }
  function viewClips() {
    const f = S.clipFilter, t = S.today;
    let list;
    if (f === 'today') list = S.clips.filter(c => c.editedDate === t || c.uploadedDate === t);
    else if (f === 'queue') list = S.clips.filter(c => c.editedDate && !c.uploadedDate);
    else list = S.clips.slice();
    const key = c => (c.uploadedDate || c.editedDate || '') + String(1e9 + c.id);
    list.sort((a, b) => key(b).localeCompare(key(a)));
    const total = list.length;
    if (f === 'all' && !S.showAllClips) list = list.slice(0, 60);
    const tot = CP.totals(S.clips);
    const out = [el('div', { class: 'top' }, el('h1', { text: 'Clips' }), el('button', { class: 'btn sm', text: '+ Add clip', onclick: () => clipSheet() }))];
    out.push(el('div', { class: 'seg' }, [['today', 'Today'], ['queue', 'Queue (' + tot.queue + ')'], ['all', 'All (' + S.clips.length + ')']].map(([k, l]) =>
      el('button', { class: f === k ? 'on' : '', text: l, onclick: () => { S.clipFilter = k; S.showAllClips = false; render(); } }))));
    out.push(el('div', { class: 'card list' }, list.length ? list.map(clipRow) :
      el('div', { class: 'sub', style: 'padding:12px 4px', text: f === 'today' ? 'No clips logged today yet.' : f === 'queue' ? 'Nothing waiting to upload.' : 'No clips yet. Add one above.' })));
    if (list.length < total) out.push(el('button', { class: 'btn sec full', text: 'Show all ' + total, onclick: () => { S.showAllClips = true; render(); } }));
    out.push(el('div', { class: 'note', text: 'Lifetime: ' + tot.edited + ' edited, ' + tot.uploaded + ' uploaded.' }));
    return out;
  }

  function viewEarn() {
    const s = S.settings, e = CP.earnings(S.txs, S.today), target = s.monthlyTarget;
    const prog = target > 0 ? Math.min(100, e.month / target * 100) : 0;
    const dim = CP.daysInMonth(CP.monthKey(S.today)), left = dim - Number(S.today.slice(8)) + 1;
    const remaining = Math.max(0, target - e.month);
    const out = [el('div', { class: 'top' }, el('h1', { text: 'Earnings' }), el('button', { class: 'btn sm', text: '+ Add payment', onclick: () => txSheet() }))];
    out.push(el('div', { class: 'card' },
      el('div', { class: 'sub', text: 'Lifetime earned' }), el('div', { class: 'big', text: money(e.lifetime) }),
      el('div', { class: 'kv', style: 'margin-top:10px' }, el('span', { text: 'Received' }), el('span', { text: money(e.received) })),
      el('div', { class: 'kv' }, el('span', { text: 'Pending' }), el('span', { text: money(e.pending) })),
      el('div', { class: 'kv' }, el('span', { text: 'Today' }), el('span', { text: money(e.today) })),
      el('div', { class: 'kv' }, el('span', { text: fmtMonth(CP.monthKey(S.today)) }), el('span', { text: money(e.month) }))));
    out.push(el('div', { class: 'card' },
      el('div', { class: 'row', style: 'justify-content:space-between' }, el('b', { text: 'Monthly goal' }),
        el('button', { class: 'btn sec sm', style: 'flex:none', text: 'Edit goal', onclick: goalSheet })),
      el('div', { class: 'bar' }, el('i', { style: 'width:' + prog + '%' })),
      el('div', { class: 'barlabels' }, el('span', { text: money(e.month) + ' earned' }), el('span', { text: 'Goal ' + money(target) })),
      el('div', { class: 'sub', style: 'margin-top:8px', text: remaining === 0 ? 'Goal reached for this month.' : money(remaining) + ' to go, about ' + money(Math.ceil(remaining / left)) + ' per day for the ' + left + ' day' + (left > 1 ? 's' : '') + ' left.' }),
      e.monthPending > 0 && el('div', { class: 'note', text: money(e.monthPending) + ' of this month is still pending.' })));
    const series = CP.monthlySeries(S.txs, S.today, 6);
    out.push(el('h2', { text: 'Last 6 months' }));
    out.push(el('div', { class: 'card' }, barChart(series.map(x => x.value), series.map(x => CP.parseKey(x.key + '-01').toLocaleDateString('en-IN', { month: 'short' })), { color: '#3ddc97', fmt: v => v >= 1000 ? Math.round(v / 100) / 10 + 'k' : Math.round(v), lines: target > 0 ? [{ v: target, color: '#ffb454' }] : [] }),
      el('div', { class: 'note', text: 'Dashed line is your monthly goal.' })));
    out.push(el('h2', { text: 'History' }));
    let list = S.txs.slice().sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id);
    const total = list.length; if (!S.showAllTxs) list = list.slice(0, 40);
    out.push(el('div', { class: 'card list' }, list.length ? list.map(t =>
      el('div', { class: 'item', onclick: () => txSheet(t) },
        el('div', null, el('div', { class: 't', text: money(t.amount) }), el('div', { class: 'm', text: fmtDate(t.date) + (t.note ? '  |  ' + t.note : '') })),
        el('div', { class: 'row', style: 'flex:none;gap:8px' },
          t.status === 'pending' && el('button', { class: 'btn sec sm', text: 'Mark received', onclick: async ev => { ev.stopPropagation(); t.status = 'received'; await saveTx(t); render(); } }),
          el('span', { class: 'badge ' + (t.status === 'pending' ? 'pend' : 'rec'), text: t.status === 'pending' ? 'Pending' : 'Received' })))) :
      el('div', { class: 'sub', style: 'padding:12px 4px', text: 'No payments yet. Add one when money comes in.' })));
    if (list.length < total) out.push(el('button', { class: 'btn sec full', text: 'Show all ' + total, onclick: () => { S.showAllTxs = true; render(); } }));
    return out;
  }
  function goalSheet() {
    sheet('Monthly income goal', (sh, close) => {
      const i = el('input', { type: 'text', inputmode: 'decimal', value: String(S.settings.monthlyTarget) });
      sh.append(field('Goal per month (' + S.settings.currency + ')', i), el('button', {
        class: 'btn full', text: 'Save', onclick: async () => {
          const v = parseFloat(String(i.value).replace(',', '.'));
          if (!isFinite(v) || v < 0) return toast('Enter a valid amount');
          S.settings.monthlyTarget = v; await saveSettings(); close(); render();
        }
      }));
    });
  }

  function reportCard(r, title) {
    const rows = [['Clips edited', r.edited], ['Clips uploaded', r.uploaded], ['Active days', r.activeDays + ' of ' + r.days],
      ['Days at minimum', r.metMin + ' of ' + r.days + ' (' + pct(r.completionRate) + ')'], ['Days at ideal', r.metIdeal],
      ['Earned', money(r.earned) + (r.pending ? ' (' + money(r.pending) + ' pending)' : '')],
      ['Best day', r.bestDay ? fmtDate(r.bestDay.date) + ': ' + r.bestDay.value : 'none yet']];
    return el('div', { class: 'card' }, el('b', { text: title }), el('div', { class: 'sub', text: fmtDate(r.from) + ' to ' + fmtDate(r.to) }),
      el('div', { style: 'margin-top:8px' }, rows.map(([a, b]) => el('div', { class: 'kv' }, el('span', { text: a }), el('span', { text: String(b) })))));
  }
  function viewStats() {
    const s = S.settings, c = counts(), f = first(), tot = CP.totals(S.clips), md = mode();
    const st = CP.streaks(c, S.today, s.dailyMin, md, f), comp = CP.completion(c, S.today, s.dailyMin, s.dailyIdeal, md, f);
    const out = [el('div', { class: 'top' }, el('h1', { text: 'Stats' }))];
    if (!f) return out.concat(el('div', { class: 'card sub', text: 'Nothing to show yet. Log your first clip or payment and your stats will appear here.' }));
    const p = S.statsPeriod, n = p === 'week' ? 7 : p === 'month' ? 30 : null;
    out.push(el('div', { class: 'seg' }, [['week', '7 days'], ['month', '30 days'], ['all', 'All time']].map(([k, l]) =>
      el('button', { class: p === k ? 'on' : '', text: l, onclick: () => { S.statsPeriod = k; render(); } }))));
    const from = n ? CP.addDays(S.today, -(n - 1)) : f;
    const r = CP.report(S.clips, S.txs, from, S.today, s.dailyMin, s.dailyIdeal, md, c);
    out.push(reportCard(r, n ? 'Last ' + n + ' days' : 'All time'));
    if (n) {
      const pr = CP.report(S.clips, S.txs, CP.addDays(from, -n), CP.addDays(from, -1), s.dailyMin, s.dailyIdeal, md, c);
      const d = (a, b) => (a - b > 0 ? '+' : '') + (a - b);
      out.push(el('div', { class: 'card sub', text: 'Compared with the previous ' + n + ' days: uploaded ' + d(r.uploaded, pr.uploaded) + ', edited ' + d(r.edited, pr.edited) + ', earned ' + (r.earned - pr.earned >= 0 ? '+' : '-') + money(Math.abs(r.earned - pr.earned)) + '.' }));
    }
    const bd = CP.bestDay(c, md), bw = CP.bestWeek(c, md, f, S.today);
    out.push(el('h2', { text: 'Overview' }));
    out.push(el('div', { class: 'grid' },
      stat(String(st.current), 'Current streak'), stat(String(st.best), 'Best streak'),
      stat(String(tot.edited), 'Total edited'), stat(String(tot.uploaded), 'Total uploaded'),
      stat(pct(comp.rate), 'Days at minimum'), stat(pct(comp.idealRate), 'Days at ideal'),
      stat(bd ? bd.value + ' clips' : 'n/a', bd ? 'Best day ' + fmtDate(bd.date) : 'Best day'), stat(bw ? bw.value + ' clips' : 'n/a', bw ? 'Best week from ' + fmtDate(bw.start) : 'Best week')));
    out.push(el('div', { class: 'note', text: 'Streak and rates count days at your minimum of ' + s.dailyMin + ' (' + md + '). Today is only counted once you reach it, so an unfinished day never hurts your numbers.' }));

    const days = CP.range(CP.addDays(S.today, -13), S.today);
    out.push(el('h2', { text: 'Last 14 days (' + md + ')' }));
    out.push(el('div', { class: 'card' }, barChart(days.map(k => CP.metric(c, k, md)), days.map(k => String(Number(k.slice(8)))), { lines: [{ v: s.dailyMin, color: '#ffb454' }, { v: s.dailyIdeal, color: '#3ddc97' }] }),
      el('div', { class: 'note', text: 'Amber line: minimum. Green line: ideal.' })));
    const ws0 = CP.weekStart(S.today), weeks = [];
    for (let i = 7; i >= 0; i--) { const w = CP.addDays(ws0, -7 * i); let t = 0; CP.range(w, CP.addDays(w, 6)).forEach(k => t += CP.metric(c, k, md)); weeks.push({ w, t }); }
    out.push(el('h2', { text: 'Weekly totals' }));
    out.push(el('div', { class: 'card' }, barChart(weeks.map(x => x.t), weeks.map(x => String(Number(x.w.slice(8))) + '/' + Number(x.w.slice(5, 7))), { color: '#3ddc97' }),
      el('div', { class: 'note', text: 'Weeks start on Monday. Labels show the Monday date.' })));

    out.push(el('h2', { text: 'Calendar' }));
    out.push(calendar(c));

    out.push(el('h2', { text: 'Weekly reports' }));
    const wrs = [];
    for (let i = 0; i < 5; i++) {
      const w = CP.addDays(ws0, -7 * i); if (w < CP.weekStart(f) && i > 0) break;
      const end = i === 0 ? S.today : CP.addDays(w, 6);
      wrs.push(reportRow(CP.report(S.clips, S.txs, w, end, s.dailyMin, s.dailyIdeal, md, c), i === 0 ? 'This week so far' : 'Week of ' + fmtDate(w)));
    }
    out.push(el('div', { class: 'card list' }, wrs));
    out.push(el('h2', { text: 'Monthly reports' }));
    const mrs = []; const mk0 = CP.monthKey(S.today);
    for (let i = 0; i < 6; i++) {
      const mk = CP.addMonths(mk0, -i); if (mk < CP.monthKey(f)) break;
      const end = i === 0 ? S.today : mk + '-' + String(CP.daysInMonth(mk)).padStart(2, '0');
      mrs.push(reportRow(CP.report(S.clips, S.txs, mk + '-01', end, s.dailyMin, s.dailyIdeal, md, c), fmtMonth(mk)));
    }
    out.push(el('div', { class: 'card list' }, mrs));
    out.push(el('div', { class: 'note', text: 'These reports are summaries of your recorded data. For an AI written summary, ask the AI tab.' }));
    return out;
  }
  function reportRow(r, title) {
    return el('div', { class: 'item' }, el('div', null, el('div', { class: 't', text: title }),
      el('div', { class: 'm', text: r.edited + ' edited, ' + r.uploaded + ' uploaded | ' + r.metMin + '/' + r.days + ' days at minimum | ' + money(r.earned) })));
  }
  function calendar(c) {
    const s = S.settings, md = mode(), mk = S.calMonth, dim = CP.daysInMonth(mk), startWd = (CP.parseKey(mk + '-01').getDay() + 6) % 7;
    const grid = el('div', { class: 'cal' }, ['M', 'T', 'W', 'T', 'F', 'S', 'S'].map(d => el('div', { class: 'h', text: d })));
    for (let i = 0; i < startWd; i++) grid.appendChild(el('button', { class: 'e', disabled: true }));
    for (let d = 1; d <= dim; d++) {
      const k = mk + '-' + String(d).padStart(2, '0'), v = CP.metric(c, k, md);
      const cls = (v >= s.dailyIdeal ? 'l3' : v >= s.dailyMin ? 'l2' : v > 0 ? 'l1' : '') + (k === S.today ? ' today' : '') + (k === S.calSel ? ' sel' : '');
      grid.appendChild(el('button', { class: cls, text: String(d), onclick: () => { S.calSel = S.calSel === k ? null : k; render(); } }));
    }
    const box = el('div', { class: 'card' },
      el('div', { class: 'row', style: 'margin-bottom:10px' }, el('button', { class: 'btn sec sm', text: '‹', onclick: () => { S.calMonth = CP.addMonths(mk, -1); S.calSel = null; render(); } }),
        el('b', { style: 'text-align:center', text: fmtMonth(mk) }), el('button', { class: 'btn sec sm', text: '›', onclick: () => { S.calMonth = CP.addMonths(mk, 1); S.calSel = null; render(); } })),
      grid, el('div', { class: 'legend' },
        [['#2a3a1f', 'some'], ['#1f5a3d', 'minimum'], ['#2fbf80', 'ideal']].map(([col, t]) => el('span', null, el('i', { style: 'background:' + col }), t))));
    if (S.calSel && S.calSel.startsWith(mk)) {
      const k = S.calSel, ed = S.clips.filter(x => x.editedDate === k), up = S.clips.filter(x => x.uploadedDate === k), tx = S.txs.filter(x => x.date === k);
      box.appendChild(el('div', { style: 'margin-top:12px' }, el('b', { text: fmtDate(k) }),
        el('div', { class: 'sub', text: ed.length + ' edited, ' + up.length + ' uploaded, ' + money(CP.sum(tx, () => true)) + ' earned' }),
        up.concat(ed.filter(x => !x.uploadedDate || x.uploadedDate !== k)).slice(0, 12).map(x => el('div', { class: 'sub', text: '- ' + (x.title || 'Untitled clip') + (x.platform ? ' (' + x.platform + ')' : '') }))));
    }
    return box;
  }

  /* ---------------- network helpers ---------------- */
  function netError(e) {
    if (e && e.name === 'AbortError') return new Error('That took too long. Try again.');
    if (e instanceof TypeError) return new Error(navigator.onLine ? 'Could not reach the server. Check your connection and the settings.' : 'You are offline. This part needs internet; the rest of the app still works.');
    return e;
  }
  async function fetchJSON(url, init, ms) {
    const ctl = new AbortController(), timer = setTimeout(() => ctl.abort(), ms || 45000);
    try {
      const r = await fetch(url, Object.assign({}, init, { signal: ctl.signal }));
      return { ok: r.ok, status: r.status, data: await r.json().catch(() => ({})) };
    } catch (e) { throw netError(e); } finally { clearTimeout(timer); }
  }

  /* ---------------- Gemini (Simple: key on this phone, or Secure: your own Worker) ---------------- */
  const aiReady = () => S.ai.mode === 'worker' ? !!(S.ai.url && S.ai.token) : !!S.ai.key;
  const aiBase = () => S.ai.url.trim().replace(/\/+$/, '');
  const aiModel = () => (S.ai.model || '').trim() || CPP.DEFAULT_MODEL;
  async function aiCall(mode, messages, context) {
    const msgs = CPP.cleanMessages(messages);
    if (!msgs) throw new Error('Nothing to send.');
    if (S.ai.mode === 'worker') {
      const r = await fetchJSON(aiBase() + '/chat', { method: 'POST', headers: { 'Content-Type': 'application/json', 'X-App-Token': S.ai.token.trim() }, body: JSON.stringify({ mode, messages: msgs, context }) }, 70000);
      if (!r.ok || !r.data.reply) throw new Error(r.data.error || 'Server error ' + r.status);
      return r.data.reply;
    }
    const ctxText = JSON.stringify(context);
    if (ctxText.length > CPP.LIMITS[mode]) throw new Error('Too much data to send at once.');
    let r;
    try { r = await fetchJSON(CPP.endpoint(aiModel()), { method: 'POST', headers: { 'Content-Type': 'application/json', 'x-goog-api-key': S.ai.key.trim() }, body: JSON.stringify(CPP.geminiBody(mode, msgs, ctxText)) }, 70000); }
    catch (e) { throw navigator.onLine && /reach the server/.test(e.message) ? new Error('Could not reach Gemini from this phone. Check your internet, or switch to Secure mode.') : e; }
    if (!r.ok) throw new Error(CPP.explainHttp(r.status, r.data, aiModel()).error);
    const p = CPP.parseGemini(r.data); if (p.error) throw new Error(p.error);
    return p.text;
  }
  async function sendAI(text) {
    await lateReady();
    text = (text || '').trim().slice(0, 2000);
    if (!text || S.aiBusy) return;
    if (!aiReady()) return aiSetupSheet();
    if (!S.ai.consent) return consentSheet(() => sendAI(text));
    S.chat.push({ role: 'user', text }); S.draft = ''; S.aiBusy = true; saveChat(); render(); scrollEnd();
    try {
      const msgs = S.chat.filter(m => m.role === 'user' || m.role === 'model').slice(-12).map(m => ({ role: m.role, text: m.text }));
      const ctx = CP.buildContext(S.clips, S.txs, S.settings, S.today, S.notes), ch = channelForAI(); if (ch) ctx.channel = ch;
      S.chat.push({ role: 'model', text: await aiCall('coach', msgs, ctx) });
    } catch (e) { S.chat.push({ role: 'error', text: e.message }); }
    S.aiBusy = false; saveChat(); render(); scrollEnd();
  }
  const scrollEnd = () => setTimeout(() => window.scrollTo(0, document.body.scrollHeight), 30);
  function consentSheet(then) {
    sheet('Before the AI answers', (sh, close) => {
      sh.appendChild(el('p', { class: 'sub', text: 'To answer, ClipPilot sends a summary of your recorded numbers (daily clip counts, targets, streak, earnings totals), your saved notes and your question ' + (S.ai.mode === 'worker' ? 'through your own server ' : '') + 'to Google Gemini.' }));
      sh.appendChild(el('p', { class: 'sub', text: 'It does not send clip titles or your accounts. On Gemini\'s free tier, Google may use what it receives to improve its products.' }));
      sh.appendChild(el('div', { class: 'row' }, el('button', { class: 'btn sec', text: 'Not now', onclick: close }),
        el('button', { class: 'btn', text: 'Allow', onclick: async () => { S.ai.consent = true; await saveAI(); close(); then(); } })));
    });
  }
  function aiSetupSheet() {
    sheet('Gemini connection', (sh, close) => {
      let mode = S.ai.mode;
      const body = el('div'), out = el('div', { class: 'note' });
      let apply = () => {};
      const draw = () => {
        body.textContent = ''; out.textContent = '';
        body.appendChild(el('div', { class: 'seg' }, [['direct', 'Simple'], ['worker', 'Secure']].map(([k, l]) => el('button', { class: mode === k ? 'on' : '', text: l, onclick: () => { mode = k; draw(); } }))));
        if (mode === 'direct') {
          const key = el('input', { type: 'password', placeholder: 'Paste your Gemini API key', value: S.ai.key, autocomplete: 'off' });
          const model = el('input', { type: 'text', placeholder: CPP.DEFAULT_MODEL, value: S.ai.model, autocapitalize: 'off', autocomplete: 'off' });
          body.append(el('p', { class: 'sub', text: 'Easiest. Your key stays on this phone and goes only to Google. Anyone who can open this app on your unlocked phone could read it. Get a free key at aistudio.google.com.' }), field('Gemini API key', key), field('Model (empty = default)', model));
          apply = () => { S.ai.mode = 'direct'; S.ai.key = key.value.trim(); S.ai.model = model.value.trim(); };
        } else {
          const url = el('input', { type: 'url', placeholder: 'https://clippilot-ai.yourname.workers.dev', value: S.ai.url, autocapitalize: 'off', autocomplete: 'off' });
          const tok = el('input', { type: 'password', placeholder: 'The APP_TOKEN you set in Cloudflare', value: S.ai.token, autocomplete: 'off' });
          body.append(el('p', { class: 'sub', text: 'Stronger. The key lives in your own free Cloudflare Worker, never on the phone. Setup steps are in backend/SETUP.txt.' }), field('Worker address', url), field('App token', tok));
          apply = () => { S.ai.mode = 'worker'; S.ai.url = url.value.trim(); S.ai.token = tok.value.trim(); };
        }
      };
      draw();
      const test = async () => {
        apply(); out.textContent = 'Testing...';
        try {
          if (S.ai.mode === 'worker') {
            if (!/^https:\/\//.test(S.ai.url)) { out.textContent = 'The address must start with https://'; return; }
            const r = await fetchJSON(aiBase() + '/chat', { method: 'POST', headers: { 'Content-Type': 'application/json', 'X-App-Token': S.ai.token }, body: JSON.stringify({ ping: true }) });
            out.textContent = !r.ok ? (r.data.error || 'Server error ' + r.status) : r.data.geminiKeyConfigured ? 'Connected. Model: ' + r.data.model : 'Connected, but GEMINI_API_KEY is not set in the Worker.';
          } else {
            if (!S.ai.key) { out.textContent = 'Paste your key first.'; return; }
            await aiCall('coach', [{ role: 'user', text: 'Reply with the single word OK.' }], { test: true }); out.textContent = 'Connected. Model: ' + aiModel();
          }
        } catch (e) { out.textContent = e.message; }
      };
      sh.append(body, out, el('div', { class: 'row', style: 'margin-top:10px' }, el('button', { class: 'btn sec', text: 'Test', onclick: test }),
        el('button', { class: 'btn', text: 'Save', onclick: async () => { apply(); await saveAI(); close(); render(); } })));
      if (aiReady()) sh.appendChild(el('button', { class: 'btn danger full', style: 'margin-top:10px', text: 'Disconnect', onclick: async () => { S.ai = { mode: 'direct', url: '', token: '', key: '', model: '', consent: false }; await saveAI(); close(); render(); } }));
    });
  }
  function noteSheet(prefill, kind) {
    sheet(kind === 'goal' ? 'Add a goal' : 'Save note', (sh, close) => {
      const i = el('input', { type: 'text', maxlength: 500, placeholder: 'e.g. Upload 4 clips a day this week', value: prefill || '' });
      sh.append(field('Text', i), el('button', {
        class: 'btn full', text: 'Save', onclick: async () => {
          const v = i.value.trim(); if (!v) return toast('Write something first');
          S.notes.push({ date: S.today, text: v.slice(0, 1500) }); if (S.notes.length > 30) S.notes.shift(); await saveNotes(); close(); render(); toast('Saved. The AI will see it.');
        }
      }));
    });
  }

  /* ---------------- weekly report ---------------- */
  const reportDue = () => aiReady() && CP.reportDue(S.today, S.reports.length ? S.reports[S.reports.length - 1].date : null, first());
  async function generateReport(manual) {
    await lateReady();
    if (S.reportBusy) return;
    if (!aiReady()) return manual && aiSetupSheet();
    if (!S.ai.consent) return manual && consentSheet(() => generateReport(true));
    if (!first()) return manual && toast('Log some clips first');
    S.reportBusy = true; if (S.view === 'ai') render();
    try {
      const from = CP.addDays(S.today, -6), ctx = CP.buildContext(S.clips, S.txs, S.settings, S.today, S.notes), ch = channelForAI();
      ctx.reportPeriod = { from, to: S.today }; if (ch) ctx.channel = ch;
      const text = await aiCall('report', [{ role: 'user', text: 'Write my weekly report for ' + from + ' to ' + S.today + '.' }], ctx);
      S.reports.push({ date: S.today, from, to: S.today, text }); if (S.reports.length > 12) S.reports.shift(); await saveReports();
      if (manual) reportSheet(S.reports[S.reports.length - 1]); else toast('Your weekly report is ready');
    } catch (e) { if (manual) toast(e.message); }
    S.reportBusy = false; render();
  }
  function reportSheet(r) {
    sheet('Weekly report: ' + fmtDate(r.from) + ' to ' + fmtDate(r.to), (sh, close) => {
      sh.appendChild(el('div', { class: 'msg ai', style: 'max-width:100%', text: r.text }));
      sh.appendChild(el('div', { class: 'row', style: 'margin-top:10px' }, el('button', { class: 'btn sec', text: 'Close', onclick: close }),
        el('button', { class: 'btn', text: 'Save as note', onclick: () => { close(); noteSheet(r.text.slice(0, 500), 'note'); } })));
    });
  }

  function viewAI() {
    const out = [el('div', { class: 'top' }, el('h1', { text: 'ClipPilot AI' }), el('button', { class: 'btn sec sm', text: 'Settings', onclick: aiSetupSheet }))];
    if (!aiReady()) {
      out.push(el('div', { class: 'card' }, el('b', { text: 'Connect Gemini (free)' }),
        el('p', { class: 'sub', text: 'Paste a free Gemini key from aistudio.google.com (Simple), or use your own Cloudflare Worker (Secure). Answers come only from the numbers recorded in this app.' }),
        el('button', { class: 'btn full', text: 'Connect', onclick: aiSetupSheet })));
      return out;
    }
    out.push(el('div', { class: 'sub', style: 'margin:-4px 4px 10px', text: 'Answers come only from your recorded numbers' + (S.videos.length && S.yt.aiConsent ? ' and your channel analysis.' : '. Connect your channel in Home > Channel Analyst to include it.') }));
    const box = el('div', { id: 'chat' });
    if (!S.chat.length) box.appendChild(el('div', { class: 'chips' }, ['How was my week?', 'How many clips should I make today?', 'Why am I falling behind?', 'How much have I earned this month?', 'What should I improve?', 'Make me a plan for today']
      .map(q => el('button', { class: 'chip', text: q, onclick: () => sendAI(q) }))));
    S.chat.forEach(m => {
      box.appendChild(el('div', { class: 'msg ' + (m.role === 'user' ? 'me' : m.role === 'error' ? 'err' : 'ai'), text: m.text }));
      if (m.role === 'model') box.appendChild(el('button', { class: 'linkbtn', text: 'Save as note', onclick: () => noteSheet(m.text.slice(0, 500), 'note') }));
    });
    if (S.aiBusy) box.appendChild(el('div', { class: 'msg ai', text: 'Thinking...' }));
    out.push(box);
    if (S.chat.length) out.push(el('button', { class: 'linkbtn', text: 'Clear conversation', onclick: async () => { S.chat = []; await saveChat(); render(); } }));

    out.push(el('h2', { text: 'Weekly report' }));
    out.push(el('div', { class: 'card' },
      el('div', { class: 'sub', text: S.reports.length ? 'Last report: ' + fmtDate(S.reports[S.reports.length - 1].date) + '. A new one is written automatically when the app opens 7 days later.' : 'Written automatically every 7 days once you have recorded some clips, or write one now.' }),
      el('button', { class: 'btn full', style: 'margin-top:10px', disabled: S.reportBusy, text: S.reportBusy ? 'Writing...' : 'Write this week\'s report', onclick: () => generateReport(true) }),
      S.reports.slice().reverse().slice(0, 5).map(r => el('div', { class: 'item', onclick: () => reportSheet(r) }, el('div', null, el('div', { class: 't', text: fmtDate(r.from) + ' to ' + fmtDate(r.to) }), el('div', { class: 'm', text: r.text.slice(0, 80) + '...' }))))));

    out.push(el('h2', { text: 'Goals and saved notes' }));
    out.push(el('div', { class: 'card list' }, S.notes.length ? S.notes.slice().reverse().map(n => el('div', { class: 'item' },
      el('div', null, el('div', { class: 't', style: 'font-weight:500', text: n.text }), el('div', { class: 'm', text: 'Saved ' + fmtDate(n.date) })),
      el('button', { class: 'btn sec sm', style: 'flex:none', text: 'Delete', onclick: async () => { S.notes.splice(S.notes.indexOf(n), 1); await saveNotes(); render(); } }))) :
      el('div', { class: 'sub', style: 'padding:12px 4px', text: 'Nothing yet. Save a goal and the AI will remember it in later chats.' })));
    out.push(el('button', { class: 'btn sec full', text: '+ Add a goal', onclick: () => noteSheet('', 'goal') }));
    out.push(el('div', { style: 'height:72px' }));
    const inp = el('input', { type: 'text', id: 'ai-input', placeholder: 'Ask about your clips or earnings', maxlength: 2000, value: S.draft, enterkeyhint: 'send', oninput: e => { S.draft = e.target.value; }, onkeydown: e => { if (e.key === 'Enter') sendAI(S.draft); } });
    out.push(el('div', { class: 'composer' }, inp, el('button', { class: 'btn', text: 'Send', disabled: S.aiBusy, onclick: () => sendAI(S.draft) })));
    return out;
  }

  /* ---------------- YouTube Channel Analyst ---------------- */
  const channelReady = () => !!(S.yt.input && S.yt.apiKey);
  let _a = null, _ak = '';
  function getAnalysis() {
    const k = S.yt.lastSync + ':' + S.videos.length + ':' + S.analytics.t;
    if (!_a || _ak !== k) { _a = AN.analyze(S.videos, Date.now(), { snapshots: S.snaps, analytics: S.analytics.map }); _ak = k; }
    return _a;
  }
  function channelForAI() {
    if (!S.videos.length || !S.yt.aiConsent) return null;
    const sm = AN.summary(getAnalysis(), S.channel, {});
    return { channel: sm.channel, sample: sm.sample, topVideos: sm.topVideos.slice(0, 3), weakestVideos: sm.weakestVideos.slice(0, 3), strongerTopics: sm.strongerTopics.slice(0, 3),
      monthly: sm.monthly.slice(-4), momentumSinceLastSync: sm.momentumSinceLastSync, latestIdeas: ((S.recs && S.recs.data.recommendations) || []).slice(0, 3).map(r => r.idea) };
  }
  async function replaceVideos(videos) {
    if (!db) return;
    await new Promise((res, rej) => {
      const t = db.transaction('videos', 'readwrite'), s = t.objectStore('videos'); s.clear(); videos.forEach(v => s.put(v));
      t.oncomplete = res; t.onerror = () => rej(t.error); t.onabort = () => rej(t.error);
    });
  }
  async function syncChannel(manual) {
    await lateReady();
    if (S.sync.busy || !channelReady()) return;
    S.sync.busy = true; S.sync.error = ''; if (S.view === 'channel') render();
    try {
      let r;
      try { r = await YT.client(S.yt.apiKey.trim()).sync(S.yt.input, 500); } catch (e) { throw netError(e); }
      const known = {}; S.videos.forEach(v => { known[v.id] = 1; });
      const fresh = S.videos.length ? r.videos.filter(v => !known[v.id]) : [];
      S.channel = r.channel; S.videos = r.videos; S.yt.lastSync = Date.now();
      const snap = { t: Date.now(), v: {} }; r.videos.forEach(v => { snap.v[v.id] = v.views; });
      const lastSnap = S.snaps[S.snaps.length - 1];
      if (lastSnap && snap.t - lastSnap.t < 6 * 3600e3) S.snaps[S.snaps.length - 1] = snap; else S.snaps.push(snap);
      if (S.snaps.length > 30) S.snaps.shift();
      if (fresh.length && S.recs) { S.recs.newSince = (S.recs.newSince || 0) + fresh.length; kvSet('recs', S.recs); }
      await replaceVideos(r.videos); kvSet('yt', S.yt); kvSet('channel', S.channel); kvSet('snaps', S.snaps);
      if (fresh.length) toast('New video found: ' + fresh[0].title.slice(0, 40) + '. Ideas may be out of date.'); else if (manual) toast('Channel updated');
    } catch (e) { S.sync.error = e.message; if (manual) toast(e.message); }
    S.sync.busy = false; render();
  }
  function channelSetupSheet() {
    sheet(channelReady() ? 'Channel settings' : 'Connect your channel', (sh, close) => {
      const ch = el('input', { type: 'text', placeholder: '@yourhandle or channel link', value: S.yt.input, autocapitalize: 'off', autocomplete: 'off' });
      const key = el('input', { type: 'password', placeholder: 'YouTube Data API key', value: S.yt.apiKey, autocomplete: 'off' });
      sh.append(
        el('p', { class: 'sub', text: 'ClipPilot asks YouTube directly from this phone, using your own free API key, for the PUBLIC details of your videos: titles, upload dates, length, views, likes and comment counts. Nothing is sent anywhere else unless you press "Get next-video ideas", which sends those titles and counts to Gemini.' }),
        field('Your channel', ch), field('YouTube Data API v3 key', key),
        el('p', { class: 'note', text: 'Get the key free at console.cloud.google.com: create a project, enable "YouTube Data API v3", then Credentials > Create credentials > API key. Steps are in backend/SETUP.txt.' }),
        el('button', { class: 'btn full', text: 'Allow and sync', onclick: async () => {
          if (!ch.value.trim() || !key.value.trim()) return toast('Enter the channel and the key');
          const changed = ch.value.trim() !== S.yt.input;
          S.yt.input = ch.value.trim(); S.yt.apiKey = key.value.trim(); S.yt.consent = true;
          if (changed) { S.videos = []; S.snaps = []; S.recs = null; S.channel = null; S.yt.lastSync = 0; await replaceVideos([]); kvSet('snaps', []); kvSet('recs', null); }
          await kvSet('yt', S.yt); close(); syncChannel(true);
        } }));
      if (channelReady()) sh.appendChild(el('button', { class: 'btn danger full', style: 'margin-top:10px', text: 'Disconnect channel', onclick: () => confirmSheet('Disconnect?', 'This removes the channel, saved videos, history and ideas from this phone. Your clip tracking is not touched.', 'Disconnect', async () => { await wipeChannel(); close(); render(); }) }));
    });
  }
  async function wipeChannel() {
    await lateReady();
    S.yt = { input: '', apiKey: '', clientId: '', consent: false, aiConsent: false, lastSync: 0 }; S.videos = []; S.snaps = []; S.recs = null; S.channel = null; S.analytics = { t: 0, map: null }; S.gToken = null;
    await replaceVideos([]); await kvSet('yt', S.yt); await kvSet('snaps', []); await kvSet('recs', null); await kvSet('channel', null); await kvSet('analytics', null);
  }
  function ytAiConsentSheet(then) {
    sheet('Send video titles to Gemini?', (sh, close) => {
      sh.appendChild(el('p', { class: 'sub', text: 'To suggest what to upload next, ClipPilot sends the titles, dates, lengths and view, like and comment counts of your public videos to Google Gemini. It does not send your account details, keys or private videos. On the free tier Google may use this to improve its products.' }));
      sh.appendChild(el('div', { class: 'row' }, el('button', { class: 'btn sec', text: 'Not now', onclick: close }),
        el('button', { class: 'btn', text: 'Allow', onclick: async () => { S.yt.aiConsent = true; await kvSet('yt', S.yt); close(); then(); } })));
    });
  }
  async function generateRecs() {
    await lateReady();
    if (S.recsBusy) return;
    if (!aiReady()) return aiSetupSheet();
    if (!S.ai.consent) return consentSheet(generateRecs);
    if (!S.yt.aiConsent) return ytAiConsentSheet(generateRecs);
    const A = getAnalysis();
    if (A.sample.mature < 3) return toast('Needs at least 3 videos older than 14 days');
    S.recsBusy = true; render();
    try {
      const sum = AN.summary(A, S.channel, { previousIdeas: ((S.recs && S.recs.data.recommendations) || []).map(r => r.idea) });
      const text = await aiCall('analyst', [{ role: 'user', text: 'Analyse my channel and recommend what to upload next.' }], sum);
      const p = CPP.parseAnalyst(text, AN.knownIds(A));
      if (p.error) throw new Error(p.error);
      S.recs = { date: S.today, ts: Date.now(), data: p, videoCount: S.videos.length, newSince: 0 }; await kvSet('recs', S.recs);
    } catch (e) { toast(e.message); }
    S.recsBusy = false; render();
  }
  function ensureGIS() {
    if (!S.yt.clientId || window.google && window.google.accounts || document.getElementById('gis')) return;
    const s = el('script', { src: 'https://accounts.google.com/gsi/client', id: 'gis', async: true }); document.head.appendChild(s);
  }
  function connectGoogle() {
    if (!S.yt.clientId) return googleSheet();
    if (!(window.google && window.google.accounts && window.google.accounts.oauth2)) { ensureGIS(); return toast('Loading Google sign-in. Try again in a moment.'); }
    const client = window.google.accounts.oauth2.initTokenClient({
      client_id: S.yt.clientId, scope: 'https://www.googleapis.com/auth/yt-analytics.readonly',
      callback: async resp => {
        if (!resp || !resp.access_token) return toast('Google sign-in was not completed');
        S.gToken = resp.access_token;
        try {
          const start = S.videos.reduce((m, v) => v.publishedAt < m ? v.publishedAt : m, new Date().toISOString()).slice(0, 10);
          const map = await YT.fetchAnalytics(S.gToken, start, S.today);
          S.analytics = { t: Date.now(), map }; await kvSet('analytics', S.analytics);
          toast(Object.keys(map).length ? 'Watch time added for ' + Object.keys(map).length + ' videos' : 'Connected, but Google returned no watch-time rows'); render();
        } catch (e) { toast(netError(e).message); }
      }
    });
    client.requestAccessToken({ prompt: '' });
  }
  function googleSheet() {
    sheet('Watch time and retention', (sh, close) => {
      const id = el('input', { type: 'text', placeholder: 'xxxx.apps.googleusercontent.com', value: S.yt.clientId, autocapitalize: 'off', autocomplete: 'off' });
      sh.append(el('p', { class: 'sub', text: 'Optional. Signing in with the Google account that owns the channel lets ClipPilot read watch time and average view percentage (read-only). The sign-in token stays in memory and is never saved.' }),
        el('p', { class: 'note', text: 'Needs a free OAuth client ID (type: Web application) in the same Google Cloud project, with your app\'s web address under Authorized JavaScript origins, and the YouTube Analytics API enabled. Add your Google account as a Test user. Steps are in backend/SETUP.txt.' }),
        field('OAuth client ID', id), el('button', { class: 'btn full', text: 'Save and sign in', onclick: async () => { S.yt.clientId = id.value.trim(); await kvSet('yt', S.yt); close(); ensureGIS(); setTimeout(connectGoogle, 600); } }));
    });
  }

  const fmtNum = n => n == null ? 'hidden' : n >= 1e6 ? (n / 1e6).toFixed(1).replace(/\.0$/, '') + 'M' : n >= 1e4 ? Math.round(n / 1e3) + 'K' : n >= 1e3 ? (n / 1e3).toFixed(1).replace(/\.0$/, '') + 'K' : String(n);
  const fmtDur = s => { const h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60; return h ? h + ':' + String(m).padStart(2, '0') + ':' + String(x).padStart(2, '0') : m + ':' + String(x).padStart(2, '0'); };
  const idxText = v => v.index != null ? v.index.toFixed(1) + 'x typical' : v.status === 'mature' ? 'no comparison' : v.status === 'early' ? 'too early to judge' : 'too new to judge';
  function videoRow(v, extra) {
    return el('a', { class: 'item vrow', href: 'https://www.youtube.com/watch?v=' + v.id, target: '_blank', rel: 'noopener' },
      v.thumb && el('img', { src: v.thumb, loading: 'lazy', alt: '', width: 64, height: 36 }),
      el('div', { style: 'flex:1;min-width:0' }, el('div', { class: 't', text: v.title }),
        el('div', { class: 'm', text: [fmtNum(v.views) + ' views', fmtDur(v.durationSec), Math.round(v.ageDays) + ' days old', extra].filter(Boolean).join(' | ') })),
      el('span', { class: 'badge', text: idxText(v) }));
  }
  const copyText = t => { try { navigator.clipboard.writeText(t).then(() => toast('Copied'), () => toast('Could not copy')); } catch (e) { toast('Could not copy'); } };
  function recCard(r, vmap) {
    return el('div', { class: 'card' },
      el('div', { style: 'font-weight:700', text: r.idea }),
      el('div', { class: 'sub', text: [r.format, r.topic, 'confidence: ' + r.confidence].filter(Boolean).join(' | ') }),
      r.hook && el('p', null, el('b', { text: 'Hook: ' }), r.hook),
      r.titles.length > 0 && el('div', null, r.titles.map(t => el('div', { class: 'row', style: 'margin:6px 0' }, el('div', { text: t }), el('button', { class: 'btn sec sm', style: 'flex:none', text: 'Copy', onclick: () => copyText(t) })))),
      el('p', { class: 'sub', text: 'Why: ' + r.reason }),
      r.evidenceVideoIds.length ? el('div', { class: 'list' }, el('div', { class: 'note', text: 'Based on these videos of yours:' }), r.evidenceVideoIds.map(id => vmap[id] && videoRow(vmap[id]))) : el('div', { class: 'note', text: 'No matching evidence in your videos. Treat as a guess.' }));
  }

  function viewChannel() {
    const out = [el('div', { class: 'top' }, el('div', null, el('button', { class: 'linkbtn', style: 'padding:0', text: '‹ Home', onclick: () => { S.view = 'home'; render(); } }), el('h1', { text: 'Channel Analyst' })),
      el('button', { class: 'btn sec sm', text: channelReady() ? 'Settings' : 'Set up', onclick: channelSetupSheet }))];
    if (!channelReady()) {
      out.push(el('div', { class: 'card' }, el('b', { text: 'Analyse your own channel' }),
        el('p', { class: 'sub', text: 'Connect your channel with a free YouTube API key. ClipPilot reads your public videos, compares them fairly (by upload age and length), finds what works for you, and suggests what to upload next with the evidence.' }),
        el('button', { class: 'btn full', text: 'Connect channel', onclick: channelSetupSheet })));
      return out;
    }
    ensureGIS();
    const ch = S.channel;
    out.push(el('div', { class: 'card' }, el('b', { text: ch ? ch.title : S.yt.input }),
      ch && el('div', { class: 'sub', text: [ch.handle, ch.subscribers != null ? fmtNum(ch.subscribers) + ' subscribers' : 'subscribers hidden', fmtNum(ch.videoCount) + ' videos', fmtNum(ch.totalViews) + ' views'].filter(Boolean).join(' | ') }),
      el('div', { class: 'sub', text: S.yt.lastSync ? 'Last synced ' + new Date(S.yt.lastSync).toLocaleString('en-IN') + '. It also syncs when you open the app, at most twice a day.' : 'Not synced yet.' }),
      S.sync.error && el('div', { class: 'note', style: 'color:var(--bad)', text: S.sync.error }),
      el('button', { class: 'btn sec full', style: 'margin-top:10px', disabled: S.sync.busy, text: S.sync.busy ? 'Syncing...' : 'Sync now', onclick: () => syncChannel(true) })));
    if (!S.videos.length) { if (!S.sync.busy && !S.sync.error) out.push(el('div', { class: 'card sub', text: 'No videos loaded yet.' })); return out; }

    const A = getAnalysis(), vmap = {}; A.videos.forEach(v => { vmap[v.id] = v; });
    out.push(el('div', { class: 'card sub', text: A.sample.analysed + ' public videos read. ' + A.sample.mature + ' are at least 14 days old and can be compared fairly; newer ones are listed but never judged.' + (A.sample.mature < 10 ? ' With fewer than 10, treat every pattern as weak.' : '') }));

    out.push(el('h2', { text: 'Best performers' }));
    out.push(el('div', { class: 'card list' }, A.top.length ? A.top.map(v => videoRow(v)) : el('div', { class: 'sub', style: 'padding:12px 4px', text: 'Needs more videos older than 14 days.' })));
    if (A.weakest.length) { out.push(el('h2', { text: 'Weakest performers' })); out.push(el('div', { class: 'card list' }, A.weakest.map(v => videoRow(v)))); }
    out.push(el('div', { class: 'note', text: '"1.0x typical" means the same views as videos of similar age and length. It corrects for older videos having had more time to collect views.' }));

    out.push(el('h2', { text: 'What seems to work' }));
    out.push(el('div', { class: 'card' },
      el('b', { text: 'Video length' }),
      A.formats.length ? A.formats.map(f => el('div', { class: 'kv' }, el('span', { text: f.bucket + ' (' + f.n + ' videos)' }), el('span', { text: fmtNum(f.medianViews) + ' median views, ' + (f.medianCrossIndex != null ? f.medianCrossIndex.toFixed(1) + 'x' : 'n/a') }))) : el('div', { class: 'sub', text: 'Needs at least 3 videos in a length group.' }),
      el('b', { style: 'display:block;margin-top:12px', text: 'Title style' }),
      A.titleFeatures.length ? A.titleFeatures.slice(0, 4).map(f => el('div', { class: 'kv' }, el('span', { text: 'Titles that ' + f.label }), el('span', { text: f.medianIndexWith.toFixed(1) + 'x vs ' + f.medianIndexWithout.toFixed(1) + 'x (' + f.nWith + ' vs ' + f.nWithout + ')' }))) : el('div', { class: 'sub', text: 'Not enough videos to compare title styles yet.' }),
      el('b', { style: 'display:block;margin-top:12px', text: 'Topics (words in titles and tags)' }),
      A.topicsStrong.length ? el('div', { class: 'sub', text: 'Stronger: ' + A.topicsStrong.map(t => t.word + ' (' + t.medianIndex.toFixed(1) + 'x, ' + t.n + ' videos)').join(', ') }) : el('div', { class: 'sub', text: 'No topic stands out yet.' }),
      A.topicsWeak.length > 0 && el('div', { class: 'sub', text: 'Weaker: ' + A.topicsWeak.map(t => t.word + ' (' + t.medianIndex.toFixed(1) + 'x, ' + t.n + ' videos)').join(', ') }),
      el('div', { class: 'note', text: 'These are patterns in your own past videos. They do not prove a future video will do the same.' })));

    out.push(el('h2', { text: 'Over time' }));
    out.push(el('div', { class: 'card' },
      el('div', { class: 'kv' }, el('span', { text: 'Uploads per week, newest first' }), el('span', { text: A.cadence.uploadsPerWeekNewestFirst.join(', ') })),
      el('div', { class: 'kv' }, el('span', { text: 'Typical gap between uploads' }), el('span', { text: A.cadence.medianGapDaysLast10 != null ? A.cadence.medianGapDaysLast10 + ' days' : 'n/a' })),
      A.momentum ? el('div', null, el('div', { class: 'kv' }, el('span', { text: 'Views gained in ' + A.momentum.days + ' days' }), el('span', { text: fmtNum(A.momentum.totalGain) })),
        A.momentum.top.map(g => el('div', { class: 'sub', text: '+' + fmtNum(g.gain) + '  ' + g.v.title.slice(0, 50) })))
        : el('div', { class: 'note', text: 'Growth since your last visit appears here once the app has synced on two different days.' }),
      A.monthly.length > 0 && el('div', { style: 'margin-top:8px' }, barChart(A.monthly.map(m => m.medianViews), A.monthly.map(m => m.month.slice(5)), { color: '#5b8cff', fmt: fmtNum }), el('div', { class: 'note', text: 'Median views of videos uploaded each month. Older months had longer to collect views.' }))));
    const recent = A.recent.filter(v => v.status !== 'mature');
    if (recent.length) { out.push(el('h2', { text: 'Recent uploads (too new to judge)' })); out.push(el('div', { class: 'card list' }, recent.map(v => videoRow(v)))); }

    out.push(el('h2', { text: 'Watch time and retention' }));
    if (A.retention) {
      out.push(el('div', { class: 'card list' }, el('div', { class: 'note', text: 'Average % of each video that people watched. From your own YouTube Analytics ' + new Date(S.analytics.t).toLocaleDateString('en-IN') + '.' }),
        el('b', { text: 'Held viewers best' }), A.retention.best.map(r => videoRow(r.v, Math.round(r.a.avgViewPct) + '% watched')),
        el('b', { style: 'display:block;margin-top:10px', text: 'Lost viewers soonest' }), A.retention.worst.map(r => videoRow(r.v, Math.round(r.a.avgViewPct) + '% watched'))));
    } else {
      out.push(el('div', { class: 'card' }, el('div', { class: 'sub', text: 'Not available. Watch time and audience retention are private to you, so YouTube only shares them if you sign in with the channel\'s Google account.' }),
        el('button', { class: 'btn sec full', style: 'margin-top:10px', text: 'Connect Google (optional)', onclick: connectGoogle })));
    }
    out.push(el('div', { class: 'card sub' }, el('b', { text: 'Not analysed yet' }), el('div', { text: 'Thumbnails, transcripts and opening hooks are not read in this version. Nothing is guessed about them.' })));

    out.push(el('h2', { text: 'Next video ideas' }));
    const rc = S.recs;
    out.push(el('div', { class: 'card' },
      rc ? el('div', { class: 'sub', text: 'Made ' + fmtDate(rc.date) + ' from ' + rc.videoCount + ' videos.' + (rc.newSince ? ' ' + rc.newSince + ' new video' + (rc.newSince > 1 ? 's' : '') + ' since, so these may be out of date.' : '') }) :
        el('div', { class: 'sub', text: 'Gemini reads the analysis above and suggests what to upload next. Each idea must cite your own videos as evidence.' }),
      el('button', { class: 'btn full', style: 'margin-top:10px', disabled: S.recsBusy, text: S.recsBusy ? 'Thinking...' : aiReady() ? (rc ? 'Update ideas' : 'Get next-video ideas') : 'Connect Gemini first', onclick: () => aiReady() ? generateRecs() : aiSetupSheet() })));
    if (rc) {
      out.push(el('div', { class: 'card sub', text: rc.data.summary }));
      if (rc.data.patterns.length) out.push(el('div', { class: 'card' }, el('b', { text: 'Patterns the AI noticed' }), rc.data.patterns.map(p => el('div', { class: 'sub', style: 'margin-top:6px', text: '- ' + p.finding + (p.evidenceVideoIds.length ? ' (' + p.evidenceVideoIds.map(id => vmap[id] ? vmap[id].title.slice(0, 28) : '').filter(Boolean).join(', ') + ')' : '') }))));
      rc.data.recommendations.forEach(r => out.push(recCard(r, vmap)));
      const notes = rc.data.caveats.concat(rc.data.droppedEvidence ? [rc.data.droppedEvidence + ' citation(s) did not match your videos and were removed.'] : []);
      if (notes.length) out.push(el('div', { class: 'card sub' }, notes.map(c => el('div', { text: '- ' + c }))));
    }
    out.push(el('div', { class: 'note', text: 'Ideas are suggestions based on past patterns. No idea can promise views or income.' }));
    return out;
  }

  function viewMore() {
    const s = S.settings, tot = CP.totals(S.clips), e = CP.earnings(S.txs, S.today), c = counts(), f = first();
    const st = CP.streaks(c, S.today, s.dailyMin, mode(), f), lv = CP.level(tot.uploaded);
    const ach = CP.achievements({ uploaded: tot.uploaded, lifetimeEarned: e.lifetime, bestStreak: st.best });
    const out = [el('div', { class: 'top' }, el('h1', { text: 'More' }))];
    const lvProg = lv.next ? (tot.uploaded - lv.base) / (lv.next - lv.base) * 100 : 100;
    out.push(el('div', { class: 'card' }, el('div', { class: 'sub', text: 'Level ' + lv.level }), el('div', { style: 'font-size:22px;font-weight:700', text: lv.name }),
      el('div', { class: 'bar' }, el('i', { style: 'width:' + lvProg + '%' })),
      el('div', { class: 'sub', text: lv.next ? (lv.next - tot.uploaded) + ' more uploads to reach ' + lv.nextName : 'Top level reached.' })));
    out.push(el('h2', { text: 'Achievements' }));
    ['Clips', 'Earnings', 'Consistency'].forEach(g => {
      const items = ach.filter(a => a.group === g), done = items.filter(a => a.done).length;
      out.push(el('div', { class: 'card' }, el('b', { text: g + '  ' + done + '/' + items.length }),
        items.map(a => el('div', { class: 'ach ' + (a.done ? 'done' : 'todo') }, el('div', { class: 'dot', text: a.done ? '✓' : '' }),
          el('div', null, el('div', { text: a.title }), !a.done && el('div', { class: 'm sub', text: Math.floor(a.have).toLocaleString('en-IN') + ' of ' + a.need.toLocaleString('en-IN') }))))));
    });

    out.push(el('h2', { text: 'Settings' }));
    const num = (label, key, min, max) => {
      const i = el('input', { type: 'number', inputmode: 'numeric', min, max, value: String(s[key]) });
      i.addEventListener('change', async () => {
        const v = Math.round(Number(i.value));
        if (!isFinite(v) || v < min || v > max) { i.value = s[key]; return toast('Use a number from ' + min + ' to ' + max); }
        const next = Object.assign({}, s, { [key]: v });
        if (next.dailyIdeal < next.dailyMin) { i.value = s[key]; return toast('Ideal must be at least the minimum'); }
        s[key] = v; await saveSettings(); toast('Saved'); checkNudge();
      });
      return field(label, i);
    };
    const txt = (label, key, max) => {
      const i = el('input', { type: 'text', maxlength: max, value: s[key] });
      i.addEventListener('change', async () => { s[key] = i.value.trim() || DEFAULTS[key]; i.value = s[key]; await saveSettings(); toast('Saved'); });
      return field(label, i);
    };
    const modeSel = el('select', null, el('option', { value: 'uploaded', text: 'Clips uploaded' }), el('option', { value: 'edited', text: 'Clips edited' }));
    modeSel.value = s.countMode; modeSel.addEventListener('change', async () => { s.countMode = modeSel.value; await saveSettings(); render(); });
    const nudgeSel = el('select', null, el('option', { value: 'on', text: 'On' }), el('option', { value: 'off', text: 'Off' }));
    nudgeSel.value = s.nudges ? 'on' : 'off'; nudgeSel.addEventListener('change', async () => { s.nudges = nudgeSel.value === 'on'; await saveSettings(); toast('Saved'); });
    out.push(el('div', { class: 'card' }, num('Daily minimum', 'dailyMin', 1, 50), num('Daily ideal', 'dailyIdeal', 1, 50), field('Daily target counts', modeSel),
      txt('Currency symbol', 'currency', 3), txt('Default platform', 'platform', 40)));
    const canNote = NATIVE && NATIVE.notificationsAllowed ? !!NATIVE.notificationsAllowed() : true;
    out.push(el('div', { class: 'card' }, el('b', { text: 'Reminders' }),
      field('Reminders', nudgeSel), num('Reminders per day (max)', 'nudgesPerDay', 1, 6),
      el('div', { class: 'note', text: NATIVE
        ? 'Reminders arrive as phone notifications even when ClipPilot is closed. They are spread between 11:00 and 20:00, stop when you reach your ideal target, and have a Snooze button. While the app is open they show on Home instead.'
        : 'Reminders are spaced at least 2 hours apart, stop when you reach the ideal target, and can be snoozed. They appear on the Home screen when you open the app. For reminders while the app is closed, use the Android app (android/BUILD-APK.txt).' }),
      NATIVE && !canNote && el('div', { class: 'note', style: 'color:var(--bad)', text: 'Notifications are turned off for ClipPilot, so reminders cannot appear. Turn them on in your phone settings.' }),
      NATIVE && !canNote && NATIVE.openNotificationSettings && el('button', { class: 'btn sec full', style: 'margin-top:10px', text: 'Open notification settings', onclick: () => NATIVE.openNotificationSettings() }),
      NATIVE && NATIVE.testReminder && el('button', { class: 'btn sec full', style: 'margin-top:10px', text: 'Send a test reminder', onclick: () => { NATIVE.testReminder(); toast('Test reminder sent. Check your notifications.'); } }),
      !NATIVE && window.Notification && Notification.permission === 'default' && el('button', { class: 'btn sec full', style: 'margin-top:10px', text: 'Allow notifications', onclick: async () => { await Notification.requestPermission(); render(); } }),
      !NATIVE && window.Notification && Notification.permission === 'granted' && el('div', { class: 'note', text: 'Notifications allowed.' }),
      !NATIVE && window.Notification && Notification.permission === 'denied' && el('div', { class: 'note', text: 'Notifications are blocked in your browser settings.' })));

    out.push(el('h2', { text: 'Backup' }));
    const fileIn = el('input', { type: 'file', accept: '.json,application/json', onchange: ev => importFile(ev.target.files[0]) });
    out.push(el('div', { class: 'card' }, el('div', { class: 'sub', text: 'Your data lives only on this phone. Export a backup now and then. Last backup: ' + (S.lastBackup ? new Date(S.lastBackup).toLocaleString('en-IN') : 'never') + '.' }),
      el('div', { class: 'row', style: 'margin-top:10px' },
        el('button', { class: 'btn', text: 'Export backup', onclick: exportBackup }),
        el('button', { class: 'btn sec', text: 'Restore backup', onclick: () => fileIn.click() })), fileIn,
      !S.storageOk && el('div', { class: 'note', style: 'color:var(--bad)', text: 'Browser storage is unavailable, so data is kept in memory only and will be lost when you close the app. Export a backup.' }),
      el('button', { class: 'btn danger full', style: 'margin-top:10px', text: 'Delete all data', onclick: () => confirmSheet('Delete everything?', 'All clips, payments and settings will be erased from this phone. Export a backup first if you might want them back.', 'Delete all', async () => { await replaceAll([], [], Object.assign({}, DEFAULTS), [], []); await wipeChannel(); S.nudge = { day: '', shown: 0, last: 0, snoozeUntil: 0, active: null }; await saveNudge(); S.chat = []; S.ai = { mode: 'direct', url: '', token: '', key: '', model: '', consent: false }; await saveChat(); await saveAI(); render(); toast('All data deleted'); }) })));

    out.push(el('h2', { text: 'Connections' }));
    out.push(el('div', { class: 'card list' },
      el('div', { class: 'item', onclick: aiSetupSheet }, el('div', null, el('div', { class: 't', text: 'Gemini AI' }), el('div', { class: 'm', text: aiReady() ? (S.ai.mode === 'worker' ? 'Connected through your Worker' : 'Connected, key stored on this phone') : 'Not connected' }))),
      el('div', { class: 'item', onclick: channelSetupSheet }, el('div', null, el('div', { class: 't', text: 'YouTube channel' }), el('div', { class: 'm', text: channelReady() ? (S.channel ? S.channel.title : S.yt.input) : 'Not connected' })))));
    out.push(el('h2', { text: 'Home-screen widget' }));
    out.push(el('div', { class: 'card sub' }, el('div', { text: NATIVE ? 'Long-press the home screen, tap Widgets, and add "ClipPilot today". Its + buttons work even when this app is closed; the taps are added to your records the next time you open ClipPilot.' : 'The widget and reminders while the app is closed come with the Android app (see android/BUILD-APK.txt). They are not available in the browser version.' })));
    return out;
  }

  /* ---------------- backup ---------------- */
  function exportBackup() {
    const b = CP.makeBackup(S.clips, S.txs, S.settings, S.notes, S.reports), text = JSON.stringify(b, null, 1), name = 'clippilot-backup-' + S.today + '.json';
    if (NATIVE && NATIVE.saveFile) {
      let ok = false; try { ok = NATIVE.saveFile(name, 'application/json', text); } catch (e) { ok = false; }
      if (!ok) return toast('Could not save the backup file');
    } else {
      const url = URL.createObjectURL(new Blob([text], { type: 'application/json' }));
      const a = el('a', { href: url, download: name });
      document.body.appendChild(a); a.click(); a.remove(); setTimeout(() => URL.revokeObjectURL(url), 5000);
    }
    S.lastBackup = Date.now(); kvSet('lastBackup', S.lastBackup); toast('Backup saved to Downloads'); render();
  }
  function importFile(file) {
    if (!file) return;
    const rd = new FileReader();
    rd.onerror = () => toast('Could not read that file');
    rd.onload = () => {
      let b; try { b = JSON.parse(rd.result); } catch (e) { return toast('That file is not valid JSON'); }
      const err = CP.validateBackup(b); if (err) return toast(err);
      confirmSheet('Restore this backup?', 'The file has ' + b.clips.length + ' clips and ' + b.txs.length + ' payments (exported ' + String(b.exportedAt || '').slice(0, 10) + '). This replaces the ' + S.clips.length + ' clips and ' + S.txs.length + ' payments on this phone.', 'Replace',
        async () => {
          const strip = o => { const x = Object.assign({}, o); delete x.id; return x; };
          try { await replaceAll(b.clips.map(strip), b.txs.map(strip), b.settings, b.notes || [], b.reports || []); render(); toast('Backup restored'); } catch (e) { fail(e); }
        });
    };
    rd.readAsText(file);
  }

  /* ---------------- Android shell bridge (home-screen widget) ---------------- */
  // Only present inside the ClipPilot Android app. In a normal browser everything below is skipped.
  const NATIVE = window.ClipPilotNative && typeof window.ClipPilotNative.push === 'function' ? window.ClipPilotNative : null;
  let _nk = '', _applying = false;
  // Tell the widget how today looks. Skipped when nothing the widget shows has changed.
  function pushNative() {
    if (!NATIVE) return;
    const s = S.settings, key = S.rev + '|' + S.today + '|' + s.dailyMin + '|' + s.dailyIdeal + '|' + s.countMode + '|' + s.nudges + '|' + s.nudgesPerDay;
    if (key === _nk) return; _nk = key;
    try {
      const cc = counts()[S.today] || { edited: 0, uploaded: 0 }, st = CP.streaks(counts(), S.today, s.dailyMin, mode(), first());
      NATIVE.push(JSON.stringify({
        day: S.today, edited: cc.edited, uploaded: cc.uploaded, queue: S.clips.filter(c => c.editedDate && !c.uploadedDate).length,
        min: s.dailyMin, ideal: s.dailyIdeal, mode: s.countMode, streak: st.current,
        remind: !!s.nudges, perDay: s.nudgesPerDay
      }));
    } catch (e) { /* the widget is optional; never break the app */ }
  }
  // Widget taps made while the app was closed are waiting natively. Apply each one to the day it was tapped, then acknowledge it.
  async function applyPending() {
    if (!NATIVE || !NATIVE.getPending || _applying) return;
    _applying = true;
    try {
      for (let round = 0; round < 3; round++) {
        let list; try { list = JSON.parse(NATIVE.getPending() || '[]'); } catch (e) { break; }
        if (!Array.isArray(list) || !list.length) break;
        list.sort((a, b) => a.id - b.id);
        for (const a of list) {
          const day = CP.isKey(a.day) ? a.day : S.today;
          if (a.type === 'edited') await addEdited(day); else if (a.type === 'uploaded') await addUploaded(day);
          NATIVE.ack(a.id);
        }
        _nk = ''; render();
      }
    } catch (e) { console.error(e); } finally { _applying = false; }
  }
  window.__cpResume = () => { tick(); };
  // Android back button: close an open sheet, else go back to Home, else tell the app it may leave.
  window.__cpBack = () => {
    const sh = document.querySelector('.sheet-bg');
    if (sh) { sh.remove(); return true; }
    if (S.view !== 'home') { S.view = 'home'; render(); window.scrollTo(0, 0); return true; }
    return false;
  };

  /* ---------------- shell ---------------- */
  const TABS = [
    ['home', 'Home', '<path d="M3 11l9-8 9 8v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z"/>'],
    ['clips', 'Clips', '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M8 4v16M16 4v16M3 9h5M3 15h5M16 9h5M16 15h5"/>'],
    ['earn', 'Earnings', '<circle cx="12" cy="12" r="9"/><path d="M9 8h6M9 12h6M10 8c4 0 4 5 0 5l4 3"/>'],
    ['stats', 'Stats', '<path d="M4 20V10M10 20V4M16 20v-8M22 20H2"/>'],
    ['ai', 'AI', '<path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"/><path d="M19 16l.7 1.8 1.8.7-1.8.7L19 21l-.7-1.8-1.8-.7 1.8-.7z"/>'],
    ['more', 'More', '<circle cx="5" cy="12" r="1.5"/><circle cx="12" cy="12" r="1.5"/><circle cx="19" cy="12" r="1.5"/>']
  ];
  const VIEWS = { home: viewHome, clips: viewClips, earn: viewEarn, stats: viewStats, ai: viewAI, channel: viewChannel, more: viewMore };
  function render() {
    const y = window.scrollY, v = document.getElementById('view');
    v.textContent = ''; add(v, VIEWS[S.view]());
    const nav = document.getElementById('nav'); nav.textContent = '';
    TABS.forEach(([k, l, icon]) => {
      const b = el('button', { class: S.view === k ? 'on' : '', 'aria-label': l, onclick: () => { if (S.view !== k) { S.view = k; render(); window.scrollTo(0, 0); } } });
      b.innerHTML = '<svg viewBox="0 0 24 24">' + icon + '</svg>'; b.appendChild(document.createTextNode(l)); nav.appendChild(b);
    });
    window.scrollTo(0, y);
    pushNative();
  }

  function tick() {
    applyPending();
    const k = CP.dateKey(new Date());
    if (k !== S.today) { S.today = k; S.calMonth = CP.monthKey(k); S.calSel = null; S.reportTried = false; checkNudge(); render(); autoTasks(); return; }
    const had = S.nudge.active; checkNudge(); if (S.nudge.active !== had && S.view === 'home') render();
  }

  // Startup reads: one transaction for what the first screen needs. Channel data (videos, snapshots, ideas) loads after the first paint.
  const CORE_KEYS = ['settings', 'nudge', 'lastBackup', 'ai', 'reports', 'yt', 'channel', 'chat', 'notes'], LATE_KEYS = ['snaps', 'recs', 'analytics'];
  function readMany(spec) {
    return new Promise((res, rej) => {
      const t = db.transaction(spec.stores, 'readonly'), out = { kv: [] };
      spec.all.forEach(n => { const r = t.objectStore(n).getAll(); r.onsuccess = () => { out[n] = r.result; }; });
      spec.keys.forEach(k => { const r = t.objectStore('kv').get(k); r.onsuccess = () => { if (r.result) out.kv.push(r.result); }; });
      t.oncomplete = () => res(out); t.onerror = t.onabort = () => rej(t.error);
    });
  }
  function applyKV(rows) {
    rows.forEach(r => {
      if (r.key === 'settings') S.settings = Object.assign({}, DEFAULTS, r.value);
      if (r.key === 'nudge') S.nudge = Object.assign(S.nudge, r.value);
      if (r.key === 'lastBackup') S.lastBackup = r.value;
      if (r.key === 'ai') { S.ai = Object.assign(S.ai, r.value); if (r.value && !r.value.mode && r.value.url && r.value.token && !r.value.key) S.ai.mode = 'worker'; }
      if (r.key === 'reports') S.reports = r.value || [];
      if (r.key === 'yt') S.yt = Object.assign(S.yt, r.value);
      if (r.key === 'channel') S.channel = r.value;
      if (r.key === 'snaps') S.snaps = r.value || [];
      if (r.key === 'recs') S.recs = r.value;
      if (r.key === 'analytics' && r.value) S.analytics = r.value;
      if (r.key === 'chat') S.chat = (r.value || []).filter(m => m && typeof m.text === 'string');
      if (r.key === 'notes') S.notes = r.value || [];
    });
  }
  let lateP = Promise.resolve();
  const lateReady = () => lateP;
  function loadLate() {
    if (!db) return Promise.resolve();
    return readMany({ stores: ['videos', 'kv'], all: ['videos'], keys: LATE_KEYS }).then(o => {
      S.videos = o.videos || []; applyKV(o.kv); S.rev++;
      if (S.view === 'home' || S.view === 'channel') render();
    }).catch(fail);
  }

  async function init() {
    try { db = await openDB(); } catch (e) { db = null; S.storageOk = false; }
    if (db) {
      try {
        const o = await readMany({ stores: ['clips', 'txs', 'kv'], all: ['clips', 'txs'], keys: CORE_KEYS });
        S.clips = o.clips; S.txs = o.txs; applyKV(o.kv);
      } catch (e) { fail(e); }
      if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});
    }
    S.today = CP.dateKey(new Date()); S.calMonth = CP.monthKey(S.today); S.rev++;
    checkNudge(); render(); applyPending();
    lateP = loadLate();
    setTimeout(autoTasks, 1500);
    setInterval(tick, 20000);
    document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') tick(); });
    if (!NATIVE && 'serviceWorker' in navigator && (location.protocol === 'https:' || location.hostname === 'localhost')) {
      const had = !!navigator.serviceWorker.controller;
      navigator.serviceWorker.addEventListener('controllerchange', () => { if (had) updateToast(); });
      navigator.serviceWorker.register('sw.js').catch(() => {});
    }
  }
  function updateToast() {
    document.querySelectorAll('.toast').forEach(t => t.remove());
    document.body.appendChild(el('div', { class: 'toast' }, 'A new version is ready. ', el('button', { class: 'linkbtn', style: 'color:#0a0e16;font-weight:700', text: 'Reload', onclick: () => location.reload() })));
  }
  // Runs when the app opens or a new day starts: refresh the channel (at most twice a day) and write the weekly report when due.
  async function autoTasks() {
    try {
      if (channelReady() && navigator.onLine && Date.now() - S.yt.lastSync > 12 * 3600e3) await syncChannel(false);
      if (!S.reportTried && reportDue() && S.ai.consent && navigator.onLine) { S.reportTried = true; await generateReport(false); }
    } catch (e) { /* silent: manual buttons still work */ }
  }
  init();
})();
