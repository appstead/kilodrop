// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.kilodrop.R
import app.kilodrop.data.AppSettings
import app.kilodrop.domain.ReminderRules
import app.kilodrop.repository
import app.kilodrop.ui.EntryActivity
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first

/**
 * The daily "time to weigh in" notification. Each run schedules the next one, which keeps it at
 * the same time of day. It is not an exact alarm: Android may deliver it late to save battery.
 */
object Reminders {
    internal const val WORK = "weigh-in-reminder"
    private const val CHANNEL = "weigh-in"
    private const val NOTIFICATION = 1

    /** Makes the scheduled work match the settings. Call after they change. */
    fun apply(context: Context) {
        val settings = AppSettings(context).current
        if (settings.reminderOn) schedule(context, settings.reminderAt, ExistingWorkPolicy.REPLACE)
        else WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    /** Called when the app opens: puts the time right again, for example after a change of time zone. */
    fun onAppOpened(context: Context) {
        if (AppSettings(context).current.reminderOn) apply(context)
    }

    internal fun schedule(context: Context, at: LocalTime, policy: ExistingWorkPolicy, notBefore: Duration = Duration.ZERO) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(ReminderRules.delay(ZonedDateTime.now(), at, notBefore))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, request)
    }

    fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** The text carries no weight: notifications can be read on a locked phone. */
    internal fun show(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!canNotify(context)) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.reminder_channel))
                .build(),
        )
        val weighIn = PendingIntent.getActivity(
            context, 0,
            Intent(context, EntryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.notify(
            NOTIFICATION,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setContentIntent(weighIn)
                .setAutoCancel(true)
                .build(),
        )
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = AppSettings(applicationContext).current
        if (!settings.reminderOn) return Result.success()
        try {
            if (ReminderRules.isDue(applicationContext.repository.state.first(), LocalDate.now())) {
                Reminders.show(applicationContext)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A failed run must not end the chain: tomorrow's reminder is still scheduled below.
            Log.w("ReminderWorker", "ReminderWorker.doWork: reminder skipped", e)
        }
        // Appended, because replacing would cancel this very run. The margin keeps a run that
        // came a moment early from being scheduled for the same morning again.
        Reminders.schedule(applicationContext, settings.reminderAt, ExistingWorkPolicy.APPEND_OR_REPLACE, Duration.ofMinutes(10))
        return Result.success()
    }
}
