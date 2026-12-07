package app.babelbub.price.rates

import app.babelbub.core.http.JsonHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.io.IOException

/**
 * A free exchange-rate service. Requests carry no screen content: only the base currency,
 * which is part of the URL. Each source tries its URLs in order.
 */
abstract class RateSource(val name: String, private val urls: List<String>) {

    /** Turns a reply into rates, or throws if it isn't one. Pure, so tested on the JVM. */
    abstract fun parse(body: String, fetchedAtMillis: Long): RateTable

    open suspend fun fetch(now: Long): RateTable {
        var last: Exception? = null
        for (url in urls) {
            try {
                return parse(get(url), now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("No URL for $name")
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        JsonHttp.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("$name: HTTP ${response.code}")
            response.body.string()
        }
    }

    internal companion object {
        val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Keeps the numeric, positive rates of a JSON object, keyed by upper-case code. */
        fun ratesIn(obj: JsonObject): Map<String, Double> = obj.mapNotNull { (code, value) ->
            val rate = (value as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            if (rate > 0.0 && code.length == 3) code.uppercase() to rate else null
        }.toMap()
    }
}

/**
 * [open.er-api.com](https://www.exchangerate-api.com/docs/free): ExchangeRate-API's open
 * endpoint. No key, 160+ currencies (MGA included), updated daily. Asks for a credit line.
 */
class OpenErApiSource(base: String = DEFAULT_BASE) :
    RateSource("open.er-api.com", listOf("https://open.er-api.com/v6/latest/$base")) {

    override fun parse(body: String, fetchedAtMillis: Long): RateTable {
        val root = json.parseToJsonElement(body).jsonObject
        val result = root["result"]?.jsonPrimitive?.content
        require(result == "success") { "open.er-api.com: ${root["error-type"]?.jsonPrimitive?.content ?: "no rates"}" }
        val base = requireNotNull(root["base_code"]?.jsonPrimitive?.content) { "open.er-api.com: no base currency" }
        val rates = ratesIn(requireNotNull(root["rates"]?.jsonObject) { "open.er-api.com: no rates" })
        require(rates.isNotEmpty()) { "open.er-api.com: no rates" }
        return RateTable(base.uppercase(), rates, fetchedAtMillis, name)
    }
}

/**
 * [fawazahmed0/exchange-api](https://github.com/fawazahmed0/exchange-api): free, no key,
 * 200+ currencies, served from jsDelivr with a Cloudflare mirror. Its data sources are less
 * documented, so it's only the fallback.
 */
class CurrencyApiSource(private val base: String = DEFAULT_BASE) : RateSource(
    "currency-api",
    listOf(
        "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/${base.lowercase()}.json",
        "https://latest.currency-api.pages.dev/v1/currencies/${base.lowercase()}.json",
    ),
) {
    override fun parse(body: String, fetchedAtMillis: Long): RateTable {
        val root = json.parseToJsonElement(body).jsonObject
        val rates = ratesIn(requireNotNull(root[base.lowercase()]?.jsonObject) { "currency-api: no rates for $base" })
        require(rates.isNotEmpty()) { "currency-api: no rates" }
        return RateTable(base.uppercase(), rates, fetchedAtMillis, name)
    }
}

/** Rates are fetched against the yuan: Chinese shopping apps are what this is for. */
const val DEFAULT_BASE = "CNY"
