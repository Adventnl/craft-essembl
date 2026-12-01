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
let photoPurpose = "closet";
let cameraStream;
let cameraRequest = 0;
let loadingImage = 0;
let statusTimer;
const dateLabel = new Intl.DateTimeFormat(undefined, { weekday: "long", month: "short", day: "numeric" }).format(new Date());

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
  if (saved == null) return state;
  if (!Array.isArray(saved.pieces)) throw new Error("Missing wardrobe pieces");
  return {
    pieces: saved.pieces.filter(piece => piece && piece.id != null).map(piece => ({
      ...piece, id: String(piece.id), photo: safePhoto(piece.photo),
      name: clean(piece.name, 60), category: validOption(piece.category, categories, "Top"),
      color: validOption(piece.color, colors, "Chalk"), occasion: validOption(piece.occasion, occasions, "Everyday"),
      tags: Array.isArray(piece.tags) ? piece.tags.filter(tag => Object.hasOwn(styles, tag)) : [],
    })),
    outfits: (Array.isArray(saved.outfits) ? saved.outfits : []).filter(outfit => Array.isArray(outfit?.layout)).map(outfit => ({
      ...outfit, id: String(outfit.id), name: clean(outfit.name, 60),
      occasion: validOption(outfit.occasion, occasions, "Everyday"),
      layout: outfit.layout.filter(slot => slot && (slot.id ?? slot.piece) != null).slice(0, 14).map(slot => keepInside({
        id: String(slot.id ?? slot.piece), x: slot.x, y: slot.y, w: slot.w ?? slot.width, h: slot.h ?? slot.height,
      })),
    })),
    checks: (Array.isArray(saved.checks) ? saved.checks : []).filter(check => check?.id != null).map(check => ({
      ...check, id: String(check.id), photo: safePhoto(check.photo),
    })),
    folders: Array.isArray(saved.folders) ? saved.folders : [],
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
    const error = "Couldn’t save your changes. Check available space and try again.";
    if (sheet.open) sheetError(error);
    else announce(error);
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
  const pieces = styleIdeas(state.pieces, state.profile, occasion, "Cool", "")[0] || [];
  const isSample = pieces.length && pieces.every(piece => piece.sample);
  const title = isSample && !state.profile.complete ? "Denim & soft layers" : labelForLook(pieces, occasion);
  const saved = state.outfits.some(outfit => sameIds(outfit.layout, pieces.map(piece => piece.id)));
  const isOutfit = pieces.length >= 2;
  return heading("Today", `<span class="date">${esc(dateLabel)}</span>`) + `<div class="today-grid">
    ${isOutfit ? `<section class="outfit-feature" aria-label="Today’s outfit">
      <div class="feature-image">${look(pieces)}
        ${round("favorite-look", saved ? "Remove saved outfit" : "Save outfit", "heart", { pressed: saved })}
      </div>
      <div class="feature-info"><h2>${esc(title)}</h2><p>${isSample ? "Sample outfit" : occasions[occasion]} · ${pieces.length} pieces</p>
        <div class="button-row">${primary("today-look", "Open in Studio", "arrow")}${btn("ideas", "More looks", "sparkle", { css: "bare" })}</div>
      </div>
    </section>` : `<section class="feature-callout"><h2>Build your daily look</h2><p>Add a few pieces you wear often to get ideas from your wardrobe.</p>${primary("add", "Add clothes", "camera")}</section>`}
    <section class="tools-column" aria-label="Style tools">
      ${entry("add", "Add clothes", "Take a photo or pick one from your library", "camera")}
      ${entry("capture", "Check my outfit", "Get a second opinion from a photo", "image", "check")}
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
    && [piece.name, piece.brand, colors[piece.color], categories[piece.category]].some(value => value?.toLowerCase().includes(term)));
  if (!matching.length) return empty(state.pieces.length ? "No matching pieces" : "Start your wardrobe",
    state.pieces.length ? "Try another name or category." : "Take a photo of something you wear often.", state.pieces.length ? "" : primary("add", "Add clothes", "camera"));
  return `<div class="grid">${matching.map(piece => product(piece, "piece")).join("")}</div>`;
}

function wardrobeView() {
  const names = { pieces: "Pieces", outfits: "Outfits", checks: "Checks" };
  return heading("Wardrobe", round("add", "Add clothes", "plus", { css: "circle primary" }))
    + `<div class="tabs" aria-label="Wardrobe sections">${Object.keys(names).map(key =>
      `<button type="button" data-act="wardrobe-tab" ${attr(key)} aria-pressed="${key === wardrobeTab}">${names[key]} <small>${state[key].length}</small></button>`).join("")}</div>`
    + (wardrobeTab === "pieces" ? search("Search your wardrobe", "wardrobe-search", query)
      + categoryFilters("category", category) + `<div id="collection" style="margin-top:12px">${collectionGrid()}</div>`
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
  return heading("Studio") + `<div class="sheet-panel studio-hero"><div><h2>Check your outfit</h2>
    <p>Take a full-length photo for styling feedback.</p>${btn("capture", "Take a photo", "camera", { value: "check" })}</div>
    <div class="shot">${look(example)}</div></div>
    <div class="sheet-panel"><h2>Make an outfit</h2><p>Lay out your own pieces or let the stylist suggest a look.</p><div class="button-row">
      ${primary("ideas", "Outfit ideas", "sparkle")}${btn("new-board", "Pick pieces", "plus")}</div></div>`;
}

function boardView() {
  const active = draft.layout.find(slot => slot.id === draft.selected);
  return heading("Studio", round("close-board", "Close outfit board", "close")) + `<div class="stack">
    <div class="board-toolbar">
      ${btn("undo", "", "undo", { title: "Undo", disabled: !draft.undo.length })}
      ${btn("redo", "", "redo", { title: "Redo", disabled: !draft.redo.length })}
      ${btn("arrange", "Arrange", "", { disabled: !draft.layout.length })}
      ${primary("save-outfit", "Save", "", { disabled: !draft.layout.length })}</div>
    <div id="board" class="board" aria-label="Outfit canvas">${draft.layout.map(slot => {
      const piece = item(slot.id);
      return piece ? `<button type="button" class="slot" aria-label="${esc(piece.name)}" aria-pressed="${draft.selected === slot.id}" ${attr(slot.id)}
         style="left:${slot.x}%;top:${slot.y}%;width:${slot.w}%;height:${slot.h}%">${photo(piece)}</button>` : "";
    }).join("") || "<p>Add pieces to start your outfit.</p>"}</div>
    <div class="board-tools">${btn("picker", "Add pieces", "plus")}${btn("ideas", "Outfit ideas", "sparkle")}</div>
    ${active ? `<div class="button-row" aria-label="Selected piece">
      ${btn("resize", "Smaller", "", { value: ".9" })}${btn("resize", "Larger", "", { value: "1.1" })}
      ${btn("swap", "Swap", "")}${btn("remove-slot", "Remove", "")}</div>` : ""}
    <label class="field">Outfit name<input id="outfit-name" maxlength="60" value="${esc(draft.name)}" placeholder="Untitled outfit"></label>
    ${select("studio-occasion", "Occasion", occasions, draft.occasion)}
    ${draft.savedId ? btn("delete-outfit", "Delete outfit", "", { css: "bare" }) : ""}
  </div>`;
}

function shopResults() {
  const term = shopQuery.toLowerCase().trim();
  const results = catalog.filter(piece => (shopCategory === "All" || piece.category === shopCategory)
      && [piece.name, categories[piece.category], colors[piece.color]].some(value => value.toLowerCase().includes(term)));
  return results.length ? `<div class="grid">${results.map(piece => product(piece, "shop-piece")).join("")}</div>`
    : empty("No matching pieces", "Try another name or category.");
}

function shopView() {
  return heading("Shop") + search("Search the sample collection", "shop-search", shopQuery)
    + `<div class="shop-tools">${entry("missing", "What’s missing?", "See which pieces could round out your wardrobe", "sparkle")}
    ${entry("capture", "Find similar from a photo", "Match a photo to the sample collection", "camera", "find")}</div>`
    + "<h2 class='section-title'>Sample collection</h2>" + categoryFilters("shop-category", shopCategory)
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
      content = `<div class="grid">${catalog.map(piece => product(piece, "basic", setupBasics.has(piece.id))).join("")}</div>`;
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
}

function sheetError(message) {
  const error = sheet.querySelector(".error");
  error.textContent = message;
  error.hidden = false;
}

function photoChoice(purpose) {
  photoPurpose = purpose;
  photoDraft = undefined;
  const titles = { closet: "Add clothes", check: "Check your outfit", find: "Find similar pieces" };
  const descriptions = {
    closet: "Lay out one piece at a time so it’s easy to see.",
    check: "Use a full-length photo in good light.",
    find: "Use a photo of the piece you want to match.",
  };
  show("photo-choice", titles[purpose], `<div class="stack"><p>${descriptions[purpose]}</p>
    ${primary("camera", "Take a photo", "camera")}${btn("library", "Choose a photo", "image")}
    ${purpose === "closet" ? btn("manual", "Add without a photo", "", { css: "bare" }) : ""}
    <input id="library" type="file" accept="image/*" hidden>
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

async function usePhoto(source, filename) {
  const request = ++loadingImage;
  const purpose = photoPurpose;
  show("loading-photo", "Reading photo", '<p role="status">Preparing your photo…</p>');
  try {
    const image = source instanceof Blob ? await decodePhoto(source) : source;
    if (!sheet.open || request !== loadingImage) return;
    const width = image.videoWidth || image.naturalWidth;
    const height = image.videoHeight || image.naturalHeight;
    if (!width || !height) throw new Error("Photo had no dimensions");
    const scale = Math.min(1, 1050 / Math.max(width, height));
    const canvas = document.createElement("canvas");
    canvas.width = Math.max(1, Math.round(width * scale));
    canvas.height = Math.max(1, Math.round(height * scale));
    canvas.getContext("2d").drawImage(image, 0, 0, canvas.width, canvas.height);
    stopCamera();
    const data = canvas.toDataURL("image/jpeg", .8);
    const color = colorFromImage(canvas);
    const tags = native ? await native.postMessage({ kind: "analyze", photo: data }).catch(() => []) : [];
    if (!sheet.open || request !== loadingImage) return;
    const category = classifyCategory(filename + " " + (tags || []).join(" "));
    photoDraft = { photo: data, color, category, labels: tags };
    if (purpose === "closet") {
      pieceForm({ photo: data, category, color, name: category ? `${colors[color]} ${{ Top: "top", Bottom: "bottoms", Layer: "layer", Shoes: "shoes", Hat: "hat", Accessory: "accessory" }[category]}` : "" });
    } else if (purpose === "check") {
      checkPhoto(photoDraft);
    } else {
      findPhoto(photoDraft);
    }
  } catch {
    if (!sheet.open || request !== loadingImage) return;
    stopCamera();
    photoChoice(purpose);
    sheetError("Couldn’t open this photo. Try a JPG, PNG, or another image.");
  }
}

function pieceForm(piece = {}) {
  photoDraft = piece;
  show("piece-form", piece.id ? "Edit piece" : "Review your piece", `<form id="piece-form" class="stack">
    ${piece.photo ? `<div class="panel-photo">${photo(piece)}</div>` : ""}
    <label class="field">Name<input name="name" required maxlength="60" value="${esc(piece.name)}" placeholder="e.g. Blue linen shirt"></label>
    ${select("category", "Category", { "": "Choose a category", ...categories }, piece.category || "")}
    ${select("color", "Color", colors, piece.color || "Chalk")}
    <label class="field">Brand (optional)<input name="brand" maxlength="40" value="${esc(piece.brand)}" list="favorite-brands">
       <datalist id="favorite-brands">${state.profile.brands.map(brand => `<option value="${esc(brand)}"></option>`).join("")}</datalist>
    </label>
    ${select("occasion", "Occasion", occasions, piece.occasion || "Everyday")}
    <button class="action primary" type="submit">${piece.id ? "Save changes" : "Add to wardrobe"}</button></form>`);
}

function pieceDetail(piece, shop = false) {
  if (!piece) return;
  show("piece-detail", piece.name, `<div class="stack"><div class="panel-photo">${photo(piece, true)}</div>
    <p>${esc([colors[piece.color], categories[piece.category], piece.brand, piece.sample ? "Sample piece" : ""].filter(Boolean).join(" · "))}</p>
    ${shop ? primary("add-sample", "Add to my wardrobe", "plus", { value: piece.id })
      : `<div class="button-row">${primary("style-piece", "Style this piece", "sparkle", { value: piece.id })}
        ${btn("favorite-piece", piece.favorite ? "Unfavorite" : "Favorite", "heart", { value: piece.id })}</div>
        <div class="button-row">${btn("edit-piece", "Edit", "edit", { value: piece.id })}${btn("confirm-remove-piece", "Remove", "", { value: piece.id })}</div>`}
  </div>`);
}

function checkPhoto(value) {
  const color = colors[value.color].toLowerCase();
  const recognized = value.category ? `The photo suggests ${categories[value.category].toLowerCase()} with a ${color} tone.`
    : `The center of the photo has a ${color} tone.`;
  const advice = ["Chalk", "Sand", "Stone"].includes(value.color)
    ? "Try one darker piece or accessory for contrast."
    : "Try repeating that color in one small accessory to tie the look together.";
  photoDraft = { ...value, name: "Outfit check", summary: recognized + " " + advice };
  showCheck(photoDraft, false);
}

function showCheck(value, saved) {
  show("check-result", "Outfit check", `<div class="stack"><div class="panel-photo">${photo(value, true)}</div>
    <p>${esc(value.summary)}</p>${saved ? "" : `<p id="ai-tip" hidden></p><div class="button-row">
    ${primary("save-check", "Save check", "check")}${hasStylist ? btn("check-advice", "Ask stylist", "sparkle") : ""}</div>`}</div>`);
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
      ${select("occasion", "Occasion", occasions, ideaRequest.occasion)}${select("weather", "Weather", { Cool: "Cool", Mild: "Mild", Warm: "Warm" }, ideaRequest.weather)}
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

function daily() {
  const occasion = state.profile.occasions[0] || "Everyday";
  const pieces = styleIdeas(state.pieces, state.profile, occasion, "Cool", "")[0] || [];
  return { name: pieces.every(piece => piece.sample) && !state.profile.complete ? "Denim & soft layers" : labelForLook(pieces, occasion),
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

function showPicker(swap) {
  const choices = state.pieces.filter(piece => !draft.layout.some(slot => slot.id === piece.id));
  show("picker", swap ? "Choose a replacement" : "Add pieces", `<div class="stack">
    ${choices.length ? `<div class="grid">${choices.map(piece => product(piece, swap ? "swap-pick" : "pick")).join("")}</div>`
      : `<p>All wardrobe pieces are on this board.</p>${primary("add", "Add clothes", "camera")}`}</div>`);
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
  go("setup");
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
  "shop-piece": value => pieceDetail(catalog.find(piece => piece.id === value), true),
  "edit-piece": value => pieceForm(item(value)),
  "style-piece": value => { ideaRequest.pin = value; ideaIndex = 0; showIdeas(); },
  "favorite-piece": async value => {
    if (await change(next => {
      const piece = next.pieces.find(entry => entry.id === value);
      if (piece) piece.favorite = !piece.favorite;
    }, "")) pieceDetail(item(value));
  },
  "confirm-remove-piece": value => show("delete", "Remove this piece?", `<div class="stack"><p>It will also be removed from saved outfits.</p>
    ${primary("remove-piece", "Remove piece", "", { value })}${btn("piece", "Keep piece", "", { value })}</div>`),
  "remove-piece": async value => {
    if (await change(next => {
      next.pieces = next.pieces.filter(piece => piece.id !== value);
      for (const outfit of next.outfits) outfit.layout = outfit.layout.filter(slot => slot.id !== value);
    }, "Piece removed")) {
      if (draft) {
        draft.layout = draft.layout.filter(slot => slot.id !== value);
        draft.undo = [];
        draft.redo = [];
        if (draft.selected === value) draft.selected = undefined;
      }
      sheet.close();
      render();
    }
  },
  "add-sample": async value => {
    const piece = catalog.find(entry => entry.id === value);
    if (piece && await change(next => addBasic(next, piece), "Piece added")) { wardrobeTab = "pieces"; category = "All"; query = ""; go("wardrobe"); }
  },
  "save-check": async () => {
    if (savingCount) return;
    const entry = { id: newId(), photo: photoDraft.photo, name: photoDraft.name, summary: photoDraft.summary };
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
  "wardrobe-tab": value => { wardrobeTab = value; render(); },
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
  pick: value => {
    if (draft.layout.length >= 14 || draft.layout.some(slot => slot.id === value)) return;
    editBoard(() => {
      const coords = draft.layout.length ? [48, 48, 38, 42] : firstPlacement(item(value));
      draft.layout.push(placement(value, coords));
      draft.selected = value;
    });
    if (draft.layout.length < 14) showPicker(false);
    else sheet.close();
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
  switch (event.target.id) {
    case "wardrobe-search": query = event.target.value; $("#collection").innerHTML = collectionGrid(); break;
    case "shop-search": shopQuery = event.target.value; $("#shop-results").innerHTML = shopResults(); break;
    case "brand-search": brandQuery = event.target.value; $("#brands").innerHTML = brandOptions(); break;
    case "outfit-name": draft.name = event.target.value; draft.dirty = true; break;
  }
});

document.addEventListener("change", event => {
  if (event.target.name === "studio-occasion") {
    draft.occasion = event.target.value;
    draft.dirty = true;
  }
  if (event.target.matches("#library, #capture") && event.target.files[0]) {
    const file = event.target.files[0];
    usePhoto(file, file.name);
  }
});

document.addEventListener("submit", async event => {
  const form = event.target;
  if (form.id === "idea-form") {
    event.preventDefault();
    const data = new FormData(form);
    ideaRequest = { occasion: data.get("occasion"), weather: data.get("weather"), pin: data.get("pin") };
    ideaIndex = 0;
    showIdeas();
  }
  if (form.id === "piece-form") {
    event.preventDefault();
    if (savingCount) return;
    const data = new FormData(form);
    const name = clean(data.get("name"), 60);
    const category = data.get("category");
    if (!name || !category) { sheetError("Enter a name and choose a category."); return; }
    const piece = {
      ...photoDraft, id: photoDraft.id || newId(), sample: photoDraft.sample || false,
      favorite: photoDraft.favorite || false, name, category, color: data.get("color"),
      brand: clean(data.get("brand"), 40), occasion: data.get("occasion"),
    };
    const editing = Boolean(photoDraft.id);
    if (await change(next => {
      const index = next.pieces.findIndex(entry => entry.id === piece.id);
      if (index < 0) next.pieces.unshift(piece);
      else next.pieces[index] = piece;
    }, editing ? "Piece updated" : "Piece added")) {
      if (editing) { render(); pieceDetail(piece); }
      else {
        wardrobeTab = "pieces";
        query = "";
        category = "All";
        go("wardrobe");
      }
    }
  }
});

sheet.addEventListener("close", () => {
  if (sheet.open) return;
  stopCamera();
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
