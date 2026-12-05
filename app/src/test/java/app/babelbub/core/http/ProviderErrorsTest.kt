package app.babelbub.core.http

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProviderErrorsTest {

    @Test
    fun openAiError() {
        val body = """{"error":{"message":"Incorrect API key provided.","type":"invalid_request_error","code":"invalid_api_key"}}"""
        assertEquals("Provider error (HTTP 401): Incorrect API key provided.", ProviderErrors.http(401, body).message)
    }

    @Test
    fun anthropicError() {
        val body = """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""
        assertEquals("Provider error (HTTP 401): invalid x-api-key", ProviderErrors.http(401, body).message)
    }

    @Test
    fun geminiError() {
        val body = """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"""
        assertEquals(
            "Provider error (HTTP 400): API key not valid. Please pass a valid API key.",
            ProviderErrors.http(400, body).message,
        )
    }

    @Test
    fun geminiArrayError() {
        val body = """[{"error":{"code":429,"message":"Quota exceeded"}}]"""
        assertEquals("Provider error (HTTP 429): Quota exceeded", ProviderErrors.http(429, body).message)
    }

    @Test
    fun ollamaStringError() {
        val body = """{"error":"model \"llama9\" not found, try pulling it first"}"""
        assertEquals(
            "Provider error (HTTP 404): model \"llama9\" not found, try pulling it first",
            ProviderErrors.http(404, body).message,
        )
    }

    @Test
    fun detailField() {
        assertEquals("Provider error (HTTP 422): Bad model", ProviderErrors.http(422, """{"detail":"Bad model"}""").message)
    }

    @Test
    fun plainTextBodyIsShown() {
        assertEquals("Provider error (HTTP 502): upstream down", ProviderErrors.http(502, "upstream down\n").message)
    }

    @Test
    fun htmlOrEmptyBodyFallsBackToHint() {
        assertEquals(
            "Provider error (HTTP 404). Check the base URL and model name.",
            ProviderErrors.http(404, "<html><body>Not Found</body></html>").message,
        )
        assertEquals("Provider error (HTTP 401). Check your API key.", ProviderErrors.http(401, "").message)
        assertEquals("Provider error (HTTP 418).", ProviderErrors.http(418, "").message)
    }

    @Test
    fun longDetailIsClipped() {
        val message = ProviderErrors.http(400, """{"error":{"message":"${"x".repeat(1000)}"}}""").message!!
        assertEquals("Provider error (HTTP 400): ".length + 301, message.length)
    }

    @Test
    fun successfulReplyIsReturned() {
        val reply = JsonHttp.parseReply(200, """{"choices":[],"error":null}""")
        assertEquals(setOf("choices", "error"), reply.keys)
    }

    @Test
    fun errorInsideSuccessfulReply() {
        val e = assertThrows(ProviderException::class.java) {
            JsonHttp.parseReply(200, """{"error":{"message":"No endpoints found for model"}}""")
        }
        assertEquals("Provider error: No endpoints found for model", e.message)
    }

    @Test
    fun emptyOrNonJsonReply() {
        assertEquals(
            "The provider sent an empty reply (HTTP 200).",
            assertThrows(ProviderException::class.java) { JsonHttp.parseReply(200, " ") }.message,
        )
        assertEquals(
            "The provider's reply wasn't the expected JSON. Check the base URL.",
            assertThrows(ProviderException::class.java) { JsonHttp.parseReply(200, "<html></html>") }.message,
        )
    }
}
