import { execFile } from "node:child_process";
import { promisify } from "node:util";

const exec = promisify(execFile);
const IS_WIN = process.platform === "win32";

/** True for virtual/VPN interfaces we must not treat as the real uplink. Pure. */
export function isVpnDev(dev: string): boolean {
  return /^(tun|tap|wg|ppp|utun|gpd|nordlynx|proton|ipsec)/i.test(dev); // ipsec: macOS's IKEv2 (Windscribe's, say)
}

// Which VPN is on, where its device (tun0) says little: by its device's name, else by a process that runs only while its
// tunnel's up. An app's always-on parts (its window, a service: Windscribe's, Clash Verge's) say nothing, so aren't here.
const VPN_DEVS: [RegExp, string][] = [
  [/mullvad/i, "Mullvad VPN"],
  [/^windscribe/i, "Windscribe"], // Windows names adapters for their apps
  [/^nordlynx/i, "NordVPN"],
  [/^(proton|pvpn)/i, "Proton VPN"],
  [/^(meta|mihomo|clash)/i, "Clash"],
  [/^cscotun/i, "Cisco AnyConnect"],
  [/^gpd/i, "GlobalProtect"],
  [/^tailscale/i, "Tailscale"],
  [/^wg/i, "WireGuard"],
];
const VPN_TUNNELS: [RegExp, string][] = [
  [/windscribe(openv|wire|wstun|ikev)/i, "Windscribe"], // its OpenVPN, WireGuard, Stealth (ps cuts names to 15 letters)
  [/(^|[\\/])openconnect(\.exe)?$/i, "OpenConnect"],
  [/(^|[\\/])openvpn(\.exe)?$/i, "OpenVPN"],
];
export const SPLIT_ROUTES = "0/1 split routes"; // another VPN's, on a device not known

/** Which VPN apps these are, by `dev`'s name, else the tunnels among these processes' names, each once. Pure. */
export function vpnAppsIn(dev: string | null, processes: string[]): string[] {
  const byDev = dev && VPN_DEVS.find(([re]) => re.test(dev))?.[1];
  if (byDev) return [byDev];
  return [...new Set(processes.map((p) => VPN_TUNNELS.find(([re]) => re.test(p.trim()))?.[1]).filter((n): n is string => !!n))];
}

/** The VPN apps on `dev` now, for OtherVpnError: [] when none's known, or the processes can't be listed. */
export async function runningVpnApps(dev: string | null): Promise<string[]> {
  try {
    if (IS_WIN) return vpnAppsIn(dev, (await exec("tasklist", ["/fo", "csv", "/nh"], { windowsHide: true })).stdout.split(/\r?\n/).map((l) => l.split('","')[0].replace(/^"/, "")));
    return vpnAppsIn(dev, (await exec("ps", ["-A", "-o", "comm="])).stdout.split("\n"));
  } catch {
    return [];
  }
}

/**
 * Another VPN takes all the traffic (`dev`: its device, where it's known; `apps`: the VPN apps running): whole-system
 * mode's routes would lose to its, and its kill switch, where it has one, would stop what goes around it. The proxy
 * works alongside it, its connections going through that VPN.
 */
export class OtherVpnError extends Error {
  constructor(
    readonly dev: string | null,
    readonly apps: string[] = [],
  ) {
    const on = dev && dev !== SPLIT_ROUTES ? `on ${dev}` : null;
    const what = [apps.join(" or "), on].filter(Boolean).join(", ") || SPLIT_ROUTES;
    super(`Another VPN is on (${what}) and takes all the traffic: turn it off for whole-system mode; the proxy works alongside it`);
  }
}
