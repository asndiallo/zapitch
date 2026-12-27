package app.zapitch.tv.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.zapitch.presentation.player.PlayerViewModel
import app.zapitch.tv.player.LivePlayer

/**
 * One time of watching live TV, from choosing a channel until it ends. What plays belongs to it rather than to the
 * full screen, so the picture can shrink beside the lists and come back on the same connection.
 */
@Stable
internal class LiveVisit(
    val route: Route.Player,
    private val create: (Route.Player) -> PlayerViewModel,
) {
    private val store = ViewModelStore()

    val viewModel: PlayerViewModel by lazy {
        ViewModelProvider.create(store, viewModelFactory { initializer { create(route) } })[PlayerViewModel::class]
    }

    /** Null while the app is left, or a screen on top has the connection. */
    var player: LivePlayer? by mutableStateOf(null)

    fun end() = store.clear()
}

/** The visits to live TV that are on [backStack], and the one that plays on beside the lists. */
@Stable
internal class LiveVisits(
    private val backStack: MutableList<Route>,
    private val create: (Route.Player) -> PlayerViewModel,
) {
    // By identity: the same channel opened again is another visit.
    private val visits = mutableListOf<LiveVisit>()

    /** What plays beside the lists of Live TV. */
    var corner: Route.Player? by mutableStateOf(null)
        private set

    /** The newest visit that hasn't ended, even below another screen. */
    val current: Route.Player? get() = backStack.lastOrNull { it is Route.Player } as Route.Player? ?: corner

    /** Whether [route] is in view, and so plays. */
    fun plays(route: Route.Player): Boolean =
        backStack.lastOrNull().let { top -> top === route || (top == Route.Shell && corner === route) }

    fun of(route: Route.Player): LiveVisit =
        visits.firstOrNull { it.route === route } ?: LiveVisit(route, create).also(visits::add)

    /** Leaves the full screen, for the lists it was opened from when [keep] says so. */
    fun leave(keep: Boolean) {
        val route = backStack.lastOrNull() as? Route.Player ?: return
        corner = route.takeIf { keep && it.fromLiveTv }
        backStack.removeAt(backStack.lastIndex)
    }

    fun expand() {
        val route = corner ?: return
        corner = null
        backStack.add(route)
    }

    fun stopCorner() {
        corner = null
    }

    fun endOthers() {
        val gone = visits.filter { visit -> visit.route !== corner && backStack.none { it === visit.route } }
        visits -= gone.toSet()
        gone.forEach { it.end() }
    }

    fun endAll() {
        visits.forEach { it.end() }
        visits.clear()
    }
}
