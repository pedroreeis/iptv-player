"use strict";
var test = require("node:test");
var assert = require("node:assert/strict");
var Parsers = require("../app/js/parsers.js");

test("M3U extrai metadados, EPG e catch-up", function () {
  var playlist = "#EXTM3U url-tvg=\"http://example.test/epg.xml\"\n" +
    "#EXTINF:-1 tvg-id=\"canal-1\" tvg-name=\"Canal Um\" tvg-logo=\"http://example.test/logo.png\" group-title=\"TV | Abertos\" catchup=\"append\" catchup-days=\"3\" catchup-source=\"http://example.test/{utc}\",Canal 1\n" +
    "http://example.test/live/1.m3u8\n";
  var result = Parsers.parseM3u(playlist, 8);
  assert.equal(result.epgUrl, "http://example.test/epg.xml");
  assert.equal(result.items.length, 1);
  assert.equal(result.items[0].epgId, "canal-1");
  assert.equal(result.items[0].category, "TV | Abertos");
  assert.equal(result.items[0].catchupDays, 3);
});

test("M3U aceita EXTGRP e ignora tags desconhecidas", function () {
  var result = Parsers.parseM3u("#EXTM3U\n#EXTINF:-1,Canal\n#EXTGRP:Esportes\n#KODIPROP:test\nhttp://example.test/a.ts", 1);
  assert.equal(result.items[0].category, "Esportes");
  assert.equal(result.items[0].extension, "ts");
});

test("converte horário XMLTV com fuso", function () {
  assert.equal(Parsers.parseXmltvDate("20260102123000 -0300"), Date.UTC(2026, 0, 2, 15, 30));
  assert.ok(Number.isNaN(Parsers.parseXmltvDate("inválido")));
});

test("XMLTV associa nome de canal, título e descrição", function () {
  var xml = "<?xml version=\"1.0\"?><tv><channel id=\"canal.1\"><display-name>Canal &amp; Um</display-name></channel>" +
    "<programme channel=\"canal.1\" start=\"20260102120000 +0000\" stop=\"20260102130000 +0000\"><title>Jornal</title><desc><![CDATA[Notícias <b>agora</b>]]></desc></programme></tv>";
  var programs = Parsers.parseXmltv(xml, 7);
  assert.equal(programs.length, 1);
  assert.equal(programs[0].channelName, "Canal & Um");
  assert.equal(programs[0].normalizedChannelName, "canal um");
  assert.equal(programs[0].title, "Jornal");
  assert.equal(programs[0].description, "Notícias agora");
});
