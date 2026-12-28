import { randomBytes, createCipheriv, createDecipheriv, createSecretKey } from "node:crypto";
import { join } from "node:path";
import { homedir } from "node:os";
import { Configs } from "./dist/application/configs.js";
import { launch, enginesFor } from "./dist/application/engine.js";

export function vault(encoded) {
  const key = encoded && createSecretKey(Buffer.from(encoded, "base64"));
  return {
    isEncryptionAvailable: () => key?.symmetricKeySize === 32,
    encryptString(text) {
      const iv = randomBytes(12);
      const c = createCipheriv("aes-256-gcm", key, iv);
      return Buffer.concat([iv, c.update(text, "utf8"), c.final(), c.getAuthTag()]);
    },
    decryptString(bytes) {
      const c = createDecipheriv("aes-256-gcm", key, bytes.subarray(0,12));
      c.setAuthTag(bytes.subarray(-16));
      return Buffer.concat([c.update(bytes.subarray(12,-16)), c.final()]).toString("utf8");
    }
  };
}

export async function initProfiles(controller, ask) {
  const encoded = await ask("profileKey", {}, 15000).catch(() => null);
  const storage = vault(encoded);
  const store = new Configs(join(homedir(), "configs.bin"), storage, () => controller.emit("change"));
  const engines = enginesFor(process.env.FOXHOLE_XRAY);
  controller.useConfigs(store, (...args) => launch(engines, ...args), engines.available);
}

export function profileUsage(s) {
  const row = s.configs?.rows.find(r => r.code === (s.active ?? s.selected));
  if (!row) return s.usage;
  const q = row.source ? s.configs.feeds.find(f => f.id === row.source)?.quota : row.quota;
  if (!q) return null;
  const size = n => {
    const [scale,unit] = n >= 1e12 ? [1e12,"TB"] : n >= 1e9 ? [1e9,"GB"] : n >= 1e6 ? [1e6,"MB"] : n >= 1e3 ? [1e3,"KB"] : [1,"B"];
    return Number((n / scale).toFixed(2)) + " " + unit;
  };
  return { unlimited:false, left:(q.estimated ? "≈ " : "") + size(q.remaining), max:size(q.total), fraction:q.total ? q.remaining/q.total : 0 };
}
