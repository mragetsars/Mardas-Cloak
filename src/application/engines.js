import { existsSync } from "node:fs";
import { dirname, join, isAbsolute, basename } from "node:path";

import { requiredEngine } from "../profiles/capabilities.js";
export { requiredEngine } from "../profiles/capabilities.js";

const local = "127.0.0.1";
// Executables are host-owned. An imported document never supplies a program or arguments.
export function enginesFor(binary, extra = process.env.MARDAS_SING_BOX) {
  const sibling = binary && join(dirname(binary), process.platform === "win32" ? "sing-box.exe" :
    basename(binary) === "libxray.so" ? "libsingbox.so" : "sing-box");
  const paths = new Map();
  for (const [key,path] of [["xray", binary], ["sing-box", extra || sibling]]) {
    if (path && isAbsolute(path) && existsSync(path)) paths.set(key,path);
  }
  return {
    available: row => paths.has(requiredEngine(row)),
    command(row, ip, port, user, pass) {
      const key = requiredEngine(row), path = paths.get(key);
      if (!path) throw Error("Engine unavailable");
      const adapter = key === "xray" ? engineConfig : singConfig;
      return { path, args: key === "xray" ? ["run", "-config", "stdin:"] : ["run", "-c", "stdin"],
        config: JSON.stringify(adapter(row, ip, port, user, pass)) };
    },
  };
}

function xrayOutbound(row, ip) {
  const { protocol, credentials: c, transport } = row.definition;
  const { network, security, ...options } = transport;
  const address = { address: ip, port: row.port };
  if (protocol === "wireguard") {
    return { protocol, settings: { noKernelTun: true, secretKey: c.privateKey, address: c.addresses, mtu: c.mtu, reserved: c.reserved,
      peers: [{ endpoint: ip + ":" + row.port, publicKey: c.publicKey, preSharedKey: c.psk, allowedIPs: c.allowedIPs, keepAlive: c.keepalive }] } };
  }
  if (protocol === "hysteria2") {
    if (c.obfs) throw Error("Unsupported obfuscation");
    return { protocol: "hysteria", settings: { version: 2, ...address }, streamSettings: {
      network: "hysteria", security: "tls", tlsSettings: options.tls, hysteriaSettings: { version: 2, auth: c.password } } };
  }
  const streamSettings = { network, security };
  for (const key of ["reality", "tls", "ws", "grpc", "xhttp", "httpupgrade"]) {
    if (options[key]) streamSettings[key + "Settings"] = structuredClone(options[key]);
  }
  const settings = ["socks","http"].includes(protocol) ?
    { ...address, user:c.user, pass:c.password } :
    { ...c, ...address };
  return { protocol, settings, streamSettings };
}

export function engineConfig(row, ip, port, user, pass) {
  if (requiredEngine(row) !== "xray") throw Error("Unsupported Xray profile");
  return {
    log: { loglevel: "none" },
    inbounds: [{ listen: local, port, protocol: "socks", settings: { auth: "password", accounts: [{ user, pass }], udp: true, ip: local } }],
    outbounds: [xrayOutbound(row, ip)],
  };
}

export function singConfig(row, ip, port, user, pass) {
  const { protocol, credentials: c, transport: t } = row.definition;
  const server = { tag:"profile", server:ip, server_port:row.port };
  const base = { log: { disabled:true }, inbounds: [{ type:"socks", listen:local, listen_port:port,
    users:[{ username:user,password:pass }] }], route: { final:"profile" } };
  const outbound = { type:protocol, ...server };
  if (protocol === "openvpn") return { ...base, endpoints: [{
    type:"openvpn-client", ...server, system:false, network:t.network, username:c.user, password:c.password,
    auth:c.auth, cipher:c.cipher, data_ciphers:c.dataCiphers,
    tls: { certificate:c.ca, client_certificate:c.cert, client_key:c.key, control_wrap:c.wrap,
      remote_certificate_tls:"server", server_name:t.serverName, server_name_type:t.nameType },
  }] };
  if (protocol === "ssh") Object.assign(outbound, { user:c.user, password:c.password, host_key:[c.hostKey] });
  else if (["tuic","hysteria2"].includes(protocol)) {
    Object.assign(outbound, { password:c.password, tls:{ enabled:true, server_name:t.tls.serverName, alpn:t.tls.alpn } });
    if (protocol === "tuic") outbound.uuid = c.uuid;
    else if (c.obfs) outbound.obfs = c.obfs;
  } else throw Error("Unsupported sing-box profile");
  return { ...base, outbounds:[outbound] };
}
