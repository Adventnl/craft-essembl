use serde::{Deserialize, Serialize};
use std::{fs, io, path::Path};

pub const HISTORY: usize = 40;
pub const SUGGESTION_TARGET: usize = 20;
pub const DAILY_MINIMUM: usize = 10;
pub const BOARD_ASPECT: f32 = 1090.0 / 1000.0;
pub const BOARD_PIECE_LIMIT: usize = 14;
pub const OUTFIT_NAME_LIMIT: usize = 60;
pub const FOLDER_NAME_LIMIT: usize = 40;
const MIN_PIECE_SIZE: f32 = 8.0;
const MAX_PIECE_SIZE: f32 = 90.0;

pub fn normalize_name(name: &str) -> String {
    name.split(|c: char| (c.is_whitespace() && c != '\u{0085}') || c == '\u{FEFF}')
        .filter(|part| !part.is_empty())
        .collect::<Vec<_>>()
        .join(" ")
}

#[derive(Clone, Copy, Debug, Default, Deserialize, Eq, PartialEq, Serialize)]
pub enum Category {
    #[default]
    Top,
    Bottom,
    Layer,
    Shoes,
    Hat,
    Accessory,
}
impl Category {
    pub const ALL: [Self; 6] = [
        Self::Top,
        Self::Bottom,
        Self::Layer,
        Self::Shoes,
        Self::Hat,
        Self::Accessory,
    ];
    pub const REQUIRED: [Self; 3] = [Self::Top, Self::Bottom, Self::Shoes];

    pub fn label(self) -> &'static str {
        match self {
            Self::Top => "Tops",
            Self::Bottom => "Bottoms",
            Self::Layer => "Layers",
            Self::Shoes => "Shoes",
            Self::Hat => "Hats",
            Self::Accessory => "Accessories",
        }
    }

    fn layout_rank(self) -> u8 {
        match self {
            Self::Top | Self::Layer => 0,
            Self::Bottom => 1,
            Self::Shoes => 2,
            Self::Hat | Self::Accessory => 3,
        }
    }
}
#[derive(Clone, Copy, Debug, Deserialize, Eq, PartialEq, Serialize)]
pub enum Color {
    Chalk,
    Ink,
    Denim,
    Moss,
    Clay,
    Sand,
    Plum,
    Stone,
}
impl Color {
    pub const ALL: [Self; 8] = [
        Self::Chalk,
        Self::Ink,
        Self::Denim,
        Self::Moss,
        Self::Clay,
        Self::Sand,
        Self::Plum,
        Self::Stone,
    ];
    pub fn info(self) -> (&'static str, [u8; 3]) {
        match self {
            Self::Chalk => ("Chalk", [234, 225, 205]),
            Self::Ink => ("Ink", [47, 51, 57]),
            Self::Denim => ("Denim", [83, 112, 145]),
            Self::Moss => ("Moss", [119, 129, 93]),
            Self::Clay => ("Clay", [172, 100, 78]),
            Self::Sand => ("Sand", [169, 142, 105]),
            Self::Plum => ("Plum", [129, 92, 121]),
            Self::Stone => ("Stone", [129, 132, 135]),
        }
    }
    fn neutral(self) -> bool {
        matches!(
            self,
            Self::Chalk | Self::Ink | Self::Sand | Self::Stone | Self::Denim
        )
    }
}
#[derive(Clone, Copy, Debug, Default, Deserialize, Eq, PartialEq, Serialize)]
pub enum Occasion {
    #[default]
    Everyday,
    Work,
    Evening,
    Outdoors,
}
impl Occasion {
    pub const ALL: [Self; 4] = [Self::Everyday, Self::Work, Self::Evening, Self::Outdoors];
    pub fn label(self) -> &'static str {
        match self {
            Self::Everyday => "Everyday",
            Self::Work => "Work",
            Self::Evening => "Evening",
            Self::Outdoors => "Outdoors",
        }
    }
}
#[derive(Clone, Debug, Deserialize, Serialize)]
pub struct Piece {
    pub id: u64,
    pub name: String,
    pub category: Category,
    pub color: Color,
    pub occasion: Occasion,
    pub photo: Option<String>,
    pub favorite: bool,
    pub sample: bool,
}
#[derive(Clone, Debug, PartialEq, Deserialize, Serialize)]
pub struct Placement {
    pub piece: u64,
    pub x: f32,
    pub y: f32,
    pub width: f32,
    pub height: f32,
}
impl Placement {
    fn first(piece: &Piece) -> Self {
        let (x, y) = if piece.category.layout_rank() == 0 {
            (28.0, 40.0)
        } else {
            (72.0, 57.0)
        };
        Self::at(piece.id, [x, y, 46.0, 66.0])
    }

