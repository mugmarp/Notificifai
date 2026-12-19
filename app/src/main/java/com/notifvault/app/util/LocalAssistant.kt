package com.notifvault.app.util

import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

data class AssistantOtp(
    val code: String,
    val source: String,
    val postedAt: Long,
)

data class AssistantAnswer(
    val headline: String,
    val detail: String,
    val otps: List<AssistantOtp> = emptyList(),
    val matches: List<NotificationRecord> = emptyList(),
    val suggestedFilter: HistoryFilter? = null,
    val dateLabel: String? = null,
)

private data class TimeWindow(
    val label: String,
    val from: Long,
    val to: Long,
)

/**
 * 100% offline, deterministic natural-language query engine for Noticifai.
 * Runs entirely on-device with zero network permissions or external API calls.
 */
object LocalAssistant {

    val suggestions: List<String> = listOf(
        "Latest OTPs",
        "Deleted messages",
        "Flagged alerts",
        "Unread today",
        "Loudest apps this week",
    )

    private val whitespaceRegex = Regex("""\s+""")
    private val nonWordRegex = Regex("""[^\p{L}\p{N}@._-]+""")

    private val otpIntentRegex = Regex("""\b(?:otps?|codes?|2fa|passcodes?|verification|verify|pin)\b""")
    private val revokedIntentRegex = Regex("""\b(?:deleted?|removed?|unsent|unsend|revoked?|recovered?)\b""")
    private val flaggedIntentRegex = Regex("""\b(?:scams?|phishing|suspicious|flagged|risky|fraud|spam\s+links?)\b""")
    private val starredIntentRegex = Regex("""\b(?:starred|saved|important|favourites?|favorites?)\b""")
    private val unreadIntentRegex = Regex("""\b(?:unread|missed|not\s+read|haven'?t\s+read)\b""")
    private val promoIntentRegex = Regex("""\b(?:promos?|promotions?|sales?|discounts?|deals?|offers?|coupons?)\b""")
    private val whoIntentRegex = Regex("""\b(?:who\s+(?:texted|messaged|pinged|sent))\b""")
    private val statsIntentRegex = Regex("""\b(?:most|loudest|noisiest|top\s+apps?|busiest|how\s+many|summary|recap|stats?)\b""")

    private val yesterdayRegex = Regex("""\byesterday\b""")
    private val todayRegex = Regex("""\btoday\b""")
    private val lastHourRegex = Regex("""\b(?:last|past)\s+(?:1\s+|an?\s+)?hour\b""")
    private val last24hRegex = Regex("""\b(?:last|past)\s+(?:24\s*h(?:ours?)?|day)\b""")
    private val lastWeekRegex = Regex("""\b(?:this\s+week|(?:last|past)\s+(?:7\s+days?|week))\b""")
    private val lastMonthRegex = Regex("""\b(?:this\s+month|(?:last|past)\s+(?:30\s+days?|month))\b""")

    private val stopWords = setOf(
        "a", "an", "and", "any", "are", "at", "be", "by", "did", "do", "does",
        "find", "for", "from", "get", "got", "has", "have", "i", "in", "is", "it",
        "last", "list", "me", "message", "messages", "my", "notification",
        "notifications", "of", "on", "past", "please", "recent", "search", "send",
        "sent", "show", "that", "the", "this", "to", "what", "which", "with", "all",
    )

    /**
     * Builds a SQL-friendly pre-filter so Ask Noticifai only loads and decrypts
     * candidate rows matching the requested time window and boolean intent flags.
     */
    fun preFilterFor(
        query: String,
        excludedPackages: Set<String> = emptySet(),
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): HistoryFilter {
        val raw = query.trim()
        if (raw.isEmpty()) return HistoryFilter(excludedPackages = excludedPackages)

        val lower = raw.lowercase(Locale.getDefault())
        val (window, _) = parseTimeWindow(lower, now, zone)
        return when {
            revokedIntentRegex.containsMatchIn(lower) -> HistoryFilter(
                from = window?.from,
                to = window?.to,
                excludedPackages = excludedPackages,
                onlyRevoked = true,
            )
            otpIntentRegex.containsMatchIn(lower) || flaggedIntentRegex.containsMatchIn(lower) ->
                HistoryFilter(
                    from = window?.from,
                    to = window?.to,
                    excludedPackages = excludedPackages,
                )
            starredIntentRegex.containsMatchIn(lower) -> HistoryFilter(
                from = window?.from,
                to = window?.to,
                excludedPackages = excludedPackages,
                onlyStarred = true,
            )
            unreadIntentRegex.containsMatchIn(lower) -> HistoryFilter(
                from = window?.from,
                to = window?.to,
                excludedPackages = excludedPackages,
                onlyUnread = true,
            )
            else -> HistoryFilter(
                from = window?.from,
                to = window?.to,
                excludedPackages = excludedPackages,
            )
        }
    }

