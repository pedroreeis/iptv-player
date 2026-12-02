(function (root, factory) {
  var api = factory(root.PedroflixCore, root.PedroflixNetwork);
  if (typeof module === "object" && module.exports) module.exports = api;
  root.PedroflixXtream = api;
}(typeof self !== "undefined" ? self : this, function (Core, Network) {
  "use strict";

  function endpoint(source, action, extra) {
    var base = String(source.url || "").replace(/\/+$/, "") + "/player_api.php?username=" + encodeURIComponent(source.username) + "&password=" + encodeURIComponent(source.password);
    if (action) base += "&action=" + encodeURIComponent(action);
    Object.keys(extra || {}).forEach(function (key) { base += "&" + encodeURIComponent(key) + "=" + encodeURIComponent(extra[key]); });
    return base;
  }

  function streamUrl(source, type, id, extension) {
    return String(source.url || "").replace(/\/+$/, "") + "/" + type + "/" + encodeURIComponent(source.username) + "/" + encodeURIComponent(source.password) + "/" + encodeURIComponent(id) + "." + extension;
  }

  async function request(source, action, extra) {
    return Network.json(endpoint(source, action, extra), { timeoutMs: 60000, maxBytes: 96 * 1024 * 1024, headers: { "Accept": "application/json,text/plain,*/*" } });
  }

  function categoryMap(rows) {
    var map = {};
    if (!Array.isArray(rows)) return map;
    rows.forEach(function (row) { map[String(row.category_id)] = row.category_name || "Sem categoria"; });
    return map;
  }

  function firstImage(value) {
    if (Array.isArray(value)) return value.find(function (item) { return !!item; }) || "";
    if (typeof value === "string") return value.replace(/^\s*\[\s*["']?/, "").replace(/["']?\s*\]\s*$/, "").split(",")[0].trim();
    return "";
  }

  function epoch(value) {
    var number = Number(value || 0);
    return number > 0 ? number * 1000 : 0;
  }

  async function verify(source) {
    var response = await request(source, "", {});
    var user = response && response.user_info;
    if (!user || String(user.auth) !== "1" || /^disabled$/i.test(String(user.status || ""))) throw new Error("Credenciais inválidas ou conta desativada.");
    var formats = Array.isArray(user.allowed_output_formats) ? user.allowed_output_formats.map(function (item) { return String(item).toLowerCase(); }) : [];
    return { liveExtension: formats.indexOf("m3u8") >= 0 ? "m3u8" : (formats.indexOf("ts") >= 0 ? "ts" : "m3u8"), expiresAt: user.exp_date || "" };
  }

  async function catalog(source, progress) {
    var account = await verify(source);
    if (progress) progress("Credenciais validadas. Carregando categorias…", 15);
    var categoryResults = await Promise.all([
      request(source, "get_live_categories").catch(function () { return []; }),
      request(source, "get_vod_categories").catch(function () { return []; }),
      request(source, "get_series_categories").catch(function () { return []; })
    ]);
    var liveCategories = categoryMap(categoryResults[0]);
    var movieCategories = categoryMap(categoryResults[1]);
    var seriesCategories = categoryMap(categoryResults[2]);
    if (progress) progress("Categorias recebidas. Sincronizando catálogo…", 30);
    var items = [];
    var liveRows = await request(source, "get_live_streams");
    (Array.isArray(liveRows) ? liveRows : []).forEach(function (row) {
      var id = String(row.stream_id || "");
      if (!id) return;
      var ext = /^(m3u8|ts)$/i.test(row.container_extension || "") ? String(row.container_extension).toLowerCase() : account.liveExtension;
      items.push(Core.createMedia({
        id: "live:" + id, sourceId: source.id, type: Core.TYPES.LIVE, title: row.name || "Canal sem nome",
        streamUrl: streamUrl(source, "live", id, ext), category: liveCategories[String(row.category_id)] || "Sem categoria",
        logoUrl: row.stream_icon, epgId: row.epg_channel_id, catchupMode: String(row.tv_archive) === "1" ? "xtream" : "",
        catchupDays: Math.max(0, Math.min(31, Number(row.tv_archive_duration || 0))), extension: ext, addedAtMs: epoch(row.added)
      }));
    });
    liveRows = null;
    if (progress) progress("Canais carregados. Sincronizando filmes…", 42);
    var movieRows = await request(source, "get_vod_streams").catch(function () { return []; });
    (Array.isArray(movieRows) ? movieRows : []).forEach(function (row) {
      var id = String(row.stream_id || "");
      if (!id) return;
      var ext = row.container_extension || "mp4";
      items.push(Core.createMedia({
        id: "movie:" + id, sourceId: source.id, type: Core.TYPES.MOVIE, title: row.name || "Filme sem título",
        streamUrl: streamUrl(source, "movie", id, ext), category: movieCategories[String(row.category_id)] || "Sem categoria",
        posterUrl: row.stream_icon, logoUrl: row.stream_icon, year: row.year, rating: row.rating_5based || row.rating,
        extension: ext, addedAtMs: epoch(row.added)
      }));
    });
    movieRows = null;
    if (progress) progress("Filmes carregados. Sincronizando séries…", 54);
    var seriesRows = await request(source, "get_series").catch(function () { return []; });
    (Array.isArray(seriesRows) ? seriesRows : []).forEach(function (row) {
      var id = String(row.series_id || "");
      if (!id) return;
      items.push(Core.createMedia({
        id: "series:" + id, seriesId: id, sourceId: source.id, type: Core.TYPES.SERIES, title: row.name || "Série sem título",
        category: seriesCategories[String(row.category_id)] || "Sem categoria", posterUrl: row.cover, logoUrl: row.cover,
        description: row.plot, year: row.year || String(row.releaseDate || "").slice(0, 4), durationMinutes: Number(row.episode_run_time || 0) || null,
        genre: row.genre, rating: row.rating, backdropUrl: firstImage(row.backdrop_path), cast: row.cast, director: row.director,
        addedAtMs: epoch(row.last_modified || row.added)
      }));
    });
    seriesRows = null;
    return items;
  }

  async function episodes(source, series) {
    var id = String(series.seriesId || series.id || "").replace(/^series:/, "");
    var response = await request(source, "get_series_info", { series_id: id });
    var info = response.info || {};
    var result = [];
    Object.keys(response.episodes || {}).forEach(function (season) {
      var list = response.episodes[season];
      if (!Array.isArray(list)) return;
      list.forEach(function (episode, index) {
        var episodeId = String(episode.id || "");
        if (!episodeId) return;
        var details = episode.info || {};
        var number = Number(episode.episode_num || index + 1);
        var ext = episode.container_extension || "mp4";
        result.push(Core.createMedia({
          id: "episode:" + id + ":" + season + ":" + episodeId, seriesId: id, sourceId: source.id, type: Core.TYPES.EPISODE,
          title: episode.title || ("Episódio " + number), streamUrl: streamUrl(source, "series", episodeId, ext), category: String(season),
          season: String(season), episodeNumber: number, description: details.plot, posterUrl: details.movie_image || info.cover,
          year: String(details.releasedate || "").slice(0, 4), durationMinutes: Core.parseDuration(details.duration_secs || details.duration),
          rating: details.rating, backdropUrl: firstImage(info.backdrop_path), extension: ext
        }));
      });
    });
    return result.sort(function (a, b) { return Number(a.season) - Number(b.season) || a.episodeNumber - b.episodeNumber; });
  }

  async function movieDetails(source, movie) {
    var id = String(movie.id || "").replace(/^movie:/, "");
    var response = await request(source, "get_vod_info", { vod_id: id });
    var info = response.info || {};
    var data = response.movie_data || {};
    return Object.assign({}, movie, {
      description: info.plot || info.description || movie.description, posterUrl: info.movie_image || data.stream_icon || movie.posterUrl,
      backdropUrl: firstImage(info.backdrop_path) || movie.backdropUrl, year: String(info.releasedate || data.year || movie.year || "").slice(0, 4),
      durationMinutes: Core.parseDuration(info.duration_secs || info.duration) || movie.durationMinutes,
      genre: info.genre || movie.genre, rating: info.rating || data.rating || movie.rating, cast: info.cast || movie.cast, director: info.director || movie.director
    });
  }

  function xmltvUrl(source) {
    return String(source.url || "").replace(/\/+$/, "") + "/xmltv.php?username=" + encodeURIComponent(source.username) + "&password=" + encodeURIComponent(source.password);
  }

  return { endpoint: endpoint, streamUrl: streamUrl, verify: verify, catalog: catalog, episodes: episodes, movieDetails: movieDetails, xmltvUrl: xmltvUrl };
}));
