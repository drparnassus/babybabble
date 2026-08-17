package com.drparnassus.babybabble.processing

object YamnetClassNames {
    fun name(index: Int): String = NAMES.getOrElse(index) { "class $index" }

    private val NAMES: Array<String> by lazy {
        val stream = YamnetClassNames::class.java.classLoader.getResourceAsStream("yamnet_labels.txt")
            ?: return@lazy emptyArray()
        stream.bufferedReader().use { it.readLines().toTypedArray() }
    }
}
