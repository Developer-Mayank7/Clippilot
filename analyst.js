/* ClipPilot channel analysis. Pure functions over the user's own video list.
   Main idea: never compare raw views of a 3-year-old video with last week's video.
   Each mature video gets an "index": its views divided by the median views of the videos uploaded
   around the same time (same length group when there are enough). 1.0 is typical for that channel. */
(function (root) {
  'use strict';
  var AN = {}, DAY = 864e5;

  var med = function (a) {
    if (!a.length) return null;
    var s = a.slice().sort(function (x, y) { return x - y; }), m = s.length >> 1;
    return s.length % 2 ? s[m] : (s[m - 1] + s[m]) / 2;
  };
  var r2 = function (x) { return x == null ? null : Math.round(x * 100) / 100; };
  AN.median = med;
  AN.bucket = function (sec) { return sec <= 60 ? 'up to 1 min' : sec <= 180 ? '1-3 min' : sec <= 600 ? '3-10 min' : sec <= 1800 ? '10-30 min' : '30+ min'; };
  AN.MIN_MATURE_AGE = 14; AN.TOO_NEW_AGE = 7;

  var STOP = {};
  ('the a an and or of in to is it for on with my i you your me we this that these those how what why when who from at by be are was were as vs ep part new full video videos shorts short official ' +
   'not no yes all so do did does can will just get got one more most very than then them they he she his her its our out up down into over about after before best top ' +
   'ka ki ke ko se me mein hai ho na hi bhi ye wo aur').split(' ').forEach(function (w) { STOP[w] = 1; });
  AN.tokens = function (text) {
    var seen = {}, out = [];
    String(text || '').toLowerCase().replace(/#/g, ' ').split(/[^a-z0-9\u00C0-\uFFFF]+/).forEach(function (w) {
      if (w.length >= 3 && !STOP[w] && !/^\d+$/.test(w) && !seen[w]) { seen[w] = 1; out.push(w); }
    });
    return out;
  };

  var FEATURES = [
    ['number', 'have a number', function (t) { return /\d/.test(t); }],
    ['question', 'ask a question', function (t) { return /\?/.test(t); }],
    ['exclaim', 'have "!"', function (t) { return /!/.test(t); }],
    ['caps', 'have an ALL CAPS word', function (t) { return /\b[A-Z]{3,}\b/.test(t); }],
    ['emoji', 'have an emoji', function (t) { try { return /\p{Extended_Pictographic}/u.test(t); } catch (e) { return false; } }],
    ['brackets', 'use ( ) or [ ]', function (t) { return /[(\[]/.test(t); }],
    ['hashtag', 'have a #hashtag', function (t) { return /#/.test(t); }],
    ['short', 'are short (40 characters or fewer)', function (t) { return t.length <= 40; }],
    ['long', 'are long (over 70 characters)', function (t) { return t.length > 70; }]
  ];

  AN.analyze = function (videos, now, opts) {
    opts = opts || {};
    var vs = videos.filter(function (v) { return !v.live || v.live === 'none'; }).map(function (v) {
      var age = Math.max(0.04, (now - Date.parse(v.publishedAt)) / DAY);
      return Object.assign({}, v, {
        ageDays: age, bucket: AN.bucket(v.durationSec), status: age < AN.TOO_NEW_AGE ? 'tooNew' : age < AN.MIN_MATURE_AGE ? 'early' : 'mature',
        index: null, crossIndex: null
      });
    });
    var mature = vs.filter(function (v) { return v.status === 'mature'; });
    var A = { videos: vs, mature: mature, sample: { analysed: vs.length, mature: mature.length, tooNewOrEarly: vs.length - mature.length } };

    function nearestMedian(v, pool) {
      var peers = pool.filter(function (p) { return p.id !== v.id; });
      if (peers.length < 3) return null;
      var la = Math.log(v.ageDays);
      peers.sort(function (a, b) { return Math.abs(Math.log(a.ageDays) - la) - Math.abs(Math.log(b.ageDays) - la); });
      return med(peers.slice(0, 7).map(function (p) { return p.views; }));
    }
    mature.forEach(function (v) {
      var same = mature.filter(function (p) { return p.bucket === v.bucket; });
      var base = nearestMedian(v, same.length - 1 >= 5 ? same : mature), cross = nearestMedian(v, mature);
      v.index = base > 0 ? v.views / base : null; v.crossIndex = cross > 0 ? v.views / cross : null;
    });
    var ranked = mature.filter(function (v) { return v.index != null; }).sort(function (a, b) { return b.index - a.index; });
    A.rankedCount = ranked.length;
    A.top = ranked.slice(0, 5);
    A.weakest = ranked.length >= 6 ? ranked.slice(-5).reverse() : [];

    // formats (length groups), compared across the whole channel
    var fm = {};
    mature.forEach(function (v) { (fm[v.bucket] = fm[v.bucket] || []).push(v); });
    A.formats = Object.keys(fm).map(function (b) {
      var g = fm[b];
      return { bucket: b, n: g.length, medianViews: Math.round(med(g.map(function (v) { return v.views; }))), medianCrossIndex: r2(med(g.filter(function (v) { return v.crossIndex != null; }).map(function (v) { return v.crossIndex; }))) };
    }).filter(function (f) { return f.n >= 3; }).sort(function (a, b) { return (b.medianCrossIndex || 0) - (a.medianCrossIndex || 0); });

    // title features: compare groups, only when both sides have at least 4 videos
    A.titleFeatures = [];
    FEATURES.forEach(function (f) {
      var w = ranked.filter(function (v) { return f[2](v.title); }), wo = ranked.filter(function (v) { return !f[2](v.title); });
      if (w.length < 4 || wo.length < 4) return;
      var a = med(w.map(function (v) { return v.index; })), b = med(wo.map(function (v) { return v.index; }));
      if (!(a > 0 && b > 0)) return;
      A.titleFeatures.push({ feature: f[0], label: f[1], nWith: w.length, nWithout: wo.length, medianIndexWith: r2(a), medianIndexWithout: r2(b), ratio: r2(a / b) });
    });
    A.titleFeatures.sort(function (a, b) { return Math.abs(Math.log(b.ratio)) - Math.abs(Math.log(a.ratio)); });

    // topics: words in titles and tags that show up in at least 3 ranked videos
    var kw = {};
    ranked.forEach(function (v) { AN.tokens(v.title + ' ' + (v.tags || []).join(' ')).forEach(function (w) { (kw[w] = kw[w] || []).push(v); }); });
    var topics = Object.keys(kw).filter(function (w) { return kw[w].length >= 3; }).map(function (w) {
      return { word: w, n: kw[w].length, medianIndex: r2(med(kw[w].map(function (v) { return v.index; }))), ids: kw[w].slice(0, 4).map(function (v) { return v.id; }) };
    });
    topics.sort(function (a, b) { return b.medianIndex - a.medianIndex || b.n - a.n; });
    A.topicsStrong = topics.filter(function (t) { return t.medianIndex >= 1.15; }).slice(0, 6);
    A.topicsWeak = topics.filter(function (t) { return t.medianIndex <= 0.85; }).slice(-4).reverse();

    // cadence and months
    var byTime = vs.slice().sort(function (a, b) { return Date.parse(b.publishedAt) - Date.parse(a.publishedAt); });
    var perWeek = [0, 0, 0, 0, 0, 0, 0, 0]; byTime.forEach(function (v) { var w = Math.floor(v.ageDays / 7); if (w < 8) perWeek[w]++; });
    var gaps = []; for (var i = 0; i < Math.min(byTime.length - 1, 10); i++) gaps.push((Date.parse(byTime[i].publishedAt) - Date.parse(byTime[i + 1].publishedAt)) / DAY);
    A.cadence = { uploadsPerWeekNewestFirst: perWeek, medianGapDaysLast10: gaps.length ? r2(med(gaps)) : null };
    var months = {}; vs.forEach(function (v) { var k = v.publishedAt.slice(0, 7); (months[k] = months[k] || []).push(v); });
    A.monthly = Object.keys(months).sort().slice(-8).map(function (k) { return { month: k, uploads: months[k].length, medianViews: Math.round(med(months[k].map(function (v) { return v.views; }))) }; });
    A.recent = byTime.slice(0, 8);

    // momentum from stored snapshots of real view counts (needs 2+ syncs)
    var snaps = (opts.snapshots || []).filter(function (s) { return s && s.v; }).sort(function (a, b) { return a.t - b.t; });
    A.momentum = null;
    if (snaps.length >= 2) {
      var last = snaps[snaps.length - 1], first = snaps.filter(function (s) { return last.t - s.t >= 20 * 3600e3; })[0] || null;
      if (first && first !== last) {
        var gains = vs.filter(function (v) { return last.v[v.id] != null && first.v[v.id] != null; }).map(function (v) { return { v: v, gain: last.v[v.id] - first.v[v.id] }; })
          .sort(function (a, b) { return b.gain - a.gain; });
        A.momentum = { days: r2((last.t - first.t) / DAY), totalGain: gains.reduce(function (a, g) { return a + g.gain; }, 0), top: gains.slice(0, 5).filter(function (g) { return g.gain > 0; }) };
      }
    }

    // retention and watch time, only when the owner signed in
    A.retention = null;
    if (opts.analytics) {
      var rows = mature.filter(function (v) { return opts.analytics[v.id] && opts.analytics[v.id].avgViewPct != null; }).map(function (v) { return { v: v, a: opts.analytics[v.id] }; });
      if (rows.length >= 6) {
        rows.sort(function (x, y) { return y.a.avgViewPct - x.a.avgViewPct; });
        A.retention = { n: rows.length, best: rows.slice(0, 5), worst: rows.slice(-5).reverse() };
      }
    }
    return A;
  };

  var slimV = function (v, an) {
    var o = { id: v.id, title: String(v.title).slice(0, 90), views: v.views, likes: v.likes, comments: v.comments, durationSec: v.durationSec, ageDays: Math.round(v.ageDays), publishedOn: v.publishedAt.slice(0, 10), status: v.status };
    if (v.index != null) o.index = r2(v.index); if (v.crossIndex != null) o.crossIndex = r2(v.crossIndex);
    if (an) { o.avgViewPercent = r2(an.avgViewPct); o.watchMinutes = Math.round(an.watchMinutes); }
    return o;
  };
  /* The only thing sent to Gemini for recommendations: public video titles and counts, no account details. */
  AN.summary = function (A, channel, extra) {
    extra = extra || {};
    var s = {
      channel: { title: channel && channel.title, subscribers: channel ? channel.subscribers : null, totalViews: channel ? channel.totalViews : null, publicVideos: channel ? channel.videoCount : null },
      sample: A.sample, note: 'index = views vs the median of similar-age, similar-length videos; 1.0 is typical.',
      formats: A.formats, topVideos: A.top.map(function (v) { return slimV(v); }), weakestVideos: A.weakest.map(function (v) { return slimV(v); }),
      titleFeatureDifferences: A.titleFeatures.slice(0, 5), strongerTopics: A.topicsStrong, weakerTopics: A.topicsWeak,
      cadence: A.cadence, monthly: A.monthly, recentUploadsTooNewToJudge: A.recent.filter(function (v) { return v.status !== 'mature'; }).map(function (v) { return slimV(v); }),
      momentumSinceLastSync: A.momentum && { days: A.momentum.days, totalViewsGained: A.momentum.totalGain, topGains: A.momentum.top.map(function (g) { return { id: g.v.id, title: String(g.v.title).slice(0, 90), gained: g.gain }; }) },
      audienceRetention: A.retention ? { available: true, videosCovered: A.retention.n, bestAvgViewPercent: A.retention.best.map(function (r) { return slimV(r.v, r.a); }), worstAvgViewPercent: A.retention.worst.map(function (r) { return slimV(r.v, r.a); }) } : { available: false },
      notAnalysed: ['thumbnails', 'transcripts and opening hooks'].concat(A.retention ? [] : ['watch time and audience retention (owner sign-in not connected)']),
      previousRecommendationIdeas: extra.previousIdeas || []
    };
    if (A.sample.mature < 10) s.warning = 'Fewer than 10 mature videos: treat every pattern as weak.';
    return s;
  };
  AN.knownIds = function (A) { return A.videos.map(function (v) { return v.id; }); };

  if (typeof module !== 'undefined' && module.exports) module.exports = AN; else root.AN = AN;
})(typeof globalThis !== 'undefined' ? globalThis : typeof self !== 'undefined' ? self : this);
