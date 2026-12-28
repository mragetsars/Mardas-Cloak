// Match Persian and Arabic keyboards with or without a space or ZWNJ.
const searchKey = (text) => text.toLowerCase().replace(/[يى]/g, "ی").replace(/ك/g, "ک").replace(/[\s\u200c]/g, "");

// Each menu owns its focus, trigger, keyboard navigation and item callbacks.
function createActionMenu(menu, trigger, { icon, esc }) {
  function popup(anchor, entries) {
    menu.innerHTML = entries.map(([text, glyph, , checked]) => `<button type="button">${icon(glyph)}<span>${esc(text)}</span>${checked ? icon("check") : ""}</button>`).join("");
    [...menu.children].forEach((el, i) => el.onclick = () => { menu.hidePopover(); entries[i][2](); });
    menu.showPopover();
    const r = anchor.getBoundingClientRect();
    const left = (anchor === trigger) !== (document.dir === "rtl") ? r.left : r.right - menu.offsetWidth;
    menu.style.left = Math.max(8, Math.min(innerWidth - menu.offsetWidth - 8, left)) + "px";
    menu.style.top = (r.bottom + 6 + menu.offsetHeight > innerHeight ? Math.max(8, r.top - menu.offsetHeight - 4) : r.bottom + 5) + "px";
    menu.firstElementChild.focus();
    trigger.setAttribute("aria-expanded", String(anchor === trigger));
    menu.ontoggle = () => { if (!menu.matches(":popover-open")) trigger.setAttribute("aria-expanded", "false"); };
  }
  menu.onkeydown = e => {
    if (!["ArrowDown", "ArrowUp"].includes(e.key)) return;
    e.preventDefault();
    const i = [...menu.children].indexOf(e.target);
    menu.children[(i + (e.key === "ArrowDown" ? 1 : -1) + menu.children.length) % menu.children.length].focus();
  };
  return popup;
}
