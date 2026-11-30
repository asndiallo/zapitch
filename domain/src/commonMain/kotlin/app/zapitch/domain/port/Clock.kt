package app.zapitch.domain.port

public fun interface Clock {
    public fun epochMillis(): Long
}
