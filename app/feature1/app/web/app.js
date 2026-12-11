"use strict";

const $ = selector => document.querySelector(selector);
const main = $("#main");
const sheet = $("#sheet");
const native = window.webkit?.messageHandlers?.wardrobe;
const hasStylist = Boolean(native || globalThis.LanguageModel);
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
const newId = () => globalThis.crypto?.randomUUID?.() || Date.now().toString(36) + Math.random().toString(36).slice(2);
const clean = (value, length) => String(value ?? "").trim().replace(/\s+/g, " ").slice(0, length);
const item = id => state.pieces.find(piece => piece.id === String(id)) || catalog.find(piece => piece.id === String(id));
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
const validOption = (value, options, fallback) => Object.hasOwn(options, value) ? value : fallback;
const fields = (options, selected) => Object.entries(options).map(([id, label]) => `<option value="${esc(id)}" ${id === selected ? "selected" : ""}>${esc(label)}</option>`).join("");
const select = (name, label, options, selected) => `<label class="field">${esc(label)}<select name="${name}">${fields(options, selected)}</select></label>`;
const freshProfile = () => ({ styles: [], brands: [], occasions: [], votes: {}, complete: false });
let state = { pieces: structuredClone(catalog), outfits: [], checks: [], folders: [], profile: freshProfile() };
let saveQueue = Promise.resolve();
let savingCount = 0;
let page = "today";
let wardrobeTab = "pieces";
let category = "All";
let shopCategory = "All";
let query = "";
let shopQuery = "";
let dailyIndex = 0;
let pickerQuery = "";
let pickerCategory = "All";
let pickerSelected = new Set();
let pickerSwap = false;
let wardrobeSelected;
let favoriteFilter = false;
let occasionQuery = "";
let basicsQuery = "";
let setupStep = 0;
let setupProfile;
let setupIndex = 0;
let setupBasics = new Set();
let brandQuery = "";
let draft;
let drag;
let nudge;
let ideaRequest = { occasion: "Everyday", weather: "Cool", pin: "" };
let ideas = [];
let ideaIndex = 0;
let sheetType = "";
let photoDraft;
let photoQueue = [];
let photoSide;
let cropDraft;
let pieceSide = "front";
let photoPurpose = "closet";
let cameraStream;
let cameraRequest = 0;
let loadingImage = 0;
let statusTimer;
let dateLabel = new Intl.DateTimeFormat(undefined, { weekday: "long", month: "short", day: "numeric" }).format(new Date());

