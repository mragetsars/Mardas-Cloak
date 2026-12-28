// What the TUI shows about the user's network: Wi-Fi (and its name) or wired, and
// the public IP (the VPN exit's when connected). Read-only, no root.
import { execFile } from "node:child_process";
import { promisify } from "node:util";
import http from "node:http";
import { isIP } from "node:net";
import { setTimeout as delay } from "node:timers/promises";
import { readFileSync } from "node:fs";
import { networkInterfaces } from "node:os";

const exec = promisify(execFile);

/** Wireless interfaces in `iw dev`. Pure. */
export function parseIwDev(out: string): string[] {
  return [...out.matchAll(/^\s*Interface\s+(\S+)/gm)].map((m) => m[1]);
}

/** SSID from `iw dev <if> link`, `netsh wlan show interfaces`, or macOS's `ipconfig getsummary` / `networksetup -getairportnetwork`. Pure. */
export function parseSsid(out: string): string | null {
  const m = out.match(/^[ \t]*(?:SSID[ \t]*:|Current Wi-Fi Network:)[ \t]*(\S.*?)[ \t]*$/m);
  if (!m || m[1] === "<redacted>") return null; // newer macOS hides it without location access
  return m[1];
}

/** The in-use network's name in `nmcli -t -f IN-USE,SSID device wifi list` (terse mode escapes ":" and "\"). Pure. */
export function parseNmcliWifi(out: string): string | null {
  const m = out.match(/^\*:(.+)$/m);
  return m ? m[1].replace(/\\([:\\])/g, "$1") : null;
}

/** iw prints a name's non-ASCII bytes (and backslashes, edge spaces) as \xNN: back to UTF-8 text, e.g. a Persian name. Pure. */
export const unescapeIw = (s: string): string =>
  Buffer.from(s.replace(/\\x([0-9a-f]{2})/gi, (_, h: string) => String.fromCharCode(parseInt(h, 16))), "latin1").toString("utf8");

// a command's output, failed or not (netsh exits 1 where it won't tell the Wi-Fi's name)
const run = (cmd: string, args: string[], env?: Record<string, string>) =>
  exec(cmd, args, { timeout: 3000, windowsHide: true, ...(env && { env: { ...process.env, ...env } }) }).then(
    (r) => r.stdout,
    (e: { stdout?: string }) => e.stdout ?? "",
  );

/**
 * What stands for the Wi-Fi's name where the system shows it only to apps allowed Location (macOS 14.4+, Windows 11
 * 24H2+, Android: the name can tell where you are). On Windows and Android the window offers to ask, in so many words first.
 */
export const WIFI_HIDDEN = "name hidden";

/** Windows hides the name from apps without Location, and netsh says so, with its Settings page's address. Pure. */
export const windowsHidesWifi = (out: string): boolean => !parseSsid(out) && out.includes("ms-settings:privacy-location");

// JXA, argv[0] the Wi-Fi device: the scan record macOS 15 caches in its SystemConfiguration store, unredacted (empty
// in macOS 27)
const SCAN_RECORD_SSID = `function run(argv) {
  ObjC.import("SystemConfiguration");
  try {
    const st = ObjC.castRefToObject($.SCDynamicStoreCopyValue(null, $("State:/Network/Interface/" + argv[0] + "/AirPort")));
    return $.NSKeyedUnarchiver.unarchiveObjectWithData(st.objectForKey("CachedScanRecord")).objectForKey("SSID_STR").js;
  } catch {
    return "";
  }
}`;

let verboseAt = 0;
/**
 * macOS: has the network helper (root, no password, once it's installed) turn on ipconfig's verbose mode, where it no
 * longer redacts the name. It's tried at most once a minute, as the name's looked at every five seconds. Whether it ran.
 */
async function macVerbose(): Promise<boolean> {
  if (Date.now() - verboseAt < 60_000) return false;
  verboseAt = Date.now();
  const { helperInstalled, helperPriv } = await import("./helper.js"); // not at the top: helper.ts leads back to this file
  return helperInstalled() && helperPriv().run(["ipconfig", "setverbose", "1"]).then(() => true, () => false);
}

