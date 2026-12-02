(function (root, factory) {
  var api = factory(root.PedroflixStorage);
  if (typeof module === "object" && module.exports) module.exports = factory(null);
  root.PedroflixSettings = api;
}(typeof self !== "undefined" ? self : this, function (Storage) {
  "use strict";

  var KEY = "playback-preferences";
  var DEFAULTS = {
    resumeProgress: true,
    autoPlayNext: true,
    resumeLastLive: false,
    diagnosticsEnabled: false,
    preferredAudioLanguage: "auto",
    preferredSubtitleLanguage: "off",
    lastLiveKey: "",
    lastLiveAt: 0
  };
  var state = normalizePreferences();
  var listeners = [];

  function normalizePreferences(value) {
    var input = value || {};
    return {
      resumeProgress: input.resumeProgress !== false,
      autoPlayNext: input.autoPlayNext !== false,
      resumeLastLive: input.resumeLastLive === true,
      diagnosticsEnabled: input.diagnosticsEnabled === true,
      preferredAudioLanguage: String(input.preferredAudioLanguage || "auto").toLowerCase().slice(0, 20),
      preferredSubtitleLanguage: String(input.preferredSubtitleLanguage || "off").toLowerCase().slice(0, 20),
      lastLiveKey: String(input.lastLiveKey || "").slice(0, 200),
      lastLiveAt: Math.max(0, Number(input.lastLiveAt || 0))
    };
  }

  function snapshot() { return Object.assign({}, state); }
  function emit() { listeners.slice().forEach(function (listener) { listener(snapshot()); }); }
  function subscribe(listener) {
    listeners.push(listener);
    return function () { listeners = listeners.filter(function (item) { return item !== listener; }); };
  }

  async function load() {
    if (!Storage) return snapshot();
    var entry = await Storage.get("settings", KEY);
    state = normalizePreferences(entry && entry.value);
    emit();
    return snapshot();
  }

  async function set(name, value) {
    if (!Object.prototype.hasOwnProperty.call(DEFAULTS, name)) throw new Error("Preferência desconhecida.");
    var next = Object.assign({}, state);
    next[name] = value;
    state = normalizePreferences(next);
    if (Storage) await Storage.put("settings", { key: KEY, value: snapshot(), updatedAt: Date.now() });
    emit();
    return snapshot();
  }

  async function saveLastLive(item) {
    if (!item || !item.key) return snapshot();
    var next = Object.assign({}, state, { lastLiveKey: item.key, lastLiveAt: Date.now() });
    state = normalizePreferences(next);
    if (Storage) await Storage.put("settings", { key: KEY, value: snapshot(), updatedAt: Date.now() });
    emit();
    return snapshot();
  }

  return {
    defaults: Object.assign({}, DEFAULTS), normalizePreferences: normalizePreferences, load: load,
    get: snapshot, set: set, saveLastLive: saveLastLive, subscribe: subscribe
  };
}));
