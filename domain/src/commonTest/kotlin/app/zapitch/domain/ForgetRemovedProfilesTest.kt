package app.zapitch.domain

import app.zapitch.domain.usecase.ForgetRemovedProfiles.Companion.daysLeft
import kotlin.test.Test
import kotlin.test.assertEquals

class ForgetRemovedProfilesTest {
    private val day = 86_400_000L

    @Test
    fun aRemovedProfileIsKeptForThirtyDays() {
        val removed = 100 * day
        assertEquals(30, daysLeft(removed, removed))
        assertEquals(30, daysLeft(removed, removed + 1))
        assertEquals(1, daysLeft(removed, removed + 30 * day - 1))
        assertEquals(0, daysLeft(removed, removed + 30 * day))
        assertEquals(0, daysLeft(removed, removed + 90 * day))
        // The clock was set back.
        assertEquals(30, daysLeft(removed, removed - 50 * day))
    }
}
