"use strict";
var fs = require("fs");
var path = require("path");
var child = require("child_process");
var root = path.resolve(__dirname, "..");
var output = path.join(root, "app", "assets");
fs.mkdirSync(output, { recursive: true });

function run(command, args) {
  var result = child.spawnSync(command, args, { stdio: "inherit", shell: process.platform === "win32" });
  if (result.status !== 0) throw new Error(command + " falhou");
}

var magick = process.platform === "win32" ? "magick.exe" : "magick";
run(magick, [path.join(root, "assets-source", "icon.svg"), "-resize", "80x80", path.join(output, "icon.png")]);
run(magick, [path.join(root, "assets-source", "icon.svg"), "-resize", "130x130", path.join(output, "large-icon.png")]);
run(magick, [path.join(root, "assets-source", "splash.svg"), path.join(output, "splash.png")]);
console.log("Assets webOS gerados em " + output);
