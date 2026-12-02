"use strict";
importScripts("core.js", "parsers.js");
self.onmessage = function (event) {
  try {
    var payload = event.data || {};
    var result = payload.kind === "m3u" ? PedroflixParsers.parseM3u(payload.text, payload.sourceId) : PedroflixParsers.parseXmltv(payload.text, payload.sourceId);
    self.postMessage({ ok: true, result: result });
  } catch (error) {
    self.postMessage({ ok: false, error: error && error.message ? error.message : "Falha ao processar a fonte." });
  }
};
