"use strict";
var test = require("node:test");
var assert = require("node:assert/strict");
var Settings = require("../app/js/settings.js");

test("preferências de reprodução usam padrões seguros", function () {
  var value = Settings.normalizePreferences();
  assert.equal(value.resumeProgress, true);
  assert.equal(value.autoPlayNext, true);
  assert.equal(value.resumeLastLive, false);
  assert.equal(value.diagnosticsEnabled, false);
  assert.equal(value.preferredSubtitleLanguage, "off");
});

test("preferências persistidas são normalizadas", function () {
  var value = Settings.normalizePreferences({
    resumeProgress: false, autoPlayNext: false, resumeLastLive: true, diagnosticsEnabled: true,
    preferredAudioLanguage: "PT-BR", preferredSubtitleLanguage: "EN", lastLiveKey: "4:live:20", lastLiveAt: "200"
  });
  assert.deepEqual(value, {
    resumeProgress: false, autoPlayNext: false, resumeLastLive: true, diagnosticsEnabled: true,
    preferredAudioLanguage: "pt-br", preferredSubtitleLanguage: "en", lastLiveKey: "4:live:20", lastLiveAt: 200
  });
});
