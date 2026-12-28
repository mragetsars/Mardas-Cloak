import { decode, fail } from "./model.js";
import { normalize } from "./protocols.js";
import { wireguard } from "./native.js";

const aliases = new Map([
  ["ss", "shadowsocks"], ["socks5", "socks"], ["hy2", "hysteria2"],
  ["wg", "wireguard"], ["https", "http"], ["https+proxy", "http"], ["http+proxy", "http"],
]);

function vmess(data) {
  const v = JSON.parse(decode(data));
  if (Number(v.aid || 0) !== 0) fail();
  return normalize({ protocol: "vmess", host: v.add, port: v.port, title: v.ps, id: v.id,
    q: { type: v.net || "tcp", security: v.tls || "none", sni: v.sni || v.host, fp: v.fp, host: v.host,
      path: v.path, serviceName: v.path, headerType: v.type, scy: v.scy, allowInsecure: String(v.allowInsecure ?? "") } });
}

export function parseLink(link) {
  if (typeof link !== "string" || link.length > 16384 || !/^[a-z0-9+]+:\/\//i.test(link)) fail();
  const scheme = link.split(":", 1)[0].toLowerCase();
  const raw = link.slice(scheme.length + 3).split("#", 1)[0];
  if (scheme === "vmess" && !raw.includes("@")) return vmess(raw);
  const protocol = aliases.get(scheme) || scheme;
  // Use a non-special URL scheme so default ports and the case of credentials survive.
  const u = new URL("proxy://" + (protocol === "shadowsocks" && !raw.includes("@") ? decode(raw) : raw));
  const host = u.hostname;
  const port = u.port || (scheme === "http" || scheme === "http+proxy" ? "80" : "443");
  if (!u.port && !["http", "http+proxy", "https", "https+proxy", "hysteria2", "hy2", "trojan"].includes(scheme)) fail();
  if (u.pathname && u.pathname !== "/") fail();
  const title = decodeURIComponent(link.split("#").slice(1).join("#"));
  const q = Object.fromEntries(u.searchParams);
  let user = decodeURIComponent(u.username), pass = decodeURIComponent(u.password);
  if (protocol === "wireguard") return wireguard({ host, port, title, privateKey: user, publicKey: q.publickey || q.publicKey,
    address: q.address, psk: q.presharedkey || q.preSharedKey, mtu: q.mtu, reserved: q.reserved });
  if (protocol === "shadowsocks") {
    const auth = pass ? user + ":" + pass : decode(user);
    const sep = auth.indexOf(":");
    if (sep < 1) fail();
    return normalize({ protocol, host, port, title, id: auth.slice(sep + 1), q: { ...q, method: auth.slice(0, sep) } });
  }
  if (scheme === "https" || scheme === "https+proxy") q.security = "tls";
  if (["http", "socks", "tuic", "ssh"].includes(protocol)) return normalize({ protocol, host, port, title, user, id: pass, q });
  if (protocol === "hysteria2" && pass) user += ":" + pass;
  else if (pass) fail();
  return normalize({ protocol, host, port, title, id: user, q });
}
