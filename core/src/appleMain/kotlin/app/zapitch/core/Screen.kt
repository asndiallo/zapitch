package app.zapitch.core

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlin.reflect.KClass

/** A screen's [model], held for Swift, which has no view model store: [close] it when the screen goes away. */
public class Screen<out T : ViewModel> internal constructor(
    type: KClass<T>,
    create: () -> T,
) {
    private val store = ViewModelStore()

    public val model: T = ViewModelProvider.create(store, viewModelFactory { addInitializer(type) { create() } })[type]

    /** Stops the model's work. */
    public fun close(): Unit = store.clear()
}

internal inline fun <reified T : ViewModel> screen(noinline create: () -> T): Screen<T> = Screen(T::class, create)
