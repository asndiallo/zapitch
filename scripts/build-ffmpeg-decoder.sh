#!/bin/bash
# Builds Media3's FFmpeg audio decoder into tv/libs, for the Media3 version in gradle/libs.versions.toml. Google doesn't
# publish it, and it must match Media3 exactly, so run this again after changing Media3's version.
#
# Needs the Android SDK with NDK r26b (ndk;26.1.10909125) and CMake (cmake;3.22.1), and a JDK. Takes a few minutes.
# Only decoders for formats a TV may lack go in: Android decodes AAC, MP3, Vorbis, Opus and FLAC itself.
set -euo pipefail
cd "$(dirname "$0")/.."
root=$(pwd)

FFMPEG_VERSION=6.0.1
FFMPEG_SHA256=9b16b8731d78e596b4be0d720428ca42df642bb2d78342881ff7f5bc29fc9623
NDK_VERSION=26.1.10909125
DECODERS=(ac3 eac3 dca truehd mp3)

media3=$(sed -n 's/^media3 = "\(.*\)"/\1/p' gradle/libs.versions.toml)
min_sdk=$(sed -n 's/.*minSdk = \([0-9]*\).*/\1/p' tv/build.gradle.kts)
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}
ndk="$sdk/ndk/$NDK_VERSION"
[ -d "$ndk" ] || { echo "Install the NDK: sdkmanager \"ndk;$NDK_VERSION\"" >&2; exit 1; }
case "$(uname -s)" in
    Darwin) host=darwin-x86_64 ;; # The NDK has only this name on Macs, Apple silicon included.
    *) host=linux-x86_64 ;;
esac

work="$root/build/ffmpeg-decoder"
rm -rf "$work"
mkdir -p "$work"
cd "$work"

git -c advice.detachedHead=false clone --quiet --depth 1 --branch "$media3" https://github.com/androidx/media media
module="$work/media/libraries/decoder_ffmpeg"

curl -fsSLO "https://ffmpeg.org/releases/ffmpeg-$FFMPEG_VERSION.tar.xz"
echo "$FFMPEG_SHA256  ffmpeg-$FFMPEG_VERSION.tar.xz" | shasum -a 256 -c -
mkdir "$module/src/main/jni/ffmpeg"
tar -xf "ffmpeg-$FFMPEG_VERSION.tar.xz" -C "$module/src/main/jni/ffmpeg" --strip-components 1

(cd "$module/src/main/jni" && ./build_ffmpeg.sh "$module/src/main" "$ndk" "$host" "$min_sdk" "${DECODERS[@]}")
# Only FFmpeg's own build reads it. Where file names ignore case, as on a Mac, C++'s <version> would find it instead.
rm "$module/src/main/jni/ffmpeg/VERSION"

# The JNI wrapper is compiled with the same NDK as FFmpeg, and aligned for devices with 16 KB memory pages, which this
# NDK doesn't do by itself.
cat >> "$module/build.gradle.kts" <<EOF

android {
  ndkVersion = "$NDK_VERSION"
  defaultConfig.externalNativeBuild.cmake.arguments += "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384"
}
EOF
echo "sdk.dir=$sdk" > media/local.properties
(cd media && ./gradlew --quiet --no-daemon :lib-decoder-ffmpeg:assembleRelease)

out="$root/tv/libs"
mkdir -p "$out"
rm -f "$out"/media3-decoder-ffmpeg-*.aar
aar="media3-decoder-ffmpeg-$media3.aar"
cp "$module/buildout/outputs/aar/lib-decoder-ffmpeg-release.aar" "$out/$aar" 2>/dev/null ||
    cp "$module"/build*/outputs/aar/*release.aar "$out/$aar"
echo "Built tv/libs/$aar with FFmpeg $FFMPEG_VERSION (${DECODERS[*]})"
