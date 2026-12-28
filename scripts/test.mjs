// One process per file: many suites substitute networking or set their own temporary HOME.
import { spawnSync } from "node:child_process";
import { readdirSync } from "node:fs";
import { join } from "node:path";

const desktop = process.argv[2] === "desktop";
const dir = desktop ? "." : "test";
const windows = new Set(["chrome.test.mjs", "configs-window.test.mjs"]); // Electron, test:window
const files = readdirSync(dir).filter(f => f.endsWith(".test.mjs") && !(desktop && windows.has(f))).sort();
if (!files.length) throw new Error("No test files found");
const failed = [];
for (const file of files) {
  console.log("Running", file);
  const child = spawnSync(process.execPath, [join(dir, file)], { stdio: "inherit" });
  if (child.error) throw child.error;
  if (child.status !== 0) failed.push(file);
}
console.log(files.length - failed.length, "of", files.length, "test files passed");
if (failed.length) throw new Error("Failed: " + failed.join(", "));
