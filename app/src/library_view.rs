use super::*;

impl Studio {
    pub(super) fn wardrobe(&mut self, ui: &mut Ui) {
        let own = self.closet.pieces.iter().filter(|p| !p.sample).count();
        ui.horizontal(|ui| {
            heading(ui, "Wardrobe");
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                if ui.add(primary("+ Add piece")).clicked() {
                    self.piece_form = Some(PieceForm::new());
                }
            });
        });
        ui.label(
            RichText::new(if own == 0 && !self.closet.pieces.is_empty() {
                "Sample collection".into()
            } else {
                format!("{} pieces", self.closet.pieces.len())
            })
            .size(14.0)
            .color(MUTED),
        );
        ui.add_space(25.0);
        let show_feature = ui.available_width() >= 800.0;
        let featured_width = if show_feature { 257.0 } else { 0.0 };
        ui.horizontal_top(|ui| {
            ui.vertical(|ui| {
                let column =
                    (ui.available_width() - featured_width - if show_feature { 22.0 } else { 0.0 })
                        .max(380.0);
                ui.set_width(column);
                ui.horizontal(|ui| {
                    ui.add_sized(
                        [column - 202.0, 33.0],
                        egui::TextEdit::singleline(&mut self.search).hint_text("Search pieces"),
                    );
                    ui.toggle_value(&mut self.favorites, "Favorites");
                    egui::ComboBox::from_id_salt("sort")
                        .selected_text(if self.oldest { "Oldest" } else { "Newest" })
                        .width(72.0)
                        .show_ui(ui, |ui| {
                            ui.selectable_value(&mut self.oldest, false, "Newest");
                            ui.selectable_value(&mut self.oldest, true, "Oldest");
                        });
                });
                ui.horizontal_wrapped(|ui| {
                    if filter_chip(ui, "All pieces", self.category.is_none()) {
                        self.category = None;
                    }
                    for cat in Category::ALL {
                        if filter_chip(ui, cat.label(), self.category == Some(cat)) {
                            self.category = Some(cat);
                        }
                    }
                });
                ui.add_space(10.0);
                let query = self.search.trim().to_lowercase();
                let mut pieces: Vec<_> = self
                    .closet
                    .pieces
                    .iter()
                    .filter(|p| {
                        self.category.is_none_or(|cat| p.category == cat)
                            && (!self.favorites || p.favorite)
                            && (p.name.to_lowercase().contains(&query)
                                || p.color.info().0.to_lowercase().contains(&query))
                    })
                    .cloned()
                    .collect();
                pieces.sort_by_key(|p| {
                    (
                        p.sample,
                        if p.sample || self.oldest {
                            p.id
                        } else {
                            u64::MAX - p.id
                        },
                    )
                });
                if pieces.is_empty() {
                    empty(
                        ui,
                        "No matching pieces",
                        "Clear a filter or add another piece.",
                    );
                    if ui.button("Clear filters").clicked() {
                        self.search.clear();
                        self.category = None;
                        self.favorites = false;
                    }
                }
                let gap = 12.0;
                let cols = if column > 510.0 { 3 } else { 2 };
                let width = (column - (cols - 1) as f32 * gap) / cols as f32;
                egui::ScrollArea::vertical()
                    .id_salt("wardrobe-scroll")
                    .show(ui, |ui| {
                        card_grid(ui, &pieces, cols, gap, 8.0, |ui, piece| {
                            self.piece_card(ui, piece, width);
                        });
                    });
            });
            if show_feature {
                ui.add_space(12.0);
                self.feature(ui, featured_width);
            }
        });
    }
    fn piece_card(&mut self, ui: &mut Ui, piece: &Piece, width: f32) {
        ui.push_id(piece.id, |ui| {
            let height = (width * 0.75).clamp(103.0, 157.0);
            let (rect, _) = ui.allocate_exact_size(vec2(width, height + 53.0), Sense::hover());
            let art_rect = Rect::from_min_size(rect.min, vec2(width, height));
            ui.painter().rect_filled(rect, 9, WHITE);
            ui.painter().rect_filled(
                art_rect,
                9,
                FIELDS[(piece.id.saturating_sub(1) as usize) % FIELDS.len()],
            );
            let photo = self.photo(ui.ctx(), piece);
            art::garment(ui.painter(), art_rect.shrink(11.0), piece, photo);
            let body = ui.interact(rect, ui.id().with("details"), Sense::click());
            let star =
                Rect::from_min_size(art_rect.right_top() + vec2(-35.0, 8.0), vec2(27.0, 27.0));
            let favorite = ui.interact(star, ui.id().with("favorite"), Sense::click());
            let clip = ui.painter().with_clip_rect(rect.shrink(9.0));
            clip.text(
                pos2(rect.left() + 11.0, art_rect.bottom() + 9.0),
                Align2::LEFT_TOP,
                &piece.name,
                FontId::proportional(14.0),
                INK,
            );
            clip.text(
                pos2(rect.left() + 11.0, art_rect.bottom() + 29.0),
                Align2::LEFT_TOP,
                format!("{} · {}", piece.category.label(), piece.color.info().0),
                FontId::proportional(11.5),
                MUTED,
            );
            if body.hovered() {
                ui.painter()
                    .rect_stroke(rect, 9, Stroke::new(1.0, ACCENT), StrokeKind::Inside);
            }
            ui.painter().circle_filled(star.center(), 12.0, WHITE);
            draw_heart(ui, star.center(), piece.favorite);
            if favorite.clicked() {
                self.toggle_favorite(piece.id);
            } else if body.clicked() {
                self.piece_form = Some(PieceForm {
                    piece: piece.clone(),
                    pending_photo: None,
                    remove: false,
                });
            }
            favorite.on_hover_text(if piece.favorite {
                "Remove from favorites"
            } else {
                "Add to favorites"
            });
            body.on_hover_text(&piece.name);
        });
    }
    fn feature(&mut self, ui: &mut Ui, width: f32) {
        ui.vertical(|ui| {
            ui.set_width(width);
            ui.label(RichText::new("Saved outfit").size(17.0).strong().color(INK));
            ui.add_space(6.0);
            if !self.closet.outfits.is_empty() {
                let index = self.highlighted % self.closet.outfits.len();
                let outfit = self.closet.outfits[index].clone();
                let (canvas, response) = ui.allocate_exact_size(vec2(width, 264.0), Sense::click());
                ui.painter().rect_filled(canvas, 12, TINT);
                let board = Rect::from_center_size(
                    canvas.center(),
                    vec2(width - 27.0, (width - 27.0) / RULES.aspect_ratio),
                );
                self.outfit_art(ui, board, &outfit.layout);
                if response.clicked() {
                    self.open_editor(outfit.clone());
                }
                ui.horizontal(|ui| {
                    ui.label(RichText::new(&outfit.name).size(16.0).strong().color(INK));
                    if self.closet.outfits.len() > 1 {
                        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                            if ui.button("Next").clicked() {
                                self.highlighted = (index + 1) % self.closet.outfits.len();
                            }
                        });
                    }
                });
                ui.label(
                    RichText::new(format!(
                        "{} pieces · {}",
                        outfit.layout.len(),
                        outfit.occasion.label()
                    ))
                    .small()
                    .color(MUTED),
                );
                ui.add_space(8.0);
                if ui.button("Open in studio").clicked() {
                    self.open_editor(outfit);
                }
                ui.add_space(22.0);
                ui.separator();
                ui.add_space(10.0);
            } else {
                ui.label("Your saved outfits will appear here.");
                ui.add_space(10.0);
            }
            if ui.button("Find an outfit idea").clicked() {
                self.page = Page::Ideas;
            }
        });
    }
    pub(super) fn saved(&mut self, ui: &mut Ui) {
        ui.horizontal(|ui| {
            heading(ui, "Saved outfits");
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                if ui.add(primary("Create outfit")).clicked() {
                    self.open_editor(Outfit::default());
                }
                if ui.button("New folder").clicked() {
                    self.folder_name = Some(String::new());
                }
            });
        });
        ui.add_space(19.0);
        ui.horizontal_wrapped(|ui| {
            ui.selectable_value(&mut self.folder, None, "All outfits");
            for name in &self.closet.folders {
                ui.selectable_value(&mut self.folder, Some(name.clone()), name);
            }
        });
        ui.add_space(12.0);
        let outfits: Vec<_> = self
            .closet
            .outfits
            .iter()
            .rev()
            .filter(|o| {
                self.folder
                    .as_ref()
                    .is_none_or(|name| o.folders.contains(name))
            })
            .cloned()
            .collect();
        if outfits.is_empty() {
            empty(
                ui,
                "No outfits here yet",
                "Open the studio to put an outfit together.",
            );
        }
        self.outfit_grid(ui, outfits, false);
    }
    fn outfit_grid(&mut self, ui: &mut Ui, outfits: Vec<Outfit>, ideas: bool) {
        let cols = (ui.available_width() / 195.0).floor().clamp(2.0, 4.0) as usize;
        let width = (ui.available_width() - (cols - 1) as f32 * 14.0) / cols as f32;
        egui::ScrollArea::vertical()
            .id_salt(if ideas {
                "idea-scroll"
            } else {
                "outfit-scroll"
            })
            .show(ui, |ui| {
                card_grid(ui, &outfits, cols, 14.0, 14.0, |ui, outfit| {
                    ui.vertical(|ui| {
                        ui.set_width(width);
                        let (rect, response) =
                            ui.allocate_exact_size(vec2(width, width * 0.84), Sense::click());
                        ui.painter().rect_filled(
                            rect,
                            9,
                            if response.hovered() { TINT } else { FIELDS[1] },
                        );
                        self.outfit_art(ui, rect.shrink(8.0), &outfit.layout);
                        if response.clicked() {
                            self.open_editor(outfit.clone());
                        }
                        ui.label(RichText::new(&outfit.name).strong().color(INK));
                        ui.label(
                            RichText::new(format!(
                                "{} pieces · {}",
                                outfit.layout.len(),
                                outfit.occasion.label()
                            ))
                            .small()
                            .color(MUTED),
                        );
                        if ui
                            .button(if ideas {
                                "Use this outfit"
                            } else {
                                "Edit outfit"
                            })
                            .clicked()
                        {
                            self.open_editor(outfit.clone());
                        }
                    });
                });
            });
    }

    pub(super) fn ideas(&mut self, ui: &mut Ui) {
        heading(ui, "Outfit ideas");
        ui.label(RichText::new("Find combinations in your wardrobe.").color(MUTED));
        ui.add_space(18.0);
        ui.horizontal_wrapped(|ui| {
            occasion(ui, "idea-occasion", &mut self.idea_occasion);
            ui.label("Temperature");
            ui.add(
                egui::DragValue::new(&mut self.temperature)
                    .range(-30..=55)
                    .suffix(" °C"),
            );
            let selected = self
                .pinned
                .and_then(|id| self.closet.get(id))
                .map_or("No pinned piece", |p| &p.name);
            egui::ComboBox::from_id_salt("keep-piece")
                .selected_text(selected)
                .width(152.0)
                .show_ui(ui, |ui| {
                    ui.selectable_value(&mut self.pinned, None, "No pinned piece");
                    for piece in &self.closet.pieces {
                        ui.selectable_value(&mut self.pinned, Some(piece.id), &piece.name);
                    }
                });
            if ui.add(primary("Find ideas")).clicked() {
                self.prepare_ideas();
            }
        });
        ui.add_space(14.0);
        if !self.idea_started {
            let count = self.closet.pieces.iter().filter(|p| !p.sample).count();
            let needs = model::DAILY_MINIMUM.saturating_sub(count);
            ui.horizontal(|ui| {
                if needs == 0 {
                    ui.label("Your wardrobe is ready for daily inspiration.");
                    if ui.button("Get today's outfit").clicked() {
                        self.pinned = None;
                        self.prepare_ideas();
                        if !self.ideas.is_empty() {
                            let days = SystemTime::now()
                                .duration_since(UNIX_EPOCH)
                                .unwrap_or_default()
                                .as_secs()
                                / 86400;
                            let index = days as usize % self.ideas.len();
                            let outfit = self.ideas[index].clone();
                            self.open_editor(Outfit {
                                name: "Today's outfit".into(),
                                occasion: self.idea_occasion,
                                layout: self.closet.tidy(&outfit),
                                ..Outfit::default()
                            });
                        }
                    }
                } else {
                    ui.label(
                        RichText::new(format!(
                            "Add {needs} personal pieces to unlock daily inspiration."
                        ))
                        .color(MUTED),
                    );
                }
            });
        } else if self.ideas.is_empty() {
            empty(
                ui,
                "No ideas yet",
                "Add tops, bottoms or shoes to your wardrobe.",
            );
        } else {
            let pinned_is_sample = self
                .pinned
                .and_then(|id| self.closet.get(id))
                .is_some_and(|p| p.sample);
            if self.closet.pieces.iter().all(|p| p.sample) || pinned_is_sample {
                ui.label(RichText::new("Using sample pieces").small().color(MUTED));
            }
            if self.ideas.iter().any(|ids| {
                !Category::REQUIRED.iter().all(|cat| {
                    ids.iter().any(|id| {
                        self.closet
                            .get(*id)
                            .is_some_and(|piece| piece.category == *cat)
                    })
                })
            }) {
                ui.label(
                    RichText::new("Some combinations need a top, bottoms or shoes.").color(MUTED),
                );
            }
            let ideas = self
                .ideas
                .iter()
                .enumerate()
                .map(|(i, ids)| Outfit {
                    name: format!("{} idea {}", self.idea_occasion.label(), i + 1),
                    occasion: self.idea_occasion,
                    layout: self.closet.tidy(ids),
                    ..Outfit::default()
                })
                .collect();
            self.outfit_grid(ui, ideas, true);
        }
    }
}
