package app.babelbub.translate

import app.babelbub.fakes.FakeProvider
import app.babelbub.fakes.FakeSettingsStore
import app.babelbub.fakes.FakeTextRecognizer
import app.babelbub.ocr.ScreenScript
import app.babelbub.price.PriceConverter
import app.babelbub.price.rates.RateTable
import app.babelbub.provider.ProviderRegistry
import app.babelbub.settings.AppSettings
import app.babelbub.settings.PriceSettings
import app.babelbub.translate.TranslateScreenUseCase.Result
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class TranslateScreenUseCaseTest {

    private val cloud = FakeProvider(id = "CLOUD", needsApiKey = true)
    private val onDevice = FakeProvider(id = "ON_DEVICE", needsApiKey = false)
    private val local = FakeProvider(id = "LOCAL", needsApiKey = true, keyRequired = { it["host"] != "lan" })
    private val recognizer = FakeTextRecognizer()
    private val recycled = mutableListOf<String>()

    private val cache = TranslationCache()

    private var rates: RateTable? = RateTable("CNY", mapOf("MGA" to 625.0, "JPY" to 20.0), 0L, "test")

    private fun useCase(store: FakeSettingsStore) = TranslateScreenUseCase(
        settings = store,
        registry = ProviderRegistry(listOf(cloud, onDevice, local)),
        recognizer = recognizer,
        recycle = { recycled += it },
        cache = cache,
        prices = PriceConverter(rates = { rates }, locale = { java.util.Locale.US }),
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
    fun keyOptionalForLocalServer() = runTest {
        val store = store("LOCAL").apply { configs["LOCAL"] = mapOf("model" to "m", "host" to "lan") }
        assertTrue(useCase(store)("Hello") is Result.Translated)
        assertEquals(null, local.createdWith.single().second)
    }

    @Test
    fun savedKeyStillSentToLocalServer() = runTest {
        val store = store("LOCAL").apply {
            keys["LOCAL"] = "lm-studio-key"
            configs["LOCAL"] = mapOf("model" to "m", "host" to "lan")
        }
        useCase(store)("Hello")
        assertEquals("lm-studio-key", local.createdWith.single().second)
    }

    @Test
    fun keyStillRequiredForInternetServer() = runTest {
        val store = store("LOCAL").apply { configs["LOCAL"] = mapOf("model" to "m", "host" to "internet") }
        assertEquals(Result.MissingApiKey, useCase(store)("Hello"))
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
    fun linesOfOneParagraphAreTranslatedTogether() = runTest {
        recognizer.lineSpacing = 26 // 6 px between 20 px lines
        val result = useCase(store("ON_DEVICE", ScreenScript.JAPANESE))("今日は\nいい天気")

        result as Result.Translated
        assertEquals(listOf("今日はいい天気"), result.segments.map { it.text })
        assertEquals(mapOf(0 to "[0] 今日はいい天気"), result.translations)
    }

    @Test
    fun imageRecycledWhenRecognitionFails() = runTest {
        recognizer.error = IOException("ocr failed")
        val error = runCatching { useCase(store("ON_DEVICE"))("Hello") }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(listOf("Hello"), recycled)
    }

    @Test
    fun secondTapOfSameScreenIsServedFromCache() = runTest {
        val useCase = useCase(store("ON_DEVICE"))
        val first = useCase("Hello\nWorld") as Result.Translated
        val second = useCase("Hello\nWorld") as Result.Translated

        assertEquals(first.translations, second.translations)
        assertEquals(listOf(listOf("Hello", "World")), onDevice.translated)
    }

    @Test
    fun changingModelBypassesCache() = runTest {
        val store = store("ON_DEVICE")
        useCase(store)("Hello")
        store.configs["ON_DEVICE"] = mapOf("model" to "other")
        useCase(store)("Hello")
        assertEquals(2, onDevice.translated.size)
    }

    @Test
    fun pricesAreConvertedWhenOn() = runTest {
        val store = store("ON_DEVICE", ScreenScript.CHINESE)
        store.prices.value = PriceSettings(enabled = true, currency = "MGA")
        val result = useCase(store)("商品\n¥329") as Result.Translated
        assertEquals(listOf("≈ 205,600 Ar"), result.prices.map { it.text })
    }

    @Test
    fun yenOnJapaneseScreens() = runTest {
        val store = store("ON_DEVICE", ScreenScript.JAPANESE)
        store.prices.value = PriceSettings(enabled = true, currency = "MGA")
        val result = useCase(store)("¥3,000") as Result.Translated
        // 3,000 yen = 150 yuan = 93,750 ariary.
        assertEquals(listOf("≈ 93,750 Ar"), result.prices.map { it.text })
    }

    @Test
    fun pricesOffByDefault() = runTest {
        val result = useCase(store("ON_DEVICE", ScreenScript.CHINESE))("¥329") as Result.Translated
        assertTrue(result.prices.isEmpty())
    }

    @Test
    fun missingRatesAreReported() = runTest {
        rates = null
        val store = store("ON_DEVICE", ScreenScript.CHINESE)
        store.prices.value = PriceSettings(enabled = true, currency = "MGA")
        val result = useCase(store)("¥329") as Result.Translated
        assertTrue(result.ratesMissing)
    }

    @Test
    fun pricesAreHandedOverBeforeTranslating() = runTest {
        val store = store("ON_DEVICE", ScreenScript.CHINESE)
        store.prices.value = PriceSettings(enabled = true, currency = "MGA")
        val events = mutableListOf<String>()
        val result = useCase(store)("商品\n¥329") { early ->
            events += "early: ${early.prices.map { it.text }} translations=${early.translations.size}"
            events += "sent before early: ${onDevice.translated.size}"
        } as Result.Translated
        assertEquals(listOf("early: [≈ 205,600 Ar] translations=0", "sent before early: 0"), events)
        assertEquals(listOf("[0] 商品"), result.translations.values.toList())
    }

    @Test
    fun noEarlyResultWithoutPrices() = runTest {
        var early = 0
        useCase(store("ON_DEVICE"))("Hello") { early++ }
        assertEquals(0, early)
    }

    @Test
    fun priceOnlyTextIsNotSentToTheProvider() = runTest {
        val result = useCase(store("ON_DEVICE", ScreenScript.CHINESE))("商品\n¥726\n約\$49.71") as Result.Translated
        assertEquals(listOf(listOf("商品")), onDevice.translated)
        assertEquals(setOf(0), result.translations.keys)
    }

    @Test
    fun screenOfOnlyPricesNeedsNoProviderOrKey() = runTest {
        val store = store("CLOUD", ScreenScript.CHINESE)
        store.prices.value = PriceSettings(enabled = true, currency = "MGA")
        val result = useCase(store)("¥329\n¥726") as Result.Translated
        assertTrue(cloud.createdWith.isEmpty())
        assertEquals(2, result.prices.size)
        assertTrue(result.translations.isEmpty())
    }
}
