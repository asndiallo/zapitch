package app.zapitch.presentation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

/** Runs view models on a controllable main dispatcher. */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class ViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun installMain() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun removeMain() = Dispatchers.resetMain()

    protected fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher, testBody = block)
}
