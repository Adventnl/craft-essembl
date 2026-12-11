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
  Casual: "Casual outing", Formal: "Formal occasion", Business: "Business meeting", Date: "Date night",
  Wedding: "Wedding", Workout: "Workout", Travel: "Travel", Festival: "Festival", Beach: "Beach day", Winter: "Winter outdoors",
};
const occasionGroups = { Casual: "Everyday", Formal: "Evening", Business: "Work", Date: "Evening", Wedding: "Evening",
  Workout: "Outdoors", Travel: "Everyday", Festival: "Outdoors", Beach: "Outdoors", Winter: "Outdoors" };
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
  "Abercrombie", "Aimé Leon Dore", "Alexander McQueen", "American Eagle", "AMI Paris", "Amiri", "Arc’teryx",
  "Awake NY", "Balenciaga", "Balmain", "Burberry", "Calvin Klein", "Champion", "Columbia", "Converse",
  "Decathlon", "Dickies", "Diesel", "Fjällräven", "Gap", "Gucci", "H&M", "Hollister", "Lacoste", "Lululemon",
  "Maison Margiela", "Moncler", "Next", "Palace", "Prada", "Puma", "Ralph Lauren", "Reebok", "Salomon", "Skechers",
  "Stüssy", "Supreme", "The North Face", "Timberland", "Tommy Hilfiger", "Tribord", "Under Armour", "Vans",
];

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
    const weatherFit = piece.conditions?.some(condition => condition === weather || (weather === "Cool" && condition === "Cold"));
    return (piece.occasion === occasion ? 4 : piece.occasion === occasionGroups[occasion] ? 3 : piece.occasion === "Everyday" ? 1 : -1)
      + (weatherFit ? 2 : 0)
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
  return occasions[occasion];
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

function photoContrast(canvas) {
  const x = Math.floor(canvas.width * .25);
  const y = Math.floor(canvas.height * .2);
  const { data } = canvas.getContext("2d").getImageData(x, y, Math.max(1, canvas.width - 2 * x), Math.max(1, canvas.height - 2 * y));
  const tones = [];
  for (let i = 0; i < data.length; i += 64) {
    tones.push(.2126 * data[i] + .7152 * data[i + 1] + .0722 * data[i + 2]);
  }
  tones.sort((a, b) => a - b);
  return tones[Math.floor((tones.length - 1) * .85)] - tones[Math.floor((tones.length - 1) * .15)];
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
