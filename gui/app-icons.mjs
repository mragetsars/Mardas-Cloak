// Run node gui/app-icons.mjs with librsvg's rsvg-convert on PATH, then mobile/scripts/vectors.mjs.
// The supplied Cloak SVG is the single source of app mark geometry.
import { dotColors } from "./dot-colors.js";
import { execFileSync } from "node:child_process";
import { readFileSync, writeFileSync } from "node:fs";

const here = (file) => new URL(file, import.meta.url);
const save = (file, data) => writeFileSync(here(file), data);
const read = (file) => readFileSync(here(file), "utf8");
const master = read("../assets/brand/Cloak.svg");
const path = master.match(/<path[^>]+ d="([^"]+)"/)[1].replace(/\s+/g," ");
const violet = master.match(/fill:(#[a-f0-9]{6})/i)[1].toLowerCase();
const mark = (color) => `<path fill="${color}" d="${path}"/>`;
const svg = (body, box = 64) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${box} ${box}">${body}</svg>\n`;
const png = (size, art) => execFileSync("rsvg-convert", ["-w", String(size), "-h", String(size)], { input: art });
const file = "renderer/index.html";
const pattern = /<symbol id="(?:fox|cloak)"[^>]*>[\s\S]*?<\/symbol>/;
const html = read(file);
if (!pattern.test(html)) throw new Error("Missing brand symbol");
save(file, html.replace(pattern, `<symbol id="cloak" viewBox="0 0 1024 1024">${mark(violet)}</symbol>`).replaceAll('href="#fox"', 'href="#cloak"'));

// A thin edge separates the tile from dark surfaces. Only the Mac artwork needs Dock padding.
const placed = (size, center, color) => `<g transform="translate(${center} ${center}) scale(${size/1024}) translate(-512 -512)">${mark(color)}</g>`;
// Leave about 3 px above and below the mark at 24 px. Boost only the smallest size.
const tile = (size, mac = false) => svg(`<defs><linearGradient id="surface" x2="0" y2="1">
  <stop stop-color="#1b1824"/><stop offset="1" stop-color="#09080d"/>
</linearGradient></defs>
<g transform="translate(32 32) scale(${mac ? 824 / 1024 : 1})">
  <rect x="-32" y="-32" width="64" height="64" rx="14" fill="url(#surface)"/>
  <rect x="-31.5" y="-31.5" width="63" height="63" rx="13.5" fill="none" stroke="#fff" stroke-opacity=".13"/>
  ${placed(size === 16 ? 56 : 54, 0, violet)}
</g>`);
const sizes = [16, 24, 32, 48, 64, 128, 256, 512];
const tiles = new Map();
for (const n of sizes) {
  const image = png(n, tile(n));
  tiles.set(n, image);
  save(`build/linux-icons/${n}x${n}.png`, image);
}
save("renderer/img/favicon.svg", tile(16));

// Both containers embed the PNGs directly. ICO lengths and offsets are little endian, ICNS uses big endian.
function ico(resolutions) {
  const header = Buffer.alloc(6 + 16 * resolutions.length);
  header.writeUInt16LE(1, 2);
  header.writeUInt16LE(resolutions.length, 4);
  let offset = header.length;
  const images = resolutions.map((n, i) => {
    const bytes = tiles.get(n), pos = 6 + 16 * i;
    header[pos] = header[pos + 1] = n === 256 ? 0 : n;
    header.writeUInt16LE(1, pos + 4);
    header.writeUInt16LE(32, pos + 6);
    header.writeUInt32LE(bytes.length, pos + 8);
    header.writeUInt32LE(offset, pos + 12);
    offset += bytes.length;
    return bytes;
  });
  return Buffer.concat([header, ...images]);
}
// Include 125% Windows scaling so Explorer can select an exact size.
for (const n of [20, 40]) tiles.set(n, png(n, tile(n)));
save("build/icon.ico", ico([16, 20, 24, 32, 40, 48, 64, 128, 256]));

function chunk(type, data) {
  const header = Buffer.alloc(8);
  header.write(type, "ascii");
  header.writeUInt32BE(data.length + 8, 4);
  return Buffer.concat([header, data]);
}
const mac = { icp4: 16, icp5: 32, icp6: 64, ic07: 128, ic08: 256, ic09: 512, ic10: 1024, ic11: 32, ic12: 64, ic13: 256, ic14: 512 };
const apple = new Map([...new Set(Object.values(mac))].map((n) => [n, png(n, tile(n, true))]));
save("build/icon.png", apple.get(1024));
save("build/icon.icns", chunk("icns", Buffer.concat(Object.entries(mac).map(([type, n]) => chunk(type, apple.get(n))))));

// Android masks a 108 dp square. Keep the entire mark within the central safe circle.
const launcher = svg(placed(62,54,violet), 108);
for (const [density, scale] of [["m", 1], ["h", 1.5], ["xh", 2], ["xxh", 3], ["xxxh", 4]])
  save(`../mobile/android/app/src/main/res/mipmap-${density}dpi/ic_launcher_foreground.png`, png(108 * scale, launcher));

// Knock out a gap around the status dot. macOS tints template alpha, so distinguish global mode by shape.
const cut = '<mask id="cut" maskUnits="userSpaceOnUse" x="0" y="0" width="64" height="64"><rect width="64" height="64" fill="white"/><circle cx="54" cy="54" r="12"/></mask>';
const tray = (face, dot) => svg(dot ? `<defs>${cut}</defs><g mask="url(#cut)">${face}</g><circle cx="54" cy="54" r="9" fill="${dot}"/>` : face);
const shape = placed(66,32,"#000");
const white = placed(66,32,"#fff");
for (const [name, dot] of Object.entries(dotColors)) {
  for (const [size, suffix] of [[16, ""], [32, "@2x"]]) {
    save(`build/tray/${name}${suffix}.png`, png(size, tray(shape, dot)));
    save(`build/tray/${name}White${suffix}.png`, png(size, tray(white, dot)));
    const mono = dot ? shape : `<g opacity=".55">${shape}</g>`;
    save(`build/tray/${name}Template${suffix}.png`, png(size, tray(mono, /global|error/i.test(name) ? "#000" : null)));
  }
}
