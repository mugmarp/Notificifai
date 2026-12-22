package com.notifvault.app

import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.util.EntityExtractor
import com.notifvault.app.util.NotificationClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityExtractorTest {

    @Test
    fun `extracts urls, phones, and emails while ignoring otp codes and dates`() {
        val text = """
            Your code is 482910 on 2026-12-22 at 13:22.
            Call +256756714988 or +1 (555) 234-5678.
            Email support@example.org or visit https://www.link-trim.com/utoronto-scholarship.
        """.trimIndent()

        val entities = EntityExtractor.extractFromText(text)
        assertEquals(listOf("https://www.link-trim.com/utoronto-scholarship"), entities.urls)
        assertEquals(listOf("support@example.org"), entities.emails)
        assertTrue(entities.phones.contains("+256756714988"))
        assertTrue(entities.phones.contains("+1 (555) 234-5678"))
        assertFalse(entities.phones.any { it.contains("482910") })
        assertFalse(entities.phones.any { it.contains("2026-12-22") })
    }

    @Test
    fun `defangs urls and extracts clean domain`() {
        val url = "https://www.link-trim.com/path/to/item?a=1.2"
        assertEquals("hxxps://www[.]link-trim[.]com/path/to/item?a=1.2", EntityExtractor.defangUrl(url))
        assertEquals("hxxp://198[.]51[.]100[.]2/login", EntityExtractor.defangUrl("http://198.51.100.2/login"))
        assertEquals("link-trim.com", EntityExtractor.extractDomain(url))
        assertEquals("https://bit.ly/abc", EntityExtractor.normalizeUrlForIntent("bit.ly/abc"))
    }

    @Test
    fun `share text defangs flagged links and includes private note`() {
        val rec = NotificationRecord(
            id = 1L,
            key = "k1",
            packageName = "com.example.sms",
            appLabel = "Messages",
            title = "Account suspended",
            body = "Verify within 24 hours at http://198.51.100.2/login",
            sender = "+15550199",
            postedAt = 1_700_000_000_000L,
            note = "Reported as spam ref #44",
        )
        val assessment = NotificationClassifier.assessRisk(rec)
        assertTrue(assessment.isFlagged)

        val shared = EntityExtractor.formatShareText(rec, assessment)
        assertTrue(shared.contains("[Scam Guard Warning: HIGH risk]"))
        assertTrue(shared.contains("hxxp://198[.]51[.]100[.]2/login"))
        assertFalse(shared.contains("http://198.51.100.2/login"))
        assertTrue(shared.contains("Note: Reported as spam ref #44"))
    }

    @Test
    fun `technical details includes key metadata fields`() {
        val rec = NotificationRecord(
            id = 9L,
            key = "0|com.chat|9|null|100",
            packageName = "com.chat",
            appLabel = "Chat",
            title = "Hi",
            body = "Hello",
            channelId = "messages_channel",
            category = "msg",
            groupKey = "grp_1",
            postedAt = 1_700_000_000_000L,
            duringQuietHours = true,
            wasRevoked = true,
            revokedAt = 1_700_000_060_000L,
        )
        val tech = EntityExtractor.formatTechnicalDetails(rec, "com.chat|alice")
        assertTrue(tech.contains("Package: com.chat"))
        assertTrue(tech.contains("Channel: messages_channel"))
        assertTrue(tech.contains("Group key: grp_1"))
        assertTrue(tech.contains("Quiet hours: Yes"))
        assertTrue(tech.contains("Trust key: com.chat|alice"))
    }
}