function database() {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open("Fitting Room", 1);
    request.onupgradeneeded = () => request.result.createObjectStore("wardrobe");
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

async function browserStore(key, value) {
  const db = await database();
  try {
    return await new Promise((resolve, reject) => {
      const tx = db.transaction("wardrobe", value === undefined ? "readonly" : "readwrite");
      const store = tx.objectStore("wardrobe");
      const request = value === undefined ? store.get(key) : store.put(value, key);
      tx.oncomplete = () => resolve(request.result);
      tx.onerror = tx.onabort = () => reject(tx.error);
    });
  } finally {
    db.close();
  }
}

function normalize(saved) {
  if (!Array.isArray(saved?.pieces)) return state;
  return {
    pieces: saved.pieces.filter(piece => piece && piece.id != null).map(piece => ({
      ...piece, id: String(piece.id), photo: safePhoto(piece.photo),
      original: safePhoto(piece.original), backPhoto: safePhoto(piece.backPhoto),
      conditions: Array.isArray(piece.conditions) ? piece.conditions.filter(value => conditions.includes(value)) : [],
      name: clean(piece.name, 60), category: validOption(piece.category, categories, "Top"),
      color: validOption(piece.color, colors, "Chalk"), occasion: validOption(piece.occasion, occasions, "Everyday"),
      tags: Array.isArray(piece.tags) ? piece.tags.filter(tag => Object.hasOwn(styles, tag)) : [],
    })),
    outfits: (Array.isArray(saved.outfits) ? saved.outfits : []).filter(outfit => Array.isArray(outfit.layout)).map(outfit => ({
      ...outfit, id: String(outfit.id), name: clean(outfit.name, 60),
      occasion: validOption(outfit.occasion, occasions, "Everyday"),
      layout: outfit.layout.filter(slot => slot && (slot.id ?? slot.piece) != null).slice(0, 14).map(slot => keepInside({
        id: String(slot.id ?? slot.piece), x: slot.x, y: slot.y, w: slot.w ?? slot.width, h: slot.h ?? slot.height,
      })),
    })),
    checks: Array.isArray(saved.checks) ? saved.checks : [], folders: Array.isArray(saved.folders) ? saved.folders : [],
    profile: {
      styles: Array.isArray(saved.profile?.styles) ? saved.profile.styles.filter(style => Object.hasOwn(styles, style)) : [],
      brands: Array.isArray(saved.profile?.brands) ? saved.profile.brands.map(brand => clean(brand, 40)).filter(Boolean) : [],
      occasions: Array.isArray(saved.profile?.occasions) ? saved.profile.occasions.filter(occasion => Object.hasOwn(occasions, occasion)) : [],
      votes: saved.profile?.votes && typeof saved.profile.votes === "object" ? saved.profile.votes : {},
      complete: saved.profile?.complete === true,
    },
  };
}

let canSave = true;
async function change(update, message) {
  if (!canSave) {
    announce("Your wardrobe could not be opened. Reload before making changes.");
    return false;
  }
  ++savingCount;
  const work = saveQueue.then(async () => {
    const next = structuredClone(state);
    update(next);
    if (native) {
      await native.postMessage({ kind: "save", state: next });
    } else {
      await browserStore("state", next);
    }
    state = next;
    if (message) announce(message);
    return true;
  });
  saveQueue = work.catch(() => false);
  try {
    return await work;
  } catch {
    if (sheet.open && $(".error")) {
      $(".error").hidden = false;
      $(".error").textContent = "Couldn’t save your changes. Check available space and try again.";
    } else {
      announce("Couldn’t save your changes. Check available space and try again.");
    }
    return false;
  } finally {
    --savingCount;
  }
}

function announce(message) {
  const status = $("#status");
  status.textContent = message;
  clearTimeout(statusTimer);
  statusTimer = setTimeout(() => { status.textContent = ""; }, 4600);
}

function render() {
  finishNudge();
  const views = { today: todayView, wardrobe: wardrobeView, studio: studioView, shop: shopView, setup: setupView };
  $("#header").innerHTML = page === "setup"
    ? `${round("setup-back", setupStep === 0 ? "Close style profile" : "Previous step", "back")}<span class="wordmark">Style profile</span><span class="date">${setupStep + 1} / 4</span>`
    : `<span class="wordmark">${icon("logo")} Fitting Room</span>${round("setup", "Style profile", "profile")}`;
  $("#nav").hidden = page === "setup";
  $("#nav").innerHTML = [["today", "Today", "home"], ["wardrobe", "Wardrobe", "hanger"], ["studio", "Studio", "studio"], ["shop", "Shop", "shop"]]
    .map(([key, label, glyph]) => `<button type="button" class="nav-tab" data-act="navigate" ${attr(key)} ${key === page ? 'aria-current="page"' : ""}>
      <span class="nav-icon">${icon(glyph)}</span>${label}</button>`).join("")
    + round("quick", "Quick actions", "plus", { css: "circle primary" });
  main.innerHTML = views[page]();
}

function go(next) {
  if (sheet.open) sheet.close();
  page = next;
  render();
  window.scrollTo(0, 0);
}

function todayView() {
  const occasion = state.profile.occasions[0] || "Everyday";
  const { pieces, count } = dailyChoices(occasion);
  const isSample = pieces.length && pieces.every(piece => piece.sample);
  const title = dailyTitle(pieces, occasion);
  const saved = state.outfits.some(outfit => sameIds(outfit.layout, pieces.map(piece => piece.id)));
  const isOutfit = pieces.length >= 2;
  return heading("Today", `<span class="date">${esc(dateLabel)}</span>`) + `<div class="today-grid">
    ${isOutfit ? `<section class="outfit-feature" aria-label="Today’s outfit">
      <div class="feature-image">${look(pieces)}
        ${round("favorite-look", saved ? "Remove saved outfit" : "Save outfit", "heart", { pressed: saved })}
      </div>
      <div class="feature-info"><h2>${esc(title)}</h2><p>${isSample ? "Sample outfit" : occasions[occasion]} · ${pieces.length} pieces</p>
        <div class="button-row">${primary("today-look", "Open in Studio", "arrow")}${btn("daily-next", "Generate more", "sparkle", { css: "bare", disabled: count < 2 })}</div>
      </div>
    </section>` : `<section class="feature-callout"><h2>Build your daily look</h2><p>Add a few pieces you wear often to get ideas from your wardrobe.</p>${primary("add", "Add clothes", "camera")}</section>`}
    <section class="tools-column" aria-label="Style tools">
      ${entry("add", "Add clothes", "Take a photo or pick one from your library", "camera")}
      ${entry("capture", "Rate my look", "Get feedback from a photo", "image", "check")}
      ${entry("setup", state.profile.complete ? "Edit style profile" : "Find your style", state.profile.complete ? "Your styles, brands, and preferences" : "Choose the looks you’d actually wear", "sparkle")}
      ${entry("new-board", "Make an outfit", "", "studio")}
    </section></div>`;
}

function sameIds(layout, ids) {
  return layout.length === ids.length && ids.every(id => layout.some(slot => slot.id === id));
}

function product(piece, action, selected) {
  return `<button type="button" class="product" data-act="${action}" ${attr(piece.id)} ${selected == null ? "" : `aria-pressed="${selected}"`}>
    <span class="product-image">${photo(piece)}${selected ? `<span class="selected-mark">${icon("check")}</span>` : ""}</span>
    <span><strong>${esc(piece.name)}</strong><small>${esc(piece.brand || colors[piece.color])}</small></span>
  </button>`;
}

function categoryFilters(action, current) {
  return `<div class="chips scroll" aria-label="Categories">
    ${[["All", "All"], ...Object.entries(categories)].map(([key, label]) => pill(action, label, key, current === key)).join("")}
  </div>`;
}

function collectionGrid() {
  const term = query.trim().toLowerCase();
  const matching = state.pieces.filter(piece => (category === "All" || piece.category === category)
    && (!favoriteFilter || piece.favorite) && matchesPiece(piece, term));
  if (!matching.length) return empty(state.pieces.length ? "No matching pieces" : "Your wardrobe starts here",
    state.pieces.length ? "Try another name or category." : "Take a photo of something you wear often.", state.pieces.length ? "" : primary("add", "Add clothes", "camera"));
  return `<div class="list-meta"><span>${matching.length} pieces</span>${btn("wardrobe-select", wardrobeSelected ? "Done" : "Select", "check", { css: "bare" })}</div>
    <div class="grid">${matching.map(piece => wardrobeSelected ? product(piece, "wardrobe-toggle", wardrobeSelected.has(piece.id))
      : product(piece, "piece")).join("")}</div>
    ${wardrobeSelected ? primary("wardrobe-remove", `Remove selected (${wardrobeSelected.size})`, "", { disabled: !wardrobeSelected.size, css: "action primary block" }) : ""}`;
}

function wardrobeView() {
  const names = { pieces: "Pieces", outfits: "Outfits", checks: "Looks" };
  return heading("Wardrobe", round("add", "Add clothes", "plus", { css: "circle primary" }))
    + `<div class="tabs" aria-label="Wardrobe sections">${Object.keys(names).map(key =>
      `<button type="button" data-act="wardrobe-tab" ${attr(key)} aria-pressed="${key === wardrobeTab}">${names[key]} <small>${state[key].length}</small></button>`).join("")}</div>`
    + (wardrobeTab === "pieces" ? (state.pieces.length
      ? `<div class="filter-row">${search("Search your wardrobe", "wardrobe-search", query)}
        ${round("filter-favorites", "Show favorites", "heart", { pressed: favoriteFilter })}</div>` + categoryFilters("category", category) : "") + `<div id="collection" style="margin-top:12px">${collectionGrid()}</div>`
    : wardrobeTab === "outfits" ? (state.outfits.length
      ? `<div class="grid outfit-list">${state.outfits.map(outfit => `<button type="button" class="product" data-act="outfit" ${attr(outfit.id)}>
        <span class="product-image">${look(outfit.layout.map(slot => item(slot.id)))}</span><span><strong>${esc(outfit.name)}</strong><small>${occasions[outfit.occasion]}</small></span></button>`).join("")}</div>`
      : empty("No saved outfits yet", "Save a look from Today or build one in Studio.", primary("new-board", "Make an outfit", "studio")))
    : (state.checks.length ? `<div class="grid outfit-list">${state.checks.map(check => `<button type="button" class="product" data-act="saved-check" ${attr(check.id)}>
        <span class="product-image">${photo({ photo: check.photo })}</span><span><strong>${esc(check.name)}</strong></span></button>`).join("")}</div>`
      : empty("No outfit checks yet", "Take a photo to get feedback on a look.", primary("capture", "Check an outfit", "camera", { value: "check" }))));
}

function studioView() {
  if (draft) return boardView();
  const example = [0, 1, 2, 3].map(index => catalog[index]);
  return heading("Studio") + `<div class="sheet-panel studio-hero"><div><h2>Check what you’re wearing</h2>
    <p>Take a full-length photo for styling feedback.</p>${btn("capture", "Take a photo", "camera", { value: "check" })}</div>
    <div class="shot">${look(example)}</div></div>
    <div class="sheet-panel"><h2>Make an outfit</h2><p>Lay out your own pieces or let the stylist suggest a look.</p><div class="button-row">
      ${primary("ideas", "AI ideas", "sparkle")}${btn("start-picker", "Pick pieces", "plus")}</div></div>`;
}

function boardView() {
  const active = draft.layout.find(slot => slot.id === draft.selected);
  return heading("Studio", round("close-board", "Close outfit board", "close")) + `<div class="stack">
    <div class="field-grid"><label class="field">Outfit name<input id="outfit-name" maxlength="60" value="${esc(draft.name)}" placeholder="My outfit"></label>
    <div class="field">Occasion${btn("choose-occasion", occasions[draft.occasion] || "Pick an occasion", "sparkle", { value: "board" })}</div></div>
    <div class="board-toolbar">
      ${btn("undo", "", "undo", { title: "Undo", disabled: !draft.undo.length })}
      ${btn("redo", "", "redo", { title: "Redo", disabled: !draft.redo.length })}
      ${btn("arrange", "Arrange", "", { disabled: !draft.layout.length })}
      ${primary("save-outfit", "Save", "", { disabled: !draft.layout.length })}</div>
    <div id="board" class="board" aria-label="Outfit canvas">${draft.layout.map(slot => {
      const piece = item(slot.id);
      return piece ? `<button type="button" class="slot" aria-label="${esc(piece.name)}" aria-pressed="${draft.selected === slot.id}" ${attr(slot.id)}
         style="left:${slot.x}%;top:${slot.y}%;width:${slot.w}%;height:${slot.h}%">${photo(piece)}</button>` : "";
    }).join("") || `<div class="board-empty">${round("picker", "Add your first pieces", "plus", { css: "circle primary" })}<p>Tap to add your first pieces</p></div>`}</div>
    <div class="board-tools">${btn("picker", "Add pieces", "plus")}${btn("ideas", "Outfit ideas", "sparkle")}</div>
    ${active ? `<div class="button-row" aria-label="Selected piece">
      ${btn("resize", "Smaller", "", { value: ".9" })}${btn("resize", "Larger", "", { value: "1.1" })}
      ${btn("swap", "Swap", "")}${btn("remove-slot", "Remove", "")}</div>` : ""}
    ${draft.savedId ? btn("delete-outfit", "Delete outfit", "", { css: "bare" }) : ""}
  </div>`;
}

function shopResults() {
  const term = shopQuery.toLowerCase().trim();
  const results = catalog.filter(piece => (shopCategory === "All" || piece.category === shopCategory)
      && matchesPiece(piece, term));
  return results.length ? `<div class="grid">${results.map(piece => product(piece, "shop-piece")).join("")}</div>`
    : empty("No matching pieces", "Try another name or category.");
}

function shopView() {
  return heading("Shop") + search("Search for a piece", "shop-search", shopQuery)
    + `<div class="shop-tools">${entry("capture", "Should I buy this?", "Check it against your wardrobe", "camera", "buy")}
    ${entry("capture", "Find it from a photo", "Match a photo to the sample collection", "search", "find")}</div>
    <h2 class="section-title">Missing from your wardrobe</h2>
    ${entry("missing", "Find what’s missing", "", "sparkle")}`
    + "<h2 class='section-title'>Picked for you · Sample catalog</h2>" + categoryFilters("shop-category", shopCategory)
    + `<div id="shop-results" style="margin-top:12px">${shopResults()}</div>`;
}

function setupView() {
  const labels = ["What styles do you like?", "Which brands do you wear?", "Would you wear this?", "Select your basics"];
  const details = ["Pick a few styles you’d like to see in your outfit ideas.", "Pick any favorites. You can change them any time.",
    "Your answers help rank future outfit ideas.", "Add pieces you already own, or use your own photos later."];
  const current = tasteLooks[setupIndex];
  let content;
  switch (setupStep) {
    case 0:
      content = `<div class="style-options">${Object.entries(styles).map(([key, description]) =>
        `<button type="button" class="style-option" data-act="style" ${attr(key)} aria-pressed="${setupProfile.styles.includes(key)}"><strong>${esc(key)}</strong><small>${esc(description)}</small></button>`).join("")}</div>
        <h2 class="section-title">Dress for</h2><div class="chips">${Object.entries(occasions).map(([key, label]) =>
          pill("occasion", label, key, setupProfile.occasions.includes(key))).join("")}</div>`;
      break;
    case 1:
      content = search("Search brands", "brand-search", brandQuery) + `<div id="brands" class="brand-results">${brandOptions()}</div>`;
      break;
    case 2:
      content = `<p class="date" style="text-align:left;margin-bottom:8px">${setupIndex + 1} of ${tasteLooks.length}</p>
        <figure class="swipe-card">${look(current.ids.map(item))}<figcaption>${esc(current.name)}</figcaption></figure>
        <div class="swipe-actions">${btn("vote", "Pass", "close", { value: -1 })}${primary("vote", "I’d wear it", "check", { value: 1 })}</div>`;
      break;
    case 3:
      content = search("Search basics", "basics-search", basicsQuery) + `<div class="grid" id="basics-results">${basicsResults()}</div>`;
      break;
  }
  return `<div class="setup"><div class="steps" role="progressbar" aria-label="Style profile progress" aria-valuemin="0" aria-valuemax="4" aria-valuenow="${setupStep + 1}"><span style="width:${(setupStep + 1) * 25}%"></span></div>
    <h1>${labels[setupStep]}</h1><p>${details[setupStep]}</p>
    <div class="setup-body">${content}</div>
    ${setupStep === 2 ? btn("setup-next", "Continue to basics", "", { css: "bare" })
      : primary("setup-next", setupStep === 3 ? "Save style profile" : "Continue", "", { css: "action primary block" })}
    ${setupStep < 2 ? btn("setup-next", "Skip for now", "", { css: "bare" }) : ""}
  </div>`;
}

function brandOptions() {
  const term = brandQuery.trim().toLowerCase();
  const choices = [...new Set([...brands, ...setupProfile.brands])].filter(brand => brand.toLowerCase().includes(term));
  if (!choices.length && term) return btn("brand", `Add ${clean(brandQuery, 40)}`, "plus", { value: clean(brandQuery, 40) });
  return `<div class="chips">${choices.map(brand => pill("brand", brand, brand, setupProfile.brands.includes(brand))).join("")}</div>`;
}

function show(type, title, content) {
  sheetType = type;
  sheet.innerHTML = `<div class="dialog-head"><h2 id="sheet-title">${esc(title)}</h2>${round("dismiss", "Close", "close")}</div>
    <p class="error" role="alert" hidden></p>${content}`;
  if (!sheet.open) sheet.showModal();
  sheet.scrollTop = 0;
}

function sheetError(message) {
  $(".error").textContent = message;
  $(".error").hidden = false;
}

function photoChoice(purpose) {
  photoPurpose = purpose;
  photoDraft = undefined;
  photoQueue = [];
  photoSide = undefined;
  const titles = { closet: "Add clothes", check: "Rate my look", find: "Find similar pieces", buy: "Should I buy this?" };
  const descriptions = {
    closet: "Lay out one piece at a time so it’s easy to see.",
    check: "Use a full-length photo in good light.",
    find: "Use a photo of the piece you want to match.",
    buy: "Choose a photo of the piece you’re considering.",
  };
  show("photo-choice", titles[purpose], `<div class="stack"><p>${descriptions[purpose]}</p>
    ${primary("camera", purpose === "closet" ? "Scan your clothes" : "Take a photo", "camera")}
    ${btn("library", purpose === "closet" ? "Choose photos" : "Choose a photo", "image")}
    ${purpose === "closet" ? btn("browse-catalog", "Browse catalog", "hanger") : ""}
    ${purpose === "closet" ? btn("manual", "Add without a photo", "", { css: "bare" }) : ""}
    <input id="library" type="file" accept="image/*" ${purpose === "closet" ? "multiple" : ""} hidden>
    <input id="capture" type="file" accept="image/*" capture="environment" hidden>
  </div>`);
}

function stopCamera() {
  ++cameraRequest;
  cameraStream?.getTracks().forEach(track => track.stop());
  cameraStream = undefined;
}

async function startCamera() {
  if (!native && /Android|iPhone|iPad|iPod/i.test(navigator.userAgent)) {
    $("#capture").click();
    return;
  }
  if (!navigator.mediaDevices?.getUserMedia) {
    $("#capture").click();
    return;
  }
  const request = ++cameraRequest;
  show("camera", "Take a photo", `<div class="stack">
    <video autoplay playsinline muted aria-label="Camera preview"></video>
    <p id="camera-status">Starting camera…</p>
    ${primary("snap", "Capture", "camera", { disabled: true })}
    ${btn("capture", "Choose another source", "image", { value: photoPurpose })}
  </div>`);
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: "environment" } }, audio: false });
    if (request !== cameraRequest || !sheet.open || sheetType !== "camera") {
      stream.getTracks().forEach(track => track.stop());
      return;
    }
    cameraStream = stream;
    const video = $("video");
    video.srcObject = stream;
    await video.play();
    if (request !== cameraRequest) return;
    $("#camera-status").hidden = true;
    $("[data-act=snap]").disabled = false;
  } catch {
    if (request !== cameraRequest) return;
    photoChoice(photoPurpose);
    sheetError("Camera unavailable. Allow camera access or choose a photo.");
  }
}

