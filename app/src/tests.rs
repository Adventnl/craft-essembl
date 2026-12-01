use super::*;

fn frame(studio: &mut Studio, ctx: &Context, events: Vec<egui::Event>) -> egui::FullOutput {
    ctx.run(
        egui::RawInput {
            screen_rect: Some(Rect::from_min_size(pos2(0.0, 0.0), vec2(1000.0, 750.0))),
            events,
            ..Default::default()
        },
        |ctx| {
            egui::CentralPanel::default().show(ctx, |ui| studio.studio(ui));
        },
    )
}

fn primary_pointer(pos: egui::Pos2, pressed: bool) -> egui::Event {
    egui::Event::PointerButton {
        pos,
        button: egui::PointerButton::Primary,
        pressed,
        modifiers: egui::Modifiers::default(),
    }
}

fn board_rect(studio: &mut Studio, ctx: &Context) -> Rect {
    frame(studio, ctx, vec![])
        .shapes
        .into_iter()
        .find_map(|shape| match shape.shape {
            egui::Shape::Rect(shape) if shape.fill == FIELDS[1] && shape.rect.height() > 190.0 => {
                Some(shape.rect)
            }
            _ => None,
        })
        .expect("visible outfit board")
}

#[test]
fn canvas_drag_uses_the_full_movement_and_undoes_once() {
    let ctx = Context::default();
    let mut studio = Studio::new(&ctx, None);
    studio.closet = Closet::demo();
    studio.open_editor(studio.closet.outfits[0].clone());

    let before = studio.editor.outfit.layout.clone();
    let top = before.last().unwrap();
    let board = board_rect(&mut studio, &ctx);
    let start = placement_rect(board, top).center();
    let middle = start + vec2(12.0, -8.0);
    let end = start + vec2(30.0, -17.0);
    frame(&mut studio, &ctx, vec![egui::Event::PointerMoved(start)]);
    frame(&mut studio, &ctx, vec![primary_pointer(start, true)]);
    frame(&mut studio, &ctx, vec![egui::Event::PointerMoved(middle)]);
    frame(&mut studio, &ctx, vec![egui::Event::PointerMoved(end)]);
    frame(&mut studio, &ctx, vec![primary_pointer(end, false)]);

    let moved = studio.editor.outfit.layout.last().unwrap();
    assert!((moved.x - (top.x + 30.0 / board.width() * 100.0)).abs() < 0.01);
    assert!((moved.y - (top.y - 17.0 / board.height() * 100.0)).abs() < 0.01);
    assert!(studio.editor_changed);
    studio.restore(false);
    assert_eq!(studio.editor.outfit.layout, before);
    assert!(!studio.editor.can_undo());
}

#[test]
fn repeated_nudges_commit_on_key_release() {
    let ctx = Context::default();
    let mut studio = Studio::new(&ctx, None);
    studio.closet = Closet::demo();
    studio.open_editor(studio.closet.outfits[0].clone());
    let before = studio.editor.outfit.layout.clone();
    let top = before.last().unwrap();
    let board = board_rect(&mut studio, &ctx);
    let center = placement_rect(board, top).center();
    frame(
        &mut studio,
        &ctx,
        vec![
            egui::Event::PointerMoved(center),
            primary_pointer(center, true),
        ],
    );
    frame(&mut studio, &ctx, vec![primary_pointer(center, false)]);
    frame(&mut studio, &ctx, vec![]);
    assert_eq!(studio.editor.selected, Some(top.piece));

    let arrow = |pressed, shift| egui::Event::Key {
        key: Key::ArrowRight,
        physical_key: None,
        pressed,
        repeat: false,
        modifiers: egui::Modifiers {
            shift,
            ..Default::default()
        },
    };
    frame(&mut studio, &ctx, vec![arrow(true, false)]);
    frame(
        &mut studio,
        &ctx,
        vec![arrow(true, true), arrow(true, false)],
    );
    assert_eq!(studio.editor.outfit.layout.last().unwrap().x, top.x + 7.0);
    assert!(!studio.editor.can_undo());

    frame(&mut studio, &ctx, vec![arrow(false, false)]);
    studio.restore(false);
    assert_eq!(studio.editor.outfit.layout, before);
    assert!(!studio.editor.can_undo());
    studio.restore(true);
    assert_eq!(studio.editor.outfit.layout.last().unwrap().x, top.x + 7.0);
}

