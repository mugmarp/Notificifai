package com.notifvault.app.util

import android.app.Notification
import com.notifvault.app.data.NotificationRecord

enum class SignalKind(val label: String) {
    SECURITY("Security / OTP"),
    MESSAGE("Messages"),
    PROMO("Promos & Noise"),
    GENERAL("General Alerts"),
}

enum class ScamRisk {
    NONE,
    MEDIUM,
    HIGH,
}

data class ScamAssessment(
    val risk: ScamRisk,
    val reasons: List<String> = emptyList(),
    val detectedUrls: List<String> = emptyList(),
    val isTrusted: Boolean = false,
) {
    val isFlagged: Boolean
        get() = !isTrusted && risk != ScamRisk.NONE
}

/**
 * Deterministic, 100% offline notification classifier, OTP extractor, and
 * phishing/scam heuristic detector. Runs locally with zero network permissions.
 */
object NotificationClassifier {

    private val otpContextRegex = Regex(
        """\b(?:otp|passcode|verification|verify|2fa|two[- ]factor|one[- ]time|auth(?:entication)?|security\s+code|login\s+code|pin)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val explicitLabeledCodeRegex = Regex(
        """\b(?:otp|code|pin|passcode)\b(?:\s*(?:is|:|#|-))*\s*(\d{4,8})\b""",
        RegexOption.IGNORE_CASE,
    )

    private val standaloneCodeRegex = Regex("""(?<!\d)(\d{4,8})(?!\d)""")

    private val urlRegex = Regex(
        """(?:https?://[^\s<>()]+|\b(?:[a-z0-9-]+\.)+(?:xyz|top|buzz|click|loan|win|vip|icu|gq|tk|ml|cf|ga|cfd|sbs|work|club|online|site|website|bit\.ly|tinyurl\.com|t\.co|rb\.gy|is\.gd|ow\.ly|buff\.ly|tiny\.cc|shorturl\.at|cutt\.ly)(?:/[^\s<>()]*)?)""",
        RegexOption.IGNORE_CASE,
    )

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

    private val securityHints = listOf(
        "verification code",
        "security alert",
        "new sign-in",
        "sign-in attempt",
        "login attempt",
        "one-time password",
        "two-factor",
        "authenticator",
    )

    private val promoHints = listOf(
        "% off",
        "flash sale",
        "promo code",
        "limited time",
        "special offer",
        "discount",
        "shop now",
        "deal of the day",
        "unsubscribe",
    )

    private val urgencyHints = listOf(
        "account suspended",
        "account locked",
        "account will be closed",
        "deactivated",
        "unauthorized login",
        "unusual activity",
        "within 24 hours",
        "expires today",
        "final notice",
        "immediate action",
        "urgent action",
        "verify immediately",
        "verify your account",
        "confirm your identity",
        "parcel held",
        "customs fee",
        "delivery fee",
        "tax refund",
        "refund pending",
    )

    private val lureHints = listOf(
        "claim your prize",
        "you have won",
        "you won a",
        "free bitcoin",
        "crypto airdrop",
        "guaranteed profit",
        "gift card reward",
        "seed phrase",
        "recovery phrase",
        "enter your pin",
        "confirm your cvv",
        "card number",
    )

    fun extractOtp(record: NotificationRecord): String? {
        val text = "${record.title}\n${record.body}"
        if (text.isBlank()) return null

        explicitLabeledCodeRegex.find(text)?.groupValues?.getOrNull(1)?.let { return it }

        if (!otpContextRegex.containsMatchIn(text)) return null
        return standaloneCodeRegex.findAll(text)
            .map { it.groupValues[1] }
            .firstOrNull { candidate ->
                // Avoid common false positives like 4-digit calendar years (1990..2099)
                !(candidate.length == 4 && (candidate.startsWith("19") || candidate.startsWith("20")))
            }
    }

    fun classify(record: NotificationRecord): SignalKind {
        val lower = "${record.title}\n${record.body}".lowercase()
        if (extractOtp(record) != null || securityHints.any { it in lower }) {
            return SignalKind.SECURITY
        }
        if (record.sender != null ||
            record.conversationTitle != null ||
            record.category == Notification.CATEGORY_MESSAGE ||
            record.category == Notification.CATEGORY_SOCIAL ||
            record.category == Notification.CATEGORY_EMAIL
        ) {
            return SignalKind.MESSAGE
        }
        if (record.category == Notification.CATEGORY_PROMO ||
            record.category == Notification.CATEGORY_RECOMMENDATION ||
            promoHints.any { it in lower }
        ) {
            return SignalKind.PROMO
        }
        return SignalKind.GENERAL
    }

    /**
     * Stable identifier used by the user's local safe-sender allowlist.
     * Scopes to the sender/conversation inside an app when present, or the app itself.
     */
    fun trustKeyFor(record: NotificationRecord): String {
        val actor = (record.sender ?: record.conversationTitle)?.trim()?.lowercase()
        return if (!actor.isNullOrBlank()) "${record.packageName}|$actor" else "${record.packageName}|*"
    }

    fun extractUrls(text: String): List<String> =
        urlRegex.findAll(text)
            .map { it.value.trimEnd('.', ',', '!', '?', ';', ':', ')', ']', '}', '\'', '"') }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()

    /**
     * Evaluates deterministic phishing & scam indicators offline.
     * Returns [ScamRisk.NONE] when the sender/app is on [trustedSenders].
     */
    fun assessRisk(
        record: NotificationRecord,
        trustedSenders: Set<String> = emptySet(),
    ): ScamAssessment {
        val trustKey = trustKeyFor(record)
        val appTrustKey = "${record.packageName}|*"
        val isTrusted = trustKey in trustedSenders || appTrustKey in trustedSenders

        val combined = "${record.title}\n${record.body}\n${record.subText.orEmpty()}"
        if (combined.isBlank()) {
            return ScamAssessment(ScamRisk.NONE, isTrusted = isTrusted)
        }

        val lower = combined.lowercase()
        val urls = extractUrls(combined)
        val reasons = linkedSetOf<String>()
        var score = 0

        for (rawUrl in urls) {
            val lowerUrl = rawUrl.lowercase()
            val authority = lowerUrl
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore('?')

            if ('@' in authority) {
                score += 3
                reasons += "Deceptive link using '@' redirect"
            }

            val host = authority.substringAfterLast('@').substringBefore(':')
            when {
                ipHostRegex.matches(host) -> {
                    score += 3
                    reasons += "Link points to a raw IP address"
                }
                shortenerHostRegex.matches(host) -> {
                    score += 2
                    reasons += "Contains a shortened URL ($host)"
                }
                "xn--" in host -> {
                    score += 2
                    reasons += "Contains an obfuscated Punycode domain"
                }
                riskyTldRegex.containsMatchIn(host) -> {
                    score += 2
                    reasons += "Unusual top-level domain ($host)"
                }
                spoofedBrandHostRegex.containsMatchIn(host) -> {
                    score += 3
                    reasons += "Lookalike brand security domain ($host)"
                }
            }

            if (lowerUrl.startsWith("http://") && !ipHostRegex.matches(host)) {
                score += 1
                reasons += "Uses an unencrypted http:// link"
            }
        }

        val hasUrgency = urgencyHints.any { it in lower }
        val hasLure = lureHints.any { it in lower }

        if (hasUrgency && urls.isNotEmpty()) {
            score += 2
            reasons += "Urgent account or delivery threat paired with a link"
        } else if (hasUrgency) {
            score += 1
            reasons += "High-urgency account or fee warning"
        }

        if (hasLure) {
            score += 2
            reasons += "Requests sensitive secrets or promises a prize"
        }

        if (hasMixedScriptHomoglyphs(combined)) {
            score += 2
            reasons += "Mixed character scripts (possible lookalike spoofing)"
        }

        val level = when {
            score >= 3 -> ScamRisk.HIGH
            score >= 2 -> ScamRisk.MEDIUM
            else -> ScamRisk.NONE
        }

        return if (level == ScamRisk.NONE) {
            ScamAssessment(ScamRisk.NONE, emptyList(), urls, isTrusted)
        } else {
            ScamAssessment(level, reasons.toList(), urls, isTrusted)
        }
    }

    private fun hasMixedScriptHomoglyphs(text: String): Boolean =
        text.split(Regex("""\s+""")).any { token ->
            var hasLatin = false
            var hasCyrillic = false
            for (ch in token) {
                val block = Character.UnicodeBlock.of(ch)
                when (block) {
                    Character.UnicodeBlock.BASIC_LATIN -> if (ch.isLetter()) hasLatin = true
                    Character.UnicodeBlock.CYRILLIC -> hasCyrillic = true
                }
                if (hasLatin && hasCyrillic) return@any true
            }
            false
        }
}
