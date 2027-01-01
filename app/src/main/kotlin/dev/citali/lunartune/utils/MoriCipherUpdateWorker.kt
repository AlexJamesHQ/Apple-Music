/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.utils

import android.content.Context
import android.media.AudioManager
import androidx.datastore.preferences.core.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.citali.lunartune.constants.CipherAutoRefreshEnabledKey
import dev.citali.lunartune.constants.CipherKeepCachedConfigKey
import dev.citali.lunartune.constants.CipherLastAutoRefreshAtKey
import moe.rukamori.archivetune.morideobfuscator.CipherRuntimeStatus
import moe.rukamori.archivetune.morideobfuscator.MoriCipherRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.TimeUnit

class MoriCipherUpdateWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext

        // The switch owns the schedule; a work item that survived it being turned off does nothing.
        if (!context.dataStore.get(CipherAutoRefreshEnabledKey, true)) {
            Timber.d("Mori cipher: automatic refresh is off, nothing to do")
            return Result.success()
        }

        // A full interval has to pass between two checks, however this one was started: that is
        // what keeps the endpoint from being asked again every time the app comes back.
        val lastRefreshAt = context.dataStore.get(CipherLastAutoRefreshAtKey, 0L)
        val sinceLast = System.currentTimeMillis() - lastRefreshAt
        if (lastRefreshAt > 0L && sinceLast < MoriCipherUpdateScheduler.MIN_AUTO_REFRESH_GAP_MS) {
            Timber.d(
                "Mori cipher: refreshed %d min ago, checking again in %d min",
                sinceLast / 60_000L,
                (MoriCipherUpdateScheduler.MIN_AUTO_REFRESH_GAP_MS - sinceLast) / 60_000L,
            )
            return Result.success()
        }

        // Never swap the configuration under a running player. This is the one path that can
        // interrupt playback, so it waits for the music to stop instead of taking the risk.
        if (isMusicPlaying(context)) {
            // Success rather than retry: a retry would come back in thirty seconds and keep doing
            // so for as long as the music lasts. The next scheduled check is the right time.
            Timber.d("Mori cipher: music is playing, deferring the refresh to the next check")
            return Result.success()
        }

        val update = MoriCipherRuntime.refresh(force = false)
        if (update.isSuccess) {
            context.dataStore.edit { preferences ->
                preferences[CipherLastAutoRefreshAtKey] = System.currentTimeMillis()
            }
            return Result.success()
        }

        Timber.w(update.exceptionOrNull(), "Mori cipher periodic refresh failed")
        // The runtime keeps whatever it last loaded, so playback is untouched here; the only
        // question is whether to come back soon (no cached configuration worth trusting) or wait
        // for the next interval (the cached one is still doing the job).
        val keepCachedConfig = context.dataStore.get(CipherKeepCachedConfigKey, true)
        return if (keepCachedConfig && MoriCipherRuntime.snapshot.value.status == CipherRuntimeStatus.DEGRADED) {
            Result.success()
        } else {
            Result.retry()
        }
    }

    private fun isMusicPlaying(context: Context): Boolean =
        runCatching {
            (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive
        }.getOrDefault(false)
}

object MoriCipherUpdateScheduler {
    private const val WorkName = "mori_cipher_player_refresh"
    private const val InitialWorkName = "mori_cipher_player_initial_refresh"

    /** How often the player configuration is checked for an update. */
    const val REFRESH_INTERVAL_HOURS = 6L

    /** Two automatic refreshes may not run closer together than this. */
    const val MIN_AUTO_REFRESH_GAP_MS = REFRESH_INTERVAL_HOURS * 60L * 60L * 1000L

    private const val FLEX_MINUTES = 30L

    /**
     * Brings the background schedule in line with the setting. Turning automatic refresh off
     * cancels the work instead of leaving a worker that would quietly do nothing; turning it back on
     * schedules a fresh one, and [ExistingPeriodicWorkPolicy.UPDATE] keeps an existing schedule in
     * step with a changed interval rather than being ignored for the life of the install.
     */
    fun schedule(context: Context) {
        // Reading the switch is asynchronous, so this runs off the main thread: calling it from
        // Application.onCreate must not read a preference that has not landed yet and re-arm a
        // schedule the user turned off.
        val applicationContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            if (!applicationContext.dataStore.getAsync(CipherAutoRefreshEnabledKey, true)) {
                cancel(applicationContext)
                return@launch
            }
            val workManager = WorkManager.getInstance(applicationContext)
            enqueue(workManager)
        }
    }

    private fun enqueue(workManager: WorkManager) {
        val constraints =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
        val request =
            PeriodicWorkRequestBuilder<MoriCipherUpdateWorker>(
                REFRESH_INTERVAL_HOURS,
                TimeUnit.HOURS,
                FLEX_MINUTES,
                TimeUnit.MINUTES,
            ).setConstraints(constraints)
                .build()
        workManager.enqueueUniqueWork(
            InitialWorkName,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<MoriCipherUpdateWorker>()
                .setConstraints(constraints)
                .build(),
        )
        workManager.enqueueUniquePeriodicWork(
            WorkName,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(WorkName)
        workManager.cancelUniqueWork(InitialWorkName)
    }
}
