// Render full 4:3 country flags in the tray menu's square slots. The Hub mark stays square.
// Run npm run flags after updating renderer/flags/.
import { app, BrowserWindow } from "electron";
import { mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { fileURLToPath } from "node:url";

const src = fileURLToPath(new URL("./renderer/flags/", import.meta.url));
const out = fileURLToPath(new URL("./build/flags/", import.meta.url));
const codes = readdirSync(src).filter((f) => f.endsWith(".svg")).map((f) => f.slice(0, -4));

app.disableHardwareAcceleration(); // offscreen, the software renderer is enough
app.on("window-all-closed", () => {}); // the first size's window closing mustn't quit before the second
app.whenReady().then(async () => {
  process.on("unhandledRejection", (err) => (console.error(err), app.exit(1)));
  mkdirSync(out, { recursive: true });
  for (const [scale, suffix] of [[1, ""], [2, "@2x"]]) {
    const size = 16 * scale;
    const win = new BrowserWindow({ show: false, width: size * codes.length, height: size, transparent: true, frame: false, webPreferences: { offscreen: true } });
    // Keep each SVG's gradients and clip paths scoped to its own image.
    const html = `<style>
      body { margin: 0; display: flex; background: transparent; }
      img { flex: none; width: ${size}px; height: ${size}px; object-fit: contain; }
    </style>${codes.map((c) => `<img src="data:image/svg+xml;base64,${readFileSync(src + c + ".svg").toString("base64")}">`).join("")}`;
    const page = join(mkdtempSync(join(tmpdir(), "flags-")), "flags.html");
    writeFileSync(page, html);
    await win.loadFile(page);
    rmSync(page, { force: true });
    await new Promise((r) => setTimeout(r, 300)); // a frame painted
    const all = await win.webContents.capturePage();
    codes.forEach((c, i) => writeFileSync(`${out}${c}${suffix}.png`, all.crop({ x: i * size, y: 0, width: size, height: size }).toPNG()));
    win.destroy();
  }
  console.log(`${codes.length} flags in build/flags`);
  app.quit();
});
