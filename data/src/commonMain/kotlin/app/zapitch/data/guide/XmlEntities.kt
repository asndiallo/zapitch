package app.zapitch.data.guide

internal object XmlEntities {
    private val entity = Regex("&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|amp|lt|gt|quot|apos|nbsp);")
    private val named = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")
    private const val LAST_CODE_POINT = 0x10FFFF
    private const val SUPPLEMENTARY = 0x10000

    fun decode(text: String): String =
        if ('&' in text) entity.replace(text) { replacement(it.groupValues[1]) ?: it.value } else text

    private fun replacement(name: String): String? =
        when {
            name.startsWith("#x") -> name.drop(2).toIntOrNull(radix = 16)?.let(::character)
            name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::character)
            else -> named[name]
        }

    private fun character(code: Int): String? =
        when (code) {
            in 1 until SUPPLEMENTARY -> {
                code.toChar().toString()
            }

            in SUPPLEMENTARY..LAST_CODE_POINT -> {
                val rest = code - SUPPLEMENTARY
                charArrayOf((0xD800 + (rest shr 10)).toChar(), (0xDC00 + (rest and 0x3FF)).toChar()).concatToString()
            }

            else -> {
                null
            }
        }
}
