import assert from "node:assert/strict";
import { actionsFor, reportableAction } from "../dist/commands.js";
import { Controller } from "../dist/application/controller.js";
import { deviceStatus, sessionPhase } from "../dist/session-state.js";
import { commitSettings } from "../dist/settings-change.js";
import { DEFAULTS } from "../dist/settings.js";
import { routeVersion } from "../dist/split.js";
import { importPlan } from "../dist/share.js";

const running = { active: "cfg-test", globalOn: true };
assert.equal(sessionPhase(running), "global");
for (const condition of [{ configStopped: true }, { lost: "cut" }, { killSwitch: { blocking: true } }]) {
  const state = { ...running, ...condition };
  assert.equal(sessionPhase(state), "error");
  assert.deepEqual(deviceStatus(state), { on: false, busy: false, interrupted: true });
  assert.equal(deviceStatus({ ...state, busy: true }).busy, true);
}
assert.equal(deviceStatus({ active: "US" }).on, false);
assert.equal(deviceStatus(running).on, true);

const desktop = actionsFor("desktop"), android = actionsFor("android");
assert.equal(desktop.has("disguise"), false);
assert.equal(android.has("toggleGlobal"), false);
const local = new Set(["disguise", "update", "restartToUpdate", "installUpdateFile", "showUpdateFile", "relaunch", "autostart"]);
for (const actions of [desktop, android]) {
  for (const op of ["state", "config", "connect", "importSettings"]) assert(actions.has(op));
  for (const op of ["constructor", "shutdown", "useConfigs", "emit"]) assert(!actions.has(op));
  for (const op of actions) if (!local.has(op)) assert.equal(typeof Controller.prototype[op], "function", op);
}
assert(!reportableAction("config", ["add", "sensitive"]));
assert(!reportableAction("connect", ["cfg-test"]));
assert(reportableAction("connect", ["DE"]));

const split = { default: "direct", rules: [] };
const { what, ...patch } = importPlan(DEFAULTS, { split, relay: { deploymentId: "test", authKey: "key" } });
assert(what.length > 1);
let current = DEFAULTS;
const seen = [];
const publish = settings => { current = settings; seen.push("publish"); };
const network = {
  splitChanged() { assert.equal(current.split.default, "direct"); seen.push("split"); },
  blockerChanged() { seen.push("shield"); },
};
const before = routeVersion();
assert.deepEqual(commitSettings(current, patch, publish, network, () => { throw Error("full"); }), { ok: false, message: "full" });
assert.equal(current, DEFAULTS);
assert.deepEqual(seen, []);
assert.equal(routeVersion(), before);
assert(commitSettings(current, patch, publish, network, saved => {
  assert.equal(saved.split.default, "direct");
  assert.equal(saved.relay.deploymentId, "test");
  seen.push("save");
}).ok);
assert.deepEqual(seen, ["save", "publish", "split"]);
assert.equal(routeVersion(), before + 1);
commitSettings(current, { blocker: { lists: [] } }, publish, network, () => {});
assert.equal(routeVersion(), before + 2);
assert.equal(seen.at(-1), "shield");
commitSettings(current, { lang: "fa" }, publish, network, () => {});
assert.equal(routeVersion(), before + 2);
console.log("ok - shared commands, connection health, transactional imports and live routing");
