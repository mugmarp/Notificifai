package com.notifvault.app

import android.content.ContentValues
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.data.SettingsStore
import com.notifvault.app.data.TrackMode
import com.notifvault.app.data.VaultDb
import com.notifvault.app.util.SignalKind
import com.notifvault.app.util.VaultCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsStoreAndVaultDbTest {

    private lateinit var context: Context
    private lateinit var settings: SettingsStore
    private lateinit var crypto: VaultCrypto
    private lateinit var db: VaultDb

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        settings = SettingsStore.get(context)
        settings.ignoreKeywords = emptySet()
        settings.hiddenPackages = emptySet()
        settings.trustedSenders = emptySet()
        settings.quietHoursEnabled = false
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        crypto = VaultCrypto { key }
        db = VaultDb.createForTest(context, crypto, dbName = null)
    }

    private fun record(
        key: String,
        pkg: String = "com.example.msg",
        appLabel: String = "Messenger",
        title: String = "Title",
        body: String = "Body",
        sender: String? = null,
        postedAt: Long = System.currentTimeMillis(),
        isRead: Boolean = false,
        starred: Boolean = false,
    ) = NotificationRecord(
        key = key,
        packageName = pkg,
        appLabel = appLabel,
        title = title,
        body = body,
        sender = sender,
        postedAt = postedAt,
        isRead = isRead,
        starred = starred,
    )

    @Test
    fun `settings store tracks per-app modes, ignore keywords, and wrapping quiet hours`() {
        settings.setMode("com.alpha", TrackMode.NEVER)
        settings.setMode("com.beta", TrackMode.UNREAD_ONLY)
        assertEquals(TrackMode.NEVER, settings.modeFor("com.alpha"))
        assertEquals(TrackMode.UNREAD_ONLY, settings.modeFor("com.beta"))
        assertEquals(TrackMode.ALWAYS, settings.modeFor("com.unknown"))
        settings.setMode("com.alpha", TrackMode.ALWAYS)
        assertEquals(TrackMode.ALWAYS, settings.modeFor("com.alpha"))

        settings.ignoreKeywords = setOf("promo", "OTP")
        assertTrue(settings.isIgnored(record("k1", body = "Your otp is 9999")))
        assertFalse(settings.isIgnored(record("k2", body = "Dinner at 7?")))
        settings.ignoreKeywords = setOf("flash sale")
        assertFalse(settings.isIgnored(record("k1", body = "Your otp is 9999")))
        assertTrue(settings.isIgnored(record("k3", body = "FLASH SALE ends soon")))
        settings.ignoreKeywords = emptySet()
        assertFalse(settings.isIgnored(record("k3", body = "FLASH SALE ends soon")))

        settings.quietHoursEnabled = true
        settings.quietStartMinutes = 22 * 60
        settings.quietEndMinutes = 7 * 60
        val lateNight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 30)
        }.timeInMillis
        val noon = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
        }.timeInMillis
        assertTrue(settings.isQuietNow(lateNight))
        assertFalse(settings.isQuietNow(noon))

        assertFalse(settings.useDynamicColor)
        settings.useDynamicColor = true
        assertTrue(settings.useDynamicColor)
        settings.useDynamicColor = false

        assertFalse(settings.pitchBlackMode)
        settings.pitchBlackMode = true
        assertTrue(settings.pitchBlackMode)
        settings.pitchBlackMode = false

        assertFalse(settings.blockScreenshots)
        settings.blockScreenshots = true
        assertTrue(settings.blockScreenshots)
        settings.blockScreenshots = false

        settings.trustedSenders = setOf("com.example|bank")
        assertEquals(setOf("com.example|bank"), settings.trustedSenders)
        settings.trustedSenders = emptySet()
    }

    @Test
    fun `vault db encrypts sensitive columns, preserves flags, searches decrypted text, and filters signalKind`() {
        val initial = record(
            key = "k-1",
            title = "100% match_check",
            body = "Your verification code is 482910",
            isRead = true,
            starred = true,
        )
        db.saveSync(initial, preserveReadState = true)
        db.saveSync(
            record(key = "k-2", pkg = "com.hidden", title = "Noise", body = "Hidden row"),
            preserveReadState = true,
        )
        db.saveSync(
            record(key = "k-3", pkg = "com.chat", title = "Alice", body = "Hey!", sender = "Alice"),
            preserveReadState = true,
        )

        // Raw SQLite column must hold ciphertext, not plaintext
        db.readableDatabase.rawQuery(
            "SELECT title, body FROM notifications WHERE sbn_key = ?",
            arrayOf("k-1"),
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.getString(0).startsWith("enc:v1:"))
            assertTrue(c.getString(1).startsWith("enc:v1:"))
            assertFalse(c.getString(1).contains("482910"))
        }

        // Same content re-post preserves starred and read flags even after decryption
        db.saveSync(
            initial.copy(isRead = false, starred = false),
            preserveReadState = false,
        )
        val stored = db.query(HistoryFilter(text = "482910"))
        assertEquals(1, stored.size)
        assertTrue(stored.first().isRead)
        assertTrue(stored.first().starred)

        // Literal substring check and excludedPackages filter
        assertEquals(1, db.countMatching(HistoryFilter(text = "%")))
        assertEquals(1, db.countMatching(HistoryFilter(text = "match_check")))
        assertEquals(0, db.countMatching(HistoryFilter(text = "matchXcheck")))

        val (secPage, secTotal) = db.queryAndCount(
            HistoryFilter(excludedPackages = setOf("com.hidden"), signalKind = SignalKind.SECURITY),
            limit = 1,
        )
        assertEquals(listOf("k-1"), secPage.map { it.key })
        assertEquals(1, secTotal)

        val (msgPage, msgTotal) = db.queryAndCount(
            HistoryFilter(excludedPackages = setOf("com.hidden"), signalKind = SignalKind.MESSAGE),
        )
        assertEquals(listOf("k-3"), msgPage.map { it.key })
        assertEquals(1, msgTotal)
    }

    @Test
    fun `vault db migrates legacy plaintext rows, marks all read, and enforces maxStored cap`() {
        // Insert a legacy unencrypted row directly via SQL
        db.writableDatabase.insertOrThrow(
            "notifications",
            null,
            ContentValues().apply {
                put("sbn_key", "legacy-1")
                put("package_name", "com.legacy")
                put("app_label", "Legacy")
                put("title", "Legacy secret")
                put("body", "Plaintext body")
                put("posted_at", 1_700_000_000_000L)
                put("is_read", 0)
            },
        )
        db.migratePlaintextToEncrypted()
        db.markAllRead()
        // Wait for writeExecutor to flush
        db.sweep(retentionDays = 0, maxStored = 0, now = System.currentTimeMillis())

        db.readableDatabase.rawQuery(
            "SELECT title, is_read FROM notifications WHERE sbn_key = ?",
            arrayOf("legacy-1"),
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.getString(0).startsWith("enc:v1:"))
            assertEquals(1, c.getInt(1))
        }
        assertEquals(1, db.query(HistoryFilter(text = "Plaintext body")).size)

        val base = 1_700_000_001_000L
        repeat(5) { idx ->
            db.saveSync(record(key = "cap-$idx", postedAt = base + idx * 1000L))
        }
        val removed = db.sweep(retentionDays = 0, maxStored = 2, now = base + 10_000L)
        assertEquals(4, removed)
        assertEquals(2, db.countAll())
    }

    @Test
    fun `analytics queries exclude hidden packages and lockout state persists`() {
        val now = System.currentTimeMillis()
        db.saveSync(record(key = "vis-1", pkg = "com.visible", appLabel = "Visible", postedAt = now - 1_000L))
        db.saveSync(record(key = "hid-1", pkg = "com.hidden", appLabel = "Hidden", postedAt = now - 500L))
        val excluded = setOf("com.hidden")

        assertEquals(1, db.distinctAppCount(now - 60_000L, excluded))
        assertEquals(1, db.countBetween(now - 60_000L, now, excluded))
        assertEquals(listOf("com.visible"), db.topApps(now - 60_000L, excludedPackages = excluded).map { it.packageName })
        assertEquals(1, db.hourlyHistogram(now - 60_000L, excluded).sum())
        assertEquals(1, db.dailyCounts(now - 60_000L, now, excluded).sumOf { it.second })

        // Records newer than `until` are excluded across all analytics aggregates
        assertEquals(0, db.distinctAppCount(now - 60_000L, excluded, until = now - 5_000L))
        assertTrue(db.topApps(now - 60_000L, excludedPackages = excluded, until = now - 5_000L).isEmpty())
        assertEquals(0, db.hourlyHistogram(now - 60_000L, excluded, until = now - 5_000L).sum())

        settings.lockFailedAttempts = 5
        settings.lockoutUntilMillis = now + 30_000L
        assertEquals(5, settings.lockFailedAttempts)
        assertTrue(settings.lockoutUntilMillis > now)
        settings.lockFailedAttempts = 0
        settings.lockoutUntilMillis = 0L

        val scamRec = record(
            key = "scam-1",
            pkg = "com.sms",
            title = "Account suspended",
            body = "Verify within 24 hours at http://198.51.100.2/login",
            sender = "+15550199",
            postedAt = now,
        )
        db.saveSync(scamRec)
        val flagged = db.query(HistoryFilter(onlyFlagged = true))
        assertEquals(listOf("scam-1"), flagged.map { it.key })

        val trustKey = com.notifvault.app.util.NotificationClassifier.trustKeyFor(scamRec)
        val afterTrust = db.query(HistoryFilter(onlyFlagged = true, trustedSenders = setOf(trustKey)))
        assertTrue(afterTrust.isEmpty())
    }

    @Test
    fun `revoked recovery preserves original message, keeps first timestamp, and excludes hidden apps`() {
        val now = System.currentTimeMillis()
        db.saveSync(
            record(
                key = "msg-1",
                pkg = "com.chat",
                sender = "Alice",
                title = "Alice",
                body = "Meet me at the pier",
                postedAt = now - 10_000L,
            ),
        )
        // App overwrites the notification with a deletion placeholder
        db.saveSync(
            record(
                key = "msg-1",
                pkg = "com.chat",
                sender = "Alice",
                title = "Alice",
                body = "This message was deleted",
                postedAt = now - 5_000L,
            ),
        )

        val afterPlaceholder = db.query(HistoryFilter(onlyRevoked = true))
        assertEquals(1, afterPlaceholder.size)
        val recovered = afterPlaceholder.first()
        assertEquals("Meet me at the pier", recovered.body)
        assertTrue(recovered.wasRevoked)
        val firstRevokedAt = recovered.revokedAt
        assertTrue(firstRevokedAt != null)

        // Subsequent app-cancel event keeps the original revokedAt timestamp and unread state
        db.markRevokedForKey("msg-1", now + 60_000L)
        db.sweep(retentionDays = 0, maxStored = 0, now = now + 60_000L)
        val afterCancel = db.query(HistoryFilter(onlyRevoked = true)).first()
        assertEquals(firstRevokedAt, afterCancel.revokedAt)
        assertFalse(afterCancel.isRead)

        // Hidden app revoked notification is excluded from revokedCount
        db.saveSync(record(key = "hid-msg", pkg = "com.hidden", body = "Secret", postedAt = now))
        db.markRevokedForKey("hid-msg", now)
        db.sweep(retentionDays = 0, maxStored = 0, now = now + 1_000L)
        assertEquals(1, db.revokedCount(excludedPackages = setOf("com.hidden")))
        assertEquals(2, db.revokedCount(excludedPackages = emptySet()))

        // Missing key does not bump revision
        val revBefore = db.revision.value
        db.markRevokedForKey("does-not-exist", now)
        assertEquals(revBefore, db.revision.value)

        // Normal sentence containing "message deleted" must NOT trigger deletion recovery
        db.saveSync(
            record(
                key = "chat-2",
                pkg = "com.chat",
                body = "Original text",
                postedAt = now - 20_000L,
            ).copy(subText = "Inbox", actions = "Reply, Mute"),
        )
        db.saveSync(
            record(
                key = "chat-2",
                pkg = "com.chat",
                body = "Wait, my message deleted itself in the draft",
                postedAt = now - 10_000L,
            ),
        )
        val notRevoked = db.query(HistoryFilter(text = "draft")).first()
        assertFalse(notRevoked.wasRevoked)

        // Anchored placeholder with sender prefix DOES recover text + original metadata
        db.saveSync(
            record(
                key = "chat-3",
                pkg = "com.chat",
                body = "Meet outside at 9",
                postedAt = now - 30_000L,
            ).copy(subText = "Main group", actions = "Reply"),
        )
        db.saveSync(
            record(
                key = "chat-3",
                pkg = "com.chat",
                body = "Alice: This message was deleted.",
                postedAt = now - 1_000L,
            ).copy(subText = null, actions = ""),
        )
        val kept = db.query(HistoryFilter(text = "outside at 9")).first()
        assertTrue(kept.wasRevoked)
        assertEquals("Main group", kept.subText)
        assertEquals("Reply", kept.actions)
        assertEquals(now - 30_000L, kept.postedAt)
    }

    @Test
    fun `vault db encrypts private notes, preserves them on repost, searches them, and clears them`() {
        val now = System.currentTimeMillis()
        db.saveSync(record(key = "note-1", title = "Order update", body = "Shipped", postedAt = now))
        val inserted = db.query(HistoryFilter(text = "Shipped")).first()

        db.setNote(inserted.id, "Invoice #7741 paid")
        db.sweep(retentionDays = 0, maxStored = 0, now = now + 1_000L)

        // Raw SQLite note column must be encrypted ciphertext, never plaintext
        db.readableDatabase.rawQuery(
            "SELECT note FROM notifications WHERE id = ?",
            arrayOf(inserted.id.toString()),
        ).use { c ->
            assertTrue(c.moveToFirst())
            val raw = c.getString(0)
            assertTrue(raw.startsWith("enc:v1:"))
            assertFalse(raw.contains("7741"))
        }

        // Private note must be searchable offline
        val found = db.query(HistoryFilter(text = "7741"))
        assertEquals(1, found.size)
        assertEquals("Invoice #7741 paid", found.first().note)

        // Re-posting the notification must preserve the user's private note
        db.saveSync(
            record(key = "note-1", title = "Order update", body = "Delivered", postedAt = now + 5_000L),
        )
        val afterUpdate = db.recordById(inserted.id)!!
        assertEquals("Delivered", afterUpdate.body)
        assertEquals("Invoice #7741 paid", afterUpdate.note)

        // Clearing note stores NULL
        db.setNote(inserted.id, "   ")
        db.sweep(retentionDays = 0, maxStored = 0, now = now + 6_000L)
        assertEquals(null, db.recordById(inserted.id)?.note)
    }

    @Test
    fun `vault db supports structured filters app, sender, entity presence, notes, and multi-word search`() {
        val now = System.currentTimeMillis()
        db.saveSync(
            record(
                key = "sf-1",
                pkg = "com.whatsapp",
                appLabel = "WhatsApp",
                title = "Delivery",
                body = "Parcel arriving today. Call +15551234567 or visit https://example.org/track",
                sender = "Courier Bot",
                postedAt = now,
            ).copy(note = "Leave at gate"),
        )
        db.saveSync(
            record(
                key = "sf-2",
                pkg = "com.gmail",
                appLabel = "Gmail",
                title = "Invoice",
                body = "Email billing@acme.io for receipt #884",
                sender = "Acme Billing",
                postedAt = now - 1_000L,
            ),
        )

        assertEquals(listOf("sf-1"), db.query(HistoryFilter(appQuery = "whatsapp")).map { it.key })
        assertEquals(listOf("sf-2"), db.query(HistoryFilter(senderQuery = "acme")).map { it.key })
        assertEquals(listOf("sf-1"), db.query(HistoryFilter(hasLink = true)).map { it.key })
        assertEquals(listOf("sf-1"), db.query(HistoryFilter(hasPhone = true)).map { it.key })
        assertEquals(listOf("sf-2"), db.query(HistoryFilter(hasEmail = true)).map { it.key })
        assertEquals(listOf("sf-1"), db.query(HistoryFilter(hasNote = true)).map { it.key })
        assertEquals(listOf("sf-1"), db.query(HistoryFilter(text = "parcel gate")).map { it.key })
    }
}
