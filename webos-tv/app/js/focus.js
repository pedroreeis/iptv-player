(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  root.PedroflixFocus = api;
}(typeof self !== "undefined" ? self : this, function () {
  "use strict";
  var memory = {};
  var activeRoute = "home";

  function visible(element) {
    if (!element || element.disabled || element.getAttribute("aria-hidden") === "true") return false;
    var rect = element.getBoundingClientRect();
    var style = window.getComputedStyle(element);
    return rect.width > 0 && rect.height > 0 && style.display !== "none" && style.visibility !== "hidden";
  }

  function candidates(scope) {
    return Array.prototype.slice.call((scope || document).querySelectorAll("[data-focusable]")).filter(visible);
  }

  function center(rect) { return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 }; }

  function scoreDirection(fromRect, toRect, direction) {
    var from = center(fromRect);
    var to = center(toRect);
    var dx = to.x - from.x;
    var dy = to.y - from.y;
    var primary;
    var secondary;
    if (direction === "left") { if (dx >= -4) return Infinity; primary = -dx; secondary = Math.abs(dy); }
    if (direction === "right") { if (dx <= 4) return Infinity; primary = dx; secondary = Math.abs(dy); }
    if (direction === "up") { if (dy >= -4) return Infinity; primary = -dy; secondary = Math.abs(dx); }
    if (direction === "down") { if (dy <= 4) return Infinity; primary = dy; secondary = Math.abs(dx); }
    return primary + secondary * 2.35 + Math.max(0, secondary - primary) * 1.4;
  }

  function bestCandidate(current, direction, list) {
    if (!current) return list[0] || null;
    var from = current.getBoundingClientRect();
    var best = null;
    var bestScore = Infinity;
    list.forEach(function (item) {
      if (item === current) return;
      var score = scoreDirection(from, item.getBoundingClientRect(), direction);
      if (score < bestScore) { bestScore = score; best = item; }
    });
    return best;
  }

  function focus(element, smooth) {
    if (!element) return false;
    document.querySelectorAll(".tv-focused").forEach(function (item) { item.classList.remove("tv-focused"); });
    element.classList.add("tv-focused");
    element.focus({ preventScroll: true });
    var behavior = smooth === false || document.documentElement.classList.contains("performance-lite") ? "auto" : "smooth";
    try { element.scrollIntoView({ behavior: behavior, block: "center", inline: "center" }); }
    catch (_) { element.scrollIntoView(false); }
    if (element.id) memory[activeRoute] = "#" + element.id;
    else if (element.dataset.focusKey) memory[activeRoute] = "[data-focus-key=\"" + element.dataset.focusKey + "\"]";
    return true;
  }

  function move(direction, scope) {
    var list = candidates(scope);
    var current = document.activeElement && document.activeElement.matches("[data-focusable]") ? document.activeElement : null;
    return focus(bestCandidate(current, direction, list));
  }

  function initial(route, preferred) {
    activeRoute = route || activeRoute;
    requestAnimationFrame(function () {
      var target = preferred ? document.querySelector(preferred) : null;
      if (!target && memory[activeRoute]) target = document.querySelector(memory[activeRoute]);
      if (!target) target = document.querySelector(".nav-item.is-active") || candidates()[0];
      focus(target, false);
    });
  }

  function keyDirection(keyCode) {
    return keyCode === 37 ? "left" : keyCode === 38 ? "up" : keyCode === 39 ? "right" : keyCode === 40 ? "down" : "";
  }

  return { candidates: candidates, scoreDirection: scoreDirection, bestCandidate: bestCandidate, focus: focus, move: move, initial: initial, keyDirection: keyDirection };
}));
