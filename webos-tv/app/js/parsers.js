(function (root, factory) {
  var api = factory(root.PedroflixCore || (typeof require === "function" ? require("./core.js") : null));
  if (typeof module === "object" && module.exports) module.exports = api;
  root.PedroflixParsers = api;
}(typeof self !== "undefined" ? self : this, function (Core) {
  "use strict";

  function attributes(value) {
    var result = {};
    var regex = /([\w-]+)=(['"])(.*?)\2/g;
    var match;
    while ((match = regex.exec(value))) result[match[1].toLowerCase()] = match[3];
    return result;
  }

  function parseM3u(text, sourceId) {
    var items = [];
    var pending = null;
    var group = "";
    var epgUrl = "";
    String(text || "").replace(/^\uFEFF/, "").split(/\r?\n/).forEach(function (raw) {
      var line = raw.trim();
      if (/^#EXTM3U/i.test(line)) {
        var header = attributes(line);
        epgUrl = header["url-tvg"] || header["x-tvg-url"] || header["tvg-url"] || epgUrl;
      } else if (/^#EXTINF:/i.test(line)) {
        var attrs = attributes(line);
        pending = {
          title: line.slice(line.lastIndexOf(",") + 1).trim() || attrs["tvg-name"] || "Canal sem nome",
          tvgId: attrs["tvg-id"] || "", logo: attrs["tvg-logo"] || "", group: attrs["group-title"] || group,
          catchupMode: attrs.catchup && !/^(default|none)$/i.test(attrs.catchup) ? attrs.catchup : "",
          catchupSource: attrs["catchup-source"] || "", catchupDays: Math.max(0, Math.min(31, Number(attrs["catchup-days"] || 0)))
        };
      } else if (/^#EXTGRP:/i.test(line)) {
        group = line.slice(line.indexOf(":") + 1).trim();
        if (pending) pending.group = group;
      } else if (line && line.charAt(0) !== "#" && pending) {
        items.push(Core.createMedia({
          id: "m3u:" + Core.hash(pending.title + "|" + pending.group + "|" + line), sourceId: sourceId, type: Core.TYPES.LIVE,
          title: pending.title, streamUrl: line, category: pending.group || "Sem categoria", logoUrl: pending.logo, epgId: pending.tvgId,
          catchupMode: pending.catchupMode, catchupSource: pending.catchupSource, catchupDays: pending.catchupDays,
          extension: line.split("?")[0].split(".").pop()
        }));
        pending = null;
      }
    });
    return { items: items, epgUrl: epgUrl };
  }

  function parseXmltvDate(raw) {
    var match = /^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})?\s*([+-]\d{4}|Z)?/.exec(String(raw || ""));
    if (!match) return NaN;
    var utc = Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3]), Number(match[4]), Number(match[5]), Number(match[6] || 0));
    if (match[7] && match[7] !== "Z") {
      var sign = match[7].charAt(0) === "+" ? 1 : -1;
      var offset = (Number(match[7].slice(1, 3)) * 60 + Number(match[7].slice(3, 5))) * 60000;
      utc -= sign * offset;
    }
    return utc;
  }

  function decodeXml(value) {
    return String(value || "")
      .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
      .replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, "\"")
      .replace(/&apos;/g, "'").replace(/&#39;/g, "'").replace(/&amp;/g, "&")
      .replace(/<[^>]+>/g, "").trim();
  }

  function xmlAttribute(tag, name) {
    var match = new RegExp("\\b" + name + "\\s*=\\s*(['\"])(.*?)\\1", "i").exec(tag);
    return match ? decodeXml(match[2]) : "";
  }

  function xmlChild(body, name) {
    var match = new RegExp("<" + name + "(?:\\s[^>]*)?>([\\s\\S]*?)<\\/" + name + ">", "i").exec(body);
    return match ? decodeXml(match[1]) : "";
  }

  function parseXmltv(text, sourceId) {
    var programs = [];
    var channelNames = {};
    var xml = String(text || "");
    var channelRegex = /<channel\b([^>]*)>([\s\S]*?)<\/channel>/gi;
    var channelMatch;
    while ((channelMatch = channelRegex.exec(xml))) {
      var channelId = xmlAttribute(channelMatch[1], "id");
      if (channelId) channelNames[channelId] = xmlChild(channelMatch[2], "display-name");
    }
    var programRegex = /<programme\b([^>]*)>([\s\S]*?)<\/programme>/gi;
    var programMatch;
    while ((programMatch = programRegex.exec(xml))) {
      var attributesText = programMatch[1];
      var body = programMatch[2];
      var programChannelId = xmlAttribute(attributesText, "channel");
      var startMs = parseXmltvDate(xmlAttribute(attributesText, "start"));
      var endMs = parseXmltvDate(xmlAttribute(attributesText, "stop"));
      if (!programChannelId || !isFinite(startMs) || !isFinite(endMs) || endMs <= startMs) continue;
      programs.push({
        key: sourceId + ":" + programChannelId + ":" + startMs, sourceId: Number(sourceId), channelId: programChannelId, channelName: channelNames[programChannelId] || "",
        normalizedChannelName: Core.normalize(channelNames[programChannelId] || programChannelId),
        title: xmlChild(body, "title") || "Programa", description: xmlChild(body, "desc"), startMs: startMs, endMs: endMs
      });
    }
    return programs;
  }

  return { attributes: attributes, parseM3u: parseM3u, parseXmltvDate: parseXmltvDate, parseXmltv: parseXmltv, decodeXml: decodeXml };
}));
