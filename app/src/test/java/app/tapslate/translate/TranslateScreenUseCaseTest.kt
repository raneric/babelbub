package app.tapslate.translate

import app.tapslate.fakes.FakeProvider
import app.tapslate.fakes.FakeSettingsStore
import app.tapslate.fakes.FakeTextRecognizer
import app.tapslate.ocr.ScreenScript
import app.tapslate.provider.ProviderRegistry
import app.tapslate.settings.AppSettings
import app.tapslate.translate.TranslateScreenUseCase.Result
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class TranslateScreenUseCaseTest {

    private val cloud = FakeProvider(id = "CLOUD", needsApiKey = true)
    private val onDevice = FakeProvider(id = "ON_DEVICE", needsApiKey = false)
    private val recognizer = FakeTextRecognizer()
    private val recycled = mutableListOf<String>()

    private fun useCase(store: FakeSettingsStore) = TranslateScreenUseCase(
        settings = store,
        registry = ProviderRegistry(listOf(cloud, onDevice)),
        recognizer = recognizer,
        recycle = { recycled += it },
    )

    private fun store(providerId: String, script: ScreenScript = ScreenScript.LATIN) =
        FakeSettingsStore(AppSettings(providerId, script))

    @Test
    fun nullFrame() = runTest {
        assertEquals(Result.NoFrame, useCase(store("CLOUD"))(null))
        assertTrue(recognizer.scripts.isEmpty())
    }

    @Test
    fun noText() = runTest {
        assertEquals(Result.NoText, useCase(store("CLOUD"))("  \n"))
        assertEquals(listOf("  \n"), recycled)
    }

    @Test
    fun missingKeyForKeyRequiringProvider() = runTest {
        assertEquals(Result.MissingApiKey, useCase(store("CLOUD"))("Hello"))
        assertTrue(cloud.createdWith.isEmpty())
    }

    @Test
    fun onDeviceProviderNeedsNoKey() = runTest {
        val result = useCase(store("ON_DEVICE"))("Hello")
        assertTrue(result is Result.Translated)
        assertEquals(null, onDevice.createdWith.single().second)
    }

    @Test
    fun successReturnsTranslatorOutput() = runTest {
        val store = store("CLOUD", ScreenScript.KOREAN).apply {
            keys["CLOUD"] = "sk"
            configs["CLOUD"] = mapOf("model" to "fake-9")
        }

        val result = useCase(store)("Hello\nWorld")

        assertEquals(listOf(ScreenScript.KOREAN), recognizer.scripts)
        result as Result.Translated
        assertEquals(listOf("Hello", "World"), result.segments.map { it.text })
        assertEquals(mapOf(0 to "[0] Hello", 1 to "[1] World"), result.translations)
        val (config, key) = cloud.createdWith.single()
        assertEquals("fake-9", config["model"])
        assertEquals("sk", key)
        assertEquals(listOf("Hello\nWorld"), recycled)
    }

    @Test
    fun imageRecycledWhenRecognitionFails() = runTest {
        recognizer.error = IOException("ocr failed")
        val error = runCatching { useCase(store("ON_DEVICE"))("Hello") }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(listOf("Hello"), recycled)
    }
}
