use crate::model::{Category, Piece};
use eframe::egui::{pos2, vec2, Color32, Mesh, Painter, Pos2, Rect, Shape, Stroke, TextureId};

pub fn garment(painter: &Painter, frame: Rect, piece: &Piece, photo: Option<(TextureId, f32)>) {
    if let Some((texture, aspect)) = photo {
        let width = frame.width().min(frame.height() * aspect);
        let photo_frame = Rect::from_center_size(frame.center(), vec2(width, width / aspect));
        painter.image(
            texture,
            photo_frame,
            Rect::from_min_max(Pos2::ZERO, pos2(1.0, 1.0)),
            Color32::WHITE,
        );
        return;
    }

    let side = frame.width().min(frame.height());
    let frame = Rect::from_center_size(frame.center(), vec2(side, side));
    let [r, g, b] = piece.color.info().1;
    let face = Color32::from_rgb(r, g, b);
    let seam = face.gamma_multiply(0.74);
    let light = Color32::from_rgb(
        r.saturating_add(19),
        g.saturating_add(17),
        b.saturating_add(15),
    );
    let scale = side / 100.0;
    let at = |x: f32, y: f32| frame.min + vec2(x * scale, y * scale);
    let fill = |points: &[(f32, f32)], color| {
        let vertices: Vec<_> = points.iter().map(|&(x, y)| at(x, y)).collect();
        let mut mesh = Mesh::default();
        for point in &vertices {
            mesh.colored_vertex(*point, color);
        }
        for triangle in triangulate(points) {
            mesh.add_triangle(triangle[0] as u32, triangle[1] as u32, triangle[2] as u32);
        }
        painter.add(Shape::mesh(mesh));
        painter.add(Shape::closed_line(
            vertices,
            Stroke::new((scale * 0.7).max(0.45), seam),
        ));
    };
    let line = |points: &[(f32, f32)], color| {
        let points = points.iter().map(|&(x, y)| at(x, y)).collect();
        painter.add(Shape::line(
            points,
            Stroke::new((scale * 0.9).max(0.45), color),
        ));
    };
    let details = side > 45.0;
    match piece.category {
        Category::Top | Category::Layer => {
            let layer = piece.category == Category::Layer;
            let short = piece.name.to_lowercase().contains("tee");
            let (cuff_x, cuff_y, edge_x, edge_y) = if short {
                (7., 44., 25., 53.)
            } else {
                (6., 75., 20., 80.)
            };
            fill(
                &[
                    (35., 15.),
                    (44., 12.),
                    (50., 17.),
                    (56., 12.),
                    (65., 15.),
                    (79., 21.),
                    (100. - cuff_x, cuff_y),
                    (100. - edge_x, edge_y),
                    (72., 42.),
                    (75., 86.),
                    (62., 89.),
                    (38., 89.),
                    (25., 86.),
                    (28., 42.),
                    (edge_x, edge_y),
                    (cuff_x, cuff_y),
                    (21., 21.),
                ],
                face,
            );
            if details {
                if layer || piece.name.to_lowercase().contains("shirt") {
                    fill(
                        &[(35., 15.), (43., 12.), (50., 19.), (42., 30.), (36., 23.)],
                        light,
                    );
                    fill(
                        &[(65., 15.), (57., 12.), (50., 19.), (58., 30.), (64., 23.)],
                        light,
                    );
                    line(&[(50., 19.), (50., 87.)], seam);
                    for y in [33., 44., 55., 66., 77.] {
                        painter.circle_filled(at(52., y), scale, seam);
                    }
                    if layer {
                        for x in [32., 59.] {
                            fill(
                                &[
                                    (x, 51.),
                                    (x + 10., 51.),
                                    (x + 10., 65.),
                                    (x + 8., 67.),
                                    (x, 66.),
                                ],
                                light,
                            );
                        }
                    }
                } else {
                    line(
                        &[(40., 15.), (45., 20.), (50., 22.), (55., 20.), (60., 15.)],
                        seam,
                    );
                    line(
                        &[(39., 16.), (45., 23.), (50., 25.), (55., 23.), (61., 16.)],
                        light,
                    );
                }
                line(&[(28., 83.), (40., 85.), (60., 85.), (72., 83.)], seam);
                line(
                    &[(cuff_x + 1., cuff_y - 4.), (edge_x + 1., edge_y - 5.)],
                    light,
                );
                line(
                    &[(99. - cuff_x, cuff_y - 4.), (99. - edge_x, edge_y - 5.)],
                    light,
                );
            }
        }
        Category::Bottom => {
            fill(
                &[
                    (25., 12.),
                    (75., 12.),
                    (79., 24.),
                    (78., 47.),
                    (82., 92.),
                    (55., 92.),
                    (50., 47.),
                    (45., 92.),
                    (18., 92.),
                    (22., 47.),
                    (21., 24.),
                ],
                face,
            );
            if details {
                line(&[(24., 19.), (76., 19.)], seam);
                line(&[(31., 21.), (30., 27.), (24., 32.)], seam);
                line(&[(69., 21.), (70., 27.), (76., 32.)], seam);
                line(&[(50., 19.), (50., 35.), (47., 39.)], seam);
                line(&[(35., 29.), (34., 55.), (31., 88.)], light);
                line(&[(65., 29.), (66., 55.), (69., 88.)], light);
                line(&[(20., 88.), (44., 88.)], seam);
                line(&[(56., 88.), (80., 88.)], seam);
                painter.circle_filled(at(50., 15.5), 1.3 * scale, light);
            }
        }
        Category::Shoes => {
            for offset in [-8., 12.] {
                fill(
                    &[
                        (11., 61. + offset),
                        (16., 53. + offset),
                        (35., 51. + offset),
                        (52., 42. + offset),
                        (60., 33. + offset),
                        (70., 37. + offset),
                        (76., 44. + offset),
                        (87., 42. + offset),
                        (91., 61. + offset),
                        (89., 66. + offset),
                        (16., 67. + offset),
                        (11., 64. + offset),
                    ],
                    face,
                );
                fill(
                    &[
                        (11., 61. + offset),
                        (35., 62. + offset),
                        (88., 59. + offset),
                        (92., 61. + offset),
                        (90., 68. + offset),
                        (17., 70. + offset),
                        (11., 67. + offset),
                    ],
                    Color32::from_rgb(247, 244, 231),
                );
                if details {
                    for dx in [0., 5., 10.] {
                        line(
                            &[
                                (47. + dx, 47. + offset - dx * 0.55),
                                (55. + dx, 50. + offset - dx * 0.55),
                            ],
                            seam,
                        );
                    }
                    line(
                        &[
                            (26., 52. + offset),
                            (30., 57. + offset),
                            (30., 61. + offset),
                        ],
                        light,
                    );
                }
            }
        }
        Category::Accessory => {
            line(
                &[
                    (28., 52.),
                    (31., 29.),
                    (36., 18.),
                    (46., 12.),
                    (54., 12.),
                    (64., 18.),
                    (69., 29.),
                    (72., 52.),
                ],
                seam,
            );
            fill(
                &[
                    (25., 43.),
                    (75., 43.),
                    (80., 49.),
                    (84., 81.),
                    (77., 87.),
                    (23., 87.),
                    (16., 81.),
                    (20., 49.),
                ],
                face,
            );
            fill(
                &[(24., 45.), (76., 45.), (72., 61.), (50., 68.), (28., 61.)],
                light,
            );
            if details {
                painter.rect_filled(
                    Rect::from_center_size(at(50., 64.), vec2(10., 6.) * scale),
                    1.5,
                    Color32::from_rgb(194, 162, 99),
                );
                line(&[(21., 79.), (26., 83.), (74., 83.), (79., 79.)], seam);
            }
        }
        Category::Hat => {
            fill(
                &[
                    (23., 62.),
                    (25., 43.),
                    (29., 30.),
                    (38., 22.),
                    (48., 18.),
                    (56., 19.),
                    (66., 24.),
                    (73., 34.),
                    (77., 51.),
                    (78., 64.),
                ],
                face,
            );
            fill(
                &[
                    (21., 59.),
                    (78., 58.),
                    (81., 61.),
                    (81., 75.),
                    (77., 79.),
                    (23., 79.),
                    (20., 75.),
                    (20., 63.),
                ],
                light,
            );
            if details {
                for i in 0..10 {
                    let x = 26. + i as f32 * 5.4;
                    line(&[(x, 61.), (x, 76.)], seam);
                }
            }
        }
    }
}

