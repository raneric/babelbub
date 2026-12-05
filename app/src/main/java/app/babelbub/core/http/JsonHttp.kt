package app.babelbub.core.http

import app.babelbub.translate.TranslationPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Requests go straight to the provider the user picked. Nothing passes through a Babelbub server.
 * Every failure is thrown as a [ProviderException] whose message can be shown as is.
 */
internal object JsonHttp {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    suspend fun post(url: String, headers: Map<String, String>, body: JsonObject): JsonObject =
        withContext(Dispatchers.IO) {
            val httpUrl = url.toHttpUrlOrNull()
                ?: throw ProviderException("Invalid base URL: $url")
            // The manifest allows cleartext so LAN servers work; this keeps it to local hosts.
            if (!LocalNetwork.isAllowedUrl(url)) {
                throw ProviderException(
                    "Use https:// for ${httpUrl.host}. Plain http is only allowed for local network servers.",
                )
            }
            val request = Request.Builder()
                .url(httpUrl)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .post(body.toString().toRequestBody(JSON))
                .build()
            val (code, text) = try {
                client.newCall(request).execute().use { response ->
                    val text = response.body.string()
                    if (!response.isSuccessful) throw ProviderErrors.http(response.code, text)
                    response.code to text
                }
            } catch (e: ProviderException) {
                throw e
            } catch (e: SocketTimeoutException) {
                throw ProviderException("${httpUrl.host} didn't answer in time. Try again.", e)
            } catch (e: UnknownHostException) {
                throw ProviderException("Can't find ${httpUrl.host}. Check the base URL and your connection.", e)
            } catch (e: ConnectException) {
                throw ProviderException(
                    "Can't connect to ${httpUrl.host}:${httpUrl.port}. Check that the server is running and reachable.",
                    e,
                )
            } catch (e: SSLException) {
                throw ProviderException("Secure connection to ${httpUrl.host} failed: ${e.message}", e)
            }
            parseReply(code, text)
        }

    /** A successful reply: must be a JSON object, and some servers report errors with a 2xx status. */
    internal fun parseReply(code: Int, text: String): JsonObject {
        if (text.isBlank()) throw ProviderException("The provider sent an empty reply (HTTP $code).")
        val element = runCatching { TranslationPrompt.json.parseToJsonElement(text) }.getOrNull()
        val obj = element as? JsonObject
        if (obj == null) {
            val detail = element?.let(ProviderErrors::messageIn)
            throw ProviderException(
                detail?.let { "Provider error: $it" }
                    ?: "The provider's reply wasn't the expected JSON. Check the base URL.",
            )
        }
        // `"error": null` or `false` means no error; a message or an error object means one.
        val error = obj["error"]
        val detail = error?.let(ProviderErrors::messageIn)
            ?: (error as? JsonObject)?.toString()?.take(300)
        if (detail != null) throw ProviderException("Provider error: $detail")
        return obj
    }
}
