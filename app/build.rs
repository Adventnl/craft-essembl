use std::{
    env, fs,
    path::{Path, PathBuf},
    process::Command,
};

fn main() {
    println!("cargo:rerun-if-changed=native/Host.swift");
    println!("cargo:rerun-if-changed=native/Info.plist");
    if env::var("CARGO_CFG_TARGET_OS").as_deref() != Ok("macos") {
        return;
    }
    let output = PathBuf::from(env::var_os("OUT_DIR").expect("Cargo output directory"));
    println!("cargo:rerun-if-changed=web");
    let mut assets = Vec::new();
    collect_assets(Path::new("web"), &mut assets);
    assets.sort();
    let manifest: String = assets.iter().map(|asset| {
        let name = asset.strip_prefix("web").expect("web asset");
        format!("({name:?}, include_bytes!(concat!(env!(\"CARGO_MANIFEST_DIR\"), \"/\", {asset:?}))),\n")
    }).collect();
    fs::write(output.join("web-assets.rs"), format!("&[\n{manifest}]\n"))
        .expect("write web asset manifest");
    let target = match env::var("CARGO_CFG_TARGET_ARCH").as_deref() {
        Ok("aarch64") => "arm64-apple-macosx12.0",
        Ok("x86_64") => "x86_64-apple-macosx12.0",
        _ => panic!("unsupported Mac architecture"),
    };
    let status = Command::new("xcrun")
        .args([
            "swiftc",
            "-O",
            "-parse-as-library",
            "-target",
            target,
            "-module-cache-path",
        ])
        .arg(output.join("swift-cache"))
        .args([
            "-Xlinker",
            "-sectcreate",
            "-Xlinker",
            "__TEXT",
            "-Xlinker",
            "__info_plist",
            "-Xlinker",
            "native/Info.plist",
        ])
        .arg("native/Host.swift")
        .arg("-o")
        .arg(output.join("fitting-room-native"))
        .status()
        .expect("run the Swift compiler");
    assert!(status.success(), "compile the Fitting Room shell");
}

fn collect_assets(directory: &Path, assets: &mut Vec<PathBuf>) {
    for entry in fs::read_dir(directory).expect("open web assets") {
        let entry = entry.expect("read web asset");
        let path = entry.path();
        let kind = entry.file_type().expect("web asset type");
        if entry.file_name().to_string_lossy().starts_with('.') {
            continue;
        }
        if kind.is_dir() {
            collect_assets(&path, assets);
        } else if kind.is_file() {
            assets.push(path);
        }
    }
}
