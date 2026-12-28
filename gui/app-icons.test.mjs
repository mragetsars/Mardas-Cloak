// Confirm that checked-in artwork and the native icon containers are in sync, without a rasterizer.
import { connectionIcon, dotColors } from "./connection-icon.js";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const read = (file) => readFileSync(new URL(file, import.meta.url));
const pkg = JSON.parse(read("package.json"));
assert.equal(pkg.author, "Mardas");
assert.equal(pkg.build.nsis.uninstallDisplayName, "${productName}");
assert.equal(pkg.build.productName, pkg.productName);
const master = read("../assets/brand/Cloak.svg").toString();
const outline = master.match(/ d="([^"]+)"/)[1].replace(/\s+/g," ");
for (const file of ["renderer/index.html", "renderer/img/favicon.svg"]) {
  const svg = read(file).toString();
  assert.ok(svg.includes(`fill="#742bf4" d="${outline}"`), file);
}
assert.match(read("renderer/img/favicon.svg").toString(), /fill="url\(#surface\)"/);
function checkPng(data, size) {
  assert.equal(data.subarray(0, 8).toString("hex"), "89504e470d0a1a0a");
  assert.equal(data.readUInt32BE(16), size);
  assert.equal(data.readUInt32BE(20), size);
  assert.equal(data[25], 6, "PNG with RGBA");
}

for (const [file, sizes] of [["build/icon.ico", [16, 20, 24, 32, 40, 48, 64, 128, 256]]]) {
  const ico = read(file);
  assert.equal(ico.readUInt16LE(2), 1);
  assert.equal(ico.readUInt16LE(4), sizes.length);
  for (const [i, size] of sizes.entries()) {
    const pos = 6 + i * 16;
    assert.equal(ico[pos] || 256, size);
    assert.equal(ico[pos + 1] || 256, size);
    const start = ico.readUInt32LE(pos + 12);
    const image = ico.subarray(start, start + ico.readUInt32LE(pos + 8));
    checkPng(image, size);
    if (![20, 40].includes(size)) assert.ok(image.equals(read(`build/linux-icons/${size}x${size}.png`)));
  }
}

const mac = read("build/icon.icns");
assert.equal(mac.toString("ascii", 0, 4), "icns");
assert.equal(mac.readUInt32BE(4), mac.length);
const expected = new Map(Object.entries({
  icp4: 16, icp5: 32, icp6: 64, ic07: 128, ic08: 256, ic09: 512, ic10: 1024,
  ic11: 32, ic12: 64, ic13: 256, ic14: 512,
}));
for (let pos = 8; pos < mac.length;) {
  const key = mac.toString("ascii", pos, pos + 4);
  const length = mac.readUInt32BE(pos + 4);
  assert.ok(length > 8 && pos + length <= mac.length && expected.has(key));
  const image = mac.subarray(pos + 8, pos + length);
  checkPng(image, expected.get(key));
  if (key === "ic10") assert.ok(image.equals(read("build/icon.png")));
  expected.delete(key);
  pos += length;
}
assert.equal(expected.size, 0);
for (const name of Object.keys(dotColors))
  for (const template of ["", "White", "Template"])
    for (const scale of [1, 2])
      checkPng(read(`build/tray/${name}${template}${scale === 1 ? "" : "@2x"}.png`), 16 * scale);
const active = { active: "DE" };
const whole = { ...active, wantGlobal: true, globalOn: true };
for (const state of [{}, { wantGlobal: true }, { relayOn: true }])
  assert.equal(connectionIcon(state), "off");
for (const state of [{ busy: true }, { connecting: "DE" }, { ...active, wantGlobal: true },
  { ...whole, busy: true }, { ...whole, restoring: true }, { offline: { code: "DE" } }])
  assert.equal(dotColors[connectionIcon(state)], "#f5a524");
for (const state of [active, whole, { ...active, relayOn: true }, { ...whole, relayOn: true }])
  assert.equal(dotColors[connectionIcon(state)], "#22c55e");
for (const error of [{ configStopped: true }, { lost: "cut" }, { killSwitch: { blocking: true } }])
  assert.equal(dotColors[connectionIcon({ ...whole, ...error })], "#ef4444");
for (const suffix of ["", "@2x"]) {
  assert.ok(!read(`build/tray/off${suffix}.png`).equals(read(`build/tray/offWhite${suffix}.png`)));
  for (const name of ["global", "relay", "relayGlobal"])
    assert.ok(read(`build/tray/${name}${suffix}.png`).equals(read(`build/tray/on${suffix}.png`)));
}
console.log("ok - Cloak artwork, ICO, ICNS, Linux icons, tray states and connection status");
