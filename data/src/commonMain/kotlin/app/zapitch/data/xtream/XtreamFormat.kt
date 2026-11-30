package app.zapitch.data.xtream

import app.zapitch.domain.model.StreamFormat

internal val StreamFormat.extension: String
    get() =
        when (this) {
            StreamFormat.MpegTs -> "ts"
            StreamFormat.Hls -> "m3u8"
        }
