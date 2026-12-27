# Third-party work

Zapitch is licensed under the GPL, version 3. These parts come from others and keep their own licenses, all of which can
be combined with it.

| Part | License | Where |
|---|---|---|
| [Material Symbols](https://github.com/google/material-design-icons) | Apache-2.0 | `tv/src/main/res/drawable/ic_*.xml`, converted to Android's format, and `mac/Zapitch/Assets.xcassets/Places` |
| [Archivo](https://github.com/Omnibus-Type/Archivo), the font of the TV and Mac apps | OFL-1.1 | `tv/src/main/res/font/archivo.ttf`, which the Mac app's build copies too, cut down by `scripts/build-font.sh`, with its license in `tv/src/main/assets/licenses` |
| [noble-ciphers](https://github.com/paulmillr/noble-ciphers) | MIT | `pairing/src/jvmMain/resources/app/zapitch/pairing/noble` |
| [FFmpeg](https://ffmpeg.org) 6.0.1, its AC-3, E-AC-3, DTS, TrueHD and MP3 decoders | LGPL-2.1-or-later | `tv/libs/media3-decoder-ffmpeg-*.aar` |
| [Media3's FFmpeg decoder](https://github.com/androidx/media/tree/release/libraries/decoder_ffmpeg) | Apache-2.0 | `tv/libs/media3-decoder-ffmpeg-*.aar` |
| [MPVKit](https://github.com/mpvkit/MPVKit) 1.0.0, its LGPL build: [libmpv](https://mpv.io), [FFmpeg](https://ffmpeg.org), libplacebo, MoltenVK, libass and the libraries it lists | LGPL-3.0 (MPVKit), LGPL-2.1-or-later (libmpv, FFmpeg, libplacebo), Apache-2.0 (MoltenVK), ISC (libass) and others | Downloaded by Xcode while building the Mac app, linked into it |
| [Sparkle](https://sparkle-project.org) 2.10.1 | MIT | Downloaded by Xcode while building the Mac app, part of it |

Libraries such as Kotlin, Jetpack Compose, Media3, Ktor, SQLDelight, Coil and ZXing are downloaded while building and
become part of the app. `gradle/libs.versions.toml` lists them.

`scripts/build-ffmpeg-decoder.sh` builds the FFmpeg decoder from [FFmpeg's source](https://ffmpeg.org/releases/ffmpeg-6.0.1.tar.xz)
and Media3's, and shows how. Google doesn't publish it, so it's kept in the repository.

Screenshots show [Big Buck Bunny](https://peach.blender.org), © 2008 Blender Foundation,
[CC BY 3.0](https://creativecommons.org/licenses/by/3.0/).

The demo provider (`scripts/demo-provider.py`) shows these posters of the
[Blender open movies](https://studio.blender.org/films), in `scripts/demo/open-movies`. Each was scaled to 300×450 and
cropped to fit; Caminandes's is cut from its episode cover. The plots are our own words.

| Poster | By | License | Source |
|---|---|---|---|
| Big Buck Bunny (2008) | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Big_buck_bunny_poster_big.jpg) |
| Elephants Dream (2006) | Bassam Kurdali, Andy Goralczyk and the Blender Foundation | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:ElephantsDreamPoster.jpg) |
| Sintel (2010) | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Sintel_poster.jpg) |
| Tears of Steel (2012) | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Tos-poster.png) |
| Cosmos Laundromat (2015) | Andy Goralczyk and the Blender Foundation | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:CosmosLaundromatPoster.jpg) |
| Spring (2019) | Blender Foundation | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Spring2019AlphaPosterBlender.jpg) |
| Sprite Fright (2021) | Blender Studio | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Sprite_Fright-movie_poster.jpg) |
| Caminandes: Llamigos (2016) | Blender Foundation | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Blender_Foundation_-_Caminandes_-_Episode_3_-_Llamigos_-_Cover_thumbnail.png) |

These stills are backdrops (1280×720) and episode pictures (480×270), scaled and cropped to 16:9.

| Still | By | License | Source |
|---|---|---|---|
| Big Buck Bunny (2008) | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Big.Buck.Bunny.-.Frank.Rinky.Gimera.png) |
| Elephants Dream (2006) | Ton Roosendaal and others | [CC BY 2.5](https://creativecommons.org/licenses/by/2.5/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Elephants_Dream_s3_both.jpg) |
| Sintel (2010) | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Sintel-screenshot-1.jpg) |
| Tears of Steel (2012) | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Tears_of_Steel_frame_00_1c.jpg) |
| Cosmos Laundromat (2015) | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:CosmosLaundromatFranck.jpg) |
| Caminandes: Llamigos (2016), backdrop | Blender Foundation | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Blender_Foundation_-_Caminandes_-_Episode_3_-_Llamigos_-_Riding_mine_cart_with_Koro_and_Oti_while_carrying_a_red_grape.png) |
| Caminandes: Llama Drama (2013) | Pablo Vazquez, Beorn Leonard, Francesco Siddi | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Pablo_Vazquez_-_Caminandes_-_Episode_1_-_Llama_Drama_-_Cover_thumbnail.png) |
| Caminandes: Gran Dillama (2013) | Francesco Siddi, Pablo Vazquez | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Caminandes_gran_dillama.png) |
| Caminandes: Llamigos (2016), episode | Blender Foundation | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Blender_Foundation_-_Caminandes_-_Episode_3_-_Llamigos_-_Koro_and_Oti_share_more_food_to_eat_at_night.png) |
