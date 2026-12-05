package app.babelbub.provider.cloud

import app.babelbub.core.http.ProviderException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Null-safe reads of provider replies. A missing field becomes a readable
 * ProviderException instead of a NullPointerException.
 */

internal fun JsonElement?.asObject(): JsonObject? = this as? JsonObject
internal fun JsonElement?.asArray(): JsonArray? = this as? JsonArray

/** The string value, or null for missing fields, JSON null and non-strings. */
internal fun JsonElement?.asString(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** "The provider returned no text" plus why, when the reply says why (e.g. a stop reason). */
internal fun noTextError(why: String? = null): ProviderException =
    ProviderException(
        if (why.isNullOrBlank()) "The provider returned no text." else "The provider returned no text ($why).",
    )
