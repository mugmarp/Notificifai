package com.notifvault.app

import android.app.Notification
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.util.NotificationClassifier
import com.notifvault.app.util.ScamRisk
import com.notifvault.app.util.SignalKind
import com.notifvault.app.util.VaultCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator

class VaultCryptoAndClassifierTest {

    private fun testCrypto(): VaultCrypto {
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = kg.generateKey()
        return VaultCrypto { key }
    }

    private fun record(
        title: String = "",
        body: String = "",
        sender: String? = null,
        category: String? = null,
    ) = NotificationRecord(
        key = "k",
        packageName = "com.example",
        appLabel = "App",
        title = title,
        body = body,
        sender = sender,
        category = category,
        postedAt = 1_700_000_000_000L,
    )

    @Test
    fun `aes gcm crypto uses random iv, roundtrips utf8, and ignores tampered payloads`() {
        val crypto = testCrypto()
        val a = crypto.encrypt("Hello 🔐")!!
        val b = crypto.encrypt("Hello 🔐")!!

        assertTrue(crypto.isEncrypted(a))
        assertNotEquals(a, b)
        assertEquals("Hello 🔐", crypto.decrypt(a))
        assertEquals("Hello 🔐", crypto.decrypt(b))
        assertEquals("legacy plaintext", crypto.decrypt("legacy plaintext"))
        assertNull(crypto.decrypt(null))
        assertEquals("", crypto.decrypt("enc:v1:not-valid-base64!!!"))
        assertEquals("", crypto.decrypt("enc:v1:AAAA"))

        val spoof = "enc:v1:spoof"
        val encryptedSpoof = crypto.encrypt(spoof)!!
        assertNotEquals(spoof, encryptedSpoof)
        assertTrue(crypto.isEncrypted(encryptedSpoof))
        assertEquals(spoof, crypto.decrypt(encryptedSpoof))
    }

    @Test
    fun `classifier extracts otps accurately without flagging calendar years`() {
        val otpRec = record(title = "Bank Alert", body = "Your verification code is 482910. Valid 5m.")
        val pinRec = record(title = "Login", body = "OTP: 7391")
        val yearRec = record(title = "Calendar", body = "Quarterly review in 2026 at 10am")
        val msgRec = record(title = "Alice", body = "Lunch?", sender = "Alice")
        val promoRec = record(title = "Store", body = "50% off flash sale today only", category = Notification.CATEGORY_PROMO)

        assertEquals("482910", NotificationClassifier.extractOtp(otpRec))
        assertEquals("7391", NotificationClassifier.extractOtp(pinRec))
        assertNull(NotificationClassifier.extractOtp(yearRec))
        assertFalse(NotificationClassifier.classify(yearRec) == SignalKind.SECURITY)

        assertEquals(SignalKind.SECURITY, NotificationClassifier.classify(otpRec))
        assertEquals(SignalKind.MESSAGE, NotificationClassifier.classify(msgRec))
        assertEquals(SignalKind.PROMO, NotificationClassifier.classify(promoRec))
        assertEquals(SignalKind.GENERAL, NotificationClassifier.classify(yearRec))
    }

    @Test
    fun `scam guard flags phishing links and urgency without false positives on normal alerts`() {
        val phishing = record(
            title = "Account suspended",
            body = "Verify within 24 hours at http://paypal-verify.xyz/login",
            sender = "+15550199",
        )
        val shortener = record(
            title = "Parcel held",
            body = "Pay customs fee here: https://bit.ly/parcel-fee",
            sender = "Delivery",
        )
        val normalOtp = record(
            title = "Your Bank",
            body = "Your verification code is 482910. Do not share this code.",
        )
        val bilingualChat = record(
            title = "Telegram",
            body = "Привет! Check https://developer.android.com later",
            sender = "Alex",
        )

        val phishingAssessment = NotificationClassifier.assessRisk(phishing)
        assertEquals(ScamRisk.HIGH, phishingAssessment.risk)
        assertTrue(phishingAssessment.isFlagged)
        assertTrue(phishingAssessment.reasons.isNotEmpty())
        assertEquals(listOf("http://paypal-verify.xyz/login"), phishingAssessment.detectedUrls)

        val shortenerAssessment = NotificationClassifier.assessRisk(shortener)
        assertTrue(shortenerAssessment.isFlagged)

        // Trusting the sender suppresses isFlagged while retaining reasons for UI transparency
        val trustedKey = NotificationClassifier.trustKeyFor(phishing)
        val trustedAssessment = NotificationClassifier.assessRisk(phishing, setOf(trustedKey))
        assertTrue(trustedAssessment.isTrusted)
        assertFalse(trustedAssessment.isAppTrusted)
        assertFalse(trustedAssessment.isFlagged)

        // App-level trust sets isAppTrusted = true
        val appKey = NotificationClassifier.appTrustKeyFor(phishing.packageName)
        val appTrustedAssessment = NotificationClassifier.assessRisk(phishing, setOf(appKey))
        assertTrue(appTrustedAssessment.isTrusted)
        assertTrue(appTrustedAssessment.isAppTrusted)
        assertFalse(appTrustedAssessment.isFlagged)

        // Risky TLD + lookalike brand both report (not mutually exclusive)
        assertTrue(phishingAssessment.reasons.any { "Lookalike brand" in it })
        assertTrue(phishingAssessment.reasons.any { "Unusual top-level domain" in it })

        // Multiple plain http:// links must not inflate into a scam alert
        val newsletter = record(
            title = "Weekly Digest",
            body = "Read more at http://example.org/a and http://example.org/b",
        )
        assertFalse(NotificationClassifier.assessRisk(newsletter).isFlagged)

        // Fragment stripping catches shorteners with #fragments
        val fragShortener = record(
            title = "Check this",
            body = "https://bit.ly#fake",
        )
        assertTrue(NotificationClassifier.assessRisk(fragShortener).isFlagged)

        // Scheme-less userinfo@host redirect is detected
        val atRedirect = record(
            title = "Security",
            body = "Sign in at paypal.com@evil.xyz/login",
        )
        val atAssessment = NotificationClassifier.assessRisk(atRedirect)
        assertEquals(ScamRisk.HIGH, atAssessment.risk)
        assertTrue(atAssessment.reasons.any { "'@' redirect" in it })

        // Ordinary word like my.work is not treated as a URL when paired with urgency
        val bareWord = record(
            title = "Final notice",
            body = "Please review my.work before Friday.",
        )
        assertFalse(NotificationClassifier.assessRisk(bareWord).isFlagged)

        // Greek homoglyph mixed with Latin inside one token triggers detection
        val greekSpoof = record(
            title = "Alert",
            body = "Login at p\u03b1ypal.com now",
        )
        assertTrue(NotificationClassifier.assessRisk(greekSpoof).isFlagged)

        assertFalse(NotificationClassifier.assessRisk(normalOtp).isFlagged)
        assertFalse(NotificationClassifier.assessRisk(bilingualChat).isFlagged)
    }
}
