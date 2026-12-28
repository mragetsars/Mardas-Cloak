import { spawn } from "node:child_process";
import { randomBytes } from "node:crypto";
import { once } from "node:events";
import net from "node:net";
import tls from "node:tls";
import { setTimeout as wait } from "node:timers/promises";
import { address } from "./profile-network.js";
import { enginesFor } from "./engines.js";
export { engineConfig, enginesFor } from "./engines.js";

const local = "127.0.0.1";
const failed = () => Error("Config connection failed");

async function freePort() {
  const listener = net.createServer().listen(0, local);
  await once(listener, "listening");
  const { port } = listener.address();
  await new Promise(resolve => listener.close(resolve));
  return port;
}

// Read exactly the handshake bytes. A server greeting in the same packet belongs to the client.
function read(s, n) {
  return new Promise((resolve, reject) => {
    const end = () => { clear(); reject(failed()); };
    const clear = () => s.off("readable", take).off("close", end).off("end", end);
    const take = () => {
      const buf = s.read(n);
      if (buf) { clear(); resolve(buf); }
      else if (s.destroyed || s.readableEnded) end();
    };
    s.on("readable", take).once("close", end).once("end", end);
    take();
  });
}

async function socks(port, user, pass, target, startup = false) {
  const s = net.connect(port, local);
  s.on("error", () => {});
  // A refused Windows loopback connection can take seconds during startup.
  const timer = setTimeout(() => s.destroy(), startup ? 150 : 5000);
  try {
    s.setNoDelay(true);
    s.write(Buffer.from([5, 1, 2]));
    if (!(await read(s, 2)).equals(Buffer.from([5, 2]))) throw failed();
    s.write(Buffer.concat([Buffer.from([1, user.length]), Buffer.from(user), Buffer.from([pass.length]), Buffer.from(pass)]));
    if ((await read(s, 2))[1]) throw failed();
    const host = Buffer.from(target?.host || "");
    if (host.length > 255) throw failed();
    s.write(target ? Buffer.concat([Buffer.from([5, 1, 0, 3, host.length]), host, Buffer.from([target.port >> 8, target.port & 255])])
      : Buffer.from([5, 3, 0, 1, 0, 0, 0, 0, 0, 0]));
    const header = await read(s, 4);
    if (header[0] !== 5 || header[1]) throw failed();
    const len = header[3] === 1 ? 4 : header[3] === 4 ? 16 : (await read(s, 1))[0];
    const reply = await read(s, len + 2);
    return { socket: s, port: reply.readUInt16BE(len) };
  } catch {
    s.destroy();
    throw failed();
  } finally { clearTimeout(timer); }
}

// SOCKS success alone doesn't prove the server accepts the credentials.
async function probe(dial, host, servername, signal) {
  const socket = await dial({ host, port: 443 });
  if (signal.aborted) { socket.destroy(); throw failed(); }
  const secure = tls.connect({ socket, servername, rejectUnauthorized: true });
  const cancel = () => secure.destroy(failed());
  signal.addEventListener("abort", cancel, { once: true });
  try {
    await Promise.race([once(secure, "secureConnect"), once(secure, "close").then(() => { throw failed(); })]);
  } finally {
    signal.removeEventListener("abort", cancel);
    secure.destroy();
  }
}

// Start the second path only on a slow or failed first handshake. Cancel the loser.
export async function checkTunnel(dial, outer, test = probe, delay = 1350) {
  const stop = new AbortController();
  const signal = AbortSignal.any([stop.signal, AbortSignal.timeout(process.platform === "android" ? 20500 : 9500), ...(outer ? [outer] : [])]);
  try {
    signal.throwIfAborted();
    const first = test(dial, "1.1.1.1", "one.one.one.one", signal);
    const next = Promise.race([wait(delay, false, { signal }), first.then(() => true, () => false)]).then(ready => {
      if (ready) return;
      signal.throwIfAborted();
      return test(dial, "www.gstatic.com", "www.gstatic.com", signal);
    });
    const checks = [first, next];
    // On mobile some subscription nodes time out to a particular destination.
    // Retry once on a fresh socket, without slowing down a healthy first dial.
    if (process.platform === "android") {
      checks.push(wait(5800, undefined, { signal }).then(() => test(dial, "one.one.one.one", "one.one.one.one", signal)));
    }
    await Promise.any(checks);
  } finally { stop.abort(); }
}

// Aggregate payload bytes for this engine only. No host names or direct traffic.
export function sessionMeter() {
  const active = new Map();
  let settled = 0;
  const size = s => s.bytesRead + s.bytesWritten;
  return {
    watch(s) {
      const initial = size(s);
      active.set(s, initial);
      s.once("close", () => {
        if (active.delete(s)) settled += Math.max(0, size(s) - initial);
      });
      return s;
    },
    datagram(n) { settled += n; },
    bytes() {
      let n = settled;
      for (const [s, initial] of active) n += Math.max(0, size(s) - initial);
      return n;
    },
  };
}

export async function launch(binary, row, session, signal, onExit) {
  const ip = await address(row.host);
  const init = performance.now();
  const endpoint = { hostname: row.host, at: ip, ip, port: row.port, quarantined: false };
  signal.throwIfAborted();
  await session?.addServer(endpoint);
  const port = await freePort();
  signal.throwIfAborted();
  const user = randomBytes(12).toString("hex"), pass = randomBytes(24).toString("hex");
  const runtime = typeof binary === "string" ? enginesFor(binary) : binary;
  const { path, args, config } = runtime.command(row, ip, port, user, pass);
  const child = spawn(path, args, { stdio: ["pipe", "ignore", "ignore"], windowsHide: true });
  let stopped = false, dead = false;
  const close = () => {
    if (stopped) return;
    stopped = true;
    if (!dead) child.kill();
    process.off("exit", close);
  };
  const ended = () => {
    if (dead) return;
    dead = true;
    process.off("exit", close);
    if (!stopped) onExit(server);
  };
  process.once("exit", close);
  signal.addEventListener("abort", close, { once: true });
  child.once("error", ended).once("exit", ended);
  child.stdin.on("error", close);
  child.stdin.end(config);
  const open = target => dead || stopped ? Promise.reject(failed()) : socks(port, user, pass, target);
  const dial = async target => (await open(target)).socket;
  const check = () => checkTunnel(dial, signal);
  const meter = sessionMeter();
  const personal = { supportsUDP: !["http","ssh"].includes(row.definition.protocol),
    dial: async target => meter.watch(await dial(target)), meter, check, associate: () => open(null), close, alive: () => !dead && !stopped };
  const server = { ...endpoint, personal };
  try {
    const deadline = Date.now() + 5000;
    await wait(12, undefined, { signal });
    for (;;) {
      if (dead || stopped || Date.now() > deadline) throw failed();
      try {
        const ready = await socks(port, user, pass, null, true);
        ready.socket.destroy();
        break;
      } catch { await wait(15, undefined, { signal }); }
    }
    const started = performance.now();
    await check();
    personal.handshakeMs = Math.max(1, Math.round(performance.now() - started));
    signal.throwIfAborted();
    if (dead || stopped) throw failed();
    personal.startupMs = Math.round(performance.now() - init);
    return server;
  } catch {
    close();
    throw failed();
  } finally { signal.removeEventListener("abort", close); }
}
