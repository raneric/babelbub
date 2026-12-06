package app.babelbub.translate

import app.babelbub.layout.Box
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranslationCacheTest {

    private fun key(text: String, scope: String = "P|model=m") = TranslationCache.Key(scope, text)

    @Test
    fun evictsLeastRecentlyUsed() {
        val cache = TranslationCache(maxEntries = 2)
        cache[key("a")] = "A"
        cache[key("b")] = "B"
        cache[key("a")] // a is now the most recently used
        cache[key("c")] = "C"

        assertEquals(2, cache.size)
        assertEquals("A", cache[key("a")])
        assertNull(cache[key("b")])
        assertEquals("C", cache[key("c")])
    }

    @Test
    fun clearForgetsEverything() {
        val cache = TranslationCache()
        cache[key("a")] = "A"
        cache.clear()
        assertEquals(0, cache.size)
        assertNull(cache[key("a")])
    }

    @Test
    fun normalizeCollapsesOcrSpacing() {
        assertEquals("Hello world", TranslationCache.normalize("  Hello \n  world\t"))
        assertNotEquals(TranslationCache.normalize("hello"), TranslationCache.normalize("Hello"))
    }

    @Test
    fun scopeIgnoresConfigOrderButNotValues() {
        val a = TranslationCache.scopeOf("P", mapOf("model" to "m", "target" to "en"))
        val b = TranslationCache.scopeOf("P", mapOf("target" to "en", "model" to "m"))
        assertEquals(a, b)
        assertNotEquals(a, TranslationCache.scopeOf("P", mapOf("model" to "m", "target" to "fr")))
        assertNotEquals(a, TranslationCache.scopeOf("P", mapOf("model" to "m2", "target" to "en")))
        assertNotEquals(a, TranslationCache.scopeOf("Q", mapOf("model" to "m", "target" to "en")))
    }
}

class CachingTranslatorTest {

    private val cache = TranslationCache()
    private val sent = mutableListOf<List<String>>()

    /** Like a provider: "[id] text", optionally skipping some texts. */
    private fun translator(scope: String = "S", skip: Set<String> = emptySet()) = CachingTranslator(
        delegate = { segments ->
            sent += segments.map { it.text }
            segments.filter { it.text !in skip }.associate { it.id to "<${it.text}>" }
        },
        cache = cache,
        scope = scope,
    )

    private fun segments(vararg texts: String) = texts.mapIndexed { i, t -> TextSegment(i, t, Box(0, i * 30, 100, i * 30 + 20)) }

    @Test
    fun sameScreenTwiceCallsProviderOnce() = runTest {
        val first = translator().translate(segments("Hello", "World"))
        val second = translator().translate(segments("Hello", "World"))

        assertEquals(mapOf(0 to "<Hello>", 1 to "<World>"), first)
        assertEquals(first, second)
        assertEquals(listOf(listOf("Hello", "World")), sent)
    }

    @Test
    fun partiallyChangedScreenSendsOnlyNewParagraphs() = runTest {
        translator().translate(segments("Hello", "World"))
        val result = translator().translate(segments("New message", "Hello", "World"))

        assertEquals(mapOf(0 to "<New message>", 1 to "<Hello>", 2 to "<World>"), result)
        assertEquals(listOf("New message"), sent.last())
    }

    @Test
    fun ocrSpacingDifferencesStillHit() = runTest {
        translator().translate(segments("Hello  world"))
        val result = translator().translate(segments(" Hello world "))
        assertEquals(mapOf(0 to "<Hello  world>"), result)
        assertEquals(1, sent.size)
    }

    @Test
    fun repeatedParagraphIsSentOnce() = runTest {
        val result = translator().translate(segments("OK", "Cancel", "OK"))
        assertEquals(listOf(listOf("OK", "Cancel")), sent)
        assertEquals(mapOf(0 to "<OK>", 1 to "<Cancel>", 2 to "<OK>"), result)
    }

    @Test
    fun otherScopeMisses() = runTest {
        translator(scope = "P|target=en").translate(segments("Hello"))
        translator(scope = "P|target=fr").translate(segments("Hello"))
        assertEquals(2, sent.size)
    }

    @Test
    fun skippedParagraphIsNotCachedAndRetried() = runTest {
        val first = translator(skip = setOf("World")).translate(segments("Hello", "World"))
        assertEquals(mapOf(0 to "<Hello>"), first)

        translator().translate(segments("Hello", "World"))
        assertEquals(listOf("World"), sent.last())
    }

    @Test
    fun failedCallCachesNothing() = runTest {
        val failing = CachingTranslator({ error("network down") }, cache, "S")
        runCatching { failing.translate(segments("Hello")) }
        assertEquals(0, cache.size)
    }
}
