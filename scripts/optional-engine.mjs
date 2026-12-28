// Optional second engine. Never download code from a profile or at runtime.
import { execFileSync } from "node:child_process";
import { writeFile, chmod, rm } from "node:fs/promises";
import { join } from "node:path";
import { verifiedFile } from "./artifacts.mjs";

const pins = {
  "android-amd64": "13c91f222d096c40540d4d1619c814fcbae03cbc1d11a762d814a52761f19bb9",
  "android-arm64": "21ecf9dd0530d0498bd1e1d18a348754c5ee94b3cd0cb0c902b6653e97f4a070",
  "darwin-amd64": "e98badddfa0b9fb19dd877dcf2c880cdd8c45974372abd4ef14b747643e6610b",
  "darwin-arm64": "3adef96d98ba1801b4f6af092a43f98d72bfffd773ce5b8a1e1f3b6f055c5e82",
  "linux-amd64": "46c37c49897680f296d2af2b142ddc02fce6f9db139ffbf51b61389f6c22be2a",
  "linux-arm64": "7dcf7445d816d8a0069255625a70836bb1ff5750c7422d8a13ce74c0a3a19ff6",
  "windows-amd64": "9ac21f14aa2b5e7c9f93109959403fcdbce16932af774e134c34f0ee0da89a47",
  "windows-arm64": "06d435793cb06700ce52d8bcc09afbe8107265fc7e7ff733d612bc20720273ee"
};
const version = "1.14.12";
const repo = "https://github.com/SagerNet/sing-box";

export async function installExtra(cache, dest, notices, os, arch, unzip) {
  const windows = os === "win32";
  const key = (windows ? "windows" : os) + "-" + (arch === "x64" ? "amd64" : arch);
  const executable = windows ? "sing-box.exe" : "sing-box";
  const path = join(dest, os === "android" ? "libsingbox.so" : executable);
  if (process.env.MARDAS_EXTENDED !== "1") {
    // Keep the previous extended build out of the next light package.
    await rm(path, { force:true });
    return;
  }
  if (!Object.hasOwn(pins, key)) throw Error("No sing-box for " + key);
  const folder = "sing-box-" + version + "-" + key;
  const name = folder + (windows ? ".zip" : ".tar.gz");
  const file = join(cache, name);
  const url = repo + "/releases/download/v" + version + "/" + name;
  const bytes = await verifiedFile({ url, sha256:pins[key] }, file);
  // Use the host's ZIP library for Windows targets, even when cross-building on Linux.
  const archive = windows ? await unzip.Open.buffer(bytes) : null;
  const extract = async entry => {
    const member = folder + "/" + entry;
    if (archive) return archive.files.find(f => f.path === member).buffer();
    return execFileSync("tar", ["-xOf", file, member], { maxBuffer:128 << 20 });
  };
  await writeFile(join(notices, "sing-box-LICENSE.txt"), await extract("LICENSE"));
  await writeFile(join(notices, "sing-box-SOURCE.txt"), "sing-box " + version + " (unmodified)\n" + repo + "/tree/v" + version + "\n" + url + "\n");
  await writeFile(path, await extract(executable));
  await chmod(path, 0o755);
}
