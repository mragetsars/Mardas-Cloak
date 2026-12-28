import { isIP } from "node:net";
import { endpoint, fail, safe } from "./model.js";

function key(value) {
  if (!safe(value) || !/^[a-z0-9+/_-]{43}=?$/i.test(value)) fail();
  return Buffer.from(value, "base64url").toString("base64");
}

export function wireguard({ host, port, title, privateKey, publicKey, psk, address, mtu, reserved, keepalive, allowed }) {
  const addresses = (Array.isArray(address) ? address : String(address).split(",")).map(v => v.trim());
  if (!addresses.length || addresses.length > 8) fail();
  for (const value of addresses) {
    const [ip, bits, extra] = value.split("/");
    const family = isIP(ip);
    if (!family || extra != null || (bits != null && (!/^\d+$/.test(bits) || +bits > (family === 4 ? 32 : 128)))) fail();
  }
  // Only a full tunnel can serve as a general proxy. Never widen a peer's AllowedIPs.
  const allowedIPs = String(allowed || "0.0.0.0/0").split(",").map(v => v.trim());
  if (!allowedIPs.includes("0.0.0.0/0") || allowedIPs.some(v => !["0.0.0.0/0", "::/0"].includes(v))) fail();
  const credentials = { privateKey: key(privateKey), publicKey: key(publicKey), addresses, allowedIPs };
  if (psk) credentials.psk = key(psk);
  if (mtu != null) {
    if (!Number.isInteger(+mtu) || +mtu < 576 || +mtu > 9000) fail();
    credentials.mtu = +mtu;
  }
  if (keepalive != null) {
    if (!Number.isInteger(+keepalive) || +keepalive < 0 || +keepalive > 65535) fail();
    credentials.keepalive = +keepalive;
  }
  if (reserved) {
    const bytes = String(reserved).split(",").map(Number);
    if (bytes.length !== 3 || bytes.some(n => !Number.isInteger(n) || n < 0 || n > 255)) fail();
    credentials.reserved = bytes;
  }
  return endpoint("wireguard", host, Number(port), title, credentials, { network: "udp", security: "wireguard" });
}

export function parseWireguard(text) {
  const sections = { interface: new Map(), peer: new Map() };
  let section;
  for (const line of text.split(/\r?\n/)) {
    const s = line.split("#", 1)[0].trim();
    if (!s) continue;
    const block = /^\[(interface|peer)\]$/i.exec(s);
    if (block) {
      section = sections[block[1].toLowerCase()];
      if (section.size) fail();
      continue;
    }
    const pair = /^(\w+)\s*=\s*(.+)$/.exec(s);
    if (!pair || !section || /^(?:pre|post)(?:down|up)$/i.test(pair[1])) fail();
    const name = pair[1].toLowerCase();
    if (section.has(name) && name !== "address") fail();
    section.set(name, section.has(name) ? section.get(name) + "," + pair[2] : pair[2]);
  }
  const a = sections.interface, p = sections.peer;
  const [host, port, extra] = (p.get("endpoint") || "").split(":");
  if (extra || !p.has("allowedips")) fail();
  return wireguard({ host, port, privateKey: a.get("privatekey"), publicKey: p.get("publickey"),
    psk: p.get("presharedkey"), address: a.get("address"), allowed: p.get("allowedips"),
    mtu: a.get("mtu"), reserved: a.get("reserved"), keepalive: p.get("persistentkeepalive") });
}

// Import client data only. No paths, hooks, routing instructions or arbitrary engine JSON.
export function parseOpenVPN(text) {
  const blocks = new Map(), opts = new Map();
  let block, lines;
  for (const line of text.split(/\r?\n/)) {
    const s = line.trim();
    if (block) {
      if (s === "</" + block + ">") { blocks.set(block, lines.join("\n")); block = null; }
      else lines.push(line);
      continue;
    }
    if (!s || /^[#;]/.test(s)) continue;
    if (s.startsWith("<")) {
      const tag = /^<(ca|cert|key|tls-auth|tls-crypt|tls-crypt-v2|auth-user-pass)>$/.exec(s);
      if (!tag || blocks.has(tag[1])) fail();
      block = tag[1]; lines = [];
      continue;
    }
    const [k, ...args] = s.split(/\s+/);
    if (/^(up|down|script-security|plugin|route-up|ipchange|tls-verify|config|management|ca|cert|key|pkcs12|secret|tls-auth|tls-crypt|tls-crypt-v2|crl-verify|peer-fingerprint|compress|comp-lzo)$/.test(k)) fail();
    if (k === "remote" && opts.has(k)) fail();
    opts.set(k, args);
  }
  const first = k => opts.get(k)?.[0];
  const [host, port = first("port") || "1194", proto = first("proto") || "udp"] = opts.get("remote") || [];
  if (block || !opts.has("client") || !blocks.get("ca")?.includes("BEGIN CERTIFICATE") ||
      !(blocks.has("cert") && blocks.has("key") || blocks.has("auth-user-pass")) ||
      (opts.has("auth-user-pass") && !blocks.has("auth-user-pass")) ||
      !/^(udp|tcp)(4)?(-client)?$/.test(proto) || (first("dev") && !first("dev").startsWith("tun"))) fail();
  const credentials = { ca: blocks.get("ca"), cert: blocks.get("cert"), key: blocks.get("key"),
    auth: first("auth"), cipher: first("cipher"), dataCiphers: first("data-ciphers")?.split(":") };
  if (blocks.has("auth-user-pass")) {
    const [user,password] = blocks.get("auth-user-pass").split("\n");
    if (!user || !password || !safe(user) || !safe(password)) fail();
    Object.assign(credentials, { user, password });
  }
  for (const type of ["tls-auth", "tls-crypt", "tls-crypt-v2"]) if (blocks.has(type)) {
    if (credentials.wrap) fail();
    const direction = first("key-direction");
    credentials.wrap = { type: type.replaceAll("-", "_"), key: blocks.get(type),
      direction: direction === "1" ? "client" : direction === "0" ? "server" : undefined };
  }
  const [serverName, nameType] = opts.get("verify-x509-name") || [];
  if (serverName && (!safe(serverName) || !["name","name-prefix",undefined].includes(nameType))) fail();
  return endpoint("openvpn", host, Number(port), null, credentials,
    { network: proto.startsWith("udp") ? "udp" : "tcp", security: "tls", serverName, nameType });
}
