package com.notifvault.app.util

import com.notifvault.app.data.NotificationRecord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ExtractedEntities(
    val urls: List<String> = emptyList(),
    val phones: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = urls.isEmpty() && phones.isEmpty() && emails.isEmpty()
}

/**
 * 100% offline deterministic entity extractor and safe-display utility.
 * Extracts URLs, phone numbers, and emails from notification text, defangs
 * risky URLs, and formats clean plain-text share payloads.
 */
object EntityExtractor {

    private val emailRegex = Regex(
        """\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""",
    )

    // Matches international (+256756714988, +1 (555) 234-5678) or formatted local
    // numbers while avoiding plain short OTP codes (4-6 digits), timestamps, and
    // URL path numbers.
    private val phoneRegex = Regex(
        """(?<![A-Za-z0-9/.\-])(?:\+\d{1,3}[\s.\-]?)?(?:\(\d{2,4}\)[\s.\-]?|\d{2,4}[\s.\-])\d{3,4}[\s.\-]?\d{3,4}(?![A-Za-z0-9])|(?<![A-Za-z0-9/.\-])\+\d{7,15}(?![A-Za-z0-9])""",
    )

    private val shareDateFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())

    private val shortenerHostRegex = Regex(
        """^(?:bit\.ly|tinyurl\.com|t\.co|rb\.gy|is\.gd|ow\.ly|buff\.ly|tiny\.cc|shorturl\.at|cutt\.ly)$""",
        RegexOption.IGNORE_CASE,
    )

    private val ipHostRegex = Regex("""^\d{1,3}(?:\.\d{1,3}){3}(?::\d+)?$""")

    private val riskyTldRegex = Regex(
        """\.(?:xyz|top|buzz|click|loan|win|vip|icu|gq|tk|ml|cf|ga|cfd|sbs)$""",
        RegexOption.IGNORE_CASE,
    )

    private val spoofedBrandHostRegex = Regex(
        """(?:paypal|apple|amazon|netflix|bank|binance|coinbase|whatsapp|fedex|ups|usps|dhl|google|microsoft)[-.](?:verify|secure|login|account|support|update|alert|claim|pay)""",
        RegexOption.IGNORE_CASE,
    )

    fun extract(record: NotificationRecord): ExtractedEntities {
        val text = buildString {
            append(record.title).append('\n')
            append(record.body).append('\n')
            append(record.subText.orEmpty())
        }
        return extractFromText(text)
    }

    fun extractFromText(text: String): ExtractedEntities {
        if (text.isBlank()) return ExtractedEntities()

        val urls = NotificationClassifier.extractUrls(text)
        // Strip URL spans before matching emails/phones so userinfo@host or URL IDs
        // don't produce noisy duplicate chips.
        var scrubbed = text
        urls.forEach { scrubbed = scrubbed.replace(it, " ") }

        val emails = emailRegex.findAll(scrubbed)
            .map { it.value.trimEnd('.', ',', ';', ':') }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .toList()

        emails.forEach { scrubbed = scrubbed.replace(it, " ") }

        val phones = phoneRegex.findAll(scrubbed)
            .map { it.value.trim().trimEnd('.', ',', ';', ':', '-', ')') }
            .filter { candidate ->
                val digits = candidate.filter(Char::isDigit)
                digits.length in 7..15 &&
                    // Skip ISO dates like 2026-12-22
                    !looksLikeDate(candidate) &&
                    // Skip bare time strings
                    !candidate.contains(':')
            }
            .distinctBy { it.filter { ch -> ch.isDigit() || ch == '+' } }
            .toList()

        return ExtractedEntities(
            urls = urls,
            phones = phones,
            emails = emails,
        )
    }

    private fun looksLikeDate(value: String): Boolean {
        val trimmed = value.trim()
        return Regex("""^\d{4}[-./]\d{1,2}[-./]\d{1,2}$""").matches(trimmed) ||
            Regex("""^\d{1,2}[-./]\d{1,2}[-./]\d{4}$""").matches(trimmed)
    }

    /** Extracts the host/domain portion for display and "Find similar" filtering. */
    fun extractDomain(rawUrl: String): String {
        val authority = rawUrl
            .trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("HTTPS://")
            .removePrefix("HTTP://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        return authority
            .substringAfterLast('@')
            .substringBefore(':')
            .removePrefix("www.")
            .lowercase(Locale.ROOT)
    }

    /** Defangs a URL so it reads clearly without becoming clickable in chat/notes. */
    fun defangUrl(rawUrl: String): String {
        val schemeReplaced = rawUrl
            .replace(Regex("^https://", RegexOption.IGNORE_CASE), "hxxps://")
            .replace(Regex("^http://", RegexOption.IGNORE_CASE), "hxxp://")
        val schemeSplit = schemeReplaced.indexOf("://")
        return if (schemeSplit >= 0) {
            val prefix = schemeReplaced.substring(0, schemeSplit + 3)
            val rest = schemeReplaced.substring(schemeSplit + 3)
            val pathIdx = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            if (pathIdx >= 0) {
                prefix + rest.substring(0, pathIdx).replace(".", "[.]") + rest.substring(pathIdx)
            } else {
                prefix + rest.replace(".", "[.]")
            }
        } else {
            val pathIdx = schemeReplaced.indexOfFirst { it == '/' || it == '?' || it == '#' }
            if (pathIdx >= 0) {
                schemeReplaced.substring(0, pathIdx).replace(".", "[.]") + schemeReplaced.substring(pathIdx)
            } else {
                schemeReplaced.replace(".", "[.]")
            }
        }
    }

    /** Ensures a URL has an explicit http(s) scheme before passing to Android Intents. */
    fun normalizeUrlForIntent(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    /** Returns deterministic risk reasons for a single URL (independent of sender trust). */
    fun urlRiskReasons(rawUrl: String): List<String> {
        val lower = rawUrl.lowercase(Locale.ROOT)
        val authority = lower
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        val host = authority.substringAfterLast('@').substringBefore(':')
        return buildList {
            if ('@' in authority) add("Deceptive link using '@' redirect")
            val isIp = ipHostRegex.matches(host)
            if (isIp) add("Link points to a raw IP address")
            if (shortenerHostRegex.matches(host)) add("Contains a shortened URL ($host)")
            if ("xn--" in host) add("Contains an obfuscated Punycode domain")
            if (riskyTldRegex.containsMatchIn(host)) add("Unusual top-level domain ($host)")
            if (spoofedBrandHostRegex.containsMatchIn(host)) add("Lookalike brand security domain ($host)")
            if (lower.startsWith("http://") && !isIp) add("Uses an unencrypted http:// link")
        }
    }

    /** Strips display formatting so tel:/smsto: URIs work reliably across OEM dialers. */
    fun sanitizePhoneForUri(phone: String): String =
        phone.trim().filterIndexed { index, ch -> ch.isDigit() || (index == 0 && ch == '+') }

    /** True when the alert as a whole is flagged OR this individual URL carries risk signals. */
    fun isUrlRisky(rawUrl: String, assessment: ScamAssessment): Boolean =
        assessment.isFlagged || urlRiskReasons(rawUrl).isNotEmpty()

    fun formatShareText(record: NotificationRecord, assessment: ScamAssessment): String = buildString {
        val header = record.sender ?: record.conversationTitle ?: record.appLabel
        appendLine(header)
        val meta = buildList {
            if (record.sender != null || record.conversationTitle != null) add(record.appLabel)
            record.conversationTitle?.takeIf { it != record.sender }?.let { add(it) }
            add(shareDateFormatter.format(Instant.ofEpochMilli(record.postedAt).atZone(ZoneId.systemDefault())))
            if (record.wasRevoked) add("Recovered")
        }.joinToString(" · ")
        appendLine(meta)

        if (assessment.isFlagged) {
            appendLine()
            appendLine("[Scam Guard Warning: ${assessment.risk.name} risk]")
            assessment.reasons.forEach { appendLine("- $it") }
        }

        if (record.title.isNotBlank() || record.body.isNotBlank()) {
            appendLine()
            if (record.title.isNotBlank()) {
                appendLine(maybeDefangText(record.title, assessment))
            }
            if (record.body.isNotBlank()) {
                appendLine(maybeDefangText(record.body, assessment))
            }
        }
        record.subText?.takeIf { it.isNotBlank() }?.let {
            appendLine(maybeDefangText(it, assessment))
        }
        record.note?.takeIf { it.isNotBlank() }?.let {
            appendLine()
            appendLine("Note: $it")
        }
    }.trimEnd()

    private fun maybeDefangText(text: String, assessment: ScamAssessment): String {
        if (!assessment.isFlagged) return text
        var out = text
        assessment.detectedUrls.forEach { url ->
            out = out.replace(url, defangUrl(url))
        }
        return out
    }

    fun formatTechnicalDetails(record: NotificationRecord, trustKey: String): String = buildString {
        appendLine("App: ${record.appLabel}")
        appendLine("Package: ${record.packageName}")
        appendLine("Posted: ${shareDateFormatter.format(Instant.ofEpochMilli(record.postedAt).atZone(ZoneId.systemDefault()))}")
        record.channelId?.let { appendLine("Channel: $it") }
        record.category?.let { appendLine("Category: $it") }
        record.groupKey?.let { appendLine("Group key: $it") }
        appendLine("Notification key: ${record.key}")
        appendLine("Ongoing: ${if (record.isOngoing) "Yes" else "No"}")
        appendLine("Clearable: ${if (record.isClearable) "Yes" else "No"}")
        appendLine("Quiet hours: ${if (record.duringQuietHours) "Yes" else "No"}")
        appendLine("Has image: ${if (record.hasImage) "Yes" else "No"}")
        if (record.actions.isNotBlank()) appendLine("Actions: ${record.actions}")
        if (record.remoteInputCount > 0) appendLine("Reply inputs: ${record.remoteInputCount}")
        if (record.wasRevoked) {
            val revokedText = record.revokedAt?.let {
                shareDateFormatter.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
            } ?: "Unknown"
            appendLine("Recovered / cleared: $revokedText")
        }
        appendLine("Trust key: $trustKey")
    }.trimEnd()
}
