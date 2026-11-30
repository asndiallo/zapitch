package app.zapitch.domain.model

/** Expected provider failures. They carry no URL or cause, because those can contain the login. */
public sealed class ProviderException(
    message: String,
) : Exception(message) {
    public class InvalidAddress : ProviderException("invalid address")

    public class InvalidLogin : ProviderException("login rejected")

    public class Inactive : ProviderException("account not active")

    public class Unreachable : ProviderException("provider unreachable")

    public class UnexpectedResponse : ProviderException("unexpected response")
}
