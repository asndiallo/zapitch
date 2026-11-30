package app.zapitch.tv.ui.signin

import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import app.zapitch.tv.R

/** Shared by the TV form and the phone form. */
internal val SignInMethod.label: Int
    get() =
        when (this) {
            SignInMethod.Xtream -> R.string.method_xtream
            SignInMethod.M3u -> R.string.method_m3u
            SignInMethod.Portal -> R.string.method_portal
        }

internal val SignInField.label: Int
    get() =
        when (this) {
            SignInField.Server -> R.string.server_address
            SignInField.Username -> R.string.username
            SignInField.Password -> R.string.password
            SignInField.PlaylistUrl -> R.string.playlist_url
            SignInField.PortalUrl -> R.string.portal_url
            SignInField.Mac -> R.string.mac_address
        }
