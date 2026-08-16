package com.drparnassus.babybabble.ingest

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.drparnassus.babybabble.processing.WavIO
import com.drparnassus.babybabble.processing.WavPcm
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

class DecodeCancelledException : Exception("Ingest cancelled")

data class DecodeResult(
    val wavFile: File,
    val sampleRateHz: Int,
    val durationMs: Long,
    val sampleCount: Int,
)

/**
 * Decodes any platform audio track (including video files) to mono 16-bit WAV
 * at the source sample rate. Does not copy the original container into app storage.
 */
class AudioDecoder(private val context: Context) {

    fun decodeToMonoWav(
        source: Uri,
        outputWav: File,
        isCancelled: () -> Boolean = { false },
    ): DecodeResult {
        if (isCancelled()) throw DecodeCancelledException()
        sniffWav(source)?.let { wav ->
            if (isCancelled()) throw DecodeCancelledException()
            val sourceFile = source.toFileOrNull()
            if (sourceFile == null || sourceFile.canonicalPath != outputWav.canonicalPath) {
                WavIO.writeMono16(outputWav, wav.samples, wav.sampleRateHz)
            }
            return DecodeResult(
                wavFile = outputWav,
                sampleRateHz = wav.sampleRateHz,
                durationMs = wav.durationMs,
                sampleCount = wav.samples.size,
            )
        }
        return decodeWithExtractor(source, outputWav, isCancelled)
    }

    private fun sniffWav(source: Uri): WavPcm? {
        val file = source.toFileOrNull() ?: return null
        return try {
            WavIO.readMono16(file)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeWithExtractor(
        source: Uri,
        outputWav: File,
        isCancelled: () -> Boolean,
    ): DecodeResult {
        val extractor = MediaExtractor()
        val codec: MediaCodec
        try {
            setExtractorSource(extractor, source)
            val trackIndex = findAudioTrack(extractor)
                ?: throw IOException("No audio track in this file")
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IOException("Audio track has no MIME type")
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()
        } catch (e: Exception) {
            extractor.release()
            throw if (e is IOException) e else IOException("Could not read this file", e)
        }

        outputWav.parentFile?.mkdirs()
        var sampleRate = inputFormatSampleRate(extractor)
        var channelCount = 1
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
        var sawInputEos = false
        var sawOutputEos = false
        val bufferInfo = MediaCodec.BufferInfo()
        var writer: WavIO.MonoWavWriter? = null

        fun writerFor(rate: Int): WavIO.MonoWavWriter {
            val existing = writer
            if (existing != null) return existing
            if (rate <= 0) throw IOException("Decoder did not report a sample rate")
            sampleRate = rate
            return WavIO.MonoWavWriter(outputWav, rate).also { writer = it }
        }

        try {
            while (!sawOutputEos) {
                if (isCancelled()) throw DecodeCancelledException()

                if (!sawInputEos) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer == null) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0, 0)
                        } else {
                            inputBuffer.clear()
                            val size = extractor.readSampleData(inputBuffer, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    size,
                                    extractor.sampleTime.coerceAtLeast(0L),
                                    0,
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outputFormat = codec.outputFormat
                        sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channelCount = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            .coerceAtLeast(1)
                        pcmEncoding = if (outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                    }
                    else -> if (outputIndex >= 0) {
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        if (outputBuffer != null && bufferInfo.size > 0) {
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            val mono = pcmToMono16(outputBuffer, channelCount, pcmEncoding)
                            if (mono.isNotEmpty()) {
                                writerFor(sampleRate).write(mono)
                            }
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }

            val closed = writer ?: throw IOException("This file has no audio samples")
            val count = closed.sampleCount
            val rate = sampleRate
            closed.close()
            writer = null
            if (count == 0) throw IOException("This file has no audio samples")
            return DecodeResult(
                wavFile = outputWav,
                sampleRateHz = rate,
                durationMs = count * 1000L / rate,
                sampleCount = count,
            )
        } catch (e: Exception) {
            writer?.close()
            outputWav.delete()
            throw e
        } finally {
            codec.stop()
            codec.release()
            extractor.release()
        }
    }

    private fun setExtractorSource(extractor: MediaExtractor, source: Uri) {
        val file = source.toFileOrNull()
        if (file != null) {
            extractor.setDataSource(file.absolutePath)
        } else {
            extractor.setDataSource(context, source, null)
        }
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("audio/") == true) return i
        }
        return null
    }

    private fun inputFormatSampleRate(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("audio/") == true && format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                return format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            }
        }
        return 0
    }
}

internal fun Uri.toFileOrNull(): File? {
    if (scheme == "file") return path?.let(::File)
    if (scheme.isNullOrEmpty() && !path.isNullOrEmpty()) return File(path!!)
    return null
}

internal fun sourceUri(value: String): Uri {
    return if (value.startsWith("content:") || value.startsWith("file:")) {
        Uri.parse(value)
    } else {
        Uri.fromFile(File(value))
    }
}

private fun pcmToMono16(
    buffer: ByteBuffer,
    channelCount: Int,
    pcmEncoding: Int,
): ShortArray {
    val interleaved = when (pcmEncoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> floatToShorts(buffer)
        AudioFormat.ENCODING_PCM_8BIT -> eightBitToShorts(buffer)
        else -> sixteenBitToShorts(buffer)
    }
    return WavIO.downmixToMono(interleaved, channelCount)
}

private fun sixteenBitToShorts(buffer: ByteBuffer): ShortArray {
    val ordered = buffer.order(ByteOrder.nativeOrder())
    val count = ordered.remaining() / 2
    val out = ShortArray(count)
    ordered.asShortBuffer().get(out)
    return out
}

private fun floatToShorts(buffer: ByteBuffer): ShortArray {
    val ordered = buffer.order(ByteOrder.nativeOrder())
    val count = ordered.remaining() / 4
    val floats = FloatArray(count)
    ordered.asFloatBuffer().get(floats)
    val out = ShortArray(count)
    for (i in floats.indices) {
        val scaled = (floats[i] * Short.MAX_VALUE).roundToInt()
        out[i] = scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return out
}

private fun eightBitToShorts(buffer: ByteBuffer): ShortArray {
    val count = buffer.remaining()
    val out = ShortArray(count)
    for (i in 0 until count) {
        val unsigned = buffer.get().toInt() and 0xff
        out[i] = (((unsigned - 128) shl 8).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())).toShort()
    }
    return out
}
