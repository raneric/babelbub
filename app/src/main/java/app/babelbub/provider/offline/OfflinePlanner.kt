package app.babelbub.provider.offline

/**
 * Decides which source language each on-screen segment is in, for offline mode.
 * Pure Kotlin so it can be unit tested without ML Kit.
 */
internal object OfflinePlanner {
    /** Language ID is unreliable on very short strings, so they inherit the screen's language. */
    const val MIN_CHARS_TO_DETECT = 20

    data class Plan(
        /** Source language code → segment ids to translate from it. */
        val groups: Map<String, List<Int>>,
        /** Already in the target language: shown as is. */
        val unchanged: List<Int>,
        /** Language could not be told: shown as is. */
        val unknown: List<Int>,
    )

    /**
     * @param segments id → text
     * @param fixedSource source language picked by the user, or null for auto-detect
     * @param detected per-segment detected language (only for long-enough segments), null if unsure
     * @param dominant language detected on all the text of the screen, null if unsure
     */
    fun plan(
        segments: Map<Int, String>,
        targetLanguage: String,
        fixedSource: String?,
        detected: Map<Int, String?> = emptyMap(),
        dominant: String? = null,
    ): Plan {
        val groups = linkedMapOf<String, MutableList<Int>>()
        val unchanged = mutableListOf<Int>()
        val unknown = mutableListOf<Int>()
        for ((id, text) in segments) {
            val source = fixedSource
                ?: detected[id]?.takeIf { text.length >= MIN_CHARS_TO_DETECT }
                ?: dominant
            when (source) {
                null -> unknown += id
                targetLanguage -> unchanged += id
                else -> groups.getOrPut(source) { mutableListOf() } += id
            }
        }
        return Plan(groups, unchanged, unknown)
    }
}
