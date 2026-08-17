package com.drparnassus.babybabble.ingest

import android.content.Context
import com.drparnassus.babybabble.processing.YamnetGate
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.channels.FileChannel

/**
 * On-device YAMNet. Loads `assets/models/yamnet.tflite`.
 * Returns 521 AudioSet scores; max-pooled across windows.
 */
class YamnetInterpreter(context: Context) : Closeable {
    private val interpreter: Interpreter
    private val inputLength: Int
    private val batchedInput: Boolean
    private val outputFrames: Int

    init {
        val options = Interpreter.Options().apply { setNumThreads(2) }
        interpreter = Interpreter(loadModel(context), options)
        val inShape = interpreter.getInputTensor(0).shape()
        batchedInput = inShape.size == 2
        inputLength = inShape.last()
        require(inputLength > 0) { "YAMNet input length is invalid" }
        val outShape = interpreter.getOutputTensor(0).shape()
        outputFrames = if (outShape.size >= 2) outShape[outShape.size - 2].coerceAtLeast(1) else 1
    }

    fun score(samples: ShortArray): FloatArray {
        val wave = FloatArray(samples.size) { samples[it] / 32768f }
        val pooled = FloatArray(YamnetGate.CLASS_COUNT)
        val hop = (inputLength / 2).coerceAtLeast(1)
        var start = 0
        do {
            val window = FloatArray(inputLength)
            val remaining = wave.size - start
            if (remaining > 0) {
                System.arraycopy(wave, start, window, 0, minOf(inputLength, remaining))
            }
            val out = runWindow(window)
            for (i in pooled.indices) {
                if (out[i] > pooled[i]) pooled[i] = out[i]
            }
            if (start + inputLength >= wave.size) break
            start += hop
        } while (true)
        return pooled
    }

    private fun runWindow(window: FloatArray): FloatArray {
        val input: Any = if (batchedInput) arrayOf(window) else window
        val output = Array(outputFrames) { FloatArray(YamnetGate.CLASS_COUNT) }
        interpreter.run(input, output)
        val pooled = FloatArray(YamnetGate.CLASS_COUNT)
        for (frame in output) {
            for (i in pooled.indices) {
                if (frame[i] > pooled[i]) pooled[i] = frame[i]
            }
        }
        return pooled
    }

    override fun close() {
        interpreter.close()
    }

    companion object {
        const val ASSET_PATH = "models/yamnet.tflite"

        private fun loadModel(context: Context) =
            context.assets.openFd(ASSET_PATH).use { fd ->
                fd.createInputStream().channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    fd.startOffset,
                    fd.declaredLength,
                )
            }
    }
}
