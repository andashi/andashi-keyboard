#!/usr/bin/env bash
set -euo pipefail

tag=${1:?usage: validate-release-tag.sh TAG}
if [[ ! "$tag" =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
    printf 'Invalid release tag: %s\n' "$tag" >&2
    exit 1
fi

if [[ "$(git cat-file -t "refs/tags/$tag" 2>/dev/null || true)" != tag ]]; then
    printf 'Expected an annotated release tag: %s\n' "$tag" >&2
    exit 1
fi

commit=$(git rev-parse "refs/tags/$tag^{commit}")
if ! git merge-base --is-ancestor "$commit" refs/remotes/origin/heliboard-v4.1; then
    printf 'Release tag is outside the Andashi 4.1 branch: %s\n' "$tag" >&2
    exit 1
fi
