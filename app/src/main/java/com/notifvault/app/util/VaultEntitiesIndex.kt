package com.notifvault.app.util

import com.notifvault.app.data.NotificationRecord
import java.util.Locale

data class LinkOccurrence(
    val recordId: Long,
    val url: String,
    val domain: String,
    val isRisky: Boolean,
    val reasons: List<String>,
    val sourceLabel: String,
    val postedAt: Long,
)

data class DomainGroup(
    val domain: String,
    val occurrences: List<LinkOccurrence>,
    val latestAt: Long,
    val riskyCount: Int,
) {
    val hasRisky: Boolean get() = riskyCount > 0
}

data class PhoneGroup(
    val normalized: String,
    val display: String,
    val count: Int,
    val latestAt: Long,
    val latestRecordId: Long,
    val latestSource: String,
    val hasRisky: Boolean,
)

data class EmailGroup(
    val email: String,
    val count: Int,
    val latestAt: Long,
    val latestRecordId: Long,
    val latestSource: String,
    val hasRisky: Boolean,
)

data class OtpEntry(
    val recordId: Long,
    val code: String,
    val sourceLabel: String,
    val postedAt: Long,
)

/**
 * Aggregated offline index of links, domains, phone numbers, emails, and OTP codes
 * derived purely from the encrypted local SQLite vault — zero extra permissions or
 * duplicated storage.
 */
data class VaultArtifactsState(
    val domainGroups: List<DomainGroup> = emptyList(),
    val phones: List<PhoneGroup> = emptyList(),
    val emails: List<EmailGroup> = emptyList(),
    val codes: List<OtpEntry> = emptyList(),
    val totalLinks: Int = 0,
    val flaggedLinks: Int = 0,
    val isLoaded: Boolean = false,
) {
    val uniqueDomains: Int get() = domainGroups.size
}

class VaultArtifactsAccumulator(
    private val trustedSenders: Set<String> = emptySet(),
) {
    private val linksByDomain = mutableMapOf<String, MutableList<LinkOccurrence>>()
    private val phonesMap = mutableMapOf<String, MutablePhone>()
    private val emailsMap = mutableMapOf<String, MutableEmail>()
    private val codesList = mutableListOf<OtpEntry>()
    private var totalLinks = 0
    private var flaggedLinks = 0

    private class MutablePhone(
        val normalized: String,
        var display: String,
        var count: Int = 0,
        var latestAt: Long = 0L,
        var latestRecordId: Long = 0L,
        var latestSource: String = "",
        var hasRisky: Boolean = false,
    )

    private class MutableEmail(
        val email: String,
        var count: Int = 0,
        var latestAt: Long = 0L,
        var latestRecordId: Long = 0L,
        var latestSource: String = "",
        var hasRisky: Boolean = false,
    )

    fun accept(record: NotificationRecord) {
        val source = (record.sender ?: record.conversationTitle ?: record.appLabel).ifBlank { record.packageName }
        val assessment = NotificationClassifier.assessRisk(record, trustedSenders)
        val entities = EntityExtractor.extract(record)

        if (entities.urls.isNotEmpty()) {
            for (url in entities.urls) {
                val domain = EntityExtractor.extractDomain(url).ifBlank { url.lowercase(Locale.ROOT) }
                val risky = EntityExtractor.isUrlRisky(url, assessment)
                val reasons = if (assessment.isFlagged && assessment.reasons.isNotEmpty()) {
                    assessment.reasons
                } else {
                    EntityExtractor.urlRiskReasons(url)
                }
                val occ = LinkOccurrence(
                    recordId = record.id,
                    url = url,
                    domain = domain,
                    isRisky = risky,
                    reasons = reasons,
                    sourceLabel = source,
                    postedAt = record.postedAt,
                )
                linksByDomain.getOrPut(domain) { mutableListOf() }.add(occ)
                totalLinks++
                if (risky) flaggedLinks++
            }
        }

        if (entities.phones.isNotEmpty()) {
            for (phone in entities.phones) {
                val normalized = EntityExtractor.sanitizePhoneForUri(phone)
                if (normalized.length < 7) continue
                val bucket = phonesMap.getOrPut(normalized) { MutablePhone(normalized, phone) }
                bucket.count++
                if (record.postedAt >= bucket.latestAt) {
                    bucket.latestAt = record.postedAt
                    bucket.latestRecordId = record.id
                    bucket.latestSource = source
                    bucket.display = phone
                }
                if (assessment.isFlagged) bucket.hasRisky = true
            }
        }

        if (entities.emails.isNotEmpty()) {
            for (email in entities.emails) {
                val key = email.lowercase(Locale.ROOT)
                val bucket = emailsMap.getOrPut(key) { MutableEmail(email) }
                bucket.count++
                if (record.postedAt >= bucket.latestAt) {
                    bucket.latestAt = record.postedAt
                    bucket.latestRecordId = record.id
                    bucket.latestSource = source
                }
                if (assessment.isFlagged) bucket.hasRisky = true
            }
        }

        val otp = NotificationClassifier.extractOtp(record)
        if (otp != null) {
            codesList += OtpEntry(
                recordId = record.id,
                code = otp,
                sourceLabel = source,
                postedAt = record.postedAt,
            )
        }
    }

    fun build(): VaultArtifactsState {
        val domainGroups = linksByDomain.entries
            .map { (domain, list) ->
                val sorted = list.sortedByDescending { it.postedAt }
                DomainGroup(
                    domain = domain,
                    occurrences = sorted,
                    latestAt = sorted.firstOrNull()?.postedAt ?: 0L,
                    riskyCount = sorted.count { it.isRisky },
                )
            }
            .sortedWith(compareByDescending<DomainGroup> { it.hasRisky }.thenByDescending { it.latestAt })

        val phones = phonesMap.values
            .map {
                PhoneGroup(
                    normalized = it.normalized,
                    display = it.display,
                    count = it.count,
                    latestAt = it.latestAt,
                    latestRecordId = it.latestRecordId,
                    latestSource = it.latestSource,
                    hasRisky = it.hasRisky,
                )
            }
            .sortedByDescending { it.latestAt }

        val emails = emailsMap.values
            .map {
                EmailGroup(
                    email = it.email,
                    count = it.count,
                    latestAt = it.latestAt,
                    latestRecordId = it.latestRecordId,
                    latestSource = it.latestSource,
                    hasRisky = it.hasRisky,
                )
            }
            .sortedByDescending { it.latestAt }

        val codes = codesList.sortedByDescending { it.postedAt }

        return VaultArtifactsState(
            domainGroups = domainGroups,
            phones = phones,
            emails = emails,
            codes = codes,
            totalLinks = totalLinks,
            flaggedLinks = flaggedLinks,
            isLoaded = true,
        )
    }
}
