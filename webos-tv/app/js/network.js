(function (root) {
  "use strict";
  var SERVICE_URI = "luna://com.pedroflix.tv.service/";
  var CHUNK_SIZE = 196608;

  function bridgeCall(method, parameters) {
    return new Promise(function (resolve, reject) {
      if (typeof PalmServiceBridge === "undefined") { reject(new Error("Bridge webOS indisponível")); return; }
      var bridge = new PalmServiceBridge();
      bridge.onservicecallback = function (payload) {
        try {
          var response = JSON.parse(payload || "{}");
          if (response.returnValue === false) reject(new Error(response.errorText || "Falha no serviço de rede"));
          else resolve(response);
        } catch (error) { reject(error); }
      };
      bridge.call(SERVICE_URI + method, JSON.stringify(parameters || {}));
    });
  }

  function decodeBase64(value) {
    var binary = atob(value || "");
    var bytes = new Uint8Array(binary.length);
    for (var i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
    return bytes;
  }

  function joinChunks(chunks, total) {
    var result = new Uint8Array(total);
    var offset = 0;
    chunks.forEach(function (chunk) { result.set(chunk, offset); offset += chunk.length; });
    if (typeof TextDecoder !== "undefined") return new TextDecoder("utf-8").decode(result);
    var text = "";
    for (var i = 0; i < result.length; i += 8192) text += String.fromCharCode.apply(null, result.subarray(i, i + 8192));
    try { return decodeURIComponent(escape(text)); } catch (_) { return text; }
  }

  async function serviceText(url, options) {
    var start = await bridgeCall("fetchStart", {
      url: url, timeoutMs: options.timeoutMs || 30000, maxBytes: options.maxBytes || 64 * 1024 * 1024,
      headers: options.headers || {}, chunkSize: CHUNK_SIZE
    });
    var chunks = [decodeBase64(start.chunk)];
    var offset = chunks[0].length;
    try {
      while (offset < start.totalBytes) {
        var next = await bridgeCall("fetchChunk", { token: start.token, offset: offset, chunkSize: CHUNK_SIZE });
        var bytes = decodeBase64(next.chunk);
        if (!bytes.length) throw new Error("Resposta de rede foi interrompida.");
        chunks.push(bytes);
        offset += bytes.length;
      }
    } finally {
      bridgeCall("release", { token: start.token }).catch(function () {});
    }
    return { status: start.statusCode, text: joinChunks(chunks, start.totalBytes), contentType: start.contentType || "" };
  }

  async function browserText(url, options) {
    var controller = typeof AbortController !== "undefined" ? new AbortController() : null;
    var timer = controller ? setTimeout(function () { controller.abort(); }, options.timeoutMs || 30000) : null;
    try {
      var response = await fetch(url, { method: "GET", headers: options.headers || {}, signal: controller ? controller.signal : undefined });
      var text = await response.text();
      if (!response.ok) throw new Error("Servidor retornou HTTP " + response.status);
      return { status: response.status, text: text, contentType: response.headers.get("content-type") || "" };
    } finally { if (timer) clearTimeout(timer); }
  }

  async function text(url, options) {
    var config = options || {};
    if (!/^https?:\/\//i.test(String(url || ""))) throw new Error("Use uma URL HTTP ou HTTPS válida.");
    if (typeof PalmServiceBridge !== "undefined") return serviceText(url, config);
    return browserText(url, config);
  }

  async function json(url, options) {
    var response = await text(url, options);
    try { return JSON.parse(response.text); }
    catch (_) { throw new Error("O servidor retornou uma resposta inválida."); }
  }

  async function clearTemporaryCache() {
    if (typeof caches !== "undefined" && caches.keys) {
      var names = await caches.keys();
      await Promise.all(names.map(function (name) { return caches.delete(name); }));
    }
    if (typeof PalmServiceBridge !== "undefined") await bridgeCall("clearCache", {});
    return true;
  }

  root.PedroflixNetwork = { text: text, json: json, bridgeCall: bridgeCall, clearTemporaryCache: clearTemporaryCache };
}(typeof self !== "undefined" ? self : this));
