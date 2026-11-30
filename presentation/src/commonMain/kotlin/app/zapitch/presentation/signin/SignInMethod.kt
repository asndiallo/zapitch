package app.zapitch.presentation.signin

import app.zapitch.domain.model.ProviderAccount

public enum class SignInField { Server, Username, Password, PlaylistUrl, PortalUrl, Mac }

/** A way to sign in. The screen draws its fields from here, so a new method needs no new screen. */
public enum class SignInMethod(
    public val fields: List<SignInField>,
) {
    Xtream(listOf(SignInField.Server, SignInField.Username, SignInField.Password)),
    M3u(listOf(SignInField.PlaylistUrl)),
    Portal(listOf(SignInField.PortalUrl, SignInField.Mac)),
    ;

    /** Null until every field is filled in. */
    internal fun account(values: Map<SignInField, String>): ProviderAccount? {
        val entered = fields.map { values[it].orEmpty().trim() }
        if (entered.any(String::isEmpty)) return null
        return when (this) {
            Xtream -> ProviderAccount.Xtream(entered[0], entered[1], entered[2])
            M3u -> ProviderAccount.M3u(entered[0])
            Portal -> ProviderAccount.Portal(entered[0], entered[1])
        }
    }
}
