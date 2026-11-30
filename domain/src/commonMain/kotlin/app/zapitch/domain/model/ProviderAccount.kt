package app.zapitch.domain.model

/** Sign-in details for a provider. Every type redacts [toString] so a login can't leak into logs. */
public sealed interface ProviderAccount {
    public data class Xtream(
        val baseUrl: String,
        val username: String,
        val password: String,
    ) : ProviderAccount {
        override fun toString(): String = "Xtream(redacted)"
    }

    public data class M3u(
        val url: String,
    ) : ProviderAccount {
        override fun toString(): String = "M3u(redacted)"
    }

    /** A Stalker or MAG portal, where the MAC address acts as the login. */
    public data class Portal(
        val url: String,
        val mac: String,
    ) : ProviderAccount {
        override fun toString(): String = "Portal(redacted)"
    }
}

/** Where the provider is. It can contain a login, so it's as secret as the account. */
public val ProviderAccount.address: String
    get() =
        when (this) {
            is ProviderAccount.Xtream -> baseUrl
            is ProviderAccount.M3u -> url
            is ProviderAccount.Portal -> url
        }
