package app.zapitch.tv

import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.tv.navigation.Route
import app.zapitch.tv.navigation.goOnWith
import app.zapitch.tv.navigation.leaveAllBut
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
    fun aTitleFromTheHomeScreenTakesThePlaceOfWhatPlaysUnlessItsTheSame() {
        val film = PlayableKey(TitleKey(SourceId(1), TitleKind.Movie, 1))
        val stack = mutableListOf<Route>(Route.Shell, player(1))
        stack.goOnWith(film)
        assertEquals(listOf(Route.Shell, Route.Watch(film)), stack)
        stack.goOnWith(film)
        assertEquals(listOf(Route.Shell, Route.Watch(film)), stack)
    }

    @Test
    fun theSleepTimerClosesOnlyAPlayer() {
        val stack = mutableListOf<Route>(Route.Shell, Route.Groups, player(1))
        stack.stopPlaying()
        assertEquals(listOf(Route.Shell, Route.Groups), stack)
        stack.stopPlaying()
        assertEquals(listOf(Route.Shell, Route.Groups), stack)
    }

    @Test
    fun whatCameFromASourceThatIsGoneIsClosed() {
        val mine = TitleKey(SourceId(1), TitleKind.Movie, 1)
        val gone = mine.copy(source = SourceId(2))
        val stack =
            mutableListOf(Route.Shell, Route.TitlePage(mine), Route.TitlePage(gone), Route.Watch(PlayableKey(gone)))
        stack.leaveAllBut(setOf(SourceId(1)))
        assertEquals(listOf(Route.Shell, Route.TitlePage(mine)), stack)
    }
}
