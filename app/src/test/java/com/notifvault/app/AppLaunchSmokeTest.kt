package com.notifvault.app

import android.app.Application
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.screens.AnalyticsScreen
import com.notifvault.app.ui.screens.AppRulesScreen
import com.notifvault.app.ui.screens.AskSheet
import com.notifvault.app.ui.screens.DetailSheet
import com.notifvault.app.ui.screens.HistoryScreen
import com.notifvault.app.ui.screens.NotificationRow
import com.notifvault.app.ui.screens.RemindersScreen
import com.notifvault.app.ui.screens.SettingsAppearanceScreen
import com.notifvault.app.ui.screens.SettingsCaptureScreen
import com.notifvault.app.ui.screens.SettingsPrivacyScreen
import com.notifvault.app.ui.screens.SettingsScreen
import com.notifvault.app.ui.screens.SettingsStorageScreen
import com.notifvault.app.ui.screens.VaultHubScreen
import com.notifvault.app.ui.theme.NotificationVaultTheme
import com.notifvault.app.util.AssistantAnswer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppLaunchSmokeTest {

    private fun layoutAndDraw(activity: FragmentActivity) {
        val root = activity.window.decorView
        val w = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        val h = View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        root.measure(w, h)
        root.layout(0, 0, 1080, 2400)
        ShadowLooper.idleMainLooper()
    }

    private fun sampleRecord(id: Long, sender: String? = "Alice", revoked: Boolean = false) =
        NotificationRecord(
            id = id,
            key = "key-$id",
            packageName = "com.example.chat",
            appLabel = "Chat",
            title = "Hello $id",
            body = "Your verification code is 482910. Urgent https://bit.ly/abc Call +256756714988 or test@example.org",
            sender = sender,
            postedAt = System.currentTimeMillis() - id * 60_000L,
            wasRevoked = revoked,
            revokedAt = if (revoked) System.currentTimeMillis() else null,
            note = if (revoked) "Saved private note" else null,
            remindAt = if (revoked) System.currentTimeMillis() + 3_600_000L else null,
        )

    private fun checkScreen(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        val controller = Robolectric.buildActivity(FragmentActivity::class.java).setup()
        val activity = controller.get()
        try {
            activity.setContent {
                NotificationVaultTheme {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        content()
                    }
                }
            }
            layoutAndDraw(activity)
            println("OK: $name")
        } catch (t: Throwable) {
            println("CRASH in $name: ${t.javaClass.name}: ${t.message}")
            throw t
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun renderAllScreens() {
        checkScreen("HistoryScreen") {
            HistoryScreen(viewModel(), accessGranted = true, onExportCsv = {}, onExportJson = {})
        }
        checkScreen("NotificationRow") {
            val rows = listOf(sampleRecord(1), sampleRecord(2, sender = null, revoked = true))
            LazyColumn(Modifier.fillMaxSize()) {
                items(rows, key = { it.id }) { rec ->
                    NotificationRow(
                        record = rec,
                        isFirstInGroup = rec.id == 1L,
                        isLastInGroup = rec.id == 2L,
                        onClick = {},
                        onToggleStar = {},
                        onToggleRead = {},
                    )
                }
            }
        }
        checkScreen("AppRulesScreen") {
            AppRulesScreen(viewModel())
        }
        checkScreen("AnalyticsScreen") {
            AnalyticsScreen(viewModel())
        }
        checkScreen("VaultHubScreen") {
            VaultHubScreen(viewModel(), onBack = {}, onOpenRecordId = {})
        }
        checkScreen("RemindersScreen") {
            RemindersScreen(viewModel(), onBack = {}, onOpenRecordId = {})
        }
        checkScreen("SettingsScreen") {
            SettingsScreen(viewModel(), accessGranted = false, {}, {}, {}, {})
        }
        checkScreen("SettingsCaptureScreen") {
            SettingsCaptureScreen(viewModel(), accessGranted = false, {}, {}, {})
        }
        checkScreen("SettingsPrivacyScreen") {
            SettingsPrivacyScreen(viewModel(), {})
        }
        checkScreen("SettingsStorageScreen") {
            SettingsStorageScreen(viewModel(), {}, {}, {})
        }
        checkScreen("SettingsAppearanceScreen") {
            SettingsAppearanceScreen(viewModel(), {})
        }
        checkScreen("AskSheet") {
            AskSheet(
                onAsk = { AssistantAnswer("Test", "Detail") },
                onOpenRecord = {},
                onApplyFilter = { _, _ -> },
                onDismiss = {},
            )
        }
        checkScreen("DetailSheet") {
            DetailSheet(
                record = sampleRecord(1, revoked = true),
                onDismiss = {},
                onToggleStar = {},
                onToggleRead = {},
                onOpenApp = {},
                onDelete = {},
                onTrustSender = {},
                onUntrustSender = {},
            )
        }
    }
}
