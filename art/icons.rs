//! Vector master artwork in a 100-unit optical grid. Emit Android vectors, never bitmaps.
use std::{env, fs, path::Path};
const SHAPE: &str =
    "M50 0 C89 0 100 2 100 50 C100 90 98 100 50 100 C10 100 0 98 0 50 C0 10 2 0 50 0Z";
fn fill(color: &str, d: &str) -> String {
    format!(r##"<path android:fillColor="#{color}" android:pathData="{d}"/>"##)
}
fn line(color: &str, width: f32, d: &str) -> String {
    format!(
        r##"<path android:strokeColor="#{color}" android:strokeWidth="{width}" android:strokeLineJoin="round" android:strokeLineCap="round" android:pathData="{d}"/>"##
    )
}
fn circle(col: &str, x: f32, y: f32, r: f32) -> String {
    fill(
        col,
        &format!(
            "M{} {y}a{r} {r} 0 1 0 {} 0a{r} {r} 0 1 0 {} 0",
            x - r,
            2. * r,
            -2. * r
        ),
    )
}
fn disk(col: &str, r: f32) -> String {
    circle(col, 50., 50., r)
}
fn icon(dir: &Path, name: &str, a: &str, b: &str, g: String) {
    let xml = format!(
        r##"<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt" android:width="64dp" android:height="64dp" android:viewportWidth="100" android:viewportHeight="100">
 <path android:pathData="{SHAPE}"><aapt:attr name="android:fillColor"><gradient android:startX="50" android:startY="0" android:endX="50" android:endY="100" android:startColor="#{a}" android:endColor="#{b}"/></aapt:attr></path>
 <clip-path android:pathData="{SHAPE}"/>{g}
 <path android:pathData="{SHAPE}" android:strokeColor="#11000000" android:strokeWidth="1.35"/></vector>"##
    );
    fs::write(dir.join(format!("i_{name}.xml")), xml).unwrap();
}
fn main() {
    let path = env::args().nth(1).unwrap();
    let dir = Path::new(&path);
    fs::create_dir_all(dir).unwrap();
    let tile = |name, a, b, g| icon(dir, name, a, b, g);
    let white = |name, g| icon(dir, name, "FFFFFF", "FAFAF7", g);
    tile(
        "ting",
        "F8DBAE",
        "FFFAEA",
        circle("E67148", 65., 34., 17.)
            + &fill("729B94", "M0 59L24 43 62 70 100 51V100H0Z")
            + &fill("285351", "M0 76L36 66 47 75 96 49 100 49V100H0Z")
            + &line("F8F3DC", 3., "M32 82H69"),
    );
    white("date", String::new());
    tile("clock", "303030", "121212", disk("FFFFFF", 43.5));
}
