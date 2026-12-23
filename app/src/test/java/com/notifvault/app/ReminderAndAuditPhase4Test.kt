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

    @Test
    fun auditRegressionFixesWork() {
        // 1. Atomic sweep returns removed reminder IDs + recordExists + batched label query
        val now = 1_000_000_000L
        db.saveSync(sample("old", postedAt = now - 40L * 24 * 60 * 60 * 1000L, remindAt = now + 10_000L))
        db.saveSync(sample("keep", postedAt = now - 1_000L, remindAt = now + 20_000L))
        val oldId = db.query(HistoryFilter()).first { it.key == "old" }.id
        val keepId = db.query(HistoryFilter()).first { it.key == "keep" }.id

        assertTrue(db.recordExists(oldId))
        val batched = db.futureReminderSchedulesWithLabel(now)
        assertEquals(2, batched.size)
        assertTrue(batched.all { it.second == "Chat" })

        val removedIds = db.sweepAndRemovedReminderIds(retentionDays = 30, maxStored = 0, now = now)
        assertEquals(listOf(oldId), removedIds)
        assertFalse(db.recordExists(oldId))
        assertTrue(db.recordExists(keepId))

        // 2. Decrypt failures increment counter cleanly
        val beforeFailures = crypto.decryptFailureCount()
        assertEquals("", crypto.decrypt("enc:v1:not-valid-base64!!!"))
        assertEquals(beforeFailures + 1, crypto.decryptFailureCount())

        // 3. Homoglyph heuristic ignores technical units but catches mixed-script spoofing
        val techAlert = sample("tech").copy(title = "Build latency", body = "Median 10μs, resistance 50Ω, delta Δt")
        assertFalse(com.notifvault.app.util.NotificationClassifier.assessRisk(techAlert).isFlagged)
        val spoofAlert = sample("spoof").copy(title = "pаypal alert", body = "Check your account")
        assertTrue(com.notifvault.app.util.NotificationClassifier.assessRisk(spoofAlert).isFlagged)

        // 4. Exporter includes sub_text and remind_at in CSV & JSON
        val exportRecord = sample("exp", remindAt = now + 60_000L).copy(subText = "Inbox")
        val csv = com.notifvault.app.util.Exporter.render(listOf(exportRecord), com.notifvault.app.util.Exporter.Format.CSV)
        assertTrue(csv.contains("sub_text") && csv.contains("remind_at") && csv.contains("Inbox"))
        val json = com.notifvault.app.util.Exporter.render(listOf(exportRecord), com.notifvault.app.util.Exporter.Format.JSON)
        assertTrue(json.contains("\"sub_text\": \"Inbox\"") && json.contains("\"remind_at\": \""))

        // 5. LocalAssistant understands reminder queries
        val pre = com.notifvault.app.util.LocalAssistant.preFilterFor("my reminders")
        assertTrue(pre.hasReminder)
        val answer = com.notifvault.app.util.LocalAssistant.answer(
            "my reminders",
            listOf(sample("plain"), exportRecord),
        )
        assertEquals(1, answer.matches.size)
        assertEquals("exp", answer.matches.first().key)
        assertEquals(true, answer.suggestedFilter?.hasReminder)
    }

    @Test
    fun resetDecryptFailureCountAndAtomicDeleteAllWork() {
        assertEquals("", crypto.decrypt("enc:v1:not-valid-base64!!!"))
        assertTrue(db.decryptFailureCount() > 0)
        db.resetDecryptFailureCount()
        assertEquals(0, db.decryptFailureCount())

        val now = 2_000_000_000L
        db.saveSync(sample("a", postedAt = now, remindAt = now + 10_000L))
        db.saveSync(sample("b", postedAt = now + 1_000L, remindAt = null))
        db.saveSync(sample("c", postedAt = now + 2_000L, remindAt = now + 20_000L))
        val expectedIds = db.allReminderIds().toSet()
        assertEquals(2, expectedIds.size)

        val removedIds = db.deleteAllAndRemovedReminderIds().toSet()
        assertEquals(expectedIds, removedIds)
        assertEquals(0, db.countAll())
        assertTrue(db.allReminderIds().isEmpty())
    }

    @Test
    fun localAssistantForwardsHasReminderOnCompoundQueriesAndScopesDueToday() {
        val zone = ZoneId.of("UTC")
        val now = LocalDateTime.of(2026, 12, 22, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val yesterday = LocalDateTime.of(2026, 12, 21, 18, 0).atZone(zone).toInstant().toEpochMilli()
        val laterToday = LocalDateTime.of(2026, 12, 22, 19, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrow = LocalDateTime.of(2026, 12, 23, 9, 0).atZone(zone).toInstant().toEpochMilli()

        val compoundQueries = listOf(
            "reminded OTPs",
            "flagged reminders",
            "finance reminders",
            "order reminders",
            "promo reminders",
            "recovered reminders",
        )
        compoundQueries.forEach { query ->
            val result = com.notifvault.app.util.LocalAssistant.answer(query, emptyList(), now = now, zone = zone)
            assertEquals("Expected hasReminder=true for '$query'", true, result.suggestedFilter?.hasReminder)
        }

        // Pure reminder query with "today" should not pre-filter by postedAt
        val pre = com.notifvault.app.util.LocalAssistant.preFilterFor("reminders today", now = now, zone = zone)
        assertTrue(pre.hasReminder)
        assertNull(pre.from)
        assertNull(pre.to)

        // Alert posted yesterday but due later today MUST match "reminders today"; tomorrow MUST NOT
        val dueLaterToday = sample("today", postedAt = yesterday, remindAt = laterToday)
        val dueTomorrow = sample("tomorrow", postedAt = now, remindAt = tomorrow)
        val todayAnswer = com.notifvault.app.util.LocalAssistant.answer(
            "reminders today",
            listOf(dueLaterToday, dueTomorrow),
            now = now,
            zone = zone,
        )
        assertEquals(listOf("today"), todayAnswer.matches.map { it.key })
        assertEquals(true, todayAnswer.suggestedFilter?.hasReminder)
        assertNull(todayAnswer.suggestedFilter?.from)
        assertNull(todayAnswer.suggestedFilter?.to)
    }

    @Test
    fun reminderReceiverIgnoresMissingRecord() {
        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        val shadowNm = org.robolectric.Shadows.shadowOf(nm)
        org.robolectric.Shadows.shadowOf(context as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(ReminderScheduler.hasNotificationPermission(context))

        val receiver = com.notifvault.app.service.ReminderReceiver()
        val intent = android.content.Intent(ReminderScheduler.ACTION_FIRE_REMINDER).apply {
            putExtra(ReminderScheduler.EXTRA_RECORD_ID, 999_999L)
            putExtra(ReminderScheduler.EXTRA_APP_LABEL, "Chat")
        }
        receiver.onReceive(context, intent)
        // Brief pause for background coroutine to finish check
        Thread.sleep(150)
        assertTrue(shadowNm.allNotifications.isEmpty())
    }
}
