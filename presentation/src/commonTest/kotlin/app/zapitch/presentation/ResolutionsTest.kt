package app.zapitch.presentation

import app.zapitch.domain.model.Station
import app.zapitch.domain.model.Variant
import app.zapitch.presentation.common.resolutions
import kotlin.test.Test
import kotlin.test.assertEquals

internal class ResolutionsTest {
    private fun station(vararg labels: String): Station {
        val channels =
            labels.mapIndexed { index, label ->
                testChannel(index + 1L).copy(variant = Variant("US/News", label, labels.size - index))
            }
        return Station("News", channels, channels.first())
    }

    @Test
    fun eachResolutionIsNamedOnceBestFirst() =
        assertEquals(listOf("4K", "FHD", "HD"), station("4K HDR", "4K", "FHD", "HD").resolutions())

    @Test
    fun anUnstatedOneIsKeptEmptyForTheAppToName() = assertEquals(listOf("HD", ""), station("HD", "").resolutions())

    @Test
    fun aSingleQualityIsNoChoice() = assertEquals(emptyList(), station("HD").resolutions())
}
