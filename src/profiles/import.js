import { ConfigError, LIMIT, MAX, decode, fail, profileKey } from "./model.js";
import { parseLink } from "./links.js";
import { parseWireguard, parseOpenVPN } from "./native.js";
import { structured, structuredProxy, xrayProxy } from "./structured.js";

function decodeDocument(input) {
  if (typeof input !== "string" || !input.trim()) fail();
  if (Buffer.byteLength(input) > LIMIT) fail("limit");
  const text = input.trim();
  if (/^[\w+/=\s-]+$/.test(text) && !text.includes(":")) return decode(text).trim();
  return text;
}

export function parseLinks(input, source = "") {
  const text = decodeDocument(input);
  const rows = new Map();
  let skipped = 0, format = "links";
  const collect = fn => {
    if (skipped + rows.size >= MAX * 2) fail("limit");
    try {
      const row = fn();
      const code = profileKey({ ...row, source });
      if (rows.has(code)) skipped++;
      rows.set(code, { ...row, source, code });
    } catch { skipped++; }
    if (rows.size > MAX) fail("limit");
  };
  try {
    if (/^\[interface\]\s*$/im.test(text)) {
      format = "WireGuard"; collect(() => parseWireguard(text));
    } else if (/^client\s*$/m.test(text) && /^remote\s+/m.test(text)) {
      format = "OpenVPN"; collect(() => parseOpenVPN(text));
    } else if (/^[\[{]/.test(text) || /^proxies\s*:/m.test(text)) {
      const yaml = !/^[\[{]/.test(text);
      format = yaml ? "YAML" : "JSON";
      for (const entry of structured(text, yaml)) collect(() => typeof entry === "string" ? parseLink(entry) :
        entry?.protocol ? xrayProxy(entry) : structuredProxy(entry));
    } else {
      for (const raw of text.split(/\r?\n/)) {
        const line = raw.trim();
        if (line && !line.startsWith("#")) collect(() => parseLink(line.replace("\\://", "://")));
      }
    }
  } catch (error) {
    // Parser exceptions can include the original line and credentials.
    if (error instanceof ConfigError) throw error;
    fail();
  }
  if (!rows.size) fail();
  return { rows: [...rows.values()], skipped, format };
}
