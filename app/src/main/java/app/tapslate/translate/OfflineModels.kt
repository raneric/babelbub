package app.tapslate.translate

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One language ML Kit can translate offline. */
data class OfflineLanguage(val code: String, val name: String)

/**
 * Lists, downloads and deletes ML Kit translation language packs.
 * Each pack is ~30 MB and comes from Google's servers; once on the phone,
 * translation needs no network.
 */
object OfflineModels {
    private val manager by lazy { RemoteModelManager.getInstance() }

    /** Every language ML Kit supports, sorted by display name in the phone's language. */
    val languages: List<OfflineLanguage> by lazy {
        TranslateLanguage.getAllLanguages()
            .map { OfflineLanguage(it, displayName(it)) }
            .sortedBy { it.name.lowercase() }
    }

    fun displayName(code: String): String {
        val locale = Locale.forLanguageTag(code)
        return locale.getDisplayName(Locale.getDefault())
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            .ifBlank { code }
    }

    /** Language codes whose pack is on the phone. English is always included. */
    suspend fun downloaded(): Set<String> =
        manager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }
            .toSet()

    suspend fun download(code: String, wifiOnly: Boolean) {
        val conditions = DownloadConditions.Builder()
            .apply { if (wifiOnly) requireWifi() }
            .build()
        manager.download(model(code), conditions).await()
    }

    suspend fun delete(code: String) {
        manager.deleteDownloadedModel(model(code)).await()
    }

    private fun model(code: String) = TranslateRemoteModel.Builder(code).build()
}

/** Awaits a Play services [Task] without pulling in kotlinx-coroutines-play-services. */
internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
