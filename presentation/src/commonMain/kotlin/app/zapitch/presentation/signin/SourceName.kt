package app.zapitch.presentation.signin

import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.address

/** A readable default name: the provider's host, never any part of the login. */
internal object SourceName {
    fun of(account: ProviderAccount): String = ofAddress(account.address)

    fun ofAddress(address: String): String =
        address
            .substringAfter("://")
            .substringBefore('/')
            .substringBefore('?')
            .substringAfterLast('@')
            .substringBefore(':')
            .removePrefix("www.")
}
