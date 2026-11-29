#!/usr/bin/env bash
set -euo pipefail
validator=$(cd "$(dirname "$0")" && pwd)/validate-release-tag.sh
repo=$(mktemp -d)
trap 'rm -rf "$repo"' EXIT
cd "$repo"
git init -q
git config user.name "Release Test"
git config user.email "release-test@example.invalid"
git commit -qm "Release branch base" --allow-empty
git update-ref refs/remotes/origin/heliboard-v4.1 HEAD
git tag -am "First release" v0.1.0
git tag v0.2.0
git commit -qm "Commit absent from release branch" --allow-empty
git tag -am "Not reviewed for release" v0.3.0
git tag -am "Malformed tag" v01.2.3

bash "$validator" v0.1.0
for tag in v0.2.0 v0.3.0 v01.2.3 v0.4.0; do
    if bash "$validator" "$tag"; then
        printf 'Unexpectedly accepted tag %s\n' "$tag" >&2
        exit 1
    fi
done
printf '%s\n' 'Release tag cases passed'
