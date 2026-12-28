// Contracts and endpoint selection shared by all system routing implementations.
import type { spawn } from "node:child_process";
import { GUARDIAN_HOST, pinnedGuardian } from "./guardian.js";
import { endpointIPv4 } from "./bootstrap.js";
import { isIP } from "node:net";
import { dialled } from "./serverlist.js";

// Private / special ranges must skip the tunnel: the VPN refuses them
// ("Destination IP Prohibited") and tunnelling them would break LAN access.
export const PRIVATE_CIDRS = ["10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "100.64.0.0/10"];

export interface DefaultRoute {
  gw: string | null;
  dev: string;
}

export interface Priv {
  run(argv: string[], quiet?: boolean): Promise<void>;
  /** With `lifeline`, the child's stdin stays open: it reads EOF once foxhole is gone, however it went. */
  spawn(argv: string[], lifeline?: boolean): ReturnType<typeof spawn>;
  /** The session is done with it: Windows' elevated helper (uacPriv) exits. */
  close?(): void;
  /** The root shell that undoes a killed session, where a shell can't be asked for (helper.ts). */
  guard?(orig: DefaultRoute): ReturnType<typeof spawn>;
  /** macOS's DNS relay without root (helper.ts): how to start it, and what its route commands go through. */
  relay?: { spawn(argv: string[]): ReturnType<typeof spawn>; via: string[] };
  /** The kill switch through the network helper (killswitch.ts, helper.ts): on, letting out `ips`; null: off. */
  killSwitch?(ips: string[] | null): Promise<void>;
}

/** How a platform follows the real uplink across network changes (Wi-Fi switch, reconnect). */
export interface Rerouter<U> {
  /** The real uplink (not our tunnel), or null while offline. */
  uplink(): Promise<U | null>;
  /** True when the bypass routes (or DNS) no longer lead out through `uplink`. */
  broken(uplink: U): Promise<boolean>;
  /** Moves the bypass routes (and DNS where it's per-network) to `uplink`. The tunnel stays up, so nothing leaks. */
  repin(uplink: U): Promise<void>;
  /** "en0 (192.168.1.1)", for messages. */
  label(uplink: U): string;
}

export interface GlobalSessionOptions {
  priv: Priv;
  server: { hostname: string; at?: string; via?: string; ip?: string; personal?: import("./serverlist.js").PersonalTransport };
  proxyHost: string;
  proxyPort: number;
  tun2socksPath: string;
  force: boolean;
  /** The kill switch (killswitch.ts): nothing leaves around the tunnel but the pins, even once the session's gone. */
  killSwitch?: boolean;
}

/**
 * The IPv4 address `server`'s connection is made to, which global mode pins around the tun: a door's own, its
 * bridge's (bridge.ts: that's what's dialled), else its name's, looked up; where there's no DNS (a kill switch left on
 * blocks it: killswitch.ts), the last pin or the known IPv4 for that specific Firefox VPN server.
 */
export async function addressOf(server: { hostname: string; at?: string; via?: string; ip?: string }): Promise<string> {
  const at = dialled(server);
  return isIP(at) ? at : endpointIPv4(at, server.ip);
}

/** Guardian's IPv4, for a session to pin: looked up, else, where there's no DNS (as addressOf), its last pin or known service address. */
export const guardianAddress = (): Promise<string> =>
  endpointIPv4(GUARDIAN_HOST, pinnedGuardian());
