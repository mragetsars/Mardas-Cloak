// One clock for the visible dashboard. Counters only advance while connected.
// The controller independently signals connection changes, prompts and errors.
export function dashboardClock(tick, schedule = setTimeout, cancel = clearTimeout) {
  let timer = null, period = 0;
  function again() {
    timer = null;
    if (!period) return;
    tick();
    if (timer === null && period) timer = schedule(again, period);
  }
  return (visible, active) => {
    const next = !visible ? 0 : active ? 2000 : 30_000;
    if (period === next) return;
    if (timer !== null) cancel(timer);
    period = next;
    timer = period ? schedule(again, period) : null;
  };
}

// The controller already has the last 1000 lines. Stream deltas only while
// Logs is open. Cancel the outstanding batch when reopening with a new snapshot.
export function logStream(send) {
  let listening = false, lines = [], timer = null;
  return {
    listen(on) {
      listening = on;
      clearTimeout(timer);
      timer = null;
      lines = [];
    },
    add(line) {
      if (!listening) return;
      if (lines.length === 1000) lines.shift();
      lines.push(line);
      timer ??= setTimeout(() => {
        timer = null;
        send(lines);
        lines = [];
      }, 150);
    },
  };
}
