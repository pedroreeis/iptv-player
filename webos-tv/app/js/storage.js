(function (root) {
  "use strict";
  var DB_NAME = "pedroflix-webos";
  var DB_VERSION = 2;
  var dbPromise;

  function open() {
    if (dbPromise) return dbPromise;
    dbPromise = new Promise(function (resolve, reject) {
      var request = indexedDB.open(DB_NAME, DB_VERSION);
      request.onupgradeneeded = function () {
        var db = request.result;
        if (!db.objectStoreNames.contains("sources")) db.createObjectStore("sources", { keyPath: "id", autoIncrement: true });
        if (!db.objectStoreNames.contains("catalog")) {
          var catalog = db.createObjectStore("catalog", { keyPath: "key" });
          catalog.createIndex("type", "type", { unique: false });
          catalog.createIndex("sourceId", "sourceId", { unique: false });
          catalog.createIndex("category", "category", { unique: false });
        }
        if (!db.objectStoreNames.contains("history")) {
          var history = db.createObjectStore("history", { keyPath: "key" });
          history.createIndex("updatedAt", "updatedAt", { unique: false });
        }
        if (!db.objectStoreNames.contains("favorites")) db.createObjectStore("favorites", { keyPath: "key" });
        if (!db.objectStoreNames.contains("settings")) db.createObjectStore("settings", { keyPath: "key" });
        if (!db.objectStoreNames.contains("epg")) {
          var epg = db.createObjectStore("epg", { keyPath: "key" });
          epg.createIndex("sourceChannel", ["sourceId", "channelId"], { unique: false });
          epg.createIndex("sourceName", ["sourceId", "normalizedChannelName"], { unique: false });
          epg.createIndex("endMs", "endMs", { unique: false });
        } else {
          var existingEpg = request.transaction.objectStore("epg");
          if (!existingEpg.indexNames.contains("sourceName")) existingEpg.createIndex("sourceName", ["sourceId", "normalizedChannelName"], { unique: false });
        }
      };
      request.onsuccess = function () { resolve(request.result); };
      request.onerror = function () { reject(request.error || new Error("Não foi possível abrir o banco local.")); };
    });
    return dbPromise;
  }

  function run(storeName, mode, action) {
    return open().then(function (db) {
      return new Promise(function (resolve, reject) {
        var tx = db.transaction(storeName, mode);
        var store = tx.objectStore(storeName);
        var result;
        try { result = action(store, tx); } catch (error) { reject(error); return; }
        tx.oncomplete = function () { resolve(result); };
        tx.onerror = function () { reject(tx.error || new Error("Falha no armazenamento local.")); };
        tx.onabort = tx.onerror;
      });
    });
  }

  function requestResult(request) {
    return new Promise(function (resolve, reject) {
      request.onsuccess = function () { resolve(request.result); };
      request.onerror = function () { reject(request.error); };
    });
  }

  function all(storeName) {
    return open().then(function (db) {
      return requestResult(db.transaction(storeName, "readonly").objectStore(storeName).getAll());
    });
  }

  function get(storeName, key) {
    return open().then(function (db) {
      return requestResult(db.transaction(storeName, "readonly").objectStore(storeName).get(key));
    });
  }

  function put(storeName, value) {
    return open().then(function (db) {
      return requestResult(db.transaction(storeName, "readwrite").objectStore(storeName).put(value));
    });
  }

  function putMany(storeName, values) {
    return run(storeName, "readwrite", function (store) {
      (values || []).forEach(function (value) { store.put(value); });
      return (values || []).length;
    });
  }

  function remove(storeName, key) {
    return open().then(function (db) {
      return requestResult(db.transaction(storeName, "readwrite").objectStore(storeName).delete(key));
    });
  }

  function clear(storeName) {
    return open().then(function (db) {
      return requestResult(db.transaction(storeName, "readwrite").objectStore(storeName).clear());
    });
  }

  function replaceCatalog(sourceId, items) {
    return open().then(function (db) {
      return new Promise(function (resolve, reject) {
        var tx = db.transaction("catalog", "readwrite");
        var store = tx.objectStore("catalog");
        var index = store.index("sourceId");
        var range = IDBKeyRange.only(Number(sourceId));
        index.openKeyCursor(range).onsuccess = function (event) {
          var cursor = event.target.result;
          if (cursor) { store.delete(cursor.primaryKey); cursor.continue(); return; }
          items.forEach(function (item) { store.put(item); });
        };
        tx.oncomplete = function () { resolve(items.length); };
        tx.onerror = function () { reject(tx.error || new Error("Falha ao substituir catálogo.")); };
      });
    });
  }

  function removeSourceData(sourceId) {
    return open().then(function (db) {
      return new Promise(function (resolve, reject) {
        var tx = db.transaction(["catalog", "epg", "history", "favorites"], "readwrite");
        ["catalog", "epg"].forEach(function (name) {
          var store = tx.objectStore(name);
          var index = store.index(name === "catalog" ? "sourceId" : "sourceChannel");
          var range = name === "catalog" ? IDBKeyRange.only(Number(sourceId)) : IDBKeyRange.bound([Number(sourceId), ""], [Number(sourceId), "\uffff"]);
          index.openKeyCursor(range).onsuccess = function (event) {
            var cursor = event.target.result;
            if (cursor) { store.delete(cursor.primaryKey); cursor.continue(); }
          };
        });
        ["history", "favorites"].forEach(function (name) {
          var store = tx.objectStore(name);
          store.openCursor().onsuccess = function (event) {
            var cursor = event.target.result;
            if (cursor) { if (Number(cursor.value.sourceId) === Number(sourceId)) cursor.delete(); cursor.continue(); }
          };
        });
        tx.oncomplete = function () { resolve(); };
        tx.onerror = function () { reject(tx.error); };
      });
    });
  }

  function savePrograms(sourceId, programs) {
    var cutoff = Date.now() - 3 * 86400000;
    return open().then(function (db) {
      return new Promise(function (resolve, reject) {
        var tx = db.transaction("epg", "readwrite");
        var store = tx.objectStore("epg");
        var range = IDBKeyRange.bound([Number(sourceId), ""], [Number(sourceId), "\uffff"]);
        store.index("sourceChannel").openKeyCursor(range).onsuccess = function (event) {
          var cursor = event.target.result;
          if (cursor) { store.delete(cursor.primaryKey); cursor.continue(); return; }
          programs.forEach(function (program) {
            if (program.endMs >= cutoff) store.put(program);
          });
        };
        tx.oncomplete = function () { resolve(programs.length); };
        tx.onerror = function () { reject(tx.error); };
      });
    });
  }

  function programsFor(sourceId, channelId) {
    return open().then(function (db) {
      var store = db.transaction("epg", "readonly").objectStore("epg");
      return requestResult(store.index("sourceChannel").getAll(IDBKeyRange.only([Number(sourceId), String(channelId)])));
    }).then(function (items) { return items.sort(function (a, b) { return a.startMs - b.startMs; }); });
  }

  function programsForName(sourceId, normalizedName) {
    return open().then(function (db) {
      var store = db.transaction("epg", "readonly").objectStore("epg");
      return requestResult(store.index("sourceName").getAll(IDBKeyRange.only([Number(sourceId), String(normalizedName)])));
    }).then(function (items) { return items.sort(function (a, b) { return a.startMs - b.startMs; }); });
  }

  function programsWindow(fromMs, toMs) {
    return open().then(function (db) {
      return new Promise(function (resolve, reject) {
        var result = [];
        var store = db.transaction("epg", "readonly").objectStore("epg");
        var request = store.index("endMs").openCursor(IDBKeyRange.lowerBound(Number(fromMs)));
        request.onsuccess = function (event) {
          var cursor = event.target.result;
          if (!cursor) { resolve(result); return; }
          if (Number(cursor.value.startMs) <= Number(toMs)) result.push(cursor.value);
          cursor.continue();
        };
        request.onerror = function () { reject(request.error); };
      });
    });
  }

  root.PedroflixStorage = {
    open: open, all: all, get: get, put: put, putMany: putMany, remove: remove, clear: clear,
    replaceCatalog: replaceCatalog, removeSourceData: removeSourceData, savePrograms: savePrograms,
    programsFor: programsFor, programsForName: programsForName, programsWindow: programsWindow
  };
}(typeof self !== "undefined" ? self : this));
