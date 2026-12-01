use eframe::egui::{ColorImage, Rect};
use std::{
    fs, io,
    path::{Path, PathBuf},
    process::Command,
    time::{SystemTime, UNIX_EPOCH},
};

pub(super) fn storage() -> PathBuf {
    let explicit = std::env::var_os("WARDROBE_STUDIO_DATA").map(PathBuf::from);
    #[cfg(target_os = "macos")]
    let base = std::env::var_os("HOME").map(|home| {
        PathBuf::from(home)
            .join("Library")
            .join("Application Support")
    });
    #[cfg(target_os = "windows")]
    let base = std::env::var_os("LOCALAPPDATA").map(PathBuf::from);
    #[cfg(not(any(target_os = "macos", target_os = "windows")))]
    let base = std::env::var_os("XDG_DATA_HOME")
        .map(PathBuf::from)
        .or_else(|| {
            std::env::var_os("HOME").map(|home| PathBuf::from(home).join(".local").join("share"))
        });
    explicit
        .unwrap_or_else(|| {
            base.unwrap_or_else(std::env::temp_dir)
                .join("Wardrobe Studio")
        })
        .join("wardrobe.json")
}
pub(super) fn choose_photo() -> io::Result<Option<PathBuf>> {
    select_file(false)
}
pub(super) fn choose_export() -> io::Result<Option<PathBuf>> {
    select_file(true).map(|p| {
        p.map(|mut p| {
            p.set_extension("png");
            p
        })
    })
}
fn select_file(save: bool) -> io::Result<Option<PathBuf>> {
    #[cfg(target_os = "macos")]
    let output = Command::new("osascript").arg("-e").arg(if save {
        "POSIX path of (choose file name with prompt \"Export outfit\" default name \"outfit.png\")"
    } else {
        "POSIX path of (choose file with prompt \"Choose a photo\" of type {\"public.image\"})"
    }).output()?;
    #[cfg(target_os = "windows")]
    let output = Command::new("powershell").args(["-NoProfile", "-STA", "-Command", if save {
        "Add-Type -AssemblyName System.Windows.Forms; $f = New-Object Windows.Forms.SaveFileDialog; $f.Filter = 'PNG|*.png'; if ($f.ShowDialog() -eq 'OK') { $f.FileName }"
    } else {
        "Add-Type -AssemblyName System.Windows.Forms; $f = New-Object Windows.Forms.OpenFileDialog; $f.Filter = 'Images|*.png;*.jpg;*.jpeg;*.webp'; if ($f.ShowDialog() -eq 'OK') { $f.FileName }"
    }]).output()?;
    #[cfg(not(any(target_os = "macos", target_os = "windows")))]
    let output = if save {
        Command::new("zenity")
            .args([
                "--file-selection",
                "--save",
                "--confirm-overwrite",
                "--filename=outfit.png",
            ])
            .output()?
    } else {
        Command::new("zenity")
            .args([
                "--file-selection",
                "--file-filter=Images | *.png *.jpg *.jpeg *.webp",
            ])
            .output()?
    };
    let selection = String::from_utf8_lossy(&output.stdout);
    if output.status.success() {
        return Ok((!selection.trim().is_empty())
            .then(|| PathBuf::from(selection.trim_end_matches(['\r', '\n']))));
    }
    let error = String::from_utf8_lossy(&output.stderr);
    if error.is_empty() || error.contains("(-128)") {
        Ok(None)
    } else {
        Err(io::Error::other(error.trim().to_owned()))
    }
}
pub(super) fn import_photo(path: &Path, data: &Path, id: u64) -> io::Result<(String, PathBuf)> {
    let mut reader = image::ImageReader::open(path)?.with_guessed_format()?;
    let mut limits = image::Limits::default();
    limits.max_image_height = Some(12000);
    limits.max_image_width = Some(12000);
    reader.limits(limits);
    let thumbnail = reader
        .decode()
        .map_err(io::Error::other)?
        .thumbnail(1024, 1024);
    let folder = data
        .parent()
        .ok_or_else(|| io::Error::other("Missing storage folder"))?
        .join("photos");
    fs::create_dir_all(&folder)?;
    let now = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_nanos();
    let key = format!("{id}-{now}.png");
    let output = folder.join(&key);
    if let Err(err) = thumbnail.save_with_format(&output, image::ImageFormat::Png) {
        let _ = fs::remove_file(&output);
        return Err(io::Error::other(err));
    }
    Ok((key, output))
}
pub(super) fn save_png(
    path: &Path,
    capture: &ColorImage,
    crop: Option<(Rect, f32)>,
) -> io::Result<()> {
    if let Some(parent) = path.parent().filter(|p| !p.as_os_str().is_empty()) {
        fs::create_dir_all(parent)?;
    }
    let [width, height] = capture.size;
    let (left, top, right, bottom) = if let Some((rect, scale)) = crop {
        (
            (rect.left() * scale).ceil().max(0.0) as usize,
            (rect.top() * scale).ceil().max(0.0) as usize,
            ((rect.right() * scale).floor() as usize).min(width),
            ((rect.bottom() * scale).floor() as usize).min(height),
        )
    } else {
        (0, 0, width, height)
    };
    if left >= right || top >= bottom {
        return Err(io::Error::other("The capture is empty"));
    }
    let mut pixels = Vec::with_capacity((right - left) * (bottom - top) * 4);
    for row in top..bottom {
        for color in &capture.pixels[row * width + left..row * width + right] {
            pixels.extend_from_slice(&color.to_srgba_unmultiplied());
        }
    }
    image::save_buffer_with_format(
        path,
        &pixels,
        (right - left) as u32,
        (bottom - top) as u32,
        image::ColorType::Rgba8,
        image::ImageFormat::Png,
    )
    .map_err(io::Error::other)
}
