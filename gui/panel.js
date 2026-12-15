// Keep the native Windows event target for query-session-end (DNS cleanup) even
// while no renderer exists. Other platforms retain their native BrowserWindow.
import { BaseWindow, BrowserWindow, WebContentsView } from "electron";

export function createPanel(options, webPreferences, file, hidden) {
  const detachable = process.platform === "win32";
  const win = detachable ? new BaseWindow(options)
    : new BrowserWindow({ ...options, paintWhenInitiallyHidden: !hidden, webPreferences });
  let view = null, contents = null, release = null;
  let ready = false;
  const queued = [];
  const fit = () => {
    if (!view || win.isDestroyed()) return;
    const [width, height] = win.getContentSize();
    view.setBounds({ x: 0, y: 0, width, height });
  };
  const drop = () => {
    clearTimeout(release);
    if (view && !win.isDestroyed()) win.contentView.removeChildView(view);
    const wc = contents;
    contents = view = null;
    ready = false;
    queued.length = 0;
    if (detachable && wc && !wc.isDestroyed()) wc.close();
  };
  const mount = () => {
    clearTimeout(release);
    if (contents && !contents.isDestroyed()) return;
    if (detachable) {
      view = new WebContentsView({ webPreferences });
      view.setBackgroundColor(options.backgroundColor);
      win.contentView.addChildView(view);
      fit();
    }
    const wc = (contents = (view ?? win).webContents);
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
    if (!detachable) return;
    clearTimeout(release);
    release = setTimeout(async () => {
      // Preserve unsaved forms, sign-in, setup and open sheets. Minimize always
      // preserves the current view. Only the dashboard may be recreated.
      if (wc !== contents || wc.isDestroyed() || win.isVisible() || !ready) return;
      const idle = await wc.executeJavaScript('!document.querySelector(".sheet.on, .modal.on, .overlay.on, .locations.on") && !document.getElementById("search").value').catch(() => false);
      if (idle && wc === contents && !win.isDestroyed() && !win.isVisible()) drop();
    }, 15_000);
  };
  win.on("closed", drop);
  if (detachable) {
    win.on("resize", fit);
    win.on("focus", () => contents?.focus());
  }
  if (!hidden) {
    mount();
    if (detachable) contents.once("did-finish-load", () => win.show());
    else win.once("ready-to-show", () => win.show());
  } else if (!detachable) mount();
  return { win, mount, rest, run, loaded, get contents() { return contents; } };
}
