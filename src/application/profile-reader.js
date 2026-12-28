import { randomUUID } from "node:crypto";
import { ConfigError, fail, parseLinks } from "./profile-import.js";
import { requiredEngine } from "../profiles/capabilities.js";

function subscription(value) {
  if (!/^https?:\/\/\S+$/i.test(value)) return "";
  let url;
  try { url = new URL(value); } catch { fail("url"); }
  if (url.username || url.password) return "";
  if (url.protocol === "https:") return value;
  if (url.pathname !== "/" || url.search || !/^http:\/\/[^/]+:\d+/i.test(value)) fail("url");
  return "";
}

// Keep at most one preview in memory. A save reuses the exact document the user
// inspected. A refresh always fetches a new document, even if its URL matches.
export class ProfileReader {
  #preview;
  #timer;
  constructor(download) { this.download = download; }

  clear() {
    clearTimeout(this.#timer);
    this.#preview = undefined;
  }

  async read(op, value, feeds, dial) {
    if (!value) fail();
    const cached = this.#preview;
    this.clear();
    const feed = op === "refresh" ? feeds.find(f => f.id === value) : feeds.find(f => f.url === value);
    if (op === "refresh" && !feed) fail();
    const url = feed?.url || subscription(value);
    if (op === "add" && url && cached?.url === url && cached.feed === feed) return cached;
    const source = url ? feed?.id || randomUUID() : "";
    const response = url ? await this.download(url, dial).catch(e => fail(e instanceof ConfigError ? e.message : "network")) : null;
    const parsed = parseLinks(response?.text ?? response ?? value, source);
    const result = { feed, source, url, parsed, meta: response?.meta, quota: response?.quota };
    if (op === "preview" && url) {
      this.#preview = result;
      this.#timer = setTimeout(() => this.clear(), 90000);
      this.#timer.unref();
    }
    return result;
  }
}

export function preview({ parsed, meta, quota }, available) {
  const protocols = new Set(), engines = new Set();
  let ready = 0;
  for (const row of parsed.rows) {
    protocols.add(row.protocol);
    if (available(row)) ready++;
    else engines.add(requiredEngine(row));
  }
  return { format:parsed.format, protocols:[...protocols], ready, missing:parsed.rows.length - ready,
    engines:[...engines], skipped:parsed.skipped, expires:meta?.expires, quota };
}
