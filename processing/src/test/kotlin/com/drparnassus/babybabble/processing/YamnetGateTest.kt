package com.drparnassus.babybabble.processing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YamnetGateTest {
    @Test
    fun babyCryIsKept() {
        val scores = FloatArray(YamnetGate.CLASS_COUNT)
        scores[20] = 0.6f
        scores[0] = 0.1f
        assertTrue(YamnetGate.decide(scores).kept)
    }

    @Test
    fun babblingIsKept() {
        val scores = FloatArray(YamnetGate.CLASS_COUNT)
        scores[4] = 0.2f
        assertTrue(YamnetGate.decide(scores).kept)
    }

    @Test
    fun adultSpeechWithoutBabyIsDropped() {
        val scores = FloatArray(YamnetGate.CLASS_COUNT)
        scores[0] = 0.7f
        scores[20] = 0.05f
        assertFalse(YamnetGate.decide(scores).kept)
    }

    @Test
    fun televisionIsDropped() {
        val scores = FloatArray(YamnetGate.CLASS_COUNT)
        scores[518] = 0.55f
        assertFalse(YamnetGate.decide(scores).kept)
    }

    @Test
    fun dogIsDropped() {
        val scores = FloatArray(YamnetGate.CLASS_COUNT)
        scores[69] = 0.5f
        scores[70] = 0.4f
        assertFalse(YamnetGate.decide(scores).kept)
    }

    @Test
    fun classNamesMatchAudioSet() {
        assertEquals("Speech", YamnetGate.label(0))
        assertEquals("Baby cry, infant cry", YamnetGate.label(20))
        assertEquals("Snort", YamnetGate.label(41))
        assertEquals("Burst, pop", YamnetGate.label(428))
        assertEquals("Television", YamnetGate.label(518))
    }

    @Test
    fun unknownEventIsKept() {
        val scores = FloatArray(YamnetGate.CLASS_COUNT)
        scores[492] = 0.3f // Boing — not keep, speech, or junk
        assertTrue(YamnetGate.decide(scores).kept)
    }

    @Test
    fun raspberryLikeBurstIsKeptEvenWithSomeSpeech() {
        val scores = FloatArray(YamnetGate.CLASS_COUNT)
        scores[428] = 0.22f // Burst, pop
        scores[41] = 0.18f // Snort
        scores[0] = 0.30f // Speech
        assertTrue(YamnetGate.decide(scores).kept)
    }
}