/** The connected Wi-Fi's name, or null (wired, offline, or unknown). */
export async function wifiName(): Promise<string | null> {
  if (process.platform === "win32") {
    const out = await run("netsh", ["wlan", "show", "interfaces"]);
    return parseSsid(out) ?? (windowsHidesWifi(out) ? WIFI_HIDDEN : null);
  }
  if (process.platform === "darwin") {
    const ports = await run("networksetup", ["-listallhardwareports"]);
    const dev = ports.match(/Hardware Port: Wi-Fi\s*\nDevice:\s*(\S+)/)?.[1] ?? "en0";
    const read = () => run("ipconfig", ["getsummary", dev]);
    const summary = await read();
    const ssid = parseSsid(summary) ?? parseSsid(await run("networksetup", ["-getairportnetwork", dev]));
    if (ssid || !/^\s*SSID\s*:\s*<redacted>/m.test(summary)) return ssid;
    // redacted: ipconfig's verbose mode shows it; else (no network helper yet) macOS 15's scan record
    return ((await macVerbose()) && parseSsid(await read())) || (await run("osascript", ["-l", "JavaScript", "-e", SCAN_RECORD_SSID, dev])).trim() || WIFI_HIDDEN;
  }
  // NetworkManager first (Ubuntu, Fedora, Mint…): always there, and it gives the name in UTF-8,
  // where iw isn't always installed. Cached results only: no Wi-Fi scan on each check.
  const nm = await run("nmcli", ["-t", "-f", "IN-USE,SSID", "device", "wifi", "list", "--rescan", "no"], { LC_ALL: "C.UTF-8" });
  const name = parseNmcliWifi(nm);
  if (name) return name;
  for (const dev of parseIwDev(await run("iw", ["dev"]))) {
    const ssid = parseSsid(await run("iw", ["dev", dev, "link"]));
    if (ssid) return unescapeIw(ssid);
  }
  return null;
}

/**
 * What lets other devices reach `port` through the firewall, given which one is on: firewalld
 * (on by default on Fedora; most spins and Server use zones that close the proxy's port) or
 * ufw (off by default on Ubuntu, `ufwConf` is /etc/ufw/ufw.conf). Pure.
 */
export function firewallCommands(firewalld: boolean, ufwConf: string | null, port: number): string[] | null {
  if (firewalld) return [`sudo firewall-cmd --permanent --add-port=${port}/tcp`, "sudo firewall-cmd --reload"];
  if (ufwConf && /^\s*ENABLED\s*=\s*yes/m.test(ufwConf)) return [`sudo ufw allow ${port}/tcp`];
  return null;
}

/** firewallCommands for this computer (Linux only; reading needs no root). */
export async function firewallHint(port: number): Promise<string[] | null> {
  if (process.platform !== "linux") return null;
  const firewalld = (await run("systemctl", ["is-active", "firewalld"])).trim() === "active";
  let ufw: string | null = null;
  try {
    ufw = readFileSync("/etc/ufw/ufw.conf", "utf8");
  } catch {
    /* no ufw */
  }
  return firewallCommands(firewalld, ufw, port);
}

/**
 * This computer's interface on the local network, skipping VPN, container and loopback interfaces, and a phone's mobile
 * data (Qualcomm's rmnet, MediaTek's ccmni, …): on a phone sharing its hotspot, the hotspot's is the one others reach.
 */
function lanInterface(ifaces: ReturnType<typeof networkInterfaces> = networkInterfaces()): { name: string; address: string } | null {
  for (const [name, addrs] of Object.entries(ifaces)) {
    if (/^(lo|docker|br-|veth|virbr|tun|tap|wg|utun|ppp|tailscale|zt|foxhole|vEthernet|Loopback|(r_)?rmnet|ccmni|seth_|pdp|wwan|v4-|clat)/i.test(name)) continue;
    const a = addrs?.find((x) => x.family === "IPv4" && !x.internal && !x.address.startsWith("169.254."));
    if (a) return { name, address: a.address };
  }
  return null;
}

/** The IPv4 address of the interface named `dev` (as the routing table names it), or null. */
export function ipv4Of(dev: string, ifaces: ReturnType<typeof networkInterfaces> = networkInterfaces()): string | null {
  return ifaces[dev]?.find((a) => a.family === "IPv4" && !a.internal)?.address ?? null;
}

/** This computer's address on the local network (for other devices to reach the proxy). */
export function lanIp(ifaces: ReturnType<typeof networkInterfaces> = networkInterfaces()): string | null {
  return lanInterface(ifaces)?.address ?? null;
}

/** What this computer is online through, for the TUI. */
export async function network(): Promise<string | null> {
  return describeNetwork(await wifiName(), lanInterface()?.name);
}

/** "Wi-Fi · <name>", "Wi-Fi", "Ethernet (wired)", or null when offline, from the Wi-Fi name and the LAN interface's. Pure. */
export function describeNetwork(wifi: string | null, iface: string | undefined): string | null {
  if (wifi) return `Wi-Fi · ${wifi}`;
  if (!iface) return null;
  // Not every Wi-Fi name is readable (Windows wants location access, Linux `iw`): go by the interface.
  return /^wl|wi-?fi|wireless/i.test(iface) ? "Wi-Fi" : "Ethernet (wired)";
}

export const IP_HOST = "api.ipify.org";
// Relay mode asks Cloudflare instead: Google's fetches pass the user's own IP on in X-Forwarded-For, which ipify
// reports; Cloudflare's trace reports the address that connected (Google's), which is what most sites go by.
export const TRACE_HOST = "www.cloudflare.com";
/** The IP in an answer from ipify (just the IP), or from Cloudflare's trace (`trace`: an ip= line). Pure. */
export const ipIn = (text: string, trace: boolean): string | null => {
  const ip = (trace ? (text.match(/^ip=(.+)$/m)?.[1] ?? "") : text).trim();
  return ip.length <= 45 && !ip.includes("%") && isIP(ip) ? ip : null;
};

