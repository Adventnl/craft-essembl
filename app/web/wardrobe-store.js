"use strict";

const PIECE_NAME_LIMIT = 60;
const BRAND_NAME_LIMIT = 40;
const clean = (value, length) => String(value ?? "").trim().replace(/\s+/g, " ").slice(0, length);
const validOption = (value, options, fallback) => Object.hasOwn(options, value) ? value : fallback;
const freshProfile = () => ({ styles: [], brands: [], occasions: [], votes: {}, complete: false });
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

function normalizeCrop(edges) {
  if (!edges) return undefined;
  const { left, top, right, bottom } = edges;
  return [left, top, right, bottom].every(value => Number.isInteger(value) && value >= 0 && value <= 85)
    && left + right <= 90 && top + bottom <= 90 ? { left, top, right, bottom } : undefined;
}

function normalizeWardrobe(saved) {
  if (saved == null) return freshWardrobe();
  if (!Array.isArray(saved.pieces)) throw new Error("Missing wardrobe pieces");
  return {
    pieces: saved.pieces.filter(piece => piece && piece.id != null).map(piece => ({
      ...piece, id: String(piece.id), photo: safePhoto(piece.photo),
      original: safePhoto(piece.original), backPhoto: safePhoto(piece.backPhoto),
      material: clean(piece.material, 40), description: clean(piece.description, 600),
      conditions: Array.isArray(piece.conditions) ? piece.conditions.filter(value => conditions.includes(value)) : [],
      crop: normalizeCrop(piece.crop),
      name: clean(piece.name, PIECE_NAME_LIMIT), category: validOption(piece.category, categories, "Top"),
      color: validOption(piece.color, colors, "Chalk"), occasion: validOption(piece.occasion, occasions, "Everyday"),
      tags: Array.isArray(piece.tags) ? piece.tags.filter(tag => Object.hasOwn(styles, tag)) : [],
    })),
    outfits: (Array.isArray(saved.outfits) ? saved.outfits : []).filter(outfit => Array.isArray(outfit?.layout)).map(outfit => ({
      ...outfit, id: String(outfit.id), name: clean(outfit.name, boardRules.outfit_name_limit),
      occasion: validOption(outfit.occasion, occasions, "Everyday"),
      layout: outfit.layout.filter(slot => slot && (slot.id ?? slot.piece) != null).slice(0, boardRules.piece_limit).map(slot => keepInside({
        id: String(slot.id ?? slot.piece), x: slot.x, y: slot.y, w: slot.w ?? slot.width, h: slot.h ?? slot.height,
      })),
    })),
    checks: (Array.isArray(saved.checks) ? saved.checks : []).filter(check => check?.id != null).map(check => ({
      ...check, id: String(check.id), photo: safePhoto(check.photo),
    })),
    folders: Array.isArray(saved.folders) ? saved.folders : [],
    profile: {
      styles: Array.isArray(saved.profile?.styles) ? saved.profile.styles.filter(style => Object.hasOwn(styles, style)) : [],
      brands: Array.isArray(saved.profile?.brands) ? saved.profile.brands.map(brand => clean(brand, BRAND_NAME_LIMIT)).filter(Boolean) : [],
      occasions: Array.isArray(saved.profile?.occasions) ? saved.profile.occasions.filter(occasion => Object.hasOwn(occasions, occasion)) : [],
      votes: saved.profile?.votes && typeof saved.profile.votes === "object" ? saved.profile.votes : {},
      complete: saved.profile?.complete === true,
    },
  };
}

function freshWardrobe() {
  return { pieces: structuredClone(catalog), outfits: [], checks: [], folders: [], profile: freshProfile() };
}

class WardrobeStore {
  constructor(native) {
    this.native = native;
  }

  async read() {
    const saved = await (this.native ? this.native.postMessage({ kind: "load" }) : browserStore("state"));
    return normalizeWardrobe(saved);
  }

  async write(state) {
    if (this.native) await this.native.postMessage({ kind: "save", state });
    else await browserStore("state", state);
  }
}
