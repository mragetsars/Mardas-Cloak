import dns from "node:dns";
import { lookup } from "node:dns/promises";

// Last-resort IPv4 addresses for the public Firefox VPN endpoints only. Snapshot of
// Mozilla's server list and A records on 2026-12-16. The exit depends on the IP:
// never substitute a different location or infer an address for an unknown name.
// These are dial targets only. TLS must still authenticate the original hostname.
const services = new Set([
  "vpn.mozilla.org", "api.accounts.firefox.com", "profile.accounts.firefox.com",
  "firefox.settings.services.mozilla.com",
]);
const exits = new Map(Object.entries({
  us: 1, ca: 2, muc139: 8, lfpb115: 9, eglc860: 10, p: 11, akl103: 12, bru148: 14,
  cph232: 15, dub43: 16, ehrd229: 17, essb127: 18, hel141: 19, faor73: 20, kul98: 21,
  leto235: 22, lis149: 23, mmqt107: 24, lime121: 25, osl65: 26, rjtf770: 27, scl222: 28,
  skbo234: 29, sof151: 30, vie63: 31, wsat188: 32, ysbk106: 33, acc96: 34, bkk228: 35,
  eze223: 36, icn145: 37, mnl215: 38, sbsp209: 39, spjc128: 40,
}).map(([id, n]) => [`${id}.m1.fastly-masque.net`, `23.235.42.${n}`]));

function backup(host: string, err: NodeJS.ErrnoException): string | undefined {
  if (err.code !== "ENOTFOUND" && err.code !== "EAI_AGAIN") return;
  const name = host.toLowerCase();
  return services.has(name) ? "151.101.1.91" : exits.get(name);
}

/** VPN sockets alone use this fallback. Never change OS DNS, browsing, split rules or DNS health checks. */
export function endpointAddresses(host: string, family = 0): Promise<dns.LookupAddress[]> {
  return new Promise((resolve, reject) => {
    dns.lookup(host, { all: true, family }, (err, found) => {
      if (!err) return resolve(found);
      const ip = family !== 6 && backup(host, err);
      if (!ip) return reject(err);
      resolve([{ address: ip, family: 4 }]);
    });
  });
}

/** Whole-system routing needs an IPv4 pin before tunnel DNS can start. Keep an existing pin first. */
export async function endpointIPv4(host: string, pinned?: string | null): Promise<string> {
  try {
    return (await lookup(host, { family: 4 })).address;
  } catch (err) {
    const ip = pinned ?? backup(host, err as NodeJS.ErrnoException);
    if (ip) return ip;
    throw err;
  }
}
