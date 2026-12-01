"use strict";

const $ = selector => document.querySelector(selector);
const main = $("#main");
const sheet = $("#sheet");
const native = window.webkit?.messageHandlers?.wardrobe;
const hasStylist = Boolean(native || globalThis.LanguageModel);
const newId = () => globalThis.crypto?.randomUUID?.() || Date.now().toString(36) + Math.random().toString(36).slice(2);
const item = id => state.pieces.find(piece => piece.id === String(id)) || catalog.find(piece => piece.id === String(id));
const store = new WardrobeStore(native);
let state;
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
    await store.write(next);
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
  const views = {
    today: () => todayView(dailyLook(), state, dateLabel),
    wardrobe: () => wardrobeView(state, wardrobeTab, category, query, item),
    studio: () => studioView(draft, item),
    shop: () => shopView(shopCategory, shopQuery),
    setup: () => setupView(setupStep, setupProfile, setupIndex, setupBasics, brandQuery, item),
  };
  $("#header").innerHTML = page === "setup"
    ? `${round("setup-back", setupStep === 0 ? "Close style profile" : "Previous step", "back")}<span class="wordmark">Style profile</span><span class="date">${setupStep + 1} / ${profileSteps.length}</span>`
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

function show(type, title, content) {
  sheetType = type;
  sheet.innerHTML = dialogContent(title, content);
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
    ${piece.photo ? panelPhoto(piece) : ""}
    <label class="field">Name<input name="name" required maxlength="${PIECE_NAME_LIMIT}" value="${esc(piece.name)}" placeholder="e.g. Blue linen shirt"></label>
    ${select("category", "Category", { "": "Choose a category", ...categories }, piece.category || "")}
    ${select("color", "Color", colors, piece.color || "Chalk")}
    <label class="field">Brand (optional)<input name="brand" maxlength="${BRAND_NAME_LIMIT}" value="${esc(piece.brand)}" list="favorite-brands">
       <datalist id="favorite-brands">${state.profile.brands.map(brand => `<option value="${esc(brand)}"></option>`).join("")}</datalist>
    </label>
    ${select("occasion", "Occasion", occasions, piece.occasion || "Everyday")}
    <button class="action primary" type="submit">${piece.id ? "Save changes" : "Add to wardrobe"}</button></form>`);
}

function pieceDetail(piece, shop = false) {
  if (!piece) return;
  show("piece-detail", piece.name, `<div class="stack">${panelPhoto(piece, true)}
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
  show("check-result", "Outfit check", `<div class="stack">${panelPhoto(value, true)}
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
    ${results.length ? productGrid(results.map(({ piece }) => piece), "shop-piece")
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

function dailyLook() {
  const occasion = state.profile.occasions[0] || "Everyday";
  const pieces = styleIdeas(state.pieces, state.profile, occasion, "Cool", "")[0] || [];
  const isSample = pieces.every(piece => piece.sample);
  const name = isSample && !state.profile.complete ? "Denim & soft layers" : labelForLook(pieces, occasion);
  return { name, occasion, pieces, isSample };
}

function daily() {
  const { name, occasion, pieces } = dailyLook();
  return { name, occasion, layout: arrangement(pieces.map(piece => piece.id), item) };
}

function openBoard(outfit = {}, savedId) {
  finishNudge();
  draft = new OutfitDraft(outfit, savedId, "Everyday");
  go("studio");
}

function editBoard(edit) {
  finishNudge();
  const before = structuredClone(draft.layout);
  edit();
  draft.remember(before);
  render();
}

function history(redo) {
  finishNudge();
  if (draft.restore(redo)) render();
}

function showPicker(swap) {
  const choices = state.pieces.filter(piece => !draft.layout.some(slot => slot.id === piece.id));
  show("picker", swap ? "Choose a replacement" : "Add pieces", `<div class="stack">
    ${choices.length ? productGrid(choices, swap ? "swap-pick" : "pick")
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
  if (setupStep < profileSteps.length - 1) {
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
    $("#brands").innerHTML = brandOptions(setupProfile, brandQuery);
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
    const outfit = { id, name: clean(draft.name, boardRules.outfit_name_limit) || "Untitled outfit", occasion: draft.occasion, layout: structuredClone(draft.layout) };
    const originalDraft = draft;
    if (await change(next => {
      const index = next.outfits.findIndex(entry => entry.id === id);
      if (index < 0) next.outfits.unshift(outfit);
      else next.outfits[index] = { ...next.outfits[index], ...outfit };
    }, "Outfit saved") && draft === originalDraft) {
      draft.savedId = id;
      if (JSON.stringify(draft.layout) === JSON.stringify(outfit.layout) &&
          (!draft.name || clean(draft.name, boardRules.outfit_name_limit) === outfit.name) && draft.occasion === outfit.occasion) {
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
    if (draft.full) { announce("Remove or swap a piece before adding more."); return; }
    showPicker(false);
  },
  swap: () => showPicker(true),
  pick: value => {
    if (draft.full || draft.layout.some(slot => slot.id === value)) return;
    const piece = item(value);
    if (!piece) return;
    editBoard(() => draft.add(piece));
    if (!draft.full) showPicker(false);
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
      return scaleSlot(slot, Number(value));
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
    case "wardrobe-search": query = event.target.value; $("#collection").innerHTML = collectionGrid(state.pieces, category, query); break;
    case "shop-search": shopQuery = event.target.value; $("#shop-results").innerHTML = shopResults(shopCategory, shopQuery); break;
    case "brand-search": brandQuery = event.target.value; $("#brands").innerHTML = brandOptions(setupProfile, brandQuery); break;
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
    const name = clean(data.get("name"), PIECE_NAME_LIMIT);
    const category = data.get("category");
    if (!name || !category) { sheetError("Enter a name and choose a category."); return; }
    const piece = {
      ...photoDraft, id: photoDraft.id || newId(), sample: photoDraft.sample || false,
      favorite: photoDraft.favorite || false, name, category, color: data.get("color"),
      brand: clean(data.get("brand"), BRAND_NAME_LIMIT), occasion: data.get("occasion"),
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
    draft.remember(drag.before);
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
  draft.remember(nudge);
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
    const size = event.shiftKey ? boardRules.shift_nudge_step : boardRules.nudge_step;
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

async function loadAppData(name) {
  if (native) return native.postMessage({ kind: name });
  const response = await fetch(`${name}.json`, { cache: "no-cache" });
  if (!response.ok) throw new Error(`Could not load ${name}`);
  return response.json();
}

async function start() {
  try {
    const [rules, samples] = await Promise.all([loadAppData("board-rules"), loadAppData("sample-catalog")]);
    setBoardRules(rules);
    setSampleCatalog(samples);
    state = freshWardrobe();
  } catch {
    canSave = false;
    main.innerHTML = empty("Couldn’t open Fitting Room", "Reload the app to try again.");
    return;
  }
  try {
    state = await store.read();
  } catch {
    canSave = false;
    announce("Couldn’t open your wardrobe. Reload the app before making changes.");
  }
  render();
  await Promise.allSettled(Array.from(document.images, image => image.decode()));
  document.body.dataset.ready = "true";
}
start();
