package com.notifvault.app

import android.app.Application
import com.notifvault.app.data.AppCatalog
import com.notifvault.app.data.SettingsStore
import com.notifvault.app.data.VaultDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationVaultApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Touch the singletons once at startup so the first notification
        // captured after a cold boot does not pay for database creation.
        val settings = SettingsStore.get(this)
        val db = VaultDb.get(this)
        AppCatalog(this)

        // Run the retention sweep on launch as well as on capture, so a device
        // that receives no notifications still ages out its history.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            if (!settings.plaintextMigratedV1 && db.migratePlaintextToEncryptedSync()) {
                settings.plaintextMigratedV1 = true
            }
            val now = System.currentTimeMillis()
            if (now - settings.lastSweepAt >= 60L * 60L * 1000L) {
                settings.lastSweepAt = now
                runCatching {
                    val removedIds = db.sweepAndRemovedReminderIds(
                        settings.retentionDays,
                        settings.maxStored,
                        now,
                    )
                    if (removedIds.isNotEmpty()) {
                        com.notifvault.app.service.ReminderScheduler.cancelAll(
                            this@NotificationVaultApp,
                            removedIds,
                        )
                    }
                }
            }
        }
    }
}
