import { BaseWindow, BrowserWindow, nativeTheme, screen } from "electron";
import { captionHeight, windowChrome } from "./chrome.js";

export function createPanel(options, webPreferences, file, hidden) {
  // A BrowserWindow owns both draggable regions and the window-controls overlay.
  // When the dashboard is released Windows still needs a native event target for
  // query-session-end so the controller can restore DNS before shutdown.
  const detachable = process.platform === "win32";
  const chrome = () => windowChrome(process.platform, nativeTheme.shouldUseDarkColors);
  const bindings = [];
  let win, contents = null, release = null, maximized = false;
  let ready = false;
  const queued = [];
  const bind = (fn) => {
    bindings.push(fn);
    fn(win);
  };
  const replace = (next) => {
    const old = win;
    win = next;
    for (const fn of bindings) fn(win);
    old?.destroy();
  };
  const drop = () => {
    const bounds = win.getNormalBounds();
    maximized = win.isMaximized();
    const standby = new BaseWindow({ ...options, ...bounds, show: false });
    contents = null;
    ready = false;
    queued.length = 0;
    replace(standby);
  };
  const mount = () => {
    clearTimeout(release);
    if (contents && !contents.isDestroyed()) return;
    const bounds = win?.getBounds();
    // A monitor can be unplugged while the dashboard is asleep.
    if (bounds && !screen.getAllDisplays().some(({ workArea: a }) =>
      bounds.x + bounds.width > a.x + 64 && bounds.x < a.x + a.width - 64 &&
      bounds.y >= a.y && bounds.y < a.y + a.height - captionHeight(process.platform))) {
      delete bounds.x;
      delete bounds.y;
    }
    const next = new BrowserWindow({ ...options, ...bounds, ...chrome(), webPreferences });
    const themeChanged = () => {
      const { backgroundColor, titleBarOverlay } = chrome();
      next.setBackgroundColor(backgroundColor);
      if (titleBarOverlay) next.setTitleBarOverlay(titleBarOverlay);
    };
    nativeTheme.on("updated", themeChanged);
    next.once("closed", () => nativeTheme.off("updated", themeChanged));
    const wc = (contents = next.webContents);
    replace(next);
    if (maximized) win.maximize();
    wc.setWindowOpenHandler(() => ({ action: "deny" }));
    wc.on("will-navigate", (event, url) => url !== wc.getURL() && event.preventDefault());
    wc.on("did-start-navigation", (details) => { if (details.isMainFrame) ready = false; });
    wc.setWebRTCIPHandlingPolicy("disable_non_proxied_udp");
    void wc.loadFile(file).catch((error) => {
      if (!wc.isDestroyed() && error.code !== "ERR_ABORTED") console.error("Loading Foxhole", error);
    });
  };
  // The tray can ask for a dialog before the page has received its initial state.
  const run = (script) => {
    if (!ready) queued.push(script);
    else void contents?.executeJavaScript(script).catch(() => {});
  };
  const loaded = () => {
    ready = true;
    for (const script of queued.splice(0)) run(script);
  };
  const rest = () => {
    const wc = contents;
    if (!wc || wc.isDestroyed()) return;
    void wc.executeJavaScript('document.dispatchEvent(new Event("foxhole-closed"))').catch(() => {});
    if (!detachable || win.getChildWindows().length > 0) return;
    clearTimeout(release);
    release = setTimeout(async () => {
      // Preserve unsaved forms, sign-in, setup and open sheets. Minimize always
      // preserves the current view. Only the dashboard may be recreated.
      if (wc !== contents || wc.isDestroyed() || win.isVisible() || !ready) return;
      const idle = await wc.executeJavaScript('!document.querySelector(".sheet.on, .modal.on, .overlay.on, .locations.on") && !document.getElementById("search").value').catch(() => false);
      if (idle && wc === contents && !win.isDestroyed() && !win.isVisible()) drop();
    }, 15_000);
  };
  if (hidden && detachable) replace(new BaseWindow(options));
  else {
    mount();
    if (!hidden) win.once("ready-to-show", () => win.show());
  }
  const on = (event, callback) => bind((window) => window.on(event, callback));
  return { bind, on, mount, rest, run, loaded, get contents() { return contents; } };
}
