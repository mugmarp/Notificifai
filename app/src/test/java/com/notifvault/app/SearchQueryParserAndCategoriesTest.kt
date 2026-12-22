package com.notifvault.app

import android.app.Notification
import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.util.EntityExtractor
import com.notifvault.app.util.NotificationClassifier
import com.notifvault.app.util.SearchQueryParser
import com.notifvault.app.util.SignalKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class SearchQueryParserAndCategoriesTest {

    private val zone = ZoneId.of("UTC")
    private val fixedNow = 1_766_390_400_000L // 2025-12-22T08:00:00Z

    private fun rec(
        title: String = "",
        body: String = "",
        sender: String? = null,
        conversationTitle: String? = null,
        category: String? = null,
    ) = NotificationRecord(
        key = "k",
        packageName = "com.example",
        appLabel = "App",
        title = title,
        body = body,
        sender = sender,
        conversationTitle = conversationTitle,
        category = category,
        postedAt = fixedNow,
    )

    @Test
    fun `classifier detects finance and delivery while keeping otp and chats prioritized`() {
        val bank = rec(title = "Bank", body = "Payment received: $42.50 from Acme")
        val momo = rec(title = "MTN MoMo", body = "You received UGX 50,000 transaction ref 99")
        val order = rec(title = "Shop", body = "Your order #1234 has shipped and is in transit")
        val bankOtp = rec(title = "Bank Alert", body = "Payment verification code is 482910")
        val chatMoney = rec(
            title = "Alex",
            body = "I sent you $20 for lunch",
            sender = "Alex",
            category = Notification.CATEGORY_MESSAGE,
        )
        val promo = rec(
            title = "Flash Sale",
            body = "50% off orders today only",
            category = Notification.CATEGORY_PROMO,
        )

        assertEquals(SignalKind.FINANCE, NotificationClassifier.classify(bank))
        assertEquals(SignalKind.FINANCE, NotificationClassifier.classify(momo))
        assertEquals(SignalKind.DELIVERY, NotificationClassifier.classify(order))
        assertEquals(SignalKind.SECURITY, NotificationClassifier.classify(bankOtp))
        assertEquals(SignalKind.MESSAGE, NotificationClassifier.classify(chatMoney))
        assertEquals(SignalKind.PROMO, NotificationClassifier.classify(promo))
    }

    @Test
    fun `parser converts structured tokens into filter fields and keeps free text`() {
        val parsed = SearchQueryParser.parse(
            input = "category:finance has:link from:\"Chase Bank\" app:chase is:unread date:7d invoice",
            base = HistoryFilter(),
            onlyCompleted = false,
            now = fixedNow,
            zone = zone,
        )

        assertEquals(6, parsed.recognizedCount)
        assertEquals("invoice", parsed.remainingText)
        assertEquals(SignalKind.FINANCE, parsed.filterPatch.signalKind)
        assertTrue(parsed.filterPatch.hasLink)
        assertEquals("Chase Bank", parsed.filterPatch.senderQuery)
        assertEquals("chase", parsed.filterPatch.appQuery)
        assertTrue(parsed.filterPatch.onlyUnread)
        assertTrue(parsed.hasDatePatch)
        assertEquals("Last 7d", parsed.dateLabel)
        assertNotNull(parsed.filterPatch.from)
    }

    @Test
    fun `parser leaves trailing incomplete token during live typing`() {
        val live = SearchQueryParser.parse(
            input = "type:otp has:link",
            base = HistoryFilter(),
            onlyCompleted = true,
            now = fixedNow,
            zone = zone,
        )
        assertEquals(1, live.recognizedCount)
        assertEquals(SignalKind.SECURITY, live.filterPatch.signalKind)
        assertFalse(live.filterPatch.hasLink)
        assertEquals("has:link", live.remainingText)
    }

    @Test
    fun `chips render, remove cleanly, and build honest matching caption`() {
        val f = HistoryFilter(
            signalKind = SignalKind.DELIVERY,
            hasPhone = true,
            hasNote = true,
            from = fixedNow - 86_400_000L,
            to = fixedNow,
            text = "parcel",
        )
        val chips = SearchQueryParser.activeChips(f, "Today")
        assertEquals(listOf("has_phone", "has_note", "date"), chips.map { it.id })

        val removedDate = SearchQueryParser.removeChip(f, "date")
        assertNull(removedDate.from)
        assertNull(removedDate.to)

        val caption = SearchQueryParser.matchingCaption(f, "Today", 3)
        assertTrue(caption.startsWith("Matching: Orders & Delivery"))
        assertTrue(caption.contains("Has phone"))
        assertTrue(caption.contains("Has note"))
        assertTrue(caption.contains("Today"))
        assertTrue(caption.endsWith("3 matches"))
    }

    @Test
    fun `entity extractor urlRiskReasons and phone URI sanitizer work for edge cases`() {
        assertTrue(EntityExtractor.urlRiskReasons("https://bit.ly/test").any { "shortened" in it })
        assertTrue(EntityExtractor.urlRiskReasons("http://example.com").any { "http://" in it })
        assertTrue(EntityExtractor.urlRiskReasons("https://developer.android.com").isEmpty())
        assertEquals("+256756714988", EntityExtractor.sanitizePhoneForUri("+256 756-714-988"))
        assertEquals("15552345678", EntityExtractor.sanitizePhoneForUri("(1) 555 234-5678"))
    }
}
