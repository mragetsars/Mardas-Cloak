// Run node gui/app-icons.mjs with librsvg's rsvg-convert on PATH, then mobile/scripts/vectors.mjs.
// The approved monochrome A3 outline is the only source of geometry.
import { execFileSync } from "node:child_process";
import { readFileSync, writeFileSync } from "node:fs";

const here = (file) => new URL(file, import.meta.url);
const save = (file, data) => writeFileSync(here(file), data);
const read = (file) => readFileSync(here(file), "utf8");
const orange = "#ff7139", violet = "#321c64";
const master = read("../assets/brand/foxhole-black.svg").trim();
const shape = master.match(/<path [^>]+\/>/)[0];
const fill = (color) => shape.replace("<path ", `<path fill="${color}" `);
const fox = fill(orange);
const svg = (body, box = 64) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${box} ${box}">${body}</svg>\n`;
const png = (size, art) => execFileSync("rsvg-convert", ["-w", String(size), "-h", String(size)], { input: art });
save("../assets/brand/foxhole-white.svg", svg(fill("#fff")));
save("../assets/brand/foxhole.svg", svg(fox));
save("../docs/foxhole.svg", svg(fox));
for (const file of ["renderer/index.html", "../docs/index.html"]) {
  const pattern = /<symbol id="fox"[^>]*>[\s\S]*?<\/symbol>/;
  const html = read(file);
  if (!pattern.test(html)) throw new Error(`Missing #fox in ${file}`);
  save(file, html.replace(pattern, `<symbol id="fox" viewBox="0 0 64 64">${fox}</symbol>`));
}

// Keep the macOS safe area at 100 px each side of a 1024 px canvas. Small tiles use more of the grid.
const tile = (size, mac = false) => {
  const scale = size <= 24 ? 0.86 : size <= 48 ? 0.74 : 0.67;
  return svg(`<g transform="translate(32 32) scale(${mac ? 824 / 1024 : 1})"><rect x="-32" y="-32" width="64" height="64" rx="14" fill="${violet}"/><g transform="scale(${scale}) translate(-32 -31)">${fox}</g></g>`);
};
const sizes = [16, 24, 32, 48, 64, 128, 256, 512];
const tiles = new Map();
for (const n of sizes) {
  const image = png(n, tile(n));
  tiles.set(n, image);
  save(`build/linux-icons/${n}x${n}.png`, image);
}
for (const file of ["../docs/favicon.svg", "renderer/img/favicon.svg"]) save(file, tile(16));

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
save("build/icon.ico", ico(sizes.filter((n) => n <= 256)));
save("../docs/favicon.ico", ico([16, 32, 48]));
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

// Android masks a 108 dp square. Keep the entire fox within the central safe circle.
const launcher = svg(`<g transform="translate(54 54) scale(0.82) translate(-32 -31)">${fox}</g>`, 108);
for (const [density, scale] of [["m", 1], ["h", 1.5], ["xh", 2], ["xxh", 3], ["xxxh", 4]])
  save(`../mobile/android/app/src/main/res/mipmap-${density}dpi/ic_launcher_foreground.png`, png(108 * scale, launcher));

// Knock out a gap around the status dot. macOS tints template alpha, so distinguish global mode by shape.
const cut = '<mask id="cut" maskUnits="userSpaceOnUse" x="0" y="0" width="64" height="64"><rect width="64" height="64" fill="white"/><circle cx="53" cy="51" r="13"/></mask>';
const tray = (face, dot) => svg(dot ? `<defs>${cut}</defs><g mask="url(#cut)">${face}</g><circle cx="53" cy="51" r="9" fill="${dot}"/>` : face);
const colors = { off: null, on: "#2df1af", global: "#fe4c7c", relay: "#b76bff", relayGlobal: "#d35cff" };
for (const [name, dot] of Object.entries(colors)) {
  for (const [size, suffix] of [[16, ""], [32, "@2x"]]) {
    // Keep the cutout and the status color identical on light and dark system bars.
    save(`build/tray/${name}${suffix}.png`, png(size, tray(shape, dot)));
    save(`build/tray/${name}White${suffix}.png`, png(size, tray(fill("#fff"), dot)));
    const mono = dot ? shape : `<g opacity=".55">${shape}</g>`;
    save(`build/tray/${name}Template${suffix}.png`, png(size, tray(mono, /global/i.test(name) ? "#000" : null)));
  }
}
