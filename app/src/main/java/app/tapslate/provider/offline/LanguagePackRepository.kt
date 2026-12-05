package app.tapslate.provider.offline

import app.tapslate.core.await
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel

/**
 * The ML Kit translation language packs on the phone. Each pack is ~30 MB and comes
 * from Google's servers; once on the phone, translation needs no network.
 *
 * An interface so screens and translators can be tested with a fake.
 */
interface LanguagePackRepository {
    /** Codes of packs on the phone. Throws if ML Kit / Play services is unavailable. */
    suspend fun downloaded(): Set<String>
    suspend fun download(code: String, wifiOnly: Boolean)
    suspend fun delete(code: String)
}

/** [LanguagePackRepository] backed by ML Kit's [RemoteModelManager]. */
class MlKitLanguagePackRepository : LanguagePackRepository {
    private val manager by lazy { RemoteModelManager.getInstance() }

    /** English is always included: it is built in to ML Kit. */
    override suspend fun downloaded(): Set<String> =
        manager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }
            .toSet()

    override suspend fun download(code: String, wifiOnly: Boolean) {
        val conditions = DownloadConditions.Builder()
            .apply { if (wifiOnly) requireWifi() }
            .build()
        manager.download(model(code), conditions).await()
    }

    override suspend fun delete(code: String) {
        manager.deleteDownloadedModel(model(code)).await()
    }

    private fun model(code: String) = TranslateRemoteModel.Builder(code).build()

    companion object {
        /**
         * Temporary app-wide instance until an `AppContainer` owns it (refactoring step 2).
         */
        val shared: LanguagePackRepository by lazy { MlKitLanguagePackRepository() }
    }
}
