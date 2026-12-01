use super::*;

impl Studio {
    pub(super) fn studio(&mut self, ui: &mut Ui) {
        ui.horizontal(|ui| {
            heading(ui, "Outfit studio");
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                let enabled = !self.editor.outfit.layout.is_empty();
                if ui.add_enabled(enabled, primary("Save outfit")).clicked() {
                    self.save_outfit();
                }
                if ui.button("New outfit").clicked() {
                    self.open_editor(Outfit::default());
                }
            });
        });
        ui.add_space(13.0);
        ui.horizontal_wrapped(|ui| {
            if ui
                .add_sized(
                    [222.0, 32.0],
                    egui::TextEdit::singleline(&mut self.editor.outfit.name)
                        .hint_text("Outfit name"),
                )
                .changed()
            {
                self.editor_changed = true;
            }
            if occasion(ui, "edit-occasion", &mut self.editor.outfit.occasion) {
                self.editor_changed = true;
            }
            egui::ComboBox::from_id_salt("edit-folder")
                .selected_text(if self.editor.outfit.folders.is_empty() {
                    "Folders".into()
                } else {
                    self.editor.outfit.folders.join(", ")
                })
                .show_ui(ui, |ui| {
                    for name in &self.closet.folders {
                        let mut includes = self.editor.outfit.folders.contains(name);
                        if ui.checkbox(&mut includes, name).changed() {
                            if includes {
                                self.editor.outfit.folders.push(name.clone());
                            } else {
                                self.editor.outfit.folders.retain(|folder| folder != name);
                            }
                            self.editor_changed = true;
                        }
                    }
                    if ui.button("New folder").clicked() {
                        self.folder_name = Some(String::new());
                    }
                });
        });
        ui.add_space(12.0);
        ui.horizontal_wrapped(|ui| {
            let at_limit = self.editor.outfit.layout.len() >= RULES.piece_limit;
            if ui
                .add_enabled(!at_limit, Button::new("Add pieces"))
                .on_disabled_hover_text(format!(
                    "The board holds up to {} pieces.",
                    RULES.piece_limit
                ))
                .clicked()
            {
                self.picker = true;
                self.picker_search.clear();
            }
            if ui
                .add_enabled(self.editor.can_undo(), Button::new("Undo"))
                .clicked()
            {
                self.restore(false);
            }
            if ui
                .add_enabled(self.editor.can_redo(), Button::new("Redo"))
                .clicked()
            {
                self.restore(true);
            }
            if ui
                .add_enabled(self.editor.outfit.layout.len() > 1, Button::new("Arrange"))
                .clicked()
            {
                let ids: Vec<_> = self.editor.outfit.layout.iter().map(|p| p.piece).collect();
                self.editor.selected = None;
                self.editor_changed |= self.editor.replace(self.closet.tidy(&ids));
            }
            if ui
                .add_enabled(
                    !self.editor.outfit.layout.is_empty() && self.export.is_none(),
                    Button::new("Export PNG"),
                )
                .clicked()
            {
                match choose_export() {
                    Ok(Some(path)) => self.export = Some((path, Rect::NOTHING)),
                    Ok(None) => {}
                    Err(err) => self.notice = format!("Couldn't open the save dialog. {err}"),
                }
            }
        });
        ui.add_space(7.0);
        self.board_canvas(ui);
        self.selected_piece_tools(ui);
        self.board_dialogs(ui);
    }

    fn board_canvas(&mut self, ui: &mut Ui) {
        let board_height = (ui.available_height() - 76.0)
            .min(ui.available_width() / RULES.aspect_ratio)
            .clamp(190.0, 570.0);
        let (board, response) = ui.allocate_exact_size(
            vec2(board_height * RULES.aspect_ratio, board_height),
            Sense::click_and_drag(),
        );
        ui.painter().rect_filled(board, 11, FIELDS[1]);
        for i in 1..6 {
            let x = board.left() + i as f32 * board.width() / 6.0;
            let y = board.top() + i as f32 * board.height() / 6.0;
            let stroke = Stroke::new(0.6, Color32::from_rgb(223, 217, 205));
            ui.painter().line_segment(
                [pos2(x, board.top() + 1.0), pos2(x, board.bottom() - 1.0)],
                stroke,
            );
            ui.painter().line_segment(
                [pos2(board.left() + 1.0, y), pos2(board.right() - 1.0, y)],
                stroke,
            );
        }
        if self.editor.outfit.layout.is_empty() {
            ui.painter().text(
                board.center(),
                Align2::CENTER_CENTER,
                "Add pieces to start your outfit",
                FontId::proportional(16.0),
                MUTED,
            );
        }
        let layout = self.editor.outfit.layout.clone();
        self.outfit_art(ui, board, &layout);
        if self
            .export
            .as_ref()
            .is_some_and(|(_, region)| *region == Rect::NOTHING)
        {
            if let Some((_, region)) = &mut self.export {
                *region = board;
            }
            ui.ctx()
                .send_viewport_cmd(egui::ViewportCommand::Screenshot(egui::UserData::default()));
        }
        let selected = layout
            .iter()
            .find(|p| Some(p.piece) == self.editor.selected);
        if let Some(slot) = selected.filter(|_| self.export.is_none()) {
            let rect = placement_rect(board, slot);
            ui.painter()
                .rect_stroke(rect, 6, Stroke::new(1.5, ACCENT), StrokeKind::Inside);
            ui.painter()
                .circle_filled(rect.right_bottom() - vec2(5.0, 5.0), 4.0, ACCENT);
        }
        if response.drag_started() {
            self.editor.finish_nudge();
            response.request_focus();
            let origin = ui.input(|i| i.pointer.press_origin());
            self.drag = origin.and_then(|origin| {
                let handle = selected.filter(|p| resize_handle(board, p).contains(origin));
                let hit = handle.or_else(|| {
                    layout
                        .iter()
                        .rfind(|slot| placement_rect(board, slot).contains(origin))
                })?;
                Some(CanvasDrag {
                    origin,
                    start: hit.clone(),
                    before: layout.clone(),
                    resize: handle.is_some(),
                })
            });
            self.editor.selected = self.drag.as_ref().map(|drag| drag.start.piece);
        }
        if response.dragged() || response.drag_stopped() {
            let pointer = ui.input(|i| i.pointer.latest_pos());
            if let Some((drag, pointer)) = self.drag.as_ref().zip(pointer) {
                if let Some(piece) = self
                    .editor
                    .outfit
                    .layout
                    .iter_mut()
                    .find(|p| p.piece == drag.start.piece)
                {
                    let delta = pointer - drag.origin;
                    *piece = drag.start.clone();
                    if drag.resize {
                        let dx = delta.x / board.width() * 100.0;
                        piece.resize((drag.start.width + 2.0 * dx) / drag.start.width);
                    } else {
                        piece.x += delta.x / board.width() * 100.0;
                        piece.y += delta.y / board.height() * 100.0;
                        piece.keep_inside();
                    }
                }
            }
        } else if response
            .hover_pos()
            .zip(selected)
            .is_some_and(|(p, slot)| resize_handle(board, slot).contains(p))
        {
            ui.ctx().set_cursor_icon(egui::CursorIcon::ResizeNwSe);
        }
        if response.drag_stopped() {
            if let Some(drag) = self.drag.take() {
                self.editor_changed |= self.editor.commit(drag.before);
            }
        }
        if response.clicked() {
            self.editor.finish_nudge();
            response.request_focus();
            let hit = response.interact_pointer_pos().and_then(|p| {
                layout
                    .iter()
                    .rfind(|slot| placement_rect(board, slot).contains(p))
            });
            self.editor.selected = hit
                .map(|p| p.piece)
                .filter(|id| Some(*id) != self.editor.selected);
            if hit.is_none() && layout.is_empty() {
                self.picker = true;
            }
        }
        if response.has_focus() {
            ui.memory_mut(|memory| {
                memory.set_focus_lock_filter(
                    response.id,
                    egui::EventFilter {
                        horizontal_arrows: true,
                        vertical_arrows: true,
                        escape: true,
                        ..Default::default()
                    },
                );
            });
            self.board_keys(ui);
        } else {
            self.editor.finish_nudge();
        }
    }

    fn selected_piece_tools(&mut self, ui: &mut Ui) {
        ui.horizontal_wrapped(|ui| {
            if let Some(id) = self.editor.selected {
                ui.label(self.closet.get(id).map_or("Piece", |p| &p.name));
                if ui.button("Smaller").clicked() {
                    self.edit(|layout, index| layout[index].resize(0.90));
                }
                if ui.button("Larger").clicked() {
                    self.edit(|layout, index| layout[index].resize(1.12));
                }
                if ui.button("Bring forward").clicked() {
                    self.edit(|layout, i| {
                        if i + 1 < layout.len() {
                            layout.swap(i, i + 1);
                        }
                    });
                }
                if ui.button("Send back").clicked() {
                    self.edit(|layout, i| {
                        if i > 0 {
                            layout.swap(i, i - 1);
                        }
                    });
                }
                if ui.button("Remove piece").clicked() {
                    self.edit(|layout, i| {
                        layout.remove(i);
                    });
                    self.editor.selected = None;
                }
                if ui.button("Swap piece").clicked() {
                    self.picker = true;
                    self.picker_swap = true;
                    self.picker_search.clear();
                }
            } else {
                ui.label(RichText::new("Select a piece to resize or reorder it.").color(MUTED));
            }
        });
    }

    fn board_dialogs(&mut self, ui: &mut Ui) {
        if self.editor.outfit.id != 0 && ui.button("Delete outfit…").clicked() {
            ui.ctx()
                .data_mut(|d| d.insert_temp(Id::new("delete-outfit"), true));
        }
        if self.picker {
            self.piece_picker(ui.ctx());
        }
        if ui.ctx().data(|d| {
            d.get_temp::<bool>(Id::new("delete-outfit"))
                .unwrap_or(false)
        }) {
            egui::Window::new("Delete outfit?")
                .collapsible(false)
                .resizable(false)
                .anchor(Align2::CENTER_CENTER, vec2(0.0, 0.0))
                .show(ui.ctx(), |ui| {
                    ui.label("The pieces will remain in your wardrobe.");
                    ui.horizontal(|ui| {
                        if ui.button("Cancel").clicked() {
                            ui.ctx()
                                .data_mut(|d| d.remove::<bool>(Id::new("delete-outfit")));
                        }
                        if ui.button("Delete outfit").clicked() {
                            let mut changed = self.closet.clone();
                            changed.outfits.retain(|o| o.id != self.editor.outfit.id);
                            if self.save_closet(changed, "Outfit deleted.") {
                                self.replace_editor(Outfit::default());
                                self.page = Page::Outfits;
                                ui.ctx()
                                    .data_mut(|d| d.remove::<bool>(Id::new("delete-outfit")));
                            }
                        }
                    });
                });
        }
    }

    pub(super) fn restore(&mut self, redo: bool) {
        self.editor.history(redo);
        self.editor_changed = true;
    }
    fn edit(&mut self, operation: impl FnOnce(&mut Vec<Placement>, usize)) {
        self.editor_changed |= self.editor.edit_selected(operation);
    }
    pub(super) fn board_keys(&mut self, ui: &Ui) {
        ui.input(|i| {
            for event in &i.events {
                let egui::Event::Key {
                    key,
                    pressed,
                    modifiers,
                    ..
                } = event
                else {
                    continue;
                };
                if !pressed {
                    self.editor.finish_nudge();
                    continue;
                }
                match key {
                    Key::ArrowLeft => {
                        self.editor_changed |= self.editor.nudge(-1.0, 0.0, modifiers.shift)
                    }
                    Key::ArrowRight => {
                        self.editor_changed |= self.editor.nudge(1.0, 0.0, modifiers.shift)
                    }
                    Key::ArrowUp => {
                        self.editor_changed |= self.editor.nudge(0.0, -1.0, modifiers.shift)
                    }
                    Key::ArrowDown => {
                        self.editor_changed |= self.editor.nudge(0.0, 1.0, modifiers.shift)
                    }
                    Key::Escape => {
                        self.editor.finish_nudge();
                        self.editor.selected = None;
                    }
                    Key::Backspace | Key::Delete => {
                        self.edit(|layout, index| {
                            layout.remove(index);
                        });
                        self.editor.selected = None;
                    }
                    Key::Z if modifiers.command => {
                        self.editor.finish_nudge();
                        if (modifiers.shift && self.editor.can_redo())
                            || (!modifiers.shift && self.editor.can_undo())
                        {
                            self.restore(modifiers.shift);
                        }
                    }
                    _ => {}
                }
            }
        });
    }
    fn piece_picker(&mut self, ctx: &Context) {
        let mut open = true;
        let mut swap = self.picker_swap;
        let mut picked = None;
        let at_limit = self.editor.outfit.layout.len() >= RULES.piece_limit;
        egui::Window::new("Choose pieces")
            .open(&mut open)
            .collapsible(false)
            .default_width(315.0)
            .anchor(Align2::RIGHT_CENTER, vec2(-25.0, 0.0))
            .show(ctx, |ui| {
                ui.text_edit_singleline(&mut self.picker_search);
                if self.editor.selected.is_some() {
                    ui.checkbox(&mut swap, "Replace selected piece");
                }
                let replacing = swap && self.editor.selected.is_some();
                if at_limit && !replacing {
                    ui.label("Remove a piece or replace the selected one.");
                }
                ui.add_space(6.0);
                egui::ScrollArea::vertical()
                    .max_height(355.0)
                    .show(ui, |ui| {
                        for piece in &self.closet.pieces {
                            if self.picker_search.is_empty()
                                || piece
                                    .name
                                    .to_lowercase()
                                    .contains(&self.picker_search.to_lowercase())
                            {
                                let present = self
                                    .editor
                                    .outfit
                                    .layout
                                    .iter()
                                    .any(|p| p.piece == piece.id);
                                ui.horizontal(|ui| {
                                    let [r, g, b] = piece.color.info().1;
                                    let (rect, _) =
                                        ui.allocate_exact_size(vec2(14.0, 14.0), Sense::hover());
                                    ui.painter().circle_filled(
                                        rect.center(),
                                        6.0,
                                        Color32::from_rgb(r, g, b),
                                    );
                                    if ui
                                        .add_enabled(
                                            !present && (!at_limit || replacing),
                                            Button::new(&piece.name),
                                        )
                                        .clicked()
                                    {
                                        picked = Some(piece.id);
                                    }
                                    if present {
                                        ui.label(RichText::new("On board").small().color(MUTED));
                                    }
                                });
                            }
                        }
                        if self.closet.pieces.is_empty() {
                            ui.label("Add a piece to your wardrobe first.");
                        }
                    });
            });
        self.picker = open;
        self.picker_swap = open && swap;
        if let Some(piece) = picked.and_then(|id| self.closet.get(id)) {
            let replacing = swap && self.editor.selected.is_some();
            let changed = self.editor.put_piece(piece, replacing);
            self.editor_changed |= changed;
            if changed && replacing {
                self.picker = false;
                self.picker_swap = false;
            }
        }
    }
    pub(super) fn save_outfit(&mut self) -> bool {
        self.editor.finish_nudge();
        if self.editor.outfit.layout.is_empty() {
            self.notice = "Add at least one piece before saving.".into();
            return false;
        }
        let mut updated = self.closet.clone();
        let mut outfit = self.editor.outfit.clone();
        let existing = updated.outfits.iter_mut().find(|o| o.id == outfit.id);
        if existing
            .as_ref()
            .is_none_or(|saved| saved.name != outfit.name)
        {
            outfit.name = model::normalize_name(&outfit.name);
            if outfit.name.encode_utf16().count() > RULES.outfit_name_limit {
                self.notice = format!(
                    "Use up to {} characters in the outfit name.",
                    RULES.outfit_name_limit
                );
                return false;
            }
            if outfit.name.is_empty() {
                outfit.name = "Untitled outfit".into();
            }
        }
        if let Some(existing) = existing {
            *existing = outfit.clone();
        } else {
            outfit.id = updated.id();
            updated.outfits.push(outfit.clone());
        }
        if self.save_closet(updated, "Outfit saved.") {
            self.editor.outfit = outfit;
            self.editor_changed = false;
            true
        } else {
            false
        }
    }

    pub(super) fn pending_switch(&mut self, ctx: &Context) {
        let Some(page) = self.switch_to else {
            return;
        };
        egui::Window::new("Unsaved outfit")
            .collapsible(false)
            .resizable(false)
            .anchor(Align2::CENTER_CENTER, vec2(0.0, 0.0))
            .show(ctx, |ui| {
                ui.horizontal(|ui| {
                    let saved = ui
                        .add_enabled(
                            !self.editor.outfit.layout.is_empty(),
                            primary("Save outfit"),
                        )
                        .clicked()
                        && self.save_outfit();
                    if saved || ui.button("Discard changes").clicked() {
                        self.switch_to = None;
                        let outfit = self
                            .queued_outfit
                            .take()
                            .or_else(|| {
                                self.closet
                                    .outfits
                                    .iter()
                                    .find(|o| o.id == self.editor.outfit.id)
                                    .cloned()
                            })
                            .unwrap_or_default();
                        self.replace_editor(outfit);
                        self.page = page;
                    }
                    if ui.button("Keep editing").clicked() {
                        self.switch_to = None;
                        self.queued_outfit = None;
                    }
                });
            });
    }
}

fn resize_handle(board: Rect, slot: &Placement) -> Rect {
    Rect::from_center_size(
        placement_rect(board, slot).right_bottom() - vec2(5.0, 5.0),
        vec2(14.0, 14.0),
    )
}

pub(super) fn placement_rect(board: Rect, slot: &Placement) -> Rect {
    Rect::from_center_size(
        board.min + vec2(slot.x * board.width(), slot.y * board.height()) / 100.0,
        vec2(slot.width * board.width(), slot.height * board.height()) / 100.0,
    )
}