async function decodePhoto(file) {
  const url = URL.createObjectURL(file);
  try {
    const image = new Image();
    image.src = url;
    await image.decode();
    return image;
  } finally {
    URL.revokeObjectURL(url);
  }
}

function photoSource(canvas) {
  return canvas.toDataURL("image/jpeg", .85);
}

function photoCanvas(image) {
  const width = image.videoWidth || image.naturalWidth;
  const height = image.videoHeight || image.naturalHeight;
  if (!width || !height) throw new Error("Photo had no dimensions");
  const scale = Math.min(1, 900 / Math.max(width, height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.max(1, Math.round(width * scale));
  canvas.height = Math.max(1, Math.round(height * scale));
  canvas.getContext("2d").drawImage(image, 0, 0, canvas.width, canvas.height);
  return canvas;
}

async function loadPhotoData(data) {
  const image = new Image();
  image.src = data;
  await image.decode();
  return image;
}

async function inspectPhoto(photo, options) {
  if (!native) return null;
  let timeout;
  try {
    return await Promise.race([
      native.postMessage({ kind: "analyze", photo, ...options }),
      new Promise(resolve => { timeout = setTimeout(() => resolve(null), 6500); }),
    ]);
  } catch {
    return null;
  } finally {
    clearTimeout(timeout);
  }
}

async function analyze(canvas, filename, isolate, autoCrop = false) {
  const original = photoSource(canvas);
  const analysis = await inspectPhoto(original, { isolate });
  const cutout = safePhoto(analysis?.cutout) || "";
  const trimmed = !cutout && autoCrop ? autoCropGarment(canvas) : null;
  const color = colorFromImage(cutout ? photoCanvas(await loadPhotoData(cutout)) : trimmed || canvas);
  const labels = analysis?.labels || [];
  const category = classifyCategory(filename) || classifyCategory(labels.join(" "));
  const brand = detectBrand([...(analysis?.text || []), filename], state.profile.brands);
  return { photo: cutout || (trimmed ? photoSource(trimmed) : original),
    original: cutout || trimmed ? original : "", color, category, brand, labels,
    ...(!isolate && photoPurpose === "check" ? { contrast: photoContrast(canvas) } : {}) };
}

function suggestedName(color, category) {
  return category ? `${colors[color]} ${{ Top: "top", Bottom: "bottoms", Layer: "jacket", Shoes: "shoes", Hat: "hat", Accessory: "accessory" }[category]}` : "";
}

async function usePhoto(source, filename) {
  const request = ++loadingImage;
  const purpose = photoPurpose;
  const side = photoSide;
  const piece = photoDraft;
  show("loading-photo", "Reading photo", '<p role="status">Preparing your photo…</p>');
  try {
    const canvas = photoCanvas(source instanceof Blob ? await decodePhoto(source) : source);
    stopCamera();
    if (!sheet.open || request !== loadingImage) return;
    const value = await analyze(canvas, filename, purpose !== "check", purpose === "closet");
    if (!sheet.open || request !== loadingImage) return;
    if (side) {
      photoSide = undefined;
      pieceForm(side === "back" ? { ...piece, backPhoto: value.photo }
        : { ...piece, ...value, brand: piece.brand || value.brand, category: piece.category || value.category,
            color: piece.color || value.color, name: piece.name || suggestedName(value.color, value.category) });
    } else if (purpose === "closet") {
      pieceForm({ ...value, name: suggestedName(value.color, value.category) });
    } else if (purpose === "check") {
      checkPhoto(value);
    } else if (purpose === "buy") {
      showPurchase(value);
    } else {
      findPhoto(value);
    }
  } catch {
    if (!sheet.open || request !== loadingImage) return;
    stopCamera();
    if (side) {
      photoSide = undefined;
      pieceForm(piece);
    } else if (photoQueue.length) {
      show("photo-error", "Couldn’t read photo", primary("next-photo", "Review next photo", "arrow"));
    } else {
      photoChoice(purpose);
    }
    sheetError("Try a JPG, PNG, or another image.");
  }
}

function nextPhoto() {
  const file = photoQueue.shift();
  if (file) return usePhoto(file, file.name);
  wardrobeTab = "pieces";
  query = "";
  category = "All";
  go("wardrobe");
}

function pieceFields(form) {
  const data = new FormData(form);
  return {
    name: clean(data.get("name"), 60), category: data.get("category"), color: data.get("color"),
    brand: clean(data.get("brand"), 40), occasion: data.get("occasion"),
    material: clean(data.get("material"), 40), description: clean(data.get("description"), 600),
    conditions: data.getAll("conditions"), patterned: data.has("patterned"), printed: data.has("printed"),
  };
}

const conditions = ["Cold", "Cool", "Warm", "Hot", "Sunny", "Cloudy", "Rainy", "Snowy", "Windy"];

function pieceForm(piece = {}) {
  photoDraft = piece;
  show("piece-form", piece.id ? "Edit piece" : "Review your piece", `<form id="piece-form" class="stack">
    ${piece.photo ? `<div class="panel-photo">${photo(piece, true)}</div>` : ""}
    <div class="button-row">${btn("piece-upload", piece.photo ? "Replace front" : "Add photo", "image", { value: "front" })}
      ${piece.photo ? btn("crop", "Crop photo", "edit") : ""}
      ${btn("piece-upload", piece.backPhoto ? "Replace back" : "Add back", "image", { value: "back" })}
      ${native ? btn("piece-upload", "Read brand label", "search", { value: "label" }) : ""}</div>
    <input id="piece-upload" type="file" accept="image/*" hidden>
    <label class="field">Name<input name="name" required maxlength="60" value="${esc(piece.name)}" placeholder="e.g. Blue linen shirt"></label>
    <div class="field-grid">${select("category", "Category", { "": "Choose a category", ...categories }, piece.category || "")}
    ${select("color", "Color", colors, piece.color || "Chalk")}</div>
    <div class="field-grid"><label class="field">Brand<input name="brand" maxlength="40" value="${esc(piece.brand)}" list="favorite-brands">
       <datalist id="favorite-brands">${[...new Set([...state.profile.brands, ...brands])].map(brand => `<option value="${esc(brand)}"></option>`).join("")}</datalist>
    </label>
    <label class="field">Material<input name="material" maxlength="40" value="${esc(piece.material)}"></label></div>
    ${select("occasion", "Occasion", occasions, piece.occasion || "Everyday")}
    <fieldset class="piece-conditions"><legend>Best worn in</legend>${conditions.map(value =>
      `<label><input type="checkbox" name="conditions" value="${value}" ${piece.conditions?.includes(value) ? "checked" : ""}>${value}</label>`).join("")}</fieldset>
    <div class="button-row"><label><input type="checkbox" name="patterned" ${piece.patterned ? "checked" : ""}> Patterned</label>
    <label><input type="checkbox" name="printed" ${piece.printed ? "checked" : ""}> Has a print</label></div>
    <label class="field">Description<textarea name="description" rows="3" maxlength="600">${esc(piece.description)}</textarea></label>
    <button class="action primary" type="submit">${piece.id ? "Save changes" : "Add to wardrobe"}</button>
    ${photoQueue.length ? btn("next-photo", `Skip photo · ${photoQueue.length} left`, "", { css: "bare" }) : ""}
  </form>`);
}

function cropView() {
  const source = safePhoto(photoDraft.original || photoDraft.photo);
  cropDraft = { source, edges: { left: 0, top: 0, right: 0, bottom: 0 } };
  show("crop", "Crop photo", `<div class="stack">
    <div class="crop-preview"><img src="${source}" alt="Original photo"><div id="crop-box" aria-hidden="true"></div></div>
    <div class="field-grid">${Object.keys(cropDraft.edges).map(edge => `<label class="field crop-edge">Trim ${edge}
      <input type="range" data-crop-edge="${edge}" min="0" max="85" value="0"></label>`).join("")}</div>
    ${primary("apply-crop", "Apply crop", "check")}
    ${native ? btn("apply-cutout", "Remove background inside crop", "sparkle") : ""}
    ${btn("cancel-crop", "Back", "back")}
    </div>`);
}

async function applyCrop(isolate) {
  const request = ++loadingImage;
  const {source, edges} = cropDraft;
  const piece = photoDraft;
  show("loading-photo", "Cropping photo", '<p role="status">Preparing your photo…</p>');
  try {
    const image = await loadPhotoData(source);
    const {naturalWidth: width, naturalHeight: height} = image;
    const cropped = cropImage(image, width, height, [
      edges.left / 100, edges.top / 100, 1 - edges.right / 100, 1 - edges.bottom / 100,
    ]);
    const value = await analyze(cropped, "", isolate);
    if (!sheet.open || request !== loadingImage) return;
    pieceForm({ ...piece, ...value, original: source, brand: piece.brand || value.brand, category: piece.category || value.category,
      name: piece.name || suggestedName(value.color, value.category), color: piece.color || value.color });
    if (isolate && !value.original) sheetError("Couldn’t isolate the piece. Your crop is ready.");
  } catch {
    if (!sheet.open || request !== loadingImage) return;
    pieceForm(piece);
    sheetError("Couldn’t crop this photo. Try again.");
  }
}

async function readLabel(file) {
  const request = ++loadingImage;
  const piece = photoDraft;
  show("loading-photo", "Reading label", '<p role="status">Looking for the brand…</p>');
  let brand;
  try {
    const canvas = photoCanvas(await decodePhoto(file));
    const result = await inspectPhoto(photoSource(canvas), { labelOnly: true });
    brand = detectBrand(result?.text || [], state.profile.brands);
  } catch {
    // Keep the current brand when the label is unreadable.
  }
  if (!sheet.open || request !== loadingImage) return;
  pieceForm({ ...piece, brand: brand || piece.brand });
  if (!brand) sheetError("Brand unclear. Try a closer photo or enter the brand.");
}

function pieceDetail(piece, shop = false, side = "front") {
  if (!piece) return;
  pieceSide = side;
  const details = [["Category", categories[piece.category]], ["Color", colors[piece.color]], ["Material", piece.material], ["Brand", piece.brand]]
    .filter(([, value]) => value).map(([label, value]) => `<div><dt>${label}</dt><dd>${esc(value)}</dd></div>`).join("");
  show("piece-detail", piece.name, `<div class="stack">
    <div class="panel-photo">${side === "back" && !piece.backPhoto ? '<p>No back photo yet.</p>'
      : photo(side === "back" ? { ...piece, photo: piece.backPhoto } : piece, true)}</div>
    ${shop ? "" : `<div class="chips">${pill("piece-front", "Front", piece.id, side === "front")}
      ${pill("piece-back", "Back", piece.id, side === "back")}</div>`}
    <dl class="piece-details">${details}</dl>
    ${piece.conditions?.length ? `<p><strong>Best worn in</strong><br>${esc(piece.conditions.join(", "))}</p>` : ""}
    ${piece.patterned || piece.printed ? `<p>${[piece.patterned && "Patterned", piece.printed && "Has a print"].filter(Boolean).join(" · ")}</p>` : ""}
    ${piece.description ? `<p>${esc(piece.description)}</p>` : ""}
    ${shop ? primary("add-sample", "Add to my wardrobe", "plus", { value: piece.id })
      : `<div class="button-row">${primary("style-piece", "Style this piece", "sparkle", { value: piece.id })}
        ${btn("favorite-piece", piece.favorite ? "Unfavorite" : "Favorite", "heart", { value: piece.id })}</div>
        <div class="button-row">${btn("edit-piece", "Edit piece", "edit", { value: piece.id })}${btn("confirm-remove-piece", "Remove", "", { value: piece.id })}</div>`}
  </div>`);
}

function checkPhoto(value) {
  const color = colors[value.color].toLowerCase();
  const contrast = value.contrast;
  const score = contrast >= 85 ? 8 : contrast >= 45 ? 7 : 6;
  const recognized = value.category ? `The photo suggests ${categories[value.category].toLowerCase()} with a ${color} tone.`
    : `The center of the photo has a ${color} tone.`;
  const advice = contrast < 45 ? "Try a piece in a lighter or darker shade for more contrast."
    : "Repeat the main color in a small accessory to tie the look together.";
  photoDraft = { ...value, name: "Outfit check", score, summary: recognized + " " + advice };
  showCheck(photoDraft, false);
}

function showCheck(value, saved) {
  show("check-result", "Outfit check", `<div class="stack"><div class="panel-photo">${photo(value, true)}</div>
    ${value.score ? `<p><strong>${value.score}/10</strong> · Photo contrast</p>` : ""}
    <p>${esc(value.summary)}</p>${saved ? "" : `<p id="ai-tip" hidden></p><div class="button-row">
    ${primary("save-check", "Save look", "check")}${hasStylist ? btn("check-advice", "Ask stylist", "sparkle") : ""}</div>`}</div>`);
}

function showPurchase(value) {
  const owned = state.pieces.filter(piece => !piece.sample);
  const similar = value.category ? owned.filter(piece => piece.category === value.category && piece.color === value.color) : [];
  const matches = owned.filter(piece => piece.category !== value.category && (piece.color === value.color || neutral.has(piece.color))).slice(0, 3);
  const missingRole = value.category && !owned.some(piece => piece.category === value.category);
  const title = !owned.length ? "Add clothes to compare" : similar.length ? "You own something similar"
    : missingRole ? "Fills a gap in your wardrobe" : matches.length ? "Works with pieces you own" : "No close matches yet";
  show("purchase", title, `<div class="stack">
    <div class="panel-photo">${photo(value)}</div>
    ${value.category ? `<p>${esc([categories[value.category], colors[value.color], value.brand].filter(Boolean).join(" · "))}</p>` : "<p>Category unclear. Try a clear photo of one piece.</p>"}
    ${similar.length ? `<h3>Similar in your wardrobe</h3><div class="grid">${similar.slice(0, 3).map(piece => product(piece, "piece")).join("")}</div>` : ""}
    ${matches.length ? `<h3>Pair it with</h3><div class="grid">${matches.map(piece => product(piece, "piece")).join("")}</div>` : ""}
    ${owned.length ? btn("capture", "Check another piece", "camera", { value: "buy" }) : primary("add", "Add clothes", "camera")}
    </div>`);
}

function findPhoto(value) {
  const results = catalog
    .map(piece => ({ piece, score: (piece.category === value.category ? 2 : 0) + (piece.color === value.color ? 1 : 0) }))
    .filter(entry => entry.score)
    .sort((a, b) => b.score - a.score)
    .slice(0, 3);
  show("photo-results", "Similar pieces", `<div class="stack">
    <p>${results.length ? "Closest matches in the sample collection." : "No similar pieces in the sample collection. Try a clear photo of one item."}</p>
    ${results.length ? `<div class="grid">${results.map(({ piece }) => product(piece, "shop-piece")).join("")}</div>`
      : btn("capture", "Try another photo", "camera", { value: "find" })}
    </div>`);
}

function showIdeas() {
  if (!state.pieces.length) {
    show("no-ideas", "Outfit ideas", `<div class="stack"><p>Add some clothes to get ideas from your wardrobe.</p>${primary("add", "Add clothes", "camera")}</div>`);
    return;
  }
  const pieces = styleIdeas(state.pieces, state.profile, ideaRequest.occasion, ideaRequest.weather, ideaRequest.pin);
  ideas = pieces;
  ideaIndex = Math.max(0, Math.min(ideaIndex, ideas.length - 1));
  const chosen = ideas[ideaIndex] || [];
  const estimate = chosen.length < 3
    ? "Add a top, bottoms, and shoes to make more complete outfits."
    : chosen.some(piece => piece.sample) ? "Made with sample pieces." : "Made with pieces from your wardrobe.";
  show("ideas", "Outfit ideas", `<div class="stack">
    <form id="idea-form" class="stack">
      ${btn("choose-occasion", occasions[ideaRequest.occasion], "sparkle", { value: "ideas" })}${select("weather", "Weather", { Cool: "Cool", Mild: "Mild", Warm: "Warm" }, ideaRequest.weather)}
      ${select("pin", "Keep a piece (optional)", { "": "Any piece", ...Object.fromEntries(state.pieces.map(piece => [piece.id, piece.name])) }, ideaRequest.pin)}
      <button class="action" type="submit">${icon("sparkle")} Refresh ideas</button>
    </form>
    ${chosen.length ? `<figure class="swipe-card"><figcaption>${esc(labelForLook(chosen, ideaRequest.occasion))}</figcaption>${look(chosen)}</figure>
      <p>${estimate}</p><p id="ai-tip" hidden></p>
      <div class="button-row">${btn("idea-prev", "Previous", "back", { disabled: !ideaIndex })}
        ${btn("idea-next", "Next look", "arrow", { disabled: ideaIndex >= ideas.length - 1 })}</div>
      <div class="button-row">${primary("use-idea", "Use this outfit", "check")}${hasStylist ? btn("idea-advice", "Ask stylist", "sparkle") : ""}</div>`
      : "<p>No outfits found for these choices.</p>"}</div>`);
}

async function requestAdvice(button, prompt, fallback) {
  const tip = $("#ai-tip");
  button.disabled = true;
  tip.hidden = false;
  tip.textContent = "Thinking…";
  let advice;
  try {
    if (native) advice = await native.postMessage({ kind: "stylist", prompt });
    else if (globalThis.LanguageModel && await LanguageModel.availability() === "available") {
      const session = await LanguageModel.create({
        initialPrompts: [{ role: "system", content: "Give one brief piece of styling advice. Only use the listed clothes." }],
      });
      try { advice = await session.prompt(prompt); } finally { session.destroy(); }
    }
  } catch {
    // The wardrobe ranking and photo tips also work offline.
  }
  if (tip.isConnected && sheet.open) {
    tip.textContent = clean(advice, 550) || fallback;
    button.disabled = false;
  }
}

function dailyChoices(occasion) {
  const choices = styleIdeas(state.pieces, state.profile, occasion, "Cool", "");
  return { pieces: choices[dailyIndex % choices.length] || [], count: choices.length };
}

function dailyTitle(pieces, occasion) {
  return !dailyIndex && pieces.every(piece => piece.sample) && !state.profile.complete ? "Denim & soft layers" : labelForLook(pieces, occasion);
}

function daily() {
  const occasion = state.profile.occasions[0] || "Everyday";
  const { pieces } = dailyChoices(occasion);
  return { name: dailyTitle(pieces, occasion),
    occasion, layout: arrangement(pieces.map(piece => piece.id), item) };
}

function keepInside(slot) {
  const clamp = (value, min, max, fallback) => Math.min(max, Math.max(min, Number.isFinite(value) ? value : fallback));
  const w = clamp(slot.w, 8, 90, 46);
  const h = clamp(slot.h, 8, 90, 48);
  return { id: slot.id, w, h, x: clamp(slot.x, w / 2, 100 - w / 2, 50), y: clamp(slot.y, h / 2, 100 - h / 2, 50) };
}

function openBoard(outfit = {}, savedId) {
  finishNudge();
  draft = { name: outfit.name || "", occasion: outfit.occasion || "Everyday", layout: structuredClone(outfit.layout || []),
    savedId, selected: undefined, undo: [], redo: [], dirty: false };
  go("studio");
}

function remember(before) {
  const unchanged = before.length === draft.layout.length && before.every((slot, i) => {
    const other = draft.layout[i];
    return slot.id === other.id && ["x", "y", "w", "h"].every(key => Math.round(slot[key] * 10) === Math.round(other[key] * 10));
  });
  if (unchanged) return;
  draft.undo.push(before);
  if (draft.undo.length > 40) draft.undo.shift();
  draft.redo = [];
  draft.dirty = true;
}

function editBoard(edit) {
  finishNudge();
  const before = structuredClone(draft.layout);
  edit();
  remember(before);
  render();
}

function history(redo) {
  finishNudge();
  const from = redo ? draft.redo : draft.undo;
  const to = redo ? draft.undo : draft.redo;
  if (!from.length) return;
  to.push(draft.layout);
  draft.layout = from.pop();
  draft.dirty = true;
  draft.selected = undefined;
  render();
}

function matchesPiece(piece, term) {
  const text = [piece.name, piece.brand, piece.material, colors[piece.color], categories[piece.category]].filter(Boolean).join(" ").toLowerCase();
  return term.toLowerCase().trim().split(/\s+/).every(word => text.includes(word));
}

function basicsResults() {
  return catalog.filter(piece => matchesPiece(piece, basicsQuery)).map(piece => product(piece, "basic", setupBasics.has(piece.id))).join("")
    || "<p>No matching basics.</p>";
}

function pickerResults() {
  const choices = state.pieces.filter(piece => !draft.layout.some(slot => slot.id === piece.id)
    && (pickerCategory === "All" || piece.category === pickerCategory) && matchesPiece(piece, pickerQuery));
  return choices.length ? choices.map(piece => product(piece, pickerSwap ? "swap-pick" : "pick", pickerSwap ? undefined : pickerSelected.has(piece.id))).join("")
    : "<p>No matching pieces.</p>";
}

function showPicker(swap) {
  pickerSwap = swap;
  pickerSelected = new Set();
  pickerCategory = "All";
  pickerQuery = "";
  show("picker", swap ? "Choose a replacement" : "Choose your pieces", `<div class="stack">
    ${search("Search your wardrobe", "picker-search")}
    ${categoryFilters("picker-category", pickerCategory)}
    <div class="grid" id="picker-results">${pickerResults()}</div>
    ${swap ? "" : `<div id="picker-action">${pickerAction()}</div>`}
    ${state.pieces.length ? "" : primary("add", "Add clothes", "camera")}</div>`);
}

function pickerAction() {
  return primary("add-picked", `Add ${pickerSelected.size} ${pickerSelected.size === 1 ? "piece" : "pieces"}`, "plus",
    { css: "action primary block", disabled: !pickerSelected.size });
}

function occasionOptions(target) {
  return Object.entries(occasions).filter(([, label]) => label.toLowerCase().includes(occasionQuery.trim().toLowerCase()))
    .map(([id, label]) => btn("apply-occasion", label, "", { value: `${target}:${id}` })).join("")
    || "<p>No matching occasions.</p>";
}

function showOccasions(target) {
  occasionQuery = "";
  show("occasion", "What’s it for?", `<div class="stack">${search("Search occasions", "occasion-search")}
    <div id="occasion-results" class="field-grid" data-target="${target}">${occasionOptions(target)}</div></div>`);
}

function addBasic(target, piece) {
  if (target.pieces.some(entry => entry.source === piece.id)) return;
  target.pieces = target.pieces.filter(entry => entry.id !== piece.id);
  target.pieces.push({ ...piece, id: piece.id, source: piece.id, sample: false });
}

function toggle(list, value) {
  return list.includes(value) ? list.filter(item => item !== value) : [...list, value];
}

async function advanceSetup() {
  if (setupStep < 3) {
    ++setupStep;
    render();
    window.scrollTo(0, 0);
    return;
  }
  if (savingCount) return;
  const profile = { ...structuredClone(setupProfile), complete: true };
  const basics = [...setupBasics];
  if (await change(next => {
    next.profile = profile;
    for (const piece of catalog.filter(piece => basics.includes(piece.id))) addBasic(next, piece);
  }, "Style profile saved")) go("today");
}

function openSetup() {
  setupProfile = structuredClone(state.profile);
  setupStep = 0;
  setupIndex = 0;
  setupBasics = new Set();
  brandQuery = "";
  basicsQuery = "";
  go("setup");
}

async function removePieces(ids) {
  if (savingCount) return;
  const removed = new Set(ids);
  if (!await change(next => {
    next.pieces = next.pieces.filter(piece => !removed.has(piece.id));
    for (const outfit of next.outfits) outfit.layout = outfit.layout.filter(slot => !removed.has(slot.id));
  }, removed.size === 1 ? "Piece removed" : "Pieces removed")) return;
  if (draft) {
    draft.layout = draft.layout.filter(slot => !removed.has(slot.id));
    draft.undo = [];
    draft.redo = [];
    if (removed.has(draft.selected)) draft.selected = undefined;
  }
  wardrobeSelected = undefined;
  sheet.close();
  render();
}

const actions = {
  navigate: value => go(value),
  setup: openSetup,
  "setup-back": () => {
    if (!setupStep) return go("today");
    --setupStep;
    render();
  },
  "setup-next": advanceSetup,
  style: value => { setupProfile.styles = toggle(setupProfile.styles, value); render(); },
  occasion: value => { setupProfile.occasions = toggle(setupProfile.occasions, value); render(); },
  brand: value => {
    if (!value) return;
    setupProfile.brands = toggle(setupProfile.brands, value);
    $("#brands").innerHTML = brandOptions();
  },
  vote: value => {
    setupProfile.votes[setupIndex] = Number(value);
    if (setupIndex < tasteLooks.length - 1) { ++setupIndex; render(); }
    else advanceSetup();
  },
  basic: value => {
    if (setupBasics.has(value)) setupBasics.delete(value);
    else setupBasics.add(value);
    render();
  },
  quick: () => show("quick", "Quick actions", `<div class="stack">
    ${entry("add", "Add clothes", "Camera or photo library", "camera")}
    ${entry("capture", "Check my outfit", "Styling feedback from a photo", "image", "check")}
    ${entry("ideas", "Get outfit ideas", "Start with your wardrobe", "sparkle")}</div>`),
  dismiss: () => sheet.close(),
  add: () => photoChoice("closet"),
  capture: value => { stopCamera(); photoChoice(value); },
  camera: startCamera,
  library: () => $("#library").click(),
  snap: () => usePhoto($("video"), ""),
  manual: () => pieceForm(),
  piece: value => pieceDetail(item(value)),
  "piece-front": value => pieceDetail(item(value)),
  "piece-back": value => pieceDetail(item(value), false, "back"),
  "browse-catalog": () => go("shop"),
  "next-photo": nextPhoto,
  "piece-upload": value => { photoSide = value; $("#piece-upload").click(); },
  crop: () => { photoDraft = { ...photoDraft, ...pieceFields($("#piece-form")) }; cropView(); },
  "apply-crop": () => applyCrop(false),
  "apply-cutout": () => applyCrop(true),
  "cancel-crop": () => pieceForm(photoDraft),
  "shop-piece": value => pieceDetail(catalog.find(piece => piece.id === value), true),
  "edit-piece": value => pieceForm(item(value)),
  "style-piece": value => { ideaRequest.pin = value; ideaIndex = 0; showIdeas(); },
  "favorite-piece": async value => {
    if (await change(next => {
      const piece = next.pieces.find(entry => entry.id === value);
      if (piece) piece.favorite = !piece.favorite;
    }, "")) pieceDetail(item(value), false, pieceSide);
  },
  "confirm-remove-piece": value => show("delete", "Remove this piece?", `<div class="stack"><p>It will also be removed from saved outfits.</p>
    ${primary("remove-piece", "Remove piece", "", { value })}${btn("piece", "Keep piece", "", { value })}</div>`),
  "remove-piece": value => removePieces([value]),
  "add-sample": async value => {
    const piece = catalog.find(entry => entry.id === value);
    if (piece && await change(next => addBasic(next, piece), "Piece added")) { wardrobeTab = "pieces"; category = "All"; query = ""; go("wardrobe"); }
  },
  "save-check": async () => {
    if (savingCount) return;
    const entry = { id: newId(), photo: photoDraft.photo, name: photoDraft.name, summary: photoDraft.summary, score: photoDraft.score };
    if (await change(next => next.checks.unshift(entry), "Outfit check saved")) {
      wardrobeTab = "checks";
      go("wardrobe");
    }
  },
  "saved-check": value => {
    const entry = state.checks.find(check => check.id === value);
    if (entry) showCheck(entry, true);
  },
  "check-advice": (_, button) => {
    const color = colors[photoDraft.color];
    const tags = (photoDraft.labels || []).slice(0, 5).join(", ");
    return requestAdvice(button, `Give one specific styling adjustment. Detected color in photo: ${color}. Visible labels: ${tags || "unknown"}. User styles: ${state.profile.styles.join(", ")}.`,
      `Try pairing ${color.toLowerCase()} with one piece in a contrasting neutral.`);
  },
  "wardrobe-tab": value => { wardrobeSelected = undefined; wardrobeTab = value; render(); },
  "filter-favorites": () => { favoriteFilter = !favoriteFilter; render(); },
  "wardrobe-select": () => { wardrobeSelected = wardrobeSelected ? undefined : new Set(); render(); },
  "wardrobe-toggle": value => {
    if (wardrobeSelected.has(value)) wardrobeSelected.delete(value);
    else wardrobeSelected.add(value);
    $("#collection").innerHTML = collectionGrid();
  },
  "wardrobe-remove": () => show("delete", "Remove selected pieces?", `<div class="stack"><p>They’ll also be removed from saved outfits.</p>
    ${primary("remove-selected", "Remove pieces")}${btn("dismiss", "Keep pieces")}</div>`),
  "remove-selected": () => removePieces([...wardrobeSelected]),
  category: value => { category = value; render(); },
  "shop-category": value => { shopCategory = value; render(); },
  missing: () => {
    const titles = missingPieces(state.pieces);
    show("missing-pieces", "What’s missing?", `<div class="stack"><h3>${esc(titles.join(" · "))}</h3>
      <p>${titles[0].startsWith("More ") ? "This is the category with the fewest pieces in your wardrobe." : "Adding these categories will give you more complete outfit combinations."}</p>
      ${btn("browse-shop", "Browse pieces", "arrow")}</div>`);
  },
  "browse-shop": () => go("shop"),
  "today-look": () => requestBoard(daily()),
  "daily-next": () => { ++dailyIndex; render(); },
  "favorite-look": async () => {
    if (savingCount) return;
    const outfit = { ...daily(), id: newId() };
    const ids = outfit.layout.map(slot => slot.id);
    const saved = state.outfits.find(entry => sameIds(entry.layout, ids));
    if (await change(next => {
      if (saved) next.outfits = next.outfits.filter(entry => entry.id !== saved.id);
      else next.outfits.unshift(outfit);
    }, saved ? "Outfit removed from saved" : "Outfit saved")) render();
  },
  "new-board": () => requestBoard(),
  "start-picker": () => { requestBoard(); showPicker(false); },
  "choose-occasion": showOccasions,
  "apply-occasion": value => {
    const [target, occasion] = value.split(":");
    if (target === "board") {
      draft.occasion = occasion;
      draft.dirty = true;
      sheet.close();
      render();
    } else {
      ideaRequest.occasion = occasion;
      ideaIndex = 0;
      showIdeas();
    }
  },
  outfit: value => {
    const entry = state.outfits.find(outfit => outfit.id === value);
    if (entry) requestBoard(entry, entry.id);
  },
  "close-board": () => {
    if (draft?.dirty) show("discard", "Discard unsaved changes?", `<div class="stack">
      ${primary("discard-board", "Discard changes")}${btn("dismiss", "Keep editing")}</div>`);
    else actions["discard-board"]();
  },
  "discard-board": () => { finishNudge(); draft = undefined; go("studio"); },
  "replace-board": () => {
    if (pendingBoard) {
      openBoard(...pendingBoard);
      pendingBoard = undefined;
    }
  },
  "save-outfit": async () => {
    if (savingCount || !draft.layout.length) return;
    const id = draft.savedId || newId();
    const outfit = { id, name: clean(draft.name, 60) || "Untitled outfit", occasion: draft.occasion, layout: structuredClone(draft.layout) };
    const originalDraft = draft;
    if (await change(next => {
      const index = next.outfits.findIndex(entry => entry.id === id);
      if (index < 0) next.outfits.unshift(outfit);
      else next.outfits[index] = { ...next.outfits[index], ...outfit };
    }, "Outfit saved") && draft === originalDraft) {
      draft.savedId = id;
      if (JSON.stringify(draft.layout) === JSON.stringify(outfit.layout) &&
          (!draft.name || clean(draft.name, 60) === outfit.name) && draft.occasion === outfit.occasion) {
        draft.name = outfit.name;
        draft.dirty = false;
      }
      render();
    }
  },
  "delete-outfit": () => show("delete", "Delete this outfit?", `<div class="stack">
    ${primary("remove-outfit", "Delete outfit")}${btn("dismiss", "Keep outfit")}</div>`),
  "remove-outfit": async () => {
    const id = draft.savedId;
    if (await change(next => { next.outfits = next.outfits.filter(entry => entry.id !== id); }, "Outfit deleted")) {
      draft = undefined;
      wardrobeTab = "outfits";
      go("wardrobe");
    }
  },
  picker: () => {
    if (draft.layout.length >= 14) { announce("Remove or swap a piece before adding more."); return; }
    showPicker(false);
  },
  swap: () => showPicker(true),
  "picker-category": (value, button) => {
    pickerCategory = value;
    button.parentElement.querySelectorAll("button").forEach(chip => chip.setAttribute("aria-pressed", String(chip === button)));
    $("#picker-results").innerHTML = pickerResults();
  },
  pick: (value, button) => {
    if (pickerSelected.has(value)) pickerSelected.delete(value);
    else if (draft.layout.length + pickerSelected.size < 14) pickerSelected.add(value);
    else { sheetError("An outfit can contain up to 14 pieces."); return; }
    button.outerHTML = product(item(value), "pick", pickerSelected.has(value));
    $("#picker-action").innerHTML = pickerAction();
  },
  "add-picked": () => {
    const selected = [...pickerSelected].slice(0, 14 - draft.layout.length);
    if (!selected.length) return;
    editBoard(() => {
      const ids = [...draft.layout.map(slot => slot.id), ...selected];
      const layout = arrangement(ids, item);
      draft.layout.push(...layout.filter(slot => selected.includes(slot.id)));
      draft.selected = selected.at(-1);
    });
    sheet.close();
  },
  "swap-pick": value => {
    editBoard(() => {
      const slot = draft.layout.find(entry => entry.id === draft.selected);
      if (slot) { slot.id = value; draft.selected = value; }
    });
    sheet.close();
  },
  "remove-slot": () => editBoard(() => {
    draft.layout = draft.layout.filter(slot => slot.id !== draft.selected);
    draft.selected = undefined;
  }),
  arrange: () => editBoard(() => { draft.layout = arrangement(draft.layout.map(slot => slot.id), item); }),
  undo: () => history(false),
  redo: () => history(true),
  resize: value => editBoard(() => {
    draft.layout = draft.layout.map(slot => {
      if (slot.id !== draft.selected) return slot;
      const scale = Math.max(8 / Math.min(slot.w, slot.h), Math.min(90 / Math.max(slot.w, slot.h), Number(value)));
      return keepInside({ ...slot, w: slot.w * scale, h: slot.h * scale });
    });
  }),
  ideas: () => {
    ideaIndex = 0;
    ideaRequest = { occasion: draft?.occasion || state.profile.occasions[0] || "Everyday", weather: "Cool", pin: "" };
    showIdeas();
  },
  "idea-prev": () => { --ideaIndex; showIdeas(); },
  "idea-next": () => { ++ideaIndex; showIdeas(); },
  "use-idea": () => {
    const chosen = ideas[ideaIndex];
    if (chosen) requestBoard({
      name: labelForLook(chosen, ideaRequest.occasion), occasion: ideaRequest.occasion, layout: arrangement(chosen.map(piece => piece.id), item),
    });
  },
  "idea-advice": (_, button) => {
    const chosen = ideas[ideaIndex];
    if (!chosen?.length) return;
    return requestAdvice(button, `Occasion: ${occasions[ideaRequest.occasion]}. Weather: ${ideaRequest.weather}. Preferred styles: ${state.profile.styles.join(", ")}. Clothes: ${chosen.map(piece => piece.name).join(", ")}.`,
      `Start with ${chosen[0].name.toLowerCase()}${chosen[1] ? ` and ${chosen[1].name.toLowerCase()}` : ""}. ${ideaRequest.weather === "Cool" ? "Add a layer if you’ll be outside." : "Keep layers light."}`);
  },
};

let pendingBoard;
function requestBoard(outfit, id) {
  if (!draft?.dirty || (id && draft.savedId === id)) {
    if (id && draft?.savedId === id) go("studio");
    else openBoard(outfit, id);
    return;
  }
  pendingBoard = [outfit, id];
  show("discard", "Replace the current outfit?", `<div class="stack"><p>Your current board has unsaved changes.</p>
    ${primary("replace-board", "Replace board")}${btn("dismiss", "Keep editing")}</div>`);
}

document.addEventListener("click", event => {
  const button = event.target.closest("[data-act]");
  if (!button) return;
  const action = actions[button.dataset.act];
  if (!action) return;
  Promise.resolve().then(() => action(button.dataset.value, button)).catch(error => {
    console.error(error);
    if (sheet.open) sheetError("Couldn’t complete that action. Try again.");
    else announce("Couldn’t complete that action. Try again.");
  });
});

document.addEventListener("input", event => {
  if (event.target.dataset.cropEdge) {
    const edge = event.target.dataset.cropEdge;
    const opposite = { left: "right", right: "left", top: "bottom", bottom: "top" }[edge];
    const edges = cropDraft.edges;
    edges[edge] = Math.min(Number(event.target.value), 90 - edges[opposite]);
    event.target.value = edges[edge];
    $("#crop-box").style.inset = `${edges.top}% ${edges.right}% ${edges.bottom}% ${edges.left}%`;
  }
  switch (event.target.id) {
    case "wardrobe-search": query = event.target.value; $("#collection").innerHTML = collectionGrid(); break;
    case "shop-search": shopQuery = event.target.value; $("#shop-results").innerHTML = shopResults(); break;
    case "brand-search": brandQuery = event.target.value; $("#brands").innerHTML = brandOptions(); break;
    case "picker-search": pickerQuery = event.target.value; $("#picker-results").innerHTML = pickerResults(); break;
    case "basics-search": basicsQuery = event.target.value; $("#basics-results").innerHTML = basicsResults(); break;
    case "occasion-search": occasionQuery = event.target.value; $("#occasion-results").innerHTML = occasionOptions($("#occasion-results").dataset.target); break;
    case "outfit-name": draft.name = event.target.value; draft.dirty = true; break;
  }
});

document.addEventListener("change", event => {
  if (event.target.matches("#library, #capture") && event.target.files[0]) {
    photoQueue = Array.from(event.target.files).slice(0, 100);
    nextPhoto();
  }
  if (event.target.matches("#piece-upload") && event.target.files[0]) {
    photoDraft = { ...photoDraft, ...pieceFields($("#piece-form")) };
    photoPurpose = "closet";
    const file = event.target.files[0];
    if (photoSide === "label") {
      photoSide = undefined;
      readLabel(file);
    } else usePhoto(file, file.name);
  }
});

document.addEventListener("submit", async event => {
  const form = event.target;
  if (form.id === "idea-form") {
    event.preventDefault();
    const data = new FormData(form);
    ideaRequest = { occasion: ideaRequest.occasion, weather: data.get("weather"), pin: data.get("pin") };
    ideaIndex = 0;
    showIdeas();
  }
  if (form.id === "piece-form") {
    event.preventDefault();
    if (savingCount) return;
    const details = pieceFields(form);
    if (!details.name || !details.category) { sheetError("Enter a name and choose a category."); return; }
    const piece = { ...photoDraft, ...details, id: photoDraft.id || newId(),
      sample: photoDraft.sample || false, favorite: photoDraft.favorite || false };
    delete piece.labels;
    const editing = Boolean(photoDraft.id);
    if (await change(next => {
      const index = next.pieces.findIndex(entry => entry.id === piece.id);
      if (index < 0) next.pieces.unshift(piece);
      else next.pieces[index] = piece;
    }, editing ? "Piece updated" : "Piece added")) {
      if (editing) { render(); pieceDetail(piece); }
      else nextPhoto();
    }
  }
});

sheet.addEventListener("close", () => {
  if (sheet.open) return;
  stopCamera();
  photoQueue = [];
  photoSide = undefined;
  cropDraft = undefined;
  ++loadingImage;
});

main.addEventListener("pointerdown", event => {
  const node = event.target.closest(".slot");
  if (!node || !draft || event.button !== 0 || drag) return;
  finishNudge();
  const slot = draft.layout.find(entry => entry.id === node.dataset.value);
  if (!slot) return;
  node.setPointerCapture(event.pointerId);
  drag = { id: event.pointerId, node, position: [event.clientX, event.clientY], before: structuredClone(draft.layout),
    start: { ...slot }, bounds: $("#board").getBoundingClientRect() };
});

main.addEventListener("pointermove", event => {
  if (!drag || drag.id !== event.pointerId) return;
  const x = (event.clientX - drag.position[0]) * 100 / drag.bounds.width;
  const y = (event.clientY - drag.position[1]) * 100 / drag.bounds.height;
  const moved = keepInside({ ...drag.start, x: drag.start.x + x, y: drag.start.y + y });
  const index = draft.layout.findIndex(slot => slot.id === moved.id);
  draft.layout[index] = moved;
  drag.node.style.left = `${moved.x}%`;
  drag.node.style.top = `${moved.y}%`;
});

function finishDrag(event) {
  if (!drag || drag.id !== event.pointerId) return;
  if (event.type === "pointercancel") draft.layout = drag.before;
  else {
    const moved = draft.layout.find(slot => slot.id === drag.start.id);
    const changed = moved.x !== drag.start.x || moved.y !== drag.start.y;
    draft.selected = changed || draft.selected !== drag.start.id ? drag.start.id : undefined;
    remember(drag.before);
  }
  const id = drag.start.id;
  drag = undefined;
  render();
  main.querySelectorAll(".slot").forEach(node => {
    if (node.dataset.value === id && event.pointerType !== "touch") node.focus({ preventScroll: true });
  });
}
main.addEventListener("pointerup", finishDrag);
main.addEventListener("pointercancel", finishDrag);

main.addEventListener("click", event => {
  const node = event.target.closest(".slot");
  if (node && event.detail === 0) {
    draft.selected = node.dataset.value;
    render();
    main.querySelectorAll(".slot").forEach(slot => {
      if (slot.dataset.value === draft.selected) slot.focus({ preventScroll: true });
    });
  }
});

const directions = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] };
function finishNudge() {
  if (!nudge) return;
  remember(nudge);
  nudge = undefined;
  const undoButton = $('[data-act="undo"]');
  const redoButton = $('[data-act="redo"]');
  if (undoButton) undoButton.disabled = !draft.undo.length;
  if (redoButton) redoButton.disabled = !draft.redo.length;
}

