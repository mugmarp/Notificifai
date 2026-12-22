package com.notifvault.app

import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.util.EntityExtractor
import com.notifvault.app.util.NotificationClassifier
import com.notifvault.app.util.SearchQueryParser
import com.notifvault.app.util.VaultArtifactsAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultArtifactsAndAuditTest {

    private fun rec(
        id: Long,
        postedAt: Long,
        title: String = "Alert $id",
        body: String = "",
        sender: String? = null,
        pkg: String = "com.example.app",
        appLabel: String = "App",
    ) = NotificationRecord(
        id = id,
        key = "key-$id",
        packageName = pkg,
        appLabel = appLabel,
        title = title,
        body = body,
        sender = sender,
        postedAt = postedAt,
    )

    @Test
    fun accumulatorGroupsDomainsAndSortsRiskyFirst() {
        val acc = VaultArtifactsAccumulator()
        // Older suspicious link
        acc.accept(
            rec(
                id = 1L,
                postedAt = 1_000L,
                title = "Urgent account suspended",
                body = "Verify immediately at https://bit.ly/phish123",
                sender = "Unknown",
            ),
        )
        // Newer safe links on the same normalized domain
        acc.accept(
            rec(
                id = 2L,
                postedAt = 2_000L,
                body = "Docs: https://www.example.org/guide",
                sender = "Alice",
            ),
        )
        acc.accept(
            rec(
                id = 3L,
                postedAt = 3_000L,
                body = "Release: https://EXAMPLE.ORG/notes",
                sender = "Bob",
            ),
        )

        val state = acc.build()
        assertTrue(state.isLoaded)
        assertEquals(3, state.totalLinks)
        assertEquals(2, state.uniqueDomains)
        assertEquals(1, state.flaggedLinks)

        // Risky domain must sort ahead of newer safe domain
        assertEquals("bit.ly", state.domainGroups[0].domain)
        assertTrue(state.domainGroups[0].hasRisky)
        assertEquals(1, state.domainGroups[0].riskyCount)

        val safeGroup = state.domainGroups[1]
        assertEquals("example.org", safeGroup.domain)
        assertFalse(safeGroup.hasRisky)
        assertEquals(2, safeGroup.occurrences.size)
        assertEquals(3_000L, safeGroup.latestAt)
        assertEquals(3L, safeGroup.occurrences.first().recordId)
    }

    @Test
    fun accumulatorRespectsTrustedSendersWhileStillFlaggingRiskyUrls() {
        val trustedRec = rec(
            id = 1L,
            postedAt = 1_000L,
            title = "Urgent verify now",
            body = "Read update at https://docs.trusted.com/info",
            sender = "Bank",
            pkg = "com.bank.app",
        )
        val trustedKey = NotificationClassifier.trustKeyFor(trustedRec)

        val acc = VaultArtifactsAccumulator(trustedSenders = setOf(trustedKey))
        acc.accept(trustedRec)
        acc.accept(
            rec(
                id = 2L,
                postedAt = 2_000L,
                title = "Urgent verify now",
                body = "Open http://raw.trusted.com/login",
                sender = "Bank",
                pkg = "com.bank.app",
            ),
        )

        val state = acc.build()
        assertEquals(2, state.totalLinks)
        assertEquals(1, state.flaggedLinks)
        val docsGroup = state.domainGroups.first { it.domain == "docs.trusted.com" }
        assertFalse(docsGroup.hasRisky)
        val rawHttpGroup = state.domainGroups.first { it.domain == "raw.trusted.com" }
        assertTrue(rawHttpGroup.hasRisky)
    }

    @Test
    fun accumulatorDeduplicatesPhonesEmailsAndOrdersOtpsNewestFirst() {
        val acc = VaultArtifactsAccumulator()
        acc.accept(
            rec(
                id = 1L,
                postedAt = 1_000L,
                title = "Security code",
                body = "Code is 112233. Call +1 (555) 234-5678 or mail Support@Example.com",
                sender = "Auth",
            ),
        )
        acc.accept(
            rec(
                id = 2L,
                postedAt = 5_000L,
                title = "One-time passcode",
                body = "Your OTP is 889900. Call +15552345678 or support@example.com",
                sender = "Bank",
            ),
        )

        val state = acc.build()
        assertEquals(1, state.phones.size)
        assertEquals("+15552345678", state.phones[0].normalized)
        assertEquals(2, state.phones[0].count)
        assertEquals(2L, state.phones[0].latestRecordId)
        assertEquals("Bank", state.phones[0].latestSource)

        assertEquals(1, state.emails.size)
        assertEquals(2, state.emails[0].count)
        assertEquals(2L, state.emails[0].latestRecordId)
        assertEquals("Bank", state.emails[0].latestSource)

        assertEquals(2, state.codes.size)
        assertEquals("889900", state.codes[0].code)
        assertEquals("112233", state.codes[1].code)
    }

    @Test
    fun stripTrailingIncompleteTokenAvoidsPartialFreeText() {
        assertEquals("", SearchQueryParser.stripTrailingIncompleteToken("type:ot"))
        assertEquals("", SearchQueryParser.stripTrailingIncompleteToken("has:"))
        assertEquals("alice", SearchQueryParser.stripTrailingIncompleteToken("alice has:li"))
        assertEquals("hello world", SearchQueryParser.stripTrailingIncompleteToken("hello world"))
        assertEquals("invoice", SearchQueryParser.stripTrailingIncompleteToken("invoice from:ba"))
        assertEquals("", SearchQueryParser.stripTrailingIncompleteToken("   "))
    }

    @Test
    fun matchingCaptionIncludesHideQuietAndSuggestionsIncludeOtpAndYesterday() {
        val caption = SearchQueryParser.matchingCaption(
            filter = HistoryFilter(hideQuietHours = true, onlyUnread = true),
            dateLabel = null,
            matchCount = 1,
        )
        assertTrue(caption.contains("Hide quiet"))
        assertTrue(caption.contains("Unread"))
        assertTrue(caption.endsWith("1 match"))

        val tokens = SearchQueryParser.allSuggestions.map { it.token }
        assertTrue("has:otp" in tokens)
        assertTrue("date:yesterday" in tokens)
    }

    @Test
    fun overlappingUrlPrefixesDoNotLeakDigitsAsPhoneNumbers() {
        val text = "Compare https://example.com and https://example.com/order/55523456789 for details"
        val extracted = EntityExtractor.extractFromText(text)
        assertEquals(2, extracted.urls.size)
        assertTrue("Expected no phone leak from URL path, got ${extracted.phones}", extracted.phones.isEmpty())
    }
}
