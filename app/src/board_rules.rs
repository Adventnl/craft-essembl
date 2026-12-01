use serde::Deserialize;
use std::sync::LazyLock;

#[derive(Deserialize)]
pub struct BoardRules {
    pub aspect_ratio: f32,
    pub min_piece_size: f32,
    pub max_piece_size: f32,
    pub piece_limit: usize,
    pub history_limit: usize,
    pub history_precision: f32,
    pub outfit_name_limit: usize,
    pub nudge_step: f32,
    pub shift_nudge_step: f32,
    pub first_upper: [f32; 4],
    pub first_other: [f32; 4],
    pub additional_piece: [f32; 4],
    pub arrangement_slots: [[f32; 4]; 5],
    pub layered_bottom: [f32; 4],
    pub grid_columns: usize,
    pub grid_width: f32,
    pub grid_height: f32,
}

pub static RULES: LazyLock<BoardRules> = LazyLock::new(|| {
    serde_json::from_str(include_str!("../web/board-rules.json")).expect("embedded board rules")
});
