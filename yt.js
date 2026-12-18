/* ClipPilot YouTube client. Official YouTube Data API v3 (public data, API key) and the optional
   YouTube Analytics API (watch time, only with the owner's Google sign-in). No DOM, no storage. */
(function (root) {
  'use strict';
  var YT = {};
  var API = 'https://www.googleapis.com/youtube/v3/';

  /* "@handle", youtube.com/@handle, youtube.com/channel/UC..., /user/name, /c/name, or a bare UC id */
  YT.parseChannelInput = function (raw) {
    var s = String(raw || '').trim();
    if (!s) return { type: 'bad' };
    var m;
    if ((m = s.match(/^(UC[\w-]{22})$/))) return { type: 'id', value: m[1] };
    if ((m = s.match(/youtube\.com\/channel\/(UC[\w-]{22})/i))) return { type: 'id', value: m[1] };
    if ((m = s.match(/youtube\.com\/(@[^\/?#\s]+)/i))) return { type: 'handle', value: decodeURIComponent(m[1]) };
    if ((m = s.match(/youtube\.com\/user\/([^\/?#\s]+)/i))) return { type: 'user', value: m[1] };
    if ((m = s.match(/youtube\.com\/c\/([^\/?#\s]+)/i))) return { type: 'custom', value: decodeURIComponent(m[1]) };
    if ((m = s.match(/^@([\w.\-\u00C0-\uFFFF]+)$/))) return { type: 'handle', value: '@' + m[1] };
    if (/^[\w.\-]{3,30}$/.test(s) && !/\s/.test(s)) return { type: 'handle', value: '@' + s };
    return { type: 'bad' };
  };

  YT.parseDuration = function (iso) {
    var m = /^P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(String(iso || ''));
    if (!m) return 0;
    return (+m[1] || 0) * 86400 + (+m[2] || 0) * 3600 + (+m[3] || 0) * 60 + (+m[4] || 0);
  };

  YT.explain = function (status, data) {
    var e = (data && data.error) || {}, reason = (e.errors && e.errors[0] && e.errors[0].reason) || (e.details && e.details[0] && e.details[0].reason) || '';
    var msg = String(e.message || '').slice(0, 200);
    if (reason === 'quotaExceeded' || reason === 'rateLimitExceeded') return 'The free YouTube quota for today is used up. Try again tomorrow.';
    if (reason === 'keyInvalid' || reason === 'API_KEY_INVALID' || /API key not valid/i.test(msg)) return 'YouTube says the API key is not valid. Check it was copied fully.';
    if (reason === 'accessNotConfigured' || reason === 'SERVICE_DISABLED' || /has not been used|is disabled/i.test(msg)) return 'Turn on "YouTube Data API v3" for the Google Cloud project that owns this key.';
    if (status === 403) return 'YouTube refused this key (403). If you restricted the key, allow the YouTube Data API v3 and this app\'s web address.';
    if (status === 404) return 'YouTube could not find that.';
    return 'YouTube returned an error (' + status + ').' + (msg ? ' ' + msg : '');
  };

  YT.client = function (key, fetchFn) {
    var f = fetchFn || function () { return root.fetch.apply(root, arguments); };
    function get(path, params) {
      var q = Object.keys(params).map(function (k) { return encodeURIComponent(k) + '=' + encodeURIComponent(params[k]); }).join('&');
      return f(API + path + '?' + q + '&key=' + encodeURIComponent(key)).then(function (r) {
        return r.json().catch(function () { return {}; }).then(function (data) {
          if (!r.ok) throw new Error(YT.explain(r.status, data));
          return data;
        });
      });
    }
    var C = {};
    C.resolveChannel = function (input) {
      var p = YT.parseChannelInput(input);
      if (p.type === 'bad') return Promise.reject(new Error('Enter a channel link, an @handle or a channel ID (starts with UC).'));
      var part = 'snippet,statistics,contentDetails', go;
      if (p.type === 'id') go = get('channels', { part: part, id: p.value });
      else if (p.type === 'handle') go = get('channels', { part: part, forHandle: p.value });
      else if (p.type === 'user') go = get('channels', { part: part, forUsername: p.value });
      else go = get('search', { part: 'snippet', type: 'channel', q: p.value, maxResults: 1 }).then(function (d) {
        var id = d.items && d.items[0] && d.items[0].snippet && d.items[0].snippet.channelId;
        if (!id) return { items: [] }; return get('channels', { part: part, id: id });
      });
      return go.then(function (d) {
        var c = d.items && d.items[0];
        if (!c) throw new Error('No channel found for that input. Try the full channel link.');
        var st = c.statistics || {};
        return {
          id: c.id, title: c.snippet.title, handle: c.snippet.customUrl || '', publishedAt: c.snippet.publishedAt,
          uploads: c.contentDetails && c.contentDetails.relatedPlaylists && c.contentDetails.relatedPlaylists.uploads,
          subscribers: st.hiddenSubscriberCount ? null : (st.subscriberCount != null ? +st.subscriberCount : null),
          totalViews: st.viewCount != null ? +st.viewCount : null, videoCount: st.videoCount != null ? +st.videoCount : null
        };
      });
    };
    C.listUploadIds = function (playlistId, max) {
      var ids = [];
      function page(token) {
        var p = { part: 'contentDetails', playlistId: playlistId, maxResults: 50 }; if (token) p.pageToken = token;
        return get('playlistItems', p).then(function (d) {
          (d.items || []).forEach(function (it) { if (it.contentDetails && it.contentDetails.videoId) ids.push(it.contentDetails.videoId); });
          if (d.nextPageToken && ids.length < max) return page(d.nextPageToken);
          return ids.slice(0, max);
        });
      }
      return page(null);
    };
    C.getVideos = function (ids) {
      var chunks = []; for (var i = 0; i < ids.length; i += 50) chunks.push(ids.slice(i, i + 50));
      var out = [];
      return chunks.reduce(function (p, ch) {
        return p.then(function () {
          return get('videos', { part: 'snippet,contentDetails,statistics', id: ch.join(',') }).then(function (d) {
            (d.items || []).forEach(function (v) { out.push(YT.normalizeVideo(v)); });
          });
        });
      }, Promise.resolve()).then(function () { return out; });
    };
    C.sync = function (input, max) {
      return C.resolveChannel(input).then(function (ch) {
        if (!ch.uploads) throw new Error('This channel has no uploads playlist.');
        return C.listUploadIds(ch.uploads, max || 500).then(C.getVideos).then(function (videos) { return { channel: ch, videos: videos }; });
      });
    };
    return C;
  };

  YT.normalizeVideo = function (v) {
    var s = v.snippet || {}, st = v.statistics || {}, cd = v.contentDetails || {};
    var th = s.thumbnails || {}, t = th.medium || th.default || {};
    var num = function (x) { return x == null ? null : +x; };
    return {
      id: v.id, title: s.title || '', description: String(s.description || '').slice(0, 400), publishedAt: s.publishedAt,
      durationSec: YT.parseDuration(cd.duration), views: num(st.viewCount) || 0, likes: num(st.likeCount), comments: num(st.commentCount),
      tags: Array.isArray(s.tags) ? s.tags.slice(0, 20) : [], categoryId: s.categoryId || '', thumb: t.url || '', live: s.liveBroadcastContent || 'none'
    };
  };

  /* ---- Analytics API (needs the owner's Google sign-in; token stays in memory only) ---- */
  YT.analyticsUrl = function (startDate, endDate) {
    return 'https://youtubeanalytics.googleapis.com/v2/reports?ids=channel%3D%3DMINE&startDate=' + startDate + '&endDate=' + endDate +
      '&dimensions=video&metrics=views,estimatedMinutesWatched,averageViewDuration,averageViewPercentage,subscribersGained&sort=-views&maxResults=200';
  };
  YT.parseAnalytics = function (resp) {
    var map = {}, heads = ((resp && resp.columnHeaders) || []).map(function (h) { return h.name; });
    ((resp && resp.rows) || []).forEach(function (r) {
      var o = {}; heads.forEach(function (h, i) { o[h] = r[i]; });
      map[o.video] = { views: o.views, watchMinutes: o.estimatedMinutesWatched, avgViewSec: o.averageViewDuration, avgViewPct: o.averageViewPercentage, subsGained: o.subscribersGained };
    });
    return map;
  };
  YT.fetchAnalytics = function (token, startDate, endDate, fetchFn) {
    var f = fetchFn || function () { return root.fetch.apply(root, arguments); };
    return f(YT.analyticsUrl(startDate, endDate), { headers: { Authorization: 'Bearer ' + token } }).then(function (r) {
      return r.json().catch(function () { return {}; }).then(function (d) {
        if (!r.ok) throw new Error(r.status === 401 ? 'Google sign-in expired. Connect again.' : r.status === 403 ? 'This Google account cannot read analytics for that channel, or the YouTube Analytics API is not enabled.' : 'YouTube Analytics error (' + r.status + ').');
        return YT.parseAnalytics(d);
      });
    });
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = YT; else root.YT = YT;
})(typeof globalThis !== 'undefined' ? globalThis : typeof self !== 'undefined' ? self : this);
