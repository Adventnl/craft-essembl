mod art;
#[cfg(target_os = "macos")]
mod mobile;
mod model;
#[cfg(test)]
mod tests;

use eframe::egui::{
    self, pos2, vec2, Align, Align2, Button, Color32, ColorImage, Context, CornerRadius, FontId,
    Frame, Id, Key, Layout, Margin, Rect, RichText, Sense, Stroke, StrokeKind, TextureHandle, Ui,
};
use model::{Category, Closet, Color, Editor, Occasion, Outfit, Piece, Placement};
use std::{
    collections::HashMap,
    fs, io,
    path::{Path, PathBuf},
    process::Command,
    sync::mpsc,
    time::{Duration, SystemTime, UNIX_EPOCH},
};

const PAPER: Color32 = Color32::from_rgb(249, 248, 244);
const RAIL: Color32 = Color32::from_rgb(239, 237, 230);
const WHITE: Color32 = Color32::from_rgb(255, 254, 250);
const INK: Color32 = Color32::from_rgb(37, 37, 51);
const MUTED: Color32 = Color32::from_rgb(91, 89, 102);
const LINE: Color32 = Color32::from_rgb(224, 220, 214);
const ACCENT: Color32 = Color32::from_rgb(65, 60, 148);
const TINT: Color32 = Color32::from_rgb(231, 228, 249);
const FIELDS: [Color32; 4] = [
    Color32::from_rgb(230, 232, 236),
    Color32::from_rgb(236, 229, 216),
    Color32::from_rgb(237, 234, 225),
    Color32::from_rgb(227, 232, 222),
];

fn main() -> eframe::Result {
    let mut args = std::env::args_os().skip(1);
    let mode = args.next();
    let desktop = mode.as_deref().is_some_and(|arg| arg == "--desktop");
    let screenshot = match if desktop { args.next() } else { mode } {
        None => None,
        Some(arg) if arg == "--screenshot" => match args.next() {
            Some(path) if args.next().is_none() => Some(PathBuf::from(path)),
            _ => usage(),
        },
        _ => usage(),
    };
    #[cfg(target_os = "macos")]
    if !desktop {
        if let Err(error) = mobile::launch(screenshot.as_deref(), &storage()) {
            eprintln!("Couldn't open Fitting Room: {error}");
            std::process::exit(1);
        }
        return Ok(());
    }
    let mut viewport = egui::ViewportBuilder::default()
        .with_inner_size([1220.0, 810.0])
        .with_min_inner_size([820.0, 620.0]);
    if screenshot.is_some() {
        std::thread::spawn(|| {
            std::thread::sleep(Duration::from_secs(25));
            eprintln!("Timed out waiting for the screenshot");
            std::process::exit(1);
        });
        viewport = viewport.with_active(false);
        #[cfg(target_os = "windows")]
        {
            viewport = viewport.with_window_level(egui::WindowLevel::AlwaysOnBottom);
        }
    }
    let mut options = eframe::NativeOptions {
        viewport,
        renderer: eframe::Renderer::Glow,
        ..Default::default()
    };
    #[cfg(target_os = "macos")]
    if screenshot.is_some() {
        use winit::platform::macos::EventLoopBuilderExtMacOS;
        options.event_loop_builder = Some(Box::new(|builder| {
            builder.with_activate_ignoring_other_apps(false);
        }));
    }
    #[cfg(not(target_os = "macos"))]
    let options = {
        let _ = &mut options;
        options
    };
    eframe::run_native(
        "Wardrobe Studio",
        options,
        Box::new(move |cc| Ok(Box::new(Studio::new(&cc.egui_ctx, screenshot)))),
    )
}

fn usage() -> ! {
    eprintln!("Usage: wardrobe-studio [--desktop] [--screenshot file.png]");
    std::process::exit(2);
}

#[derive(Clone, Copy, Eq, PartialEq)]
enum Page {
    Wardrobe,
    Outfits,
    Studio,
    Ideas,
}

