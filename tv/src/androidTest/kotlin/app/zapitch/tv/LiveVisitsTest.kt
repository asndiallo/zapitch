package app.zapitch.tv

import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.SourceId
import app.zapitch.tv.navigation.LiveVisits
import app.zapitch.tv.navigation.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveVisitsTest {
    private val stack = mutableListOf<Route>(Route.Shell)
    private val visits = LiveVisits(stack) { error("Nothing here plays") }

    private fun open(fromLiveTv: Boolean = true): Route.Player {
        val key = ChannelKey(SourceId(1), 1)
        return Route.Player(ChannelQuery.Exactly(listOf(key)), key, fromLiveTv).also(stack::add)
    }

    @Test
    fun aChannelShrinksBesideTheListsAndComesBackAsTheSameVisit() {
        val route = open()
        val visit = visits.of(route)
        visits.leave(keep = true)
        assertEquals(listOf<Route>(Route.Shell), stack)
        assertTrue(visits.plays(route))
        visits.endOthers()
        visits.expand()
        assertNull(visits.corner)
        assertTrue(visits.plays(route))
        assertSame(visit, visits.of(route))
    }

    @Test
    fun itEndsWhenItWasOpenedElsewhereOrTheSettingIsOff() {
        open(fromLiveTv = false)
        visits.leave(keep = true)
        assertNull(visits.current)
        open()
        visits.leave(keep = false)
        assertNull(visits.current)
    }

    @Test
    fun aScreenOnTopStopsItWithoutEndingTheVisit() {
        val route = open()
        val visit = visits.of(route)
        stack.add(Route.Groups)
        assertFalse(visits.plays(route))
        visits.endOthers()
        assertSame(visit, visits.of(route))
    }

    @Test
    fun theSameChannelOpenedAgainIsAnotherVisit() {
        val first = open()
        val visit = visits.of(first)
        visits.leave(keep = true)
        val second = open()
        visits.stopCorner()
        visits.endOthers()
        assertEquals(first, second)
        assertNotSame(visit, visits.of(second))
        assertFalse(visits.plays(first))
    }
}
