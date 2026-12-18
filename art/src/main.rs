//! Reproducible print textures at build time. No rendering loop on the phone.
use jpeg_encoder::{ColorType, Encoder};
use std::{fs, path::Path};
const W: usize = 1280;
const H: usize = 960;
type C = [f32; 3];
fn c(x: u32) -> C {
    [(x >> 16) as f32, (x >> 8 & 255) as f32, (x & 255) as f32]
}
fn tint(a: C, b: C, t: f32) -> C {
    let k = t.clamp(0., 1.);
    std::array::from_fn(|i| a[i] + (b[i] - a[i]) * k)
}
fn noise(mut x: u32) -> f32 {
    x ^= x >> 16;
    x = x.wrapping_mul(0x7feb352d);
    x ^= x >> 15;
    x = x.wrapping_mul(0x846ca68b);
    x ^= x >> 16;
    (x as f32 / u32::MAX as f32) * 2. - 1.
}
fn fade(t: f32) -> f32 {
    let k = t.clamp(0., 1.);
    k * k * (3. - 2. * k)
}
fn fb(x: f32, seed: u32) -> f32 {
    let i = x.floor() as i32 as u32;
    let p = noise(i.wrapping_add(seed));
    p + (noise(i.wrapping_add(seed).wrapping_add(1)) - p) * fade(x - x.floor())
}
fn terrain(x: f32, s: u32) -> f32 {
    let mut a = 1.;
    let mut d = 0.;
    for j in 0..8 {
        d += a * fb(x * (1 << j) as f32, s + 350 * j);
        a *= 0.575;
    }
    d
}
struct Lake {
    pixels: Vec<C>,
    night: bool,
}
impl Lake {
    fn paint(&mut self, x: f32, y: f32, r: f32, ink: C, alpha: f32) {
        for j in (y - r - 1.) as i32..=(y + r + 1.) as i32 {
            for i in (x - r - 1.) as i32..=(x + r + 1.) as i32 {
                if (0..W as i32).contains(&i) && (0..H as i32).contains(&j) {
                    let w = (r + 0.5 - ((x - i as f32).powi(2) + (y - j as f32).powi(2)).sqrt())
                        .clamp(0., 1.)
                        * alpha;
                    let v = &mut self.pixels[j as usize * W + i as usize];
                    *v = tint(*v, ink, w);
                }
            }
        }
    }
    fn line(&mut self, x: f32, y: f32, a: f32, b: f32, r: f32, ink: C, alpha: f32) {
        let n = ((a - x).abs() + (b - y).abs()).ceil() as i32 + 1;
        for i in 0..=n {
            let u = i as f32 / n as f32;
            self.paint(x + u * (a - x), y + u * (b - y), r, ink, alpha)
        }
    }
    fn scene(&mut self) {
        let night = self.night;
        let color = |v, w| if night { c(w) } else { c(v) };
        let paper = color(0xf8f5ee, 0x161918);
        let glow = color(0xffddbc, 0x765664);
        let sun = color(0xe26d43, 0xffedcb);
        let cx = 944.;
        let cy = 327.;
        for i in 0..W {
            let x = i as f32;
            let mut mountains = [0.; 5];
            for (k, h) in mountains.iter_mut().enumerate() {
                let slope = (x / W as f32 - 0.5) * [-170., 180., -220., 310., -310.][k];
                *h = [485., 535., 585., 681., 736.][k]
                    + slope
                    + terrain(x / 157., 124 + 1134 * k as u32) * [46., 37., 35., 31., 25.][k];
            }
            for j in 0..H {
                let y = j as f32;
                let idx = j * W + i;
                let r = ((x - cx).powi(2) + (y - cy).powi(2)).sqrt();
                let sky = tint(
                    color(0xf8f6ef, 0x172733),
                    color(0xffedd6, 0x455164),
                    fade(y / 560.),
                );
                let mut pixel = tint(sky, glow, 0.89 * fade(1. - r / 540.));
                pixel = tint(
                    pixel,
                    tint(sun, glow, fade((y - cy + 30.) / 140.) * 0.52),
                    106. - r,
                );
                let wisp = terrain(y / 22. + terrain(x / 390., 803) * 0.51, 265)
                    + terrain(x / 330., 194) * 0.53;
                pixel = tint(
                    pixel,
                    color(0xfffbee, 0xe4c4bd),
                    fade((wisp - 0.55) * 1.75)
                        * fade((y - 230.) / 140.)
                        * 0.50
                        * fade((x - 480.) / 350.),
                );
                let fog = color(0xfff5e6, 0x9b8381);
                if y >= 656. {
                    let wave = fb(y * 0.78, 523) * fb(x / 36., j as u32);
                    let water = tint(color(0xb8c4bb, 0x354c57), fog, 0.70 + wave * 0.22);
                    pixel = tint(water, paper, fade((y - 656.) / 244.));
                    pixel = tint(
                        pixel,
                        sun,
                        fade(1. - (x - cx + wave * 135.).abs() / 130.) * (0.54 + wave * 0.6),
                    );
                }
                for (k, &h) in mountains.iter().enumerate() {
                    let depth = y - h;
                    let edge = [656., 658., 665., 698., 730.][k]
                        + (if k < 3 { 0. } else { fb(x / 224., 57) * 9. });
                    if depth < 0. || y > edge {
                        continue;
                    }
                    let paint = if night {
                        [0x6d606e, 0x494762, 0x313a50, 0x1e2b3b, 0x101e26]
                    } else {
                        [0xe1b499, 0xb0aaa0, 0x859c99, 0x537775, 0x244f50]
                    };
                    let m =
                        (depth / [174., 163., 158., 154., 186.][k] + wisp * 0.048).clamp(0., 1.);
                    let far = tint(c(paint[k]), fog, m * [0.89, 0.78, 0.68, 0.56, 0.31][k]);
                    pixel = tint(pixel, far, (edge - y + 1.).min(depth + 0.25));
                }
                if night && y < 375. && r > 145. && noise(idx as u32) > 0.99963 {
                    pixel = tint(pixel, sun, 0.71);
                }
                self.pixels[idx] = pixel;
            }
            // Small irregular conifers along the near ridges.
            for k in 3..=4 {
                let h = mountains[k];
                if h > [684., 716.][k - 3] || noise(i as u32 + 300) < 0.45 {
                    continue;
                }
                let ink = if k == 3 {
                    color(0x517473, 0x1e2b3b)
                } else {
                    color(0x234e4d, 0x0f1e26)
                };
                let tall =
                    (0.58 + noise((i * 71) as u32) * 0.42) * (if k == 3 { 15. } else { 39. });
                for step in 0..tall as i32 {
                    let v = step as f32 / tall;
                    let spread =
                        v * tall * 0.14 * (0.74 + noise((i * 99 + step as usize) as u32) * 0.5);
                    self.line(
                        x,
                        h - tall + step as f32,
                        x - spread,
                        h - tall + step as f32 + spread,
                        0.65,
                        ink,
                        0.78,
                    );
                }
            }
        }
        let ink = color(0x223c3a, 0x16192b);
        for (x, y, s) in [
            (684., 318., 1.06),
            (737., 284., 0.82),
            (774., 328., 0.64),
            (799., 252., 0.53),
            (642., 357., 0.55),
        ] {
            for j in -21..=21 {
                let u = j as f32 / 21.;
                self.paint(
                    x + u * s * 23.,
                    y - s * (u.abs() * 23. - u * u * 15. + u * 4.),
                    s * (1.85 - u.abs() * 1.5),
                    ink,
                    0.95,
                );
            }
        }
        for j in 0..105 {
            let v = j as f32;
            let x = 412. + noise(j * 2) * 394.;
            let y = 690. + noise(j * 3) * 30. + v * 0.69;
            self.line(x, y, x + noise(j + 334) * 34., y, 0.65, glow, 0.52);
        }
        // A red-sailed boat with a faint broken reflection.
        for j in 0..55 {
            let v = j as f32;
            let t = v / 55.;
            let x = 628. - t.sqrt() * 24. + t * t * 7.;
            let red = color(0xb64a2c, 0xf69a67);
            self.line(x, 641. + v, 630., 641. + v, 0.62, red, 0.98);
            if j > 17 {
                self.line(
                    634.,
                    641. + v,
                    634. + (v - 17.) * 0.31,
                    641. + v,
                    0.63,
                    color(0xfffbdf, 0xf6d3ae),
                    0.97,
                );
            }
            if j % 3 == 0 {
                self.line(
                    x + noise(j) * 10.,
                    751. - v * 0.88,
                    630.,
                    751. - v * 0.88,
                    0.71,
                    red,
                    0.15,
                );
            }
        }
        self.line(631., 639., 631., 701., 0.86, ink, 1.);
        for u in -28..29 {
            let a = u as f32;
            self.line(
                629. + a,
                701. - a * a * 0.004,
                629. + a,
                706. - a * a * 0.009,
                0.69,
                ink,
                0.96,
            );
        }
        for (idx, pixel) in self.pixels.iter_mut().enumerate() {
            let y = (idx / W) as f32;
            let grain = noise(idx as u32) * 8.2 + noise((idx / 3) as u32) * 2.;
            for channel in pixel.iter_mut() {
                *channel += grain;
            }
            *pixel = tint(*pixel, paper, fade((y - 714.) / 211.));
        }
    }
}
// Two grazing edges on ivory paper. Fade to the exact page colour before the grid.
fn relief(out: &Path) {
    const WIDTH: usize = 1080;
    const HEIGHT: usize = 810;
    let paper = c(0xf6f5f1);
    let mut rgb = Vec::with_capacity(WIDTH * HEIGHT * 3);
    for j in 0..HEIGHT {
        let y = j as f32 / HEIGHT as f32;
        for i in 0..WIDTH {
            let x = i as f32 / WIDTH as f32;
            let mut col = tint(c(0xfbfaf6), c(0xdddcd6), 0.7 * x * x + 0.35 * y);
            for (k, (cx, cy, r)) in [(1.33f32, 1.43f32, 1.22f32), (1.64, 1.52, 1.39)]
                .into_iter()
                .enumerate()
            {
                let d = ((x - cx).powi(2) + (y * 0.75 - cy).powi(2)).sqrt() - r;
                let shadow = (-d.max(0.) * 13.).exp();
                let dark = if k == 0 { 0xb1aa9f } else { 0xaaa59b };
                let under = tint(col, c(dark), shadow * 0.57);
                let face = tint(c(0xfffefc), c(0xe5e2da), fade(-d * 5.));
                col = tint(under, face, fade((0.001 - d) * 500.));
            }
            let grain = noise((j * WIDTH + i) as u32) * 2.6;
            let color = tint(col.map(|v| v + grain), paper, fade((y - 0.67) / 0.29));
            rgb.extend(color.map(|v| v.round() as u8));
        }
    }
    Encoder::new_file(out.join("relief.jpg"), 91)
        .unwrap()
        .encode(&rgb, WIDTH as u16, HEIGHT as u16, ColorType::Rgb)
        .unwrap();
}
fn main() {
    let out = std::env::args().nth(1).unwrap();
    fs::create_dir_all(&out).unwrap();
    relief(Path::new(&out));
    for night in [false, true] {
        let mut lake = Lake {
            pixels: vec![[0.; 3]; W * H],
            night,
        };
        lake.scene();
        let rgb: Vec<u8> = lake
            .pixels
            .iter()
            .flat_map(|v| v.iter().map(|x| x.round() as u8))
            .collect();
        let fname = if night { "night.jpg" } else { "dawn.jpg" };
        Encoder::new_file(Path::new(&out).join(fname), 86)
            .unwrap()
            .encode(&rgb, W as u16, H as u16, ColorType::Rgb)
            .unwrap();
    }
}
