package com.notifvault.app.service

import android.app.Notification
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.notifvault.app.data.AppCatalog
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.data.SettingsStore
import com.notifvault.app.data.TrackMode
import com.notifvault.app.data.VaultDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Live state of the listener connection, so the UI can show a clear banner. */
object CaptureBus {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _capturedCount = MutableStateFlow(0)
    val capturedCount: StateFlow<Int> = _capturedCount

    fun markConnected(value: Boolean) {
        _connected.value = value
    }

    fun noteCaptured() {
        _capturedCount.update { it + 1 }
    }
}

/**
 * Captures every notification posted on the device and writes it to the vault.
 *
 * The system binds this service only after the user grants Notification access
 * in Settings. Everything below runs on a background dispatcher, because
 * [onNotificationPosted] is called on the main thread and apps call it in bursts.
 */
class NotificationCaptureService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var settings: SettingsStore
    private lateinit var db: VaultDb
    private lateinit var catalog: AppCatalog

    /**
     * Bounded, synchronized map of sbn.key -> content hash so identical re-posts
     * (e.g. unchanged refreshes) are suppressed without dropping real updates
     * that arrive under the same key.
     */
    private val seenContent = object : LinkedHashMap<String, Long>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > 1000
    }
    private val seenLock = Any()

    private fun fnvMix(hash: Long, value: String?): Long {
        var h = hash
        val s = value.orEmpty()
        h = (h xor s.length.toLong()) * FNV_PRIME
        for (i in s.indices) {
            h = (h xor s[i].code.toLong()) * FNV_PRIME
        }
        return (h xor 0xFFL) * FNV_PRIME
    }

    private fun fingerprintOf(record: NotificationRecord): Long {
        var h = FNV_OFFSET_BASIS
        h = fnvMix(h, record.title)
        h = fnvMix(h, record.body)
        h = fnvMix(h, record.subText)
        h = fnvMix(h, record.sender)
        h = fnvMix(h, record.conversationTitle)
        h = fnvMix(h, record.actions)
        return h
    }

    private fun markSeenIfNewOrChanged(key: String, record: NotificationRecord, seed: Boolean): Boolean {
        val hash = fingerprintOf(record)
        synchronized(seenLock) {
            val previous = seenContent[key]
            seenContent[key] = hash
            return seed || previous == null || previous != hash
        }
    }

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore.get(this)
        db = VaultDb.get(this)
        catalog = AppCatalog(this)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        CaptureBus.markConnected(true)
        // Notifications posted while the service was disconnected are still in
        // the shade, so seed from them rather than starting with an empty vault.
        scope.launch {
            try {
                activeNotifications?.forEach { handlePosted(it, seed = true) }
            } catch (e: Exception) {
                android.util.Log.w("NoticifaiCapture", "Initial seed failed: ${e.javaClass.simpleName}")
            }
            maybeSweep()
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        CaptureBus.markConnected(false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        scope.launch {
            try {
                handlePosted(sbn, seed = false)
            } catch (e: Exception) {
                android.util.Log.w("NoticifaiCapture", "onNotificationPosted failed: ${e.javaClass.simpleName}")
            }
        }
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int,
    ) {
        sbn ?: return
        synchronized(seenLock) { seenContent.remove(sbn.key) }
        // Only a deliberate interaction or app withdrawal means the user dealt with it.
        // Dismissals (REASON_CANCEL / REASON_CANCEL_ALL) and expirations (REASON_TIMEOUT)
        when (reason) {
            REASON_CLICK -> scope.launch {
                try {
                    db.setReadForKey(sbn.key, true)
                } catch (e: Exception) {
                    android.util.Log.w("NoticifaiCapture", "Mark read failed: ${e.javaClass.simpleName}")
                }
            }
            REASON_APP_CANCEL,
            REASON_APP_CANCEL_ALL,
            -> scope.launch {
                try {
                    db.markRevokedForKey(sbn.key, System.currentTimeMillis())
                } catch (e: Exception) {
                    android.util.Log.w("NoticifaiCapture", "Mark revoked failed: ${e.javaClass.simpleName}")
                }
            }
            else -> Unit
        }
    }

    // ---------------------------------------------------------------- capture

    private suspend fun handlePosted(sbn: StatusBarNotification, seed: Boolean) {
        if (!settings.masterEnabled) return
        if (sbn.packageName == packageName) return
        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (isOngoingProgressUpdate(notification, sbn.isOngoing)) return

        when (settings.modeFor(sbn.packageName)) {
            TrackMode.NEVER -> return
            TrackMode.UNREAD_ONLY -> if (sbn.isOngoing) return
            TrackMode.ALWAYS -> Unit
        }

        val record = extract(sbn) ?: return
        if (settings.isIgnored(record)) return
        if (!markSeenIfNewOrChanged(sbn.key, record, seed)) return

        try {
            db.saveSync(record, preserveReadState = seed)
        } catch (e: Exception) {
            android.util.Log.w("NoticifaiCapture", "Capture save failed: ${e.javaClass.simpleName}")
            synchronized(seenLock) { seenContent.remove(sbn.key) }
            return
        }
        CaptureBus.noteCaptured()
        maybeSweep()
    }

    private fun isOngoingProgressUpdate(notification: Notification, isOngoing: Boolean): Boolean {
        if (!isOngoing) return false
        val extras = notification.extras ?: return false
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        if (max <= 0) return false
        val current = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        return indeterminate || current < max
    }

    /** Flattens a StatusBarNotification into the flat record the vault stores. */
    private fun extract(sbn: StatusBarNotification): NotificationRecord? {
        val notification = sbn.notification ?: return null

        // On Android 15+ the system redacts one-time passwords and other
        // sensitive strings before handing them to a listener. There is no way
        // around this from an app, and it is intentional.
        val extras = notification.extras

        // Bundle.getCharSequence(String) takes an argument, so it is a plain
        // method call and not a Kotlin synthetic property.
        fun text(key: String): String? = extras?.getCharSequence(key)?.toString()

        val bigText = text(Notification.EXTRA_BIG_TEXT)
        val normalText = text(Notification.EXTRA_TEXT)
        val textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString("\n") { it.toString() }

        val rawBody = listOfNotNull(
            bigText?.takeIf { it.isNotBlank() },
            normalText?.takeIf { it.isNotBlank() },
            textLines?.takeIf { it.isNotBlank() },
        ).distinct().joinToString("\n")

        val title = listOfNotNull(
            text(Notification.EXTRA_TITLE),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                text(Notification.EXTRA_TITLE_BIG)
            } else {
                null
            },
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val messaging = extractMessaging(extras)
        val body = rawBody.ifBlank { messaging.third.orEmpty() }

        val actionLabels = notification.actions
            ?.mapNotNull { it?.title?.toString()?.takeIf(String::isNotBlank) }
            ?.joinToString(", ")
            .orEmpty()

        val remoteInputs = notification.actions?.count { it?.remoteInputs?.isNotEmpty() == true } ?: 0

        // BigPictureStyle files its image under this key. The matching
        // constant is not part of the public SDK, so the key is used directly.
        val hasImage = extras?.containsKey("android.img") == true

        return NotificationRecord(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = catalog.labelFor(sbn.packageName),
            title = title,
            body = body,
            subText = text(Notification.EXTRA_SUB_TEXT),
            sender = messaging.first,
            conversationTitle = messaging.second,
            groupKey = notification.group,
            postedAt = sbn.postTime,
            isOngoing = sbn.isOngoing,
            isClearable = sbn.isClearable,
            channelId = notification.channelId,
            category = notification.category,
            hasImage = hasImage,
            actions = actionLabels,
            remoteInputCount = remoteInputs,
            duringQuietHours = settings.isQuietNow(sbn.postTime),
        )
    }

    /**
     * Pulls the sender name, group title, and fallback message lines out of a
     * MessagingStyle notification (WhatsApp, SMS, Slack, etc.).
     */
    private fun extractMessaging(
        extras: android.os.Bundle?,
    ): Triple<String?, String?, String?> {
        val conversation = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()

        var sender: String? = null
        var messageText: String? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val messages: List<Notification.MessagingStyle.Message> = try {
                @Suppress("DEPRECATION")
                val raw = extras?.getParcelableArray(Notification.EXTRA_MESSAGES)
                if (raw == null) {
                    emptyList()
                } else {
                    Notification.MessagingStyle.Message.getMessagesFromBundleArray(raw)
                }
            } catch (e: Exception) {
                emptyList()
            }
            sender = messages.asReversed().firstNotNullOfOrNull { m ->
                @Suppress("DEPRECATION")
                (m.senderPerson?.name?.toString() ?: m.sender?.toString())
                    ?.takeIf { it.isNotBlank() }
            }
            messageText = messages
                .mapNotNull { it.text?.toString()?.takeIf(String::isNotBlank) }
                .distinct()
                .joinToString("\n")
                .takeIf { it.isNotBlank() }
        } else {
            try {
                @Suppress("DEPRECATION")
                val raw = extras?.getParcelableArray(Notification.EXTRA_MESSAGES)
                if (raw != null) {
                    sender = raw.reversed().firstNotNullOfOrNull { item ->
                        val bundle = item as? android.os.Bundle ?: return@firstNotNullOfOrNull null
                        val personName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            @Suppress("DEPRECATION")
                            bundle.getParcelable<android.app.Person>("sender_person")?.name?.toString()
                        } else {
                            null
                        }
                        (personName ?: bundle.getCharSequence("sender")?.toString())
                            ?.takeIf { it.isNotBlank() }
                    }
                    messageText = raw.mapNotNull { item ->
                        val bundle = item as? android.os.Bundle ?: return@mapNotNull null
                        bundle.getCharSequence("text")?.toString()?.takeIf(String::isNotBlank)
                    }.distinct().joinToString("\n").takeIf { it.isNotBlank() }
                }
            } catch (e: Exception) {
                sender = null
            }
        }
        return Triple(sender, conversation, messageText)
    }

    // ------------------------------------------------------------- retention

    /**
     * Deletes old notifications, but at most once an hour. Running a DELETE on
     * every single captured notification would be wasteful on a busy device.
     */
    private suspend fun maybeSweep() {
        val now = System.currentTimeMillis()
        if (now - settings.lastSweepAt < 60L * 60L * 1000L) return
        settings.lastSweepAt = now
        runCatching {
            val removedIds = db.sweepAndRemovedReminderIds(
                settings.retentionDays,
                settings.maxStored,
                now,
            )
            if (removedIds.isNotEmpty()) {
                ReminderScheduler.cancelAll(this, removedIds)
            }
        }
    }

    private companion object {
        const val FNV_OFFSET_BASIS = -0x340d631b7bdddcdbL // 0xcbf29ce484222325UL
        const val FNV_PRIME = 0x100000001b3L
    }
}