    fn at(piece: u64, [x, y, width, height]: [f32; 4]) -> Self {
        let mut placement = Self {
            piece,
            x,
            y,
            width,
            height,
        };
        placement.keep_inside();
        placement
    }

    pub fn keep_inside(&mut self) {
        self.width = self.width.clamp(MIN_PIECE_SIZE, MAX_PIECE_SIZE);
        self.height = self.height.clamp(MIN_PIECE_SIZE, MAX_PIECE_SIZE);
        self.x = self.x.clamp(self.width / 2.0, 100.0 - self.width / 2.0);
        self.y = self.y.clamp(self.height / 2.0, 100.0 - self.height / 2.0);
    }
    pub fn resize(&mut self, scale: f32) {
        let min = MIN_PIECE_SIZE / self.width.min(self.height);
        let max = MAX_PIECE_SIZE / self.width.max(self.height);
        let scale = scale.max(min).min(max);
        self.width *= scale;
        self.height *= scale;
        self.keep_inside();
    }
}
#[derive(Clone, Debug, Default, Deserialize, Serialize)]
pub struct Outfit {
    pub id: u64,
    pub name: String,
    pub occasion: Occasion,
    pub layout: Vec<Placement>,
    pub folders: Vec<String>,
}
#[derive(Clone, Debug, Deserialize, Serialize)]
pub struct Closet {
    next_id: u64,
    pub pieces: Vec<Piece>,
    pub outfits: Vec<Outfit>,
    pub folders: Vec<String>,
}
impl Closet {
    pub fn demo() -> Self {
        use Category::*;
        use Color::*;
        use Occasion::*;
        let pieces: Vec<_> = [
            ("Oxford shirt", Top, Denim, Work),
            ("Pleated trousers", Bottom, Sand, Work),
            ("Canvas trainers", Shoes, Chalk, Everyday),
            ("Canvas chore jacket", Layer, Moss, Outdoors),
            ("Boxy cotton tee", Top, Chalk, Everyday),
            ("Straight-leg jeans", Bottom, Denim, Everyday),
            ("Leather shoulder bag", Accessory, Clay, Evening),
            ("Merino crewneck", Top, Plum, Evening),
            ("Ribbed beanie", Hat, Stone, Outdoors),
        ]
        .into_iter()
        .enumerate()
        .map(|(i, (name, category, color, occasion))| Piece {
            id: i as u64 + 1,
            name: name.into(),
            category,
            color,
            occasion,
            photo: None,
            favorite: i == 0 || i == 3,
            sample: true,
        })
        .collect();
        let mut closet = Self {
            next_id: 11,
            pieces,
            outfits: Vec::new(),
            folders: vec!["Work".into()],
        };
        closet.outfits.push(Outfit {
            id: 10,
            name: "Easy layers".into(),
            occasion: Everyday,
            layout: [
                (4, 69.0, 42.0, 45.0, 46.0),
                (2, 35.0, 60.0, 40.0, 54.0),
                (1, 34.0, 31.0, 52.0, 52.0),
                (3, 66.0, 77.0, 43.0, 40.0),
            ]
            .map(|(piece, x, y, width, height)| Placement {
                piece,
                x,
                y,
                width,
                height,
            })
            .to_vec(),
            folders: Vec::new(),
        });
        closet
    }
    pub fn load(path: &Path) -> io::Result<Self> {
        serde_json::from_slice(&fs::read(path)?).map_err(io::Error::other)
    }
    pub fn save(&self, path: &Path) -> io::Result<()> {
        let dir = path
            .parent()
            .ok_or_else(|| io::Error::other("Missing storage folder"))?;
        fs::create_dir_all(dir)?;
        let staged = path.with_extension("tmp");
        fs::write(
            &staged,
            serde_json::to_vec_pretty(self).map_err(io::Error::other)?,
        )?;
        fs::rename(staged, path)
    }
    pub fn id(&mut self) -> u64 {
        let id = self.next_id;
        self.next_id += 1;
        id
    }
    pub fn get(&self, id: u64) -> Option<&Piece> {
        self.pieces.iter().find(|p| p.id == id)
    }
    pub fn remove_piece(&mut self, id: u64) {
        self.pieces.retain(|p| p.id != id);
        for outfit in &mut self.outfits {
            outfit.layout.retain(|p| p.piece != id);
        }
    }
    pub fn tidy(&self, ids: &[u64]) -> Vec<Placement> {
        let mut pieces: Vec<_> = ids.iter().filter_map(|id| self.get(*id)).collect();
        pieces.sort_by_key(|piece| piece.category.layout_rank());
        match pieces.as_slice() {
            [] => return Vec::new(),
            [piece] => return vec![Placement::first(piece)],
            [first, second] => {
                return vec![
                    Placement::at(first.id, [28.0, 40.0, 46.0, 66.0]),
                    Placement::at(second.id, [72.0, 57.0, 46.0, 66.0]),
                ];
            }
            _ => {}
        }
        if pieces.len() > 5 {
            let rows = pieces.len().div_ceil(3) as f32;
            return pieces
                .iter()
                .enumerate()
                .map(|(index, piece)| {
                    Placement::at(
                        piece.id,
                        [
                            ((index % 3) as f32 + 0.5) * 100.0 / 3.0,
                            ((index / 3) as f32 + 0.5) * 100.0 / rows,
                            88.0 / 3.0,
                            86.0 / rows,
                        ],
                    )
                })
                .collect();
        }

        let has_bottoms = pieces
            .iter()
            .any(|piece| piece.category == Category::Bottom);
        let has_clothing = pieces.iter().any(|piece| piece.category.layout_rank() <= 1);
        let mut slots = [true; 5];
        let assigned: Vec<_> = pieces
            .iter()
            .map(|piece| {
                let preferred = match piece.category {
                    Category::Bottom => Some(1),
                    Category::Shoes => Some(2),
                    Category::Top | Category::Layer if slots[0] => Some(0),
                    Category::Top | Category::Layer if !has_bottoms && slots[1] => Some(1),
                    Category::Top | Category::Layer => Some(3),
                    Category::Hat | Category::Accessory if has_clothing => {
                        Some(if !has_bottoms && slots[1] { 1 } else { 4 })
                    }
                    _ => None,
                };
                let index = preferred
                    .filter(|&index| slots[index])
                    .unwrap_or_else(|| slots.iter().position(|&free| free).unwrap());
                slots[index] = false;
                index
            })
            .collect();
        let positions = [
            [28.0, 31.0, 48.0, 52.0],
            [72.0, 53.0, 46.0, 65.0],
            [28.0, 80.0, 38.0, 30.0],
            [74.0, 19.0, 32.0, 30.0],
            [45.0, 57.0, 25.0, 23.0],
        ];
        pieces
            .iter()
            .zip(assigned)
            .map(|(piece, index)| {
                let mut position = positions[index];
                if piece.category == Category::Bottom && index == 1 && !slots[3] {
                    position[1] = 64.0;
                    position[3] = 58.0;
                }
                Placement::at(piece.id, position)
            })
            .collect()
    }
    pub fn suggestions(
        &self,
        occasion: Occasion,
        temperature: i32,
        keep: Option<u64>,
    ) -> Vec<Vec<u64>> {
        let use_samples = self.pieces.iter().all(|p| p.sample)
            || keep.and_then(|id| self.get(id)).is_some_and(|p| p.sample);
        let pinned = keep.and_then(|id| self.get(id));
        let mut pools: Vec<Vec<&Piece>> = Category::REQUIRED
            .iter()
            .map(|category| {
                let mut pieces: Vec<_> = self
                    .pieces
                    .iter()
                    .filter(|p| {
                        p.category == *category
                            && (use_samples || !p.sample)
                            && pinned
                                .is_none_or(|lock| lock.category != *category || lock.id == p.id)
                    })
                    .collect();
                pieces.sort_by_key(|p| (p.occasion != occasion, !p.favorite, p.id));
                pieces.truncate(SUGGESTION_TARGET);
                pieces
            })
            .collect();
        let mut extra: Vec<_> = self
            .pieces
            .iter()
            .filter(|p| {
                (use_samples || !p.sample)
                    && (pinned.is_some_and(|lock| p.id == lock.id)
                        || (temperature < 17
                            && p.category == Category::Layer
                            && pinned.is_none_or(|lock| lock.category != Category::Layer)))
            })
            .collect();
        extra.sort_by_key(|p| (p.occasion != occasion, !p.favorite, p.id));
        if let Some(lock) = pinned.filter(|p| !Category::REQUIRED.contains(&p.category)) {
            pools.push(vec![lock]);
        } else if temperature < 17 {
            let layers: Vec<_> = extra
                .into_iter()
                .filter(|p| p.category == Category::Layer)
                .take(3)
                .collect();
            if !layers.is_empty() {
                pools.push(layers);
            }
        }
        pools.retain(|pool| !pool.is_empty());
        let mut choices: Vec<Vec<&Piece>> = vec![Vec::new()];
        for pool in pools {
            choices = choices
                .into_iter()
                .flat_map(|set| {
                    pool.iter().map(move |p| {
                        let mut set = set.clone();
                        set.push(*p);
                        set
                    })
                })
                .collect();
        }
        choices.sort_by_cached_key(|set| {
            let color_clashes = set
                .iter()
                .filter(|p| !p.color.neutral())
                .count()
                .saturating_sub(1);
            let wrong_occasion = set
                .iter()
                .filter(|p| p.occasion != occasion && p.occasion != Occasion::Everyday)
                .count();
            let matching = set.iter().filter(|p| p.occasion == occasion).count();
            (
                wrong_occasion + color_clashes,
                usize::MAX - matching,
                set.iter().map(|p| p.id).collect::<Vec<_>>(),
            )
        });
        choices
            .into_iter()
            .filter(|s| !s.is_empty())
            .take(SUGGESTION_TARGET)
            .map(|set| set.into_iter().map(|p| p.id).collect())
            .collect()
    }
}

