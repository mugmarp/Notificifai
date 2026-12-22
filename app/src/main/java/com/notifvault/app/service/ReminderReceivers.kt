package com.notifvault.app.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.notifvault.app.R
import com.notifvault.app.data.VaultDb
import com.notifvault.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Fires a privacy-safe local reminder notification without leaking sensitive
 * alert bodies or OTP codes onto the lock screen.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_FIRE_REMINDER) return
        val recordId = intent.getLongExtra(ReminderScheduler.EXTRA_RECORD_ID, -1L)
        if (recordId <= 0L) return
        val appLabel = intent.getStringExtra(ReminderScheduler.EXTRA_APP_LABEL).orEmpty()
            .ifBlank { "Saved notification" }

        if (!ReminderScheduler.hasNotificationPermission(context)) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!VaultDb.get(context).recordExists(recordId)) return@launch
                ReminderScheduler.ensureChannel(context)

                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(ReminderScheduler.EXTRA_OPEN_RECORD_ID, recordId)
                }
                val contentPendingIntent = PendingIntent.getActivity(
                    context,
                    ReminderScheduler.requestCodeFor(recordId),
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val publicNotification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_tile_capture)
                    .setContentTitle("Noticifai reminder")
                    .setContentText("Tap to review a saved alert")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build()

                val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_tile_capture)
                    .setContentTitle("Follow-up · $appLabel")
                    .setContentText("Tap to review this encrypted alert in your vault")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicNotification)
                    .setContentIntent(contentPendingIntent)
                    .setAutoCancel(true)
                    .build()

                val manager = context.getSystemService(NotificationManager::class.java) ?: return@launch
                manager.notify(ReminderScheduler.requestCodeFor(recordId), notification)
            } catch (e: Exception) {
                android.util.Log.w("ReminderReceiver", "Failed to show reminder: ${e.javaClass.simpleName}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Restores scheduled local reminders after device reboot, clock change, or timezone change.
 */
class ReminderBootReceiver : BroadcastReceiver() {

    private val allowedActions = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in allowedActions) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = VaultDb.get(context)
                val now = System.currentTimeMillis()
                db.futureReminderSchedulesWithLabel(now).forEach { (id, appLabel, remindAt) ->
                    val label = appLabel.ifBlank { "Saved notification" }
                    ReminderScheduler.schedule(context, id, label, remindAt)
                }
            } catch (e: Exception) {
                android.util.Log.e("ReminderBootReceiver", "Failed to reschedule reminders: ${e.javaClass.simpleName}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
