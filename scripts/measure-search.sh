#!/usr/bin/env bash
# Times Search on the emulator at a large provider's size: a real playlist, such as iptv-org's public index.m3u, read
# once per source, with invented films, shows and guide (see SearchAtSizeTest):
#   curl -sLo /tmp/index.m3u https://iptv-org.github.io/iptv/index.m3u && scripts/measure-search.sh /tmp/index.m3u
# Sizes can be changed: scripts/measure-search.sh /tmp/index.m3u sources=3 guideSources=1 movies=60000 shows=15000
# It installs debug builds, which replaces the app and its data, so it refuses any device that isn't an emulator.
set -euo pipefail
[[ $# -ge 1 && -f "$1" ]] || { echo "usage: $0 <playlist file> [name=value ...]" >&2; exit 2; }
playlist="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
shift
cd "$(dirname "$0")/.."

serial="${ANDROID_SERIAL:-$(adb devices | awk '$1 ~ /^emulator-/ && $2 == "device" { print $1; exit }')}"
if [[ -z "$serial" || "$serial" != emulator-* || "$(adb -s "$serial" shell getprop ro.kernel.qemu | tr -d '\r')" != 1 ]]; then
  echo "No emulator to run on${serial:+ ($serial is not one)}. Start one; this never runs on a TV." >&2
  exit 1
fi
export ANDROID_SERIAL="$serial"

# The emulator reaches this computer at 10.0.2.2.
port=8766
python3 -I -m http.server --bind 127.0.0.1 --directory "$(dirname "$playlist")" "$port" >/dev/null 2>&1 &
server=$!
trap 'kill "$server" 2>/dev/null' EXIT

options=(-Pandroid.testInstrumentationRunnerArguments.class=app.zapitch.tv.SearchAtSizeTest
  "-Pandroid.testInstrumentationRunnerArguments.playlist=http://10.0.2.2:$port/$(basename "$playlist")")
for argument in "$@"; do options+=("-Pandroid.testInstrumentationRunnerArguments.$argument"); done

adb logcat -c
./gradlew -q :tv:connectedDebugAndroidTest "${options[@]}"
adb logcat -d -v raw -s SearchAtSize:I | grep -v '^-'
