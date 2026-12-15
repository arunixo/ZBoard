package app.zenithboard.packs

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.zenithboard.engine.FileDictionarySource
import app.zenithboard.engine.PredictiveEngine
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downloads and installs a language pack in the background.
 *
 * Interactive installs used to run inside the Language Store's ViewModel scope and died
 * with the screen; through WorkManager a download survives navigation, waits for a
 * network on its own, and retries with backoff before it gives up. The worker carries
 * only the pack's metadata — never user content — so it runs regardless of the field's
 * incognito state, exactly like the in-store download it replaces (the network policy is
 * consulted by [LanguagePackManager.install] itself).
 */
class PackDownloadWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val entry =
                PackEntry(
                    id = inputData.getString(KEY_ID) ?: return@withContext Result.failure(),
                    name = inputData.getString(KEY_NAME).orEmpty(),
                    nativeName = inputData.getString(KEY_NATIVE_NAME).orEmpty(),
                    version = inputData.getInt(KEY_VERSION, 0),
                    url = inputData.getString(KEY_URL) ?: return@withContext Result.failure(),
                    sha256 = inputData.getString(KEY_SHA256).orEmpty(),
                )
            val entryPoint =
                EntryPointAccessors.fromApplication(
                    applicationContext,
                    PackDownloadEntryPoint::class.java,
                )
            runCatching {
                val installed = entryPoint.packManager().install(entry)
                // Hot-load: the words join the live trie without any restart.
                entryPoint.engine().installDictionary(FileDictionarySource(installed.dictionaryFile()))
                Result.success(workDataOf(KEY_PACK_ID to installed.id))
            }.getOrElse { failure ->
                val message = failure.message ?: failure.javaClass.simpleName
                if (runAttemptCount < MAX_ATTEMPTS - 1) {
                    Result.retry()
                } else {
                    Result.failure(workDataOf(KEY_ERROR to message))
                }
            }
        }

    /** The bindings the worker needs, read out of the application's Hilt component. */
    @InstallIn(SingletonComponent::class)
    @dagger.hilt.EntryPoint
    interface PackDownloadEntryPoint {
        fun packManager(): LanguagePackManager

        fun engine(): PredictiveEngine
    }

    companion object {
        const val TAG = "pack-download"
        const val KEY_ID = "id"
        const val KEY_NAME = "name"
        const val KEY_NATIVE_NAME = "nativeName"
        const val KEY_VERSION = "version"
        const val KEY_URL = "url"
        const val KEY_SHA256 = "sha256"
        const val KEY_PACK_ID = "packId"
        const val KEY_ERROR = "error"
        const val MAX_ATTEMPTS = 4

        /** Queues one pack download; an existing job for the same pack is kept. */
        fun enqueue(
            context: Context,
            entry: PackEntry,
        ) {
            val request =
                OneTimeWorkRequestBuilder<PackDownloadWorker>()
                    .setInputData(
                        workDataOf(
                            KEY_ID to entry.id,
                            KEY_NAME to entry.name,
                            KEY_NATIVE_NAME to entry.nativeName,
                            KEY_VERSION to entry.version,
                            KEY_URL to entry.url,
                            KEY_SHA256 to entry.sha256,
                        ),
                    )
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                    )
                    .addTag(TAG)
                    .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("pack-${entry.id}", ExistingWorkPolicy.KEEP, request)
        }
    }
}
