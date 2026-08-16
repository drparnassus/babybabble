package com.drparnassus.babybabble.processing

/**
 * 16-bit PCM owned by this module.
 * [sampleRateHz] is the processing rate (16 kHz), not a mic hardware promise.
 */
data class PcmBuffer(
    val samples: ShortArray,
    val sampleRateHz: Int = 16_000,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PcmBuffer) return false
        return sampleRateHz == other.sampleRateHz && samples.contentEquals(other.samples)
    }

    override fun hashCode(): Int = 31 * samples.contentHashCode() + sampleRateHz
}
