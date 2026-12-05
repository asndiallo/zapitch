package app.zapitch.domain

import app.zapitch.domain.model.Buffering
import app.zapitch.domain.playback.BufferPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BufferPlanTest {
    private val plans =
        Buffering.entries.flatMap { listOf(BufferPlan.streaming(it), BufferPlan.kept(it)) } + BufferPlan.onDemand

    @Test
    fun everyPlanIsOneMedia3Accepts() {
        // Media3 refuses to start a player otherwise.
        plans.forEach { plan ->
            assertTrue(plan.startMs <= plan.minMs && plan.resumeMs <= plan.minMs && plan.minMs <= plan.maxMs, "$plan")
        }
    }

    @Test
    fun whatTheTvKeepsIsReadOnlyAFewSecondsAhead() {
        // It's on the TV's storage: reading far ahead of a recording only fills memory.
        Buffering.entries.forEach { assertTrue(BufferPlan.kept(it).maxMs <= 10_000, "$it") }
    }

    @Test
    fun whatTheTvKeepsStartsAndWaitsAsChosen() {
        // At live, the kept stream arrives no faster than the provider sends it.
        Buffering.entries.forEach {
            val chosen = BufferPlan.streaming(it)
            val kept = BufferPlan.kept(it)
            assertEquals(chosen.startMs to chosen.resumeMs, kept.startMs to kept.resumeMs)
        }
    }

    @Test
    fun memoryIsCappedWhateverTheTimesSay() {
        // At 20 Mbps, 16 seconds.
        assertEquals(40 * 1024 * 1024, BufferPlan.MAX_BYTES)
    }
}
