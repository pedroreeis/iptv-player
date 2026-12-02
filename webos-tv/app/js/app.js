(function (root) {
  "use strict";
  var Core = root.PedroflixCore;
  var Storage = root.PedroflixStorage;
  var Catalog = root.PedroflixCatalog;
  var Settings = root.PedroflixSettings;
  var Xtream = root.PedroflixXtream;
  var Focus = root.PedroflixFocus;
  var Player = root.PedroflixPlayer;
  var screen = document.getElementById("screen");
  var dialogLayer = document.getElementById("dialog-layer");
  var route = "home";
  var previousRoute = "home";
  var routePayload = null;
  var syncState = null;
  var toastTimer;
  var railLimits = {};
  var railData = {};

  function mediaByKey(key) { return Catalog.state.items.find(function (item) { return item.key === key; }); }
  function sourceById(id) { return Catalog.state.sources.find(function (item) { return Number(item.id) === Number(id); }); }

  function image(item, hero) {
    var url = hero ? (item.backdropUrl || item.posterUrl || item.logoUrl) : (item.posterUrl || item.logoUrl || item.backdropUrl);
    return Core.safeUrl(url) || "";
  }

  function metadata(item) {
    return [item.year, item.durationMinutes ? item.durationMinutes + " min" : "", item.genre, item.rating ? "★ " + item.rating : ""]
      .filter(Boolean).map(Core.escapeHtml).join("<span>•</span>");
  }

  function heroHtml(item) {
    if (!item) return "";
    var guide = item.type === Core.TYPES.LIVE ? Catalog.nowNext(item) : null;
    var description = guide && guide.current ? guide.current.title + (guide.current.description ? " — " + guide.current.description : "") : (item.description || item.category || "Conteúdo disponível na sua fonte IPTV.");
    var backdrop = image(item, true);
    return "<section class=\"hero\">" +
      (backdrop ? "<img class=\"hero-image\" src=\"" + Core.escapeHtml(backdrop) + "\" alt=\"\">" : "") +
      "<div class=\"hero-copy\"><div class=\"eyebrow\">" + (item.type === Core.TYPES.LIVE ? "AGORA NA TV" : item.type === Core.TYPES.SERIES ? "SÉRIE" : "EM DESTAQUE") + "</div>" +
      "<h1>" + Core.escapeHtml(item.title) + "</h1><div class=\"hero-meta\">" + metadata(item) + "</div>" +
      "<p class=\"hero-description\">" + Core.escapeHtml(description) + "</p><div class=\"hero-actions\">" +
      "<button class=\"primary-button focusable\" data-focusable data-action=\"play\" data-key=\"" + item.key + "\">▶ Assistir</button>" +
      "<button class=\"secondary-button focusable\" data-focusable data-action=\"details\" data-key=\"" + item.key + "\">ⓘ Mais informações</button>" +
      "</div></div></section>";
  }

  function cardHtml(item, railId) {
    var poster = item.type === Core.TYPES.MOVIE || item.type === Core.TYPES.SERIES;
    var history = Catalog.historyFor(item);
    var progress = history && history.duration > 0 ? Math.min(100, history.position / history.duration * 100) : 0;
    var guide = item.type === Core.TYPES.LIVE ? Catalog.nowNext(item).current : null;
    return "<button class=\"card focusable " + (poster ? "poster" : "") + "\" data-focusable data-focus-key=\"card:" + item.key + "\" data-action=\"open\" data-key=\"" + item.key + "\" data-rail=\"" + Core.escapeHtml(railId) + "\">" +
      (image(item) ? "<img class=\"card-image\" loading=\"lazy\" src=\"" + Core.escapeHtml(image(item)) + "\" alt=\"\" onerror=\"this.removeAttribute('src')\">" : "<div class=\"card-image\"></div>") +
      (Catalog.isFavorite(item) ? "<span class=\"favorite-badge\">★</span>" : "") +
      (progress > 0 && progress < 96 ? "<span class=\"progress\"><span style=\"width:" + progress.toFixed(1) + "%\"></span></span>" : "") +
      "<span class=\"card-copy\"><span class=\"card-title\">" + Core.escapeHtml(item.title) + "</span><span class=\"card-meta\">" + Core.escapeHtml(guide ? guide.title : (item.year || item.category || item.genre || item.type)) + "</span></span></button>";
  }

  function railHtml(title, items, id) {
    if (!items || !items.length) return "";
    var railId = id || Core.hash(title);
    railData[railId] = items;
    var limit = railLimits[railId] || 30;
    var visible = items.slice(0, limit);
    return "<section class=\"rail\" data-rail-id=\"" + railId + "\"><h2 class=\"rail-title\">" + Core.escapeHtml(title) + "</h2>" +
      "<div class=\"rail-track\">" + visible.map(function (item) { return cardHtml(item, railId); }).join("") + "</div></section>";
  }

  function historyItems(type) {
    return Catalog.state.history.filter(function (entry) {
      var item = mediaByKey(entry.key);
      return item && !entry.completed && entry.position > 5 && (!type || item.type === type);
    }).map(function (entry) { return mediaByKey(entry.key); }).filter(Boolean);
  }

  function favoriteItems(type) {
    return Catalog.state.favorites.map(function (entry) { return mediaByKey(entry.key); }).filter(function (item) { return item && (!type || item.type === type); });
  }

  function groupRails(items, prefix, maxRails) {
    var groups = {};
    items.forEach(function (item) {
      var category = String(item.category || "Sem categoria").trim();
      if (!groups[category]) groups[category] = [];
      if (groups[category].length < 120) groups[category].push(item);
      String(item.genre || "").split(/[,/]/).map(function (value) { return value.trim(); }).filter(Boolean).forEach(function (genre) {
        var key = "Gênero: " + genre;
        if (!groups[key]) groups[key] = [];
        if (groups[key].length < 120) groups[key].push(item);
      });
    });
    return Object.keys(groups).sort(function (a, b) { return groups[b].length - groups[a].length; }).slice(0, maxRails || 16).map(function (title) {
      return { title: title, id: prefix + ":" + Core.normalize(title), items: dedupe(groups[title]) };
    });
  }

  function dedupe(items) {
    var seen = {};
    return items.filter(function (item) { if (seen[item.key]) return false; seen[item.key] = true; return true; });
  }

  function selectHero(items) {
    var withBackdrop = items.filter(function (item) { return !!image(item, true); });
    return withBackdrop[0] || items[0] || null;
  }

  function renderFeed(kind) {
    var items = Catalog.state.items;
    var filtered = kind === "movies" ? items.filter(function (item) { return item.type === Core.TYPES.MOVIE; }) :
      kind === "series" ? items.filter(function (item) { return item.type === Core.TYPES.SERIES; }) : items.filter(function (item) { return item.type !== Core.TYPES.EPISODE; });
    if (!filtered.length) return renderEmpty("Seu catálogo aparecerá aqui", "Adicione ou atualize uma fonte IPTV em Configurações.");
    var hero = selectHero(filtered.slice().sort(function (a, b) { return (b.addedAtMs || 0) - (a.addedAtMs || 0); }));
    var type = kind === "movies" ? Core.TYPES.MOVIE : kind === "series" ? Core.TYPES.SERIES : null;
    var rails = [];
    var continuing = historyItems(type);
    var favorites = favoriteItems(type);
    if (continuing.length) rails.push({ title: "Continuar assistindo", id: kind + ":continue", items: continuing });
    if (favorites.length) rails.push({ title: "Minha lista", id: kind + ":favorites", items: favorites });
    if (kind === "home") {
      var movies = items.filter(function (item) { return item.type === Core.TYPES.MOVIE; });
      var series = items.filter(function (item) { return item.type === Core.TYPES.SERIES; });
      var live = items.filter(function (item) { return item.type === Core.TYPES.LIVE; });
      if (movies.length) rails.push({ title: "Filmes", id: "home:movies", items: movies.slice(0, 80) });
      if (series.length) rails.push({ title: "Séries para maratonar", id: "home:series", items: series.slice(0, 80) });
      if (live.length) rails.push({ title: "Canais ao vivo", id: "home:live", items: live.slice(0, 80) });
      rails = rails.concat(groupRails(filtered, "home", 12));
    } else {
      var recent = filtered.filter(function (item) { return item.addedAtMs; }).sort(function (a, b) { return b.addedAtMs - a.addedAtMs; }).slice(0, 80);
      if (recent.length) rails.push({ title: "Adicionados recentemente", id: kind + ":recent", items: recent });
      rails = rails.concat(groupRails(filtered, kind, 18));
      var years = {};
      filtered.forEach(function (item) { if (/^20\d\d$/.test(item.year || "")) (years[item.year] || (years[item.year] = [])).push(item); });
      Object.keys(years).sort().reverse().slice(0, 5).forEach(function (year) { rails.push({ title: (kind === "movies" ? "Filmes de " : "Séries de ") + year, id: kind + ":year:" + year, items: years[year] }); });
    }
    screen.innerHTML = "<div class=\"screen-content\">" + heroHtml(hero) + "<div class=\"feed\">" + rails.map(function (rail) { return railHtml(rail.title, rail.items, rail.id); }).join("") + "</div></div>";
    bindContentActions();
  }

  function renderEmpty(title, message) {
    screen.innerHTML = "<div class=\"page empty-state\"><div class=\"empty-panel\"><h1>" + Core.escapeHtml(title) + "</h1><p>" + Core.escapeHtml(message) + "</p>" +
      "<button class=\"primary-button focusable\" data-focusable data-route=\"settings\">Configurar listas IPTV</button></div></div>";
    bindRoutes(screen);
  }

  function conventionalTitle(section, category) {
    var raw = String(category || "Sem categoria").trim().replace(/\s+/g, " ");
    var aliases = section === "Filmes" ? ["filme", "filmes", "movie", "movies", "vod"] : section === "Séries" ? ["serie", "series", "show", "shows", "tv series"] : ["tv", "televisao", "canal", "canais", "live", "ao vivo"];
    var value = raw;
    while (true) {
      var parts = value.split(/\s*(?:\||:|\/|[\u2010-\u2015-])\s*/, 2);
      if (parts.length < 2 || aliases.indexOf(Core.normalize(parts[0])) < 0) break;
      value = value.slice(value.indexOf(parts[1]));
    }
    return aliases.indexOf(Core.normalize(value)) >= 0 ? section : section + " | " + value;
  }

  function renderIptv() {
    var sections = [
      { title: "TV", type: Core.TYPES.LIVE }, { title: "Filmes", type: Core.TYPES.MOVIE }, { title: "Séries", type: Core.TYPES.SERIES }
    ];
    var html = "<div class=\"page\"><h1 class=\"page-title\">Meu IPTV</h1><p class=\"page-subtitle\">Catálogo organizado como nas categorias originais do seu provedor.</p>";
    sections.forEach(function (section) {
      var items = Catalog.state.items.filter(function (item) { return item.type === section.type; });
      var grouped = {};
      items.forEach(function (item) {
        var title = conventionalTitle(section.title, item.category);
        var key = Core.normalize(title);
        if (!grouped[key]) grouped[key] = { title: title, items: [] };
        grouped[key].items.push(item);
      });
      Object.keys(grouped).sort().forEach(function (key) { html += railHtml(grouped[key].title, dedupe(grouped[key].items), "iptv:" + section.type + ":" + key); });
    });
    screen.innerHTML = html + "</div>";
    bindContentActions();
  }

  function renderSearch() {
    var scopes = [{ value: "ALL", label: "Tudo" }, { value: Core.TYPES.LIVE, label: "Canais" }, { value: Core.TYPES.MOVIE, label: "Filmes" }, { value: Core.TYPES.SERIES, label: "Séries" }, { value: Core.TYPES.EPISODE, label: "Episódios" }];
    screen.innerHTML = "<div class=\"page\"><h1 class=\"page-title\">Buscar</h1><p class=\"page-subtitle\">Pesquise em todas as fontes ativas ou restrinja por tipo de conteúdo.</p>" +
      "<div class=\"search-toolbar\"><input id=\"search-input\" class=\"search-box focusable\" data-focusable type=\"search\" inputmode=\"search\" placeholder=\"Canal, filme, série, episódio ou categoria\" autocomplete=\"off\">" +
      "<button id=\"voice-search\" class=\"secondary-button focusable\" data-focusable>Busca por voz</button></div>" +
      "<div id=\"search-scopes\" class=\"filter-row\">" + scopes.map(function (scope, index) { return "<button class=\"filter-chip focusable" + (index === 0 ? " is-selected" : "") + "\" data-focusable data-search-scope=\"" + scope.value + "\">" + scope.label + "</button>"; }).join("") + "</div>" +
      "<p id=\"search-count\" class=\"page-subtitle\">Digite ou fale ao menos duas letras.</p><div id=\"search-results\" class=\"results-grid\"></div></div>";
    var input = document.getElementById("search-input");
    var selectedScope = "ALL";
    var timer;
    var searchRevision = 0;
    function runSearch() {
      clearTimeout(timer);
      timer = setTimeout(async function () {
        var revision = ++searchRevision;
        var query = Core.normalize(input.value);
        var results = query.length < 2 ? [] : await Catalog.search(query, selectedScope, 120);
        if (revision !== searchRevision || route !== "search") return;
        var scopeLabel = scopes.find(function (scope) { return scope.value === selectedScope; }).label.toLowerCase();
        document.getElementById("search-count").textContent = query.length < 2 ? "Digite ao menos duas letras." : results.length + " resultado(s) em " + scopeLabel;
        document.getElementById("search-results").innerHTML = results.map(function (item) { return cardHtml(item, "search"); }).join("");
        bindContentActions(document.getElementById("search-results"));
      }, 110);
    }
    input.addEventListener("input", runSearch);
    screen.querySelectorAll("[data-search-scope]").forEach(function (button) {
      button.addEventListener("click", function () {
        selectedScope = button.dataset.searchScope;
        screen.querySelectorAll("[data-search-scope]").forEach(function (item) { item.classList.toggle("is-selected", item === button); });
        runSearch();
      });
    });
    document.getElementById("voice-search").addEventListener("click", function () {
      var Recognition = root.SpeechRecognition || root.webkitSpeechRecognition;
      if (!Recognition) { toast("A busca por voz não está disponível nesta TV. Use o teclado do webOS."); return; }
      var recognition = new Recognition();
      recognition.lang = "pt-BR"; recognition.interimResults = false; recognition.maxAlternatives = 1;
      recognition.onresult = function (event) { input.value = event.results[0][0].transcript || ""; runSearch(); input.focus(); };
      recognition.onerror = function () { toast("Não foi possível reconhecer a voz. Tente novamente ou use o teclado."); };
      try { recognition.start(); toast("Ouvindo… fale o que deseja assistir."); } catch (_) { toast("O microfone não está disponível para este aplicativo."); }
    });
  }

  function renderSettings() {
    var sources = Catalog.state.sources;
    var preferences = Settings.get();
    function preference(key, title, description) {
      var enabled = preferences[key] === true;
      return "<button class=\"preference-row focusable" + (enabled ? " is-enabled" : "") + "\" data-focusable data-setting=\"" + key + "\"><span><strong>" + title + "</strong><small>" + description + "</small></span><b>" + (enabled ? "Ativado" : "Desativado") + "</b></button>";
    }
    var sourceHtml = sources.length ? sources.map(function (source) {
      var error = source.lastError ? " • " + Core.escapeHtml(source.lastError) : "";
      return "<article class=\"source-card\"><h3>" + Core.escapeHtml(source.name) + " <small>" + source.type + "</small></h3>" +
        "<div class=\"source-status\">" + (source.enabled === false ? "Desativada" : "Ativa") + " • " + Number(source.itemCount || 0) + " conteúdos" + error + "</div>" +
        "<div class=\"source-actions\"><button class=\"small-button focusable\" data-focusable data-source-action=\"sync\" data-id=\"" + source.id + "\">Atualizar</button>" +
        (source.epgUrl ? "<button class=\"small-button focusable\" data-focusable data-source-action=\"epg\" data-id=\"" + source.id + "\">Atualizar EPG</button>" : "") +
        "<button class=\"small-button focusable\" data-focusable data-source-action=\"edit\" data-id=\"" + source.id + "\">Editar</button>" +
        "<button class=\"small-button focusable\" data-focusable data-source-action=\"toggle\" data-id=\"" + source.id + "\">" + (source.enabled === false ? "Ativar" : "Desativar") + "</button>" +
        "<button class=\"small-button danger focusable\" data-focusable data-source-action=\"delete\" data-id=\"" + source.id + "\">Remover</button></div></article>";
    }).join("") : "<p class=\"page-subtitle\">Nenhuma fonte cadastrada.</p>";
    var syncHtml = syncState ? "<div class=\"sync-banner\"><div><strong>" + Core.escapeHtml(syncState.message) + "</strong><div>" + syncState.progress + "%</div></div><div class=\"sync-bar\"><span></span></div></div>" : "";
    screen.innerHTML = "<div class=\"page\"><h1 class=\"page-title\">Configurações</h1><p class=\"page-subtitle\">Preferências e fontes IPTV em um único lugar.</p>" + syncHtml +
      "<section class=\"panel preferences-panel\"><h2>Reprodução</h2><div class=\"preference-list\">" +
      preference("resumeProgress", "Retomar filmes e episódios", "Aplica o progresso salvo aos conteúdos sob demanda.") +
      preference("autoPlayNext", "Próximo episódio automático", "Inicia o episódio seguinte quando o atual termina.") +
      preference("resumeLastLive", "Retomar último canal", "Abre o último canal ao iniciar novamente o PEDROFLIX.") +
      preference("diagnosticsEnabled", "Diagnóstico de reprodução", "Mostra resolução, buffer, formato, DVR e reconexões no player.") +
      "</div><div class=\"maintenance-actions\"><button id=\"clear-cache\" class=\"secondary-button focusable\" data-focusable>Limpar cache e dados temporários</button><span id=\"storage-status\" class=\"source-status\">Fontes, favoritos e histórico serão preservados.</span></div></section>" +
      "<div class=\"settings-layout\"><section class=\"panel\"><h2>Adicionar ou editar fonte</h2><form id=\"source-form\">" +
      "<input id=\"source-id\" type=\"hidden\" value=\"\">" +
      "<label class=\"field\"><span>Tipo</span><select id=\"source-type\" class=\"focusable\" data-focusable><option value=\"XTREAM\">Xtream Codes</option><option value=\"M3U\">M3U / M3U8 por URL</option></select></label>" +
      "<label class=\"field\"><span>Nome</span><input id=\"source-name\" class=\"focusable\" data-focusable required placeholder=\"Minha IPTV\"></label>" +
      "<label class=\"field\"><span>URL HTTP ou HTTPS</span><input id=\"source-url\" class=\"focusable\" data-focusable placeholder=\"http://servidor:porta\"></label>" +
      "<div id=\"xtream-fields\" class=\"form-row\"><label class=\"field\"><span>Usuário</span><input id=\"source-user\" class=\"focusable\" data-focusable autocomplete=\"off\"></label><label class=\"field\"><span>Senha</span><input id=\"source-pass\" class=\"focusable\" data-focusable type=\"password\" autocomplete=\"off\"></label></div>" +
      "<label class=\"field\"><span>XMLTV opcional</span><input id=\"source-epg\" class=\"focusable\" data-focusable placeholder=\"http://servidor/epg.xml\"></label>" +
      "<label id=\"m3u-file-field\" class=\"field is-hidden\"><span>Ou arquivo M3U local</span><input id=\"source-file\" class=\"focusable\" data-focusable type=\"file\" accept=\".m3u,.m3u8,text/plain,audio/x-mpegurl\"></label>" +
      "<button type=\"submit\" class=\"primary-button focusable\" data-focusable>Testar, salvar e importar</button></form></section>" +
      "<section class=\"panel\"><h2>Listas IPTV</h2><div class=\"source-list\">" + sourceHtml + "</div></section></div></div>";
    var type = document.getElementById("source-type");
    function updateSourceFields() {
      document.getElementById("xtream-fields").classList.toggle("is-hidden", type.value !== "XTREAM");
      document.getElementById("m3u-file-field").classList.toggle("is-hidden", type.value !== "M3U");
      document.getElementById("source-url").placeholder = type.value === "M3U" ? "URL da playlist ou escolha um arquivo" : "http://servidor:porta";
    }
    type.addEventListener("change", updateSourceFields);
    updateSourceFields();
    document.getElementById("source-form").addEventListener("submit", addSource);
    screen.querySelectorAll("[data-setting]").forEach(function (button) {
      button.addEventListener("click", async function () {
        var key = button.dataset.setting;
        var next = !Settings.get()[key];
        await Settings.set(key, next);
        button.classList.toggle("is-enabled", next);
        button.querySelector("b").textContent = next ? "Ativado" : "Desativado";
        toast("Preferência atualizada.");
      });
    });
    document.getElementById("clear-cache").addEventListener("click", async function () {
      var button = this;
      button.disabled = true; button.textContent = "Limpando…";
      try { await Catalog.clearTemporaryCache(); toast("Cache e transferências temporárias foram limpos."); }
      catch (error) { toast(error.message || "Não foi possível limpar o cache."); }
      button.disabled = false; button.textContent = "Limpar cache e dados temporários";
    });
    if (navigator.storage && navigator.storage.estimate) navigator.storage.estimate().then(function (usage) {
      if (!usage || !usage.usage) return;
      document.getElementById("storage-status").textContent = "Uso local aproximado: " + (usage.usage / 1048576).toFixed(1) + " MB. Fontes, favoritos e histórico serão preservados.";
    }).catch(function () {});
    screen.querySelectorAll("[data-source-action]").forEach(function (button) {
      button.addEventListener("click", function () { sourceAction(button.dataset.sourceAction, Number(button.dataset.id)); });
    });
  }

  async function addSource(event) {
    event.preventDefault();
    var editId = Number(document.getElementById("source-id").value || 0);
    var source = {
      type: document.getElementById("source-type").value, name: document.getElementById("source-name").value.trim() || "Minha IPTV",
      url: document.getElementById("source-url").value.trim(), username: document.getElementById("source-user").value.trim(),
      password: document.getElementById("source-pass").value, epgUrl: document.getElementById("source-epg").value.trim(), enabled: true
    };
    if (editId > 0) source.id = editId;
    var file = document.getElementById("source-file").files[0];
    var existing = editId > 0 ? sourceById(editId) : null;
    if (!source.url && existing && /^local:\/\//i.test(existing.url || "") && !file) source.url = existing.url;
    if (!source.url && !file) { toast("Informe uma URL HTTP/HTTPS ou selecione um arquivo M3U."); return; }
    if (source.type === "M3U" && file) source.url = source.url || "http://local.invalid/playlist.m3u";
    try {
      setSync("Validando dados da fonte…", 4);
      source = await Catalog.saveSource(source);
      if (source.type === "M3U" && file) {
        var text = await readFile(file);
        var parsed = root.PedroflixParsers.parseM3u(text, source.id);
        if (!parsed.items.length) throw new Error("O arquivo M3U não contém canais válidos.");
        await Storage.replaceCatalog(source.id, parsed.items);
        source = Object.assign({}, source, { url: "local://" + file.name, epgUrl: source.epgUrl || parsed.epgUrl, updatedAt: Date.now(), itemCount: parsed.items.length });
        await Storage.put("sources", source);
        await Catalog.load();
        if (source.epgUrl) await Catalog.syncEpg(source, function (message, progress) { setSync(message, progress); });
        syncState = null; render();
      } else if (source.type === "M3U" && /^local:\/\//i.test(source.url)) {
        if (source.epgUrl) await Catalog.syncEpg(source, function (message, progress) { setSync(message, progress); });
        await Catalog.load(); syncState = null; render();
      } else await syncSource(source);
      toast("Fonte importada com sucesso.");
    } catch (error) {
      syncState = null; renderSettings(); toast(error.message || "Não foi possível importar a fonte.");
    }
  }

  function readFile(file) {
    return new Promise(function (resolve, reject) {
      var reader = new FileReader();
      reader.onload = function () { resolve(String(reader.result || "")); };
      reader.onerror = function () { reject(reader.error || new Error("Não foi possível ler o arquivo.")); };
      reader.readAsText(file);
    });
  }

  async function sourceAction(action, id) {
    var source = sourceById(id);
    if (!source) return;
    if (action === "sync") { await syncSource(source); return; }
    if (action === "epg") {
      try { await Catalog.syncEpg(source, function (message, progress) { setSync(message, progress); }); syncState = null; render(); toast("Guia EPG atualizado."); }
      catch (error) { syncState = null; render(); toast(error.message || "Não foi possível atualizar o EPG."); }
      return;
    }
    if (action === "edit") {
      document.getElementById("source-id").value = String(source.id);
      document.getElementById("source-type").value = source.type;
      document.getElementById("source-name").value = source.name || "";
      document.getElementById("source-url").value = /^https?:/i.test(source.url || "") ? source.url : "";
      document.getElementById("source-user").value = source.username || "";
      document.getElementById("source-pass").value = source.password || "";
      document.getElementById("source-epg").value = source.epgUrl || "";
      document.getElementById("xtream-fields").classList.toggle("is-hidden", source.type !== "XTREAM");
      document.getElementById("m3u-file-field").classList.toggle("is-hidden", source.type !== "M3U");
      document.getElementById("source-name").focus();
      screen.scrollTop = 0;
      return;
    }
    if (action === "toggle") { await Catalog.toggleSource(id); render(); return; }
    if (action === "delete") {
      showDialog("<div class=\"dialog\"><h2>Remover " + Core.escapeHtml(source.name) + "?</h2><p>O catálogo desta fonte será removido. Favoritos e histórico de outras fontes permanecem.</p><div class=\"dialog-actions\"><button class=\"dialog-button secondary-button focusable\" data-focusable data-dialog-close>Cancelar</button><button id=\"confirm-delete\" class=\"dialog-button primary-button focusable\" data-focusable>Remover</button></div></div>", function () {
        document.getElementById("confirm-delete").addEventListener("click", async function () { closeDialog(); await Catalog.deleteSource(id); render(); });
      });
    }
  }

  async function syncSource(source) {
    try {
      await Catalog.sync(source, function (message, progress) { setSync(message, progress); });
      syncState = null; render(); toast("Catálogo atualizado.");
    } catch (error) {
      syncState = null;
      await Storage.put("sources", Object.assign({}, source, { lastError: error.message || "Falha na sincronização" }));
      await Catalog.load(); render(); toast(error.message || "Falha ao atualizar a fonte.");
    }
  }

  function setSync(message, progress) { syncState = { message: message, progress: progress }; if (route === "settings") renderSettings(); }

  async function renderDetails(item) {
    var source = Catalog.sourceFor(item);
    if (item.type === Core.TYPES.MOVIE && source && source.type === "XTREAM" && !item.description) {
      try { item = await Xtream.movieDetails(source, item); await Storage.put("catalog", item); } catch (_) {}
    }
    var episodes = [];
    if (item.type === Core.TYPES.SERIES && source && source.type === "XTREAM") {
      var loadingBackdrop = image(item, true);
      screen.innerHTML = (loadingBackdrop ? "<img class=\"details-backdrop\" src=\"" + Core.escapeHtml(loadingBackdrop) + "\" alt=\"\">" : "") +
        "<div class=\"details-shade\"></div><div class=\"details details-loading\"><span class=\"spinner\"></span><h2>Carregando temporadas e episódios…</h2></div>";
      try { episodes = await Catalog.episodesFor(item); } catch (error) { toast("Episódios indisponíveis: " + error.message); }
    }
    routePayload = item;
    var backdrop = image(item, true);
    var html = (backdrop ? "<img class=\"details-backdrop\" src=\"" + Core.escapeHtml(backdrop) + "\" alt=\"\">" : "") + "<div class=\"details-shade\"></div><div class=\"details\"><div class=\"details-copy\">" +
      "<div class=\"eyebrow\">" + Core.escapeHtml(item.category) + "</div><h1>" + Core.escapeHtml(item.title) + "</h1><div class=\"hero-meta\">" + metadata(item) + "</div>" +
      "<p class=\"details-description\">" + Core.escapeHtml(item.description || "Descrição não fornecida pela fonte.") + "</p><div class=\"hero-actions\">" +
      (item.type !== Core.TYPES.SERIES ? "<button class=\"primary-button focusable\" data-focusable data-action=\"play\" data-key=\"" + item.key + "\">▶ Assistir</button>" : "") +
      "<button class=\"secondary-button focusable\" data-focusable data-action=\"favorite\" data-key=\"" + item.key + "\">" + (Catalog.isFavorite(item) ? "✓ Na minha lista" : "+ Minha lista") + "</button></div>" +
      (item.cast ? "<p><strong>Elenco:</strong> " + Core.escapeHtml(item.cast) + "</p>" : "") + (item.director ? "<p><strong>Direção:</strong> " + Core.escapeHtml(item.director) + "</p>" : "") + "</div>";
    if (episodes.length) {
      var seasons = Array.from(new Set(episodes.map(function (ep) { return ep.season; }))).sort(function (a, b) { return Number(a) - Number(b); });
      html += "<section class=\"episode-section\"><h2>Episódios</h2><div class=\"season-tabs\">" + seasons.map(function (season, index) { return "<button class=\"small-button focusable\" data-focusable data-season=\"" + Core.escapeHtml(season) + "\">Temporada " + Core.escapeHtml(season) + (index === 0 ? " ✓" : "") + "</button>"; }).join("") + "</div><div id=\"episode-list\" class=\"episode-list\"></div></section>";
      routePayload = { series: item, episodes: episodes, season: seasons[0] };
    } else if (item.type === Core.TYPES.LIVE) {
      var programs = (await Catalog.loadProgramsFor(item)).filter(function (program) { return program.endMs >= Date.now() - item.catchupDays * 86400000; }).slice(-60);
      if (programs.length) html += "<section class=\"episode-section\"><h2>Programação</h2><div class=\"episode-list\">" + programs.map(function (program) {
        var replay = Core.buildCatchupUrl(item, program);
        return "<button class=\"episode focusable\" data-focusable " + (replay ? "data-replay=\"" + Core.escapeHtml(replay) + "\"" : "disabled") + "><span class=\"episode-number\">" + new Date(program.startMs).toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" }) + "</span><div></div><div><strong>" + Core.escapeHtml(program.title) + "</strong><p>" + Core.escapeHtml(program.description || (replay ? "Disponível no catch-up" : "Sem replay disponível")) + "</p></div></button>";
      }).join("") + "</div></section>";
    }
    screen.innerHTML = html + "</div>";
    bindContentActions();
    if (episodes.length) { bindSeasons(); renderEpisodes(); }
    screen.querySelectorAll("[data-replay]").forEach(function (button) { button.addEventListener("click", function () { Player.open(item, { url: button.dataset.replay, subtitle: "Catch-up" }); }); });
  }

  function bindSeasons() {
    screen.querySelectorAll("[data-season]").forEach(function (button) { button.addEventListener("click", function () { routePayload.season = button.dataset.season; screen.querySelectorAll("[data-season]").forEach(function (item) { item.textContent = item.textContent.replace(" ✓", ""); }); button.textContent += " ✓"; renderEpisodes(); }); });
  }

  function renderEpisodes() {
    var list = routePayload.episodes.filter(function (item) { return item.season === routePayload.season; });
    document.getElementById("episode-list").innerHTML = list.map(function (episode) {
      return "<button class=\"episode focusable\" data-focusable data-episode=\"" + episode.key + "\"><span class=\"episode-number\">" + episode.episodeNumber + "</span>" +
        (image(episode) ? "<img src=\"" + Core.escapeHtml(image(episode)) + "\" alt=\"\">" : "<div></div>") + "<div><strong>" + Core.escapeHtml(episode.title) + "</strong><p>" + Core.escapeHtml(episode.description || "Descrição não fornecida pela fonte.") + "</p></div></button>";
    }).join("");
    document.querySelectorAll("[data-episode]").forEach(function (button) { button.addEventListener("click", function () { var item = routePayload.episodes.find(function (ep) { return ep.key === button.dataset.episode; }); Player.open(item, { queue: routePayload.episodes }); }); });
  }

  function bindContentActions(scope) {
    var parent = scope || screen;
    parent.querySelectorAll("[data-action]").forEach(function (button) {
      button.addEventListener("click", async function () {
        var item = mediaByKey(button.dataset.key) || (routePayload && routePayload.episodes && routePayload.episodes.find(function (entry) { return entry.key === button.dataset.key; }));
        if (!item) return;
        if (button.dataset.action === "play") {
          if (item.type === Core.TYPES.SERIES) { navigate("details", item); return; }
          Player.open(item, item.type === Core.TYPES.LIVE ? { queue: Catalog.state.items.filter(function (entry) { return entry.type === Core.TYPES.LIVE; }) } : {}); return;
        }
        if (button.dataset.action === "details" || button.dataset.action === "open") { navigate("details", item); return; }
        if (button.dataset.action === "favorite") { await Catalog.toggleFavorite(item); renderDetails(item); }
      });
    });
    parent.querySelectorAll(".card").forEach(function (card) {
      card.addEventListener("focus", function () {
        var track = card.parentElement;
        if (track && card === track.children[track.children.length - 5]) growRail(card.dataset.rail, track);
      });
    });
  }

  function growRail(id, track) {
    var section = track.closest("[data-rail-id]");
    if (!section) return;
    var items = railData[id] || [];
    var previous = railLimits[id] || 30;
    var next = Math.min(items.length, previous + 24);
    if (next <= previous) return;
    items.slice(previous, next).forEach(function (item) {
      var holder = document.createElement("div");
      holder.innerHTML = cardHtml(item, id);
      var card = holder.firstElementChild;
      track.appendChild(card);
    });
    railLimits[id] = next;
    bindContentActions(track);
  }

  function render() {
    railData = {};
    document.querySelectorAll("[data-route]").forEach(function (item) { item.classList.toggle("is-active", item.dataset.route === route); });
    if (!Catalog.state.sources.length && route !== "settings") { renderEmpty("Bem-vindo ao PEDROFLIX", "Adicione uma fonte Xtream Codes ou M3U para começar."); Focus.initial(route); return; }
    if (route === "home" || route === "movies" || route === "series") renderFeed(route);
    else if (route === "iptv") renderIptv();
    else if (route === "search") renderSearch();
    else if (route === "settings") renderSettings();
    else if (route === "details" && routePayload) { renderDetails(routePayload); return; }
    bindRoutes(screen);
    Focus.initial(route, route === "search" ? "#search-input" : null);
  }

  function navigate(next, payload) {
    if (next !== route) previousRoute = route;
    route = next;
    routePayload = payload || null;
    screen.scrollTop = 0;
    render();
  }

  function bindRoutes(scope) {
    (scope || document).querySelectorAll("[data-route]").forEach(function (button) { button.addEventListener("click", function () { navigate(button.dataset.route); }); });
  }

  function showDialog(html, afterRender) {
    dialogLayer.innerHTML = html;
    dialogLayer.classList.remove("is-hidden");
    dialogLayer.querySelectorAll("[data-dialog-close]").forEach(function (button) { button.addEventListener("click", closeDialog); });
    if (afterRender) afterRender(dialogLayer);
    Focus.focus(dialogLayer.querySelector("[data-focusable]"), false);
  }
  function closeDialog() { dialogLayer.classList.add("is-hidden"); dialogLayer.innerHTML = ""; Player.showHud(true); }

  function toast(message) {
    var element = document.getElementById("toast");
    element.textContent = message; element.classList.remove("is-hidden"); clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { element.classList.add("is-hidden"); }, 4500);
  }

  function handleKey(event) {
    if (Player.isOpen()) return;
    if (!dialogLayer.classList.contains("is-hidden") && (event.keyCode === 461 || event.keyCode === 27)) { event.preventDefault(); closeDialog(); return; }
    if (event.target && /^(INPUT|SELECT|TEXTAREA)$/.test(event.target.tagName)) {
      if (event.keyCode === 461 || event.keyCode === 27) { event.target.blur(); event.preventDefault(); }
      return;
    }
    var direction = Focus.keyDirection(event.keyCode);
    if (direction) { event.preventDefault(); Focus.move(direction, dialogLayer.classList.contains("is-hidden") ? document : dialogLayer); return; }
    if (event.keyCode === 13 && document.activeElement && document.activeElement.click) { event.preventDefault(); document.activeElement.click(); return; }
    if (event.keyCode === 461 || event.keyCode === 27) {
      event.preventDefault();
      if (route === "details") navigate(previousRoute && previousRoute !== "details" ? previousRoute : "home"); else if (route !== "home") navigate("home");
      else if (typeof PalmServiceBridge !== "undefined") showDialog("<div class=\"dialog\"><h2>Sair do PEDROFLIX?</h2><div class=\"dialog-actions\"><button class=\"dialog-button secondary-button focusable\" data-focusable data-dialog-close>Continuar</button><button id=\"exit-app\" class=\"dialog-button primary-button focusable\" data-focusable>Sair</button></div></div>", function () { document.getElementById("exit-app").addEventListener("click", function () { window.close(); }); });
    }
  }

  function applyPerformanceProfile() {
    var memory = Number(navigator.deviceMemory || 0);
    if (memory && memory <= 1) document.documentElement.classList.add("performance-lite");
  }

  async function boot() {
    applyPerformanceProfile();
    bindRoutes(document.getElementById("topbar"));
    document.addEventListener("keydown", handleKey);
    Player.init(function () { Focus.initial(route); });
    setInterval(function () { document.getElementById("clock").textContent = new Date().toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" }); }, 1000);
    try {
      await Promise.all([Settings.load(), Catalog.load()]);
      render();
      setTimeout(function () {
        var preferences = Settings.get();
        var lastLive = preferences.resumeLastLive ? mediaByKey(preferences.lastLiveKey) : null;
        if (lastLive && lastLive.type === Core.TYPES.LIVE) Player.open(lastLive, { queue: Catalog.state.items.filter(function (item) { return item.type === Core.TYPES.LIVE; }) });
        Catalog.refreshStaleEpg().then(function (count) { if (count > 0 && !Player.isOpen()) { render(); toast(count + " guia(s) EPG atualizado(s) em segundo plano."); } });
      }, 1900);
    }
    catch (error) { renderEmpty("Falha ao abrir o armazenamento", error.message); }
    setTimeout(function () { document.getElementById("splash").classList.add("is-finished"); setTimeout(function () { document.getElementById("splash").classList.add("is-hidden"); Focus.initial(route); }, 450); }, 1500);
  }

  root.PedroflixApp = { navigate: navigate, render: render, showDialog: showDialog, closeDialog: closeDialog, toast: toast };
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", boot); else boot();
}(typeof self !== "undefined" ? self : this));
