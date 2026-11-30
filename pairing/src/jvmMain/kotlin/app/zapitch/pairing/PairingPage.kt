package app.zapitch.pairing

import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import kotlinx.serialization.Serializable

/** The phone form's wording, supplied by the platform so it can be translated. */
public class PairingPage(
    public val title: String,
    /** Shown until the form is ready, so it must also make sense if the form never appears. */
    public val loading: String,
    public val send: String,
    public val sent: String,
    public val failed: String,
    public val methodLabel: (SignInMethod) -> String,
    public val fieldLabel: (SignInField) -> String,
) {
    /** The same methods and fields as on the TV, so the two can't drift apart. */
    internal fun form(): FormDto =
        FormDto(
            title = title,
            send = send,
            sent = sent,
            failed = failed,
            methods =
                SignInMethod.entries.map { method ->
                    MethodDto(
                        id = method.name,
                        label = methodLabel(method),
                        fields = method.fields.map { FieldDto(it.name, fieldLabel(it), it.inputType) },
                    )
                },
        )

    private val SignInField.inputType: String
        get() =
            when (this) {
                SignInField.Server, SignInField.PlaylistUrl, SignInField.PortalUrl -> "url"
                SignInField.Password -> "password"
                SignInField.Username, SignInField.Mac -> "text"
            }
}

@Serializable
internal data class FormDto(
    val title: String,
    val send: String,
    val sent: String,
    val failed: String,
    val methods: List<MethodDto>,
)

@Serializable
internal data class MethodDto(
    val id: String,
    val label: String,
    val fields: List<FieldDto>,
)

@Serializable
internal data class FieldDto(
    val id: String,
    val label: String,
    val type: String,
)
