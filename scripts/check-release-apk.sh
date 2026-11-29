#!/usr/bin/env bash
set -euo pipefail
apk=${1:?usage: check-release-apk.sh APK VERSION}
version=${2:?expected APK version}
tools=${ANDROID_HOME:?Android SDK location required}/build-tools/36.0.0
badging=$("$tools/aapt2" dump badging "$apk")
permissions=$("$tools/aapt2" dump permissions "$apk")
entries=$(unzip -Z1 "$apk")

if [[ "$badging" != *"package: name='org.andashi.keyboard'"* ||
      "$badging" != *"versionName='$version'"* || "$badging" == *"application-debuggable"* ||
      "$permissions" == *"android.permission.INTERNET"* ]]; then
    printf '%s\n' 'Unexpected package, version, debug flag or network permission in release APK' >&2
    exit 1
fi

for abi in arm64-v8a x86_64; do
    if ! grep -Fxq "lib/$abi/libjni_latinime.so" <<<"$entries"; then
        printf 'Release APK is missing the LatinIME library for %s\n' "$abi" >&2
        exit 1
    fi
done
