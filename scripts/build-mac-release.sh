#!/bin/sh
# Builds the Mac app of a release from a clean checkout: signed with the release certificate, zipped, and described in
# the appcast Sparkle reads, with the zip's signature. scripts/publish-release.sh publishes them with the APK. Needs:
#   ZAPITCH_MAC_IDENTITY            the PKCS12 file of scripts/create-mac-identity.sh
#   ZAPITCH_MAC_IDENTITY_PASSWORD   its password; read from the Keychain item "zapitch-mac-identity" if unset
#   Sparkle's private key, which its generate_keys keeps in the Keychain, or ZAPITCH_SPARKLE_KEY, a file of it
set -eu
cd "$(dirname "$0")/.."
fail() {
    echo "$1" >&2
    exit 1
}
: "${ZAPITCH_MAC_IDENTITY:?Set ZAPITCH_MAC_IDENTITY to the path of the release certificate.}"
if [ -z "${ZAPITCH_MAC_IDENTITY_PASSWORD:-}" ]; then
    ZAPITCH_MAC_IDENTITY_PASSWORD=$(security find-generic-password -s zapitch-mac-identity -w)
fi
[ -z "$(git status --porcelain)" ] || fail "Commit or remove your changes first, so the release matches its source."
scripts/check-changelog.sh
# Xcode's own tools, even where the command line ones are selected.
if [ -z "${DEVELOPER_DIR:-}" ] && [ -d /Applications/Xcode.app ]; then
    export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
fi

version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' tv/build.gradle.kts)
repo=https://github.com/asndiallo/zapitch
out=build/release-mac
zip="Zapitch-$version-mac.zip"
work=$(mktemp -d)
keychain="$work/release.keychain-db"
trap 'security delete-keychain "$keychain" 2> /dev/null || true; rm -rf "$work"' EXIT

# The certificate is in a keychain of its own only while it signs, so the login keychain never holds or trusts it.
keychain_password=$(/usr/bin/openssl rand -hex 16)
security create-keychain -p "$keychain_password" "$keychain"
security unlock-keychain -p "$keychain_password" "$keychain"
# A new keychain locks itself after five minutes, and a first build takes longer than that before it signs.
security set-keychain-settings "$keychain"
security import "$ZAPITCH_MAC_IDENTITY" -k "$keychain" -P "$ZAPITCH_MAC_IDENTITY_PASSWORD" -T /usr/bin/codesign > /dev/null
security set-key-partition-list -S apple-tool:,apple: -s -k "$keychain_password" "$keychain" > /dev/null
identity=$(security find-identity -p codesigning "$keychain" | sed -n 's/^ *1) \([0-9A-F]\{40\}\) .*/\1/p' | head -n 1)
[ -n "$identity" ] || fail "$ZAPITCH_MAC_IDENTITY holds no signing certificate."

./gradlew --no-daemon ktlintCheck macosArm64Test
(cd mac && xcodegen --quiet && xcrun swift-format lint --strict -r Zapitch)
project="mac/Zapitch.xcodeproj"
destination="platform=macOS,arch=arm64"
xcodebuild -quiet -project "$project" -scheme Zapitch -configuration Release -destination "$destination" \
    ZAPITCH_FEED_URL="$repo/releases/latest/download/appcast.xml" clean build
products=$(xcodebuild -project "$project" -scheme Zapitch -configuration Release -destination "$destination" \
    -showBuildSettings 2> /dev/null | sed -n 's/^ *BUILT_PRODUCTS_DIR = //p' | head -n 1)
packages="$(dirname "$(dirname "$(dirname "$products")")")/SourcePackages/artifacts/sparkle/Sparkle/bin"

rm -rf "$out"
mkdir -p "$out"
app="$work/Zapitch.app"
ditto "$products/Zapitch.app" "$app"
public_key=$(plutil -extract SUPublicEDKey raw "$app/Contents/Info.plist")
[ "$public_key" != SPARKLE_PUBLIC_KEY ] || fail "mac/project.yml has no Sparkle public key yet."
if [ -z "${ZAPITCH_SPARKLE_KEY:-}" ]; then
    [ "$("$packages/generate_keys" -p)" = "$public_key" ] || fail "The Keychain's Sparkle key isn't the app's."
fi

# Inside out, since each signature covers what it holds. Sparkle's helpers keep their entitlements.
sign() {
    codesign --force --sign "$identity" --keychain "$keychain" --timestamp=none "$@"
}
sparkle="$app/Contents/Frameworks/Sparkle.framework/Versions/B"
for helper in "$sparkle/XPCServices/Downloader.xpc" "$sparkle/XPCServices/Installer.xpc" "$sparkle/Autoupdate" \
    "$sparkle/Updater.app"; do
    [ ! -e "$helper" ] || sign --preserve-metadata=entitlements "$helper"
done
for framework in "$app"/Contents/Frameworks/*.framework; do
    sign "$framework"
done
sign --preserve-metadata=entitlements "$app"
codesign --verify --deep --strict "$app"
codesign -d -r- "$app" 2>&1 | grep -q "certificate leaf" || fail "The app isn't signed with the release certificate."

ditto -c -k --sequesterRsrc --keepParent "$app" "$out/$zip"
(cd "$out" && shasum -a 256 "$zip" > "$zip.sha256")
if [ -n "${ZAPITCH_SPARKLE_KEY:-}" ]; then
    signature=$("$packages/sign_update" --ed-key-file "$ZAPITCH_SPARKLE_KEY" "$out/$zip")
else
    signature=$("$packages/sign_update" "$out/$zip")
fi
# Only this release: Sparkle reads the latest release's appcast, and offers what it lists if it's newer.
cat > "$out/appcast.xml" <<XML
<?xml version="1.0" encoding="utf-8"?>
<rss version="2.0" xmlns:sparkle="http://www.andymatuschak.org/xml-namespaces/sparkle">
  <channel>
    <title>Zapitch</title>
    <item>
      <title>Zapitch $version</title>
      <pubDate>$(LC_ALL=C date -u '+%a, %d %b %Y %H:%M:%S +0000')</pubDate>
      <link>$repo/releases/tag/v$version</link>
      <sparkle:version>$version</sparkle:version>
      <sparkle:shortVersionString>$version</sparkle:shortVersionString>
      <sparkle:minimumSystemVersion>14.0</sparkle:minimumSystemVersion>
      <enclosure url="$repo/releases/download/v$version/$zip" $signature type="application/octet-stream"/>
    </item>
  </channel>
</rss>
XML

# For scripts/publish-release.sh: which commit this is, and the certificate users can check the app against.
git rev-parse HEAD > "$out/commit"
codesign -d --extract-certificates="$work/certificate" "$app" 2> /dev/null
/usr/bin/openssl x509 -inform DER -in "${work}/certificate0" -noout -fingerprint -sha256 |
    sed 's/^.*=//; s/://g' | tr 'A-F' 'a-f' > "$out/certificate"
cat "$out/$zip.sha256"
