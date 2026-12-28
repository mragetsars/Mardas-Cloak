// Inspect the emitted static ES module graph without executing the application.
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { readdirSync, readFileSync } from "node:fs";
import { isBuiltin } from "node:module";
import { posix } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

if (!vm.SourceTextModule) {
  execFileSync(process.execPath, ["--experimental-vm-modules", fileURLToPath(import.meta.url)], { stdio: "inherit" });
} else {
  const dist = new URL("../dist/", import.meta.url);
  const visited = new Set();
  const isApp = file => file.startsWith("application/");
  function visit(file, path = []) {
    const chain = [...path, file];
    assert(!path.includes(file), "Static import cycle: " + chain.join(" -> "));
    if (visited.has(file)) return;
    const module = new vm.SourceTextModule(readFileSync(new URL(file, dist), "utf8"), { identifier: file });
    const specifiers = module.moduleRequests?.map(r => r.specifier) ?? module.dependencySpecifiers;
    for (const name of specifiers) {
      if (isBuiltin(name)) continue;
      // Node on Android and the packaged desktop app both ship dist without node_modules.
      assert(name.startsWith("."), file + " depends on an unpackaged library: " + name);
      const dep = posix.join(posix.dirname(file), name);
      assert(!dep.startsWith("../"), file + " imports outside dist: " + name);
      assert(isApp(file) || !isApp(dep), file + " depends on the application layer: " + name);
      assert(!isApp(file) || !["cli.js", "tui.js"].includes(dep), file + " imports a terminal host");
      visit(dep, chain);
    }
    visited.add(file);
  }
  function scan(folder) {
    for (const entry of readdirSync(new URL(folder, dist), { withFileTypes: true })) {
      if (entry.isDirectory() && entry.name !== "assets") scan(folder + entry.name + "/");
      if (entry.isFile() && entry.name.endsWith(".js")) visit(folder + entry.name);
    }
  }
  scan("");
  assert(visited.has("application/controller.js"));
  const release = JSON.parse(readFileSync(new URL("release.json", dist), "utf8"));
  const { build } = JSON.parse(readFileSync(new URL("../gui/package.json", import.meta.url), "utf8"));
  assert.equal(release.bundle, build.productName + ".app");
  for (const [platform, key] of Object.entries({ mac: "mac", win: "nsis", appimage: "appImage", deb: "deb" })) {
    assert.equal(release.templates[platform], build[key].artifactName);
    assert(release.templates[platform].includes("${version}"));
  }
  console.log("ok - static dependencies of", visited.size, "modules and packaged release metadata");
}
