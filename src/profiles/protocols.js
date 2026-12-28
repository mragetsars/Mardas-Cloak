import { endpoint, fail, safe, uuid, hostOK } from "./model.js";

const ciphers = /^(?:aes-(?:128|256)-gcm|chacha20-(?:ietf-)?poly1305|2022-blake3-(?:aes-(?:128|256)-gcm|chacha20-poly1305))$/;
const enabled = v => [true, 1, "1", "true"].includes(v);
export function normalize({ protocol, host, port, title, id, user = "", q = {} }) {
  if (Object.values(q).some(s => s != null && !safe(s))) fail();
  if (enabled(q.insecure) || enabled(q.allowInsecure) || q.plugin || q.pinnedPeerCertSha256 || q.pinSHA256 || q.ech) fail();
  if (!safe(user) || !safe(id || "")) fail();
  const make = (credentials, transport) => endpoint(protocol, host, Number(port), title, credentials, transport);
  const serverName = q.sni || q.host || host;
  if (!safe(serverName)) fail();
  if (["http", "socks"].includes(protocol)) {
    if (q.security && !["none", "tls"].includes(q.security)) fail();
    if (!!user !== !!id || (q.type && q.type !== "tcp")) fail();
    const transport = { network: "tcp", security: q.security || "none" };
    if (transport.security === "tls") transport.tls = { serverName };
    return make(user ? { user, password: id } : {}, transport);
  }
  if (!id) fail();
  if (protocol === "ssh") {
    if (!user || !q.hostKey || !/^(ssh-ed25519|ssh-rsa|ecdsa-sha2-nistp256) [A-Za-z0-9+/=]+$/.test(q.hostKey)) fail();
    return make({ user, password: id, hostKey: q.hostKey }, { network: "tcp", security: "ssh" });
  }
  if (["hysteria2", "tuic"].includes(protocol)) {
    if (protocol === "tuic" && !uuid.test(user)) fail();
    if (q.obfs && (q.obfs !== "salamander" || !q["obfs-password"])) fail();
    const auth = protocol === "tuic" ? { uuid: user, password: id } : { password: id };
    if (q.obfs) auth.obfs = { type: q.obfs, password: q["obfs-password"] };
    return make(auth, { network: "quic", security: "tls", tls: { serverName, alpn: q.alpn?.split(",") || ["h3"] } });
  }
  if (protocol === "shadowsocks" && !ciphers.test(q.method)) fail();
  if (!["vmess", "vless", "shadowsocks", "trojan"].includes(protocol)) fail();
  if (["vmess", "vless"].includes(protocol) && !uuid.test(id)) fail();
  if (q.encryption && q.encryption !== "none") fail();
  const network = q.type === "raw" ? "tcp" : q.type || "tcp";
  const security = q.security || (protocol === "trojan" ? "tls" : "none");
  if (!["tcp", "ws", "grpc", "xhttp", "httpupgrade"].includes(network) || !["none", "tls", "reality"].includes(security)) fail();
  if (q.headerType && q.headerType !== "none") fail();
  if (q.flow && (protocol !== "vless" || q.flow !== "xtls-rprx-vision" || network !== "tcp" || security === "none")) fail();
  const transport = { network, security };
  if (security === "reality") {
    if (!/^[\w-]{43}$/.test(q.pbk || "") || !/^(?:[\da-f]{2}){0,8}$/i.test(q.sid || "") || !hostOK(serverName)) fail();
    transport.reality = { serverName, fingerprint: q.fp || "chrome", password: q.pbk, shortId: q.sid || "", spiderX: q.spx || "" };
  }
  if (security === "tls") transport.tls = { serverName, fingerprint: q.fp || "chrome", alpn: q.alpn?.split(",") };
  if (network === "ws") transport.ws = { host: q.host || serverName, path: q.path || "/" };
  if (network === "grpc") transport.grpc = { serviceName: q.serviceName || "", authority: q.authority, multiMode: q.mode === "multi" };
  if (network === "xhttp") transport.xhttp = { host: q.host || serverName, path: q.path || "/", mode: q.mode || "auto" };
  if (network === "httpupgrade") transport.httpupgrade = { host: q.host || serverName, path: q.path || "/" };
  const account = protocol === "vmess" ? { id, security: q.scy || "auto" } : { id, encryption: "none", flow: q.flow || "" };
  const credentials = ["vless", "vmess"].includes(protocol) ? account : { password: id, method: q.method };
  return make(credentials, transport);
}
