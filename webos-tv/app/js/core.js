(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  root.PedroflixCore = api;
}(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  var TYPES = { LIVE: "LIVE", MOVIE: "MOVIE", SERIES: "SERIES", EPISODE: "EPISODE" };

  function normalize(value) {
    var text = String(value || "");
    if (text.normalize) text = text.normalize("NFD").replace(/[\u0300-\u036f]/g, "");
    return text.toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
  }

  function hash(value) {
    var h = 2166136261;
    var text = String(value || "");
    for (var i = 0; i < text.length; i += 1) {
      h ^= text.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    return (h >>> 0).toString(16).padStart(8, "0");
  }

  function escapeHtml(value) {
    return String(value == null ? "" : value)
      .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;").replace(/'/g, "&#039;");
  }

  function safeUrl(value) {
    var raw = String(value || "").trim();
    if (!/^https?:\/\//i.test(raw)) return "";
    return raw.replace(/[\u0000-\u001f\u007f]/g, "");
  }

  function formatTime(seconds) {
    if (!isFinite(seconds) || seconds < 0) return "00:00";
    var value = Math.floor(seconds);
    var hours = Math.floor(value / 3600);
    var mins = Math.floor((value % 3600) / 60);
    var secs = value % 60;
    return (hours ? String(hours).padStart(2, "0") + ":" : "") +
      String(mins).padStart(2, "0") + ":" + String(secs).padStart(2, "0");
  }

  function parseDuration(value) {
    if (typeof value === "number" && value > 0) return Math.max(1, Math.round(value / 60));
    var parts = String(value || "").split(":").map(Number);
    if (parts.some(function (part) { return !isFinite(part); })) return null;
    if (parts.length === 3) return parts[0] * 60 + parts[1] + (parts[2] >= 30 ? 1 : 0);
    if (parts.length === 2) return parts[0] * 60 + parts[1];
    return null;
  }

  function encodePath(value) {
    return encodeURIComponent(String(value == null ? "" : value)).replace(/%2F/gi, "%252F");
  }

  function mediaKey(sourceId, contentId) { return String(sourceId) + ":" + String(contentId); }

  function parseXtreamStreamUrl(url) {
    var match = /^(https?:\/\/.+?)\/(live|movie|series)\/([^/]+)\/([^/]+)\/([^/.?]+)\.([A-Za-z0-9]+)(?:\?.*)?$/i.exec(String(url || ""));
    if (!match) return null;
    return { baseUrl: match[1], type: match[2], username: match[3], password: match[4], id: match[5], extension: match[6] };
  }

  function buildCatchupUrl(channel, programme, now) {
    var current = now == null ? Date.now() : now;
    if (!channel || !programme || programme.endMs > current || !channel.catchupMode) return null;
    if (channel.catchupDays > 0 && programme.startMs < current - channel.catchupDays * 86400000) return null;
    var duration = Math.max(1, Math.ceil((programme.endMs - programme.startMs) / 3600000));
    var date = new Date(programme.startMs);
    var stamp = date.getUTCFullYear() + "-" + String(date.getUTCMonth() + 1).padStart(2, "0") + "-" +
      String(date.getUTCDate()).padStart(2, "0") + ":" + String(date.getUTCHours()).padStart(2, "0") + "-" +
      String(date.getUTCMinutes()).padStart(2, "0");
    if (/^(xtream|xc|timeshift)$/i.test(channel.catchupMode)) {
      var parsed = parseXtreamStreamUrl(channel.streamUrl);
      if (!parsed || parsed.type !== "live") return null;
      return parsed.baseUrl + "/timeshift/" + parsed.username + "/" + parsed.password + "/" + duration + "/" + stamp + "/" + parsed.id + "." + parsed.extension;
    }
    if (!channel.catchupSource) return null;
    var startSeconds = Math.floor(programme.startMs / 1000);
    var endDate = new Date(programme.endMs);
    var endStamp = endDate.getUTCFullYear() + "-" + String(endDate.getUTCMonth() + 1).padStart(2, "0") + "-" +
      String(endDate.getUTCDate()).padStart(2, "0") + ":" + String(endDate.getUTCHours()).padStart(2, "0") + "-" +
      String(endDate.getUTCMinutes()).padStart(2, "0");
    return channel.catchupSource
      .replace(/\$?\{utc\}/g, String(startSeconds))
      .replace(/\$?\{start\}|\$start/g, encodeURIComponent(stamp))
      .replace(/\$?\{end\}/g, encodeURIComponent(endStamp))
      .replace(/\$?\{duration\}/g, String(Math.max(1, Math.ceil((programme.endMs - programme.startMs) / 60000))));
  }

  function createMedia(input) {
    var item = input || {};
    return {
      key: mediaKey(item.sourceId, item.id), id: String(item.id), sourceId: Number(item.sourceId),
      type: item.type || TYPES.LIVE, title: String(item.title || "Conteúdo sem título"),
      normalizedTitle: normalize(item.title), streamUrl: safeUrl(item.streamUrl), category: item.category || "Sem categoria",
      logoUrl: safeUrl(item.logoUrl), posterUrl: safeUrl(item.posterUrl || item.logoUrl), backdropUrl: safeUrl(item.backdropUrl),
      epgId: item.epgId || "", description: item.description || "", year: item.year || "", durationMinutes: item.durationMinutes || null,
      genre: item.genre || "", rating: item.rating || "", cast: item.cast || "", director: item.director || "",
      catchupMode: item.catchupMode || "", catchupSource: item.catchupSource || "", catchupDays: Number(item.catchupDays || 0),
      extension: item.extension || "", addedAtMs: Number(item.addedAtMs || 0), seriesId: item.seriesId || "", season: item.season || "",
      episodeNumber: Number(item.episodeNumber || 0)
    };
  }

  return {
    TYPES: TYPES, normalize: normalize, hash: hash, escapeHtml: escapeHtml, safeUrl: safeUrl,
    formatTime: formatTime, parseDuration: parseDuration, encodePath: encodePath, mediaKey: mediaKey,
    buildCatchupUrl: buildCatchupUrl, parseXtreamStreamUrl: parseXtreamStreamUrl, createMedia: createMedia
  };
}));