    fun answer(
        query: String,
        records: List<NotificationRecord>,
        trustedSenders: Set<String> = emptySet(),
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): AssistantAnswer {
        val raw = query.trim()
        if (raw.isEmpty()) {
            return AssistantAnswer(
                headline = "Ask anything about your vault",
                detail = "Try searching for OTP codes, deleted messages, flagged alerts, or your loudest apps. Everything runs locally on your device.",
            )
        }

        val lower = raw.lowercase(Locale.getDefault())
        val (window, withoutWindow) = parseTimeWindow(lower, now, zone)
        val scoped = records
            .asSequence()
            .filter { rec -> window == null || (rec.postedAt in window.from..window.to) }
            .sortedByDescending { it.postedAt }
            .toList()

        val suffix = window?.let { " (${it.label.lowercase(Locale.getDefault())})" }.orEmpty()

        return when {
            revokedIntentRegex.containsMatchIn(lower) -> {
                val hits = scoped.filter { it.wasRevoked }
                if (hits.isEmpty()) {
                    AssistantAnswer(
                        headline = "No recovered messages$suffix",
                        detail = "No notifications removed by an app or overwritten with a deletion notice were found in this range.",
                        suggestedFilter = HistoryFilter(
                            from = window?.from,
                            to = window?.to,
                            onlyRevoked = true,
                        ),
                        dateLabel = window?.label,
                    )
                } else {
                    val count = hits.size
                    val noun = if (count == 1) "message" else "messages"
                    AssistantAnswer(
                        headline = "$count removed $noun recovered$suffix",
                        detail = "These notifications were kept locally before their app cleared or replaced them.",
                        matches = hits.take(6),
                        suggestedFilter = HistoryFilter(
                            from = window?.from,
                            to = window?.to,
                            onlyRevoked = true,
                        ),
                        dateLabel = window?.label,
                    )
                }
            }

            otpIntentRegex.containsMatchIn(lower) -> {
                val matchesWithCode = scoped.mapNotNull { rec ->
                    val code = NotificationClassifier.extractOtp(rec) ?: return@mapNotNull null
                    rec to code
                }
                if (matchesWithCode.isEmpty()) {
                    AssistantAnswer(
                        headline = "No OTP codes found$suffix",
                        detail = "Verification codes captured while Noticifai is running will show up here for one-tap copy.",
                        suggestedFilter = HistoryFilter(
                            from = window?.from,
                            to = window?.to,
                            signalKind = SignalKind.SECURITY,
                        ),
                        dateLabel = window?.label,
                    )
                } else {
                    val otps = matchesWithCode
                        .distinctBy { it.second }
                        .take(5)
                        .map { (rec, code) ->
                            AssistantOtp(
                                code = code,
                                source = rec.sender ?: rec.appLabel,
                                postedAt = rec.postedAt,
                            )
                        }
                    val noun = if (matchesWithCode.size == 1) "code" else "codes"
                    AssistantAnswer(
                        headline = "${matchesWithCode.size} OTP $noun found$suffix",
                        detail = "Tap a code pill below to copy it instantly.",
                        otps = otps,
                        matches = matchesWithCode.map { it.first }.take(6),
                        suggestedFilter = HistoryFilter(
                            from = window?.from,
                            to = window?.to,
                            signalKind = SignalKind.SECURITY,
                        ),
                        dateLabel = window?.label,
                    )
                }
            }

            flaggedIntentRegex.containsMatchIn(lower) -> {
                val hits = scoped.filter {
                    NotificationClassifier.assessRisk(it, trustedSenders).isFlagged
                }
                if (hits.isEmpty()) {
                    AssistantAnswer(
                        headline = "All clear$suffix",
                        detail = "Scam Guard found no suspicious links or urgency lures in this range.",
                        suggestedFilter = HistoryFilter(
                            from = window?.from,
                            to = window?.to,
                            onlyFlagged = true,
                        ),
                        dateLabel = window?.label,
                    )
                } else {
                    val noun = if (hits.size == 1) "alert" else "alerts"
                    AssistantAnswer(
                        headline = "${hits.size} suspicious $noun flagged$suffix",
                        detail = "Check these locally before tapping any links. Trusted senders are excluded.",
                        matches = hits.take(6),
                        suggestedFilter = HistoryFilter(
                            from = window?.from,
                            to = window?.to,
                            onlyFlagged = true,
                        ),
                        dateLabel = window?.label,
                    )
                }
            }

            starredIntentRegex.containsMatchIn(lower) -> {
                val hits = scoped.filter { it.starred }
                val noun = if (hits.size == 1) "notification" else "notifications"
                AssistantAnswer(
                    headline = "${hits.size} starred $noun$suffix",
                    detail = if (hits.isEmpty()) {
                        "Star important notifications to pin them here."
                    } else {
                        "Showing your most recent starred notifications."
                    },
                    matches = hits.take(6),
                    suggestedFilter = HistoryFilter(
                        from = window?.from,
                        to = window?.to,
                        onlyStarred = true,
                    ),
                    dateLabel = window?.label,
                )
            }

            unreadIntentRegex.containsMatchIn(lower) -> {
                val hits = scoped.filter { !it.isRead }
                val noun = if (hits.size == 1) "notification" else "notifications"
                AssistantAnswer(
                    headline = "${hits.size} unread $noun$suffix",
                    detail = if (hits.isEmpty()) {
                        "You're all caught up for this range."
                    } else {
                        "Sorted from newest to oldest."
                    },
                    matches = hits.take(6),
                    suggestedFilter = HistoryFilter(
                        from = window?.from,
                        to = window?.to,
                        onlyUnread = true,
                    ),
                    dateLabel = window?.label,
                )
            }

            promoIntentRegex.containsMatchIn(lower) -> {
                val hits = scoped.filter { NotificationClassifier.classify(it) == SignalKind.PROMO }
                val noun = if (hits.size == 1) "promo" else "promos"
                AssistantAnswer(
                    headline = "${hits.size} $noun found$suffix",
                    detail = if (hits.isEmpty()) {
                        "No promotional alerts matched in this range."
                    } else {
                        "Detected locally from category metadata and deal keywords."
                    },
                    matches = hits.take(6),
                    suggestedFilter = HistoryFilter(
                        from = window?.from,
                        to = window?.to,
                        signalKind = SignalKind.PROMO,
                    ),
                    dateLabel = window?.label,
                )
            }

            whoIntentRegex.containsMatchIn(lower) -> answerWhoMessaged(scoped, window, suffix)

            statsIntentRegex.containsMatchIn(lower) -> answerStats(scoped, window, suffix, zone)

            else -> answerKeywordFallback(withoutWindow, scoped, window, suffix)
        }
    }