main.addEventListener("keydown", event => {
  const node = event.target.closest(".slot");
  if (!node) return;
  const direction = directions[event.key];
  if (direction) {
    event.preventDefault();
    const index = draft.layout.findIndex(slot => slot.id === node.dataset.value);
    const slot = draft.layout[index];
    const size = event.shiftKey ? 5 : 1;
    if (!nudge) nudge = structuredClone(draft.layout);
    const moved = keepInside({ ...slot, x: slot.x + direction[0] * size, y: slot.y + direction[1] * size });
    draft.layout[index] = moved;
    draft.selected = slot.id;
    node.style.left = `${moved.x}%`;
    node.style.top = `${moved.y}%`;
  } else if (event.key === "Escape") {
    draft.selected = undefined;
    render();
  } else if (event.key === "Delete" || event.key === "Backspace") {
    event.preventDefault();
    finishNudge();
    draft.selected = node.dataset.value;
    actions["remove-slot"]();
  }
});

main.addEventListener("keyup", event => {
  if (!nudge || !directions[event.key]) return;
  const id = draft.selected;
  render();
  main.querySelectorAll(".slot").forEach(slot => {
    if (slot.dataset.value === id) slot.focus({ preventScroll: true });
  });
});

main.addEventListener("focusout", event => {
  if (event.target.matches(".slot")) finishNudge();
});

async function start() {
  try {
    const saved = await (native ? native.postMessage({ kind: "load" }) : browserStore("state"));
    state = normalize(saved);
  } catch {
    canSave = false;
    announce("Couldn’t open your wardrobe. Reload the app before making changes.");
  }
  render();
  await Promise.allSettled(Array.from(document.images, image => image.decode()));
  document.body.dataset.ready = "true";
}
start();