fn triangulate(points: &[(f32, f32)]) -> Vec<[usize; 3]> {
    let cross = |a: usize, b: usize, c: usize| {
        let (ax, ay) = points[a];
        let (bx, by) = points[b];
        let (cx, cy) = points[c];
        (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
    };
    let area: f32 = (0..points.len())
        .map(|i| {
            let (ax, ay) = points[i];
            let (bx, by) = points[(i + 1) % points.len()];
            ax * by - ay * bx
        })
        .sum();
    let direction = area.signum();
    let mut remaining: Vec<_> = (0..points.len()).collect();
    let mut indices = Vec::new();
    while remaining.len() >= 3 {
        let len = remaining.len();
        let ear = (0..len).find_map(|i| {
            let a = remaining[(i + len - 1) % len];
            let b = remaining[i];
            let c = remaining[(i + 1) % len];
            (cross(a, b, c) * direction > 0.0
                && !remaining.iter().copied().any(|d| {
                    d != a
                        && d != b
                        && d != c
                        && cross(a, b, d) * direction >= 0.0
                        && cross(b, c, d) * direction >= 0.0
                        && cross(c, a, d) * direction >= 0.0
                }))
            .then_some((i, [a, b, c]))
        });
        let Some((i, triangle)) = ear else { break };
        remaining.remove(i);
        indices.push(triangle);
    }
    indices
}
