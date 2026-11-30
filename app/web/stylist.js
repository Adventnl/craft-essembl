"use strict";

const categories = {
  Top: "Tops", Bottom: "Bottoms", Layer: "Layers", Shoes: "Shoes", Hat: "Hats", Accessory: "Accessories",
};
const colors = {
  Chalk: "Ivory", Ink: "Black", Denim: "Blue", Moss: "Olive", Clay: "Brown",
  Sand: "Beige", Plum: "Burgundy", Stone: "Gray",
};
const occasions = {
  Everyday: "Everyday", Work: "Work", Evening: "Evening", Outdoors: "Outdoors",
};
const styles = {
  Minimal: "Clean lines and neutrals",
  Classic: "Tailored and timeless",
  Streetwear: "Relaxed layers",
  "Soft tailoring": "Easy structure",
  Vintage: "Texture and character",
  Sporty: "Comfort and movement",
};
const brands = [
  "Acne Studios", "Adidas", "A.P.C.", "Arket", "ASOS", "Carhartt WIP", "COS", "Everlane",
  "Ganni", "Levi’s", "Mango", "Massimo Dutti", "New Balance", "Nike", "Patagonia", "Uniqlo", "Zara",
];
const catalog = [
  ["Canvas chore jacket", "Layer", "Ink", "Outdoors", "jacket", ["Vintage", "Streetwear"]],
  ["Ribbed crewneck", "Top", "Chalk", "Everyday", "sweater", ["Minimal", "Classic"]],
  ["Straight-leg jeans", "Bottom", "Denim", "Everyday", "jeans", ["Classic", "Vintage", "Streetwear"]],
  ["Suede trainers", "Shoes", "Chalk", "Everyday", "sneakers", ["Sporty", "Minimal", "Streetwear"]],
  ["Leather shoulder bag", "Accessory", "Clay", "Work", "bag", ["Classic", "Vintage"]],
  ["Leather strap watch", "Accessory", "Clay", "Work", "watch", ["Classic", "Soft tailoring"]],
  ["Washed cotton tee", "Top", "Plum", "Everyday", "tee", ["Streetwear", "Sporty", "Vintage"]],
  ["Pleated trousers", "Bottom", "Sand", "Work", "trousers", ["Soft tailoring", "Minimal", "Classic"]],
  ["Penny loafers", "Shoes", "Clay", "Evening", "loafers", ["Classic", "Soft tailoring", "Vintage"]],
].map(([name, category, color, occasion, asset, tags], i) => ({
  id: `sample-${i + 1}`, name, category, color, occasion, photo: `pieces/${asset}.webp`, tags, sample: true,
}));

const tasteLooks = [
  ["Ribbed knit & denim", [2, 3, 4]],
  ["Chore jacket & trainers", [1, 7, 3, 4]],
  ["Soft tailoring", [2, 8, 9, 5]],
  ["Washed cotton & denim", [7, 3, 4]],
  ["Knitwear & loafers", [2, 3, 9, 6]],
  ["Easy layers", [1, 2, 8, 4]],
].map(([name, ids]) => ({ name, ids: ids.map(id => catalog[id - 1].id) }));

const baseSlots = ["Top", "Bottom", "Shoes"];
const neutral = new Set(["Chalk", "Ink", "Denim", "Sand", "Stone"]);
const roleRank = { Top: 0, Layer: 0, Bottom: 1, Shoes: 2, Accessory: 3, Hat: 3 };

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

function placement(id, [x, y, w, h]) {
  return { id, x, y, w, h };
}

function firstPlacement(piece) {
  return roleRank[piece.category] === 0 ? [28, 40, 46, 66] : [72, 57, 46, 66];
}

function arrangement(ids, lookup) {
  const ordered = [...new Set(ids)].slice(0, 14).map(lookup).filter(Boolean)
    .sort((a, b) => roleRank[a.category] - roleRank[b.category]);
  if (ordered.length < 2) {
    return ordered.map(piece => placement(piece.id, firstPlacement(piece)));
  }
  if (ordered.length === 2) {
    return ordered.map((piece, index) => placement(piece.id, index ? [72, 57, 46, 66] : [28, 40, 46, 66]));
  }
  if (ordered.length > 5) {
    const rows = Math.ceil(ordered.length / 3);
    return ordered.map((piece, index) => placement(piece.id, [
      (index % 3 + .5) * 100 / 3, (Math.floor(index / 3) + .5) * 100 / rows, 88 / 3, 86 / rows,
    ]));
  }
  const hasBottoms = ordered.some(piece => piece.category === "Bottom");
  const hasClothing = ordered.some(piece => roleRank[piece.category] < 2);
  const free = [true, true, true, true, true];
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
  const boxes = [[28,31,48,52], [72,53,46,65], [28,80,38,30], [74,19,32,30], [45,57,25,23]];
  return ordered.map((piece, i) => {
    const index = assigned[i];
    return placement(piece.id, index === 1 && !free[3] && piece.category === "Bottom"
      ? [72,64,46,58] : boxes[index]);
  });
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
