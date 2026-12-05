package app.tapslate.fakes

import app.tapslate.provider.offline.LanguagePackRepository

/** In-memory packs. Set [downloadError] / [listError] to make calls fail. */
class FakeLanguagePackRepository(initial: Set<String> = setOf("en")) : LanguagePackRepository {
    val packs = initial.toMutableSet()
    var downloadError: Exception? = null
    var listError: Exception? = null

    override suspend fun downloaded(): Set<String> {
        listError?.let { throw it }
        return packs.toSet()
    }

    override suspend fun download(code: String, wifiOnly: Boolean) {
        downloadError?.let { throw it }
        packs += code
    }

    override suspend fun delete(code: String) {
        packs -= code
    }
}