    private fun answerWhoMessaged(
        scoped: List<NotificationRecord>,
        window: TimeWindow?,
        suffix: String,
    ): AssistantAnswer {
        val messageRecords = scoped.filter {
            !it.sender.isNullOrBlank() || NotificationClassifier.classify(it) == SignalKind.MESSAGE
        }
        if (messageRecords.isEmpty()) {
            return AssistantAnswer(
                headline = "No messages$suffix",
                detail = "No chat or messaging notifications were found in this range.",
                suggestedFilter = HistoryFilter(
                    from = window?.from,
                    to = window?.to,
                    signalKind = SignalKind.MESSAGE,
                ),
                dateLabel = window?.label,
            )
        }
        val topSenders = messageRecords
            .groupingBy { (it.sender ?: it.conversationTitle ?: it.appLabel).trim() }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(3)
        val topLabel = topSenders.joinToString(", ") { "${it.key} (${it.value})" }
        return AssistantAnswer(
            headline = "${messageRecords.size} messages$suffix",
            detail = "Most active: $topLabel.",
            matches = messageRecords.take(6),
            suggestedFilter = HistoryFilter(
                from = window?.from,
                to = window?.to,
                signalKind = SignalKind.MESSAGE,
            ),
            dateLabel = window?.label,
        )
    }

