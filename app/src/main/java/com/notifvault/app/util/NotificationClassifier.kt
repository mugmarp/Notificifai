package com.notifvault.app.util

import android.app.Notification
import com.notifvault.app.data.NotificationRecord

enum class SignalKind(val label: String) {
    SECURITY("Security / OTP"),
    MESSAGE("Messages"),
    FINANCE("Finance & Banking"),
    DELIVERY("Orders & Delivery"),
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
    val isAppTrusted: Boolean = false,
) {
    val isFlagged: Boolean
        get() = !isTrusted && risk != ScamRisk.NONE
}

/**
 * Deterministic, 100% offline notification classifier, OTP extractor, and
 * phishing/scam heuristic detector. Runs locally with zero network permissions.
 */
object NotificationClassifier {

    private val whitespaceRegex = Regex("""\s+""")

    private val otpContextRegex = Regex(
        """\b(?:otp|passcode|verification|verify|2fa|two[- ]factor|one[- ]time|auth(?:entication)?|security\s+code|login\s+code|pin)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val explicitLabeledCodeRegex = Regex(
        """\b(?:otp|code|pin|passcode)\b(?:\s*(?:is|:|#|-))*\s*(\d{4,8})\b""",
        RegexOption.IGNORE_CASE,
    )

    private val standaloneCodeRegex = Regex("""(?<!\d)(\d{4,8})(?!\d)""")

    // Matches full http(s) URLs (including userinfo@host), bare URL shorteners, risky TLDs,
    // or scheme-less host@host/path redirects; avoids flagging ordinary words like "my.work".
    private val urlRegex = Regex(
        """(?:https?://[^\s<>()]+|\b(?:[a-z0-9.-]+@)?(?:[a-z0-9-]+\.)+(?:xyz|top|buzz|click|loan|win|vip|icu|gq|tk|ml|cf|ga|cfd|sbs|bit\.ly|tinyurl\.com|t\.co|rb\.gy|is\.gd|ow\.ly|buff\.ly|tiny\.cc|shorturl\.at|cutt\.ly)(?:/[^\s<>()]*)?|\b(?:[a-z0-9-]+\.)+(?:work|club|online|site|website)/[^\s<>()]+)""",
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

    private val financeHints = listOf(
        "credited",
        "debited",
        "bank alert",
        "transaction",
        "payment received",
        "payment sent",
        "payment successful",
        "payment failed",
        "payment due",
        "transfer complete",
        "wire transfer",
        "sent you money",
        "mobile money",
        "mtn momo",
        "airtel money",
        "account balance",
        "available balance",
        "bank statement",
        "invoice",
        "receipt",
        "card ending",
        "withdrawal",
        "deposit",
        "refunded",
        "refund issued",
        "autopay",
        "direct debit",
        "upi",
        "salary",
        "charged to",
    )

    private val currencyAmountRegex = Regex(
        """(?:[$€£₹¥]\s?\d+(?:[.,]\d{2})?|\b(?:usd|eur|gbp|inr|ugx|kes|ngn|zar|cad|aud)\s?\d[\d.,]*)""",
        RegexOption.IGNORE_CASE,
    )

    private val deliveryHints = listOf(
        "order confirmed",
        "order placed",
        "order shipped",
        "order delivered",
        "order #",
        "has shipped",
        "shipped today",
        "out for delivery",
        "arriving today",
        "arriving tomorrow",
        "estimated delivery",
        "ready for pickup",
        "picked up",
        "in transit",
        "dispatched",
        "tracking number",
        "track your package",
        "track your order",
        "your parcel",
        "your package",
        "courier",
        "delivered to",
        "driver is arriving",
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
        // 1. Security / OTP always takes highest priority (including bank OTPs).
        if (extractOtp(record) != null || securityHints.any { it in lower }) {
            return SignalKind.SECURITY
        }
        // 2. Direct personal/group chat threads stay in Messages even if money or orders come up.
        val isChatThread = record.category == Notification.CATEGORY_MESSAGE ||
            record.category == Notification.CATEGORY_SOCIAL ||
            record.conversationTitle != null
        if (isChatThread) {
            return SignalKind.MESSAGE
        }
        // 3. Deterministic finance & banking detection (excluding promo deals).
        val isPromoCategory = record.category == Notification.CATEGORY_PROMO ||
            record.category == Notification.CATEGORY_RECOMMENDATION
        val hasPromoHint = promoHints.any { it in lower }
        if (!isPromoCategory && !hasPromoHint &&
            (financeHints.any { it in lower } || currencyAmountRegex.containsMatchIn(lower))
        ) {
            return SignalKind.FINANCE
        }
        // 4. Deterministic orders & delivery tracking detection.
        if (!isPromoCategory && deliveryHints.any { it in lower }) {
            return SignalKind.DELIVERY
        }
        // 5. Remaining sender-attributed alerts and non-transactional emails.
        if (record.sender != null || record.category == Notification.CATEGORY_EMAIL) {
            return SignalKind.MESSAGE
        }
        // 6. Promos & noise.
        if (isPromoCategory || hasPromoHint) {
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
        return if (!actor.isNullOrBlank()) "${record.packageName}|$actor" else appTrustKeyFor(record.packageName)
    }

    fun appTrustKeyFor(packageName: String): String = "$packageName|*"

    fun extractUrls(text: String): List<String> =
        urlRegex.findAll(text)
            .map { it.value.trimEnd('.', ',', '!', '?', ';', ':', ')', ']', '}', '\'', '"') }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()

    /**
     * Evaluates deterministic phishing & scam indicators offline.
     * Suppresses [ScamAssessment.isFlagged] when the sender or app is on [trustedSenders].
     */
    fun assessRisk(
        record: NotificationRecord,
        trustedSenders: Set<String> = emptySet(),
    ): ScamAssessment {
        val trustKey = trustKeyFor(record)
        val appTrustKey = appTrustKeyFor(record.packageName)
        val senderMatched = trustKey != appTrustKey && trustKey in trustedSenders
        val appMatched = appTrustKey in trustedSenders
        val isTrusted = senderMatched || appMatched
        val isAppTrusted = appMatched && !senderMatched

        val combined = "${record.title}\n${record.body}\n${record.subText.orEmpty()}"
        if (combined.isBlank()) {
            return ScamAssessment(ScamRisk.NONE, isTrusted = isTrusted, isAppTrusted = isAppTrusted)
        }

        val lower = combined.lowercase()
        val urls = extractUrls(combined)
        val reasons = linkedSetOf<String>()
        var score = 0

        // Each rule category scores at most once per notification so benign multi-link
        // emails or newsletters cannot inflate into false positives.
        var flaggedAtRedirect = false
        var flaggedIp = false
        var flaggedShortener = false
        var flaggedPunycode = false
        var flaggedRiskyTld = false
        var flaggedSpoofedBrand = false
        var flaggedHttp = false

        for (rawUrl in urls) {
            val lowerUrl = rawUrl.lowercase()
            val authority = lowerUrl
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')

            if (!flaggedAtRedirect && '@' in authority) {
                flaggedAtRedirect = true
                score += 3
                reasons += "Deceptive link using '@' redirect"
            }

            val host = authority.substringAfterLast('@').substringBefore(':')
            val isIpHost = ipHostRegex.matches(host)
            if (!flaggedIp && isIpHost) {
                flaggedIp = true
                score += 3
                reasons += "Link points to a raw IP address"
            }
            if (!flaggedShortener && shortenerHostRegex.matches(host)) {
                flaggedShortener = true
                score += 2
                reasons += "Contains a shortened URL ($host)"
            }
            if (!flaggedPunycode && "xn--" in host) {
                flaggedPunycode = true
                score += 2
                reasons += "Contains an obfuscated Punycode domain"
            }
            if (!flaggedRiskyTld && riskyTldRegex.containsMatchIn(host)) {
                flaggedRiskyTld = true
                score += 2
                reasons += "Unusual top-level domain ($host)"
            }
            if (!flaggedSpoofedBrand && spoofedBrandHostRegex.containsMatchIn(host)) {
                flaggedSpoofedBrand = true
                score += 3
                reasons += "Lookalike brand security domain ($host)"
            }
            if (!flaggedHttp && lowerUrl.startsWith("http://") && !isIpHost) {
                flaggedHttp = true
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
            ScamAssessment(ScamRisk.NONE, emptyList(), urls, isTrusted, isAppTrusted)
        } else {
            ScamAssessment(level, reasons.toList(), urls, isTrusted, isAppTrusted)
        }
    }

    private val technicalUnitTokenRegex = Regex("""^\d+(?:[.,]\d+)?[μµΩ°%a-zA-Z]{1,4}$""")
    private val benignGreekUnitChars = setOf('μ', 'µ', 'Ω', 'Δ', 'π', 'Σ', 'λ')

    private fun hasMixedScriptHomoglyphs(text: String): Boolean =
        text.split(whitespaceRegex).any { rawToken ->
            val token = rawToken.trim('.', ',', '!', '?', ';', ':', '(', ')', '[', ']', '{', '}', '\'', '"')
            if (token.length < 3 || technicalUnitTokenRegex.matches(token)) return@any false
            var hasLatin = false
            var hasNonLatinLookalike = false
            var letterCount = 0
            for (ch in token) {
                if (ch.isLetter()) letterCount++
                when (Character.UnicodeBlock.of(ch)) {
                    Character.UnicodeBlock.BASIC_LATIN -> if (ch.isLetter()) hasLatin = true
                    Character.UnicodeBlock.CYRILLIC -> hasNonLatinLookalike = true
                    Character.UnicodeBlock.GREEK -> {
                        if (ch !in benignGreekUnitChars) hasNonLatinLookalike = true
                    }
                }
                if (hasLatin && hasNonLatinLookalike && letterCount >= 3) return@any true
            }
            false
        }
}
