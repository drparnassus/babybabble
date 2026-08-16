package com.drparnassus.babybabble.processing

/** Start/end of a cut in the source, in milliseconds. */
data class ClipBoundary(
    val startMs: Long,
    val endMs: Long,
)

fun clipSamples(samples: ShortArray, sampleRateHz: Int, startMs: Long, endMs: Long): ShortArray {
    if (samples.isEmpty() || sampleRateHz <= 0 || endMs <= startMs) return shortArrayOf()
    val start = ((startMs * sampleRateHz) / 1000L).toInt().coerceIn(0, samples.size)
    val end = ((endMs * sampleRateHz) / 1000L).toInt().coerceIn(start, samples.size)
    return samples.copyOfRange(start, end)
}
