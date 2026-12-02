"use strict";
var entries = [];

self.onmessage = function (event) {
  var data = event.data || {};
  if (data.kind === "index") {
    entries = Array.isArray(data.entries) ? data.entries : [];
    self.postMessage({ kind: "ready", count: entries.length });
    return;
  }
  if (data.kind !== "search") return;
  var query = String(data.query || "");
  var type = String(data.type || "ALL");
  var limit = Math.max(1, Math.min(300, Number(data.limit || 120)));
  var keys = [];
  for (var i = 0; i < entries.length && keys.length < limit; i += 1) {
    var entry = entries[i];
    if ((type === "ALL" || entry[1] === type) && entry[2].indexOf(query) >= 0) keys.push(entry[0]);
  }
  self.postMessage({ kind: "result", requestId: data.requestId, keys: keys });
};
