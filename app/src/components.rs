use crate::model::Occasion;
use eframe::egui::{
    self, vec2, Button, Color32, Context, CornerRadius, RichText, Sense, Stroke, Ui,
};

pub(super) const PAPER: Color32 = Color32::from_rgb(249, 248, 244);
pub(super) const RAIL: Color32 = Color32::from_rgb(239, 237, 230);
pub(super) const WHITE: Color32 = Color32::from_rgb(255, 254, 250);
pub(super) const INK: Color32 = Color32::from_rgb(37, 37, 51);
pub(super) const MUTED: Color32 = Color32::from_rgb(91, 89, 102);
pub(super) const LINE: Color32 = Color32::from_rgb(224, 220, 214);
pub(super) const ACCENT: Color32 = Color32::from_rgb(65, 60, 148);
pub(super) const TINT: Color32 = Color32::from_rgb(231, 228, 249);
pub(super) const FIELDS: [Color32; 4] = [
    Color32::from_rgb(230, 232, 236),
    Color32::from_rgb(236, 229, 216),
    Color32::from_rgb(237, 234, 225),
    Color32::from_rgb(227, 232, 222),
];

pub(super) fn filter_chip(ui: &mut Ui, text: &str, selected: bool) -> bool {
    ui.add(
        Button::new(RichText::new(text).color(if selected { WHITE } else { INK }))
            .corner_radius(CornerRadius::same(16))
            .min_size(vec2(52.0, 31.0))
            .fill(if selected { ACCENT } else { PAPER })
            .stroke(Stroke::new(1.0, if selected { ACCENT } else { LINE })),
    )
    .clicked()
}

pub(super) fn heading(ui: &mut Ui, text: &str) {
    ui.label(RichText::new(text).size(37.0).strong().color(INK));
}
pub(super) fn primary(text: &str) -> Button<'_> {
    Button::new(RichText::new(text).color(WHITE).strong())
        .fill(ACCENT)
        .corner_radius(8)
        .stroke(Stroke::NONE)
        .min_size(vec2(96.0, 34.0))
}
pub(super) fn empty(ui: &mut Ui, title: &str, instruction: &str) {
    ui.add_space(12.0);
    ui.label(RichText::new(title).size(20.0).strong().color(INK));
    ui.label(RichText::new(instruction).color(MUTED));
    ui.add_space(6.0);
}
pub(super) fn occasion(ui: &mut Ui, id: &str, value: &mut Occasion) -> bool {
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

pub(super) fn theme(ctx: &Context) {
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
pub(super) fn icon_mark(ui: &mut Ui) {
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
pub(super) fn draw_heart(ui: &Ui, center: egui::Pos2, filled: bool) {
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

pub(super) fn card_grid<T>(
    ui: &mut Ui,
    items: &[T],
    columns: usize,
    column_gap: f32,
    row_gap: f32,
    mut card: impl FnMut(&mut Ui, &T),
) {
    for row in items.chunks(columns) {
        ui.horizontal_top(|ui| {
            ui.spacing_mut().item_spacing.x = column_gap;
            for item in row {
                card(ui, item);
            }
        });
        ui.add_space(row_gap);
    }
}
