package com.notifvault.app

import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.data.TrackMode
import com.notifvault.app.util.Exporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ExporterAndModelsTest {

    private fun sampleRecord(
        title: String = "New message",
        body: String = "Hello \"world\"\nLine 2\\path\t!",
        sender: String? = "Alice",
        appLabel: String = "Chat",
    ) = NotificationRecord(
        id = 1L,
        key = "0|com.example.chat|1|null|100",
        packageName = "com.example.chat",
        appLabel = appLabel,
        title = title,
        body = body,
        sender = sender,
        postedAt = 1_700_000_000_000L,
        isRead = false,
        starred = true,
        wasRevoked = true,
        revokedAt = 1_700_000_050_000L,
        note = "Call back Monday",
    )

    @Test
    fun `csv export escapes quotes and newlines cleanly`() {
        val csv = Exporter.render(listOf(sampleRecord()), Exporter.Format.CSV)
        val lines = csv.lines()
        assertTrue(lines.first().startsWith("timestamp,app,package,title,sender"))
        assertTrue(csv.contains("\"Hello \"\"world\"\"\nLine 2\\path\t!\""))
        assertTrue(lines.first().endsWith(",note"))
        assertTrue(csv.contains("\"Call back Monday\""))
    }

    @Test
    fun `csv export neutralizes spreadsheet formula prefixes`() {
        val payloads = listOf(
            "=cmd|'/C calc'!A0",
            "+SUM(A1:A2)",
            "-1+2",
            "@HYPERLINK(\"http://evil.test\")",
            "\t=1+1",
            "\r=2+2",
        )
        val records = payloads.map { sampleRecord(title = it, body = "ok", sender = null) }
        val csv = Exporter.render(records, Exporter.Format.CSV)
        assertTrue(csv.contains("\"'=cmd|'/C calc'!A0\""))
        assertTrue(csv.contains("\"'+SUM(A1:A2)\""))
        assertTrue(csv.contains("\"'-1+2\""))
        assertTrue(csv.contains("\"'@HYPERLINK(\"\"http://evil.test\"\")\""))
        assertTrue(csv.contains("\"'\t=1+1\""))
        assertTrue(csv.contains("\"'\r=2+2\""))
    }

    @Test
    fun `json export escapes special characters and streams utf8`() {
        val out = ByteArrayOutputStream()
        Exporter.writeTo(listOf(sampleRecord()), Exporter.Format.JSON, out)
        val json = out.toString(Charsets.UTF_8.name())
        assertTrue(json.contains("\"count\": 1"))
        assertTrue(json.contains("\"generator\": \"Noticifai\""))
        assertTrue(json.contains("\"body\": \"Hello \\\"world\\\"\\nLine 2\\\\path\\t!\""))
        assertTrue(json.contains("\"starred\": true"))
        assertTrue(json.contains("\"was_revoked\": true"))
        assertTrue(json.contains("\"revoked_at\":"))
        assertTrue(json.contains("\"note\": \"Call back Monday\""))
        assertTrue(Exporter.fileName(Exporter.Format.CSV).startsWith("noticifai-"))
    }

    @Test
    fun `history filter isActive ignores internal excludedPackages`() {
        val defaultFilter = HistoryFilter(excludedPackages = setOf("com.noisy.app"))
        assertFalse(defaultFilter.isActive)
        assertTrue(defaultFilter.copy(text = "otp").isActive)
        assertTrue(defaultFilter.copy(onlyUnread = true).isActive)
        assertTrue(defaultFilter.copy(onlyRevoked = true).isActive)
    }

    @Test
    fun `track mode falls back to always for unknown values`() {
        assertEquals(TrackMode.NEVER, TrackMode.fromName("NEVER"))
        assertEquals(TrackMode.UNREAD_ONLY, TrackMode.fromName("UNREAD_ONLY"))
        assertEquals(TrackMode.ALWAYS, TrackMode.fromName("UNKNOWN_VALUE"))
        assertEquals(TrackMode.ALWAYS, TrackMode.fromName(null))
    }

    @Test
    fun `formatOtpSpaced groups six and eight digit codes cleanly`() {
        assertEquals("4829", com.notifvault.app.ui.theme.formatOtpSpaced("4829"))
        assertEquals("482 910", com.notifvault.app.ui.theme.formatOtpSpaced("482910"))
        assertEquals("4829 1034", com.notifvault.app.ui.theme.formatOtpSpaced("48291034"))
    }
}
