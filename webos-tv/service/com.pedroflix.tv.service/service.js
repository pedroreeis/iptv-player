"use strict";
var Service = require("webos-service");
var http = require("http");
var https = require("https");
var zlib = require("zlib");
var crypto = require("crypto");
var service = new Service("com.pedroflix.tv.service");
var cache = Object.create(null);
var DEFAULT_MAX = 64 * 1024 * 1024;
var DEFAULT_CHUNK = 196608;
var USER_AGENT = "Mozilla/5.0 (Web0S; Linux/SmartTV) AppleWebKit/537.36 PEDROFLIX/1.0";

function failure(message, text) {
  message.respond({ returnValue: false, errorText: text || "Falha ao acessar a fonte IPTV." });
}

function validateUrl(value) {
  var parsed;
  try { parsed = new URL(String(value || "")); } catch (_) { throw new Error("URL HTTP ou HTTPS inválida."); }
  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") throw new Error("Somente URLs HTTP e HTTPS são permitidas.");
  return parsed;
}

function download(value, options, redirects, callback) {
  var completed = false;
  function done(error, result) {
    if (completed) return;
    completed = true;
    callback(error, result);
  }
  var url;
  try { url = validateUrl(value); } catch (error) { done(error); return; }
  if (redirects > 5) { done(new Error("Muitos redirecionamentos no servidor.")); return; }
  var client = url.protocol === "https:" ? https : http;
  var headers = { "User-Agent": USER_AGENT, "Accept": "application/json,text/plain,application/xml,text/xml,*/*", "Accept-Encoding": "gzip,deflate" };
  Object.keys(options.headers || {}).forEach(function (name) {
    if (!/^(host|connection|content-length|cookie|authorization)$/i.test(name)) headers[name] = String(options.headers[name]);
  });
  var request = client.get(url, { headers: headers }, function (response) {
    if (response.statusCode >= 300 && response.statusCode < 400 && response.headers.location) {
      response.resume();
      download(new URL(response.headers.location, url).toString(), options, redirects + 1, done);
      return;
    }
    if (response.statusCode < 200 || response.statusCode >= 300) {
      response.resume(); done(new Error("Servidor retornou HTTP " + response.statusCode)); return;
    }
    var stream = response;
    var encoding = String(response.headers["content-encoding"] || "").toLowerCase();
    if (encoding.indexOf("gzip") >= 0) stream = response.pipe(zlib.createGunzip());
    else if (encoding.indexOf("deflate") >= 0) stream = response.pipe(zlib.createInflate());
    var chunks = [];
    var bytes = 0;
    stream.on("data", function (chunk) {
      bytes += chunk.length;
      if (bytes > options.maxBytes) {
        request.destroy(new Error("A resposta excedeu o limite seguro de " + Math.round(options.maxBytes / 1048576) + " MB."));
        return;
      }
      chunks.push(chunk);
    });
    stream.on("error", done);
    stream.on("end", function () { done(null, { buffer: Buffer.concat(chunks), statusCode: response.statusCode, contentType: response.headers["content-type"] || "" }); });
  });
  request.setTimeout(options.timeoutMs, function () { request.destroy(new Error("Tempo limite ao conectar com o servidor.")); });
  request.on("error", done);
}

function cleanup() {
  var cutoff = Date.now() - 120000;
  Object.keys(cache).forEach(function (token) { if (cache[token].createdAt < cutoff) delete cache[token]; });
}

service.register("fetchStart", function (message) {
  cleanup();
  var payload = message.payload || {};
  var options = {
    timeoutMs: Math.max(5000, Math.min(120000, Number(payload.timeoutMs || 30000))),
    maxBytes: Math.max(1024, Math.min(96 * 1024 * 1024, Number(payload.maxBytes || DEFAULT_MAX))),
    headers: payload.headers || {}
  };
  download(payload.url, options, 0, function (error, result) {
    if (error) { failure(message, error.message); return; }
    var token = crypto.randomBytes(16).toString("hex");
    cache[token] = { buffer: result.buffer, createdAt: Date.now() };
    var size = Math.max(32768, Math.min(524288, Number(payload.chunkSize || DEFAULT_CHUNK)));
    message.respond({
      returnValue: true, token: token, statusCode: result.statusCode, contentType: result.contentType,
      totalBytes: result.buffer.length, chunk: result.buffer.slice(0, size).toString("base64")
    });
  });
});

service.register("fetchChunk", function (message) {
  cleanup();
  var payload = message.payload || {};
  var entry = cache[String(payload.token || "")];
  if (!entry) { failure(message, "Transferência expirada; tente novamente."); return; }
  entry.createdAt = Date.now();
  var offset = Math.max(0, Number(payload.offset || 0));
  var size = Math.max(32768, Math.min(524288, Number(payload.chunkSize || DEFAULT_CHUNK)));
  message.respond({ returnValue: true, chunk: entry.buffer.slice(offset, offset + size).toString("base64"), totalBytes: entry.buffer.length });
});

service.register("release", function (message) {
  delete cache[String((message.payload || {}).token || "")];
  message.respond({ returnValue: true });
});

service.register("clearCache", function (message) {
  cache = Object.create(null);
  message.respond({ returnValue: true });
});
