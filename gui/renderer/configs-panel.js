// Loaded before app.js. The locations rail, search field and keyboard shortcuts are shared.
const configLabels = {
    preview: ["Preview", "پیش‌نمایش", "Предпросмотр"],
    ready: ["Engine installed", "موتور آماده", "Движок установлен"],
    weak: ["Your Linux keyring is unavailable. Saved links have limited protection.", "کلیدهای لینوکس در دسترس نیستند. حفاظت از لینک‌های ذخیره‌شده محدود است.", "Хранилище ключей Linux недоступно. Защита ссылок ограничена."],
    quota: ["Set remaining data", "تنظیم حجم باقی‌مانده", "Задать остаток"],
    allowance: ["Remaining data (GB)", "حجم باقی‌مانده (GB)", "Остаток (ГБ)"],
    quotaHint: ["Enter the current balance. Mardas Cloak subtracts traffic on this device only. Clear to remove the estimate.", "ماندهٔ فعلی را وارد کنید. فقط مصرف این دستگاه از آن کم می‌شود. برای حذف تخمین، فیلد را خالی کنید.", "Укажите текущий остаток. Учитывается трафик только этого устройства. Очистите поле, чтобы убрать оценку."],
    amount: ["Enter a valid amount in GB", "عدد معتبری به گیگابایت وارد کنید", "Введите объём в ГБ"],
    estimate: ["Estimated on this device", "تخمین بر اساس مصرف این دستگاه", "Оценка на этом устройстве"],
    reported: ["Reported by provider", "گزارش سرویس‌دهنده", "По данным провайдера"],
    collapse: ["Collapse all", "بستن همه", "Свернуть все"],
    expand: ["Expand all", "باز کردن همه", "Развернуть все"],
    monitor: ["Usage monitor", "پایش مصرف ترافیک", "Мониторинг трафика"],
    "Checking the config…": ["Checking the config…", "در حال بررسی کانفیگ…", "Проверка конфига…"],
    "Config failed. Check the link or try another server.": ["", "اتصال برقرار نشد. لینک را بررسی یا سرور دیگری انتخاب کنید.", "Нет соединения. Проверьте ссылку или выберите другой сервер."],
    "Config stopped. Reconnect or disconnect.": ["", "کانفیگ متوقف شد. دوباره وصل شوید یا اتصال را قطع کنید.", "Конфиг остановлен. Переподключитесь или отключитесь."],
    "Proxy port is already in use": ["", "پورت پراکسی در حال استفاده است", "Порт прокси уже занят"],
    "Config unavailable": ["", "کانفیگ در دسترس نیست", "Конфиг недоступен"],
    mine: ["My configs", "کانفیگ‌های من", "Мои конфиги"],
    add: ["Add config", "افزودن کانفیگ", "Добавить"],
    all: ["All", "همه", "Все"],
    personal: ["Personal", "شخصی", "Личные"],
    feeds: ["Subscriptions", "اشتراک‌ها", "Подписки"],
    feed: ["Subscription", "اشتراک", "Подписка"],
    link: ["Config links", "لینک کانفیگ‌ها", "Ссылки"],
    paste: ["Paste one link per line", "هر لینک را در یک خط وارد کنید", "Одна ссылка на строку"],
    url: ["HTTPS subscription URL", "آدرس HTTPS اشتراک", "HTTPS-адрес подписки"],
    details: ["Connection details","جزئیات اتصال","Сведения о подключении"],
    file: ["Open file","انتخاب فایل","Открыть файл"],
    probe: ["Test via tunnel","آزمون از داخل تونل","Проверить через туннель"],
    speed: ["Test speed & UDP","آزمون سرعت و UDP","Скорость и UDP"],
    cancelProbe: ["Stop test","توقف آزمون","Остановить тест"],
    probeFailed: ["Tunnel test failed","آزمون تونل ناموفق بود","Ошибка проверки туннеля"],
    cancelled: ["Test stopped","آزمون متوقف شد","Проверка остановлена"],
    activeOnly: ["Test the connected server while VPN mode is on.","در حالت VPN فقط سرور متصل را آزمایش کنید.","В режиме VPN проверяйте подключённый сервер."],
    notice: ["Tests use Cloudflare via this tunnel. Speed adds 320 KiB of payload and 5 DNS queries to 1.1.1.1. Rates are estimates.","آزمون از طریق این تونل به Cloudflare متصل می‌شود. آزمون سرعت ۳۲۰ کیبی‌بایت داده و ۵ درخواست DNS به 1.1.1.1 اضافه می‌کند. سرعت تقریبی است.","Тесты через туннель используют Cloudflare. Тест скорости добавляет 320 КиБ данных и 5 запросов DNS к 1.1.1.1. Скорость приблизительная."],
    unavailable: ["Engine missing","موتور نصب نیست","Нет движка"],
    expiry: ["Expires","انقضا","Истекает"],
    expired: ["Expired","منقضی شده","Истёк"],
    autoOn: ["Enable auto-refresh","فعال کردن به‌روزرسانی خودکار","Включить автообновление"],
    autoOff: ["Disable auto-refresh","توقف به‌روزرسانی خودکار","Отключить автообновление"],
    interval: ["Refresh interval","فاصلهٔ به‌روزرسانی","Интервал обновления"],
    hour: ["h","ساعت","ч"],
    day: ["d","روز","дн."],
    updated: ["Last update","آخرین به‌روزرسانی","Обновлено"],
    total: ["Total","حجم کل","Всего"],
    up: ["Upload","ارسال","Отправка"],
    down: ["Download","دریافت","Загрузка"],
    exit: ["Exit IP","آی‌پی خروجی","Внешний IP"],
    jitter: ["Jitter","نوسان تأخیر","Джиттер"],
    udpLoss: ["UDP unanswered","UDP بی‌پاسخ","Без ответа UDP"],
    tested: ["Last test","آخرین آزمون","Проверено"],
    startup: ["Startup","راه‌اندازی","Запуск"],
    engine: ["Engine","موتور","Движок"],
    unknown: ["Unknown","نامشخص","Неизвестно"],
    format: ["Format","قالب","Формат"],
    hint: ["Links, Base64, Clash YAML, sing-box or Xray JSON, WireGuard, OpenVPN","لینک‌، Base64، فایل‌های Clash، ‏sing-box، ‏Xray، ‏WireGuard و OpenVPN","Ссылки, Base64, Clash YAML, sing-box или Xray JSON, WireGuard, OpenVPN"],
    optional: ["Name (optional)", "نام (اختیاری)", "Имя (необязательно)"],
    save: ["Save", "ذخیره", "Сохранить"],
    cancel: ["Cancel", "لغو", "Отмена"],
    saved: ["saved", "ذخیره‌شده", "сохранено"],
    skipped: ["skipped", "رد شد", "пропущено"],
    search: ["Search configs or protocols", "جست‌وجوی کانفیگ یا پروتکل", "Поиск по имени или протоколу"],
    ping: ["Test TCP latency", "سنجش تأخیر TCP", "Проверить задержку TCP"],
    timeout: ["Timeout", "بی‌پاسخ", "Тайм-аут"],
    sort: ["Fastest first", "سریع‌ترین در ابتدا", "Сначала быстрые"],
    refresh: ["Refresh subscription", "به‌روزرسانی اشتراک", "Обновить подписку"],
    more: ["Options", "گزینه‌ها", "Действия"],
    rename: ["Rename", "تغییر نام", "Переименовать"],
    remove: ["Remove", "حذف", "Удалить"],
    removeFeed: ["Remove this subscription and all its configs?", "اشتراک و تمام کانفیگ‌های آن حذف شوند؟", "Удалить подписку и все её конфиги?"],
    removeRow: ["Remove this config?", "این کانفیگ حذف شود؟", "Удалить конфиг?"],
    empty: ["Add your first config", "اولین کانفیگ خود را اضافه کنید", "Добавьте первый конфиг"],
    intro: ["Connect with a personal link or subscription. No Mozilla account needed.", "با لینک شخصی یا اشتراک و بدون حساب موزیلا متصل شوید.", "Подключайтесь по ссылке или подписке без аккаунта Mozilla."],
    none: ["No matching configs", "کانفیگی پیدا نشد", "Ничего не найдено"],
    invalidUrl: ["Enter a valid HTTPS subscription URL", "نشانی معتبر HTTPS اشتراک را وارد کنید", "Введите адрес подписки HTTPS"],
    invalid: ["No supported links found. Check the format and try again.", "لینک قابل استفاده‌ای پیدا نشد. قالب را بررسی کنید.", "Нет подходящих ссылок. Проверьте формат."],
    duplicate: ["Already saved", "قبلاً ذخیره شده است", "Уже сохранено"],
    active: ["Disconnect before removing or replacing the active config.", "قبل از حذف یا جایگزینی کانفیگ فعال، اتصال را قطع کنید.", "Сначала отключите активный конфиг."],
    limit: ["Limit exceeded. Use up to 1,000 configs and 2 MB per import.", "حداکثر ۱۰۰۰ کانفیگ و ۲ مگابایت در هر بار ورود.", "До 1000 конфигов и 2 МБ за один импорт."],
    network: ["Couldn’t load the subscription. Check its URL and connection.", "دریافت اشتراک ناموفق بود. آدرس و اتصال را بررسی کنید.", "Не удалось загрузить подписку. Проверьте адрес и сеть."],
    storage: ["Can’t access saved configs. Check your system keyring.", "دسترسی به کانفیگ‌ها ممکن نیست. کلیدهای سیستم را بررسی کنید.", "Проверьте системное хранилище ключей."],
    busy: ["Saving…", "در حال ذخیره…", "Сохранение…"],
    stopped: ["Config stopped", "کانفیگ متوقف شد", "Конфиг остановлен"],
    retry: ["Select a config to reconnect", "برای اتصال دوباره یک کانفیگ انتخاب کنید", "Выберите конфиг для переподключения"],
  };
