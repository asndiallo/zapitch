#!/bin/sh
# Fails unless scripts/publish-release.sh publishes once, whole, and goes on after it was stopped. It works on a copy of
# the repository, with a stand-in for GitHub, so nothing is published. Needs jq.
set -eu
cd "$(dirname "$0")/.."

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=T GIT_AUTHOR_EMAIL=t@example.com
export GIT_COMMITTER_NAME=T GIT_COMMITTER_EMAIL=t@example.com
version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' tv/build.gradle.kts)
tag="v$version"

# As much of gh as the script uses. BREAK is a file whose upload goes wrong: "late" arrives but is said to fail, and
# "lost" doesn't arrive.
mkdir "$work/bin"
cat > "$work/bin/gh" <<'GH'
#!/bin/sh
set -eu
echo "$2" >> "$HUB/calls"
[ -z "${OFFLINE:-}" ] || { echo "error connecting to api.github.com" >&2; exit 1; }
case "$2" in
    create) mkdir "$HUB/files"; echo true > "$HUB/draft" ;;
    edit) echo false > "$HUB/draft" ;;
    upload)
        name=$(basename "$4")
        [ "${BREAK:-}" != "lost $name" ] || { echo "connection reset" >&2; exit 1; }
        cp "$4" "$HUB/files/$name"
        [ "${BREAK:-}" != "late $name" ] || { echo "ReleaseAsset.name already exists" >&2; exit 1; }
        ;;
    view)
        [ -f "$HUB/draft" ] || { echo "release not found" >&2; exit 1; }
        (cd "$HUB/files" && find . -type f | sed 's|^\./||' | while read -r name; do
            echo "{\"name\": \"$name\", \"digest\": \"sha256:$(shasum -a 256 "$name" | cut -d ' ' -f 1)\"}"
        done) | jq -s "{isDraft: $(cat "$HUB/draft"), assets: ., url: \"published\"}" | jq -r "$7"
        ;;
esac
GH
chmod +x "$work/bin/gh"
export PATH="$work/bin:$PATH"

# A repository whose main is on its origin, with both builds.
begin() {
    rm -rf "$work/origin" "$work/repo" "$work/hub"
    mkdir "$work/hub" "$work/repo"
    export HUB="$work/hub"
    git init --quiet --bare --initial-branch=main "$work/origin"
    mkdir "$work/repo/scripts" "$work/repo/tv"
    cp scripts/publish-release.sh scripts/check-changelog.sh "$work/repo/scripts"
    cp tv/build.gradle.kts "$work/repo/tv"
    cp CHANGELOG.md "$work/repo"
    echo build > "$work/repo/.gitignore"
    in_repo git init --quiet --initial-branch=main
    in_repo git remote add origin "$work/origin"
    commit
    built release "zapitch-$version.apk"
    built release-mac "Zapitch-$version-mac.zip"
    echo appcast > "$work/repo/build/release-mac/appcast.xml"
}
in_repo() { (cd "$work/repo" && "$@"); }
commit() {
    in_repo git add .
    in_repo git commit --quiet --allow-empty -m "A commit"
    in_repo git push --quiet origin main
}
built() {
    mkdir -p "$work/repo/build/$1"
    (
        cd "$work/repo/build/$1"
        echo "$2" > "$2"
        shasum -a 256 "$2" > "$2.sha256"
        git rev-parse HEAD > commit
        echo abcdef > certificate
    )
}
publish() { in_repo scripts/publish-release.sh "$@" > "$work/said" 2>&1; }
wrong() {
    echo "$1" >&2
    cat "$work/said" >&2
    exit 1
}
refuses() {
    if publish; then wrong "It published $1."; fi
    grep -q "$2" "$work/said" || wrong "It doesn't say why it won't publish $1."
}
is_public() {
    [ "$(cat "$HUB/draft")" = false ] || wrong "Not published $1."
    [ "$(find "$HUB/files" -type f | wc -l)" -eq 5 ] || wrong "Files are missing $1."
    [ "$(git -C "$work/origin" rev-parse "$tag^{commit}")" = "$(in_repo git rev-parse HEAD)" ] || wrong "Wrong tag $1."
}
uploads() { grep -c upload "$HUB/calls"; }

begin
publish --dry-run || wrong "The dry run fails."
if grep -qv view "$HUB/calls" || in_repo git rev-parse --quiet --verify "$tag" > /dev/null; then
    wrong "The dry run changed something."
fi
publish || wrong "It doesn't publish."
is_public "at once"
refuses "twice" "already published"

begin
BREAK="late zapitch-$version.apk.sha256" publish || wrong "It gives up on a file that arrived."
is_public "after a late answer"

begin
export BREAK="lost Zapitch-$version-mac.zip"
refuses "without the Mac app" "Run this again"
[ "$(cat "$HUB/draft")" = true ] || wrong "Published without the Mac app."
unset BREAK
echo damaged > "$HUB/files/zapitch-$version.apk"
before=$(uploads)
publish || wrong "It doesn't go on."
is_public "after it was stopped"
[ "$(($(uploads) - before))" -eq 4 ] || wrong "It doesn't send just what's missing or damaged."
cmp -s "$HUB/files/zapitch-$version.apk" "$work/repo/build/release/zapitch-$version.apk" || wrong "Still damaged."

begin
in_repo git tag "$tag"
publish || wrong "It doesn't go on from the tag."
is_public "after only the tag"

begin
in_repo git tag "$tag"
commit
built release "zapitch-$version.apk"
built release-mac "Zapitch-$version-mac.zip"
refuses "another commit" "already on another commit"

begin
export OFFLINE=1
refuses "without a connection" "Can't ask GitHub"
if in_repo git rev-parse --quiet --verify "$tag" > /dev/null; then wrong "It tagged without a connection."; fi
unset OFFLINE
echo "Publishing goes on where it stopped, and publishes once."