#[derive(Default)]
pub struct Editor {
    pub outfit: Outfit,
    pub selected: Option<u64>,
    undo: Vec<Vec<Placement>>,
    redo: Vec<Vec<Placement>>,
    nudge_start: Option<Vec<Placement>>,
}
impl Editor {
    pub fn open(outfit: Outfit) -> Self {
        Self {
            outfit,
            ..Self::default()
        }
    }
    pub fn commit(&mut self, before: Vec<Placement>) -> bool {
        let after = &self.outfit.layout;
        let changed = before.len() != after.len()
            || before.iter().zip(after).any(|(left, right)| {
                let geometry = |piece: &Placement| {
                    [piece.x, piece.y, piece.width, piece.height].map(|v| (v * 10.0).round())
                };
                left.piece != right.piece || geometry(left) != geometry(right)
            });
        if changed {
            if self.undo.len() == HISTORY {
                self.undo.remove(0);
            }
            self.undo.push(before);
            self.redo.clear();
        }
        changed
    }
    pub fn replace(&mut self, layout: Vec<Placement>) -> bool {
        self.finish_nudge();
        let before = std::mem::replace(&mut self.outfit.layout, layout);
        self.commit(before)
    }
    pub fn put_piece(&mut self, piece: &Piece, replace: bool) -> bool {
        let layout = &self.outfit.layout;
        if layout.iter().any(|slot| slot.piece == piece.id) {
            return false;
        }
        if replace && self.selected.is_some() {
            if !self.edit_selected(|layout, index| layout[index].piece = piece.id) {
                return false;
            }
        } else {
            if layout.len() >= BOARD_PIECE_LIMIT {
                return false;
            }
            let mut layout = layout.clone();
            let added = if layout.is_empty() {
                Placement::first(piece)
            } else {
                Placement::at(piece.id, [48.0, 48.0, 38.0, 42.0])
            };
            layout.push(added);
            self.replace(layout);
        }
        self.selected = Some(piece.id);
        true
    }
    pub fn nudge(&mut self, dx: f32, dy: f32, shift: bool) -> bool {
        let layout = &mut self.outfit.layout;
        let Some(index) = layout.iter().position(|p| Some(p.piece) == self.selected) else {
            return false;
        };
        self.nudge_start.get_or_insert_with(|| layout.clone());
        let start = (layout[index].x, layout[index].y);
        let step = if shift { 5.0 } else { 1.0 };
        layout[index].x += dx * step;
        layout[index].y += dy * step;
        layout[index].keep_inside();
        start != (layout[index].x, layout[index].y)
    }
    pub fn finish_nudge(&mut self) {
        if let Some(before) = self.nudge_start.take() {
            self.commit(before);
        }
    }
    pub fn can_undo(&self) -> bool {
        !self.undo.is_empty()
    }
    pub fn can_redo(&self) -> bool {
        !self.redo.is_empty()
    }
    pub fn history(&mut self, redo: bool) {
        self.finish_nudge();
        let (from, to) = if redo {
            (&mut self.redo, &mut self.undo)
        } else {
            (&mut self.undo, &mut self.redo)
        };
        if let Some(layout) = from.pop() {
            to.push(std::mem::replace(&mut self.outfit.layout, layout));
            self.selected = None;
        }
    }
    pub fn edit_selected(&mut self, edit: impl FnOnce(&mut Vec<Placement>, usize)) -> bool {
        self.finish_nudge();
        if let Some(index) = self
            .outfit
            .layout
            .iter()
            .position(|p| Some(p.piece) == self.selected)
        {
            let before = self.outfit.layout.clone();
            edit(&mut self.outfit.layout, index);
            return self.commit(before);
        }
        false
    }
}
