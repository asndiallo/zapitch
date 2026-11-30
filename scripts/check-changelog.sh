#!/bin/sh
# Fails unless the version being built is the newest release in the changelog, or the first version before any release.
set -eu
cd "$(dirname "$0")/.."

first=0.1.0
built=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' tv/build.gradle.kts)
listed=$(sed -n 's/^## \[\([0-9][^]]*\)\] - [0-9]\{4\}-[0-9]\{2\}-[0-9]\{2\}$/\1/p' CHANGELOG.md | head -n 1)
expected=${listed:-$first}

if [ "$built" != "$expected" ]; then
    echo "tv/build.gradle.kts builds '$built', but CHANGELOG.md says it should be '$expected'." >&2
    exit 1
fi
if ! grep -q '^## \[Unreleased\]$' CHANGELOG.md; then
    echo "CHANGELOG.md has no [Unreleased] section." >&2
    exit 1
fi
echo "Changelog matches $built."
