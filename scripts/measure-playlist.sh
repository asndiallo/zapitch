#!/usr/bin/env bash
# Measures reading a whole M3U playlist, such as iptv-org's public index.m3u:
#   curl -sLo /tmp/index.m3u https://iptv-org.github.io/iptv/index.m3u && scripts/measure-playlist.sh /tmp/index.m3u
# With --macos it's measured as the Mac app runs it, on Kotlin/Native, which needs Xcode.
# The JVM's numbers are a guide; memory on a TV is measured on the emulator.
set -euo pipefail
target=jvm
if [[ ${1:-} == --macos ]]; then
  target=macosArm64Release
  shift
fi
[[ $# -eq 1 && -f "$1" ]] || { echo "usage: $0 [--macos] <playlist file>" >&2; exit 2; }
cd "$(dirname "$0")/.."
ZAPITCH_PLAYLIST="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")" \
  ./gradlew -q ":data:${target}Test" --tests app.zapitch.data.PlaylistAtSizeTest --rerun
grep -ho 'round [0-9]*: [^<]*' "data/build/test-results/${target}Test/"TEST-*app.zapitch.data.PlaylistAtSizeTest.xml
