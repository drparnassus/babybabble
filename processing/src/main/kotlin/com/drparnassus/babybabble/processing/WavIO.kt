package com.drparnassus.babybabble.processing

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class WavPcm(
    val samples: ShortArray,
    val sampleRateHz: Int,
) {
    val durationMs: Long
        get() = if (sampleRateHz <= 0) 0L else samples.size * 1000L / sampleRateHz

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WavPcm) return false
        return sampleRateHz == other.sampleRateHz && samples.contentEquals(other.samples)
    }

    override fun hashCode(): Int = 31 * samples.contentHashCode() + sampleRateHz
}

/**
 * 16-bit PCM WAV, little-endian. Reads downmix stereo to mono.
 * Used for cache files and later for kept clips.
 */
object WavIO {
    fun writeMono16(file: File, samples: ShortArray, sampleRateHz: Int) {
        MonoWavWriter(file, sampleRateHz).use { it.write(samples) }
    }

    fun readMono16(file: File): WavPcm {
        RandomAccessFile(file, "r").use { raf ->
            val riff = raf.readFourCc()
            if (riff != "RIFF") throw IOException("Not a RIFF file")
            raf.skipBytes(4)
            val wave = raf.readFourCc()
            if (wave != "WAVE") throw IOException("Not a WAVE file")

            var sampleRate = 0
            var channels = 0
            var bitsPerSample = 0
            var audioFormat = 0
            var dataOffset = -1L
            var dataSize = 0

            while (raf.filePointer < raf.length() - 8) {
                val chunkId = raf.readFourCc()
                val chunkSize = raf.readIntLE()
                val chunkStart = raf.filePointer
                when (chunkId) {
                    "fmt " -> {
                        audioFormat = raf.readShortLE()
                        channels = raf.readShortLE()
                        sampleRate = raf.readIntLE()
                        raf.skipBytes(6)
                        bitsPerSample = raf.readShortLE()
                    }
                    "data" -> {
                        dataOffset = raf.filePointer
                        dataSize = chunkSize
                    }
                }
                raf.seek(chunkStart + unsigned(chunkSize) + (unsigned(chunkSize) % 2))
            }

            if (dataOffset < 0) throw IOException("WAVE has no data chunk")
            if (audioFormat != 1) throw IOException("Only PCM WAV is supported (format $audioFormat)")
            if (bitsPerSample != 16) throw IOException("Only 16-bit WAV is supported")
            if (channels < 1) throw IOException("WAVE has no channels")
            if (sampleRate <= 0) throw IOException("WAVE has invalid sample rate")

            raf.seek(dataOffset)
            val frameCount = dataSize / (channels * 2)
            val interleaved = ShortArray(frameCount * channels)
            val bytes = ByteArray(interleaved.size * 2)
            raf.readFully(bytes)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(interleaved)
            return WavPcm(downmixToMono(interleaved, channels), sampleRate)
        }
    }

    fun downmixToMono(interleaved: ShortArray, channelCount: Int): ShortArray {
        if (channelCount <= 1) return interleaved
        val frames = interleaved.size / channelCount
        val out = ShortArray(frames)
        var i = 0
        var f = 0
        while (f < frames) {
            var sum = 0
            repeat(channelCount) {
                sum += interleaved[i]
                i++
            }
            out[f] = (sum / channelCount).toShort()
            f++
        }
        return out
    }

    class MonoWavWriter(
        file: File,
        private val sampleRateHz: Int,
    ) : Closeable {
        private val raf: RandomAccessFile
        private var dataBytes = 0
        private var closed = false

        init {
            require(sampleRateHz > 0)
            file.parentFile?.mkdirs()
            raf = RandomAccessFile(file, "rw")
            raf.setLength(0)
            writeHeader(0)
        }

        fun write(samples: ShortArray, offset: Int = 0, length: Int = samples.size) {
            check(!closed)
            require(offset >= 0 && length >= 0 && offset + length <= samples.size)
            if (length == 0) return
            val bytes = ByteArray(length * 2)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples, offset, length)
            raf.write(bytes)
            dataBytes += bytes.size
        }

        val sampleCount: Int
            get() = dataBytes / 2

        override fun close() {
            if (closed) return
            closed = true
            raf.seek(0)
            writeHeader(dataBytes)
            raf.close()
        }

        private fun writeHeader(dataSize: Int) {
            val byteRate = sampleRateHz * 2
            raf.writeFourCc("RIFF")
            raf.writeIntLE(36 + dataSize)
            raf.writeFourCc("WAVE")
            raf.writeFourCc("fmt ")
            raf.writeIntLE(16)
            raf.writeShortLE(1)
            raf.writeShortLE(1)
            raf.writeIntLE(sampleRateHz)
            raf.writeIntLE(byteRate)
            raf.writeShortLE(2)
            raf.writeShortLE(16)
            raf.writeFourCc("data")
            raf.writeIntLE(dataSize)
        }
    }
}

private fun RandomAccessFile.readFourCc(): String {
    val bytes = ByteArray(4)
    readFully(bytes)
    return String(bytes, Charsets.US_ASCII)
}

private fun RandomAccessFile.writeFourCc(value: String) {
    write(value.toByteArray(Charsets.US_ASCII))
}

private fun RandomAccessFile.readIntLE(): Int {
    val b0 = readUnsignedByte()
    val b1 = readUnsignedByte()
    val b2 = readUnsignedByte()
    val b3 = readUnsignedByte()
    return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
}

private fun RandomAccessFile.writeIntLE(value: Int) {
    write(value and 0xff)
    write((value shr 8) and 0xff)
    write((value shr 16) and 0xff)
    write((value shr 24) and 0xff)
}

private fun RandomAccessFile.readShortLE(): Int {
    val b0 = readUnsignedByte()
    val b1 = readUnsignedByte()
    return b0 or (b1 shl 8)
}

private fun RandomAccessFile.writeShortLE(value: Int) {
    write(value and 0xff)
    write((value shr 8) and 0xff)
}

private fun unsigned(value: Int): Long = value.toLong() and 0xffff_ffffL
