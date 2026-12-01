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

const baseSlots = ["Top", "Bottom", "Shoes"];
const neutral = new Set(["Chalk", "Ink", "Denim", "Sand", "Stone"]);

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
    return (piece.occasion === occasion ? 3 : piece.occasion === "Everyday" ? 1 : -1)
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
