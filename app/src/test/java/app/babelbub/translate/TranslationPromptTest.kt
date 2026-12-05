package app.babelbub.translate

import org.junit.Assert.assertEquals
import org.junit.Test

class TranslationPromptTest {

    @Test
    fun parsesPlainArray() {
        val result = TranslationPrompt.parse("""[{"id":0,"text":"Hello"},{"id":1,"text":"World"}]""")
        assertEquals(mapOf(0 to "Hello", 1 to "World"), result)
    }

    @Test
    fun parsesArrayWrappedInCodeFence() {
        val raw = "```json\n[{\"id\":3,\"text\":\"Bonjour\"}]\n```"
        assertEquals(mapOf(3 to "Bonjour"), TranslationPrompt.parse(raw))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsResponseWithoutArray() {
        TranslationPrompt.parse("Sorry, I can't help with that.")
    }
}
