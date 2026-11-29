#!/usr/bin/env bash
set -euo pipefail

tag=${1:?usage: validate-release-tag.sh TAG COMMIT}
expected=${2:?release event commit is required}
if [[ ! "$tag" =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
    printf 'Invalid release tag: %s\n' "$tag" >&2
    exit 1
fi

ref="refs/tags/$tag"
# Checkout can leave the event commit directly at the tag ref.
git fetch --quiet --force --no-tags origin "$ref:$ref"

if [[ "$(git cat-file -t "$ref")" != tag ]]; then
    printf 'Expected an annotated release tag: %s\n' "$tag" >&2
    exit 1
fi

commit=$(git rev-parse "$ref^{commit}")
if [[ "$commit" != "$expected" ]]; then
    printf 'Release tag changed commits after the workflow started: %s\n' "$tag" >&2
    exit 1
fi

if ! git merge-base --is-ancestor "$commit" refs/remotes/origin/heliboard-v4.1; then
    printf 'Release tag is outside the Andashi 4.1 branch: %s\n' "$tag" >&2
    exit 1
fi