function configWords(key) {
  return Object.hasOwn(configLabels, key) ? configLabels[key][LANG === "fa" ? 1 : LANG === "ru" ? 2 : 0] || key : key;
}

function configBalance(state) {
  const row = state.configs?.rows.find(r => r.code === (state.active ?? state.selected));
  return row?.source ? state.configs.feeds.find(f => f.id === row.source)?.quota : row?.quota;
}

function quotaView(q) {
  if (!q) return null;
  const size = configSize;
  const amount = (q.estimated ? "≈ " : "") + size(q.remaining);
  const isolated = LANG === "fa" ? "\u2066" + amount + "\u2069" : amount;
  const label = t`${isolated} left`;
  const info = [q.total && !q.manual && size(q.total), configWords(q.estimated ? "estimate" : "reported"), new Date(q.updated).toLocaleString(LANG)].filter(Boolean).join(" · ");
  return { label, info, detail: label + " · " + info, fraction: q.total ? q.remaining / q.total : 0 };
}

function quotaDialog(item, dialog, commit) {
  const w = configWords;
  dialog.innerHTML = `<form autocomplete="off">
    <header><h2 id="cfg-title">${w("quota")}</h2></header>
    <strong dir="auto">${esc(item.name)}</strong>
    <label>${w("allowance")}<input id="cfg-gb" inputmode="decimal" dir="ltr" maxlength="18" placeholder="10.5"></label>
    <p>${w("quotaHint")}</p><p role="alert" hidden></p>
    <footer><button type="button" class="btn">${w("cancel")}</button><button type="submit" class="btn primary">${w("save")}</button></footer></form>`;
  const form = dialog.querySelector("form"), input = $("#cfg-gb"), err = dialog.querySelector("[role=alert]");
  if (item.quota) input.value = (item.quota.remaining / 1e9).toFixed(9).replace(/\.?0+$/, "") || "0";
  form.querySelector("[type=button]").onclick = () => dialog.close();
  dialog.oncancel = null;
  dialog.refreshDetails = null;
  form.onsubmit = async event => {
    event.preventDefault();
    const raw = input.value.trim().replace(/[۰-۹٠-٩]/g, c => String(c.charCodeAt(0) & 15)).replace(/[٫,]/g, ".");
    const n = Math.round(Number(raw) * 1e9);
    const error = raw && (!/^\d+(?:\.\d{1,9})?$/.test(raw) || !Number.isSafeInteger(n)) ? w("amount") :
      await commit("quota", item.id || item.code, raw ? String(n) : "");
    if (!error) return dialog.close();
    err.textContent = error;
    err.hidden = false;
  };
  dialog.showModal();
  input.select();
}

