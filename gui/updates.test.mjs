import assert from "node:assert/strict";
import { setTimeout as wait } from "node:timers/promises";
import { dashboardClock, logStream } from "./updates.js";

const scheduled = new Map();
let ticks = 0;
const clock = dashboardClock(() => ticks++, (fn, delay) => {
  const id = Symbol();
  scheduled.set(id, { fn, delay });
  return id;
}, (id) => scheduled.delete(id));
clock(false, true);
assert.equal(scheduled.size, 0);
clock(true, false);
assert.equal([...scheduled.values()][0].delay, 30_000);
clock(true, true);
const [id, job] = [...scheduled][0];
assert.equal(job.delay, 2000);
scheduled.delete(id);
job.fn();
clock(true, true);
assert.equal(ticks, 1);
assert.equal(scheduled.size, 1);
clock(false);
assert.equal(scheduled.size, 0);

const batches = [];
const stream = logStream((lines) => batches.push(lines));
stream.add("closed");
stream.listen(true);
stream.add("before hiding");
stream.listen(false);
stream.listen(true);
for (let i = 0; i < 1100; i++) stream.add(i);
await wait(200);
assert.deepEqual(batches, [Array.from({ length: 1000 }, (_, i) => i + 100)]);
stream.listen(false);
console.log("ok - dashboard timers pause while hidden and live logs are bounded and opt-in");
