mod art;
mod board_rules;
mod components;
mod dialogs;
mod editor_view;
mod library_view;
#[cfg(target_os = "macos")]
mod mobile;
mod model;
mod photo_files;
#[cfg(test)]
mod tests;

use board_rules::RULES;
use components::*;
use editor_view::placement_rect;
use eframe::egui::{
    self, pos2, vec2, Align, Align2, Button, Color32, ColorImage, Context, FontId, Frame, Id, Key,
    Layout, Margin, Rect, RichText, Sense, Stroke, StrokeKind, TextureHandle, Ui,
};
use model::{Category, Closet, Color, Editor, Occasion, Outfit, Piece, Placement};
use photo_files::*;
use std::{
    collections::HashMap,
    fs, io,
    path::PathBuf,
    sync::mpsc,
    time::{Duration, SystemTime, UNIX_EPOCH},
};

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
