import { createRequire } from "node:module";
import { fail, MAX, LIMIT } from "./model.js";
import { normalize } from "./protocols.js";
import { wireguard } from "./native.js";

const require = createRequire(import.meta.url);
const aliases = new Map([["ss","shadowsocks"],["socks5","socks"],["hy2","hysteria2"]]);
const yes = value => value === true || value === "true" || value === 1 || value === "1";
const list = v => {
  if (!Array.isArray(v)) return v;
  if (v.length > 32 || v.some(item => typeof item !== "string")) fail();
  return v.join(",");
};

// Keep aliases from multiplying work or constructing recursive credential fields.
function validateTree(root) {
  const seen = new Set();
  let budget = LIMIT * 2, count = 0;
  function visit(value, depth) {
    if (depth > 32 || ++count > 120000) fail("limit");
    if (typeof value === "string" && (budget -= value.length) < 0) fail("limit");
    if (value && typeof value === "object") {
      if (seen.has(value)) fail();
      seen.add(value);
      for (const child of Object.values(value)) visit(child, depth + 1);
    }
  }
  visit(root, 0);
}

// Project only supported proxy fields. Never execute a feed's own rules, listeners or plugins.
export function structuredProxy(p) {
  const sip = !p.type && p.method && p.server_port;
  const protocol = sip ? "shadowsocks" : aliases.get(p.type) ?? p.type;
  if (p.detour || p.via || p["dialer-proxy"] || p.plugin || p["plugin-opts"] || p.plugin_opts ||
      yes(p["skip-cert-verify"]) || yes(p.tls?.insecure) || p.tls?.certificate_path || p.tls?.certificate ||
      p.tls?.certificate_public_key_sha256 || p.tls?.ech?.enabled || +p.alterId > 0 || +p.alter_id > 0) fail();
  if (p.server_ports || p["port-hopping"] || p.ports || p["certificate-fingerprint"] || p["client-key"]) fail();
  const host = p.server, port = p.server_port ?? p.port, title = p.name ?? p.tag ?? p.remarks;
  if (protocol === "wireguard") {
    if (p.peers && p.peers.length !== 1) fail();
    const peer = p.peers?.[0] ?? p;
    return wireguard({ title, host: peer.address ?? host, port: peer.port ?? port,
      address: p["ip"] || p.local_address || p.address, privateKey: p["private-key"] ?? p.private_key,
      publicKey: peer["public-key"] ?? peer.public_key ?? p.peer_public_key, mtu: p.mtu,
      allowed: peer.allowed_ips || peer["allowed-ips"], psk: peer["pre-shared-key"] ?? peer.pre_shared_key, reserved: peer.reserved });
  }
  const t = p.transport || {}, tls = p.tls || {};
  const reality = p["reality-opts"] || (yes(tls.reality?.enabled) && tls.reality);
  const ws = p["ws-opts"] || t, grpc = p["grpc-opts"] || t;
  const type = t.type || (p.server_port != null ? undefined : p.network);
  const user = protocol === "tuic" ? p.uuid : (p.username ?? p.user);
  if (protocol === "socks" && p.version && +p.version !== 5) fail();
  if (protocol === "trojan" && (p.tls === false || p.tls === "false" || tls.enabled === false)) fail();
  const id = ["vmess","vless"].includes(protocol) ? p.uuid : p.password;
  return normalize({ protocol, host, port, title, id, user,
    q: { type, security: reality ? "reality" : yes(tls) || yes(tls.enabled) ? "tls" : undefined,
      sni: p.sni || p.servername || tls.server_name, fp: p["client-fingerprint"] || tls.utls?.fingerprint,
      pbk: reality?.["public-key"] ?? reality?.public_key, sid: reality?.["short-id"] ?? reality?.short_id,
      alpn: list(p.alpn || tls.alpn), method: p.cipher || p.method, flow: p.flow,
      scy: p.security || p.cipher, host: ws.headers?.Host ?? ws.headers?.host, path: ws.path,
      serviceName: grpc["grpc-service-name"] || grpc.service_name, hostKey: list(p.host_key),
      obfs: p.obfs?.type ?? p.obfs, "obfs-password": p["obfs-password"] ?? p.obfs?.password } });
}

export function xrayProxy(o) {
  const s = o.settings ?? {}, t = o.streamSettings ?? {};
  if (o.proxySettings || t.sockopt?.dialerProxy || t.tlsSettings?.allowInsecure ||
      t.tlsSettings?.certificates || t.tlsSettings?.pinnedPeerCertSha256 || t.tlsSettings?.echConfigList) fail();
  const servers = s.vnext || s.servers || [s];
  if (!Array.isArray(servers) || servers.length !== 1) fail();
  const server = servers[0];
  if (server.users && server.users.length !== 1) fail();
  const user = server.users?.[0] || server;
  const a = t.realitySettings || t.tlsSettings || {};
  const w = t.wsSettings || t.xhttpSettings || t.httpupgradeSettings || {};
  const g = t.grpcSettings || {};
  if (o.protocol === "wireguard") {
    if (s.peers?.length !== 1) fail();
    const peer = s.peers[0];
    const [host,port] = peer.endpoint.split(":");
    return wireguard({ host,port,title:o.tag,address:s.address,privateKey:s.secretKey,publicKey:peer.publicKey,
      psk:peer.preSharedKey,allowed:peer.allowedIPs,keepalive:peer.keepAlive,mtu:s.mtu,reserved:s.reserved });
  }
  if (o.protocol === "hysteria" && +s.version !== 2) fail();
  return normalize({ protocol: o.protocol === "hysteria" ? "hysteria2" : o.protocol,
    host: server.address, port: server.port, title: o.tag, user: user.user,
    id: user.id ?? user.password ?? user.pass ?? t.hysteriaSettings?.auth,
    q: { type:t.network, security:t.security, method:user.method, encryption:user.encryption, flow:user.flow,
      scy:user.security, host:w.host ?? w.headers?.Host, path:w.path, mode:w.mode || (g.multiMode ? "multi" : undefined),
      serviceName:g.serviceName, authority:g.authority, sni:a.serverName, fp:a.fingerprint,
      pbk:a.publicKey ?? a.password, sid:a.shortId, spx:a.spiderX, alpn:list(a.alpn) } });
}

export function structured(text, yaml) {
  let data;
  if (yaml) {
    const reader = require("./yaml.cjs");
    data = reader.load(text, { schema: reader.FAILSAFE_SCHEMA, maxDepth: 30, maxTotalMergeKeys: 0 });
  } else data = JSON.parse(text);
  validateTree(data);
  const rows = Array.isArray(data) ? data : data.proxies ?? data.outbounds ?? data.servers ?? (data.endpoints ? [] : [data]);
  if (!Array.isArray(rows) || (data.endpoints && !Array.isArray(data.endpoints))) fail();
  if (rows.length + (data.endpoints?.length || 0) > MAX * 2) fail("limit");
  return [...rows, ...(data.endpoints || [])];
}
