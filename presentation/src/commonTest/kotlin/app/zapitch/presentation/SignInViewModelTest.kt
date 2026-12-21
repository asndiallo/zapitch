package app.zapitch.presentation

import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import app.zapitch.presentation.signin.SignInViewModel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals

internal class SignInViewModelTest : ViewModelTest() {
    private val world = FakeWorld()
    private val viewModel = SignInViewModel(world.addSource, profile = null, firstProfileName = "Me")

    private fun submit(
        server: String,
        username: String = "user",
        password: String = "s3cret",
        target: SignInViewModel = viewModel,
    ) = target.submit(
        SignInMethod.Xtream,
        mapOf(SignInField.Server to server, SignInField.Username to username, SignInField.Password to password),
    )

    @Test
    fun firstSignInCreatesSourceAndProfile() =
        test {
            submit(" http://tv.example ", " user ", " s3cret ")
            advanceUntilIdle()
            assertEquals(Operation.Done, viewModel.operation.value)
            val source =
                world.sources.all.value
                    .single()
            assertEquals("tv.example", source.name)
            assertEquals(testAccount, world.vault.accounts[source.id])
            val profile =
                world.profiles.all.value
                    .single()
            assertEquals("Me" to setOf(source.id), profile.name to profile.sources)
        }

    @Test
    fun laterSourcesJoinTheGivenProfile() =
        test {
            submit("http://tv.example")
            advanceUntilIdle()
            val profile =
                world.profiles.all.value
                    .single()
                    .id
            submit("http://other.example", target = SignInViewModel(world.addSource, profile, "Me"))
            advanceUntilIdle()
            assertEquals(
                2,
                world.profiles.all.value
                    .single()
                    .sources.size,
            )
        }

    @Test
    fun signingInTwiceDoesNotDuplicateTheSource() =
        test {
            repeat(2) {
                submit("http://tv.example")
                advanceUntilIdle()
            }
            assertEquals(1, world.sources.all.value.size)
            assertEquals(1, world.profiles.all.value.size)
        }

    @Test
    fun keepsNothingWhenRejectedOrWhenLoadingFails() =
        test {
            world.provider.failure = ProviderException.InvalidLogin()
            submit("a")
            advanceUntilIdle()
            assertEquals(Operation.Failed(UiError.InvalidLogin), viewModel.operation.value)
            assertEquals(0, world.sources.all.value.size + world.profiles.all.value.size + world.vault.accounts.size)
        }

    @Test
    fun saysWhenAWebPageCameBackInPlaceOfData() =
        test {
            world.provider.failure = ProviderException.WebPage()
            submit("a")
            advanceUntilIdle()
            assertEquals(Operation.Failed(UiError.WebPage), viewModel.operation.value)
        }

    @Test
    fun hidesUnexpectedErrors() =
        test {
            world.provider.failure = IllegalStateException("http://x/s3cret")
            submit("a")
            advanceUntilIdle()
            assertEquals(Operation.Failed(UiError.Unknown), viewModel.operation.value)
        }

    @Test
    fun ignoresBlankFieldsAndRepeatedPresses() =
        test {
            submit("a", username = " ")
            advanceUntilIdle()
            assertEquals(Operation.Idle, viewModel.operation.value)
            repeat(3) { submit("a") }
            advanceUntilIdle()
            assertEquals(1, world.provider.authentications)
        }

    @Test
    fun buildsEveryKindOfAccountAndNamesItWithoutTheLogin() =
        test {
            val methods =
                listOf(
                    SignInMethod.M3u to listOf("http://u:s3cret@www.l.example/s3cret?p=s3cret"),
                    SignInMethod.Portal to listOf("http://p.example:8080/c", "00:1A"),
                )
            methods.forEach { (method, values) ->
                viewModel.submit(method, method.fields.zip(values).toMap())
                advanceUntilIdle()
            }
            assertEquals(
                listOf("l.example", "p.example"),
                world.sources.all.value
                    .map { it.name },
            )
            assertEquals(
                setOf(
                    ProviderAccount.M3u(methods[0].second[0]),
                    ProviderAccount.Portal("http://p.example:8080/c", "00:1A"),
                ),
                world.vault.accounts.values
                    .toSet(),
            )
        }
}
