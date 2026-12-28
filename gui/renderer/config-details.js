// Local-only decoding. The image reader is shipped only with the desktop app and
// loaded only after a user selects a QR image. It never receives a filesystem path.
async function readConfigFile(file) {
  if (file.size > 2 * 1024 * 1024) throw Error("limit");
  if (!/^image\/(png|jpeg|webp|bmp)$/.test(file.type)) return file.text();
  const bitmap = await createImageBitmap(file);
  try {
    const scale = Math.min(1, 1600 / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement("canvas");
    canvas.width = Math.round(scale * bitmap.width);
    canvas.height = Math.round(scale * bitmap.height);
    const context = canvas.getContext("2d");
    context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    await import("../dist/qr-reader.js");
    const pixels = context.getImageData(0, 0, canvas.width, canvas.height);
    const qr = globalThis.jsQR(pixels.data, canvas.width, canvas.height);
    if (!qr?.data) throw Error("invalid");
    return qr.data;
  } finally { bitmap.close(); }
}

function configSize(bytes) {
  const [unit, scale] = bytes >= 1e12 ? ["TB", 1e12] : bytes >= 1e9 ? ["GB", 1e9] :
    bytes >= 1e6 ? ["MB", 1e6] : bytes >= 1e3 ? ["KB", 1e3] : ["B", 1];
  return Number((bytes / scale).toFixed(2)) + " " + unit;
}

function configExpiry(expires) {
  if (!expires) return configWords("unknown");
  const left = expires - Date.now();
  if (left <= 0) return configWords("expired");
  const hours = Math.floor(left / 3600000);
  const days = Math.floor(hours / 24);
  return (days ? days + " " + configWords("day") + " " : "") +
    (hours ? hours % 24 : "< 1") + " " + configWords("hour");
}

function configLatency(row) {
  return row.metrics?.attempts ? row.metrics.delay : row.ms;
}

function configDetails(id, dialog, readState, commit) {
  const w = configWords;
  const date = n => new Date(n).toLocaleString(LANG);
  const size = n => n == null ? w("unknown") : configSize(n);
  const field = (key, value, unit = "") => value == null ? "" :
    `<dt>${esc(w(key))}</dt><dd><bdi>${esc(value + unit)}</bdi></dd>`;
  const button = (op, text, primary = false) =>
    `<button type="button" class="btn ${primary ? "primary" : ""}" data-op="${op}">${esc(w(text))}</button>`;
  let pending = false, error = "";
  function draw() {
    const { rows, feeds, probing } = readState().configs;
    const row = rows.find(r => r.code === id);
    const feed = feeds.find(f => f.id === (row ? row.source : id));
    if (!row && !feed) return dialog.close();
    const m = row?.metrics;
    const q = quotaView((feed || row).quota);
    const data = [
      row && field("engine", [row.engine, row.protocol, row.network, row.security].filter(Boolean).join(" · ")),
      field("TCP", row?.ms === null ? w("timeout") : row?.ms, row?.ms ? " ms" : ""),
      field("startup", m?.startup, " ms"), field("TLS", m?.handshake, " ms"),
      m?.attempts && field("HTTPS", (m.delay ? m.delay + " ms" : w("timeout")) + ` (${m.passed}/${m.attempts})`),
      field("jitter", m?.jitter, " ms"), field("exit", m?.exit), field("udpLoss", m?.udpLoss, "%"),
      field("down", m?.down, " Mbps"), field("up", m?.up, " Mbps"), m && field("tested", date(m.at)),
      feed && field("feed", feed.name), field("format", feed?.format),
      feed && field("total", size(feed.total ?? feed.quota?.total)),
      feed && field("down", size(feed.download)), feed && field("up", size(feed.upload)),
      q && field(q.label, q.info),
      feed && field("expiry", configExpiry(feed.expires) + (feed.expires ? " · " + date(feed.expires) : "")),
      feed && field("updated", date(feed.updated)), feed && field("interval", feed.interval || 6, " " + w("hour")),
    ].filter(Boolean).join("");
    const testing = pending || probing === id;
    dialog.innerHTML = `<form autocomplete="off">
      <header><h2 id="cfg-title" dir="auto">${esc((row || feed).name)}</h2>${button("close","cancel")}</header>
      <dl class="cfg-metrics">${data}</dl>
      ${row?.available === false ? `<p role="alert">${w("unavailable")} · ${esc(row.engine)}</p>` :
        row ? `<p>${w("notice")}</p>` : ""}
      <p role="alert" ${error ? "" : "hidden"}>${esc(error)}</p>
      <footer>${!row ? button("auto", feed.auto ? "autoOff" : "autoOn") :
        testing ? button("cancelProbe","cancelProbe") : row.available === false || probing ? "" :
        button("speed","speed") + button("diagnose","probe",true)}</footer></form>`;
    dialog.querySelectorAll("[data-op]").forEach(b => b.onclick = async () => {
      const op = b.dataset.op;
      if (op === "close") return dialog.close();
      if (op === "cancelProbe") return void commit(op, id);
      if (pending) return;
      pending = true;
      error = "";
      draw();
      error = await commit(op, id, op === "auto" ? (feed.auto ? "off" : "on") : "");
      pending = false;
      if (dialog.open && dialog.refreshDetails === draw) draw();
    });
  }
  dialog.oncancel = null;
  dialog.refreshDetails = draw;
  draw();
  dialog.showModal();
}
