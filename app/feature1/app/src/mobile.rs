use std::{
    fs, io,
    os::{unix::fs::DirBuilderExt, unix::fs::PermissionsExt, unix::process::CommandExt},
    path::Path,
    process::Command,
    time::{SystemTime, UNIX_EPOCH},
};

const HOST: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/fitting-room-native"));
const SITE: &[(&str, &[u8])] = &[
    ("index.html", include_bytes!("../web/index.html")),
    ("style.css", include_bytes!("../web/style.css")),
    ("stylist.js", include_bytes!("../web/stylist.js")),
    ("app.js", include_bytes!("../web/app.js")),
    (
        "pieces/jacket.webp",
        include_bytes!("../web/pieces/jacket.webp"),
    ),
    (
        "pieces/sweater.webp",
        include_bytes!("../web/pieces/sweater.webp"),
    ),
    (
        "pieces/jeans.webp",
        include_bytes!("../web/pieces/jeans.webp"),
    ),
    (
        "pieces/sneakers.webp",
        include_bytes!("../web/pieces/sneakers.webp"),
    ),
    ("pieces/bag.webp", include_bytes!("../web/pieces/bag.webp")),
    (
        "pieces/watch.webp",
        include_bytes!("../web/pieces/watch.webp"),
    ),
    ("pieces/tee.webp", include_bytes!("../web/pieces/tee.webp")),
    (
        "pieces/trousers.webp",
        include_bytes!("../web/pieces/trousers.webp"),
    ),
    (
        "pieces/loafers.webp",
        include_bytes!("../web/pieces/loafers.webp"),
    ),
];

pub fn launch(screenshot: Option<&Path>, legacy: &Path) -> io::Result<()> {
    let timestamp = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_err(io::Error::other)?
        .as_nanos();
    let directory =
        std::env::temp_dir().join(format!("fitting-room-{}-{timestamp}", std::process::id()));
    fs::DirBuilder::new().mode(0o700).create(&directory)?;

    let result = (|| {
        fs::create_dir(directory.join("pieces"))?;
        for (name, bytes) in SITE {
            fs::write(directory.join(name), bytes)?;
        }
        let host = directory.join("fitting-room-native");
        fs::write(&host, HOST)?;
        fs::set_permissions(&host, fs::Permissions::from_mode(0o700))?;

        Err(Command::new(host)
            .arg(&directory)
            .arg(screenshot.unwrap_or_else(|| Path::new("")))
            .arg(legacy.with_file_name("fitting-room.json"))
            .exec())
    })();
    let _ = fs::remove_dir_all(directory);
    result
}
