//! Vector master artwork in a 100-unit optical grid. Emit Android vectors, never bitmaps.
use std::{env, fs, path::Path};
// Match the mask in Home.kt so vector tiles align with adjacent app icons.
const SHAPE: &str = concat!(
    "M35 0 H65 C76.5 0 82.8 .25 88.4 3.25 C92.1 5.17 94.83 7.9 96.75 11.6 C99.75 17.2 100 23.5 100 35 ",
    "V65 C100 76.5 99.75 82.8 96.75 88.4 C94.83 92.1 92.1 94.83 88.4 96.75 C82.8 99.75 76.5 100 65 100 ",
    "H35 C23.5 100 17.2 99.75 11.6 96.75 C7.9 94.83 5.17 92.1 3.25 88.4 C.25 82.8 0 76.5 0 65 ",
    "V35 C0 23.5 .25 17.2 3.25 11.6 C5.17 7.9 7.9 5.17 11.6 3.25 C17.2 .25 23.5 0 35 0 Z"
);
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

    // Both silhouettes share a gradient and the same optical centre as the clock.
    let green = |name, path| tile(name, "65FB80", "02B92B", fill("FFFFFF", path));
    green(
        "phone",
        concat!(
            "M18 30 C17 24 22 20 28 18 Q31 17 33 20 L40 31 ",
            "Q42 34 40 37 L37 42 Q35 45 38 49 ",
            "C42 55 47 60 53 64 Q56 66 59 64 L64 61 ",
            "Q67 59 70 61 L81 68 Q84 70 82 73 ",
            "C79 80 75 83 69 82 C50 79 21 49 18 30 Z"
        ),
    );
    green(
        "sms",
        concat!(
            "M50 17 C70 17 86 30 86 47 C86 64 70 77 50 77 ",
            "Q46 77 42 76.3 Q40 76 38 77.5 Q33 81 26 82.5 ",
            "Q24 82.8 25.5 81 Q29 77 30 73 Q30.5 72 29 71 ",
            "C20 66 14 57 14 47 C14 30 30 17 50 17 Z"
        ),
    );
}
