(function (root) {
  "use strict";
  var Core = root.PedroflixCore;
  var Storage = root.PedroflixStorage;
  var Network = root.PedroflixNetwork;
  var Parsers = root.PedroflixParsers;
  var Xtream = root.PedroflixXtream;

  var state = { sources: [], items: [], history: [], favorites: [], programs: [], loaded: false };
  var listeners = [];
  var searchWorker = null;
  var searchRequest = 0;
  var searchPending = {};

  function parseOffMain(kind, text, sourceId) {
    if (typeof Worker === "undefined") return Promise.resolve(kind === "m3u" ? Parsers.parseM3u(text, sourceId) : Parsers.parseXmltv(text, sourceId));
    return new Promise(function (resolve) {
      var worker;
      try { worker = new Worker("js/parser-worker.js"); } catch (_) { resolve(kind === "m3u" ? Parsers.parseM3u(text, sourceId) : Parsers.parseXmltv(text, sourceId)); return; }
      var settled = false;
      worker.onmessage = function (event) {
        settled = true; worker.terminate();
        if (event.data && event.data.ok) resolve(event.data.result);
        else resolve(kind === "m3u" ? Parsers.parseM3u(text, sourceId) : Parsers.parseXmltv(text, sourceId));
      };
      worker.onerror = function () { if (!settled) { worker.terminate(); resolve(kind === "m3u" ? Parsers.parseM3u(text, sourceId) : Parsers.parseXmltv(text, sourceId)); } };
      worker.postMessage({ kind: kind, text: text, sourceId: sourceId });
    });
  }

  function emit() { listeners.forEach(function (listener) { listener(state); }); }
  function subscribe(listener) { listeners.push(listener); return function () { listeners = listeners.filter(function (item) { return item !== listener; }); }; }

  async function load() {
    var now = Date.now();
    var values = await Promise.all([Storage.all("sources"), Storage.all("catalog"), Storage.all("history"), Storage.all("favorites"), Storage.programsWindow(now - 6 * 60 * 60 * 1000, now + 48 * 60 * 60 * 1000)]);
    state.sources = values[0].sort(function (a, b) { return a.name.localeCompare(b.name); });
    var enabled = {};
    state.sources.forEach(function (source) { if (source.enabled !== false) enabled[source.id] = true; });
    state.items = values[1].filter(function (item) { return enabled[item.sourceId]; });
    state.history = values[2].sort(function (a, b) { return b.updatedAt - a.updatedAt; });
    state.favorites = values[3];
    state.programs = values[4].filter(function (program) { return enabled[program.sourceId]; });
    state.loaded = true;
    rebuildSearchIndex();
    emit();
    return state;
  }

  function searchableText(item) {
    return [item.normalizedTitle, item.title, item.category, item.genre, item.year, item.description, item.cast, item.director].map(Core.normalize).join(" ");
  }

  function rebuildSearchIndex() {
    if (typeof Worker === "undefined") return;
    if (!searchWorker) {
      try {
        searchWorker = new Worker("js/search-worker.js");
        searchWorker.onmessage = function (event) {
          var data = event.data || {};
          if (data.kind !== "result" || !searchPending[data.requestId]) return;
          searchPending[data.requestId](data.keys || []);
          delete searchPending[data.requestId];
        };
        searchWorker.onerror = function () {
          Object.keys(searchPending).forEach(function (key) { searchPending[key]([]); });
          searchWorker.terminate(); searchWorker = null; searchPending = {};
        };
      } catch (_) { searchWorker = null; }
    }
    if (searchWorker) searchWorker.postMessage({ kind: "index", entries: state.items.map(function (item) { return [item.key, item.type, searchableText(item)]; }) });
  }

  function search(query, type, limit) {
    var normalized = Core.normalize(query);
    var scope = type || "ALL";
    var maximum = Number(limit || 120);
    if (!normalized) return Promise.resolve([]);
    if (!searchWorker) return Promise.resolve(state.items.filter(function (item) {
      return (scope === "ALL" || item.type === scope) && searchableText(item).indexOf(normalized) >= 0;
    }).slice(0, maximum));
    return new Promise(function (resolve) {
      var requestId = ++searchRequest;
      searchPending[requestId] = function (keys) {
        var byKey = {};
        state.items.forEach(function (item) { byKey[item.key] = item; });
        resolve(keys.map(function (key) { return byKey[key]; }).filter(Boolean));
      };
      searchWorker.postMessage({ kind: "search", requestId: requestId, query: normalized, type: scope, limit: maximum });
    });
  }

  function sourceFor(item) { return state.sources.find(function (source) { return Number(source.id) === Number(item.sourceId); }); }
  function historyFor(item) { return state.history.find(function (entry) { return entry.key === item.key; }); }
  function isFavorite(item) { return state.favorites.some(function (entry) { return entry.key === item.key; }); }

  async function saveSource(source) {
    var value = Object.assign({ enabled: true, updatedAt: 0 }, source);
    value.url = String(value.url || "").trim().replace(/\/+$/, "");
    if (!/^https?:\/\//i.test(value.url) && !(value.type === "M3U" && /^local:\/\//i.test(value.url))) throw new Error("Informe uma URL HTTP ou HTTPS válida.");
    if (value.type === "XTREAM" && (!value.username || !value.password)) throw new Error("Informe usuário e senha Xtream.");
    var key = await Storage.put("sources", value);
    value.id = value.id || key;
    await load();
    return value;
  }

  async function deleteSource(id) {
    await Promise.all([Storage.remove("sources", Number(id)), Storage.removeSourceData(Number(id))]);
    await load();
  }

  async function toggleSource(id) {
    var source = state.sources.find(function (item) { return Number(item.id) === Number(id); });
    if (!source) return;
    await Storage.put("sources", Object.assign({}, source, { enabled: source.enabled === false }));
    await load();
  }

  async function sync(source, progress) {
    var items;
    var epgUrl = source.epgUrl || "";
    if (source.type === "XTREAM") {
      items = await Xtream.catalog(source, progress);
      if (!epgUrl) epgUrl = Xtream.xmltvUrl(source);
    } else {
      if (progress) progress("Baixando playlist M3U…", 12);
      var response = await Network.text(source.url, { timeoutMs: 45000, maxBytes: 64 * 1024 * 1024 });
      if (progress) progress("Processando canais da playlist…", 40);
      var parsed = await parseOffMain("m3u", response.text, source.id);
      items = parsed.items;
      if (!epgUrl) epgUrl = parsed.epgUrl;
    }
    if (!items.length) throw new Error("A fonte não retornou conteúdo utilizável.");
    if (progress) progress("Salvando " + items.length + " conteúdos…", 65);
    await Storage.replaceCatalog(source.id, items);
    await Storage.put("sources", Object.assign({}, source, { epgUrl: epgUrl, updatedAt: Date.now(), lastError: "", itemCount: items.length }));
    await load();
    if (epgUrl) {
      try { await syncEpg(Object.assign({}, source, { epgUrl: epgUrl }), progress); }
      catch (error) { if (progress) progress("Catálogo concluído; EPG indisponível: " + error.message, 100); }
    }
    return items.length;
  }

  async function syncEpg(source, progress) {
    if (!source.epgUrl) return 0;
    if (progress) progress("Baixando guia XMLTV em segundo plano…", 78);
    var response = await Network.text(source.epgUrl, { timeoutMs: 60000, maxBytes: 80 * 1024 * 1024 });
    if (progress) progress("Processando programação…", 88);
    var programs = await parseOffMain("xmltv", response.text, source.id);
    await Storage.savePrograms(source.id, programs);
    var savedSource = state.sources.find(function (item) { return Number(item.id) === Number(source.id); }) || source;
    await Storage.put("sources", Object.assign({}, savedSource, { epgUrl: source.epgUrl, epgUpdatedAt: Date.now() }));
    await load();
    if (progress) progress("Fonte e programação atualizadas.", 100);
    return programs.length;
  }

  async function episodesFor(series) {
    var seriesId = String(series.seriesId || series.id || "").replace(/^series:/, "");
    var cached = state.items.filter(function (item) {
      return item.type === Core.TYPES.EPISODE && Number(item.sourceId) === Number(series.sourceId) && String(item.seriesId) === seriesId;
    }).sort(function (a, b) { return Number(a.season) - Number(b.season) || a.episodeNumber - b.episodeNumber; });
    if (cached.length) return cached;
    var source = sourceFor(series);
    if (!source || source.type !== "XTREAM") return [];
    var episodes = await Xtream.episodes(source, series);
    if (episodes.length) {
      await Storage.putMany("catalog", episodes);
      await load();
    }
    return episodes;
  }

  async function refreshStaleEpg(maxAgeMs) {
    var age = Math.max(60 * 60 * 1000, Number(maxAgeMs || 6 * 60 * 60 * 1000));
    var pending = state.sources.filter(function (source) {
      return source.enabled !== false && source.epgUrl && Date.now() - Number(source.epgUpdatedAt || 0) >= age;
    });
    var refreshed = 0;
    for (var i = 0; i < pending.length; i += 1) {
      try { await syncEpg(pending[i]); refreshed += 1; } catch (_) {}
    }
    return refreshed;
  }

  async function clearTemporaryCache() {
    await Network.clearTemporaryCache();
    return true;
  }

  async function saveHistory(item, position, duration, completed) {
    var entry = {
      key: item.key, sourceId: item.sourceId, contentId: item.id, title: item.title, type: item.type,
      posterUrl: item.posterUrl || item.logoUrl || "", position: Math.max(0, Number(position || 0)),
      duration: Math.max(0, Number(duration || 0)), completed: !!completed, updatedAt: Date.now()
    };
    await Storage.put("history", entry);
    var index = state.history.findIndex(function (value) { return value.key === entry.key; });
    if (index >= 0) state.history[index] = entry; else state.history.unshift(entry);
    emit();
  }

  async function toggleFavorite(item) {
    var existing = isFavorite(item);
    if (existing) {
      await Storage.remove("favorites", item.key);
      state.favorites = state.favorites.filter(function (entry) { return entry.key !== item.key; });
    } else {
      var value = { key: item.key, sourceId: item.sourceId, contentId: item.id, updatedAt: Date.now() };
      await Storage.put("favorites", value);
      state.favorites.push(value);
    }
    emit();
    return !existing;
  }

  function programsFor(item) {
    var id = Core.normalize(item.epgId || item.title);
    return state.programs.filter(function (program) {
      return Number(program.sourceId) === Number(item.sourceId) && (
        Core.normalize(program.channelId) === id || Core.normalize(program.channelId) === Core.normalize(item.title) ||
        Core.normalize(program.channelName) === id || Core.normalize(program.channelName) === Core.normalize(item.title)
      );
    }).sort(function (a, b) { return a.startMs - b.startMs; });
  }

  function nowNext(item, now) {
    var current = now || Date.now();
    var list = programsFor(item);
    return {
      current: list.find(function (program) { return program.startMs <= current && program.endMs > current; }) || null,
      next: list.find(function (program) { return program.startMs > current; }) || null
    };
  }

  async function loadProgramsFor(item) {
    var direct = await Storage.programsFor(item.sourceId, item.epgId || item.id);
    if (direct.length) return direct;
    return Storage.programsForName(item.sourceId, Core.normalize(item.title));
  }

  root.PedroflixCatalog = {
    state: state, load: load, subscribe: subscribe, sourceFor: sourceFor, historyFor: historyFor, isFavorite: isFavorite,
    saveSource: saveSource, deleteSource: deleteSource, toggleSource: toggleSource, sync: sync, syncEpg: syncEpg,
    saveHistory: saveHistory, toggleFavorite: toggleFavorite, programsFor: programsFor, loadProgramsFor: loadProgramsFor, nowNext: nowNext,
    episodesFor: episodesFor, refreshStaleEpg: refreshStaleEpg, clearTemporaryCache: clearTemporaryCache, search: search
  };
}(typeof self !== "undefined" ? self : this));