#[test]
fn board_rejects_duplicates_and_can_swap_at_capacity() {
    let closet = Closet::demo();
    let mut item = closet.get(1).unwrap().clone();
    let mut editor = Editor::default();
    for id in 1..=RULES.piece_limit as u64 {
        item.id = id;
        assert!(editor.put_piece(&item, false));
    }
    let initial = editor.outfit.layout.clone();
    assert_eq!((initial[0].x, initial[0].y), (28.0, 40.0));
    assert_eq!(
        (
            initial[1].x,
            initial[1].y,
            initial[1].width,
            initial[1].height
        ),
        (48.0, 48.0, 38.0, 42.0)
    );
    assert!(!editor.put_piece(&item, true));
    item.id += 1;
    assert!(!editor.put_piece(&item, false));
    assert_eq!(editor.outfit.layout, initial);
    assert!(editor.put_piece(&item, true));
    let last = editor.outfit.layout.last().unwrap();
    assert_eq!(last.piece, item.id);
    assert_eq!((last.x, last.y), (48.0, 48.0));
    editor.history(false);
    assert_eq!(editor.outfit.layout, initial);
}

#[test]
fn arrangement_uses_roles_before_switching_to_a_grid() {
    let closet = Closet::demo();
    let curated = closet.tidy(&[3, 4, 2, 1]);
    assert_eq!(
        curated.iter().map(|p| p.piece).collect::<Vec<_>>(),
        [4, 1, 2, 3]
    );
    assert_eq!(
        (curated[2].x, curated[2].y, curated[2].height),
        (72.0, 64.0, 58.0)
    );
    let grid = closet.tidy(&[1, 2, 3, 4, 5, 6]);
    assert_eq!(grid[0].width, 88.0 / 3.0);
    assert_eq!((grid[0].y, grid[3].y, grid[3].height), (25.0, 75.0, 43.0));
}

#[test]
fn layout_history_ignores_changes_below_comparison_precision() {
    let closet = Closet::demo();
    let mut editor = Editor::open(closet.outfits[0].clone());
    let before = editor.outfit.layout.clone();
    editor.selected = Some(before[0].piece);
    assert!(!editor.edit_selected(|layout, index| layout[index].x += 0.01));
    assert!(!editor.can_undo());
    for _ in 0..RULES.history_limit + 1 {
        assert!(editor.edit_selected(|layout, index| layout[index].x -= 0.5));
    }
    for _ in 0..RULES.history_limit {
        assert!(editor.can_undo());
        editor.history(false);
    }
    assert!(!editor.can_undo());
    assert!((editor.outfit.layout[0].x - (before[0].x - 0.49)).abs() < 0.001);
}

#[test]
fn outfit_save_checks_name_limits_before_writing() {
    let ctx = Context::default();
    let mut studio = Studio::new(&ctx, None);
    studio.closet = Closet::demo();
    studio.open_editor(studio.closet.outfits[0].clone());
    let dir =
        std::env::temp_dir().join(format!("wardrobe-studio-name-test-{}", std::process::id()));
    std::fs::create_dir(&dir).unwrap();
    studio.data = dir.join("wardrobe.json");

    studio.editor.outfit.name = "😀".repeat(31);
    assert!(!studio.save_outfit());
    assert!(!studio.data.exists());
    studio.editor.outfit.name = "  Weekend\u{00A0}\t  outfit  ".into();
    assert!(studio.save_outfit());
    let stored = Closet::load(&studio.data).unwrap();
    std::fs::remove_file(&studio.data).unwrap();
    std::fs::remove_dir(dir).unwrap();
    assert_eq!(stored.outfits[0].name, "Weekend outfit");
}
