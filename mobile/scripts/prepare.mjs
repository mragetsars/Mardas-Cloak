import { installExtra } from "../../scripts/optional-engine.mjs";
// Gets the Android app ready to build: Foxhole's core built (npm run build at the top) and copied into the app's files
// with the screens' words, and the native parts fetched (and checked) into native/: Node for the phone
// (nodejs-mobile), and the tunnel whole-system mode sends apps' connections through (hev-socks5-tunnel).
import { execFileSync } from "node:child_process";
import { engineRelease, verifiedFile } from "../../scripts/artifacts.mjs";
import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const mobile = join(dirname(fileURLToPath(import.meta.url)), "..");
const root = join(mobile, "..");
const native = join(mobile, "native");
const assets = join(mobile, "android/app/src/main/assets");

const NODE = {
  url: "https://github.com/nodejs-mobile/nodejs-mobile/releases/download/v18.20.4/nodejs-mobile-v18.20.4-android.zip",
  sha256: "bd7321eaa1a7602fbe0bb87302df2d79d87835cf4363fbdd17c350dbb485c2af",
};
// 2.18.0: the last one whose libraries load on Android 9 (2.19's use ELF TLS, Android 10+)
const TUNNEL = {
  url: "https://github.com/heiher/hev-socks5-tunnel/releases/download/2.18.0/hev-socks5-tunnel.aar",
  sha256: "15ec8ed121663b562c99caa5bb602d1009f24e5b09e733438b81988f12feaaab",
};

mkdirSync(native, { recursive: true });
await verifiedFile(TUNNEL, join(native, "hev-socks5-tunnel.aar"));
if (!existsSync(join(native, "nodejs-mobile/bin"))) {
  const zip = join(native, "nodejs-mobile.zip");
  await verifiedFile(NODE, zip);
  execFileSync("unzip", ["-q", "-o", zip, "bin/*", "-d", join(native, "nodejs-mobile")], { stdio: "inherit" });
  rmSync(zip);
}

// The complete shared runtime, including the application layer.
execFileSync("npm", ["run", "build"], { cwd: root, stdio: "inherit", shell: process.platform === "win32" });

rmSync(assets, { recursive: true, force: true });
const project = join(assets, "nodejs-project");
const { version } = JSON.parse(readFileSync(join(root, "package.json"), "utf8"));
mkdirSync(project, { recursive: true });
writeFileSync(join(project, "package.json"), JSON.stringify({ name: "foxhole-core", version, type: "module" }, null, 2));
cpSync(join(mobile, "node/runtime.mjs"), join(project, "runtime.mjs"));
for (const f of ["fa.js", "ru.js"]) cpSync(join(root, "gui/renderer", f), join(project, f)); // the notification's words
cpSync(join(mobile, "node/profiles.mjs"), join(project, "profiles.mjs"));
cpSync(join(mobile, "node/main.mjs"), join(project, "main.mjs"));
cpSync(join(root, "gui/signinpage.js"), join(assets, "signinpage.js")); // Foxhole's part in Mozilla's sign-in page (ui/SignIn.kt Fxa.part): the desktop window's own
cpSync(join(root, "dist"), join(project, "dist"), { recursive: true, filter: (src) => !src.endsWith(".png") }); // the screenshots, below

// How to turn on Firefox's VPN, step by step (ui/Alerts.kt FirefoxHowTo): its steps as the window's wizard has them
// (firefoxsetup.ts), and their pictures (assets/firefox)
const howTo = join(assets, "firefox");
cpSync(join(root, "assets/firefox"), howTo, { recursive: true });
const { FIREFOX_STEPS } = await import(pathToFileURL(join(root, "dist/firefoxsetup.js")).href);
writeFileSync(join(howTo, "steps.json"), JSON.stringify(FIREFOX_STEPS));

// The bridge's and Relay's setup step by step (ui/Setup.kt): their pictures, as the window's wizard has them; the steps
// are the core's
for (const kind of ["bridge", "relay"]) cpSync(join(root, "assets", kind), join(assets, kind), { recursive: true, filter: (src) => !/\.\w+$/.test(src) || src.endsWith(".png") });

// Keep the notices for the variable Geist fonts bundled as native resources.
const licenses = join(assets, "licenses");
mkdirSync(licenses, { recursive: true });
// Android extracts these verified PIE executables into the read-only native library directory.
for (const [abi, arch] of [["arm64-v8a", "arm64-v8a"], ["x86_64", "amd64"]]) {
  const release = engineRelease("android-" + arch);
  const zip = join(native, release.file);
  await verifiedFile(release, zip);
  const dest = join(native, "engines", abi);
  mkdirSync(dest, { recursive:true });
  const extract = name => execFileSync("unzip", ["-p",zip,name], { maxBuffer:64 * 1024 * 1024 });
  writeFileSync(join(dest, "libxray.so"), extract("xray"), { mode:0o755 });
  writeFileSync(join(licenses, "Xray-LICENSE.txt"), extract("LICENSE"));
  writeFileSync(join(licenses, "Xray-SOURCE.txt"), release.notice);
  await installExtra(native, dest, licenses, "android", abi === "arm64-v8a" ? "arm64" : "amd64");
}
for (const file of ["geist-OFL.txt", "geist-mono-OFL.txt"]) {
  cpSync(join(root, "gui/renderer/fonts", file), join(licenses, file));
}

// The screens' words (ui/Words.kt): fa.js's and ru.js's, by their English, and their locations' names
for (const f of ["fa.js", "ru.js"]) await import(pathToFileURL(join(root, "gui/renderer", f)).href);
const words = join(assets, "words");
mkdirSync(words, { recursive: true });
for (const [lang, table, countries] of [["fa", globalThis.FA, globalThis.FA_COUNTRIES], ["ru", globalThis.RU, globalThis.RU_COUNTRIES]])
  writeFileSync(join(words, `${lang}.json`), JSON.stringify({ words: table, countries }));
console.log(`ready: Foxhole ${version} in ${assets}`);
