import { createHash } from "node:crypto";
import { isIPv4 } from "node:net";

export { LIMIT, MAX, clean, fail, ConfigError, hostOK, publicIP, decode, safe, uuid };

const LIMIT = 2 * 1024 * 1024;
const MAX = 1000;
const decode = s => Buffer.from(s, "base64url").toString("utf8");
const clean = s => String(s ?? "").replace(/[\x00-\x1f\x7f-\x9f\u202a-\u202e\u2066-\u2069]/gu, "").trim().slice(0, 100);
const fail = (reason = "invalid") => { throw new ConfigError(reason); };
class ConfigError extends Error {}
const safe = s => typeof s === "string" && s.length <= 2048 && !/[\x00-\x1f\x7f-\x9f]/u.test(s);
const hostOK = s => safe(s) && s.length <= 253 && /^[a-z0-9.-]+$/i.test(s) && (isIPv4(s) || (s.includes(".") && !/^[\d.]+$/.test(s)));
const uuid = /^[a-f\d]{8}-(?:[a-f\d]{4}-){3}[a-f\d]{12}$/i;
const publicIP = ip => isIPv4(ip) && !/^(?:0|10|127|169\.254|192\.168|172\.(?:1[6-9]|2\d|3[01])|100\.(?:6[4-9]|[7-9]\d|1[01]\d|12[0-7])|198\.1[89]|22[4-9]|2[3-5]\d)\./.test(ip);

// Compare logical endpoints, independent of the display label and engine serialization.
// A persisted code can predate this schema. Keep it when the same endpoint is imported.
export function profileKey({ source, host, port, definition }) {
  const data = JSON.stringify([source, host, port, definition], (_, value) =>
    value && typeof value === "object" && !Array.isArray(value)
      ? Object.fromEntries(Object.keys(value).sort().map(key => [key, value[key]]))
      : value);
  return "cfg-" + createHash("sha256").update(data).digest("hex").slice(0, 24);
}

export const labels = Object.freeze({
  vless: "VLESS", vmess: "VMess", trojan: "Trojan", shadowsocks: "Shadowsocks",
  socks: "SOCKS5", http: "HTTP", hysteria2: "Hysteria 2", wireguard: "WireGuard",
  tuic: "TUIC", ssh: "SSH", openvpn: "OpenVPN",
});

export function endpoint(protocol, host, port, title, credentials, transport) {
  if (!Object.hasOwn(labels, protocol) || !hostOK(host) || (isIPv4(host) && !publicIP(host)) ||
      !Number.isInteger(port) || port < 1 || port > 65535 || (title && !safe(title))) fail();
  const definition = { protocol, credentials, transport };
  const name = clean(title) || host;
  const emoji = name.match(/[\u{1f1e6}-\u{1f1ff}]{2}/u)?.[0];
  const flag = emoji && [...emoji].map(c => String.fromCharCode(c.codePointAt(0) - 0x1f1e6 + 65)).join("");
  return { name: (emoji ? name.replace(emoji, "").trim() : name) || host, flag, host, port, definition,
    protocol: protocol === "http" && transport.security === "tls" ? "HTTPS" : labels[protocol] };
}
