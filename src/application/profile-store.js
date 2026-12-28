import { readFileSync } from "node:fs";
import { writePrivateFile } from "../storage.js";
import { ConfigError, LIMIT, MAX, fail } from "./profile-import.js";

const VERSION = 1;

// Unversioned stores used Xray's outbound as the profile. Keep legacy codes,
// aliases and allowances. Migration stays in memory until the next normal save.
function upgrade({ outbound, ...row }) {
  const { protocol, settings, streamSettings } = outbound;
  const { address, port, ...credentials } = settings;
  if (address !== row.host || port !== row.port) fail("storage");
  const { network, security, ...options } = streamSettings;
  const transport = { network, security };
  for (const [key, value] of Object.entries(options)) {
    if (!["realitySettings", "tlsSettings", "wsSettings", "grpcSettings", "xhttpSettings"].includes(key)) fail("storage");
    transport[key.slice(0, -8)] = value;
  }
  return { ...row, definition: { protocol, credentials, transport } };
}

export class ProfileStore {
  #file;
  #storage;

  constructor(file, storage) {
    this.#file = file;
    this.#storage = storage;
  }

  get weak() {
    return process.platform === "linux" && this.#storage.getSelectedStorageBackend?.() === "basic_text";
  }

  read() {
    let encrypted;
    try {
      encrypted = readFileSync(this.#file);
    } catch (error) {
      if (error.code === "ENOENT") return { rows: [], feeds: [] };
      throw error;
    }
    const data = JSON.parse(this.#storage.decryptString(encrypted));
    if (data.version !== undefined && data.version !== VERSION) fail("storage");
    if (!Array.isArray(data.rows) || !Array.isArray(data.feeds) || data.rows.length > MAX || data.feeds.length > 100) fail("storage");
    const rows = data.version === undefined ? data.rows.map(upgrade) : data.rows;
    const ids = new Set(data.feeds.map(feed => feed.id));
    if (ids.size !== data.feeds.length || new Set(rows.map(row => row.code)).size !== rows.length) fail("storage");
    for (const feed of data.feeds) {
      if (typeof feed.id !== "string" || !feed.id || typeof feed.url !== "string" || typeof feed.name !== "string") fail("storage");
    }
    for (const row of rows) {
      if (!/^cfg-[0-9a-f]{24}$/.test(row.code) || typeof row.name !== "string" || typeof row.host !== "string" ||
          !Number.isInteger(row.port) || (row.source && !ids.has(row.source)) ||
          !row.definition?.credentials || !row.definition.transport || !row.definition.protocol) fail("storage");
    }
    return { rows, feeds: data.feeds };
  }

  write({ rows, feeds }) {
    try {
      const raw = JSON.stringify({ version: VERSION, rows, feeds });
      if (Buffer.byteLength(raw) > 8 * LIMIT) fail("limit");
      if (!this.#storage.isEncryptionAvailable()) fail("storage");
      writePrivateFile(this.#file, this.#storage.encryptString(raw));
    } catch (error) {
      fail(error instanceof ConfigError ? error.message : "storage");
    }
  }
}
