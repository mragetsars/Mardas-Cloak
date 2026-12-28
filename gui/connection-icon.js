import { sessionPhase } from "./dist/session-state.js";

export { dotColors } from "./dot-colors.js";

export function connectionIcon(s) {
  const phase = sessionPhase(s);
  if (phase === "global") return s.relayOn ? "relayGlobal" : "global";
  if (phase === "proxy") return s.relayOn ? "relay" : "on";
  return phase;
}
