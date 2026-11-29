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
release_commit=$(git rev-parse HEAD)
git tag -am "First release" v0.1.0
git tag v0.2.0
git commit -qm "Another commit on the release branch" --allow-empty
other_commit=$(git rev-parse HEAD)
git update-ref refs/remotes/origin/heliboard-v4.1 "$other_commit"
git commit -qm "Commit absent from release branch" --allow-empty
off_branch=$(git rev-parse HEAD)
git tag -am "Not reviewed for release" v0.3.0
git tag -am "Malformed tag" v01.2.3

git init -q --bare remote
git remote add origin "$repo/remote"
git push -q origin --tags

# Checkout may leave a commit SHA at the tag ref instead of the annotated object.
git update-ref refs/tags/v0.1.0 "$release_commit"
bash "$validator" v0.1.0 "$release_commit"
[[ "$(git cat-file -t refs/tags/v0.1.0)" == tag ]]
if bash "$validator" v0.1.0 "$other_commit"; then
    echo "Unexpectedly accepted a tag pointing to a different commit" >&2
    exit 1
fi

for tag in v0.2.0 v0.3.0 v01.2.3 v0.4.0; do
    if bash "$validator" "$tag" "$off_branch"; then
        printf 'Unexpectedly accepted tag %s\n' "$tag" >&2
        exit 1
    fi
done
printf '%s\n' 'Release tag cases passed'
