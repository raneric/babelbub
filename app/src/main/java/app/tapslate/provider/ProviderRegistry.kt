package app.tapslate.provider

/**
 * Every translation provider the app offers. [all] is also the order of the chips on
 * the setup screen.
 */
class ProviderRegistry(val all: List<TranslationProvider>) {
    init {
        require(all.isNotEmpty()) { "At least one provider is required" }
    }

    /** The provider with [id], or the first one when [id] is unknown (e.g. a removed provider). */
    fun byId(id: String): TranslationProvider = all.firstOrNull { it.id == id } ?: all.first()
}
