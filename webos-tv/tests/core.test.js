"use strict";
var test = require("node:test");
var assert = require("node:assert/strict");
var Core = require("../app/js/core.js");

test("normaliza títulos com acentos para busca", function () {
  assert.equal(Core.normalize("Séries: Ação & Ficção"), "series acao ficcao");
});

test("gera catch-up Xtream somente para programa passado", function () {
  var channel = Core.createMedia({
    id: "live:10", sourceId: 1, type: "LIVE", title: "Canal",
    streamUrl: "http://example.test/live/user/pass/10.ts", catchupMode: "xtream", catchupDays: 7
  });
  var program = { startMs: Date.UTC(2026, 0, 2, 20, 30), endMs: Date.UTC(2026, 0, 2, 22, 0) };
  assert.equal(
    Core.buildCatchupUrl(channel, program, Date.UTC(2026, 0, 3, 12, 0)),
    "http://example.test/timeshift/user/pass/2/2026-01-02:20-30/10.ts"
  );
  assert.equal(Core.buildCatchupUrl(channel, program, Date.UTC(2026, 0, 2, 21, 0)), null);
});

test("interpola template genérico de catch-up", function () {
  var channel = Core.createMedia({
    id: "m3u:1", sourceId: 1, type: "LIVE", title: "Canal", streamUrl: "http://example.test/live.m3u8",
    catchupMode: "append", catchupSource: "http://example.test/replay?start={utc}&duration={duration}", catchupDays: 2
  });
  var program = { startMs: Date.UTC(2026, 2, 5, 10, 0), endMs: Date.UTC(2026, 2, 5, 10, 45) };
  assert.match(Core.buildCatchupUrl(channel, program, Date.UTC(2026, 2, 5, 12, 0)), /start=1772704800&duration=45$/);
});

test("rejeita URLs que não são HTTP ou HTTPS", function () {
  assert.equal(Core.safeUrl("file:///etc/passwd"), "");
  assert.equal(Core.safeUrl("javascript:alert(1)"), "");
  assert.equal(Core.safeUrl("http://example.test/video.ts"), "http://example.test/video.ts");
});
