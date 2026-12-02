"use strict";
var fs = require("fs");
var path = require("path");
var root = path.resolve(__dirname, "..");
var required = [
  "app/appinfo.json", "app/index.html", "app/css/app.css", "app/js/app.js", "app/js/player.js", "app/js/settings.js", "app/js/search-worker.js",
  "app/assets/icon.png", "app/assets/large-icon.png", "app/assets/splash.png",
  "service/com.pedroflix.tv.service/package.json", "service/com.pedroflix.tv.service/services.json", "service/com.pedroflix.tv.service/service.js"
];
var missing = required.filter(function (file) { return !fs.existsSync(path.join(root, file)); });
if (missing.length) { console.error("Arquivos ausentes:\n" + missing.join("\n")); process.exit(1); }
var info = JSON.parse(fs.readFileSync(path.join(root, "app/appinfo.json"), "utf8"));
if (info.id !== "com.pedroflix.tv" || info.version !== "1.0.0" || info.type !== "web") throw new Error("appinfo.json inválido");
var services = JSON.parse(fs.readFileSync(path.join(root, "service/com.pedroflix.tv.service/services.json"), "utf8"));
if (services.services[0].name.indexOf(info.id + ".") !== 0) throw new Error("O serviço precisa iniciar com o ID do app");
console.log("Estrutura webOS válida: " + required.length + " arquivos essenciais verificados.");
