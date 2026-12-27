package app.zapitch.domain

import app.zapitch.domain.playback.PlaybackSpeed
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackSpeedTest {
    @Test
    fun pressesGoThroughEverySpeedAndBackToNormal() {
        val pressed = generateSequence(PlaybackSpeed.NORMAL, PlaybackSpeed::after).take(6).toList()
        assertEquals(listOf(1f, 1.25f, 1.5f, 2f, 0.75f, 1f), pressed)
        assertEquals(1f, PlaybackSpeed.after(3f), "one that isn't a choice goes back to normal")
    }

    @Test
    fun aMenuListsThemSlowestFirst() {
        assertEquals(PlaybackSpeed.choices.sorted(), PlaybackSpeed.choices)
        assertEquals(PlaybackSpeed.choices.toSet(), generateSequence(1f, PlaybackSpeed::after).take(5).toSet())
    }
}
