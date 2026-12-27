#!/usr/bin/env bash
# Makes the TV app's font from Archivo's published one: only the weights and widths Zapitch uses, and Latin letters,
# which brings it from 660 KB to 450 KB. The system's fonts show every other script. Needs fonttools (pip install fonttools).
set -euo pipefail
cd "$(dirname "$0")/.."

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
source=https://raw.githubusercontent.com/google/fonts/main/ofl/archivo
curl -sfL -o "$work/full.ttf" "$source/Archivo%5Bwdth%2Cwght%5D.ttf"
curl -sfL -o tv/src/main/assets/licenses/archivo-ofl.txt "$source/OFL.txt"

fonttools varLib.instancer "$work/full.ttf" wdth=93:112 wght=400:700 -o "$work/axes.ttf"
pyftsubset "$work/axes.ttf" --output-file=tv/src/main/res/font/archivo.ttf \
    --unicodes='U+0020-024F,U+0259,U+02BB-02DC,U+0300-036F,U+1E00-1EFF,U+2000-206F,U+20A0-20BF,U+2100-2122,U+2190-2193,U+2212,U+2215' \
    --layout-features='kern,liga,mark,mkmk,ccmp,locl,tnum,lnum'
