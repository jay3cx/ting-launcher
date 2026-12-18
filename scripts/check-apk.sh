#!/bin/sh
# Validate the installable artifact without accessing a phone.
set -eu
cd "$(dirname "$0")/.."
apk=build/Ting.apk
bt="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/35.0.0"
"${JAVA_HOME:?Set JAVA_HOME}/bin/java" -jar "$bt/lib/apksigner.jar" verify "$apk"
"$bt/zipalign" -c 4 "$apk"
perms=$("$bt/aapt2" dump permissions "$apk")
if [ "$perms" != 'package: io.github.jay3cx.ting' ]; then
    echo "Unexpected package or permissions" >&2
    echo "$perms" >&2
    exit 1
fi
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
unzip -q "$apk" -d "$tmp"
for name in relief dawn night; do
    test -s "$tmp/res/drawable-nodpi-v4/$name.jpg"
done
for name in clock date phone sms ting; do
    test -s "$tmp/res/drawable/i_$name.xml"
done
for name in metric slot gesture; do
    LC_ALL=C grep -aFq "Java_io_github_jay3cx_ting_Home_$name" "$tmp/lib/arm64-v8a/libting.so"
done
echo 'Verified package, permissions, alignment, signature, resources and JNI symbols.'