/** Where an address is, as Cloudflare's trace places it (its loc= line): ISO 3166's two letters; null where it doesn't know ("XX"), it's Tor's ("T1") or that's no trace. Pure. */
export const locIn = (text: string): string | null => {
  const loc = text.match(/^loc=([A-Z]{2})\s*$/m)?.[1];
  return loc && loc !== "XX" && loc !== "T1" ? loc : null;
};

/** The public IP the internet sees, and the country Cloudflare places it in (null: not said). */
export interface Exit {
  ip: string;
  country: string | null;
}

type ProxyAddress = { host: string; port: number };

/**
 * The public IP the internet sees. With `proxy`, asks through foxhole's own HTTP
 * proxy, so it's the VPN exit's; without, it's whatever the system routes (global
 * mode tunnels that too). Tries `tries` times, 1.5s apart: the first check often
 * races a tunnel that's still coming up. Null if unreachable. `plain`: relay mode (over plain HTTP, from TRACE_HOST).
 */
export const publicIp = (proxy?: ProxyAddress, tries = 3, plain = false, signal?: AbortSignal): Promise<string | null> =>
  asked(proxy, tries, plain, (text) => ipIn(text, plain), signal);

/** The Hub also needs the country reported by the trace. */
export const publicExit = (proxy?: ProxyAddress, tries = 3, signal?: AbortSignal): Promise<Exit | null> =>
  asked(proxy, tries, true, (text) => {
    const ip = ipIn(text, true);
    return ip ? { ip, country: locIn(text) } : null;
  }, signal);

/** After routing starts, a single slow IP service shouldn't hold up a working
 * personal tunnel. A quick ipify response still uses just one request. */
export async function tunnelExitIp(): Promise<string | null> {
  const stop = new AbortController();
  const { signal } = stop;
  const requireIp = (ip: string | null) => {
    if (!ip) throw new Error("No exit IP");
    return ip;
  };
  try {
    const primary = publicIp(undefined, 3, false, signal).then(requireIp);
    const backup = delay(1500, undefined, { signal }).then(async () => {
      const text = await askOnce(undefined, "https-trace", signal);
      return requireIp(text && ipIn(text, true));
    });
    return await Promise.any([primary, backup]);
  } catch {
    return null;
  } finally {
    stop.abort();
  }
}

async function asked<T>(proxy: ProxyAddress | undefined, tries: number, plain: boolean, read: (text: string) => T | null, signal?: AbortSignal): Promise<T | null> {
  for (let i = 1; !signal?.aborted; i++) {
    const text = await askOnce(proxy, plain ? "http-trace" : "ipify", signal);
    if (signal?.aborted) return null;
    const got = text === null ? null : read(text);
    if (got || i >= tries) return got;
    try {
      await delay(1500, undefined, { signal });
    } catch {
      return null; // superseded while waiting to retry
    }
  }
  return null;
}

// A trace is a few hundred bytes. Bound both the decoded response and the whole
// attempt, including a peer that trickles data without ever going idle.
const MAX_REPLY = 8192;
async function askOnce(proxy: ProxyAddress | undefined, source: "ipify" | "https-trace" | "http-trace", signal?: AbortSignal): Promise<string | null> {
  const stop = new AbortController();
  const cancel = () => stop.abort();
  const timer = setTimeout(cancel, 8000);
  signal?.addEventListener("abort", cancel, { once: true });
  try {
    if (signal?.aborted) return null;
    const [host, path] = source !== "ipify" ? [TRACE_HOST, "/cdn-cgi/trace"] : [IP_HOST, "/"];
    if (!proxy) {
      const res = await fetch(`${source === "http-trace" ? "http" : "https"}://${host}${path}`, { signal: stop.signal });
      if (!res.ok || !res.body) {
        await res.body?.cancel();
        return null;
      }
      const reader = res.body.getReader();
      const parts: Uint8Array[] = [];
      let size = 0;
      for (;;) {
        const { done, value } = await reader.read();
        if (done) return Buffer.concat(parts).toString("utf8");
        if ((size += value.length) > MAX_REPLY) {
          await reader.cancel();
          return null;
        }
        parts.push(value);
      }
    }
    return await new Promise<string | null>((resolve, reject) => {
      http.get(
        { host: proxy.host, port: proxy.port, path: `http://${host}${path}`, headers: { Host: host }, signal: stop.signal },
        (res) => {
          let body = "";
          const discard = () => { resolve(null); res.destroy(); };
          res.on("error", reject);
          if (res.statusCode !== 200) return discard();
          res.on("data", (chunk: Buffer) => {
            if (body.length + chunk.length > MAX_REPLY) return discard();
            body += chunk.toString("latin1"); // the relevant fields are ASCII
          });
          res.on("end", () => resolve(body));
        },
      ).on("error", reject);
    });
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener("abort", cancel);
  }
}
