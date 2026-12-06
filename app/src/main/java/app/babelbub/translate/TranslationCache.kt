package app.babelbub.translate

import app.babelbub.core.PerfLog

/**
 * Remembers recent translations so tapping the same screen again shows them instantly and
 * doesn't pay for a second API call. Entries are per paragraph ([TextSegment]), so a screen
 * where only part of the text changed (a new chat message, a scrolled list) still reuses the rest.
 *
 * Kept in memory only, on purpose:
 * - The point is re-tapping a screen within minutes, which a process-lifetime cache covers.
 * - On-screen text is often private (chats, mail, banking). Writing it to disk would keep it
 *   after the bubble is gone, which the app otherwise never does.
 * - No schema, migration or I/O on the tap path.
 *
 * Bounded to [maxEntries], evicting the least recently used. Thread-safe.
 */
class TranslationCache(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    /**
     * @param scope everything besides the text that changes the result: provider, model,
     *   source and target language. See [scopeOf].
     * @param text normalized with [normalize]
     */
    data class Key(val scope: String, val text: String)

    // accessOrder = true: iteration starts at the least recently used entry.
    private val entries = object : LinkedHashMap<Key, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, String>) = size > maxEntries
    }

    val size: Int get() = synchronized(entries) { entries.size }

    operator fun get(key: Key): String? = synchronized(entries) { entries[key] }

    operator fun set(key: Key, translation: String) {
        synchronized(entries) { entries[key] = translation }
    }

    fun clear() = synchronized(entries) { entries.clear() }

    companion object {
        /** A few hundred paragraphs: dozens of screens, well under a megabyte. */
        const val DEFAULT_MAX_ENTRIES = 500

        private val whitespace = Regex("\\s+")

        /** OCR spacing varies between captures of the same screen; the words don't. */
        fun normalize(text: String): String = text.trim().replace(whitespace, " ")

        /**
         * The cache scope for a provider and its settings. The settings hold the model, base URL
         * and languages; any change to them gives a new scope, so a stale translation is never
         * shown after the user switches model or target language. API keys aren't part of it.
         */
        fun scopeOf(providerId: String, config: Map<String, String>): String =
            providerId + config.toSortedMap().entries.joinToString(prefix = "|", separator = "|") { "${it.key}=${it.value}" }
    }
}

/**
 * Wraps [delegate] with [cache]: only paragraphs not seen before (in [scope]) are sent, once
 * each even if they repeat on screen, and their translations are remembered.
 * When every paragraph is cached, [delegate] isn't called at all.
 */
class CachingTranslator(
    private val delegate: Translator,
    private val cache: TranslationCache,
    private val scope: String,
) : Translator {
    override suspend fun translate(segments: List<TextSegment>): Map<Int, String> {
        val result = HashMap<Int, String>(segments.size)
        // Normalized text → the paragraphs showing it that aren't cached yet.
        val misses = LinkedHashMap<String, MutableList<TextSegment>>()
        for (segment in segments) {
            val text = TranslationCache.normalize(segment.text)
            val cached = cache[TranslationCache.Key(scope, text)]
            if (cached != null) result[segment.id] = cached else misses.getOrPut(text) { mutableListOf() } += segment
        }
        PerfLog.log(
            "Cache: ${segments.size - misses.values.sumOf { it.size }} of ${segments.size} paragraphs cached, " +
                "sending ${misses.size} (${misses.keys.sumOf { it.length }} chars)",
        )
        if (misses.isEmpty()) return result

        val translated = delegate.translate(misses.values.map { it.first() })
        for ((text, group) in misses) {
            // A paragraph the provider skipped isn't cached, so the next tap retries it.
            val translation = translated[group.first().id] ?: continue
            cache[TranslationCache.Key(scope, text)] = translation
            group.forEach { result[it.id] = translation }
        }
        return result
    }
}
