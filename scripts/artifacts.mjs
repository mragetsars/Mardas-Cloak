// Shared by the desktop packager and Android preparation. Every target is pinned.
import { createHash } from "node:crypto";
import { readFile, writeFile } from "node:fs/promises";

const repo = "https://github.com/XTLS/Xray-core";
const version = "v26.12.22";
const pins = {
  "linux-64": "70d9c5eaee8950b117c1a00ee118ae1e65d3bfd4217c7447a4b37b0cb9d7d34e",
  "linux-arm64-v8a": "8285bb6947cd549abdee391ec022860bdf1230a410b4fc57bd2ecbedbe9c4bd6",
  "windows-64": "911102b2e68f91e38c44a54081657c25c586a1f4119a809b68e24c2e382a369d",
  "windows-arm64-v8a": "7617ed02a0cbe8c1257d042b3adc0ce480df148fbd60dce72259341e606811db",
  "macos-64": "feb840618e02b5df981a920f19b00222c5ff939dfde8e56ac2f7b2cf5a91e6da",
  "macos-arm64-v8a": "c3557df4142391c5d10e9f05ef35bd7ed5ea0bb6e6d847eeb03ec350db2f130d",
  "android-arm64-v8a": "ba5dd0993cb79f43f061cdc786d1b01bd7476782696d787b4e43388daf129373",
  "android-amd64": "f64de50be70dbb916ffc1f780e1e69f633026be41939856c6e06039c8bc1d9c3",
};

export function engineRelease(key) {
  if (!Object.hasOwn(pins, key)) throw Error("No Xray build for " + key);
  const file = "Xray-" + key + ".zip";
  return {
    file,
    version,
    url: repo + "/releases/download/" + version + "/" + file,
    sha256: pins[key],
    notice: "Xray-core " + version + " (unmodified)\n" + repo + "/tree/" + version + "\n",
  };
}

/** Only a verified download may replace a cached archive. */
export async function verifiedFile({ url, sha256 }, path, request = fetch) {
  const valid = bytes => createHash("sha256").update(bytes).digest("hex") === sha256;
  const cached = await readFile(path).catch(error => {
    if (error.code !== "ENOENT") throw error;
  });
  if (cached && valid(cached)) return cached;
  const response = await request(url, { signal: AbortSignal.timeout(180000) });
  if (!response.ok) throw Error(url + ": HTTP " + response.status);
  const bytes = Buffer.from(await response.arrayBuffer());
  if (!valid(bytes)) throw Error(url + ": SHA-256 mismatch");
  await writeFile(path, bytes);
  return bytes;
}
