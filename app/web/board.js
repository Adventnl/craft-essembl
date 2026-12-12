"use strict";

let boardRules;
const roleRank = { Top: 0, Layer: 0, Bottom: 1, Shoes: 2, Accessory: 3, Hat: 3 };

function setBoardRules(rules) {
  boardRules = rules;
  document.documentElement.style.setProperty("--board-aspect-ratio", rules.aspect_ratio);
}

function keepInside(slot) {
  const { min_piece_size: min, max_piece_size: max, slot_defaults: [defaultX, defaultY, defaultWidth, defaultHeight] } = boardRules;
  const clamp = (value, low, high, fallback) => Math.min(high, Math.max(low, Number.isFinite(value) ? value : fallback));
  const w = clamp(slot.w, min, max, defaultWidth);
  const h = clamp(slot.h, min, max, defaultHeight);
  return { id: slot.id, w, h, x: clamp(slot.x, w / 2, 100 - w / 2, defaultX), y: clamp(slot.y, h / 2, 100 - h / 2, defaultY) };
}

function scaleSlot(slot, amount) {
  const { min_piece_size: min, max_piece_size: max } = boardRules;
  const scale = Math.max(min / Math.min(slot.w, slot.h), Math.min(max / Math.max(slot.w, slot.h), amount));
  return keepInside({ ...slot, w: slot.w * scale, h: slot.h * scale });
}

class OutfitDraft {
  constructor(outfit, savedId, defaultOccasion) {
    this.name = outfit.name || "";
    this.occasion = outfit.occasion || defaultOccasion;
    this.layout = structuredClone(outfit.layout || []);
    this.savedId = savedId;
    this.selected = undefined;
    this.undo = [];
    this.redo = [];
    this.dirty = false;
  }

  remember(before) {
    const precision = boardRules.history_precision;
    const unchanged = before.length === this.layout.length && before.every((slot, i) => {
      const other = this.layout[i];
      return slot.id === other.id && ["x", "y", "w", "h"].every(key =>
        Math.round(slot[key] * precision) === Math.round(other[key] * precision));
    });
    if (unchanged) return;
    this.undo.push(before);
    if (this.undo.length > boardRules.history_limit) this.undo.shift();
    this.redo = [];
    this.dirty = true;
  }

  restore(redo) {
    const from = redo ? this.redo : this.undo;
    const to = redo ? this.undo : this.redo;
    if (!from.length) return false;
    to.push(this.layout);
    this.layout = from.pop();
    this.dirty = true;
    this.selected = undefined;
    return true;
  }

  get full() {
    return this.layout.length >= boardRules.piece_limit;
  }

  add(piece, batchIndex = 0) {
    if (this.full || this.layout.some(slot => slot.id === piece.id)) return false;
    const bounds = this.layout.length ? boardRules.additional_piece : firstPlacement(piece);
    const offset = 4 * (batchIndex % 3);
    const [x, y, w, h] = bounds;
    this.layout.push(keepInside(placement(piece.id, [x + offset, y + offset, w, h])));
    this.selected = piece.id;
    return true;
  }
}

function placement(id, [x, y, w, h]) {
  return { id, x, y, w, h };
}

function firstPlacement(piece) {
  return roleRank[piece.category] === 0 ? boardRules.first_upper : boardRules.first_other;
}

function arrangement(ids, lookup) {
  const ordered = [...new Set(ids)].slice(0, boardRules.piece_limit).map(lookup).filter(Boolean)
    .sort((a, b) => roleRank[a.category] - roleRank[b.category]);
  if (ordered.length < 2) {
    return ordered.map(piece => placement(piece.id, firstPlacement(piece)));
  }
  if (ordered.length === 2) {
    return ordered.map((piece, index) => placement(piece.id, index ? boardRules.first_other : boardRules.first_upper));
  }
  const { arrangement_slots: boxes, grid_columns: columns, grid_width: width, grid_height: height } = boardRules;
  if (ordered.length > boxes.length) {
    const rows = Math.ceil(ordered.length / columns);
    return ordered.map((piece, index) => placement(piece.id, [
      (index % columns + .5) * 100 / columns, (Math.floor(index / columns) + .5) * 100 / rows, width / columns, height / rows,
    ]));
  }
  const hasBottoms = ordered.some(piece => piece.category === "Bottom");
  const hasClothing = ordered.some(piece => roleRank[piece.category] < 2);
  const free = boxes.map(() => true);
  const assigned = ordered.map(piece => {
    const preferred = {
      Bottom: 1, Shoes: 2, Top: free[0] ? 0 : !hasBottoms && free[1] ? 1 : 3,
      Layer: free[0] ? 0 : !hasBottoms && free[1] ? 1 : 3,
      Hat: hasClothing ? (!hasBottoms && free[1] ? 1 : 4) : -1,
      Accessory: hasClothing ? (!hasBottoms && free[1] ? 1 : 4) : -1,
    };
    const index = free[preferred[piece.category]] ? preferred[piece.category] : free.indexOf(true);
    free[index] = false;
    return index;
  });
  return ordered.map((piece, i) => {
    const index = assigned[i];
    return placement(piece.id, index === 1 && !free[3] && piece.category === "Bottom"
      ? boardRules.layered_bottom : boxes[index]);
  });
}
