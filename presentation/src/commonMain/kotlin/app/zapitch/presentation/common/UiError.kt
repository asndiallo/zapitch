package app.zapitch.presentation.common

import app.zapitch.domain.model.ProviderException

/** Failures the UI can explain. Wording belongs to each platform so it can be translated. */
public enum class UiError {
    InvalidAddress,
    InvalidLogin,
    InactiveAccount,
    Unreachable,
    UnexpectedResponse,
    WebPage,
    Unknown,
}

internal fun Exception.toUiError(): UiError =
    when (this) {
        is ProviderException.InvalidAddress -> UiError.InvalidAddress
        is ProviderException.InvalidLogin -> UiError.InvalidLogin
        is ProviderException.Inactive -> UiError.InactiveAccount
        is ProviderException.Unreachable -> UiError.Unreachable
        is ProviderException.UnexpectedResponse -> UiError.UnexpectedResponse
        is ProviderException.WebPage -> UiError.WebPage
        else -> UiError.Unknown
    }
