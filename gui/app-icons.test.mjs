// Confirm that checked-in artwork and the native icon containers are in sync, without a rasterizer.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const read = (file) => readFileSync(new URL(file, import.meta.url));
const master = read("../assets/brand/foxhole-black.svg").toString();
const outline = master.match(/ d="([^"]+)"/)[1];
for (const file of [
  "../assets/brand/foxhole.svg", "../assets/brand/foxhole-white.svg", "renderer/index.html",
  "renderer/img/favicon.svg", "../docs/favicon.svg", "../docs/index.html", "../docs/foxhole.svg", "../docs/app/index.html",
]) {
  const svg = read(file).toString();
  assert.ok(svg.includes(`fill-rule="evenodd" d="${outline}"`), file);
}
function checkPng(data, size) {
  assert.equal(data.subarray(0, 8).toString("hex"), "89504e470d0a1a0a");
  assert.equal(data.readUInt32BE(16), size);
  assert.equal(data.readUInt32BE(20), size);
  assert.equal(data[25], 6, "PNG with RGBA");
}

for (const [file, sizes] of [["build/icon.ico", [16, 24, 32, 48, 64, 128, 256]], ["../docs/favicon.ico", [16, 32, 48]]]) {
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
    assert.ok(image.equals(read(`build/linux-icons/${size}x${size}.png`)));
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
for (const name of ["off", "on", "global", "relay", "relayGlobal"])
  for (const template of ["", "White", "Template"])
    for (const scale of [1, 2])
      checkPng(read(`build/tray/${name}${template}${scale === 1 ? "" : "@2x"}.png`), 16 * scale);
console.log("ok - A3 geometry, ICO payloads, ICNS, Linux icons and tray sizes");
