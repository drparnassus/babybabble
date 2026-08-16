package com.drparnassus.babybabble.processing

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

class WavIOTest {
    @Test
    fun roundTripMono16() {
        val file = Files.createTempFile("bb-wav", ".wav").toFile()
        try {
            val samples = shortArrayOf(0, 1, -1, Short.MAX_VALUE, Short.MIN_VALUE, 42)
            WavIO.writeMono16(file, samples, 48_000)
            val read = WavIO.readMono16(file)
            assertEquals(48_000, read.sampleRateHz)
            assertArrayEquals(samples, read.samples)
        } finally {
            file.delete()
        }
    }

    @Test
    fun streamingWriterMatchesBulkWrite() {
        val file = Files.createTempFile("bb-wav-stream", ".wav").toFile()
        try {
            WavIO.MonoWavWriter(file, 16_000).use { writer ->
                writer.write(shortArrayOf(1, 2, 3))
                writer.write(shortArrayOf(4, 5))
                assertEquals(5, writer.sampleCount)
            }
            val read = WavIO.readMono16(file)
            assertEquals(16_000, read.sampleRateHz)
            assertArrayEquals(shortArrayOf(1, 2, 3, 4, 5), read.samples)
        } finally {
            file.delete()
        }
    }

    @Test
    fun downmixAveragesChannels() {
        val stereo = shortArrayOf(0, 10, 4, 6)
        val mono = WavIO.downmixToMono(stereo, 2)
        assertArrayEquals(shortArrayOf(5, 5), mono)
    }
}
