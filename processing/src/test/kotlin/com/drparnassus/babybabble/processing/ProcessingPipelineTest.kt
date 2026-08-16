package com.drparnassus.babybabble.processing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessingPipelineTest {
    private val pipeline = ProcessingPipeline()

    @Test
    fun emptyPcmYieldsNoClips() {
        assertTrue(pipeline.segment(PcmBuffer(shortArrayOf())).isEmpty())
    }

    @Test
    fun silenceYieldsNoClips() {
        assertTrue(pipeline.segment(pcm(1000 to 0)).isEmpty())
    }

    @Test
    fun oneBurstYieldsOneClipCoveringTheBurst() {
        val clips = pipeline.segment(pcm(300 to 0, 400 to 8_000, 300 to 0))
        assertEquals(1, clips.size)
        assertTrue(clips[0].startMs <= 300)
        assertTrue(clips[0].endMs >= 700)
        assertTrue(clips[0].endMs <= 1_000)
    }

    @Test
    fun twoBurstsSeparatedByASecondAreTwoClips() {
        val clips = pipeline.segment(
            pcm(200 to 0, 300 to 8_000, 800 to 0, 300 to 8_000, 200 to 0),
        )
        assertEquals(2, clips.size)
        assertTrue(clips[0].endMs < clips[1].startMs)
        assertTrue(clips[0].startMs < 500)
        assertTrue(clips[1].startMs > 900)
    }

    @Test
    fun closeBurstsMerge() {
        val clips = pipeline.segment(pcm(200 to 0, 200 to 8_000, 80 to 0, 200 to 8_000, 200 to 0))
        assertEquals(1, clips.size)
        assertTrue(clips[0].startMs <= 200)
        assertTrue(clips[0].endMs >= 680)
    }

    @Test
    fun shortClickIsDropped() {
        assertTrue(pipeline.segment(pcm(300 to 0, 20 to 8_000, 300 to 0)).isEmpty())
    }

    @Test
    fun continuousToneIsOneClip() {
        val clips = pipeline.segment(pcm(800 to 8_000))
        assertEquals(1, clips.size)
        assertTrue(clips[0].endMs - clips[0].startMs >= 700)
    }

    @Test
    fun clipSamplesMapsMillisecondsOntoSourceRate() {
        val source = ShortArray(48_000) { it.toShort() }
        val slice = clipSamples(source, 48_000, 100, 200)
        assertEquals(4_800, slice.size)
        assertEquals(4_800.toShort(), slice[0])
        assertEquals(9_599.toShort(), slice.last())
    }
}

private fun pcm(vararg parts: Pair<Int, Int>): PcmBuffer {
    val samples = parts.flatMap { (ms, amplitude) ->
        List(16 * ms) { amplitude.toShort() }
    }.toShortArray()
    return PcmBuffer(samples, 16_000)
}
