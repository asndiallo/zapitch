#!/bin/sh
# Builds the signed APK of a release, from a clean checkout. Needs the release key:
#   ZAPITCH_KEYSTORE            path of the PKCS12 file
#   ZAPITCH_KEYSTORE_PASSWORD   its password; on a Mac, read from the Keychain item "zapitch-release-key" if unset
set -eu
cd "$(dirname "$0")/.."

: "${ZAPITCH_KEYSTORE:?Set ZAPITCH_KEYSTORE to the path of the release key.}"
if [ -z "${ZAPITCH_KEYSTORE_PASSWORD:-}" ] && command -v security >/dev/null; then
    ZAPITCH_KEYSTORE_PASSWORD=$(security find-generic-password -s zapitch-release-key -w)
fi
: "${ZAPITCH_KEYSTORE_PASSWORD:?Set ZAPITCH_KEYSTORE_PASSWORD.}"
export ZAPITCH_KEYSTORE ZAPITCH_KEYSTORE_PASSWORD

if [ -n "$(git status --porcelain)" ]; then
    echo "Commit or remove your changes first, so the release matches its source." >&2
    exit 1
fi
scripts/check-changelog.sh
version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' tv/build.gradle.kts)
out=build/release

# The configuration cache would keep the password on disk.
./gradlew --no-daemon --no-configuration-cache clean ktlintCheck jvmTest :tv:lintRelease :tv:assembleRelease
rm -rf "$out"
mkdir -p "$out"
cp tv/build/outputs/apk/release/tv-release.apk "$out/zapitch-$version.apk"
(cd "$out" && shasum -a 256 "zapitch-$version.apk" > "zapitch-$version.apk.sha256")

apksigner=$(ls "${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}"/build-tools/*/apksigner | sort -V | tail -n 1)
"$apksigner" verify --print-certs "$out/zapitch-$version.apk" | grep -E 'certificate (DN|SHA-256)'
if "$apksigner" verify --print-certs "$out/zapitch-$version.apk" | grep -q 'CN=Android Debug'; then
    echo "That's the debug key, not the release key." >&2
    exit 1
fi
# For scripts/publish-release.sh: which commit this is, and the certificate users can check the APK against.
git rev-parse HEAD > "$out/commit"
"$apksigner" verify --print-certs "$out/zapitch-$version.apk" |
    sed -n 's/^Signer #1 certificate SHA-256 digest: //p' > "$out/certificate"
cat "$out/zapitch-$version.apk.sha256"
