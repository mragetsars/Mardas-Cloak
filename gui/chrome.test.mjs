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
import { captionHeight, windowChrome } from "./chrome.js";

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
    assert.equal(mac.trafficLightPosition.y + 7, captionHeight("darwin") / 2);
    assert.equal(captionHeight("win32"), 32);
    for (const os of ["win32", "linux"]) {
      const cfg = windowChrome(os, dark);
      assert.equal(cfg.frame, undefined);
      assert.equal(cfg.titleBarOverlay.height, captionHeight(os));
      assert.equal(cfg.titleBarOverlay.color, cfg.backgroundColor);
      assert.notEqual(cfg.titleBarOverlay.symbolColor, cfg.backgroundColor);
    }
  }
  session.defaultSession.webRequest.onBeforeRequest({ urls: ["http://*/*", "https://*/*"] }, (_, cb) => cb({ cancel: true }));
  const demo = readFileSync(join(dir, "../docs/app/site-core.js"), "utf8");
  const states = JSON.parse(demo.match(/const STATES = (.*);/)[1]);
  const state = states.global;
  state.settings.lang = "fa";
  const actions = [];
  ipcMain.handle("act", (_, name) => {
    actions.push(name);
    if (name === "state") return state;
    if (name === "appIcons") return {
      iconFixture: "data:image/svg+xml;base64," + Buffer.from('<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32"><rect width="32" height="32" fill="#58aaff"/></svg>').toString("base64"),
    };
    return null;
  });
  const win32 = process.platform === "win32";
  const wayland = app.commandLine.getSwitchValue("ozone-platform") === "wayland";
  let win, loaded = false;
  const panel = createPanel({ width: 1120, height: 740, show: false, autoHideMenuBar: true },
    // Keep this hidden test window painting while it crosses the mobile breakpoint.
    { preload: join(dir, "preload.cjs"), sandbox: true, contextIsolation: true, nodeIntegration: false, backgroundThrottling: false },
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
      const mark = document.querySelector("#cloak path");
      return [mark.closest("symbol").getAttribute("viewBox"), mark.getAttribute("fill"), thumb.backgroundImage,
        thumb.backgroundColor, active.color, !!document.querySelector('.connection > .connection-fox[aria-hidden="true"]')];
    })()`);
    assert.deepEqual(brand, ["0 0 1024 1024", "#742bf4", "none",
      mode === "dark" ? "rgb(0, 0, 0)" : "rgb(255, 255, 255)",
      mode === "dark" ? "rgb(237, 237, 237)" : "rgb(23, 23, 23)", true]);
    // A working proxy or a system tunnel wakes the fox. Busy, blocked and lost
    // sessions stay asleep even if the last upstream is still selected.
    for (const [name, sample, connected] of [
      ["off", states.off, false], ["connecting", states.connecting, false],
      ["proxy", states.proxy, true], ["disconnecting", states.disconnecting, false],
      ["lost", { ...state, lost: "offline" }, false],
      ["blocked", { ...states.proxy, killSwitch: { ...state.killSwitch, blocking: true } }, false],
      ["global", state, true],
    ]) {
      panel.contents.send("state", { ...sample, settings: { ...sample.settings, lang: "fa" } });
      const face = await read(`(() => {
        const svg = document.querySelector(".connection-fox");
        const visible = (cls) => getComputedStyle(svg.querySelector(cls)).display !== "none";
        const fills = [...svg.querySelectorAll("path")].map(p => getComputedStyle(p).fill);
        const gray = fills.every(c => c === "none" || new Set(c.match(/[0-9]+/g)).size === 1);
        return [visible(".fox-asleep"), visible(".fox-awake"), gray, fills[0], svg.getAnimations({ subtree: true }).length];
      })()`);
      const fur = mode === "dark" ? "rgb(153, 153, 153)" : "rgb(133, 133, 133)";
      assert.equal(await read('getComputedStyle(document.querySelector(".fox-head")).transform'), "none");
    assert.deepEqual(face, [!connected, connected, !connected, connected ? "rgb(255, 113, 57)" : fur, 0], mode + " " + name);
    }
    // Auto selection and its live endpoint are different concepts.
    assert.deepEqual(await read(`(() => {
      const current = document.querySelectorAll('#list [aria-current="true"]');
      const live = document.querySelectorAll("#list .row.active");
      const key = document.querySelector(".locations kbd").getBoundingClientRect();
      const magnifier = document.querySelector(".locations .search .i").getBoundingClientRect();
      const sort = document.querySelector('#loc-sort [aria-checked="true"]');
      return [current.length, current[0]?.dataset.code, live.length, live[0]?.dataset.code,
        key.right < magnifier.left, getComputedStyle(sort, "::after").height];
    })()`), [1, state.selected, 1, state.active, true, "2px"]);
    // With real account metadata the old layout cropped the flag, displaced
    // Refresh and wrapped the Wi-Fi link between the two addresses.
    const real = structuredClone(state);
    real.usage = { ...real.usage, unlimited: true };
    real.net = "Wi-Fi · name hidden";
    real.lanIp = "192.168.241.245";
    real.ip = "203.0.113.123";
    real.badges = { killswitch: "new", shield: "new", split: "updated" };
    real.countries.find((c) => c.code === "GB").locked = true;
    real.message = { id: 401, tone: "info", text: "disconnected", statusOnly: true };
    panel.contents.send("state", real);
    await wait(100);
    assert.ok(await read(`(() => {
      const dial = document.querySelector(".data-dial");
      const icon = dial.querySelector(".unlimited use").getBoundingClientRect();
      const chip = dial.parentElement.getBoundingClientRect();
      return !dial.querySelector(".gauge").getClientRects().length && icon.width >= 16 &&
        Math.abs(icon.top + icon.bottom - chip.top - chip.bottom) < 1;
    })()`), "Unlimited uses a centered standalone vector");
    assert.deepEqual(await read(`(async () => {
      const row = document.querySelector('#list [data-code="GB"]');
      const flag = row.querySelector(".flag img");
      await flag.decode();
      const bounds = (s) => document.querySelector(s).getBoundingClientRect();
      const btn = bounds("#loc-check"), icon = bounds("#loc-check .i");
      const centered = Math.abs(btn.left + btn.right - icon.left - icon.right) < 1 &&
        Math.abs(btn.top + btn.bottom - icon.top - icon.bottom) < 1;
      const title = bounds("#c-net .k"), proxy = bounds("#c-proxy .k");
      return [flag.naturalWidth * 3 === flag.naturalHeight * 4, getComputedStyle(flag).objectFit,
        row.querySelectorAll(".tier").length, centered, !!document.querySelector("#toast.on"),
        Math.abs(title.top - proxy.top) < 1, document.querySelectorAll("#c-net .s bdi").length];
    })()`), [true, "contain", 0, true, false, true, 2]);
    for (const [id, text, act] of [[402, "Saved", null], [403, "Location unavailable", { kind: "connect", code: "DE" }]]) {
      panel.contents.send("state", { ...real, message: { id, tone: act ? "warn" : "ok", text, act } });
      await wait(80);
      assert.deepEqual(await read(`(() => {
        const bounds = (s) => document.querySelector(s).getBoundingClientRect();
        const note = bounds("#toast.on"), icon = bounds("#toast > .i"), msg = bounds("#toast-text");
        const close = document.getElementById("toast-close");
        const fits = note.top >= bounds(".mode-row").bottom && note.bottom <= bounds(".connection-fox").top &&
          note.left >= bounds(".hero").left && note.right <= bounds(".hero").right;
        const aligned = Math.abs(icon.top + icon.bottom - msg.top - msg.bottom) < 2;
        const action = !document.getElementById("toast-acts").hidden;
        close.click();
        return [fits, aligned, !document.querySelector("#toast.on"), action];
      })()`), [true, true, true, !!act]);
    }
    panel.contents.send("state", state);
    await wait(80);
    console.log(mode, "fox states, sort, flags, refresh, toast and RTL search OK");
    const widths = wayland ? [await read("innerWidth")] : [330, 760, 761, 1120];
    for (const width of widths) {
      // A hidden Wayland window can miss compositor resize acknowledgements.
      if (!wayland) win.setContentSize(width, 640);
      for (let i = 0; i < 20 && await read("innerWidth") !== width; i++) await wait(150);
      await wait(150);
      const result = await read(`(() => {
        const bar = document.querySelector(".titlebar");
        const area = navigator.windowControlsOverlay?.getTitlebarAreaRect();
        const over = [...bar.querySelectorAll("button")].some(button => {
          const b = button.getBoundingClientRect();
          return area && b.width && b.top < area.height && (b.left < area.left || b.right > area.right);
        });
        const hero = document.querySelector(".hero");
        const mode = document.querySelector("#mode").getBoundingClientRect();
        const face = document.querySelector(".connection-fox").getBoundingClientRect();
        const orb = document.querySelector("#orb").getBoundingClientRect();
        const info = document.querySelector(".inspector").getBoundingClientRect();
        const ordered = mode.bottom <= face.top && face.bottom <= orb.top && orb.bottom <= info.top;
        const box = bar.getBoundingClientRect();
        const border = parseFloat(getComputedStyle(bar).borderBottomWidth);
        const native = area?.height ?? 0;
        // innerWidth is rounded to a whole DIP. Compare layout rectangles
        // directly, and check where the snapped device-pixel border starts.
        const stage = document.querySelector(".stage").getBoundingClientRect();
        const aligned = box.left === stage.left && box.right === stage.right && box.bottom === stage.top;
        return { aligned, height: box.height, native, border, ordered, overflow: hero.scrollWidth - hero.clientWidth, over, width: innerWidth, excess: bar.scrollWidth - bar.clientWidth,
          drag: getComputedStyle(bar).webkitAppRegion, button: getComputedStyle(document.getElementById("account")).webkitAppRegion };
      })()`);
      if (app.commandLine.getSwitchValue("ozone-platform") === "x11") assert.equal(result.width, width, "test the requested X11 width");
      assert.ok(result.ordered && !result.overflow && !result.over && !result.excess, JSON.stringify(result));
      const expected = Math.max(captionHeight(process.platform), result.native);
      assert.ok(result.aligned && result.border > 0 && result.height === expected + 1 &&
        result.height - result.border >= expected, JSON.stringify(result));
      assert.equal(result.drag, "drag");
      assert.equal(result.button, "no-drag");
      console.log(mode, result.width, "caption", result.height, "native", result.native, "OK");
    }
  }
  // State changes in place, without a network or an actual VPN connection.
  await read(`(() => {
    const row = document.querySelector('#list [data-code="NL"]');
    row.focus();
    window.testRow = row;
    window.testFlag = document.querySelector('#list [data-code="US"] .flag');
  })()`);
  const updated = structuredClone(state);
  updated.countries.find((c) => c.code === "NL").here = { s: "ok", ms: 313 };
  updated.busy = true;
  updated.connecting = "NL";
  panel.contents.send("state", updated);
  await wait(100);
  assert.deepEqual(await read(`(() => {
    const row = document.querySelector('#list [data-code="NL"]');
    const mode = document.querySelector('#mode [aria-pressed="false"]');
    mode.click();
    row.click();
    document.getElementById("ks").click();
    return [document.activeElement === row, testRow === row, row.textContent.includes("313"),
      testFlag === document.querySelector('#list [data-code="US"] .flag'),
      mode.getAttribute("aria-disabled"), document.getElementById("orb").getAttribute("aria-disabled")];
  })()`), [true, true, true, true, "true", "false"]);
  panel.contents.send("state", state);
  await wait(100);
  assert.ok(!actions.some((name) => ["connect", "toggleGlobal", "setKillSwitch"].includes(name)));
  assert.deepEqual(await read(`(() => {
    const search = document.getElementById("search");
    search.focus();
    search.value = "NL";
    search.dispatchEvent(new Event("input"));
    search.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true }));
    const first = document.activeElement.dataset.code;
    document.getElementById("clear-search").click();
    const group = document.getElementById("loc-sort");
    return [first, document.activeElement === search, search.value,
      [...group.querySelectorAll("button")].filter((b) => b.tabIndex === 0).length];
  })()`), ["NL", true, "", 1]);
  const sortLayout = await read(`(() => {
    const group = document.getElementById("loc-sort");
    const direction = group.style.direction;
    const width = group.style.width;
    try {
      return ["ltr", "rtl"].flatMap(dir => [274, 392, 480].map(px => {
        group.style.direction = dir;
        group.style.width = px + "px";
        const box = group.getBoundingClientRect();
        const tabs = [...group.querySelectorAll("button")].map(b => b.getBoundingClientRect());
        const centers = tabs.map(r => (r.left + r.right) / 2);
        const middle = Math.abs(centers[1] - (box.left + box.right) / 2);
        const balance = Math.abs(centers[0] + centers[2] - 2 * centers[1]);
        const indicator = getComputedStyle(group.querySelector('[aria-checked="true"]'), "::after");
        return middle < 1 && balance < 1 && (dir === "ltr" ? centers[0] < centers[1] : centers[0] > centers[1])
          && Math.abs(centers[0] - centers[1]) >= 56 && Math.abs(centers[0] - centers[1]) <= 116
          && parseFloat(indicator.width) < tabs[0].width;
      }));
    } finally {
      group.style.direction = direction;
      group.style.width = width;
    }
  })()`);
  assert.deepEqual(sortLayout, Array(6).fill(true), "sort tabs form a compact, centered grid in both directions");
  console.log("Live list, keyboard search and busy controls OK");
  if (win32) {
    panel.rest();
    await wait(16500);
    assert.equal(panel.contents, null);
    console.log("Released dashboard");
    loaded = false;
    panel.mount();
  }
  panel.run('document.getElementById("open-settings").focus(); document.getElementById("open-settings").click()');
  while (!loaded) await wait(50);
  await wait(350);
  assert.ok(await read('document.querySelector("#sheet-settings.on")?.getBoundingClientRect().top === document.querySelector(".titlebar").getBoundingClientRect().bottom'));
  assert.ok(await read(`(() => {
    const sheet = document.getElementById("sheet-settings");
    // A hidden BrowserWindow can pause the slide-in on its first frame.
    for (const effect of sheet.getAnimations()) effect.finish();
    const box = sheet.getBoundingClientRect();
    const scroll = sheet.querySelector(".scroll");
    const locations = document.getElementById("sheet-locations");
    const rail = locations.getBoundingClientRect();
    return box.left === rail.left && box.right === rail.right && box.bottom === rail.bottom &&
      getComputedStyle(locations).visibility === "hidden" && sheet.getAttribute("aria-modal") === "false" &&
      document.getElementById("open-settings").ariaExpanded === "true" && !document.querySelector("#scrim.on") &&
      scroll.scrollWidth <= scroll.clientWidth && getComputedStyle(scroll).overflowY === "auto";
  })()`), "settings fits the frame with an independent scroll area");
  const focused = () => read('document.activeElement.id || document.activeElement.closest(".sheet, .modal")?.id');
  const key = (key, shiftKey = false) => read(`document.activeElement.dispatchEvent(new KeyboardEvent("keydown",
    { key: ${JSON.stringify(key)}, shiftKey: ${shiftKey}, bubbles: true, cancelable: true }))`);
  assert.equal(await focused(), "sheet-settings");
  await read('document.getElementById("logout-modal").classList.add("on")');
  assert.equal(await focused(), "logout-cancel");
  await key("Tab", true);
  assert.equal(await focused(), "logout-ok");
  await key("Tab");
  assert.equal(await focused(), "logout-cancel");
  await key("/");
  assert.equal(await focused(), "logout-cancel");
  await key("Escape");
  assert.equal(await focused(), "sheet-settings");
  await key("Escape");
  assert.equal(await focused(), "open-settings");
  assert.ok(await read('document.getElementById("open-settings").ariaExpanded === "false" && !document.body.hasAttribute("data-docked")'));
  console.log("Caption clear, edge panel, nested modal focus and Escape OK");
  await read(`(() => {
    const click = id => document.getElementById(id).click();
    click("open-settings");
    click("account");
  })()`);
  assert.equal(await focused(), "account-heading");
  assert.deepEqual(await read(`["account", "open-settings"].map(id => document.getElementById(id).ariaExpanded)`), ["true", "false"]);
  await read('document.getElementById("account").click()');
  assert.equal(await focused(), "account");
  await read('document.getElementById("open-logs").click()');
  assert.equal(await read('document.getElementById("sheet-logs").ariaModal'), "false");
  assert.equal(await read('document.getElementById("open-logs").ariaExpanded'), "true");
  await read('document.getElementById("open-logs").click()');
  assert.equal(await read('document.getElementById("open-logs").ariaExpanded'), "false");
  // The actual browser hit test catches an inert title bar and a scrim placed over it.
  if (!wayland) win.setContentSize(540, 640);
  for (let i = 0; !wayland && i < 20 && await read("innerWidth") > 550; i++) await wait(150);
  for (const id of ["open-logs", "account", "open-settings", "data-chip"]) {
    assert.ok(await read(`(async () => {
      const button = document.getElementById(${JSON.stringify(id)});
      button.click();
      await Promise.resolve();
      const { x, y, width, height } = button.getBoundingClientRect();
      const hit = document.elementFromPoint(x + width / 2, y + height / 2)?.closest("button");
      if (hit === button) hit.click();
      return hit === button && button.ariaExpanded === "false" && !document.querySelector(".sheet.on");
    })()`), id + " stays clickable while its sheet is open");
  }
  if (!wayland) win.setContentSize(1120, 740);
  for (let i = 0; i < 20 && await read("innerWidth") < 1000; i++) await wait(150);
  const iconState = structuredClone(state);
  iconState.split.icons = 1;
  iconState.split.rules = [
    { match: "app:iconFixture", app: "Example photo editor with a long app name", via: "vpn", hits: 0 },
    { match: "app:missing", app: "Example sync client", via: "direct", hits: 50 },
  ];
  panel.contents.send("state", iconState);
  await wait(180);
  await read('document.getElementById("c-split").click()');
  assert.ok(await read(`(() => {
    for (const a of document.querySelectorAll("#sheet-split").item(0).getAnimations()) a.finish();
    const rows = [...document.querySelectorAll("#split-rules .m.app")];
    return rows.length === 2 && rows[0].firstElementChild.matches("img.app-ico") && rows[1].firstElementChild.matches("svg.i") &&
      rows.every(row => {
        const icon = row.firstElementChild.getBoundingClientRect();
        const text = row.lastElementChild.getBoundingClientRect();
        return icon.width === 18 && icon.height === 18 && icon.left - text.right >= 7 &&
          Math.abs(icon.y + icon.height / 2 - text.y - text.height / 2) <= 1;
      });
  })()`), "App and fallback icons stay aligned and spaced in RTL split rules");
  console.log("Header toggles, split rule icons and level fox artwork OK");
  await read('document.getElementById("c-shield").click()');
  await wait(220);
  await read('window.filterButton = document.querySelector("#shield-lists button"); filterButton.focus()');
  const filtered = structuredClone(state);
  filtered.shield.lists[0].on = !filtered.shield.lists[0].on;
  panel.contents.send("state", filtered);
  await wait(100);
  assert.deepEqual(await read('([document.activeElement === filterButton, filterButton.getAttribute("aria-checked")])'),
    [true, String(filtered.shield.lists[0].on)]);
  console.log("Shield keeps keyboard focus through list updates");
  app.exit(0);
}).catch(fail);
