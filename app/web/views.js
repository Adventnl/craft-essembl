"use strict";

function todayView({ occasion, pieces, isSample, alternatives, name: title }, { outfits, profile }, dateLabel) {
  const saved = outfits.some(outfit => sameIds(outfit.layout, pieces.map(piece => piece.id)));
  const isOutfit = pieces.length >= 2;
  return heading("Today", `<span class="date">${esc(dateLabel)}</span>`) + `<div class="today-grid">
    ${isOutfit ? `<section class="outfit-feature" aria-label="Today’s outfit">
      <div class="feature-image">${look(pieces)}
        ${round("favorite-look", saved ? "Remove saved outfit" : "Save outfit", "heart", { pressed: saved })}
      </div>
      <div class="feature-info"><h2>${esc(title)}</h2><p>${isSample ? "Sample outfit" : occasions[occasion]} · ${pieces.length} pieces</p>
        <div class="button-row">${primary("today-look", "Open in Studio", "arrow")}${alternatives ? btn("daily-next", "Next look", "arrow", { css: "bare" }) : ""}</div>
      </div>
    </section>` : `<section class="feature-callout"><h2>Build your daily look</h2><p>Add a few pieces you wear often to get ideas from your wardrobe.</p>${primary("add", "Add clothes", "camera")}</section>`}
    <section class="tools-column" aria-label="Style tools">
      ${entry("add", "Add clothes", "Take a photo or pick one from your library", "camera")}
      ${entry("capture", "Check my outfit", "Get a second opinion from a photo", "image", "check")}
      ${entry("setup", profile.complete ? "Edit style profile" : "Find your style", profile.complete ? "Your styles, brands, and preferences" : "Choose the looks you’d actually wear", "sparkle")}
      ${entry("new-board", "Make an outfit", "", "studio")}
    </section></div>`;
}

function sameIds(layout, ids) {
  return layout.length === ids.length && ids.every(id => layout.some(slot => slot.id === id));
}

function categoryFilters(action, current) {
  return `<div class="chips scroll" aria-label="Categories">
    ${[["All", "All"], ...Object.entries(categories)].map(([key, label]) => pill(action, label, key, current === key)).join("")}
  </div>`;
}

function collectionGrid(pieces, category, query, favorites, selected) {
  const matching = pieces.filter(piece => (category === "All" || piece.category === category)
    && (!favorites || piece.favorite) && matchesPiece(piece, query));
  const noMatches = empty(pieces.length ? "No matching pieces" : "Start your wardrobe",
    pieces.length ? "Try another name or category." : "Take a photo of something you wear often.", pieces.length ? "" : primary("add", "Add clothes", "camera"));
  if (!matching.length && !selected) return noMatches;
  return `<div class="list-meta"><span>${matching.length} ${matching.length === 1 ? "piece" : "pieces"}</span>
    ${btn("wardrobe-select", selected ? "Done" : "Select", "", { css: "bare" })}</div>
    ${matching.length ? productGrid(matching, selected ? "wardrobe-toggle" : "piece", selected) : noMatches}
    ${selected ? primary("wardrobe-remove", `Remove selected (${selected.size})`, "", { disabled: !selected.size, css: "action primary block" }) : ""}`;
}

function wardrobeView(state, wardrobeTab, category, query, item, favorites, selected) {
  const names = { pieces: "Pieces", outfits: "Outfits", checks: "Checks" };
  return heading("Wardrobe", round("add", "Add clothes", "plus", { css: "circle primary" }))
    + `<div class="tabs" aria-label="Wardrobe sections">${Object.keys(names).map(key =>
      `<button type="button" data-act="wardrobe-tab" ${attr(key)} aria-pressed="${key === wardrobeTab}">${names[key]} <small>${state[key].length}</small></button>`).join("")}</div>`
    + (wardrobeTab === "pieces" ? `<div class="filter-row">${search("Search your wardrobe", "wardrobe-search", query)}
      ${round("filter-favorites", "Show favorites", "heart", { pressed: favorites })}</div>`
      + categoryFilters("category", category) + `<div id="collection" class="search-results">${collectionGrid(state.pieces, category, query, favorites, selected)}</div>`
    : wardrobeTab === "outfits" ? (state.outfits.length
      ? cardGrid(state.outfits, outfit => productCard("outfit", outfit.id, outfit.name, occasions[outfit.occasion],
        look(outfit.layout.map(slot => item(slot.id)))), "outfit-list")
      : empty("No saved outfits yet", "Save a look from Today or build one in Studio.", primary("new-board", "Make an outfit", "studio")))
    : (state.checks.length ? cardGrid(state.checks, check => productCard("saved-check", check.id, check.name, null, photo(check)), "outfit-list")
      : empty("No outfit checks yet", "Take a photo to get feedback on a look.", primary("capture", "Check an outfit", "camera", { value: "check" }))));
}

function studioView(draft, item) {
  if (draft) return boardView(draft, item);
  const example = catalog.slice(0, 4);
  return heading("Studio") + `<div class="sheet-panel studio-hero"><div><h2>Check your outfit</h2>
    <p>Take a full-length photo for styling feedback.</p>${btn("capture", "Take a photo", "camera", { value: "check" })}</div>
    <div class="shot">${look(example)}</div></div>
    <div class="sheet-panel"><h2>Make an outfit</h2><p>Lay out your own pieces or let the stylist suggest a look.</p><div class="button-row">
      ${primary("ideas", "Outfit ideas", "sparkle")}${btn("start-picker", "Pick pieces", "plus")}</div></div>`;
}

