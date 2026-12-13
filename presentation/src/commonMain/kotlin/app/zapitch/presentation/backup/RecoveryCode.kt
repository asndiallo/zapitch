package app.zapitch.presentation.backup

/**
 * What opens a backup, and the only thing that does: 20 characters, 100 random bits, so nobody can try them all. No
 * letter in it can be taken for a digit, and one typed instead of a digit is understood.
 */
public object RecoveryCode {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val LENGTH = 20
    private const val GROUP = 4

    /** [random] gives a number below the one it's given, and must be safe for secrets. */
    public fun make(random: (Int) -> Int): String =
        buildString { repeat(LENGTH) { append(ALPHABET[random(ALPHABET.length)]) } }

    /** In groups, to be read and written down. */
    public fun shown(code: String): String = code.chunked(GROUP).joinToString("-")

    /** The code in [typed], however it's spaced, or null when it can't be one. */
    public fun of(typed: String): String? =
        typed
            .filterNot { it == '-' || it.isWhitespace() }
            .uppercase()
            .replace('O', '0')
            .replace('I', '1')
            .replace('L', '1')
            .takeIf { code -> code.length == LENGTH && code.all { it in ALPHABET } }
}
