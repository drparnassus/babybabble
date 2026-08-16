package com.drparnassus.babybabble.processing

/** Start/end of a cut in the source, in milliseconds. */
data class ClipBoundary(
    val startMs: Long,
    val endMs: Long,
)
