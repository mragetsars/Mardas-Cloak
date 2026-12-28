import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import vm from "node:vm";

const read = path => readFileSync(new URL(path, import.meta.url), "utf8");
const { searchKey } = vm.runInNewContext(read("./renderer/controls.js") + "\n({ searchKey })");
for (const [input, expected] of JSON.parse(read("../test/search-cases.json")))
  assert.equal(searchKey(input), expected);
console.log("ok - shared desktop and Android search cases");
