import { request } from "node:https";
import { connect } from "node:tls";
import { isIP } from "node:net";
import { createSocket } from "node:dgram";
import { randomInt } from "node:crypto";
import { once } from "node:events";
import { setTimeout as wait } from "node:timers/promises";

// The engine must provide a socket. No fallback through the machine's default route.
export async function exchange(dial, signal, path = "/cdn-cgi/trace", bytes = 0) {
  signal.throwIfAborted();
  const host = path.startsWith("/__") ? "speed.cloudflare.com" : "www.cloudflare.com";
  const started = performance.now();
  const socket = await dial({ host, port:443 });
  if (signal.aborted) { socket.destroy(); signal.throwIfAborted(); }
  const secure = connect({ socket, servername:host, rejectUnauthorized:true });
  try {
    return await new Promise((resolve, reject) => {
      let size = 0;
      const trace = [];
      const req = request({
        host, port:443, defaultPort:443, path, signal, method:bytes ? "POST" : "GET",
        createConnection: () => secure,
        headers: { Connection:"close", "Accept-Encoding":"identity", ...(bytes && { "Content-Length":bytes }) },
      }, res => {
        const ms = Math.max(1, Math.round(performance.now() - started));
        res.on("error", reject).on("data", chunk => {
          size += chunk.length;
          if (size > (path.startsWith("/__down") ? 262144 : 8192)) res.destroy(Error("Size limit"));
          else if (host === "www.cloudflare.com") trace.push(chunk);
        });
        res.on("end", () => {
          if (res.statusCode !== 200 || (path.startsWith("/__down") && size !== 262144)) return reject(Error("Bad probe response"));
          const ip = /^ip=([a-f0-9:.]+)$/im.exec(Buffer.concat(trace).toString())?.[1];
          if (host === "www.cloudflare.com" && !isIP(ip || "")) return reject(Error("Unexpected trace"));
          resolve({ ms, ip, mbps: Math.round((bytes || size) * 8 / Math.max(1, performance.now() - started) / 10) / 100 });
        });
      });
      req.on("error", reject);
      req.end(bytes ? Buffer.alloc(bytes) : undefined);
    });
  } finally { secure.destroy(); }
}

export function summarize(samples) {
  const success = samples.filter(Boolean);
  const times = success.map(r => r.ms);
  const diffs = times.slice(1).map((n,i) => Math.abs(n - times[i]));
  const sorted = [...times].sort((a,b) => a-b);
  const mid = Math.floor(sorted.length / 2);
  return {
    delay: sorted.length ? Math.round((sorted[mid] + sorted[sorted.length - mid - 1]) / 2) : null,
    jitter: diffs.length ? Math.round(diffs.reduce((a,b) => a+b) / diffs.length) : undefined,
    passed: success.length, attempts:samples.length, exit:success.at(-1)?.ip,
  };
}

// A separate opt-in DNS echo measurement. HTTPS failures are not packet loss.
async function udpLoss(engine, signal) {
  const { socket, port } = await engine.associate();
  const udp = createSocket("udp4");
  const ids = new Set();
  let sent = 0;
  try {
    udp.connect(port, "127.0.0.1");
    await once(udp, "connect", { signal });
    let failed = false;
    udp.on("error", () => { failed = true; });
    udp.on("message", data => {
      // SOCKS reply, IPv4 source 1.1.1.1:53, DNS response with matching transaction ID.
      if (data.length >= 22 && data.readUInt32BE(0) === 1 && data.readUInt32BE(4) === 0x01010101 &&
          data.readUInt16BE(8) === 53 && (data[12] & 128)) ids.delete(data.readUInt16BE(10));
    });
    const start = randomInt(65531);
    for (let i = 0; i < 5; i++) {
      const packet = Buffer.from("00000001010101010035000001000001000000000000076578616d706c6503636f6d0000010001", "hex");
      packet.writeUInt16BE(start+i, 10);
      ids.add(start+i);
      udp.send(packet);
      sent++;
      await wait(120, null, { signal });
    }
    if (ids.size) await wait(1300, null, { signal });
    if (!failed && !socket.destroyed) return Math.round(ids.size * 100 / sent);
  } finally { udp.close(); socket.destroy(); }
}

export async function diagnose(engine, signal, extended = false, probe = exchange) {
  const samples = [];
  for (let i = 0; i < (extended ? 5 : 3); i++) {
    signal.throwIfAborted();
    const timeout = AbortSignal.any([signal, AbortSignal.timeout(5500)]);
    try { samples.push(await probe(engine.dial, timeout)); }
    catch { signal.throwIfAborted(); samples.push(null); }
  }
  const result = { ...summarize(samples), handshake:engine.handshakeMs, startup:engine.startupMs, at:Date.now() };
  if (extended && result.passed) {
    const speed = async (path, bytes) => {
      signal.throwIfAborted();
      const timeout = AbortSignal.any([signal, AbortSignal.timeout(12000)]);
      return (await probe(engine.dial, timeout, path, bytes))?.mbps;
    };
    result.down = await speed("/__down?bytes=262144", 0).catch(() => undefined);
    result.up = await speed("/__up", 65536).catch(() => undefined);
    if (engine.supportsUDP !== false && engine.associate && !signal.aborted) result.udpLoss = await udpLoss(engine, AbortSignal.any([signal, AbortSignal.timeout(6000)])).catch(() => undefined);
  }
  signal.throwIfAborted();
  return result;
}
