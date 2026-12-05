package app.babelbub.provider.offline

import app.babelbub.core.await
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel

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
}
