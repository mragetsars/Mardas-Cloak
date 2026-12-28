// The sign-in screen, sheets and nested dialogs share one keyboard scope.
// Watch only layer boundaries. State updates inside the dashboard never rescan it.
(() => {
  const selector = ".sheet, .locations, .modal, .overlay";
  const layers = [...document.querySelectorAll(selector)];
  const last = new WeakMap();
  const focus = (el) => el?.focus({ preventScroll: true });
  const visible = (el) => !el.closest("[hidden], [inert]") && !el.matches(":disabled") &&
    el.checkVisibility({ visibilityProperty: true }) && el.getClientRects().length;
  const controls = (el) => [...el.querySelectorAll("button, input, select, textarea, summary, a[href], [tabindex]")]
    .filter((node) => node.tabIndex >= 0 && visible(node));
  let top = null;

  function remember(target) {
    if (!target || target === document.body) return;
    const owner = target.closest(selector);
    // Locations is an ordinary sidebar on wide windows.
    last.set(owner?.matches(".on") ? owner : document.body, target);
  }
  document.addEventListener("focusin", (e) => remember(e.target));
  // A tray action may open a sheet before the OS gives this window focus.
  document.addEventListener("click", (e) => remember(e.target.closest("button, a[href]")), true);

  function sync() {
    const opened = layers.filter((el) => el.classList.contains("on"));
    // Stable sort preserves DOM stacking order within the same level.
    const next = opened.map((el) => ({ el, z: Number(getComputedStyle(el).zIndex) || 0 }))
      .sort((a, b) => a.z - b.z).at(-1)?.el ?? null;
    for (const layer of layers) {
      const active = layer === next;
      layer.inert = !active && layer.matches(".on");
      if (!active && layer.matches(".locations")) {
        layer.removeAttribute("role");
        layer.removeAttribute("aria-modal");
        layer.removeAttribute("aria-labelledby");
        layer.removeAttribute("tabindex");
      }
    }
    const previous = top;
    top = next;
    if (top) {
      if (!top.hasAttribute("role")) top.setAttribute("role", "dialog");
      const sharedWithHeader = top.matches(".sheet") && document.body.hasAttribute("data-sheet-navigation");
      top.setAttribute("aria-modal", String(!sharedWithHeader));
      top.tabIndex = -1;
      const title = top.querySelector("h2");
      if (title && !top.hasAttribute("aria-label")) {
        if (!title.id) title.id = top.id + "-heading";
        top.setAttribute("aria-labelledby", title.id);
      }
    }
    // The title bar stays in the keyboard scope of regular panels.
    // Resizing or updating the panel must not steal focus from the dashboard.
    if (!previous && !top) return;
    if (top === previous && top?.getAttribute("aria-modal") === "false") return;
    if (top?.contains(document.activeElement)) return;
    if (!top && document.activeElement !== document.body && !previous?.contains(document.activeElement)) return;
    const saved = last.get(top ?? document.body);
    // Prefer a dialog's safe action on each fresh opening, but restore the
    // trigger when coming back from a child (e.g. Logs over Offline).
    const back = previous && !opened.includes(previous);
    if (back && saved?.isConnected && visible(saved) && (!top || top.contains(saved))) {
      focus(saved);
      if (document.activeElement === saved) return;
    }
    if (!top) return;
    const preferred = top.querySelector("#logout-cancel, #count-cancel, #pw-input, #apps-search, #offline-retry, [data-close]");
    focus(preferred && visible(preferred) ? preferred : controls(top)[0] ?? top);
  }

  document.addEventListener("keydown", (e) => {
    if (document.querySelector("dialog[open]") || !top || top.getAttribute("aria-modal") === "false" || e.key !== "Tab" || e.altKey || e.ctrlKey || e.metaKey || e.defaultPrevented) return;
    const items = controls(top);
    const at = items.indexOf(document.activeElement);
    if (at >= 0 && (e.shiftKey ? at > 0 : at < items.length - 1)) return;
    e.preventDefault();
    (items.at(e.shiftKey ? -1 : 0) ?? top).focus();
  });
  const observer = new MutationObserver(sync);
  for (const layer of layers) observer.observe(layer, { attributes: true, attributeFilter: ["class"] });
  observer.observe(document.body, { attributes: true, attributeFilter: ["data-logs-over", "data-signin", "data-sheet-navigation"] });
  observer.observe(document.getElementById("onboard-box"), { childList: true });
  sync();
})();
