use super::*;

impl Studio {
    pub(super) fn folder_dialog(&mut self, ctx: &Context) {
        let Some(mut name) = self.folder_name.take() else {
            return;
        };
        let mut open = true;
        let mut save = false;
        egui::Window::new("New folder")
            .open(&mut open)
            .collapsible(false)
            .resizable(false)
            .anchor(Align2::CENTER_CENTER, vec2(0.0, 0.0))
            .show(ctx, |ui| {
                ui.add(egui::TextEdit::singleline(&mut name).hint_text("Folder name"));
                let normalized = model::normalize_name(&name);
                let too_long = normalized.encode_utf16().count() > model::FOLDER_NAME_LIMIT;
                let folded_name = normalized.to_lowercase();
                let duplicate = self
                    .closet
                    .folders
                    .iter()
                    .any(|folder| model::normalize_name(folder).to_lowercase() == folded_name);
                if too_long {
                    ui.label(format!(
                        "Use up to {} characters.",
                        model::FOLDER_NAME_LIMIT
                    ));
                } else if duplicate {
                    ui.label("A folder with that name already exists.");
                }
                let valid = !normalized.is_empty() && !too_long && !duplicate;
                if ui.add_enabled(valid, primary("Create folder")).clicked() {
                    save = true;
                }
            });
        if save {
            let name = model::normalize_name(&name);
            let mut updated = self.closet.clone();
            updated.folders.push(name.clone());
            if self.save_closet(updated, "Folder created.") {
                if self.page == Page::Studio {
                    self.editor.outfit.folders.push(name);
                    self.editor_changed = true;
                } else {
                    self.folder = Some(name);
                }
                open = false;
            }
        }
        if open {
            self.folder_name = Some(name);
        }
    }
    pub(super) fn piece_dialog(&mut self, ctx: &Context) {
        let Some(mut form) = self.piece_form.take() else {
            return;
        };
        match self.photo_pick.as_ref().map(|r| r.try_recv()) {
            Some(Ok(result)) => {
                self.photo_pick = None;
                match result {
                    Ok(Some(path)) => form.pending_photo = Some(path),
                    Ok(None) => {}
                    Err(err) => self.notice = format!("Couldn't open a photo. {err}"),
                }
            }
            Some(Err(mpsc::TryRecvError::Disconnected)) => self.photo_pick = None,
            _ => {}
        }
        let dropped = ctx.input(|i| {
            i.raw
                .dropped_files
                .first()
                .and_then(|file| file.path.clone())
        });
        if let Some(path) = dropped {
            form.pending_photo = Some(path);
        }
        let mut open = true;
        let mut save = false;
        let mut delete = false;
        let title = if form.piece.id == 0 {
            "Add piece"
        } else {
            "Edit piece"
        };
        egui::Window::new(title)
            .open(&mut open)
            .collapsible(false)
            .resizable(false)
            .anchor(Align2::CENTER_CENTER, vec2(0.0, 0.0))
            .default_width(370.0)
            .show(ctx, |ui| {
                ui.add(
                    egui::TextEdit::singleline(&mut form.piece.name)
                        .hint_text("Piece name")
                        .char_limit(80),
                );
                ui.add_space(4.0);
                ui.horizontal(|ui| {
                    egui::ComboBox::from_id_salt("category")
                        .selected_text(form.piece.category.label())
                        .show_ui(ui, |ui| {
                            for cat in Category::ALL {
                                ui.selectable_value(&mut form.piece.category, cat, cat.label());
                            }
                        });
                    egui::ComboBox::from_id_salt("color")
                        .selected_text(form.piece.color.info().0)
                        .show_ui(ui, |ui| {
                            for color in Color::ALL {
                                ui.selectable_value(&mut form.piece.color, color, color.info().0);
                            }
                        });
                    occasion(ui, "piece-occasion", &mut form.piece.occasion);
                });
                ui.horizontal(|ui| {
                    if ui
                        .add_enabled(self.photo_pick.is_none(), Button::new("Choose photo"))
                        .clicked()
                    {
                        let (send, recv) = mpsc::channel();
                        let ctx = ctx.clone();
                        std::thread::spawn(move || {
                            let _ = send.send(choose_photo());
                            ctx.request_repaint();
                        });
                        self.photo_pick = Some(recv);
                    }
                    if form.pending_photo.is_some() || form.piece.photo.is_some() {
                        if ui.button("Remove photo").clicked() {
                            form.pending_photo = None;
                            form.piece.photo = None;
                        }
                    } else {
                        ui.label(RichText::new("Or drop a photo here").small().color(MUTED));
                    }
                });
                if let Some(path) = &form.pending_photo {
                    ui.label(path.file_name().unwrap_or_default().to_string_lossy());
                }
                ui.checkbox(&mut form.piece.favorite, "Favorite");
                ui.add_space(7.0);
                if !self.notice.is_empty() {
                    ui.label(RichText::new(&self.notice).color(MUTED));
                }
                ui.horizontal(|ui| {
                    if ui
                        .add_enabled(!form.piece.name.trim().is_empty(), primary("Save piece"))
                        .clicked()
                    {
                        save = true;
                    }
                    if form.piece.id != 0 && ui.button("Delete…").clicked() {
                        form.remove = true;
                    }
                });
                if form.remove {
                    ui.label("Delete this piece from the wardrobe and its outfits?");
                    ui.horizontal(|ui| {
                        if ui.button("Keep piece").clicked() {
                            form.remove = false;
                        }
                        if ui.button("Delete piece").clicked() {
                            delete = true;
                        }
                    });
                }
            });
        if save && self.save_piece(&form) {
            open = false;
        }
        if delete {
            let mut updated = self.closet.clone();
            updated.remove_piece(form.piece.id);
            if self.save_closet(updated, "Piece deleted.") {
                self.editor = Editor::default();
                self.editor_changed = false;
                self.ideas.clear();
                self.idea_started = false;
                if self.pinned == Some(form.piece.id) {
                    self.pinned = None;
                }
                open = false;
            }
        }
        if open {
            self.piece_form = Some(form);
        } else {
            self.photo_pick = None;
        }
    }
    fn save_piece(&mut self, form: &PieceForm) -> bool {
        let mut updated = self.closet.clone();
        let mut piece = form.piece.clone();
        piece.name = piece.name.trim().to_owned();
        if piece.id == 0 {
            piece.id = updated.id();
        }
        let mut new_file = None;
        if let Some(path) = &form.pending_photo {
            match import_photo(path, &self.data, piece.id) {
                Ok((key, path)) => {
                    piece.photo = Some(key);
                    new_file = Some(path);
                }
                Err(err) => {
                    self.notice = format!(
                        "Couldn't use that photo. Choose a PNG, JPEG or WebP image. ({err})"
                    );
                    return false;
                }
            }
        }
        if let Some(existing) = updated.pieces.iter_mut().find(|p| p.id == piece.id) {
            *existing = piece;
        } else {
            updated.pieces.push(piece);
        }
        let success = self.save_closet(updated, "Piece saved.");
        if !success {
            if let Some(path) = new_file {
                let _ = fs::remove_file(path);
            }
        } else {
            self.ideas.clear();
            self.idea_started = false;
        }
        success
    }
}
