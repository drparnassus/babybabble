package com.drparnassus.babybabble.processing

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ResampleTest {
    @Test
    fun sameRateCopiesSamples() {
        val source = shortArrayOf(1, -2, 3, -4)
        val pcm = Resample.toAnalysisRate(source, Resample.ANALYSIS_RATE_HZ)
        assertEquals(Resample.ANALYSIS_RATE_HZ, pcm.sampleRateHz)
        assertArrayEquals(source, pcm.samples)
        assertEquals(false, pcm.samples === source)
    }

    @Test
    fun emptyStaysEmpty() {
        val pcm = Resample.toAnalysisRate(shortArrayOf(), 48_000)
        assertEquals(0, pcm.samples.size)
        assertEquals(Resample.ANALYSIS_RATE_HZ, pcm.sampleRateHz)
    }

    @Test
    fun integerDecimationAveragesGroups() {
        val source = shortArrayOf(0, 3, 6, 9, 12, 15)
        val out = Resample.resample(source, 48_000, 16_000)
        assertArrayEquals(shortArrayOf(3, 12), out)
    }

    @Test
    fun fortyEightKToSixteenKHasExpectedLength() {
        val source = ShortArray(48_000) { 100 }
        val pcm = Resample.toAnalysisRate(source, 48_000)
        assertEquals(16_000, pcm.samples.size)
        assertEquals(100.toShort(), pcm.samples[0])
        assertEquals(100.toShort(), pcm.samples[15_999])
    }

    @Test
    fun fortyFourOneToSixteenKHasExpectedLength() {
        val source = ShortArray(44_100)
        val pcm = Resample.toAnalysisRate(source, 44_100)
        assertEquals(16_000, pcm.samples.size)
    }
}
