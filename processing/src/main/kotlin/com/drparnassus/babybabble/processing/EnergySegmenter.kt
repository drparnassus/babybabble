package com.drparnassus.babybabble.processing

import kotlin.math.sqrt

/**
 * First-cut pause/energy segmentation for listen tests.
 * Not a definition of “one vocalization.”
 */
data class EnergySegmenterConfig(
    val frameMs: Int = 20,
    val hopMs: Int = 10,
    val minEventMs: Int = 180,
    val mergeGapMs: Int = 280,
    val padMs: Int = 100,
    val maxEventMs: Int = 12_000,
    val noisePercentile: Double = 0.20,
    val thresholdRatio: Double = 3.0,
    val absoluteRmsFloor: Double = 250.0,
    val exitRatio: Double = 0.65,
)

class EnergySegmenter(
    private val config: EnergySegmenterConfig = EnergySegmenterConfig(),
) {
    fun cut(pcm: PcmBuffer): List<ClipBoundary> {
        if (pcm.samples.isEmpty() || pcm.sampleRateHz <= 0) return emptyList()
        val frameSamples = samplesFor(pcm.sampleRateHz, config.frameMs)
        val hopSamples = samplesFor(pcm.sampleRateHz, config.hopMs)
        if (frameSamples <= 0 || hopSamples <= 0 || pcm.samples.size < frameSamples) {
            return emptyList()
        }

        val frameCount = 1 + (pcm.samples.size - frameSamples) / hopSamples
        val rms = DoubleArray(frameCount)
        var peak = 0.0
        for (i in 0 until frameCount) {
            val start = i * hopSamples
            val value = rms(pcm.samples, start, start + frameSamples)
            rms[i] = value
            if (value > peak) peak = value
        }
        if (peak < config.absoluteRmsFloor) return emptyList()

        val noise = percentile(rms, config.noisePercentile)
        val threshold = maxOf(config.absoluteRmsFloor, noise * config.thresholdRatio)
            .coerceAtMost(peak * 0.5)
        val exit = threshold * config.exitRatio
        val active = markActive(rms, threshold, exit)

        val durationMs = pcm.samples.size * 1000L / pcm.sampleRateHz
        val raw = runs(active, config.hopMs, config.frameMs)
        val merged = merge(raw, config.mergeGapMs.toLong())
        val longEnough = merged.filter { it.endMs - it.startMs >= config.minEventMs }
        val padded = longEnough.map { it.padded(config.padMs.toLong(), durationMs) }
        return splitLong(padded, config.maxEventMs.toLong())
    }

    private fun markActive(rms: DoubleArray, enter: Double, exit: Double): BooleanArray {
        val active = BooleanArray(rms.size)
        var on = false
        for (i in rms.indices) {
            on = if (on) rms[i] >= exit else rms[i] >= enter
            active[i] = on
        }
        return active
    }

    private fun runs(active: BooleanArray, hopMs: Int, frameMs: Int): List<ClipBoundary> {
        val out = ArrayList<ClipBoundary>()
        var i = 0
        while (i < active.size) {
            if (!active[i]) {
                i++
                continue
            }
            val start = i
            while (i < active.size && active[i]) i++
            val startMs = start.toLong() * hopMs
            val endMs = (i - 1).toLong() * hopMs + frameMs
            out += ClipBoundary(startMs, endMs)
        }
        return out
    }

    private fun merge(runs: List<ClipBoundary>, gapMs: Long): List<ClipBoundary> {
        if (runs.isEmpty()) return emptyList()
        val out = ArrayList<ClipBoundary>(runs.size)
        var current = runs.first()
        for (i in 1 until runs.size) {
            val next = runs[i]
            if (next.startMs - current.endMs <= gapMs) {
                current = ClipBoundary(current.startMs, next.endMs)
            } else {
                out += current
                current = next
            }
        }
        out += current
        return out
    }

    private fun splitLong(runs: List<ClipBoundary>, maxMs: Long): List<ClipBoundary> {
        if (maxMs <= 0L) return runs
        val out = ArrayList<ClipBoundary>()
        for (run in runs) {
            var start = run.startMs
            while (run.endMs - start > maxMs) {
                out += ClipBoundary(start, start + maxMs)
                start += maxMs
            }
            if (run.endMs > start) out += ClipBoundary(start, run.endMs)
        }
        return out
    }

    private fun ClipBoundary.padded(padMs: Long, durationMs: Long): ClipBoundary =
        ClipBoundary(
            startMs = (startMs - padMs).coerceAtLeast(0L),
            endMs = (endMs + padMs).coerceAtMost(durationMs),
        )

    private fun samplesFor(sampleRateHz: Int, ms: Int): Int =
        (sampleRateHz.toLong() * ms / 1000L).toInt()

    private fun rms(samples: ShortArray, start: Int, end: Int): Double {
        var sum = 0.0
        var i = start
        while (i < end) {
            val s = samples[i].toDouble()
            sum += s * s
            i++
        }
        return sqrt(sum / (end - start))
    }

    private fun percentile(values: DoubleArray, p: Double): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val idx = ((sorted.size - 1) * p).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}
