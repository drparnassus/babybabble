package com.drparnassus.babybabble.processing

/**
 * First-pass keep/drop from YAMNet (521 AudioSet) scores.
 * Not a child-vocalization definition. Bias: keep unknown events
 * (raspberries, odd mouthsounds); drop clear adult speech / TV / dog / music.
 * Raspberries have no AudioSet class; nearby labels (snort, burst/pop, whoop,
 * grunt, squeal) are treated as keep so Speech does not wipe them.
 */
data class FilterDecision(
    val kept: Boolean,
    val keepScore: Float,
    val speechScore: Float,
    val junkScore: Float,
    val topIndex: Int,
)

object YamnetGate {
    const val CLASS_COUNT = 521

    val KEEP_INDICES = intArrayOf(
        1, // Child speech, kid speaking
        4, // Babbling
        8, // Whoop
        10, // Children shouting
        14, // Baby laughter
        15, // Giggle
        19, // Crying, sobbing
        20, // Baby cry, infant cry
        21, // Whimper
        22, // Wail, moan
        29, // Child singing
        34, // Grunt
        41, // Snort — closest AudioSet class to a raspberry
        66, // Children playing
        428, // Burst, pop
        479, // Squeal
    )

    val SPEECH_INDICES = intArrayOf(
        0, // Speech
        2, // Conversation
        3, // Narration, monologue
        63, // Chatter
    )

    val JUNK_INDICES = intArrayOf(
        67, // Animal
        69, // Dog
        70, // Bark
        132, // Music
        247, // Music for children
        261, // Song
        494, // Silence
        507, // Noise
        518, // Television
        519, // Radio
    )

    const val KEEP_MIN = 0.12f
    const val SPEECH_DROP = 0.28f
    const val JUNK_DROP = 0.35f
    const val MARGIN = 0.08f

    fun decide(scores: FloatArray): FilterDecision {
        require(scores.size >= CLASS_COUNT) { "YAMNet scores must have $CLASS_COUNT classes" }
        val keepScore = maxOf(scores, KEEP_INDICES)
        val speechScore = maxOf(scores, SPEECH_INDICES)
        val junkScore = maxOf(scores, JUNK_INDICES)
        val topIndex = scores.indices.maxBy { scores[it] }
        val kept = when {
            keepScore >= KEEP_MIN -> true
            speechScore >= SPEECH_DROP && speechScore >= keepScore + MARGIN -> false
            junkScore >= JUNK_DROP && junkScore >= keepScore + MARGIN -> false
            else -> true
        }
        return FilterDecision(kept, keepScore, speechScore, junkScore, topIndex)
    }

    fun label(index: Int): String = YamnetClassNames.name(index)

    private fun maxOf(scores: FloatArray, indices: IntArray): Float {
        var best = 0f
        for (i in indices) {
            val value = scores[i]
            if (value > best) best = value
        }
        return best
    }
}