#[derive(Clone)]
struct PieceForm {
    piece: Piece,
    pending_photo: Option<PathBuf>,
    remove: bool,
}
impl PieceForm {
    fn new() -> Self {
        Self {
            piece: Piece {
                id: 0,
                name: String::new(),
                category: Category::Top,
                color: Color::Chalk,
                occasion: Occasion::Everyday,
                photo: None,
                favorite: false,
                sample: false,
            },
            pending_photo: None,
            remove: false,
        }
    }
}

struct CanvasDrag {
    origin: egui::Pos2,
    start: Placement,
    before: Vec<Placement>,
    resize: bool,
}

struct Studio {
    closet: Closet,
    data: PathBuf,
    page: Page,
    category: Option<Category>,
    favorites: bool,
    search: String,
    oldest: bool,
    folder: Option<String>,
    folder_name: Option<String>,
    editor: Editor,
    editor_changed: bool,
    switch_to: Option<Page>,
    queued_outfit: Option<Outfit>,
    drag: Option<CanvasDrag>,
    picker: bool,
    picker_swap: bool,
    picker_search: String,
    piece_form: Option<PieceForm>,
    photo_pick: Option<mpsc::Receiver<io::Result<Option<PathBuf>>>>,
    textures: HashMap<String, Option<TextureHandle>>,
    idea_occasion: Occasion,
    temperature: i32,
    pinned: Option<u64>,
    ideas: Vec<Vec<u64>>,
    idea_started: bool,
    highlighted: usize,
    notice: String,
    capture: Option<PathBuf>,
    capture_frame: u16,
    export: Option<(PathBuf, Rect)>,
}
impl Studio {
    fn new(ctx: &Context, capture: Option<PathBuf>) -> Self {
        theme(ctx);
        let data = storage();
        let (closet, notice) = match Closet::load(&data) {
            Ok(closet) => (closet, String::new()),
            Err(err) if err.kind() == io::ErrorKind::NotFound => (Closet::demo(), String::new()),
            Err(_) => (
                Closet::demo(),
                "Couldn't read your wardrobe. Your saved file is still on disk.".into(),
            ),
        };
        Self {
            closet,
            data,
            page: Page::Wardrobe,
            category: None,
            favorites: false,
            search: String::new(),
            oldest: false,
            folder: None,
            folder_name: None,
            editor: Editor::default(),
            editor_changed: false,
            switch_to: None,
            queued_outfit: None,
            drag: None,
            picker: false,
            picker_swap: false,
            picker_search: String::new(),
            piece_form: None,
            photo_pick: None,
            textures: HashMap::new(),
            idea_occasion: Occasion::Everyday,
            temperature: 18,
            pinned: None,
            ideas: Vec::new(),
            idea_started: false,
            highlighted: 0,
            notice,
            capture,
            capture_frame: 0,
            export: None,
        }
    }
    fn save_closet(&mut self, updated: Closet, message: &str) -> bool {
        match updated.save(&self.data) {
            Ok(()) => {
                self.closet = updated;
                self.notice = message.into();
                true
            }
            Err(err) => {
                self.notice =
                    format!("Couldn't save your changes. Check disk access and try again. ({err})");
                false
            }
        }
    }
    fn toggle_favorite(&mut self, id: u64) {
        let mut changed = self.closet.clone();
        if let Some(piece) = changed.pieces.iter_mut().find(|p| p.id == id) {
            piece.favorite = !piece.favorite;
            self.save_closet(changed, "");
        }
    }
    fn navigate(&mut self, page: Page) {
        self.editor.finish_nudge();
        if self.page == Page::Studio && page != Page::Studio && self.editor_changed {
            self.switch_to = Some(page);
        } else {
            self.page = page;
        }
    }
    fn open_editor(&mut self, outfit: Outfit) {
        if self.page == Page::Studio && self.editor_changed {
            self.queued_outfit = Some(outfit);
            self.switch_to = Some(Page::Studio);
            return;
        }
        self.replace_editor(outfit);
    }
    fn replace_editor(&mut self, outfit: Outfit) {
        self.editor = Editor::open(outfit);
        self.editor_changed = false;
        self.page = Page::Studio;
    }
    fn prepare_ideas(&mut self) {
        self.ideas = self
            .closet
            .suggestions(self.idea_occasion, self.temperature, self.pinned);
        self.idea_started = true;
    }
    fn photo(&mut self, ctx: &Context, piece: &Piece) -> Option<(egui::TextureId, f32)> {
        let key = piece.photo.as_ref()?;
        if !self.textures.contains_key(key) {
            let path = self.data.parent()?.join("photos").join(key);
            let texture = image::open(path).ok().map(|image| {
                let image = image.thumbnail(768, 768).to_rgba8();
                let size = [image.width() as usize, image.height() as usize];
                ctx.load_texture(
                    key,
                    ColorImage::from_rgba_unmultiplied(size, image.as_raw()),
                    egui::TextureOptions::LINEAR,
                )
            });
            self.textures.insert(key.clone(), texture);
        }
        let texture = self.textures.get(key)?.as_ref()?;
        Some((
            texture.id(),
            texture.size()[0] as f32 / texture.size()[1].max(1) as f32,
        ))
    }
    fn outfit_art(&mut self, ui: &Ui, rect: Rect, layout: &[Placement]) {
        for slot in layout {
            if let Some(piece) = self.closet.get(slot.piece).cloned() {
                let photo = self.photo(ui.ctx(), &piece);
                art::garment(ui.painter(), placement_rect(rect, slot), &piece, photo);
            }
        }
    }

