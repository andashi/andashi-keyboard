#!/usr/bin/env bash
set -euo pipefail

sdk=${ANDROID_HOME:?Android SDK location required}
tools="$sdk/build-tools/36.0.0"
if [[ ! -x "$tools/aapt2" || ! -x "$tools/apksigner" ]]; then
    manager=$(find "$sdk/cmdline-tools" -path '*/bin/sdkmanager' -type f -print -quit)
    if [[ ! -x "$manager" ]]; then
        echo 'Could not find sdkmanager in Android SDK command-line tools.' >&2
        exit 1
    fi
    "$manager" 'build-tools;36.0.0'
fi
[[ -x "$tools/aapt2" && -x "$tools/apksigner" ]]
