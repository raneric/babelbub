package app.babelbub.provider.offline

/**
 * The ML Kit translation language packs on the phone. Each pack is ~30 MB and comes
 * from Google's servers; once on the phone, translation needs no network.
 *
 * An interface so screens and translators can be tested with a fake;
 * [MlKitLanguagePackRepository] is the real one.
 */
interface LanguagePackRepository {
    /** Codes of packs on the phone. Throws if ML Kit / Play services is unavailable. */
    suspend fun downloaded(): Set<String>
    suspend fun download(code: String, wifiOnly: Boolean)
    suspend fun delete(code: String)
}
