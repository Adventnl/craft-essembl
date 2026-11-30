use std::{env, path::PathBuf, process::Command};

fn main() {
    println!("cargo:rerun-if-changed=native/Host.swift");
    println!("cargo:rerun-if-changed=native/Info.plist");
    if env::var("CARGO_CFG_TARGET_OS").as_deref() != Ok("macos") {
        return;
    }
    let output = PathBuf::from(env::var_os("OUT_DIR").expect("Cargo output directory"));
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