function createConfigPanel({ rail, heading, search, act, section, renderList, readState }) {
  const w = configWords;
  const original = heading.firstChild.textContent, placeholder = search.placeholder;
  const dots = '<svg class="i" viewBox="0 0 24 24" aria-hidden="true"><path stroke-linecap="round" stroke-width="3" d="M5 12h.01M12 12h.01M19 12h.01"/></svg>';
  const tool = (id, label, glyph) => `<button type="button" class="icon-btn" ${id} title="${esc(label)}" aria-label="${esc(label)}">${glyph}</button>`;
  heading.firstChild.remove();
  heading.insertAdjacentHTML("afterbegin", `<button id="cfg-source" aria-expanded="false"><span></span>${icon("chevron")}</button>`);
  $(".loc-here").insertAdjacentHTML("afterend", `<div id="cfg-tools"><span id="cfg-count"></span>${tool('id="cfg-ping"', w("ping"), icon("refresh"))}</div>${tool('id="cfg-add"', w("add"), icon("plus"))}`);
  $("#loc-sort").insertAdjacentHTML("afterend", `<div id="cfg-tabs" class="sort-tabs" role="radiogroup" aria-label="${w("mine")}">
    ${["all","personal","feeds"].map(k => `<button role="radio" data-filter="${k}">${w(k)}</button>`).join("")}</div>
    <div id="cfg-note" role="status" hidden></div><div class="list" id="cfg-list"></div>`);
  rail.insertAdjacentHTML("beforeend", '<div id="cfg-menu" popover></div>');
  document.body.insertAdjacentHTML("beforeend", '<dialog id="cfg-dialog" aria-labelledby="cfg-title"></dialog>');
  const list = $("#cfg-list"), menu = $("#cfg-menu"), dialog = $("#cfg-dialog"), trigger = $("#cfg-source");
  // A queued close event may arrive after the shared dialog has already reopened.
  dialog.addEventListener("close", () => {
    if (dialog.open) return;
    dialog.refreshDetails = null;
    dialog.replaceChildren();
  });
  let mine = (readState().active ?? readState().selected)?.startsWith("cfg-") ?? false;
  let filter = "all", bySpeed = false, timer;
  const collapsed = new Set();
  try {
    const saved = JSON.parse(localStorage.getItem("collapsedFeeds") || "[]");
    for (const f of readState().configs.feeds) if (saved.includes(f.id)) collapsed.add(f.id);
  } catch {}
  function fold(ids, close) {
    for (const id of ids) close ? collapsed.add(id) : collapsed.delete(id);
    try { localStorage.setItem("collapsedFeeds", JSON.stringify([...collapsed])); } catch {}
    renderList();
  }
  function show(next) {
    if (mine !== next) search.value = "";
    mine = next;
    renderList();
    list.scrollTop = 0;
  }
  function note(message, error = false) {
    const n = $("#cfg-note");
    clearTimeout(timer);
    n.hidden = !message;
    n.textContent = message;
    n.classList.toggle("error", error);
    timer = setTimeout(() => n.hidden = true, 6000);
  }
  const commit = async (...args) => {
    const r = await act("config", ...args).catch(() => ({ error: "storage" }));
    if (r.error) return w(r.error === "url" ? "invalidUrl" : r.error);
    if (r.count) note(r.count + " " + w("saved") + (r.skipped ? " · " + r.skipped + " " + w("skipped") : ""));
    return "";
  };

  const popup = createActionMenu(menu, trigger, { icon, esc });

  function edit(op, item, feed = false) {
    const add = op === "add", remove = op === "remove";
    dialog.innerHTML = `<form autocomplete="off">
      <header><h2 id="cfg-title">${w(op)}</h2>${tool('data-cancel',w("cancel"),icon("close"))}</header>
      ${add ? `<div class="cfg-kind"><button type="button">${w("link")}</button><button type="button">${w("feed")}</button></div>
        <label><span id="cfg-label"></span><textarea required id="cfg-input" spellcheck="false" dir="ltr" autocapitalize="off" maxlength="2097152"></textarea></label><p id="cfg-hint"></p>
        <input id="cfg-file" type="file" hidden accept=".txt,.json,.yaml,.yml,.conf,.ovpn,.ini,.png,.jpg,.jpeg,.webp">
        <button class="btn" id="cfg-read" type="button">${w("file")} · QR</button>` : ""}
      ${remove ? `<p>${w(item.id ? "removeFeed" : "removeRow")}</p><strong dir="auto">${esc(item.name)}</strong>` :
        `<label>${w(add ? "optional" : "rename")}<input dir="auto" id="cfg-name" maxlength="100" ${add ? "" : "required"} value="${esc(item?.name || "")}"></label>`}
      ${add && readState().configs.weakStorage ? `<p>${w("weak")}</p>` : ""}
      <p id="cfg-preview-info" role="status" hidden></p>
      <p role="alert" hidden></p>
      <footer>${add ? '<button type="button" class="btn" id="cfg-preview">' + w("preview") + '</button>' : ""}<button type="button" class="btn" data-cancel>${w("cancel")}</button>
        <button type="submit" class="btn primary ${remove ? "danger" : ""}">${w(remove ? "remove" : "save")}</button></footer></form>`;
    const input = $("#cfg-input"), name = $("#cfg-name"), err = dialog.querySelector("[role=alert]");
    const kind = next => {
      feed = next;
      input.placeholder = feed ? "https://…" : w("paste");
      input.rows = feed ? 2 : 4;
      $("#cfg-label").textContent = w(feed ? "url" : "link");
      $("#cfg-hint").textContent = w("hint");
      dialog.querySelectorAll(".cfg-kind button").forEach((b, i) => b.setAttribute("aria-pressed", String(!!i === feed)));
    };
    if (add) {
      kind(feed);
      dialog.querySelectorAll(".cfg-kind button").forEach((b, i) => b.onclick = () => { kind(!!i); input.focus(); });
      const summary = $("#cfg-preview-info");
      let revision = 0;
      input.oninput = () => {
        revision++;
        summary.hidden = true;
        err.hidden = true;
        const value = input.value.trim();
        if (!value) return;
        let sub = false;
        if (/^https:\/\/\S+$/i.test(value)) {
          try { sub = !new URL(value).username; } catch {}
        }
        kind(sub);
      };
      const inspect = $("#cfg-preview");
      inspect.onclick = async () => {
        if (!input.reportValidity()) return;
        const version = revision;
        inspect.disabled = true;
        summary.hidden = false;
        summary.textContent = w("busy");
        const r = await act("config", "preview", input.value).catch(() => ({ error:"network" }));
        inspect.disabled = false;
        if (revision !== version || !input.isConnected) return;
        summary.textContent = r.error ? w(r.error === "url" ? "invalidUrl" : r.error) :
          [r.format, r.protocols.join(", "), w("ready") + " " + r.ready,
            r.missing && w("unavailable") + " " + r.missing + " (" + r.engines.join(", ") + ")",
            r.skipped && w("skipped") + " " + r.skipped, quotaView(r.quota)?.label,
            r.expires && w("expiry") + " " + configExpiry(r.expires)].filter(Boolean).join(" · ");
      };
      const picker = $("#cfg-file");
      $("#cfg-read").onclick = () => picker.click();
      input.ondragover = e => { if (e.dataTransfer.types.includes("Files")) e.preventDefault(); };
      input.ondrop = e => {
        if (!e.dataTransfer.files.length) return;
        e.preventDefault();
        void readFile(e.dataTransfer.files[0]);
      };
      picker.onchange = () => readFile(picker.files[0]);
      async function readFile(file) {
        if (!file) return;
        picker.value = "";
        err.hidden = true;
        try {
          const raw = await readConfigFile(file);
          if (!input.isConnected) return;
          input.value = raw;
          input.oninput();
        } catch (e) {
          err.hidden = false;
          err.textContent = w(e.message === "limit" ? "limit" : "invalid");
        }
      };
    }
    const form = dialog.querySelector("form");
    let saving = false;
    dialog.oncancel = e => { if (saving) e.preventDefault(); };
    dialog.querySelectorAll("[data-cancel]").forEach(b => b.onclick = () => dialog.close());
    dialog.refreshDetails = null;
    form.onsubmit = async e => {
      e.preventDefault();
      if (saving) return;
      saving = true;
      const submit = form.querySelector("[type=submit]");
      const text = submit.textContent;
      submit.textContent = w("busy");
      err.hidden = true;
      for (const el of form.elements) el.disabled = true;
      const error = await commit(op, add ? input.value : item.code || item.id, name?.value);
      saving = false;
      if (error) {
        err.hidden = false;
        err.textContent = error;
        for (const el of form.elements) el.disabled = false;
        submit.textContent = text;
        return;
      }
      dialog.close();
      if (add) {
        filter = feed ? "feeds" : "personal";
        search.value = "";
        show(true);
      }
    };
    dialog.showModal();
    (input || name || dialog.querySelector("footer button")).focus();
  }
  trigger.onclick = () => popup(trigger, [
    [original, "globe", () => show(false), !mine],
    [w("mine"), "plug", () => show(true), mine],
    [w("add"), "plus", () => edit("add")],
  ]);
  $("#cfg-add").onclick = () => edit("add", null, mine && filter === "feeds");
  $("#cfg-ping").onclick = () => act("config", "ping");
  const tabs = $("#cfg-tabs");
  tabs.onclick = e => {
    if (!e.target.dataset.filter) return;
    filter = e.target.dataset.filter;
    list.scrollTop = 0;
    renderList();
  };
  tabs.onkeydown = e => {
    if (!["ArrowLeft","ArrowRight"].includes(e.key)) return;
    e.preventDefault();
    const next = [...tabs.children].indexOf(e.target) + ((e.key === "ArrowRight") !== (document.dir === "rtl") ? 1 : -1);
    const button = tabs.children[(next + 3) % 3];
    button.click();
    button.focus();
  };
  list.onclick = e => {
    const b = e.target.closest("button");
    if (!b) return;
    if (b.dataset.fold) {
      fold([b.dataset.fold], !collapsed.has(b.dataset.fold));
      return;
    }
    if (b.hasAttribute("data-bulk")) {
      const ids = readState().configs.feeds.map(f => f.id);
      fold(ids, ids.some(id => !collapsed.has(id)));
      return;
    }
    if (b.hasAttribute("data-new")) return edit("add", null, filter === "feeds");
    if (b.hasAttribute("data-speed")) { bySpeed = !bySpeed; return renderList(); }
    const id = b.dataset.options;
    if (!id) return;
    const feed = readState().configs.feeds.find(f => f.id === id);
    const row = feed || readState().configs.rows.find(r => r.code === id);
    if (!row) return;
    const entries = [
      [w("ping"), "bolt", () => act("config", "ping", id)],
      [w("rename"), "sliders", () => edit("rename", row)],
    ];
    if (!row.source && (!row.quota || row.quota.manual)) entries.push([w("quota"), "chart", () => quotaDialog(row, dialog, commit)]);
    if (["quic","udp"].includes(row.network)) entries.shift();
    entries.push([w("details"), "chart", () => configDetails(id, dialog, readState, commit)]);
    if (row.source) entries.push([w("feeds"), "plug", () => {
      filter = "feeds";
      search.value = "";
      fold([row.source], false);
      list.querySelector(`[data-fold="${CSS.escape(row.source)}"]`)?.scrollIntoView({block: "nearest"});
    }]);
    if (feed) entries.unshift([w("refresh"), "refresh", async () => {
      note(w("busy"));
      const error = await commit("refresh", id);
      if (error) note(error, true);
    }]);
    if (!row.source) entries.push([w("remove"), "trash", () => edit("remove", row)]);
    popup(b, entries);
  };
  const options = row => tool(`data-options="${esc(row.code || row.id)}"`, w("more") + " · " + row.name, dots);

  function render(match) {
    const state = readState();
    rail.classList.toggle("configs", mine);
    put($("#cfg-source span"), "textContent", mine ? w("mine") : original);
    search.placeholder = search.ariaLabel = mine ? w("search") : placeholder;
    search.setAttribute("aria-controls", mine ? "cfg-list" : "list");
    if (!mine) return false;
    if (state.configs.saveFailed && $("#cfg-note").hidden) note(w("storage"), true);
    rail.classList.toggle("guest", !!state.guest);
    const { rows, feeds, locked, testing, busy } = state.configs;
    put($("#cfg-count"), "textContent", rows.length + " " + w("saved"));
    $("#cfg-ping").disabled = testing || !rows.length;
    $("#cfg-ping").classList.toggle("checking", testing);
    $("#cfg-add").disabled = busy || locked;
    selectRadio(tabs, "filter", filter);
    if (dialog.open && dialog.refreshDetails) {
      section("cfg-metrics", [state.configs.probing, rows.map(r => r.metrics), feeds], () => dialog.refreshDetails());
    }
    const structural = ({ quota, ...rest }) => rest;
    section("cfg-rows", [rows.map(structural), feeds.map(structural), [...collapsed], filter, match, bySpeed, state.configs.probing, state.active, state.selected, state.connecting, state.configStopped, locked], () => {
      const sources = new Map(feeds.map(f => [f.id, f.name]));
      const sub = r => sources.get(r.source) || w("personal");
      const shown = rows.filter(r => (filter === "all" || !!r.source === (filter === "feeds")) &&
        (!match || searchKey([r.name,r.protocol,sub(r)].join(" ")).includes(match)));
      if (bySpeed) shown.sort((a,b) => (configLatency(a) ?? Infinity) - (configLatency(b) ?? Infinity));
      const rowHTML = r => {
        const active = r.code === state.active && !state.configStopped;
        const duration = configLatency(r);
        const test = r.metrics?.attempts ? "HTTPS" : "TCP";
        const ms = state.configs.probing === r.code ? "…" : duration === null ? w("timeout") : duration ? duration + " ms" : "—";
        return `<div class="cfg-line"><button class="row ${active ? "active" : ""} ${r.code === state.connecting ? "connecting" : ""}" data-code="${esc(r.code)}" ${r.available === false ? "disabled" : ""} aria-current="${r.code === state.selected}">
          ${FLAGS.has(r.flag) ? flag(r.flag) : '<span class="cfg-icon">' + icon("plug") + '</span>'}
          <span><b class="nm" dir="auto">${esc(r.name)}</b><span class="cd"><bdi>${esc(r.protocol)}</bdi> · <bdi>${esc(r.available === false ? w("unavailable") + " · " + r.engine : sub(r))}</bdi></span></span>
          <span class="state-dot">${icon("check")}</span><span class="latency" title="${test}">${ms}${duration != null ? "<small>" + test + "</small>" : ""}</span></button>${options(r)}</div>`;
      };
      let html = "";
      if (shown.length > 1) html = `<button class="cfg-speed" data-speed aria-pressed="${bySpeed}">${icon("bolt")}${w("sort")}${bySpeed ? icon("check") : ""}</button>`;
      if (filter === "feeds") {
        const groups = new Map();
        for (const r of shown) {
          if (!groups.has(r.source)) groups.set(r.source, []);
          groups.get(r.source).push(r);
        }
        if (feeds.length > 1 && !match) {
          const allClosed = feeds.every(f => collapsed.has(f.id));
          html = `<div class="cfg-actions"><button class="cfg-speed" data-bulk>${w(allClosed ? "expand" : "collapse")}</button>${html}</div>`;
        }
        for (const f of feeds) {
          const children = groups.get(f.id) || [];
          if (!children.length && match) continue;
          const open = !!match || !collapsed.has(f.id);
          const active = children.some(r => r.code === state.active && !state.configStopped);
          html += `<div class="cfg-feed ${active ? "current" : ""}">
            <button class="cfg-fold" data-fold="${esc(f.id)}" aria-expanded="${open}" aria-controls="group-${esc(f.id)}" ${match ? "disabled" : ""}>
              ${icon("chevron")}<span class="cfg-details">
                <span class="cfg-caption"><b dir="auto">${esc(f.name)}</b><span class="cfg-n">${children.length}</span></span>
                <span class="cfg-summary"><span class="cfg-left" hidden></span><time class="${f.expired ? "expired" : ""}">${f.expires ? w("expiry") + " · " + esc(configExpiry(f.expires)) : new Date(f.updated).toLocaleDateString(LANG)}</time></span>
                <span class="cfg-track" hidden><span></span></span>
              </span>
            </button>${options(f)}</div>
            <div id="group-${esc(f.id)}" ${open ? "" : "hidden"}>${open ? children.map(rowHTML).join("") : ""}</div>`;
        }
      } else html += shown.map(rowHTML).join("");
      if (!html) html = `<div class="empty">${locked ? w("storage") : match ? w("none") :
        `<span class="cfg-empty-icon">${icon("plug")}</span><b>${w("empty")}</b><p>${w("intro")}</p><button class="btn primary" data-new>${icon("plus")}${w("add")}</button>`}</div>`;
      const focus = list.contains(document.activeElement) && document.activeElement.dataset;
      list.innerHTML = html;
      if (focus) {
        const key = ["code", "options", "fold", "bulk", "speed"].find(k => k in focus);
        if (key) list.querySelector(`[data-${key}="${CSS.escape(focus[key])}"]`)?.focus({ preventScroll: true });
      }
    });
    // Keep the same buttons and focus while traffic counters tick.
    if (filter === "feeds") {
      const byId = new Map(feeds.map(f => [f.id, f]));
      for (const el of list.querySelectorAll("[data-fold]")) {
        const q = quotaView(byId.get(el.dataset.fold)?.quota);
        const text = el.querySelector(".cfg-left"), track = el.querySelector(".cfg-track");
        text.hidden = track.hidden = !q;
        if (!q) continue;
        put(text, "textContent", q.label);
        put(text, "title", q.detail);
        track.firstElementChild.style.width = (100 * q.fraction).toFixed(2) + "%";
        el.classList.toggle("low", q.fraction < 0.1);
      }
    }
    return true;
  }
  return { render, show, activeList: () => mine ? list : null };
}
