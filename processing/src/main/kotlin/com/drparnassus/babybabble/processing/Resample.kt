package com.drparnassus.babybabble.processing

/**
 * Builds the throwaway 16 kHz mono copy used by [:processing].
 * Kept clips stay at the source rate; this is not an archive path.
 */
object Resample {
    const val ANALYSIS_RATE_HZ = 16_000

    fun toAnalysisRate(samples: ShortArray, sourceRateHz: Int): PcmBuffer {
        require(sourceRateHz > 0) { "sourceRateHz must be positive" }
        if (samples.isEmpty()) return PcmBuffer(shortArrayOf(), ANALYSIS_RATE_HZ)
        if (sourceRateHz == ANALYSIS_RATE_HZ) {
            return PcmBuffer(samples.copyOf(), ANALYSIS_RATE_HZ)
        }
        return PcmBuffer(resample(samples, sourceRateHz, ANALYSIS_RATE_HZ), ANALYSIS_RATE_HZ)
    }

    internal fun resample(samples: ShortArray, sourceRateHz: Int, targetRateHz: Int): ShortArray {
        if (samples.isEmpty() || sourceRateHz == targetRateHz) return samples.copyOf()
        if (sourceRateHz % targetRateHz == 0) {
            return decimateAverage(samples, sourceRateHz / targetRateHz)
        }
        return linearInterpolate(samples, sourceRateHz, targetRateHz)
    }

    private fun decimateAverage(samples: ShortArray, factor: Int): ShortArray {
        val outLen = samples.size / factor
        val out = ShortArray(outLen)
        var i = 0
        var o = 0
        while (o < outLen) {
            var sum = 0
            val end = i + factor
            while (i < end) {
                sum += samples[i]
                i++
            }
            out[o] = (sum / factor).toShort()
            o++
        }
        return out
    }

    private fun linearInterpolate(samples: ShortArray, sourceRateHz: Int, targetRateHz: Int): ShortArray {
        val outLen = ((samples.size.toLong() * targetRateHz) / sourceRateHz).toInt()
        if (outLen <= 0) return shortArrayOf()
        val out = ShortArray(outLen)
        val step = sourceRateHz.toDouble() / targetRateHz.toDouble()
        var srcPos = 0.0
        val last = samples.lastIndex
        for (i in 0 until outLen) {
            val index = srcPos.toInt().coerceIn(0, last)
            val next = (index + 1).coerceAtMost(last)
            val frac = srcPos - index
            val mixed = samples[index] * (1.0 - frac) + samples[next] * frac
            out[i] = mixed.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            srcPos += step
        }
        return out
    }
}
