"use strict";

const icons = {
  logo: '<path d="M4 21V8l8-5 8 5v13M8 21V9l4 3 4-3v12M3 21h18"/>',
  home: '<path d="m3 11 9-7 9 7v8a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',
  hanger: '<path d="M9 8a3 3 0 1 1 5 2l-2 2 8 4a2 2 0 0 1-1 4H5a2 2 0 0 1-1-4l8-4"/>',
  studio: '<rect x="3.5" y="4" width="17" height="16" rx="3"/><path d="M7.5 15.5l3-4 3 3 2-2 2 3M8 8h.01"/>',
  shop: '<path d="M5 8h14l1.5 12h-17zM9 10V7a3 3 0 0 1 6 0v3"/>',
  profile: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="9.5" r="2.5"/><path d="M6 18c1-2.6 3-4 6-4s5 1.4 6 4"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  close: '<path d="m6 6 12 12M18 6 6 18"/>',
  search: '<circle cx="10.5" cy="10.5" r="5.5"/><path d="m15 15 4 4"/>',
  camera: '<path d="M4 7h3l2-3h6l2 3h3a1 1 0 0 1 1 1v11H3V8a1 1 0 0 1 1-1z"/><circle cx="12" cy="12.5" r="3"/>',
  image: '<rect x="3" y="4" width="18" height="16" rx="2"/><circle cx="8" cy="9" r="1"/><path d="m3 17 5-5 4 4 4-6 5 7"/>',
  sparkle: '<path d="m12 3 2.6 6.4L21 12l-6.4 2.6L12 21l-2.6-6.4L3 12l6.4-2.6L12 3Z"/>',
  heart: '<path d="M20 5.5a4.6 4.6 0 0 0-6.5 0L12 7l-1.5-1.5a4.6 4.6 0 0 0-6.5 6.5l8 8 8-8a4.6 4.6 0 0 0 0-6.5Z"/>',
  arrow: '<path d="M5 12h14m-6-6 6 6-6 6"/>',
  back: '<path d="m14 6-6 6 6 6"/>',
  check: '<path d="m5 12 4 4 10-10"/>',
  edit: '<path d="M4 16v4h4L20 8l-4-4L4 16ZM14 6l4 4"/>',
  undo: '<path d="m8 6-4 4 4 4M4 10h10a5 5 0 0 1 0 10h-3"/>',
  redo: '<path d="m16 6 4 4-4 4m4-4H10a5 5 0 0 0 0 10h3"/>',
};
const icon = name => `<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${icons[name]}</svg>`;
const esc = value => String(value ?? "").replace(/[&<>"']/g, ch => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[ch]);
const attr = value => `data-value="${esc(value)}"`;
const btn = (name, label, glyph, options = {}) => {
  const { css = "action", value, pressed, disabled, title } = options;
  return `<button type="button" class="${css}" data-act="${name}" ${value !== undefined ? attr(value) : ""}
      ${pressed !== undefined ? `aria-pressed="${Boolean(pressed)}"` : ""} ${disabled ? "disabled" : ""}
      ${title ? `aria-label="${esc(title)}" title="${esc(title)}"` : ""}>${glyph ? icon(glyph) : ""}${esc(label)}</button>`;
};
const pill = (name, label, value, pressed) => btn(name, label, "", { css: "chip", value, pressed });
const primary = (name, label, glyph, options = {}) => btn(name, label, glyph, { css: "action primary", ...options });
const round = (name, title, glyph, options = {}) => btn(name, "", glyph, { css: "circle", title, ...options });
const entry = (name, label, detail, glyph, value) =>
  `<button type="button" class="editorial-link" data-act="${name}" ${value === undefined ? "" : attr(value)}>
    <span class="tile-icon">${icon(glyph)}</span><span><strong>${esc(label)}</strong>${detail ? `<small>${esc(detail)}</small>` : ""}</span>${icon("arrow")}</button>`;
const heading = (title, extra = "") => `<div class="page-head"><h1>${esc(title)}</h1>${extra}</div>`;
const empty = (title, detail, action = "") => `<div class="empty">${icon("hanger")}<h2>${esc(title)}</h2><p>${esc(detail)}</p>${action}</div>`;
const search = (label, id, value = "") => `<label class="search">${icon("search")}<input type="search" id="${id}" aria-label="${esc(label)}" placeholder="${esc(label)}" value="${esc(value)}" autocomplete="off"></label>`;
const safePhoto = source => /^pieces\/[a-z]+\.webp$|^data:image\/(?:jpeg|png|webp);base64,[\w+/=]+$/.test(source || "") ? source : "";
const photo = (piece, alt = false) => {
  const source = safePhoto(piece?.photo);
  return source ? `<img alt="${alt ? esc(piece.name) : ""}" draggable="false" class="${source.startsWith("pieces/") ? "sample" : "user-photo"}" src="${source}">` : `<span class="garment-placeholder">${icon("hanger")}</span>`;
};
function look(pieces) {
  const available = pieces.filter(Boolean);
  return `<div class="look" data-count="${available.length}">${available.map(piece => `<span class="look-piece">${photo(piece)}</span>`).join("")}</div>`;
}
const fields = (options, selected) => Object.entries(options).map(([id, label]) => `<option value="${esc(id)}" ${id === selected ? "selected" : ""}>${esc(label)}</option>`).join("");
const select = (name, label, options, selected) => `<label class="field">${esc(label)}<select name="${name}">${fields(options, selected)}</select></label>`;

function productCard(action, id, name, detail, image, selected) {
  return `<button type="button" class="product" data-act="${action}" ${attr(id)} ${selected == null ? "" : `aria-pressed="${selected}"`}>
    <span class="product-image">${image}${selected ? `<span class="selected-mark">${icon("check")}</span>` : ""}</span>
    <span><strong>${esc(name)}</strong>${detail == null ? "" : `<small>${esc(detail)}</small>`}</span>
  </button>`;
}

function product(piece, action, selected) {
  return productCard(action, piece.id, piece.name, piece.brand || colors[piece.color], photo(piece), selected);
}

function cardGrid(items, card, variant = "") {
  return `<div class="grid${variant ? " " + variant : ""}">${items.map(card).join("")}</div>`;
}

function productGrid(pieces, action, selected) {
  return cardGrid(pieces, piece => product(piece, action, selected?.has(piece.id)));
}

function dialogContent(title, body) {
  return `<div class="dialog-head"><h2 id="sheet-title">${esc(title)}</h2>${round("dismiss", "Close", "close")}</div>
    <p class="error" role="alert" hidden></p>${body}`;
}

function panelPhoto(piece, alt = false) {
  return `<div class="panel-photo">${photo(piece, alt)}</div>`;
}

function progressBar(label, current, total) {
  return `<div class="steps" role="progressbar" aria-label="${esc(label)}" aria-valuemin="0" aria-valuemax="${total}" aria-valuenow="${current}"><span style="width:${100 * current / total}%"></span></div>`;
}
