import { type Settings, saveSettings } from "./settings.js";
import { routesChanged } from "./split.js";
import { refreshBlocker } from "./blocker.js";

interface PolicyObserver {
  splitChanged(): void;
  blockerChanged?(): void;
}

type Commit = { ok: true; settings: Settings } | { ok: false; message: string };

/**
 * Commit the entire patch once. Live policy readers must see the new snapshot
 * before a platform rebuilds its routes. A rejected write publishes nothing.
 */
export function commitSettings(
  current: Settings,
  patch: Partial<Settings>,
  publish: (settings: Settings) => void,
  network: PolicyObserver | null,
  persist = saveSettings,
): Commit {
  const settings = { ...current, ...patch };
  try {
    persist(settings);
  } catch (error) {
    return { ok: false, message: error instanceof Error ? error.message : String(error) };
  }
  publish(settings);
  if ("split" in patch || "blocker" in patch) routesChanged();
  if ("split" in patch) network?.splitChanged();
  if ("blocker" in patch) {
    network?.blockerChanged?.();
    void refreshBlocker();
  }
  return { ok: true, settings };
}
