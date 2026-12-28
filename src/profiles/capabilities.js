const xray = new Set(["vless","vmess","trojan","shadowsocks","socks","http","wireguard","hysteria2"]);
const optional = new Set(["tuic","ssh","openvpn"]);

export function requiredEngine({ definition: { protocol, credentials } }) {
  if (optional.has(protocol) || (protocol === "hysteria2" && credentials.obfs)) return "sing-box";
  return xray.has(protocol) ? "xray" : null;
}
