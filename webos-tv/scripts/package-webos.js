"use strict";
var fs = require("fs");
var path = require("path");
var child = require("child_process");
var root = path.resolve(__dirname, "..");
var output = path.join(root, "dist");
fs.mkdirSync(output, { recursive: true });
var cli = path.join(root, "node_modules", "@webos-tools", "cli", "bin", "ares-package.js");
if (!fs.existsSync(cli)) {
  console.error("webOS CLI não instalado. Execute npm install antes de empacotar.");
  process.exit(1);
}
var result = child.spawnSync(process.execPath, [cli, path.join(root, "app"), path.join(root, "service"), "-o", output], { stdio: "inherit", shell: false });
if (result.error) console.error(result.error.message);
if (result.status !== 0) process.exit(result.status || 1);
var packages = fs.readdirSync(output).filter(function (name) { return /\.ipk$/i.test(name); }).sort();
if (!packages.length) { console.error("O CLI não produziu um IPK."); process.exit(1); }
console.log("IPK: " + path.join(output, packages[packages.length - 1]));
