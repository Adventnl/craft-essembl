use std::{
    fs, io,
    os::{unix::fs::DirBuilderExt, unix::fs::PermissionsExt, unix::process::CommandExt},
    path::Path,
    process::Command,
    time::{SystemTime, UNIX_EPOCH},
};

const HOST: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/fitting-room-native"));
const SITE: &[(&str, &[u8])] = include!(concat!(env!("OUT_DIR"), "/web-assets.rs"));

pub fn launch(screenshot: Option<&Path>, legacy: &Path) -> io::Result<()> {
    let timestamp = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_err(io::Error::other)?
        .as_nanos();
    let directory =
        std::env::temp_dir().join(format!("fitting-room-{}-{timestamp}", std::process::id()));
    fs::DirBuilder::new().mode(0o700).create(&directory)?;

    let result = (|| {
        for (name, bytes) in SITE {
            let target = directory.join(name);
            if let Some(parent) = target.parent() {
                fs::create_dir_all(parent)?;
            }
            fs::write(target, bytes)?;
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
