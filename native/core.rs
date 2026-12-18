//! Tiny freestanding arm64 library. JNI accepts numbers only. Package labels stay on device.
#![cfg_attr(not(test), no_std)]
#![allow(non_snake_case)]
type Env = *mut core::ffi::c_void;
fn bounded(x: i32, a: i32, b: i32) -> i32 {
    if x < a {
        a
    } else if x > b {
        b
    } else {
        x
    }
}
// All geometry is in dp and uses the usable height above the navigation inset.
fn metric(index: i32, width: i32, height: i32, top: i32) -> i32 {
    let w = bounded(width, 240, 1600);
    let h = bounded(height, 320, 3000);
    let margin = bounded(w / 22, 10, 28);
    let column = (w - margin * 2) / 4;
    let size = bounded(column * 65 / 100, 40, 72).min(bounded((h - top) / 10, 40, 72));
    let dock = h - size - 44;
    let search = dock - 56;
    let hero = (w * 3 / 4).min((h - top) * 36 / 100);
    let room = search - hero;
    let pitch = bounded(room / 4, size + 19, size + 55);
    let start = search - pitch * 4 + (pitch - size - 22) / 2;
    match index {
        0 => size,
        1 => margin,
        2 => column,
        3 => start,
        4 => pitch,
        5 => search,
        6 => dock,
        7 => start.min(w * 81 / 100),
        8 => bounded((start - top) * 24 / 100, 34, 75),
        _ => 0,
    }
}
#[no_mangle]
pub extern "C" fn Java_io_github_jay3cx_ting_Home_metric(
    _: Env,
    _: Env,
    index: i32,
    w: i32,
    h: i32,
    top: i32,
) -> i32 {
    metric(index, w, h, top)
}
// Reconcile saved package slots after an install/uninstall. The caller supplies an occupied mask.
fn next(mask: u32, desired: i32) -> i32 {
    if (0..20).contains(&desired) && (mask & (1 << desired)) == 0 {
        return desired;
    }
    for i in 0..20 {
        if mask & (1 << i) == 0 {
            return i;
        }
    }
    -1
}
#[no_mangle]
pub extern "C" fn Java_io_github_jay3cx_ting_Home_slot(
    _: Env,
    _: Env,
    mask: i32,
    desired: i32,
) -> i32 {
    next(mask as u32, desired)
}
// Short diagonal taps must not cause an app launch or trigger the drawer.
fn gesture(dx: i32, dy: i32, elapsed: i32) -> i32 {
    let x = dx.unsigned_abs();
    let y = dy.unsigned_abs();
    if y < 12 && x < 12 {
        return 0;
    }
    if y >= (if elapsed < 270 { 36 } else { 64 }) && y > x + x / 2 {
        if dy < 0 {
            1
        } else {
            2
        }
    } else if x >= 60 && x > y + y / 2 {
        if dx < 0 {
            1
        } else {
            3
        }
    } else {
        -1
    }
}
#[no_mangle]
pub extern "C" fn Java_io_github_jay3cx_ting_Home_gesture(
    _: Env,
    _: Env,
    dx: i32,
    dy: i32,
    t: i32,
) -> i32 {
    gesture(dx, dy, t)
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn slots() {
        let mut mask = 0;
        for _ in 0..20 {
            let i = next(mask, 19);
            assert!(i >= 0);
            assert_eq!(mask & (1 << i), 0);
            mask |= 1 << i;
        }
        assert_eq!(next(mask, 1), -1)
    }
    #[test]
    fn gestures() {
        assert_eq!(gesture(2, 2, 50), 0);
        assert_eq!(gesture(50, 50, 50), -1);
        assert_eq!(gesture(4, -50, 160), 1);
        assert_eq!(gesture(10, 90, 700), 2);
    }
    #[test]
    fn grid() {
        for (w, h) in [
            (427, 920),
            (360, 755),
            (412, 860),
            (390, 790),
            (480, 990),
            (320, 640),
        ] {
            let m = |k| metric(k, w, h, 36);
            assert!(m(3) > 80);
            assert!(m(3) + m(4) * 3 + m(0) + 19 <= m(5));
            assert!(m(6) + m(0) < h);
            assert!(m(0) < m(2));
            assert!(m(5) + 38 < m(6));
        }
    }
}