    private fun answerStats(
        scoped: List<NotificationRecord>,
        window: TimeWindow?,
        suffix: String,
        zone: ZoneId,
    ): AssistantAnswer {
        if (scoped.isEmpty()) {
            return AssistantAnswer(
                headline = "Nothing captured$suffix",
                detail = "No notifications were recorded in this range.",
            )
        }
        val topApps = scoped
            .groupingBy { it.appLabel.ifBlank { it.packageName } }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(3)
        val peakHour = scoped
            .groupingBy { Instant.ofEpochMilli(it.postedAt).atZone(zone).hour }
            .eachCount()
            .maxByOrNull { it.value }
        val peakText = peakHour?.let {
            String.format(Locale.getDefault(), "Peak hour was %02d:00 (%d).", it.key, it.value)
        }.orEmpty()
        val breakdown = topApps.joinToString(" · ") { "${it.key} (${it.value})" }
        val topPackage = scoped
            .firstOrNull { it.appLabel.ifBlank { it.packageName } == topApps.first().key }
            ?.packageName
        return AssistantAnswer(
            headline = "${scoped.size} notifications$suffix",
            detail = "Loudest: $breakdown. $peakText".trim(),
            matches = scoped.take(4),
            suggestedFilter = HistoryFilter(
                from = window?.from,
                to = window?.to,
                packages = topPackage?.let { setOf(it) } ?: emptySet(),
            ),
            dateLabel = window?.label,
        )
    }

    private fun answerKeywordFallback(
        withoutWindow: String,
        scoped: List<NotificationRecord>,
        window: TimeWindow?,
        suffix: String,
    ): AssistantAnswer {
        val tokens = withoutWindow
            .replace(nonWordRegex, " ")
            .split(whitespaceRegex)
            .map { it.trim() }
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()

        if (tokens.isEmpty()) {
            return AssistantAnswer(
                headline = "Couldn't narrow that down",
                detail = "Try a sender name, app name, keyword, or tap one of the quick prompts above.",
            )
        }

        val hits = scoped.filter { rec ->
            val hay = rec.searchableText().lowercase(Locale.getDefault())
            tokens.all { token -> token in hay }
        }
        val queryText = tokens.joinToString(" ")
        val noun = if (hits.size == 1) "match" else "matches"
        return AssistantAnswer(
            headline = "${hits.size} $noun for \"$queryText\"$suffix",
            detail = if (hits.isEmpty()) {
                "No notifications contained all of those terms."
            } else {
                "Showing the newest matching notifications from your local vault."
            },
            matches = hits.take(6),
            suggestedFilter = HistoryFilter(
                text = queryText,
                from = window?.from,
                to = window?.to,
            ),
            dateLabel = window?.label,
        )
    }

    private fun parseTimeWindow(
        lower: String,
        now: Long,
        zone: ZoneId,
    ): Pair<TimeWindow?, String> {
        val anchorDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val todayStart = anchorDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val yesterdayStart = anchorDate.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val hourMs = 60L * 60L * 1000L
        val dayMs = 24L * hourMs

        val match: Pair<Regex, TimeWindow>? = when {
            yesterdayRegex.containsMatchIn(lower) ->
                yesterdayRegex to TimeWindow("Yesterday", yesterdayStart, todayStart - 1L)
            todayRegex.containsMatchIn(lower) ->
                todayRegex to TimeWindow("Today", todayStart, now)
            lastHourRegex.containsMatchIn(lower) ->
                lastHourRegex to TimeWindow("Last 1h", now - hourMs, now)
            last24hRegex.containsMatchIn(lower) ->
                last24hRegex to TimeWindow("Last 24h", now - dayMs, now)
            lastWeekRegex.containsMatchIn(lower) ->
                lastWeekRegex to TimeWindow("Last 7d", now - 7L * dayMs, now)
            lastMonthRegex.containsMatchIn(lower) ->
                lastMonthRegex to TimeWindow("Last 30d", now - 30L * dayMs, now)
            else -> null
        }

        return if (match != null) {
            match.second to lower.replace(match.first, " ").trim()
        } else {
            null to lower
        }
    }
}
