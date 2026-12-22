package com.notifvault.app.service

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class ReminderPreset(
    val id: String,
    val label: String,
    val sublabel: String,
    val triggerAtMillis: Long,
)

/**
 * Privacy-first local follow-up reminder scheduler.
 * Uses [AlarmManager.setAndAllowWhileIdle] so it requires zero Play-restricted
 * exact-alarm permissions while still waking the device reliably for reminders.
 */
object ReminderScheduler {

    const val CHANNEL_ID = "vault_reminders"
    const val EXTRA_OPEN_RECORD_ID = "com.notifvault.app.EXTRA_OPEN_RECORD_ID"
    internal const val EXTRA_RECORD_ID = "reminder_record_id"
    internal const val EXTRA_APP_LABEL = "reminder_app_label"
    internal const val ACTION_FIRE_REMINDER = "com.notifvault.app.ACTION_FIRE_REMINDER"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Follow-up Reminders",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Privacy-safe local reminders for saved notifications"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun requestCodeFor(recordId: Long): Int =
        ((recordId xor (recordId ushr 32)).toInt() and 0x7FFFFFFF)

    private fun pendingIntentFor(context: Context, recordId: Long, appLabel: String?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_FIRE_REMINDER
            putExtra(EXTRA_RECORD_ID, recordId)
            putExtra(EXTRA_APP_LABEL, appLabel.orEmpty())
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(recordId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(context: Context, recordId: Long, appLabel: String, triggerAtMillis: Long) {
        if (triggerAtMillis <= System.currentTimeMillis() - 1000L) return
        ensureChannel(context)
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntentFor(context, recordId, appLabel)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pi,
        )
    }

    fun cancel(context: Context, recordId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntentFor(context, recordId, null)
        alarmManager.cancel(pi)
        pi.cancel()
        context.getSystemService(NotificationManager::class.java)?.cancel(requestCodeFor(recordId))
    }

    fun cancelAll(context: Context, recordIds: Collection<Long>) {
        recordIds.forEach { cancel(context, it) }
    }

    /** Generates smart, deterministic future preset options relative to [now]. */
    fun buildPresets(
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ReminderPreset> {
        val instant = Instant.ofEpochMilli(now).atZone(zone)
        val today: LocalDate = instant.toLocalDate()
        val list = mutableListOf<ReminderPreset>()

        val in30m = now + 30L * 60L * 1000L
        list += ReminderPreset("30m", "In 30 min", "Quick follow-up", in30m)

        val in1h = now + 60L * 60L * 1000L
        list += ReminderPreset("1h", "In 1 hour", "Soon", in1h)

        val in3h = now + 3L * 60L * 60L * 1000L
        list += ReminderPreset("3h", "In 3 hours", "Later today", in3h)

        val tonightAt8 = today.atTime(LocalTime.of(20, 0)).atZone(zone).toInstant().toEpochMilli()
        if (tonightAt8 > now + 15L * 60L * 1000L) {
            list += ReminderPreset("tonight", "Tonight", "8:00 PM", tonightAt8)
        }

        val tomorrowMorning = today.plusDays(1)
            .atTime(LocalTime.of(9, 0))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        list += ReminderPreset("tomorrow", "Tomorrow", "9:00 AM", tomorrowMorning)

        val nextMonday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            .atTime(LocalTime.of(9, 0))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        if (nextMonday > tomorrowMorning + 12L * 60L * 60L * 1000L) {
            list += ReminderPreset("monday", "Next Monday", "9:00 AM", nextMonday)
        }
        return list
    }
}
