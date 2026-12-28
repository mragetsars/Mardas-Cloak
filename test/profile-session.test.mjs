import assert from "node:assert/strict";
import { Connection } from "../dist/connection.js";
import { ProfileSession } from "../dist/profile-session.js";
import { subscribe } from "../dist/subscriptions.js";
import { currentSplit, useSplit } from "../dist/split.js";

const conn = new Connection({});
const closed = [], logs = [], failures = [];
const meter = { attach(row) { logs.push(row); }, detach() { logs.push("detach"); } };
const launcher = async (name, _, signal, onExit) => {
  let alive = true;
  const server = {
    hostname: name,
    personal: {
      alive: () => alive,
      close() { alive = false; closed.push(name); },
    },
    exit() { alive = false; onExit(server); },
  };
  return server;
};
const session = new ProfileSession(conn, meter, launcher, () => failures.push(conn.server.hostname));
const connect = (name, prepare = async () => {}, stop = new AbortController()) => session.activate(name, null, stop.signal, prepare);
const first = await connect("first");
await assert.rejects(connect("bad", async () => { throw Error("port"); }), /port/);
assert.equal(conn.server, first);
assert(!session.releaseReplaced());
const stop = new AbortController();
await assert.rejects(connect("cancel", async () => stop.abort(), stop), { name: "AbortError" });
assert.equal(conn.server, first);
const second = await connect("second");
first.exit();
assert(!session.stopped);
assert.deepEqual(failures, []);
second.exit();
assert(session.stopped);
assert.deepEqual(failures, ["second"]);
session.stop();
session.stop();
assert.equal(conn.server, null);
assert.deepEqual(closed, ["bad", "cancel", "first", "second"]);
assert.deepEqual(logs, ["first", "second", "detach"]);
await assert.rejects(connect("late", async () => session.stop()), /no longer available/);
assert.equal(closed.at(-1), "late");
assert.equal(conn.server, null);
await connect("leaving");
await conn.selectRelay({ deploymentId: "fixture", authKey: "fixture" });
const other = conn.server;
assert(session.releaseReplaced());
assert.equal(conn.server, other);
assert.equal(closed.at(-1), "leaving");

const events = new Set();
const listener = () => {};
const remove = subscribe(events, listener), another = subscribe(events, listener);
remove();
remove();
assert.equal(events.size, 1);
another();
assert.equal(events.size, 0);
const old = useSplit(() => ({ default: "vpn", rules: [] }));
const current = useSplit(() => ({ default: "direct", rules: [] }));
old();
assert.equal(currentSplit().default, "direct");
current();
assert.equal(currentSplit().default, "vpn");
console.log("ok - rollback, cancellation, stale engine exits, switching providers and listener ownership");
