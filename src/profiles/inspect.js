import { parseLinks } from "./import.js";
import { requiredEngine } from "./capabilities.js";
import { LIMIT, fail } from "./model.js";

// A non-identifying offline summary. No URLs, labels, keys, hosts or stable IDs.
export async function inspectProfiles(input) {
  let size = 0;
  const chunks = [];
  for await (const chunk of input) {
    if ((size += Buffer.byteLength(chunk)) > LIMIT) fail("limit");
    chunks.push(Buffer.from(chunk));
  }
  const { rows, skipped, format } = parseLinks(Buffer.concat(chunks).toString("utf8"));
  const groups = new Map();
  for (const row of rows) {
    const { network, security } = row.definition.transport;
    const engine = requiredEngine(row);
    const key = [row.protocol, network, security, engine].join("/");
    if (!groups.has(key)) groups.set(key, { protocol:row.protocol, network, security, engine, count:0 });
    groups.get(key).count++;
  }
  return { format, count:rows.length, skipped, groups:[...groups.values()] };
}
