(function (root) {
  "use strict";
  var Core = root.PedroflixCore;
  var Catalog = root.PedroflixCatalog;
  var Settings = root.PedroflixSettings;
  var Focus = root.PedroflixFocus;
  var video;
  var screen;
  var hud;
  var current = null;
  var queue = [];
  var activeConfig = {};
  var hudTimer = null;
  var historyTimer = null;
  var retryTimer = null;
  var stallTimer = null;
  var fallbackTried = false;
  var retryCount = 0;
  var lastProgressAt = 0;
  var nextShownKey = "";
  var onClose = function () {};

  function $(id) { return document.getElementById(id); }
  function isOpen() { return screen && !screen.classList.contains("is-hidden"); }

  function init(callback) {
    onClose = callback || onClose;
    video = $("video"); screen = $("player-screen"); hud = $("player-hud");
    $("play-pause").addEventListener("click", toggle);
    $("rewind").addEventListener("click", function () { seekBy(-15); });
    $("forward").addEventListener("click", function () { seekBy(15); });
    $("go-live").addEventListener("click", goLive);
    $("tracks").addEventListener("click", showTracks);
    $("retry-player").addEventListener("click", function () { recover(true); });
    $("close-player").addEventListener("click", close);
    $("timeline").addEventListener("input", scrub);
    ["loadstart", "waiting", "stalled"].forEach(function (event) { video.addEventListener(event, bufferingStarted); });
    ["playing", "canplay"].forEach(function (event) { video.addEventListener(event, playbackReady); });
    video.addEventListener("loadedmetadata", applyPreferredTracks);
    video.addEventListener("timeupdate", update);
    video.addEventListener("durationchange", update);
    video.addEventListener("play", updatePlayState);
    video.addEventListener("pause", updatePlayState);
    video.addEventListener("ended", ended);
    video.addEventListener("error", playbackError);
    document.addEventListener("keydown", handleKey, true);
    document.addEventListener("mousemove", function () { if (isOpen()) showHud(); });
    root.addEventListener("online", function () { if (isOpen() && current && video.paused) recover(false); });
    configureMediaSession();
  }

  async function open(item, options) {
    var config = options || {};
    clearInterval(historyTimer); historyTimer = null;
    clearTimeout(retryTimer); clearTimeout(stallTimer);
    current = item;
    queue = config.queue || [];
    activeConfig = config;
    fallbackTried = false;
    retryCount = 0;
    nextShownKey = "";
    lastProgressAt = Date.now();
    screen.classList.remove("is-hidden");
    document.body.classList.add("player-open");
    $("hud-title").textContent = item.title;
    $("hud-eyebrow").textContent = item.type === Core.TYPES.LIVE ? "TV AO VIVO" : item.type === Core.TYPES.EPISODE ? "EPISÓDIO" : "PEDROFLIX";
    $("hud-subtitle").textContent = config.subtitle || item.description || item.category || "";
    $("player-error").classList.add("is-hidden");
    $("next-episode").classList.add("is-hidden");
    video.src = config.url || item.streamUrl;
    video.load();
    try {
      await video.play();
      var history = Catalog.historyFor(item);
      var resume = Settings.get().resumeProgress ? Number(config.resumePosition || (history && history.position) || 0) : 0;
      if (resume > 10 && item.type !== Core.TYPES.LIVE) {
        var seekResume = function () { if (isFinite(video.duration) && resume < video.duration - 20) video.currentTime = resume; };
        if (video.readyState >= 1) seekResume(); else video.addEventListener("loadedmetadata", seekResume, { once: true });
      }
    } catch (error) { showError("Não foi possível iniciar a reprodução. " + friendlyError(error)); }
    if (item.type === Core.TYPES.LIVE) Settings.saveLastLive(item).catch(function () {});
    updateMediaSession();
    showHud();
    historyTimer = setInterval(persist, 10000);
  }

  function close() {
    if (!isOpen()) return;
    persist();
    clearInterval(historyTimer); historyTimer = null;
    clearTimeout(hudTimer); clearTimeout(retryTimer); clearTimeout(stallTimer);
    video.pause();
    video.removeAttribute("src");
    video.load();
    screen.classList.add("is-hidden");
    document.body.classList.remove("player-open");
    var previous = current;
    current = null; queue = []; activeConfig = {};
    onClose(previous);
  }

  function toggle() {
    if (video.paused) video.play().catch(function (error) { showError(friendlyError(error)); }); else video.pause();
    showHud();
  }

  function seekBy(seconds) {
    if (!video || !isFinite(video.currentTime)) return;
    var min = 0;
    var max = isFinite(video.duration) ? video.duration : video.currentTime + seconds;
    if (video.seekable && video.seekable.length) { min = video.seekable.start(0); max = video.seekable.end(video.seekable.length - 1); }
    video.currentTime = Math.max(min, Math.min(max, video.currentTime + seconds));
    showHud();
  }

  function goLive() {
    if (video.seekable && video.seekable.length) video.currentTime = Math.max(video.seekable.start(0), video.seekable.end(video.seekable.length - 1) - 1);
    showHud();
  }

  function scrub(event) {
    var value = Number(event.target.value) / 1000;
    var start = 0;
    var end = video.duration;
    if (video.seekable && video.seekable.length) { start = video.seekable.start(0); end = video.seekable.end(video.seekable.length - 1); }
    if (isFinite(end) && end > start) video.currentTime = start + value * (end - start);
    showHud();
  }

  function update() {
    if (!current) return;
    var start = 0;
    var end = video.duration;
    var seekable = video.seekable && video.seekable.length;
    if (seekable) { start = video.seekable.start(0); end = video.seekable.end(video.seekable.length - 1); }
    var duration = end - start;
    var position = video.currentTime - start;
    $("timeline").value = isFinite(duration) && duration > 0 ? String(Math.max(0, Math.min(1000, position / duration * 1000))) : "0";
    $("hud-position").textContent = Core.formatTime(Math.max(0, position));
    $("hud-duration").textContent = current.type === Core.TYPES.LIVE ? (seekable ? "−" + Core.formatTime(Math.max(0, end - video.currentTime)) : "AO VIVO") : Core.formatTime(video.duration);
    var behindLive = current.type === Core.TYPES.LIVE && seekable && end - video.currentTime > 8;
    $("go-live").classList.toggle("is-hidden", !behindLive);
    if (current.type === Core.TYPES.EPISODE && isFinite(video.duration) && video.duration - video.currentTime <= 20) showNext();
    if (video.currentTime > 0) lastProgressAt = Date.now();
    updateDiagnostics(seekable, end);
  }

  function updatePlayState() { $("play-pause").textContent = video.paused ? "Reproduzir" : "Pausar"; }

  function showHud(focusControls) {
    if (!isOpen()) return;
    hud.classList.remove("is-dimmed");
    clearTimeout(hudTimer);
    hudTimer = setTimeout(function () { if (!video.paused && $("player-error").classList.contains("is-hidden")) hud.classList.add("is-dimmed"); }, 4800);
    if (focusControls) Focus.focus($("play-pause"), false);
  }

  function nextEpisode() {
    var index = queue.findIndex(function (item) { return current && item.key === current.key; });
    return index >= 0 ? queue[index + 1] : null;
  }

  function showNext() {
    var next = nextEpisode();
    if (!next || nextShownKey === next.key) return;
    nextShownKey = next.key;
    var panel = $("next-episode");
    var autoplay = Settings.get().autoPlayNext;
    panel.innerHTML = "<strong>A seguir</strong><div>" + Core.escapeHtml(next.title) + "</div><small>" +
      (autoplay ? "Reprodução automática ao terminar" : "Próximo episódio disponível") + "</small>" +
      (!autoplay ? "<button id=\"play-next-now\" class=\"small-button focusable\" data-focusable>Assistir agora</button>" : "");
    var button = panel.querySelector("#play-next-now");
    if (button) button.addEventListener("click", function () { open(next, { queue: queue }); });
    panel.classList.remove("is-hidden");
  }

  function ended() {
    persist(true);
    var next = nextEpisode();
    if (next && Settings.get().autoPlayNext) open(next, { queue: queue }); else showHud(true);
  }

  function persist(completed) {
    if (!current || current.type === Core.TYPES.LIVE || !isFinite(video.duration) || video.duration <= 0) return;
    Catalog.saveHistory(current, video.currentTime || 0, video.duration, !!completed).catch(function () {});
  }

  function playbackError() {
    if (!current) return;
    var parsed = Core.parseXtreamStreamUrl(video.currentSrc || current.streamUrl);
    if (!fallbackTried && parsed && parsed.type === "live") {
      fallbackTried = true;
      var alternate = parsed.baseUrl + "/live/" + parsed.username + "/" + parsed.password + "/" + parsed.id + "." + (parsed.extension.toLowerCase() === "m3u8" ? "ts" : "m3u8");
      video.src = alternate; video.load(); video.play().catch(function () {});
      return;
    }
    var code = video.error ? video.error.code : 0;
    if (retryCount < 2 && navigator.onLine !== false) {
      scheduleRecovery("Falha de reprodução" + (code ? " (erro " + code + ")" : ""));
      return;
    }
    showError("Não foi possível reproduzir este conteúdo" + (code ? " (erro " + code + ")" : "") + ". Verifique formato, codec e disponibilidade da fonte.");
  }

  function friendlyError(error) { return error && error.message ? error.message : "Formato ou stream indisponível."; }
  function showError(message) {
    $("buffering").classList.add("is-hidden");
    $("player-error-text").textContent = message;
    $("player-error").classList.remove("is-hidden");
    showHud();
    Focus.focus($("retry-player"), false);
  }

  function bufferingStarted() {
    if (!isOpen()) return;
    $("buffering").classList.remove("is-hidden");
    clearTimeout(stallTimer);
    stallTimer = setTimeout(function () {
      if (isOpen() && !video.paused && Date.now() - lastProgressAt > 10000 && retryCount < 2) scheduleRecovery("A transmissão parou de responder");
    }, 12000);
  }

  function playbackReady() {
    clearTimeout(stallTimer);
    $("buffering").classList.add("is-hidden");
    $("player-error").classList.add("is-hidden");
    applyPreferredTracks();
  }

  function scheduleRecovery(reason) {
    clearTimeout(retryTimer);
    retryCount += 1;
    var seconds = retryCount === 1 ? 2 : 4;
    showError(reason + ". Reconectando em " + seconds + " segundos…");
    retryTimer = setTimeout(function () { recover(false); }, seconds * 1000);
  }

  function recover(manual) {
    if (!current) return;
    clearTimeout(retryTimer); clearTimeout(stallTimer);
    if (manual) retryCount = 0;
    var position = current.type === Core.TYPES.LIVE ? 0 : Number(video.currentTime || 0);
    var source = video.currentSrc || activeConfig.url || current.streamUrl;
    $("player-error").classList.add("is-hidden");
    $("buffering").classList.remove("is-hidden");
    video.src = source;
    video.load();
    var restore = function () { if (position > 10 && isFinite(video.duration) && position < video.duration - 5) video.currentTime = position; };
    video.addEventListener("loadedmetadata", restore, { once: true });
    video.play().catch(function (error) { showError("A reconexão falhou. " + friendlyError(error)); });
  }

  function updateDiagnostics(seekable, end) {
    var element = $("player-diagnostics");
    if (!Settings.get().diagnosticsEnabled) { element.classList.add("is-hidden"); return; }
    var buffered = 0;
    if (video.buffered && video.buffered.length) buffered = Math.max(0, video.buffered.end(video.buffered.length - 1) - video.currentTime);
    var source = Core.parseXtreamStreamUrl(video.currentSrc || "");
    var format = source ? source.extension.toUpperCase() : String(current.extension || "AUTO").toUpperCase();
    element.textContent = (video.paused ? "Pausado" : video.readyState < 3 ? "Buffering" : "Reproduzindo") +
      " • " + (video.videoWidth ? video.videoWidth + "×" + video.videoHeight : "resolução pendente") +
      " • " + format + " • buffer " + buffered.toFixed(1) + "s" +
      (seekable && current.type === Core.TYPES.LIVE ? " • DVR " + Core.formatTime(Math.max(0, end - video.seekable.start(0))) : "") +
      (retryCount ? " • reconexão " + retryCount : "");
    element.classList.remove("is-hidden");
  }

  function trackIdentity(track, index) { return String(track.language || track.label || ("index:" + index)).toLowerCase().slice(0, 20); }

  function applyPreferredTracks() {
    var preferences = Settings.get();
    var audio = video.audioTracks ? Array.prototype.slice.call(video.audioTracks) : [];
    var texts = video.textTracks ? Array.prototype.slice.call(video.textTracks) : [];
    if (preferences.preferredAudioLanguage !== "auto") {
      var audioIndex = audio.findIndex(function (track, index) { return trackIdentity(track, index) === preferences.preferredAudioLanguage; });
      if (audioIndex >= 0) audio.forEach(function (track, index) { track.enabled = index === audioIndex; });
    }
    texts.forEach(function (track, index) {
      track.mode = preferences.preferredSubtitleLanguage !== "off" && trackIdentity(track, index) === preferences.preferredSubtitleLanguage ? "showing" : "disabled";
    });
  }

  function showTracks() {
    var audio = video.audioTracks ? Array.prototype.slice.call(video.audioTracks) : [];
    var texts = video.textTracks ? Array.prototype.slice.call(video.textTracks) : [];
    var html = "<div class=\"dialog\"><h2>Áudio e legendas</h2><div class=\"track-list\">";
    if (!audio.length && !texts.length) html += "<p>Nenhuma faixa selecionável foi exposta pelo player desta TV.</p>";
    audio.forEach(function (track, index) { html += "<button class=\"track-option focusable\" data-focusable data-audio=\"" + index + "\">Áudio: " + Core.escapeHtml(track.label || track.language || ("Faixa " + (index + 1))) + (track.enabled ? " ✓" : "") + "</button>"; });
    html += "<button class=\"track-option focusable\" data-focusable data-text=\"-1\">Legendas: desativadas</button>";
    texts.forEach(function (track, index) { html += "<button class=\"track-option focusable\" data-focusable data-text=\"" + index + "\">Legendas: " + Core.escapeHtml(track.label || track.language || ("Faixa " + (index + 1))) + (track.mode === "showing" ? " ✓" : "") + "</button>"; });
    html += "</div><div class=\"dialog-actions\"><button class=\"dialog-button secondary-button focusable\" data-focusable data-dialog-close>Fechar</button></div></div>";
    root.PedroflixApp.showDialog(html, function (layer) {
      layer.querySelectorAll("[data-audio]").forEach(function (button) {
        button.addEventListener("click", function () {
          var selected = Number(button.dataset.audio);
          audio.forEach(function (track, index) { track.enabled = index === selected; });
          Settings.set("preferredAudioLanguage", trackIdentity(audio[selected], selected));
          showTracks();
        });
      });
      layer.querySelectorAll("[data-text]").forEach(function (button) {
        button.addEventListener("click", function () {
          var selected = Number(button.dataset.text);
          texts.forEach(function (track, index) { track.mode = index === selected ? "showing" : "disabled"; });
          Settings.set("preferredSubtitleLanguage", selected < 0 ? "off" : trackIdentity(texts[selected], selected));
          root.PedroflixApp.closeDialog(); showHud(true);
        });
      });
    });
  }

  function configureMediaSession() {
    if (!navigator.mediaSession || !navigator.mediaSession.setActionHandler) return;
    [["play", function () { if (isOpen()) video.play(); }], ["pause", function () { if (isOpen()) video.pause(); }],
      ["seekbackward", function (details) { seekBy(-(details.seekOffset || 15)); }], ["seekforward", function (details) { seekBy(details.seekOffset || 15); }]]
      .forEach(function (entry) { try { navigator.mediaSession.setActionHandler(entry[0], entry[1]); } catch (_) {} });
  }

  function updateMediaSession() {
    if (!navigator.mediaSession || typeof MediaMetadata === "undefined" || !current) return;
    try {
      navigator.mediaSession.metadata = new MediaMetadata({ title: current.title, artist: current.category || "PEDROFLIX", artwork: current.posterUrl ? [{ src: current.posterUrl }] : [] });
    } catch (_) {}
  }

  function switchQueue(offset) {
    if (!current || current.type !== Core.TYPES.LIVE || !queue.length) return false;
    var index = queue.findIndex(function (item) { return item.key === current.key; });
    if (index < 0) return false;
    var next = queue[(index + offset + queue.length) % queue.length];
    open(next, { queue: queue });
    return true;
  }

  function handleKey(event) {
    if (!isOpen()) return;
    var code = event.keyCode;
    var dialog = document.getElementById("dialog-layer");
    if (dialog && !dialog.classList.contains("is-hidden")) {
      if (code === 461 || code === 27) { event.preventDefault(); event.stopImmediatePropagation(); root.PedroflixApp.closeDialog(); return; }
      var dialogDirection = Focus.keyDirection(code);
      if (dialogDirection) { event.preventDefault(); event.stopImmediatePropagation(); Focus.move(dialogDirection, dialog); return; }
      if (code === 13 && document.activeElement && document.activeElement.click) { event.preventDefault(); event.stopImmediatePropagation(); document.activeElement.click(); return; }
      return;
    }
    if (code === 461 || code === 27) { event.preventDefault(); event.stopImmediatePropagation(); close(); return; }
    if (code === 415) { event.preventDefault(); video.play(); showHud(); return; }
    if (code === 19 || code === 413) { event.preventDefault(); video.pause(); showHud(true); return; }
    if (code === 412) { event.preventDefault(); seekBy(-15); return; }
    if (code === 417) { event.preventDefault(); seekBy(15); return; }
    if (code === 427 && switchQueue(1)) { event.preventDefault(); return; }
    if (code === 428 && switchQueue(-1)) { event.preventDefault(); return; }
    if (hud.classList.contains("is-dimmed")) {
      if (code === 37) { event.preventDefault(); seekBy(-15); return; }
      if (code === 39) { event.preventDefault(); seekBy(15); return; }
      if (code === 38 || code === 40) { event.preventDefault(); showHud(true); return; }
      if (code === 13) { event.preventDefault(); toggle(); Focus.focus($("play-pause"), false); return; }
    }
    if (document.activeElement === $("timeline") && (code === 37 || code === 39)) { event.preventDefault(); seekBy(code === 37 ? -15 : 15); return; }
    if ([37,38,39,40].indexOf(code) >= 0) { event.preventDefault(); showHud(); Focus.move(Focus.keyDirection(code), screen); }
  }

  root.PedroflixPlayer = { init: init, open: open, close: close, isOpen: isOpen, showHud: showHud };
}(typeof self !== "undefined" ? self : this));
