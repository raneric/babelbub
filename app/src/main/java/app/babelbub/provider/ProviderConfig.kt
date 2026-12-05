package app.babelbub.provider

/**
 * A provider's own settings as string key/values (model, base URL, offline languages, …).
 * Providers define their keys and parse non-string values themselves.
 * Refactoring step 4 changes how they're stored, not this API.
 */
@JvmInline
value class ProviderConfig(val values: Map<String, String>) {
    /** The value for [key], or "" when unset. */
    operator fun get(key: String): String = values[key].orEmpty()

    fun with(key: String, value: String) = ProviderConfig(values + (key to value))
}
