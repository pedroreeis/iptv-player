"use strict";
var http = require("http");
var url = require("url");
var fs = require("fs");
var path = require("path");
var port = Number(process.argv[2] || 7497);
var base = "http://127.0.0.1:" + port;
var appRoot = path.resolve(__dirname, "../app");

function send(response, type, body) {
  response.writeHead(200, { "Content-Type": type, "Access-Control-Allow-Origin": "*", "Cache-Control": "no-store" });
  response.end(body);
}

function poster(color, title) {
  return "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"600\" height=\"900\"><rect width=\"100%\" height=\"100%\" fill=\"" + color + "\"/><rect y=\"600\" width=\"100%\" height=\"300\" fill=\"#000\" opacity=\".65\"/><text x=\"50%\" y=\"720\" text-anchor=\"middle\" fill=\"white\" font-family=\"Arial\" font-weight=\"bold\" font-size=\"44\">" + title + "</text><text x=\"50%\" y=\"780\" text-anchor=\"middle\" fill=\"#e50914\" font-family=\"Arial\" font-weight=\"bold\" font-size=\"28\">PEDROFLIX TESTE</text></svg>";
}

http.createServer(function (request, response) {
  var parsed = url.parse(request.url, true);
  if (parsed.pathname === "/" || /^\/(?:css|js|assets)\//.test(parsed.pathname)) {
    var relative = parsed.pathname === "/" ? "index.html" : decodeURIComponent(parsed.pathname.slice(1));
    var file = path.resolve(appRoot, relative);
    if (file.indexOf(appRoot + path.sep) !== 0) { response.writeHead(403); response.end(); return; }
    var types = { ".html": "text/html; charset=utf-8", ".js": "application/javascript; charset=utf-8", ".css": "text/css; charset=utf-8", ".png": "image/png", ".svg": "image/svg+xml" };
    fs.readFile(file, function (error, data) {
      if (error) { response.writeHead(404); response.end(); return; }
      response.writeHead(200, { "Content-Type": types[path.extname(file)] || "application/octet-stream", "Cache-Control": "no-store" });
      response.end(data);
    });
    return;
  }
  if (/^\/poster\//.test(parsed.pathname)) {
    var id = parsed.pathname.split("/").pop().replace(/\.svg$/, "");
    var colors = ["#18354b", "#4a183b", "#21411f", "#4b3315", "#331b55"];
    send(response, "image/svg+xml", poster(colors[Number(id) % colors.length], "CONTEÚDO " + id)); return;
  }
  if (parsed.pathname === "/xmltv.php") {
    var now = new Date();
    function stamp(date) { return date.toISOString().replace(/[-:T]/g, "").slice(0, 14) + " +0000"; }
    var start = new Date(now.getTime() - 1800000); var end = new Date(now.getTime() + 1800000); var next = new Date(now.getTime() + 5400000);
    send(response, "application/xml", "<?xml version=\"1.0\"?><tv><channel id=\"demo-1\"><display-name>Canal Demo</display-name></channel><programme channel=\"demo-1\" start=\"" + stamp(start) + "\" stop=\"" + stamp(end) + "\"><title>Programa atual de teste</title><desc>EPG XMLTV validado localmente.</desc></programme><programme channel=\"demo-1\" start=\"" + stamp(end) + "\" stop=\"" + stamp(next) + "\"><title>Próximo programa</title></programme></tv>"); return;
  }
  if (parsed.pathname !== "/player_api.php") { response.writeHead(404); response.end(); return; }
  var action = parsed.query.action || "";
  var data;
  if (!action) data = { user_info: { auth: 1, status: "Active", allowed_output_formats: ["m3u8", "ts"] } };
  else if (action === "get_live_categories") data = [{ category_id: "1", category_name: "TV | Abertos" }];
  else if (action === "get_vod_categories") data = [{ category_id: "2", category_name: "Filmes | Cinema" }, { category_id: "3", category_name: "Filmes | 4K" }];
  else if (action === "get_series_categories") data = [{ category_id: "4", category_name: "Séries | Drama" }];
  else if (action === "get_live_streams") data = [{ stream_id: 1, name: "Canal Demo", category_id: "1", stream_icon: base + "/poster/1.svg", epg_channel_id: "demo-1", tv_archive: 1, tv_archive_duration: 7 }];
  else if (action === "get_vod_streams") data = Array.from({ length: 18 }, function (_, index) { return { stream_id: index + 10, name: "Filme de teste " + (index + 1), category_id: index % 2 ? "2" : "3", stream_icon: base + "/poster/" + (index + 2) + ".svg", year: String(2025 - index % 8), rating: "8." + index % 10, container_extension: "mp4", added: String(1760000000 + index) }; });
  else if (action === "get_series") data = Array.from({ length: 12 }, function (_, index) { return { series_id: index + 100, name: "Série de teste " + (index + 1), category_id: "4", cover: base + "/poster/" + (index + 30) + ".svg", plot: "Sinopse local para validar detalhes, foco e legibilidade na televisão.", year: "2024", genre: "Drama", rating: "8.7", backdrop_path: [base + "/poster/" + (index + 30) + ".svg"] }; });
  else if (action === "get_vod_info") data = { info: { plot: "Uma sinopse enriquecida pelo endpoint Xtream para validar a tela de detalhes do PEDROFLIX.", genre: "Aventura", rating: "8.9", duration: "02:14:00", backdrop_path: [base + "/poster/3.svg"] }, movie_data: {} };
  else if (action === "get_series_info") data = { info: { name: "Série de teste", cover: base + "/poster/30.svg", backdrop_path: [base + "/poster/30.svg"] }, episodes: { "1": [{ id: 901, episode_num: 1, title: "O começo", container_extension: "mp4", info: { plot: "Primeiro episódio.", duration: "00:48:00" } }, { id: 902, episode_num: 2, title: "A descoberta", container_extension: "mp4", info: { plot: "Segundo episódio.", duration: "00:51:00" } }], "2": [{ id: 903, episode_num: 1, title: "Um novo capítulo", container_extension: "mp4", info: { plot: "Primeiro episódio da segunda temporada.", duration: "00:50:00" } }] } };
  else data = [];
  send(response, "application/json", JSON.stringify(data));
}).listen(port, "127.0.0.1", function () { console.log("Servidor Xtream fictício para smoke test em " + base); });
