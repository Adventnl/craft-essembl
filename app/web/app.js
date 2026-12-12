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
let wardrobeSelected;
let favoriteFilter = false;
let dailyIndex = 0;
let pickerQuery = "";
let pickerCategory = "All";
let pickerSelected = new Set();
let pickerSwap = false;
let setupStep = 0;
let setupProfile;
let setupIndex = 0;
let setupBasics = new Set();
let brandQuery = "";
let basicsQuery = "";
let draft;
let drag;
let nudge;
let ideaRequest = { occasion: "Everyday", weather: "Cool", pin: "" };
let ideas = [];
let ideaIndex = 0;
let sheetType = "";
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
    wardrobe: () => wardrobeView(state, wardrobeTab, category, query, item, favoriteFilter, wardrobeSelected),
    studio: () => studioView(draft, item),
    shop: () => shopView(shopCategory, shopQuery),
    setup: () => setupView(setupStep, setupProfile, setupIndex, setupBasics, brandQuery, basicsQuery, item),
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
  if (next !== "wardrobe") wardrobeSelected = undefined;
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
      ${btn("choose-occasion", occasions[ideaRequest.occasion], "", { value: "ideas", title: "Choose occasion" })}${select("weather", "Weather", { Cool: "Cool", Mild: "Mild", Warm: "Warm" }, ideaRequest.weather)}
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
  const choices = styleIdeas(state.pieces, state.profile, occasion, "Cool", "");
  const pieces = choices[dailyIndex % choices.length] || [];
  const isSample = pieces.every(piece => piece.sample);
  const name = dailyIndex === 0 && isSample && !state.profile.complete ? "Denim & soft layers" : labelForLook(pieces, occasion);
  return { name, occasion, pieces, isSample, alternatives: choices.length > 1 };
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

function pickerResults() {
  const available = state.pieces.filter(piece => !draft.layout.some(slot => slot.id === piece.id)
    && (pickerCategory === "All" || piece.category === pickerCategory) && matchesPiece(piece, pickerQuery));
  return available.length ? productGrid(available, pickerSwap ? "swap-pick" : "pick", pickerSwap ? undefined : pickerSelected)
    : "<p>No matching pieces.</p>";
}

function pickerAction() {
  const count = pickerSelected.size;
  return primary("add-picked", `Add ${count} ${count === 1 ? "piece" : "pieces"}`, "plus", { disabled: !count });
}

function showPicker(swap) {
  pickerSwap = swap;
  pickerQuery = "";
  pickerCategory = "All";
  pickerSelected = new Set();
  show("picker", swap ? "Choose a replacement" : "Choose your pieces", `<div class="stack">
    ${search("Search your wardrobe", "picker-search")}
    <div id="picker-categories">${categoryFilters("picker-category", pickerCategory)}</div>
    <div id="picker-results">${pickerResults()}</div>
    ${swap ? "" : `<div id="picker-action">${pickerAction()}</div>`}
    ${state.pieces.length ? "" : primary("add", "Add clothes", "camera")}</div>`);
}

function occasionOptions(query = "") {
  return Object.entries(occasions).filter(([, label]) => label.toLowerCase().includes(query.trim().toLowerCase()))
    .map(([id, label]) => btn("apply-occasion", label, "", { value: id })).join("") || "<p>No matching occasions.</p>";
}

function showOccasions(target) {
  show("occasion", "What’s it for?", `<div class="stack">${search("Search occasions", "occasion-search")}
    <div id="occasion-results" class="field-grid" data-target="${target}">${occasionOptions()}</div></div>`);
}

function refreshCollection() {
  $("#collection").innerHTML = collectionGrid(state.pieces, category, query, favoriteFilter, wardrobeSelected);
}

