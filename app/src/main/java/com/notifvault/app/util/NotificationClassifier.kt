package com.notifvault.app.util

import android.app.Notification
import com.notifvault.app.data.NotificationRecord

enum class SignalKind(val label: String) {
    SECURITY("Security / OTP"),
    MESSAGE("Messages"),
    PROMO("Promos & Noise"),
    GENERAL("General Alerts"),
}

/**
 * Deterministic, 100% offline notification classifier and OTP extractor.
 * Runs locally with zero network permissions or external models.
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
}
