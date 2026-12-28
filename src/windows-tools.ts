import { createHash } from "node:crypto";
import { createReadStream } from "node:fs";
import { stat } from "node:fs/promises";
import { dirname, join } from "node:path";

// Archive digests from github.com/xjasonlyu/tun2socks/releases/tag/v2.7.0.
// The file digests are for the unmodified binaries inside those archives and
// wintun.net/builds/wintun-0.14.1.zip. Update both sets together on upgrade.
const tools = {
  x64: {
    archive: "c5d46e9452f6c9cc7c15ab9158d6d6a0169ceecd6bca019ce476b49337d2be43",
    exe: "076b3c3d6a372bae3f49f2b415a4105f70c30a3ed3caaed7979390e649892559",
    dll: "e5da8447dc2c320edc0fc52fa01885c103de8c118481f683643cacc3220dafce",
  },
  arm64: {
    archive: "74497771068da13f42921adfc540f2abb9ac822404582c8cbe34d30e8c0ea1f5",
    exe: "559eb3ee0935f628a6ab9952976b30ca7c3706dfe5fd9f1095fbe5692f3a13fa",
    dll: "f7ba89005544be9d85231a9e0d5f23b2d15b3311667e2dad0debd344918a3f80",
  },
};

export function windowsTools(arch: string = process.arch) {
  if (arch !== "x64" && arch !== "arm64") throw new Error("Unsupported Windows architecture");
  return tools[arch];
}

export async function matchesFile(path: string, expected: string): Promise<boolean> {
  try {
    const file = await stat(path);
    if (!file.isFile() || file.size > 64 * 1024 * 1024) return false;
    const hash = createHash("sha256");
    for await (const chunk of createReadStream(path)) hash.update(chunk);
    return hash.digest("hex") === expected;
  } catch {
    return false;
  }
}

export async function verifiedPair(exe: string): Promise<boolean> {
  const pins = windowsTools();
  return await matchesFile(exe, pins.exe) && await matchesFile(join(dirname(exe), "wintun.dll"), pins.dll);
}

/**
 * Before a script whose answer is read: its output in UTF-8, as it's read here. Else it's in the console's own code
 * page, where a name of other letters (an adapter's, "Беспроводная сеть") comes as "????". Not in ps(): the network
 * helper (helper.ts) knows its commands by their every letter.
 */
export const UTF8_OUT = "try { [Console]::OutputEncoding = [Text.UTF8Encoding]::new($false) } catch {}; ";