async function removePieces(ids) {
  if (savingCount) return;
  const removed = new Set(ids);
  if (await change(next => {
    next.pieces = next.pieces.filter(piece => !removed.has(piece.id));
    for (const outfit of next.outfits) outfit.layout = outfit.layout.filter(slot => !removed.has(slot.id));
  }, removed.size === 1 ? "Piece removed" : "Pieces removed")) {
    if (draft) {
      const layout = draft.layout.filter(slot => !removed.has(slot.id));
      draft.dirty ||= layout.length !== draft.layout.length;
      draft.layout = layout;
      draft.undo = [];
      draft.redo = [];
      if (removed.has(draft.selected)) draft.selected = undefined;
    }
    wardrobeSelected = undefined;
    sheet.close();
    render();
  }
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
  basicsQuery = "";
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
  "piece-front": value => pieceDetail(item(value)),
  "piece-back": value => pieceDetail(item(value), false, "back"),
  "browse-catalog": () => go("shop"),
  "next-photo": nextPhoto,
  "piece-upload": value => { photoSide = value; const input = $("#piece-upload"); input.value = ""; input.click(); },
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
  "wardrobe-tab": value => { wardrobeSelected = undefined; wardrobeTab = value; render(); },
  "filter-favorites": () => { favoriteFilter = !favoriteFilter; render(); },
  "wardrobe-select": () => { wardrobeSelected = wardrobeSelected ? undefined : new Set(); refreshCollection(); },
  "wardrobe-toggle": (value, button) => {
    if (wardrobeSelected.has(value)) wardrobeSelected.delete(value);
    else wardrobeSelected.add(value);
    refreshCollection();
    $("#collection").querySelector(`[data-value="${CSS.escape(value)}"]`)?.focus();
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
  "daily-next": () => { ++dailyIndex; render(); },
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
  "start-picker": () => { openBoard(); showPicker(false); },
  "choose-occasion": showOccasions,
  "apply-occasion": value => {
    if ($("#occasion-results").dataset.target === "board") {
      draft.dirty ||= draft.occasion !== value;
      draft.occasion = value;
      sheet.close();
      render();
    } else {
      ideaRequest.occasion = value;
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
  "picker-category": value => {
    pickerCategory = value;
    $("#picker-categories").innerHTML = categoryFilters("picker-category", value);
    $("#picker-results").innerHTML = pickerResults();
  },
  pick: value => {
    if (!pickerSelected.delete(value)) {
      if (draft.layout.length + pickerSelected.size < boardRules.piece_limit) {
        pickerSelected.add(value);
      } else {
        sheetError("The board is full. Deselect a piece first.");
        return;
      }
    }
    sheet.querySelector(".error").hidden = true;
    $("#picker-results").innerHTML = pickerResults();
    $("#picker-results").querySelector(`[data-value="${CSS.escape(value)}"]`)?.focus();
    $("#picker-action").innerHTML = pickerAction();
  },
  "add-picked": () => {
    if (!pickerSelected.size) return;
    editBoard(() => [...pickerSelected].forEach((id, index) => {
      const piece = item(id);
      if (piece) draft.add(piece, index);
    }));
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
  const edge = event.target.dataset.cropEdge;
  if (edge && cropDraft) {
    const opposite = { left: "right", right: "left", top: "bottom", bottom: "top" }[edge];
    const { edges } = cropDraft;
    edges[edge] = Math.min(Number(event.target.value), 90 - edges[opposite]);
    event.target.value = edges[edge];
    $("#crop-box").style.inset = `${edges.top}% ${edges.right}% ${edges.bottom}% ${edges.left}%`;
  }
  switch (event.target.id) {
    case "wardrobe-search": query = event.target.value; refreshCollection(); break;
    case "picker-search": pickerQuery = event.target.value; $("#picker-results").innerHTML = pickerResults(); break;
    case "occasion-search": $("#occasion-results").innerHTML = occasionOptions(event.target.value); break;
    case "shop-search": shopQuery = event.target.value; $("#shop-results").innerHTML = shopResults(shopCategory, shopQuery); break;
    case "basics-search": basicsQuery = event.target.value; $("#basics-results").innerHTML = basicsResults(basicsQuery, setupBasics); break;
    case "brand-search": brandQuery = event.target.value; $("#brands").innerHTML = brandOptions(setupProfile, brandQuery); break;
    case "outfit-name": draft.name = event.target.value; draft.dirty = true; break;
  }
});

document.addEventListener("change", event => {
  if (event.target.matches("#library, #capture") && event.target.files[0]) {
    photoQueue = Array.from(event.target.files);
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
    const { labels, cutout, ...photos } = photoDraft;
    const piece = { ...photos, ...details, id: photoDraft.id || newId(), sample: photoDraft.sample || false,
      favorite: photoDraft.favorite || false };
    const editing = Boolean(photoDraft.id);
    if (await change(next => {
      const index = next.pieces.findIndex(entry => entry.id === piece.id);
      if (index < 0) next.pieces.unshift(piece);
      else next.pieces[index] = piece;
    }, editing ? "Piece updated" : "Piece added")) {
      if (editing) { render(); pieceDetail(piece); }
      else if (sheet.open && $("#piece-form") === form) nextPhoto();
      else render();
    }
  }
});

sheet.addEventListener("close", () => {
  if (sheet.open) return;
  stopCamera();
  photoQueue = [];
  photoDraft = photoSide = cropDraft = undefined;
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
