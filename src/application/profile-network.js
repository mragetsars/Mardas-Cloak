import { subscriptionInfo } from "../profiles/metadata.js";
import { createGunzip } from "node:zlib";
import { VERSION } from "../update.js";
import { lookup } from "node:dns/promises";
import { get } from "node:https";
import tls from "node:tls";
import { isIPv4, connect } from "node:net";
import { setTimeout as wait } from "node:timers/promises";
import { ConfigError, LIMIT, fail, hostOK, publicIP } from "./profile-import.js";

// Resolve once. Both the bypass route and the core must use exactly this address.
export async function address(host) {
  if (!hostOK(host)) fail();
  const ip = isIPv4(host) ? host : await Promise.race([
    lookup(host, { family: 4 }).then(r => r.address),
    wait(5000, null, { ref: false }),
  ]);
  if (!ip || !publicIP(ip)) fail();
  return ip;
}

export async function download(link, dial, headersOnly = false, redirects = 3, signal = AbortSignal.timeout(15000)) {
  signal.throwIfAborted();
  const url = new URL(link);
  if (url.protocol !== "https:" || url.username || url.password || link.length > 8192) fail("url");
  const ip = await address(url.hostname);
  const socket = dial && await dial({host: ip, port: Number(url.port || 443)});
  if (dial && !socket) fail("network");
  if (signal.aborted) { socket?.destroy(); signal.throwIfAborted(); }
  const route = socket
    ? { createConnection: () => tls.connect({ socket, servername: isIPv4(url.hostname) ? undefined : url.hostname,
        host: url.hostname, rejectUnauthorized: true }) }
    : { family: 4, agent: false, lookup: (_host, _opts, cb) => cb(null, ip, 4) };
  return new Promise((resolve, reject) => {
    const request = get(url, {
      ...route,
      signal, headers: { "User-Agent": "Foxhole/" + VERSION, "Accept-Encoding": "gzip, identity" },
    }, res => {
      if ([301,302,303,307,308].includes(res.statusCode) && res.headers.location && redirects) {
        res.destroy();
        try { return resolve(download(new URL(res.headers.location, url).href, dial, headersOnly, redirects - 1, signal)); }
        catch { return reject(new ConfigError("url")); }
      }
      if (res.statusCode !== 200) { res.destroy(); return reject(new ConfigError("network")); }
      const info = subscriptionInfo(res.headers);
      if (headersOnly) { res.destroy(); return resolve(info); }
      if (Number(res.headers["content-length"]) > LIMIT) { res.destroy(); return reject(new ConfigError("limit")); }
      const body = res.headers["content-encoding"] === "gzip" ? res.pipe(createGunzip()) : res;
      let wire = 0;
      res.on("error", reject).on("data", b => {
        if ((wire += b.length) > LIMIT) { reject(new ConfigError("limit")); body.destroy(); res.destroy(); }
      });
      let size = 0;
      const chunks = [];
      body.on("data", b => {
        size += b.length;
        if (size > LIMIT) { reject(new ConfigError("limit")); body.destroy(); request.destroy(); }
        else chunks.push(b);
      });
      body.on("error", err => { res.destroy(); reject(err); }).on("end", () => resolve({ text: Buffer.concat(chunks).toString("utf8"), ...info }));
    });
    request.on("error", reject);
  });
}

// TCP handshake time to the endpoint, not a promise of tunnel throughput.
export async function measure(row) {
  const host = await address(row.host);
  return new Promise(resolve => {
    const start = performance.now();
    const s = connect({ host, port: row.port });
    const finish = ms => { s.destroy(); resolve(ms); };
    s.setTimeout(3500, () => finish(null)).once("error", () => finish(null));
    s.once("connect", () => finish(Math.max(1, Math.round(performance.now() - start))));
  });
}
