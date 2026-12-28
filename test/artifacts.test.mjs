import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { engineRelease, verifiedFile } from "../scripts/artifacts.mjs";

for (const platform of ["android", "windows", "linux", "macos"]) {
  for (const arch of ["arm64-v8a", platform === "android" ? "amd64" : "64"]) {
    const release = engineRelease(platform + "-" + arch);
    assert.match(release.sha256, /^[0-9a-f]{64}$/);
    assert(release.url.endsWith("/" + release.version + "/" + release.file));
    assert(release.notice.includes(release.version));
  }
}
assert.throws(() => engineRelease("unsupported"), /No Xray build/);
const dir = mkdtempSync(join(tmpdir(), "cloak-artifacts-"));
try {
  const path = join(dir, "archive");
  const release = { url: "https://example.invalid", sha256: createHash("sha256").update("current").digest("hex") };
  writeFileSync(path, "old");
  await assert.rejects(verifiedFile(release, path, async () => new Response("corrupt")), /SHA-256 mismatch/);
  assert.equal(readFileSync(path, "utf8"), "old");
  await verifiedFile(release, path, async () => new Response("current"));
  const cached = await verifiedFile(release, path, () => assert.fail("unexpected download"));
  assert.equal(cached.toString(), "current");
} finally {
  rmSync(dir, { recursive: true, force: true });
}
console.log("ok - pinned engine releases and verified artifact cache");
