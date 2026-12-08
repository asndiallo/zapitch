package app.zapitch.domain

import app.zapitch.domain.playback.MediaTrack
import app.zapitch.domain.playback.MediaTracks
import app.zapitch.domain.playback.TrackKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaTracksTest {
    private fun audio(
        languageName: String? = null,
        name: String? = null,
    ) = MediaTrack(TrackKind.Audio, "0:0", selected = false, languageName = languageName, name = name)

    @Test
    fun aTrackIsNamedByItsLanguageAndItsOwnName() {
        assertEquals("English  ·  Commentary", audio("English", "Commentary").label)
    }

    @Test
    fun aNameThatRepeatsTheLanguageIsSaidOnce() {
        assertEquals("English", audio("English", "English").label)
    }

    @Test
    fun aTrackWithoutEitherHasNoLabel() {
        assertEquals("", audio().label)
        assertEquals("Director", audio(name = "Director").label)
    }

    @Test
    fun aChoiceIsOfferedForSeveralSoundsOrAnySubtitles() {
        assertFalse(MediaTracks(audio = listOf(audio())).offersChoice)
        assertTrue(MediaTracks(audio = listOf(audio(), audio())).offersChoice)
        val subtitle = MediaTrack(TrackKind.Subtitles, "1:0", selected = false)
        assertTrue(MediaTracks(audio = listOf(audio()), subtitles = listOf(subtitle)).offersChoice)
    }
}
