#!/bin/sh
# Tags and publishes the release that scripts/build-release.sh and scripts/build-mac-release.sh built: an annotated
# tag on that commit, and a GitHub release with the APK, the Mac app, their checksums, the appcast and the changelog's
# notes for the version. Run it on main after trying both. Every release carries the Mac app: Mac apps read the latest
# release's appcast, and without one they'd stop finding updates.
# If it stops on the way, run it again: it goes on from the tag, the draft and the files that GitHub already has.
#   --dry-run   checks everything and prints the notes, without tagging or publishing
set -eu
cd "$(dirname "$0")/.."
dry_run=${1:-}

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
if git rev-parse --quiet --verify "refs/tags/$tag" > /dev/null; then
    [ "$(git rev-parse "$tag^{commit}")" = "$(git rev-parse HEAD)" ] || fail "$tag is already on another commit."
fi
[ -f "$apk" ] || fail "There's no $apk. Run scripts/build-release.sh first."
[ "$(cat "$out/commit")" = "$(git rev-parse HEAD)" ] || fail "$apk was built from another commit. Build again."
(cd "$out" && shasum -a 256 -c "zapitch-$version.apk.sha256")
mac_out=build/release-mac
mac_zip="$mac_out/Zapitch-$version-mac.zip"
[ -f "$mac_zip" ] || fail "There's no $mac_zip. Run scripts/build-mac-release.sh first."
[ "$(cat "$mac_out/commit")" = "$(git rev-parse HEAD)" ] || fail "$mac_zip was built from another commit. Build again."
(cd "$mac_out" && shasum -a 256 -c "Zapitch-$version-mac.zip.sha256")
# What the release carries, as the script's arguments.
set -- "$apk" "$apk.sha256" "$mac_zip" "$mac_zip.sha256" "$mac_out/appcast.xml"

notes=$(mktemp)
trap 'rm -f "$notes"' EXIT

# "none", "draft" or "public". Only GitHub saying there's none counts as that, not a lost connection.
if draft=$(gh release view "$tag" --json isDraft --jq .isDraft 2> "$notes"); then
    if [ "$draft" = true ]; then release=draft; else release=public; fi
elif grep -q "release not found" "$notes"; then
    release=none
else
    fail "Can't ask GitHub about $tag: $(cat "$notes")"
fi
[ "$release" != public ] || fail "$tag is already published."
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
mac_fingerprint=$(tr 'a-f' 'A-F' < "$mac_out/certificate" | sed 's/../&:/g; s/:$//')
cat >> "$notes" <<NOTES

## Install on a Mac

Download \`Zapitch-$version-mac.zip\`, open it and move Zapitch to Applications. It needs a Mac with Apple silicon and
macOS 14 or newer. Apple hasn't checked it, which takes a paid membership, so the first time macOS refuses to open it:
open System Settings, Privacy & Security, and choose **Open Anyway** next to Zapitch. Later versions come through
Zapitch itself, which offers them and checks they're signed with the release key.

The zip's checksum is in its \`.sha256\` file. The app's signing certificate has the SHA-256 fingerprint
\`$mac_fingerprint\`.
NOTES

if [ "$dry_run" = --dry-run ]; then
    echo "Would tag $(git rev-parse --short HEAD) as $tag and publish Zapitch $version with $*, and these notes:"
    cat "$notes"
    [ "$release" = none ] || echo "A draft of it is on GitHub, and would be finished."
    exit 0
fi

# Annotated, so it records who released it and when. Git signs it too when tag.gpgSign is set.
git rev-parse --quiet --verify "refs/tags/$tag" > /dev/null || git tag -a "$tag" -m "Zapitch $version"
git push origin "$tag"
# A draft first: an immutable release can't take files once it's published.
if [ "$release" = none ]; then
    gh release create "$tag" --verify-tag --draft --title "Zapitch $version" --notes-file "$notes"
fi

# Whether the draft has this file, whole.
has() {
    digest=$(gh release view "$tag" --json assets --jq ".assets[] | select(.name == \"$(basename "$1")\") | .digest")
    [ "$digest" = "sha256:$(shasum -a 256 "$1" | cut -d ' ' -f 1)" ]
}
for file; do
    if has "$file"; then continue; fi
    echo "Uploading $(basename "$file")"
    # gh sends a file again when the answer is late, and fails if the first one arrived after all. So what counts is
    # what's there.
    gh release upload "$tag" "$file" --clobber || true
    has "$file" || fail "$(basename "$file") didn't arrive. Run this again to go on."
done
gh release edit "$tag" --draft=false --notes-file "$notes"
gh release view "$tag" --json url --jq .url
