"use strict";
var test = require("node:test");
var assert = require("node:assert/strict");
var Focus = require("../app/js/focus.js");

function rect(left, top, width, height) { return { left: left, top: top, width: width, height: height }; }

test("pontuação de foco só aceita candidatos na direção pedida", function () {
  var origin = rect(100, 100, 50, 50);
  assert.equal(Focus.scoreDirection(origin, rect(20, 100, 50, 50), "right"), Infinity);
  assert.ok(Number.isFinite(Focus.scoreDirection(origin, rect(200, 100, 50, 50), "right")));
});

test("movimento vertical prefere item alinhado", function () {
  var origin = rect(100, 100, 50, 50);
  var aligned = Focus.scoreDirection(origin, rect(105, 220, 50, 50), "down");
  var diagonal = Focus.scoreDirection(origin, rect(350, 220, 50, 50), "down");
  assert.ok(aligned < diagonal);
});
