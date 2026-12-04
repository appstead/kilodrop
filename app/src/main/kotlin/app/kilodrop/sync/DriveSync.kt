// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.kilodrop.repository
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SyncOutcome { DONE, NEEDS_LOGIN, OFFLINE, BAD_BACKUP, FAILED }

object DriveSync {
    private const val NOW = "drive-sync"
    private const val PERIODIC = "drive-sync-periodic"
    private val lock = Mutex()

    /** Runs one sync with an already granted [token] and records how it went. */
    suspend fun run(context: Context, token: String, remote: RemoteStore = DriveStore(token)): SyncOutcome = lock.withLock {
        val settings = SyncSettings(context)
        try {
            SyncEngine.sync(context.repository, remote)
            settings.succeeded(System.currentTimeMillis())
            SyncOutcome.DONE
        } catch (e: CancellationException) {
            throw e
        } catch (e: DriveHttpException) {
            if (e.code == 401) {
                forget(context, token)
                settings.failed(SyncProblem.NEEDS_LOGIN)
                SyncOutcome.NEEDS_LOGIN
            } else {
                settings.failed(SyncProblem.FAILED)
                if (e.code == 429 || e.code >= 500) SyncOutcome.OFFLINE else SyncOutcome.FAILED
            }
        } catch (e: IOException) {
            settings.failed(SyncProblem.FAILED)
            SyncOutcome.OFFLINE
        } catch (e: BackupFormatException) {
            settings.failed(SyncProblem.FAILED)
            SyncOutcome.BAD_BACKUP
        } catch (e: Exception) {
            settings.failed(SyncProblem.FAILED)
            SyncOutcome.FAILED
        }
    }

    /** Dropping a rejected token is best effort: the next sync asks for a new one anyway. */
    private suspend fun forget(context: Context, token: String) {
        try {
            DriveAuth.forget(context, token)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DriveSync", "forget: token was not cleared", e)
        }
    }

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private val background = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    /** Picks up changes from other devices when the app is opened, and keeps the schedule current. */
    fun onAppOpened(context: Context) {
        if (!SyncSettings(context).current.enabled) return
        requestSync(context)
        schedulePeriodic(context)
    }

    /**
     * Uploads shortly after a change. A newer request replaces the waiting one, so a burst of
     * edits ends in one sync; a sync that gets replaced while running is redone from the start.
     */
    fun requestSync(context: Context) {
        if (!SyncSettings(context).current.enabled) return
        val work = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(online)
            .setInitialDelay(5, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, work)
    }

    /** Picks up changes made on other devices. Not urgent, so it waits while the battery is low. */
    fun schedulePeriodic(context: Context) {
        val work = PeriodicWorkRequestBuilder<SyncWorker>(12, TimeUnit.HOURS).setConstraints(background).build()
        // UPDATE brings new constraints to an existing schedule without restarting its period.
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, work)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).apply {
            cancelUniqueWork(NOW)
            cancelUniqueWork(PERIODIC)
        }
    }
}

/**
 * What a background run does, apart from [SyncWorker] so it can be tested without Google services.
 *
 * @param authorize returns an access token, or null when the user has to give consent on screen.
 */
internal suspend fun backgroundSync(
    context: Context,
    attempt: Int,
    authorize: suspend () -> String?,
    sync: suspend (token: String) -> SyncOutcome = { DriveSync.run(context, it) },
): ListenableWorker.Result {
    val settings = SyncSettings(context)
    if (!settings.current.enabled) return ListenableWorker.Result.success()
    fun retryOrGiveUp() = if (attempt < MAX_ATTEMPTS) ListenableWorker.Result.retry() else ListenableWorker.Result.failure()
    val token = try {
        authorize()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("DriveSync", "backgroundSync: authorization failed", e)
        settings.failed(SyncProblem.FAILED)
        return retryOrGiveUp()
    }
    if (token == null) {
        settings.failed(SyncProblem.NEEDS_LOGIN)
        return ListenableWorker.Result.success()
    }
    return when (sync(token)) {
        SyncOutcome.DONE, SyncOutcome.NEEDS_LOGIN -> ListenableWorker.Result.success()
        SyncOutcome.OFFLINE -> retryOrGiveUp()
        SyncOutcome.BAD_BACKUP, SyncOutcome.FAILED -> ListenableWorker.Result.failure()
    }
}

private const val MAX_ATTEMPTS = 5

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = backgroundSync(applicationContext, runAttemptCount, authorize = {
        val authorization = DriveAuth.authorize(applicationContext)
        // Consent can only be asked from the screen.
        authorization.accessToken.takeUnless { authorization.hasResolution() }
    })
}
