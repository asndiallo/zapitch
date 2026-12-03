# Third-party work

Zapitch is licensed under the GPL, version 3. These parts come from others and keep their own licenses, all of which can
be combined with it.

| Part | License | Where |
|---|---|---|
| [Material Symbols](https://github.com/google/material-design-icons) | Apache-2.0 | `tv/src/main/res/drawable/ic_*.xml`, converted to Android's format |
| [noble-ciphers](https://github.com/paulmillr/noble-ciphers) | MIT | `pairing/src/jvmMain/resources/app/zapitch/pairing/noble` |
| [FFmpeg](https://ffmpeg.org) 6.0.1, its AC-3, E-AC-3, DTS, TrueHD and MP3 decoders | LGPL-2.1-or-later | `tv/libs/media3-decoder-ffmpeg-*.aar` |
| [Media3's FFmpeg decoder](https://github.com/androidx/media/tree/release/libraries/decoder_ffmpeg) | Apache-2.0 | `tv/libs/media3-decoder-ffmpeg-*.aar` |

Libraries such as Kotlin, Jetpack Compose, Media3, Ktor, SQLDelight, Coil and ZXing are downloaded while building and
become part of the app. `gradle/libs.versions.toml` lists them.

`scripts/build-ffmpeg-decoder.sh` builds the FFmpeg decoder from [FFmpeg's source](https://ffmpeg.org/releases/ffmpeg-6.0.1.tar.xz)
and Media3's, and shows how. Google doesn't publish it, so it's kept in the repository.

Screenshots show [Big Buck Bunny](https://peach.blender.org), © 2008 Blender Foundation,
[CC BY 3.0](https://creativecommons.org/licenses/by/3.0/).
