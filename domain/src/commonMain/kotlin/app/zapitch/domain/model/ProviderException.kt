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

    /** A web page came back in place of data: usually a router, network filter or captive portal answering for it. */
    public class WebPage : ProviderException("web page in place of data")
}
