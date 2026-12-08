#!/bin/bash
# Builds the shared Kotlin code as a framework for the app, as Xcode asks for it (debug or release, this Mac's
# architecture). Xcode runs scripts without the shell's setup, so Java is found through mise as on the command line.
set -euo pipefail
cd "$SRCROOT/.."
export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
if command -v mise >/dev/null; then
  exec mise exec -- ./gradlew --quiet :core:embedAndSignAppleFrameworkForXcode
fi
exec ./gradlew --quiet :core:embedAndSignAppleFrameworkForXcode