function boardView(draft, item) {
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
    <label class="field">Outfit name<input id="outfit-name" maxlength="${boardRules.outfit_name_limit}" value="${esc(draft.name)}" placeholder="Untitled outfit"></label>
    ${btn("choose-occasion", occasions[draft.occasion], "", { value: "board", title: "Choose occasion" })}
    ${draft.savedId ? btn("delete-outfit", "Delete outfit", "", { css: "bare" }) : ""}
  </div>`;
}

function shopResults(shopCategory, shopQuery) {
  const term = shopQuery.toLowerCase().trim();
  const results = catalog.filter(piece => (shopCategory === "All" || piece.category === shopCategory)
      && [piece.name, categories[piece.category], colors[piece.color]].some(value => value.toLowerCase().includes(term)));
  return results.length ? productGrid(results, "shop-piece")
    : empty("No matching pieces", "Try another name or category.");
}

function shopView(shopCategory, shopQuery) {
  return heading("Shop") + search("Search the sample collection", "shop-search", shopQuery)
    + `<div class="shop-tools">${entry("missing", "What’s missing?", "See which pieces could round out your wardrobe", "sparkle")}
    ${entry("capture", "Find similar from a photo", "Match a photo to the sample collection", "camera", "find")}
    ${entry("capture", "Should I buy this?", "Compare with your wardrobe", "camera", "buy")}</div>`
    + "<h2 class='section-title'>Sample collection</h2>" + categoryFilters("shop-category", shopCategory)
    + `<div id="shop-results" class="search-results">${shopResults(shopCategory, shopQuery)}</div>`;
}

const profileSteps = [
  { key: "styles", title: "What styles do you like?", detail: "Pick a few styles you’d like to see in your outfit ideas." },
  { key: "brands", title: "Which brands do you wear?", detail: "Pick any favorites. You can change them any time." },
  { key: "vote", title: "Would you wear this?", detail: "Your answers help rank future outfit ideas." },
  { key: "basics", title: "Select your basics", detail: "Add pieces you already own, or use your own photos later." },
];

function setupView(setupStep, setupProfile, setupIndex, setupBasics, brandQuery, basicsQuery, item) {
  const { key, title, detail } = profileSteps[setupStep];
  const current = tasteLooks[setupIndex];
  let content;
  switch (key) {
    case "styles":
      content = `<div class="style-options">${Object.entries(styles).map(([key, description]) =>
        `<button type="button" class="style-option" data-act="style" ${attr(key)} aria-pressed="${setupProfile.styles.includes(key)}"><strong>${esc(key)}</strong><small>${esc(description)}</small></button>`).join("")}</div>
        <h2 class="section-title">Dress for</h2><div class="chips">${Object.entries(occasions).map(([key, label]) =>
          pill("occasion", label, key, setupProfile.occasions.includes(key))).join("")}</div>`;
      break;
    case "brands":
      content = search("Search brands", "brand-search", brandQuery) + `<div id="brands" class="brand-results">${brandOptions(setupProfile, brandQuery)}</div>`;
      break;
    case "vote":
      content = `<p class="date taste-count">${setupIndex + 1} of ${tasteLooks.length}</p>
        <figure class="swipe-card">${look(current.ids.map(item))}<figcaption>${esc(current.name)}</figcaption></figure>
        <div class="swipe-actions">${btn("vote", "Pass", "close", { value: -1 })}${primary("vote", "I’d wear it", "check", { value: 1 })}</div>`;
      break;
    case "basics":
      content = search("Search basics", "basics-search", basicsQuery)
        + `<div id="basics-results" class="search-results">${basicsResults(basicsQuery, setupBasics)}</div>`;
      break;
  }
  return `<div class="setup">${progressBar("Style profile progress", setupStep + 1, profileSteps.length)}
    <h1>${esc(title)}</h1><p>${esc(detail)}</p>
    <div class="setup-body">${content}</div>
    ${key === "vote" ? btn("setup-next", "Continue to basics", "", { css: "bare" })
      : primary("setup-next", key === "basics" ? "Save style profile" : "Continue", "", { css: "action primary block" })}
    ${key === "styles" || key === "brands" ? btn("setup-next", "Skip for now", "", { css: "bare" }) : ""}
  </div>`;
}

function basicsResults(query, selected) {
  const matches = catalog.filter(piece => matchesPiece(piece, query));
  return matches.length ? productGrid(matches, "basic", selected) : "<p>No matching basics.</p>";
}

function brandOptions(setupProfile, brandQuery) {
  const term = brandQuery.trim().toLowerCase();
  const choices = [...new Set([...brands, ...setupProfile.brands])].filter(brand => brand.toLowerCase().includes(term));
  if (!choices.length && term) {
    const brand = clean(brandQuery, BRAND_NAME_LIMIT);
    return btn("brand", `Add ${brand}`, "plus", { value: brand });
  }
  return `<div class="chips">${choices.map(brand => pill("brand", brand, brand, setupProfile.brands.includes(brand))).join("")}</div>`;
}
