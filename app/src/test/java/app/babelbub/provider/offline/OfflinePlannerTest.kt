package app.babelbub.provider.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePlannerTest {

    private val longFrench = "Bonjour tout le monde, comment allez-vous ?"
    private val longGerman = "Guten Morgen, wie geht es Ihnen heute?"

    @Test
    fun fixedSourceGroupsEverything() {
        val plan = OfflinePlanner.plan(mapOf(0 to "Salut", 1 to longFrench), "en", fixedSource = "fr")
        assertEquals(mapOf("fr" to listOf(0, 1)), plan.groups)
        assertTrue(plan.unchanged.isEmpty())
        assertTrue(plan.unknown.isEmpty())
    }

    @Test
    fun fixedSourceEqualToTargetLeavesTextUnchanged() {
        val plan = OfflinePlanner.plan(mapOf(0 to "Hello"), "en", fixedSource = "en")
        assertTrue(plan.groups.isEmpty())
        assertEquals(listOf(0), plan.unchanged)
    }

    @Test
    fun autoDetectUsesPerSegmentLanguageForLongText() {
        val plan = OfflinePlanner.plan(
            segments = mapOf(0 to longFrench, 1 to longGerman, 2 to "OK"),
            targetLanguage = "en",
            fixedSource = null,
            detected = mapOf(0 to "fr", 1 to "de"),
            dominant = "fr",
        )
        assertEquals(mapOf("fr" to listOf(0, 2), "de" to listOf(1)), plan.groups)
    }

    @Test
    fun shortSegmentsIgnoreTheirOwnDetection() {
        val plan = OfflinePlanner.plan(
            segments = mapOf(0 to "Hallo"),
            targetLanguage = "en",
            fixedSource = null,
            detected = mapOf(0 to "de"),
            dominant = "fr",
        )
        assertEquals(mapOf("fr" to listOf(0)), plan.groups)
    }

    @Test
    fun undetectedSegmentFallsBackToDominantThenUnknown() {
        val withDominant = OfflinePlanner.plan(
            mapOf(0 to longGerman), "en", null, detected = mapOf(0 to null), dominant = "de",
        )
        assertEquals(mapOf("de" to listOf(0)), withDominant.groups)

        val without = OfflinePlanner.plan(mapOf(0 to longGerman), "en", null, detected = mapOf(0 to null))
        assertEquals(listOf(0), without.unknown)
        assertTrue(without.groups.isEmpty())
    }

    @Test
    fun segmentsInTargetLanguageAreUnchanged() {
        val plan = OfflinePlanner.plan(
            mapOf(0 to "This sentence is clearly English text.", 1 to longFrench),
            "en",
            null,
            detected = mapOf(0 to "en", 1 to "fr"),
            dominant = "en",
        )
        assertEquals(listOf(0), plan.unchanged)
        assertEquals(mapOf("fr" to listOf(1)), plan.groups)
    }
}
