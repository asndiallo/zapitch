package app.zapitch.tv

import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.SourceId
import app.zapitch.tv.navigation.Route
import app.zapitch.tv.navigation.stopPlaying
import app.zapitch.tv.navigation.watch
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderNavigationTest {
    private fun player(id: Long): Route.Player {
        val key = ChannelKey(SourceId(1), id)
        return Route.Player(ChannelQuery.Exactly(listOf(key)), key)
    }

    @Test
    fun aRemindedChannelTakesThePlaceOfOneBeingWatched() {
        val stack = mutableListOf<Route>(Route.Shell, player(2))
        stack.watch(player(1))
        assertEquals(listOf(Route.Shell, player(1)), stack)
    }

    @Test
    fun anywhereElseItOpensOnTop() {
        val stack = mutableListOf<Route>(Route.Shell, Route.Groups)
        stack.watch(player(1))
        assertEquals(listOf(Route.Shell, Route.Groups, player(1)), stack)
    }

    @Test
    fun theSleepTimerClosesOnlyAPlayer() {
        val stack = mutableListOf<Route>(Route.Shell, Route.Groups, player(1))
        stack.stopPlaying()
        assertEquals(listOf(Route.Shell, Route.Groups), stack)
        stack.stopPlaying()
        assertEquals(listOf(Route.Shell, Route.Groups), stack)
    }
}
