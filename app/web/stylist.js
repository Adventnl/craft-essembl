"use strict";

const categories = {
  Top: "Tops", Bottom: "Bottoms", Layer: "Layers", Shoes: "Shoes", Hat: "Hats", Accessory: "Accessories",
};
let colors, occasions, styles, brands, catalog, tasteLooks;

function setSampleCatalog(data) {
  ({ colors, occasions, brands, taste_looks: tasteLooks } = data);
  styles = Object.fromEntries(data.styles.map(({ name, description }) => [name, description]));
  catalog = data.pieces.map(({ asset, ...piece }) => ({ ...piece, photo: `pieces/${asset}.webp`, sample: true }));
}

const occasionGroups = { Casual: "Everyday", Formal: "Evening", Business: "Work", Date: "Evening",
  Wedding: "Evening", Workout: "Outdoors", Travel: "Everyday", Festival: "Outdoors", Beach: "Outdoors", Winter: "Outdoors" };
const baseSlots = ["Top", "Bottom", "Shoes"];
const neutral = new Set(["Chalk", "Ink", "Denim", "Sand", "Stone"]);

function matchesPiece(piece, query) {
  const text = [piece.name, piece.brand, piece.material, colors[piece.color], categories[piece.category]]
    .filter(Boolean).join(" ").toLowerCase();
  return query.trim().toLowerCase().split(/\s+/).every(word => text.includes(word));
}

function wardrobeForStyling(pieces, pin) {
  const own = pieces.filter(piece => !piece.sample);
  return own.length && !pieces.find(piece => piece.id === pin)?.sample ? own : pieces;
}

function styleSignals(profile) {
  const weights = new Map((profile.styles || []).map(style => [style, 2.5]));
  const colors = new Map();
  for (const [index, vote] of Object.entries(profile.votes || {})) {
    const look = tasteLooks[index];
    if (!look || !vote) continue;
    for (const id of look.ids) {
      const piece = catalog.find(item => item.id === id);
      for (const tag of piece.tags) weights.set(tag, (weights.get(tag) || 0) + vote * .35);
      colors.set(piece.color, (colors.get(piece.color) || 0) + vote * .2);
    }
  }
  return { weights, colors };
}

function styleIdeas(collection, profile, occasion, weather, pin) {
  const pieces = wardrobeForStyling(collection, pin);
  const pinned = pieces.find(piece => piece.id === pin);
  const signals = styleSignals(profile);
  function scorePiece(piece) {
    return (piece.occasion === occasion ? 3 : piece.occasion === occasionGroups[occasion] ? 2 : piece.occasion === "Everyday" ? 1 : -1)
      + (profile.brands?.includes(piece.brand) ? 2 : 0)
      + (piece.favorite ? 1 : 0)
      + (signals.colors.get(piece.color) || 0)
      + (piece.tags || []).reduce((sum, tag) => sum + (signals.weights.get(tag) || 0), 0);
  }
  const roles = [...baseSlots];
  if (weather === "Cool" || pinned?.category === "Layer") roles.push("Layer");
  if (pinned && !roles.includes(pinned.category)) roles.push(pinned.category);
  let candidates = [{ pieces: [], score: 0 }];
  for (const category of roles) {
    const pool = pinned?.category === category ? [pinned] : pieces
      .filter(piece => piece.category === category)
      .sort((a, b) => scorePiece(b) - scorePiece(a))
      .slice(0, 7);
    if (!pool.length) continue;
    candidates = candidates.flatMap(entry => pool.map(piece => ({
      pieces: [...entry.pieces, piece],
      score: entry.score + scorePiece(piece) - (!neutral.has(piece.color)
        && entry.pieces.some(existing => !neutral.has(existing.color) && existing.color !== piece.color) ? 2 : 0),
    }))).sort((a, b) => b.score - a.score).slice(0, 24);
  }
  return candidates.filter(entry => entry.pieces.length).slice(0, 8).map(entry => entry.pieces);
}

function labelForLook(pieces, occasion) {
  const top = pieces.find(piece => piece.category === "Top");
  const bottom = pieces.find(piece => piece.category === "Bottom");
  if (top && bottom) {
    const label = /jeans/i.test(bottom.name) ? "Denim" : colors[bottom.color] || "Tailoring";
    return `${label} & ${colors[top.color]?.toLowerCase() || "layers"}`;
  }
  return `${occasions[occasion]} edit`;
}

function missingPieces(pieces) {
  const owned = wardrobeForStyling(pieces);
  const represented = new Set(owned.map(piece => piece.category));
  const missing = baseSlots.filter(category => !represented.has(category));
  if (missing.length) return missing.map(category => categories[category]);
  const counts = baseSlots.map(category => [category, owned.filter(piece => piece.category === category).length]);
  counts.sort((a, b) => a[1] - b[1]);
  return [`More ${categories[counts[0][0]].toLowerCase()}`];
}
