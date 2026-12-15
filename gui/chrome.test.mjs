// npm run test:window, or xvfb-run -a npm run test:window on headless Linux.
// Exercise the real Electron window with the website fixture. No VPN controller,
// user profile, Mozilla sign-in, tray icon, system configuration or external I/O.
import { app, ipcMain, nativeTheme, session } from "electron";
import assert from "node:assert/strict";
import { readFileSync, mkdtempSync, rmSync } from "node:fs";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { setTimeout as wait } from "node:timers/promises";
import { createPanel } from "./panel.js";
import { windowChrome } from "./chrome.js";

const dir = import.meta.dirname;
const temp = mkdtempSync(join(tmpdir(), "foxhole-ui-"));
app.setPath("userData", temp);
app.on("quit", () => {
  // On Windows the network service may still have the cache open at quit.
  try { rmSync(temp, { recursive: true, force: true }); } catch (e) { console.warn(e.code, temp); }
});
const fail = (err) => { console.error(err); app.exit(1); };
setTimeout(() => fail(new Error("Window did not finish loading")), 45000).unref();

app.whenReady().then(async () => {
  for (const dark of [true, false]) {
    const mac = windowChrome("darwin", dark);
    assert.equal(mac.titleBarStyle, "hiddenInset");
    assert.equal(mac.titleBarOverlay, undefined);
    for (const os of ["win32", "linux"]) {
      const cfg = windowChrome(os, dark);
      assert.equal(cfg.frame, undefined);
      assert.equal(cfg.titleBarOverlay.color, cfg.backgroundColor);
      assert.notEqual(cfg.titleBarOverlay.symbolColor, cfg.backgroundColor);
    }
  }
  session.defaultSession.webRequest.onBeforeRequest({ urls: ["http://*/*", "https://*/*"] }, (_, cb) => cb({ cancel: true }));
  const demo = readFileSync(join(dir, "../docs/app/site-core.js"), "utf8");
  const state = JSON.parse(demo.match(/const STATES = (.*);/)[1]).global;
  state.settings.lang = "fa";
  ipcMain.handle("act", (_, name) => name === "state" ? state : null);
  const win32 = process.platform === "win32";
  let win, loaded = false;
  const panel = createPanel({ width: 1120, height: 740, show: false, autoHideMenuBar: true },
    { preload: join(dir, "preload.cjs"), sandbox: true, contextIsolation: true, nodeIntegration: false },
    join(dir, "renderer/index.html"), true);
  panel.bind((w) => { win = w; });
  ipcMain.on("dashboard-ready", () => { panel.loaded(); loaded = true; });
  if (win32) assert.equal(panel.contents, null);
  panel.mount();
  while (!loaded) await wait(50);
  const read = (js) => panel.contents.executeJavaScript(js);
  await read("document.fonts.ready.then(() => true)");
  for (const mode of ["dark", "light"]) {
    nativeTheme.themeSource = mode;
    await wait(300);
    assert.equal(await read("getComputedStyle(document.documentElement).colorScheme"), mode);
    // All segmented controls share the same readable surface, including Persian at index 1.
    const brand = await read(`(() => {
      const language = document.getElementById("lang");
      const thumb = getComputedStyle(language.querySelector(".thumb"));
      const selected = language.querySelectorAll("button")[Number(language.dataset.v)];
      // A hidden window can suspend the CSS color transition between themes.
      for (const effect of selected.getAnimations()) if (effect.transitionProperty === "color") effect.finish();
      const active = getComputedStyle(selected);
      const mark = document.querySelector("#fox path");
      return [mark.getAttribute("fill-rule"), mark.getAttribute("fill"), thumb.backgroundImage,
        thumb.backgroundColor, active.color, !!document.querySelector('.network-art use[href="#fox"]')];
    })()`);
    assert.deepEqual(brand, ["evenodd", "#ff7139", "none",
      mode === "dark" ? "rgb(42, 28, 69)" : "rgb(239, 231, 255)",
      mode === "dark" ? "rgb(223, 204, 255)" : "rgb(72, 40, 136)", true]);
    for (const width of [330, 760, 761, 1120]) {
      win.setContentSize(width, 640);
      // A Wayland compositor owns the actual bounds, including on hidden windows.
      for (let i = 0; i < 10 && await read("innerWidth") !== width; i++) await wait(150);
      await wait(150);
      const result = await read(`(() => {
        const bar = document.querySelector(".titlebar");
        const area = navigator.windowControlsOverlay?.getTitlebarAreaRect();
        const over = [...bar.querySelectorAll("button")].some(button => {
          const b = button.getBoundingClientRect();
          return area && b.width && b.top < area.height && (b.left < area.left || b.right > area.right);
        });
        return { over, width: innerWidth, excess: bar.scrollWidth - bar.clientWidth,
          drag: getComputedStyle(bar).webkitAppRegion, button: getComputedStyle(document.getElementById("account")).webkitAppRegion };
      })()`);
      assert.ok(!result.over && !result.excess, JSON.stringify(result));
      assert.equal(result.drag, "drag");
      assert.equal(result.button, "no-drag");
      console.log(mode, result.width, "OK");
    }
  }
  if (win32) {
    panel.rest();
    await wait(16500);
    assert.equal(panel.contents, null);
    console.log("Released dashboard");
    loaded = false;
    panel.mount();
  }
  panel.run('document.getElementById("open-settings").click()');
  while (!loaded) await wait(50);
  await wait(350);
  assert.ok(await read('document.querySelector("#sheet-settings.on")?.getBoundingClientRect().top >= 56'));
  console.log("Settings opened and native caption area clear");
  app.exit(0);
}).catch(fail);
