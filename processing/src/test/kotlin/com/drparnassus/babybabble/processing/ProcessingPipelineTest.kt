package com.drparnassus.babybabble.processing

import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessingPipelineTest {
    @Test
    fun segmentIsEmptyUntilCutSpike() {
        val pipeline = ProcessingPipeline()
        val pcm = PcmBuffer(shortArrayOf(0, 1, 0, 1))
        assertTrue(pipeline.segment(pcm).isEmpty())
    }
}
