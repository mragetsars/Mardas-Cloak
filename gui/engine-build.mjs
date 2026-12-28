import { installExtra } from "../scripts/optional-engine.mjs";
// Download at build time only. Verify the release archive before extracting any files.
import { engineRelease, verifiedFile } from "../scripts/artifacts.mjs";
import { mkdir, writeFile, chmod } from "node:fs/promises";
import { join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import unzipper from "unzipper";

const root = fileURLToPath(new URL("./release/engines/", import.meta.url));

async function prepare(dest, os, arch) {
  const key = ({ win32: "windows", darwin: "macos", linux: "linux" })[os] + "-" + ({ x64: "64", arm64: "arm64-v8a" })[arch];
  const release = engineRelease(key);
  await mkdir(dest, { recursive: true });
  await mkdir(root, { recursive: true });
  const bytes = await verifiedFile(release, join(root, release.version + "-" + key + ".zip"));
  const archive = await unzipper.Open.buffer(bytes);
  const bin = os === "win32" ? "xray.exe" : "xray";
  for (const name of [bin, "LICENSE"]) await writeFile(join(dest, name), await archive.files.find(f => f.path === name).buffer());
  await chmod(join(dest, bin), 0o755);
  await installExtra(root, dest, dest, os, arch, unzipper);
  await writeFile(join(dest, "SOURCE.txt"), release.notice);
}

export default async function afterPack({ appOutDir, electronPlatformName: os, arch, packager }) {
  const base = os === "darwin" ? join(appOutDir, packager.appInfo.productFilename + ".app/Contents/Resources") : join(appOutDir, "resources");
  await prepare(join(base, "engine"), os, ({ 1: "x64", 3: "arm64" })[arch]);
}
if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) await prepare(join(root, "dev"), process.platform, process.arch);
