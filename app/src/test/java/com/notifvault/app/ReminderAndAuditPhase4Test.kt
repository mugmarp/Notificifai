package com.notifvault.app

import android.content.ContentValues
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.data.VaultDb
import com.notifvault.app.service.ReminderScheduler
import com.notifvault.app.util.SearchQueryParser
import com.notifvault.app.util.VaultCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderAndAuditPhase4Test {

    private lateinit var context: Context
    private lateinit var crypto: VaultCrypto
    private lateinit var db: VaultDb

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        crypto = VaultCrypto { key }
        db = VaultDb.createForTest(context, crypto, dbName = null)
    }

    private fun sample(
        key: String,
        postedAt: Long = 1_000L,
        note: String? = null,
        remindAt: Long? = null,
    ) = NotificationRecord(
        key = key,
        packageName = "com.example.chat",
        appLabel = "Chat",
        title = "Follow up $key",
        body = "Remember to reply",
        postedAt = postedAt,
        note = note,
        remindAt = remindAt,
    )

    @Test
    fun reminderLifecycleQueriesAndHasReminderFilterWork() {
        val now = 10_000L
        db.saveSync(sample("r1", postedAt = 1_000L))
        db.saveSync(sample("r2", postedAt = 2_000L, remindAt = now - 500L)) // overdue
        db.saveSync(sample("r3", postedAt = 3_000L, remindAt = now + 5_000L)) // upcoming

        val r1Id = db.query(HistoryFilter()).first { it.key == "r1" }.id
        assertTrue(db.setReminderSync(r1Id, now + 2_000L))

        assertEquals(3, db.reminderCount())
        val all = db.allReminders()
        assertEquals(listOf("r2", "r1", "r3"), all.map { it.key })

        val future = db.futureReminderSchedules(now)
        assertEquals(2, future.size)
        assertFalse(future.any { it.second <= now })

        val filtered = db.query(HistoryFilter(hasReminder = true))
        assertEquals(3, filtered.size)

        // Reposting under the same key must preserve existing reminder
        db.saveSync(sample("r1", postedAt = 4_000L))
        assertEquals(now + 2_000L, db.recordById(r1Id)?.remindAt)

        // Clearing reminder removes it from queries
        assertTrue(db.setReminderSync(r1Id, null))
        assertNull(db.recordById(r1Id)?.remindAt)
        assertEquals(2, db.reminderCount())
        assertEquals(2, db.allReminderIds().size)
    }

    @Test
    fun migratePlaintextToEncryptedAlsoEncryptsLegacyNoteColumn() {
        db.saveSync(sample("n1", note = "initial"))
        val id = db.query(HistoryFilter()).first().id

        // Simulate a legacy plaintext note written directly into SQLite
        db.writableDatabase.update(
            "notifications",
            ContentValues().apply { put("note", "plaintext secret note") },
            "id = ?",
            arrayOf(id.toString()),
        )
        assertTrue(db.migratePlaintextToEncryptedSync())

        db.readableDatabase.rawQuery(
            "SELECT note FROM notifications WHERE id = ?",
            arrayOf(id.toString()),
        ).use { c ->
            assertTrue(c.moveToFirst())
            val raw = c.getString(0)
            assertTrue("Expected encrypted note, got $raw", crypto.isEncrypted(raw))
        }
        assertEquals("plaintext secret note", db.recordById(id)?.note)
    }

    @Test
    fun reminderPresetsAreAlwaysStrictlyInTheFuture() {
        val zone = ZoneId.of("UTC")
        val morning = LocalDateTime.of(2026, 12, 22, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val morningPresets = ReminderScheduler.buildPresets(now = morning, zone = zone)
        assertTrue(morningPresets.any { it.id == "tonight" })
        assertTrue(morningPresets.all { it.triggerAtMillis > morning })

        val lateNight = LocalDateTime.of(2026, 12, 22, 21, 0).atZone(zone).toInstant().toEpochMilli()
        val nightPresets = ReminderScheduler.buildPresets(now = lateNight, zone = zone)
        assertFalse(nightPresets.any { it.id == "tonight" })
        assertTrue(nightPresets.all { it.triggerAtMillis > lateNight })
    }

    @Test
    fun searchParserSupportsReminderTokensChipsAndCaption() {
        val parsed = SearchQueryParser.parse("has:reminder invoice", HistoryFilter())
        assertTrue(parsed.filterPatch.hasReminder)
        assertEquals("invoice", parsed.remainingText)

        val parsedIs = SearchQueryParser.parse("is:reminded", HistoryFilter())
        assertTrue(parsedIs.filterPatch.hasReminder)

        val parsedBool = SearchQueryParser.parse("remind:true", HistoryFilter())
        assertTrue(parsedBool.filterPatch.hasReminder)

        val chips = SearchQueryParser.activeChips(parsed.filterPatch, null)
        assertTrue(chips.any { it.id == "has_reminder" && it.label == "Has: Reminder" })

        val removed = SearchQueryParser.removeChip(parsed.filterPatch, "has_reminder")
        assertFalse(removed.hasReminder)

        val caption = SearchQueryParser.matchingCaption(parsed.filterPatch, null, 2)
        assertTrue(caption.contains("Has reminder"))
        assertTrue("has:reminder" in SearchQueryParser.allSuggestions.map { it.token })
    }
}