    fn rail(&mut self, ctx: &Context) {
        egui::SidePanel::left("rail")
            .exact_width(184.0)
            .resizable(false)
            .frame(Frame::new().fill(RAIL).inner_margin(Margin::same(20)))
            .show(ctx, |ui| {
                ui.add_space(16.0);
                ui.horizontal(|ui| {
                    icon_mark(ui);
                    ui.label(
                        RichText::new("Wardrobe\nStudio")
                            .strong()
                            .size(18.0)
                            .color(INK),
                    );
                });
                ui.add_space(42.0);
                for (page, title) in [
                    (Page::Wardrobe, "Wardrobe"),
                    (Page::Outfits, "Saved outfits"),
                    (Page::Studio, "Outfit studio"),
                    (Page::Ideas, "Outfit ideas"),
                ] {
                    let current = self.page == page;
                    let response = ui.add_sized(
                        [144.0, 43.0],
                        Button::new(RichText::new(title).size(14.0).color(if current {
                            ACCENT
                        } else {
                            INK
                        }))
                        .fill(if current { TINT } else { RAIL })
                        .stroke(Stroke::NONE)
                        .corner_radius(8),
                    );
                    if response.clicked() {
                        self.navigate(page);
                    }
                }
                ui.with_layout(Layout::bottom_up(Align::LEFT), |ui| {
                    ui.add_space(10.0);
                    let own = self.closet.pieces.iter().filter(|p| !p.sample).count();
                    let samples = self.closet.pieces.len() - own;
                    ui.label(
                        RichText::new(if samples == 0 {
                            format!("{own} personal pieces")
                        } else if own == 0 {
                            format!("{samples} sample pieces")
                        } else {
                            format!("{own} personal · {samples} sample")
                        })
                        .size(12.0)
                        .color(MUTED),
                    );
                    ui.separator();
                });
            });
    }
    fn wardrobe(&mut self, ui: &mut Ui) {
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
                        for row in pieces.chunks(cols) {
                            ui.horizontal_top(|ui| {
                                ui.spacing_mut().item_spacing.x = gap;
                                for p in row {
                                    self.piece_card(ui, p, width);
                                }
                            });
                            ui.add_space(8.0);
                        }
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
                    vec2(width - 27.0, (width - 27.0) / model::BOARD_ASPECT),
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
    fn saved(&mut self, ui: &mut Ui) {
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
                for row in outfits.chunks(cols) {
                    ui.horizontal_top(|ui| {
                        ui.spacing_mut().item_spacing.x = 14.0;
                        for outfit in row {
                            ui.vertical(|ui| {
                                ui.set_width(width);
                                let (rect, response) = ui
                                    .allocate_exact_size(vec2(width, width * 0.84), Sense::click());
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
                        }
                    });
                    ui.add_space(14.0);
                }
            });
    }

    fn ideas(&mut self, ui: &mut Ui) {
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
    fn studio(&mut self, ui: &mut Ui) {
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
            let at_limit = self.editor.outfit.layout.len() >= model::BOARD_PIECE_LIMIT;
            if ui
                .add_enabled(!at_limit, Button::new("Add pieces"))
                .on_disabled_hover_text(format!(
                    "The board holds up to {} pieces.",
                    model::BOARD_PIECE_LIMIT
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
        let board_height = (ui.available_height() - 76.0)
            .min(ui.available_width() / model::BOARD_ASPECT)
            .min(570.0)
            .max(190.0);
        let (board, response) = ui.allocate_exact_size(
            vec2(board_height * model::BOARD_ASPECT, board_height),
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
    fn restore(&mut self, redo: bool) {
        self.editor.history(redo);
        self.editor_changed = true;
    }
    fn edit(&mut self, operation: impl FnOnce(&mut Vec<Placement>, usize)) {
        self.editor_changed |= self.editor.edit_selected(operation);
    }
    fn board_keys(&mut self, ui: &Ui) {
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
        let at_limit = self.editor.outfit.layout.len() >= model::BOARD_PIECE_LIMIT;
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
    fn save_outfit(&mut self) -> bool {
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
            if outfit.name.encode_utf16().count() > model::OUTFIT_NAME_LIMIT {
                self.notice = format!(
                    "Use up to {} characters in the outfit name.",
                    model::OUTFIT_NAME_LIMIT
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
    fn folder_dialog(&mut self, ctx: &Context) {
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
    fn piece_dialog(&mut self, ctx: &Context) {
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
    fn pending_switch(&mut self, ctx: &Context) {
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
    fn screenshot_events(&mut self, ctx: &Context) {
        let event = ctx.input(|i| {
            i.events.iter().find_map(|event| match event {
                egui::Event::Screenshot { image, .. } => Some(image.clone()),
                _ => None,
            })
        });
        if let Some(image) = event {
            if let Some(path) = self.capture.take() {
                match save_png(&path, &image, None) {
                    Ok(()) => ctx.send_viewport_cmd(egui::ViewportCommand::Close),
                    Err(err) => {
                        eprintln!("Couldn't write screenshot: {err}");
                        std::process::exit(1);
                    }
                }
            } else if let Some((path, rect)) = self.export.take() {
                let scale = ctx.pixels_per_point();
                self.notice = match save_png(&path, &image, Some((rect, scale))) {
                    Ok(()) => "Outfit image exported.".into(),
                    Err(err) => format!("Couldn't export the outfit. {err}"),
                };
            }
        }
        if self.capture.is_some() {
            self.capture_frame = self.capture_frame.saturating_add(1);
            if self.capture_frame == 120 {
                ctx.send_viewport_cmd(egui::ViewportCommand::Screenshot(egui::UserData::default()));
            }
            if self.capture_frame > 420 {
                eprintln!("Timed out waiting for the screenshot");
                std::process::exit(1);
            }
            ctx.request_repaint_after(Duration::from_millis(12));
        } else if self.export.is_some() {
            ctx.request_repaint_after(Duration::from_millis(32));
        }
    }
}

impl eframe::App for Studio {
    fn update(&mut self, ctx: &Context, _: &mut eframe::Frame) {
        if self.capture.is_none() {
            let dropped = ctx.input(|i| i.raw.dropped_files.first().and_then(|f| f.path.clone()));
            if let Some(path) = dropped {
                if self.piece_form.is_none() && self.page == Page::Wardrobe {
                    self.piece_form = Some(PieceForm {
                        pending_photo: Some(path),
                        ..PieceForm::new()
                    });
                }
            }
        }
        self.rail(ctx);
        egui::CentralPanel::default()
            .frame(Frame::new().fill(PAPER).inner_margin(Margin {
                left: 28,
                right: 26,
                top: 27,
                bottom: 17,
            }))
            .show(ctx, |ui| {
                if !self.notice.is_empty() {
                    ui.horizontal(|ui| {
                        ui.label(RichText::new(&self.notice).color(ACCENT));
                        if ui.small_button("Dismiss").clicked() {
                            self.notice.clear();
                        }
                    });
                }
                match self.page {
                    Page::Wardrobe => self.wardrobe(ui),
                    Page::Outfits => self.saved(ui),
                    Page::Studio => self.studio(ui),
                    Page::Ideas => self.ideas(ui),
                }
            });
        self.piece_dialog(ctx);
        self.folder_dialog(ctx);
        self.pending_switch(ctx);
        self.screenshot_events(ctx);
    }
}

fn resize_handle(board: Rect, slot: &Placement) -> Rect {
    Rect::from_center_size(
        placement_rect(board, slot).right_bottom() - vec2(5.0, 5.0),
        vec2(14.0, 14.0),
    )
}
fn filter_chip(ui: &mut Ui, text: &str, selected: bool) -> bool {
    ui.add(
        Button::new(RichText::new(text).color(if selected { WHITE } else { INK }))
            .corner_radius(CornerRadius::same(16))
            .min_size(vec2(52.0, 31.0))
            .fill(if selected { ACCENT } else { PAPER })
            .stroke(Stroke::new(1.0, if selected { ACCENT } else { LINE })),
    )
    .clicked()
}

fn placement_rect(board: Rect, slot: &Placement) -> Rect {
    Rect::from_center_size(
        board.min + vec2(slot.x * board.width(), slot.y * board.height()) / 100.0,
        vec2(slot.width * board.width(), slot.height * board.height()) / 100.0,
    )
}
fn heading(ui: &mut Ui, text: &str) {
    ui.label(RichText::new(text).size(37.0).strong().color(INK));
}
fn primary(text: &str) -> Button<'_> {
    Button::new(RichText::new(text).color(WHITE).strong())
        .fill(ACCENT)
        .corner_radius(8)
        .stroke(Stroke::NONE)
        .min_size(vec2(96.0, 34.0))
}
fn empty(ui: &mut Ui, title: &str, instruction: &str) {
    ui.add_space(12.0);
    ui.label(RichText::new(title).size(20.0).strong().color(INK));
    ui.label(RichText::new(instruction).color(MUTED));
    ui.add_space(6.0);
}
fn occasion(ui: &mut Ui, id: &str, value: &mut Occasion) -> bool {
    let previous = *value;
    egui::ComboBox::from_id_salt(id)
        .selected_text(value.label())
        .width(105.0)
        .show_ui(ui, |ui| {
            for occasion in Occasion::ALL {
                ui.selectable_value(value, occasion, occasion.label());
            }
        });
    previous != *value
}

fn theme(ctx: &Context) {
    let mut style = (*ctx.style()).clone();
    style.visuals = egui::Visuals::light();
    style.visuals.override_text_color = Some(INK);
    style.visuals.window_fill = PAPER;
    style.visuals.panel_fill = PAPER;
    style.visuals.extreme_bg_color = WHITE;
    style.visuals.selection.bg_fill = TINT;
    style.visuals.selection.stroke = Stroke::new(1.0, ACCENT);
    style.visuals.widgets.noninteractive.bg_stroke = Stroke::new(1.0, LINE);
    style.visuals.widgets.inactive.bg_fill = WHITE;
    style.visuals.widgets.inactive.weak_bg_fill = WHITE;
    style.visuals.widgets.inactive.bg_stroke = Stroke::new(1.0, LINE);
    style.visuals.widgets.hovered.bg_fill = TINT;
    style.visuals.widgets.hovered.weak_bg_fill = TINT;
    style.visuals.widgets.hovered.bg_stroke = Stroke::new(1.0, ACCENT);
    style.visuals.widgets.active.bg_fill = TINT;
    style.visuals.widgets.active.weak_bg_fill = TINT;
    style.visuals.widgets.active.bg_stroke = Stroke::new(1.0, ACCENT);
    style.spacing.item_spacing = vec2(9.0, 8.0);
    style.spacing.button_padding = vec2(10.0, 6.0);
    style.spacing.interact_size.y = 29.0;
    ctx.set_style(style);
}
fn icon_mark(ui: &mut Ui) {
    let (rect, _) = ui.allocate_exact_size(vec2(34.0, 42.0), Sense::hover());
    let p = ui.painter();
    let start = rect.left_top() + vec2(1.0, 3.0);
    let stroke = Stroke::new(1.6, ACCENT);
    p.add(egui::Shape::line(
        vec![
            start + vec2(0., 34.),
            start,
            start + vec2(29., 0.),
            start + vec2(29., 34.),
        ],
        stroke,
    ));
    p.add(egui::Shape::line(
        vec![
            start + vec2(2., 25.),
            start + vec2(14., 18.),
            start + vec2(27., 25.),
            start + vec2(2., 25.),
        ],
        stroke,
    ));
    p.add(egui::Shape::line(
        vec![
            start + vec2(14., 18.),
            start + vec2(14., 15.),
            start + vec2(17., 13.),
            start + vec2(17., 11.),
            start + vec2(14., 10.),
            start + vec2(12., 12.),
        ],
        stroke,
    ));
}
fn draw_heart(ui: &Ui, center: egui::Pos2, filled: bool) {
    let c = if filled { ACCENT } else { MUTED };
    let stroke = Stroke::new(1.2, c);
    let shape = [
        (-6., -2.),
        (-5., -5.),
        (-2., -5.5),
        (0., -3.),
        (2., -5.5),
        (5., -5.),
        (6., -2.),
        (4., 2.),
        (0., 6.),
        (-4., 2.),
    ];
    let points: Vec<_> = shape
        .into_iter()
        .map(|(x, y)| center + vec2(x, y))
        .collect();
    if filled {
        ui.painter().add(egui::Shape::convex_polygon(
            vec![
                center + vec2(-5., -1.),
                center + vec2(5., -1.),
                center + vec2(4., 2.),
                center + vec2(0., 6.),
                center + vec2(-4., 2.),
            ],
            c,
            Stroke::NONE,
        ));
        ui.painter()
            .circle_filled(center + vec2(-2.8, -2.1), 2.7, c);
        ui.painter().circle_filled(center + vec2(2.8, -2.1), 2.7, c);
    }
    ui.painter().add(egui::Shape::closed_line(points, stroke));
}
fn storage() -> PathBuf {
    let explicit = std::env::var_os("WARDROBE_STUDIO_DATA").map(PathBuf::from);
    #[cfg(target_os = "macos")]
    let base = std::env::var_os("HOME").map(|home| {
        PathBuf::from(home)
            .join("Library")
            .join("Application Support")
    });
    #[cfg(target_os = "windows")]
    let base = std::env::var_os("LOCALAPPDATA").map(PathBuf::from);
    #[cfg(not(any(target_os = "macos", target_os = "windows")))]
    let base = std::env::var_os("XDG_DATA_HOME")
        .map(PathBuf::from)
        .or_else(|| {
            std::env::var_os("HOME").map(|home| PathBuf::from(home).join(".local").join("share"))
        });
    explicit
        .unwrap_or_else(|| {
            base.unwrap_or_else(std::env::temp_dir)
                .join("Wardrobe Studio")
        })
        .join("wardrobe.json")
}
fn choose_photo() -> io::Result<Option<PathBuf>> {
    select_file(false)
}
fn choose_export() -> io::Result<Option<PathBuf>> {
    select_file(true).map(|p| {
        p.map(|mut p| {
            p.set_extension("png");
            p
        })
    })
}
fn select_file(save: bool) -> io::Result<Option<PathBuf>> {
    #[cfg(target_os = "macos")]
    let output = Command::new("osascript").arg("-e").arg(if save {
        "POSIX path of (choose file name with prompt \"Export outfit\" default name \"outfit.png\")"
    } else {
        "POSIX path of (choose file with prompt \"Choose a photo\" of type {\"public.image\"})"
    }).output()?;
    #[cfg(target_os = "windows")]
    let output = Command::new("powershell").args(["-NoProfile", "-STA", "-Command", if save {
        "Add-Type -AssemblyName System.Windows.Forms; $f = New-Object Windows.Forms.SaveFileDialog; $f.Filter = 'PNG|*.png'; if ($f.ShowDialog() -eq 'OK') { $f.FileName }"
    } else {
        "Add-Type -AssemblyName System.Windows.Forms; $f = New-Object Windows.Forms.OpenFileDialog; $f.Filter = 'Images|*.png;*.jpg;*.jpeg;*.webp'; if ($f.ShowDialog() -eq 'OK') { $f.FileName }"
    }]).output()?;
    #[cfg(not(any(target_os = "macos", target_os = "windows")))]
    let output = if save {
        Command::new("zenity")
            .args([
                "--file-selection",
                "--save",
                "--confirm-overwrite",
                "--filename=outfit.png",
            ])
            .output()?
    } else {
        Command::new("zenity")
            .args([
                "--file-selection",
                "--file-filter=Images | *.png *.jpg *.jpeg *.webp",
            ])
            .output()?
    };
    let selection = String::from_utf8_lossy(&output.stdout);
    if output.status.success() {
        return Ok((!selection.trim().is_empty())
            .then(|| PathBuf::from(selection.trim_end_matches(['\r', '\n']))));
    }
    let error = String::from_utf8_lossy(&output.stderr);
    if error.is_empty() || error.contains("(-128)") {
        Ok(None)
    } else {
        Err(io::Error::other(error.trim().to_owned()))
    }
}
fn import_photo(path: &Path, data: &Path, id: u64) -> io::Result<(String, PathBuf)> {
    let mut reader = image::ImageReader::open(path)?.with_guessed_format()?;
    let mut limits = image::Limits::default();
    limits.max_image_height = Some(12000);
    limits.max_image_width = Some(12000);
    reader.limits(limits);
    let thumbnail = reader
        .decode()
        .map_err(io::Error::other)?
        .thumbnail(1024, 1024);
    let folder = data
        .parent()
        .ok_or_else(|| io::Error::other("Missing storage folder"))?
        .join("photos");
    fs::create_dir_all(&folder)?;
    let now = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_nanos();
    let key = format!("{id}-{now}.png");
    let output = folder.join(&key);
    if let Err(err) = thumbnail.save_with_format(&output, image::ImageFormat::Png) {
        let _ = fs::remove_file(&output);
        return Err(io::Error::other(err));
    }
    Ok((key, output))
}
fn save_png(path: &Path, capture: &ColorImage, crop: Option<(Rect, f32)>) -> io::Result<()> {
    if let Some(parent) = path.parent().filter(|p| !p.as_os_str().is_empty()) {
        fs::create_dir_all(parent)?;
    }
    let [width, height] = capture.size;
    let (left, top, right, bottom) = if let Some((rect, scale)) = crop {
        (
            (rect.left() * scale).ceil().max(0.0) as usize,
            (rect.top() * scale).ceil().max(0.0) as usize,
            ((rect.right() * scale).floor() as usize).min(width),
            ((rect.bottom() * scale).floor() as usize).min(height),
        )
    } else {
        (0, 0, width, height)
    };
    if left >= right || top >= bottom {
        return Err(io::Error::other("The capture is empty"));
    }
    let mut pixels = Vec::with_capacity((right - left) * (bottom - top) * 4);
    for row in top..bottom {
        for color in &capture.pixels[row * width + left..row * width + right] {
            pixels.extend_from_slice(&color.to_srgba_unmultiplied());
        }
    }
    image::save_buffer_with_format(
        path,
        &pixels,
        (right - left) as u32,
        (bottom - top) as u32,
        image::ColorType::Rgba8,
        image::ImageFormat::Png,
    )
    .map_err(io::Error::other)
}
