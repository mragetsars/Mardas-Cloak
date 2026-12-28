import http from "node:http";
import https from "node:https";
import tls from "node:tls";
import type { Duplex } from "node:stream";
import type { IncomingMessage } from "node:http";
import { gunzip } from "node:zlib";

/** How ensureTun2socks downloads: through foxhole's own proxy (the VPN: GitHub can be slow or blocked where the user is), with progress. */
export interface DownloadVia {
  proxy?: { host: string; port: number };
  say?: (msg: string) => void; // progress for the TUI's status line; without it the CLI prints one line
}

/** Opens a connection to host:port that isn't the local proxy's: Firefox VPN's own, while it's off (proxy.ts vpnTunnel). */
export type Tunnel = (host: string, port: number) => Promise<Duplex>;

/** GETs `url` over https through `proxy`'s HTTP CONNECT, or a tunnel it opens, when given; resolves with the response, redirects not followed. */
export function httpsGet(url: string, proxy?: DownloadVia["proxy"] | Tunnel, headers: Record<string, string> = {}, signal?: AbortSignal): Promise<IncomingMessage> {
  return new Promise((resolve, reject) => {
    const u = new URL(url);
    const request = (socket?: Duplex) => {
      // No `agent` option: with one (even `false`), Node ignores createConnection and dials directly. Without
      // an agent it can't tell https's port either, so say it, or the Host header gets ":80" (a redirect loop).
      const opts = { defaultPort: 443, headers, ...(signal && { signal }), ...(socket && { createConnection: () => tls.connect({ socket, servername: u.hostname }) }) };
      const req = https.get(u, opts, resolve);
      // idle 30 s (60 if a write came last: Node lets that lapse pass): a stalled download fails. req.setTimeout:
      // the `timeout` option isn't set on a socket createConnection gives
      req.setTimeout(30_000, () => req.destroy(new Error("timed out"))).on("error", reject);
    };
    if (!proxy) return request();
    if (typeof proxy === "function") return void proxy(u.hostname, Number(u.port || 443)).then(request, reject);
    const tunnel = http.request({ host: proxy.host, port: proxy.port, method: "CONNECT", path: `${u.hostname}:${u.port || 443}`, timeout: 30_000, ...(signal && { signal }) });
    tunnel.on("connect", (res, socket) => {
      if (res.statusCode === 200) return request(socket);
      socket.destroy();
      reject(new Error(`proxy answered ${res.statusCode}`));
    });
    tunnel.on("timeout", () => tunnel.destroy(new Error("timed out"))).on("error", reject).end();
  });
}

/**
 * GETs `url` into memory (through `proxy`'s CONNECT when given), following redirects; gzipped on the way where the
 * server will (lists: a third of the data). `limit.max`: an answer of more bytes than that, as sent or unpacked, is
 * refused as it comes (a small file's server can't fill the memory); `limit.signal` ends it (the caller's deadline:
 * the 30 s here are between two pieces, and a server sending a byte now and then never runs into them). An answer
 * that isn't the file fails with its HTTP `status` on the error.
 */
export async function download(url: string, proxy?: DownloadVia["proxy"] | Tunnel, onData: (got: number, total: number) => void = () => {}, hops = 5, limit: { max?: number; signal?: AbortSignal } = {}): Promise<Buffer> {
  const res = await httpsGet(url, proxy, { "accept-encoding": "gzip" }, limit.signal);
  const { statusCode = 0, headers } = res;
  if (statusCode >= 300 && statusCode < 400 && headers.location && hops > 0) {
    res.resume();
    return download(new URL(headers.location, url).href, proxy, onData, hops - 1, limit);
  }
  if (statusCode !== 200) {
    res.resume();
    throw Object.assign(new Error(`HTTP ${statusCode}`), { status: statusCode });
  }
  const max = limit.max ?? Infinity;
  const total = Number(headers["content-length"]) || 0;
  const chunks: Buffer[] = [];
  let got = 0;
  return new Promise((resolve, reject) => {
    const tooBig = () => new Error(`more than ${max} bytes`);
    if (total > max) return void (res.destroy(), reject(tooBig()));
    res.on("data", (c: Buffer) => {
      if ((got += c.length) > max) return void (res.destroy(), reject(tooBig()));
      chunks.push(c);
      onData(got, total);
    });
    res.on("end", () => {
      const body = Buffer.concat(chunks);
      if (headers["content-encoding"] !== "gzip") return resolve(body);
      gunzip(body, Number.isFinite(max) ? { maxOutputLength: max } : {}, (err, out) => (err ? reject(err) : resolve(out)));
    });
    res.on("error", reject);
  });
}
