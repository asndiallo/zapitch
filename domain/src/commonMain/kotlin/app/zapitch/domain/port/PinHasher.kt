package app.zapitch.domain.port

/** Turns a PIN into something that can be kept. Each platform brings its own cryptography. */
public interface PinHasher {
    public fun newSalt(): ByteArray

    /** Slow on purpose, and the same for the same [pin] and [salt]. */
    public fun hash(
        pin: String,
        salt: ByteArray,
    ): ByteArray
}
