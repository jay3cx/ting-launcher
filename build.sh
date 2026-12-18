#!/bin/sh
# Run from a checkout with JDK 17, Android SDK 34, build-tools 35 and Rust.
set -eu
cd "$(dirname "$0")"
base="$PWD"
out="$base/build"
cache="${TING_CACHE:-$out/deps}"
sdk="${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}"
jdk="${JAVA_HOME:?Set JAVA_HOME to JDK 17}"
bt="$sdk/build-tools/35.0.0"
lib="$sdk/platforms/android-34/android.jar"
for tool in "$bt/aapt2" "$bt/zipalign" "$bt/lib/apksigner.jar" "$lib" "$jdk/bin/java" "$jdk/bin/keytool"; do
    if [ ! -f "$tool" ]; then echo "Missing $tool" >&2; exit 1; fi
done
mkdir -p "$out" "$cache"
cache=$(cd "$cache" && pwd)
tmp=$(mktemp -d "$out/work.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/res/values" "$tmp/lib/arm64-v8a" "$tmp/dex"

# Only run JARs with a pinned checksum, even on warm builds.
digest() {
    if command -v sha256sum >/dev/null; then sha256sum "$1" | cut -d' ' -f1
    else shasum -a 256 "$1" | cut -d' ' -f1; fi
}
cp_jars=""
while read -r expected name url; do
    dest="$cache/$name"
    if [ ! -f "$dest" ]; then
        curl -fsSL --retry 3 "$url" -o "$tmp/$name"
        [ "$(digest "$tmp/$name")" = "$expected" ] || { echo "Bad checksum for $name" >&2; exit 1; }
        mv "$tmp/$name" "$dest"
    fi
    [ "$(digest "$dest")" = "$expected" ] || { echo "Bad checksum for $dest" >&2; exit 1; }
    if [ "$name" != r8.jar ]; then cp_jars="${cp_jars:+$cp_jars:}$dest"; fi
done < scripts/dependencies.txt

# The Rust core is freestanding, without libc or C++ runtime dependencies.
host=$(rustc -vV | awk '/^host:/ {print $2}')
lld="$(rustc --print sysroot)/lib/rustlib/$host/bin/rust-lld"
rustc --edition 2021 --test native/core.rs -o "$tmp/test-core"
"$tmp/test-core"
rustc --edition 2021 --target aarch64-linux-android --crate-type lib -C opt-level=z \
    -C panic=abort --emit obj -o "$tmp/ting.o" native/core.rs
"$lld" -flavor gnu -shared -s --no-undefined --hash-style=both -z max-page-size=16384 \
    -z noexecstack -soname libting.so -o "$tmp/lib/arm64-v8a/libting.so" "$tmp/ting.o"

# Generate vector icons and theme artwork on the host.
cp app/styles.xml "$tmp/res/values/"
rustc --edition 2021 -O art/icons.rs -o "$tmp/icons"
"$tmp/icons" "$tmp/res/drawable"
CARGO_TARGET_DIR="$out/art" cargo run --locked --release --manifest-path art/Cargo.toml \
    -- "$tmp/res/drawable-nodpi"
"$bt/aapt2" compile --dir "$tmp/res" -o "$tmp/compiled.zip"
"$bt/aapt2" link --manifest app/AndroidManifest.xml -I "$lib" -o "$tmp/base.apk" "$tmp/compiled.zip"
"$jdk/bin/java" -Xmx1100m -cp "$cp_jars" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
    -no-reflect -no-stdlib -no-jdk -jvm-target 1.8 -classpath "$lib:$cache/kotlin-stdlib.jar" \
    app/*.kt -d "$tmp/home.jar"
"$jdk/bin/java" -Xmx1300m -cp "$cache/r8.jar" com.android.tools.r8.R8 --release --min-api 33 \
    --lib "$lib" --output "$tmp/dex" --pg-conf scripts/rules.pro "$tmp/home.jar" "$cache/kotlin-stdlib.jar"
(cd "$tmp" && zip -qj base.apk dex/classes.dex && zip -q base.apk lib/arm64-v8a/libting.so)
"$bt/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"

# A per-developer key lives outside the checkout and is reused for local updates.
umask 077
keys="${XDG_CONFIG_HOME:-$HOME/.config}/ting-launcher"
mkdir -p "$keys"
if [ ! -e "$keys/local.p12" ]; then
    if [ -e "$keys/pass" ]; then echo "Incomplete local signing setup in $keys" >&2; exit 1; fi
    openssl rand -hex 24 > "$keys/pass"
    "$jdk/bin/keytool" -genkeypair -keystore "$keys/local.p12" -storepass:file "$keys/pass" \
        -alias ting -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Ting local build"
fi
signer="$bt/lib/apksigner.jar"
"$jdk/bin/java" -jar "$signer" sign --ks "$keys/local.p12" --ks-pass file:"$keys/pass" \
    --v4-signing-enabled false --out "$tmp/Ting.apk" "$tmp/aligned.apk"
"$jdk/bin/java" -jar "$signer" verify "$tmp/Ting.apk"
"$bt/aapt2" dump permissions "$tmp/Ting.apk"
mv "$tmp/Ting.apk" "$out/Ting.apk"
echo "Built $out/Ting.apk"
