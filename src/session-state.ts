/** The tunnel can remain installed while the transport is unavailable. */
export interface SessionSnapshot {
  active?: string | null;
  globalOn?: boolean;
  wantGlobal?: boolean;
  busy?: boolean;
  restoring?: boolean;
  connecting?: string | null;
  offline?: object | null;
  configStopped?: boolean;
  lost?: string | boolean | null;
  killSwitch?: { blocking?: boolean } | null;
}

export function sessionPhase(s: SessionSnapshot) {
  if (s.restoring || s.busy || s.connecting) return "busy";
  if (s.configStopped || s.lost || s.killSwitch?.blocking) return "error";
  if (s.offline) return "busy";
  if (s.globalOn) return "global";
  if (s.active) return s.wantGlobal ? "busy" : "proxy";
  return "off";
}

/** Android only offers whole-device sessions. An interrupted session can still be disconnected. */
export function deviceStatus(s: SessionSnapshot) {
  const phase = sessionPhase(s);
  return {
    on: phase === "global" && !!s.active,
    busy: phase === "busy",
    interrupted: phase === "error" && !!s.active,
  };
}
