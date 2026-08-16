package com.drparnassus.babybabble.processing

/**
 * On-device analysis entry. Stages stay identity or empty until later spikes
 * replace them. No Android types.
 */
class ProcessingPipeline {
    fun segment(pcm: PcmBuffer): List<ClipBoundary> {
        if (pcm.samples.isEmpty()) return emptyList()
        return emptyList()
    }
}
