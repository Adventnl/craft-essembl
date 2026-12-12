"use strict";

let photoDraft, photoSide, cropDraft;
let photoQueue = [];
let pieceSide = "front";
let photoPurpose = "closet";
let cameraStream;
let cameraRequest = 0;
let loadingImage = 0;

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
  const category = classifyCategory(labels.join(" ")) || classifyCategory(filename);
  const brand = detectBrand([...(analysis?.text || []), filename], state.profile.brands);
  return { photo: cutout || (trimmed ? photoSource(trimmed) : original),
    original: cutout || trimmed ? original : "", color, category, brand, labels,
    cutout: Boolean(cutout), };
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
    const value = await analyze(canvas, filename, false, purpose === "closet");
    if (!sheet.open || request !== loadingImage) return;
    if (side) {
      photoSide = undefined;
      pieceForm(side === "back" ? { ...piece, backPhoto: value.photo }
        : { ...piece, ...value, crop: undefined, brand: piece.brand || value.brand, category: piece.category || value.category,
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
  favoriteFilter = false;
  wardrobeSelected = undefined;
  go("wardrobe");
}

function pieceFields(form) {
  const data = new FormData(form);
  return {
    name: clean(data.get("name"), PIECE_NAME_LIMIT), category: data.get("category"), color: data.get("color"),
    brand: clean(data.get("brand"), BRAND_NAME_LIMIT), occasion: data.get("occasion"),
    material: clean(data.get("material"), 40), description: clean(data.get("description"), 600),
    conditions: data.getAll("conditions"), patterned: data.has("patterned"), printed: data.has("printed"),
  };
}

const conditions = ["Cold", "Cool", "Warm", "Hot", "Sunny", "Cloudy", "Rainy", "Snowy", "Windy"];

function pieceForm(piece = {}) {
  photoDraft = piece;
  show("piece-form", piece.id ? "Edit piece" : "Review your piece", `<form id="piece-form" class="stack">
    ${piece.photo ? panelPhoto(piece, true) : ""}
    <div class="button-row">${btn("piece-upload", piece.photo ? "Replace front" : "Add photo", "image", { value: "front" })}
      ${piece.photo ? btn("crop", "Crop photo", "edit") : ""}
      ${btn("piece-upload", piece.backPhoto ? "Replace back" : "Add back", "image", { value: "back" })}
      ${native ? btn("piece-upload", "Read brand label", "search", { value: "label" }) : ""}</div>
    <input id="piece-upload" type="file" accept="image/*" hidden>
    <label class="field">Name<input name="name" required maxlength="${PIECE_NAME_LIMIT}" value="${esc(piece.name)}" placeholder="e.g. Blue linen shirt"></label>
    <div class="field-grid">${select("category", "Category", { "": "Choose a category", ...categories }, piece.category || "")}
    ${select("color", "Color", colors, piece.color || "Chalk")}</div>
    <div class="field-grid"><label class="field">Brand<input name="brand" maxlength="${BRAND_NAME_LIMIT}" value="${esc(piece.brand)}" list="favorite-brands">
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
  const edges = photoDraft.crop || { left: 0, top: 0, right: 0, bottom: 0 };
  cropDraft = { source, edges: { ...edges } };
  show("crop", "Crop photo", `<div class="stack">
    <div class="crop-preview"><img src="${source}" alt="Original photo"><div id="crop-box" style="inset:${edges.top}% ${edges.right}% ${edges.bottom}% ${edges.left}%" aria-hidden="true"></div></div>
    <div class="field-grid">${Object.keys(cropDraft.edges).map(edge => `<label class="field">Trim ${edge}
      <input type="range" data-crop-edge="${edge}" min="0" max="85" value="${edges[edge]}"></label>`).join("")}</div>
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
    pieceForm({ ...piece, ...value, original: source, crop: edges, brand: piece.brand || value.brand, category: piece.category || value.category,
      name: piece.name || suggestedName(value.color, value.category), color: piece.color || value.color });
    if (isolate && !value.cutout) sheetError("Couldn’t isolate the piece. Your crop is ready.");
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
    ${side === "back" && !piece.backPhoto ? '<div class="panel-photo"><p>No back photo yet.</p></div>'
      : panelPhoto(side === "back" ? { ...piece, photo: piece.backPhoto } : piece, true)}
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

function showPurchase(value) {
  const owned = state.pieces.filter(piece => !piece.sample);
  const similar = value.category ? owned.filter(piece => piece.category === value.category && piece.color === value.color) : [];
  const matches = value.category ? owned
    .filter(piece => piece.category !== value.category && (piece.color === value.color || neutral.has(piece.color)))
    .slice(0, 3) : [];
  const missingRole = value.category && !owned.some(piece => piece.category === value.category);
  const title = !owned.length ? "Add clothes to compare" : !value.category ? "Couldn’t identify the category" : similar.length ? "You own something similar"
    : missingRole ? "Fills a gap in your wardrobe" : matches.length ? "Works with pieces you own" : "No close matches yet";
  show("purchase", title, `<div class="stack">
    ${panelPhoto(value)}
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
    ${results.length ? productGrid(results.map(({ piece }) => piece), "shop-piece")
      : btn("capture", "Try another photo", "camera", { value: "find" })}
    </div>`);
}

function classifyCategory(text) {
  const patterns = [
    ["Shoes", /sneaker|shoe|loafers?|boots?|footwear|sandal|trainer/],
    ["Bottom", /jeans|denim pants|chino|trouser|shorts|skirt|pants|leggings|bottom/],
    ["Layer", /jacket|coat|blazer|cardigan|outerwear|parka|hoodie/],
    ["Hat", /hat|beanie|cap\b|headwear/],
    ["Accessory", /bag\b|handbag|belt|wristwatch|watch\b|scarf|purse|jewelry|sunglass/],
    ["Top", /t.?shirt|shirt|sweater|blouse|jersey|pullover|knit|tank.?top|apparel|clothing/],
  ];
  return patterns.find(([, re]) => re.test(text.toLowerCase()))?.[0];
}

function colorFromImage(canvas) {
  const palette = {
    Chalk: [226, 219, 199], Ink: [41, 40, 43], Denim: [63, 91, 143], Moss: [96, 106, 64],
    Clay: [119, 70, 50], Sand: [174, 144, 113], Plum: [126, 61, 84], Stone: [126, 126, 128],
  };
  const x = Math.floor(canvas.width * .3);
  const y = Math.floor(canvas.height * .3);
  const data = canvas.getContext("2d").getImageData(x, y, Math.max(1, Math.floor(canvas.width * .4)), Math.max(1, Math.floor(canvas.height * .4))).data;
  const counts = Object.fromEntries(Object.keys(palette).map(color => [color, 0]));
  for (let i = 0; i < data.length; i += 32) {
    const [r, g, b, alpha] = data.subarray(i, i + 4);
    if (alpha < 180 || Math.min(r, g, b) > 246) continue;
    const nearest = Object.entries(palette).reduce(([best, distance], [color, reference]) => {
      const next = (r - reference[0]) ** 2 + (g - reference[1]) ** 2 + (b - reference[2]) ** 2;
      return next < distance ? [color, next] : [best, distance];
    }, ["Chalk", Infinity])[0];
    ++counts[nearest];
  }
  return Object.entries(counts).sort((a, b) => b[1] - a[1])[0][0];
}

function detectBrand(sources, favorites) {
  const words = value => String(value).normalize("NFKD").replace(/[\u0300-\u036f’']/g, "")
    .toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
  const names = [...new Set([...brands, ...favorites])].sort((a, b) => b.length - a.length);
  for (const source of sources) {
    const text = ` ${words(source)} `;
    const match = names.find(name => {
      const key = words(name);
      return key.length >= 2 && (text.includes(` ${key} `)
        || (name === "A.P.C." && text.includes(" apc ")));
    });
    if (match) return match;
  }
}

function cropImage(image, width, height, [left, top, right, bottom]) {
  const x = Math.min(width - 1, Math.round(width * left));
  const y = Math.min(height - 1, Math.round(height * top));
  const crop = document.createElement("canvas");
  crop.width = Math.max(1, Math.round(width * right) - x);
  crop.height = Math.max(1, Math.round(height * bottom) - y);
  crop.getContext("2d").drawImage(image, x, y, crop.width, crop.height, 0, 0, crop.width, crop.height);
  return crop;
}

function autoCropGarment(canvas) {
  // Crop a centered, continuous color region when no foreground mask is available.
  const sample = document.createElement("canvas");
  const ratio = 120 / Math.max(canvas.width, canvas.height);
  const width = sample.width = Math.max(1, Math.round(canvas.width * ratio));
  const height = sample.height = Math.max(1, Math.round(canvas.height * ratio));
  if (Math.min(width, height) < 18) return null;
  const ctx = sample.getContext("2d", { willReadFrequently: true });
  ctx.drawImage(canvas, 0, 0, width, height);
  const pixels = ctx.getImageData(0, 0, width, height).data;
  const swatches = [[], [], []];
  for (let y = Math.floor(height * .46); y < height * .59; y++) {
    for (let x = Math.floor(width * .42); x < width * .59; x++) {
      const offset = 4 * (y * width + x);
      swatches.forEach((channel, index) => channel.push(pixels[offset + index]));
    }
  }
  const tone = swatches.map(channel => channel.sort((a, b) => a - b)[channel.length >> 1]);
  const eligible = index => tone.reduce((distance, v, channel) => distance + (v - pixels[index * 4 + channel]) ** 2, 0) <= 1600;
  const visited = new Uint8Array(width * height);
  const queue = [Math.floor(height / 2) * width + Math.floor(width / 2)];
  let left = width, top = height, right = 0, bottom = 0, area = 0;
  for (let i = 0; i < queue.length; i++) {
    const index = queue[i];
    if (visited[index]) continue;
    visited[index] = 1;
    if (!eligible(index)) continue;
    const x = index % width;
    const y = Math.floor(index / width);
    left = Math.min(left, x);
    top = Math.min(top, y);
    right = Math.max(right, x + 1);
    bottom = Math.max(bottom, y + 1);
    area++;
    if (x > 0) queue.push(index - 1);
    if (x + 1 < width) queue.push(index + 1);
    if (y > 0) queue.push(index - width);
    if (y + 1 < height) queue.push(index + width);
  }
  const bounds = (right - left) * (bottom - top);
  if (area < width * height * .10 || area < bounds * .35 || bounds > width * height * .89) return null;
  const pad = 3;
  return cropImage(canvas, canvas.width, canvas.height, [
    Math.max(0, left - pad) / width, Math.max(0, top - pad) / height,
    Math.min(width, right + pad) / width, Math.min(height, bottom + pad) / height,
  ]);
}
