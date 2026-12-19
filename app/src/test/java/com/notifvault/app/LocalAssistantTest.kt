package com.notifvault.app

import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.util.LocalAssistant
import com.notifvault.app.util.NotificationClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LocalAssistantTest {

    private val zone = ZoneId.of("UTC")
    private val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
    private val now = todayStart + 14 * 3_600_000L // 14:00 today UTC

    private fun rec(
        id: Long,
        pkg: String = "com.example.app",
        appLabel: String = "Example",
        title: String = "Title",
        body: String = "Body",
        sender: String? = null,
        postedAt: Long = now - 60_000L,
        isRead: Boolean = false,
        starred: Boolean = false,
        wasRevoked: Boolean = false,
        revokedAt: Long? = null,
    ) = NotificationRecord(
        id = id,
        key = "k-$id",
        packageName = pkg,
        appLabel = appLabel,
        title = title,
        body = body,
        sender = sender,
        postedAt = postedAt,
        isRead = isRead,
        starred = starred,
        wasRevoked = wasRevoked,
        revokedAt = revokedAt,
    )

    @Test
    fun `extracts latest otp codes and suggests security filter`() {
        val records = listOf(
            rec(1, appLabel = "Bank", title = "Login", body = "Your OTP is 482910", postedAt = now - 120_000L),
            rec(2, appLabel = "Mail", title = "Verify", body = "Use code 991122 to sign in", postedAt = now - 30_000L),
            rec(3, appLabel = "Chat", sender = "Sam", body = "See you at 6", postedAt = now - 10_000L),
        )
        val answer = LocalAssistant.answer("latest OTPs", records, now = now, zone = zone)
        assertTrue(answer.headline.contains("2 OTP codes"))
        assertEquals(listOf("991122", "482910"), answer.otps.map { it.code })
        assertNotNull(answer.suggestedFilter?.signalKind)
    }

    @Test
    fun `finds deleted and recovered messages`() {
        val records = listOf(
            rec(1, appLabel = "Chat", sender = "Alice", body = "Secret note", wasRevoked = true, revokedAt = now - 5_000L),
            rec(2, appLabel = "Chat", sender = "Bob", body = "Still here", wasRevoked = false),
        )
        val answer = LocalAssistant.answer("Show deleted messages", records, now = now, zone = zone)
        assertTrue(answer.headline.contains("1 recovered alert"))
        assertEquals(listOf(1L), answer.matches.map { it.id })
        assertTrue(answer.suggestedFilter?.onlyRevoked == true)
    }

    @Test
    fun `flagged query honors trustedSenders allowlist`() {
        val scam = rec(
            id = 1,
            pkg = "com.sms",
            sender = "+15550199",
            title = "Account suspended",
            body = "Verify within 24 hours at http://198.51.100.5/login",
        )
        val unflagged = LocalAssistant.answer("flagged alerts", listOf(scam), now = now, zone = zone)
        assertEquals(listOf(1L), unflagged.matches.map { it.id })

        val trustKey = NotificationClassifier.trustKeyFor(scam)
        val trusted = LocalAssistant.answer(
            "flagged alerts",
            listOf(scam),
            trustedSenders = setOf(trustKey),
            now = now,
            zone = zone,
        )
        assertTrue(trusted.matches.isEmpty())
        assertTrue(trusted.headline.startsWith("All clear"))
    }

    @Test
    fun `unread today scopes to local midnight window`() {
        val yesterday = todayStart - 3_600_000L
        val records = listOf(
            rec(1, body = "Unread today", postedAt = now - 30_000L, isRead = false),
            rec(2, body = "Read today", postedAt = now - 20_000L, isRead = true),
            rec(3, body = "Unread yesterday", postedAt = yesterday, isRead = false),
        )
        val answer = LocalAssistant.answer("unread today", records, now = now, zone = zone)
        assertEquals(listOf(1L), answer.matches.map { it.id })
        assertEquals("Today", answer.dateLabel)
        assertTrue(answer.suggestedFilter?.onlyUnread == true)
    }

    @Test
    fun `loudest apps summary aggregates counts and peak hour`() {
        val records = listOf(
            rec(1, pkg = "com.chat", appLabel = "Chat", postedAt = now - 10_000L),
            rec(2, pkg = "com.chat", appLabel = "Chat", postedAt = now - 20_000L),
            rec(3, pkg = "com.mail", appLabel = "Mail", postedAt = now - 30_000L),
        )
        val answer = LocalAssistant.answer("loudest apps this week", records, now = now, zone = zone)
        assertTrue(answer.headline.contains("3 notifications"))
        assertTrue(answer.detail.contains("Chat (2)"))
        assertTrue(answer.detail.contains("Peak hour was 13:00"))
        assertEquals(setOf("com.chat"), answer.suggestedFilter?.packages)
    }

    @Test
    fun `keyword fallback strips stop words and matches searchable text`() {
        val records = listOf(
            rec(1, appLabel = "Bank", title = "Invoice #42", body = "Payment received from Acme"),
            rec(2, appLabel = "News", title = "Headline", body = "Weather update"),
        )
        val answer = LocalAssistant.answer("show me messages from Acme", records, now = now, zone = zone)
        assertEquals(listOf(1L), answer.matches.map { it.id })
        assertEquals("acme", answer.suggestedFilter?.text)
    }

    @Test
    fun `time window anchors to provided now instead of system clock`() {
        val anchor = java.time.LocalDate.of(2024, 5, 10)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli() + 12 * 3_600_000L
        val records = listOf(
            rec(1, body = "Historical today", postedAt = anchor - 60_000L, isRead = false),
            rec(2, body = "Historical yesterday", postedAt = anchor - 20 * 3_600_000L, isRead = false),
        )
        val answerToday = LocalAssistant.answer("unread today", records, now = anchor, zone = zone)
        assertEquals(listOf(1L), answerToday.matches.map { it.id })
        val answerYesterday = LocalAssistant.answer("unread yesterday", records, now = anchor, zone = zone)
        assertEquals(listOf(2L), answerYesterday.matches.map { it.id })
    }

    @Test
    fun `preFilterFor pushes boolean flags, hidden packages, and time bounds`() {
        val hidden = setOf("com.hidden.app")
        val dayMs = 24L * 60L * 60L * 1000L

        val revoked = LocalAssistant.preFilterFor("deleted messages today", hidden, now = now, zone = zone)
        assertTrue(revoked.onlyRevoked)
        assertEquals(hidden, revoked.excludedPackages)
        assertEquals(todayStart, revoked.from)
        assertEquals(now, revoked.to)

        val unread = LocalAssistant.preFilterFor("unread last 7 days", hidden, now = now, zone = zone)
        assertTrue(unread.onlyUnread)
        assertEquals(now - 7L * dayMs, unread.from)
        assertEquals(now, unread.to)

        val starred = LocalAssistant.preFilterFor("starred", hidden, now = now, zone = zone)
        assertTrue(starred.onlyStarred)
        assertEquals(null, starred.from)
        assertEquals(null, starred.to)

        val otp = LocalAssistant.preFilterFor("latest OTPs today", hidden, now = now, zone = zone)
        assertEquals(false, otp.onlyRevoked)
        assertEquals(false, otp.onlyUnread)
        assertEquals(false, otp.onlyStarred)
        assertEquals(todayStart, otp.from)
        assertEquals(now, otp.to)
        assertEquals(hidden, otp.excludedPackages)

        val unreadOtp = LocalAssistant.preFilterFor("unread OTPs today", hidden, now = now, zone = zone)
        assertTrue(unreadOtp.onlyUnread)
        assertEquals(todayStart, unreadOtp.from)
        assertEquals(now, unreadOtp.to)

        val starredRevoked = LocalAssistant.preFilterFor("starred recovered last 90 days", hidden, now = now, zone = zone)
        assertTrue(starredRevoked.onlyStarred)
        assertTrue(starredRevoked.onlyRevoked)
        assertEquals(now - 90L * dayMs, starredRevoked.from)
        assertEquals(now, starredRevoked.to)

        val allTime = LocalAssistant.preFilterFor("all time recovered", hidden, now = now, zone = zone)
        assertTrue(allTime.onlyRevoked)
        assertEquals(null, allTime.from)
        assertEquals(null, allTime.to)
    }

    @Test
    fun `combines overlapping intents cleanly`() {
        val records = listOf(
            rec(1, appLabel = "Bank", body = "Your OTP is 111222", isRead = false, postedAt = now - 10_000L),
            rec(2, appLabel = "Bank", body = "Your OTP is 333444", isRead = true, postedAt = now - 5_000L),
            rec(
                3,
                pkg = "com.sms",
                sender = "+15550199",
                title = "Account suspended",
                body = "Verify within 24 hours at http://198.51.100.5/login",
                starred = true,
                postedAt = now - 20_000L,
            ),
            rec(
                4,
                pkg = "com.sms",
                sender = "+15550188",
                title = "Account suspended",
                body = "Verify within 24 hours at http://198.51.100.9/login",
                starred = false,
                postedAt = now - 15_000L,
            ),
        )

        val unreadOtp = LocalAssistant.answer("unread OTPs", records, now = now, zone = zone)
        assertEquals(listOf("111222"), unreadOtp.otps.map { it.code })
        assertTrue(unreadOtp.headline.contains("1 unread OTP code"))
        assertTrue(unreadOtp.suggestedFilter?.onlyUnread == true)
        assertEquals(com.notifvault.app.util.SignalKind.SECURITY, unreadOtp.suggestedFilter?.signalKind)

        val starredFlagged = LocalAssistant.answer("starred flagged", records, now = now, zone = zone)
        assertEquals(listOf(3L), starredFlagged.matches.map { it.id })
        assertTrue(starredFlagged.suggestedFilter?.onlyStarred == true)
        assertTrue(starredFlagged.suggestedFilter?.onlyFlagged == true)
    }

    @Test
    fun `supports last 90 days and all time windows`() {
        val dayMs = 24L * 60L * 60L * 1000L
        val records = listOf(
            rec(1, body = "Recent", wasRevoked = true, postedAt = now - 10L * dayMs),
            rec(2, body = "Very old", wasRevoked = true, postedAt = now - 120L * dayMs),
        )
        val quarter = LocalAssistant.answer("recovered last 90 days", records, now = now, zone = zone)
        assertEquals(listOf(1L), quarter.matches.map { it.id })
        assertEquals("Last 90d", quarter.dateLabel)

        val allTime = LocalAssistant.answer("recovered all time", records, now = now, zone = zone)
        assertEquals(listOf(1L, 2L), allTime.matches.map { it.id })
        assertEquals(null, allTime.dateLabel)
    }
}
