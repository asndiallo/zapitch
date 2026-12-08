#!/bin/bash
# Gives the app Android's versionName, the project's one version, so a release sets it in one place. Sparkle compares
# CFBundleVersion to offer an update, so both keys carry it.
set -euo pipefail
version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' "$SRCROOT/../tv/build.gradle.kts")
if [ -z "$version" ]; then
  echo "error: no versionName in tv/build.gradle.kts" >&2
  exit 1
fi
plist="$TARGET_BUILD_DIR/$INFOPLIST_PATH"
plutil -replace CFBundleShortVersionString -string "$version" "$plist"
plutil -replace CFBundleVersion -string "$version" "$plist"
