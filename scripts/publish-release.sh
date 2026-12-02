#!/bin/sh
# Tags and publishes the release that scripts/build-release.sh built: an annotated tag on that commit, and a GitHub
# release with the APK, its checksum and the changelog's notes for the version. Run it on main after trying the APK.
#   --dry-run   checks everything and prints the notes, without tagging or publishing
set -eu
cd "$(dirname "$0")/.."

fail() {
    echo "$1" >&2
    exit 1
}

version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' tv/build.gradle.kts)
tag="v$version"
out=build/release
apk="$out/zapitch-$version.apk"

scripts/check-changelog.sh
[ "$(git branch --show-current)" = main ] || fail "Publish from main."
[ -z "$(git status --porcelain)" ] || fail "Commit or remove your changes first."
git fetch --quiet origin main --tags
[ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || fail "main differs from GitHub's. Pull first."
if git rev-parse --quiet --verify "refs/tags/$tag" > /dev/null; then fail "$tag already exists."; fi
[ -f "$apk" ] || fail "There's no $apk. Run scripts/build-release.sh first."
[ "$(cat "$out/commit")" = "$(git rev-parse HEAD)" ] || fail "$apk was built from another commit. Build again."
(cd "$out" && shasum -a 256 -c "zapitch-$version.apk.sha256")

notes=$(mktemp)
trap 'rm -f "$notes"' EXIT
# The changelog's section for this version, without its heading, so the notes and the changelog never differ.
awk -v heading="## [$version]" 'index($0, heading) == 1 { found = 1; next } /^## \[/ { if (found) exit } found' \
    CHANGELOG.md > "$notes"
grep -q '[^[:space:]]' "$notes" || fail "CHANGELOG.md says nothing for $version."
# One blank line before what follows, however the section ends.
sed -e :a -e '/^[[:space:]]*$/{$d;N;ba' -e '}' "$notes" > "$notes.trimmed" && mv "$notes.trimmed" "$notes"
fingerprint=$(tr 'a-f' 'A-F' < "$out/certificate" | sed 's/../&:/g; s/:$//')
cat >> "$notes" <<NOTES

## Install

Install it over the previous version: your login, favorites and history are kept. You need Android TV or Google TV,
Android 8 or newer. The [README](https://github.com/asndiallo/zapitch#install-on-your-tv) explains how.

The APK's checksum is in the \`.sha256\` file. Its signing certificate has the SHA-256 fingerprint \`$fingerprint\`.
NOTES

if [ "${1:-}" = --dry-run ]; then
    echo "Would tag $(git rev-parse --short HEAD) as $tag and publish Zapitch $version with these notes:"
    cat "$notes"
    exit 0
fi

# Annotated, so it records who released it and when. Git signs it too when tag.gpgSign is set.
git tag -a "$tag" -m "Zapitch $version"
git push origin "$tag"
# A draft first: an immutable release can't take files once it's published.
gh release create "$tag" "$apk" "$apk.sha256" --verify-tag --draft --title "Zapitch $version" --notes-file "$notes"
gh release edit "$tag" --draft=false
gh release view "$tag" --json url --jq .url
