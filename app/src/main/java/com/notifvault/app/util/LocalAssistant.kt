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
        "Finance today",
        "Orders this week",
        "Recovered alerts",
        "Flagged alerts",
        "Loudest apps this week",
    )

    private val whitespaceRegex = Regex("""\s+""")
    private val nonWordRegex = Regex("""[^\p{L}\p{N}@._-]+""")

    private val otpIntentRegex = Regex("""\b(?:otps?|codes?|2fa|passcodes?|verification|verify|pin)\b""")
    private val revokedIntentRegex = Regex("""\b(?:deleted?|removed?|unsent|unsend|revoked?|recovered?)\b""")
    private val flaggedIntentRegex = Regex("""\b(?:scams?|phishing|suspicious|flagged|risky|fraud|spam\s+links?)\b""")
    private val financeIntentRegex = Regex("""\b(?:finance|banking|banks?|payments?|transactions?|transfers?|receipts?|invoices?|balances?|money)\b""")
    private val deliveryIntentRegex = Regex("""\b(?:orders?|deliver(?:y|ed)|shipped|shipping|parcels?|packages?|tracking|courier|shopping)\b""")
    private val starredIntentRegex = Regex("""\b(?:starred|saved|important|favourites?|favorites?)\b""")
    private val unreadIntentRegex = Regex("""\b(?:unread|missed|not\s+read|haven'?t\s+read)\b""")
    private val promoIntentRegex = Regex("""\b(?:promos?|promotions?|sales?|discounts?|deals?|offers?|coupons?)\b""")
    private val reminderIntentRegex = Regex("""\b(?:reminders?|reminded|follow[- ]?ups?|due\s+alerts?)\b""")
    private val whoIntentRegex = Regex("""\b(?:who\s+(?:texted|messaged|pinged|sent))\b""")
    private val statsIntentRegex = Regex("""\b(?:most|loudest|noisiest|top\s+apps?|busiest|how\s+many|summary|recap|stats?)\b""")

    private val yesterdayRegex = Regex("""\byesterday\b""")
    private val todayRegex = Regex("""\btoday\b""")
    private val lastHourRegex = Regex("""\b(?:last|past)\s+(?:1\s+|an?\s+)?hour\b""")
    private val last24hRegex = Regex("""\b(?:last|past)\s+(?:24\s*h(?:ours?)?|day)\b""")
    private val lastWeekRegex = Regex("""\b(?:this\s+week|(?:last|past)\s+(?:7\s+days?|week))\b""")
    private val lastMonthRegex = Regex("""\b(?:this\s+month|(?:last|past)\s+(?:30\s+days?|month))\b""")
    private val lastQuarterRegex = Regex("""\b(?:(?:last|past)\s+(?:90\s+days?|3\s+months?))\b""")
    private val allTimeRegex = Regex("""\b(?:all\s+time|ever|any\s+time)\b""")

    private val stopWords = setOf(
        "a", "an", "and", "any", "are", "at", "be", "by", "did", "do", "does",
        "find", "for", "from", "get", "got", "has", "have", "i", "in", "is", "it",
        "last", "list", "me", "message", "messages", "my", "notification",
        "notifications", "of", "on", "past", "please", "recent", "search", "send",
        "sent", "show", "that", "the", "this", "to", "what", "which", "with", "all",
    )

    /**
     * Builds a SQL-friendly pre-filter so Quick Find only loads and decrypts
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
        val hasReminder = reminderIntentRegex.containsMatchIn(lower)
        val isPureReminderQuery = hasReminder &&
            !otpIntentRegex.containsMatchIn(lower) &&
            !flaggedIntentRegex.containsMatchIn(lower) &&
            !financeIntentRegex.containsMatchIn(lower) &&
            !deliveryIntentRegex.containsMatchIn(lower) &&
            !promoIntentRegex.containsMatchIn(lower) &&
            !revokedIntentRegex.containsMatchIn(lower)
        return HistoryFilter(
            from = if (isPureReminderQuery) null else window?.from,
            to = if (isPureReminderQuery) null else window?.to,
            excludedPackages = excludedPackages,
            onlyRevoked = revokedIntentRegex.containsMatchIn(lower),
            onlyStarred = starredIntentRegex.containsMatchIn(lower),
            onlyUnread = unreadIntentRegex.containsMatchIn(lower),
            hasReminder = hasReminder,
        )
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
                headline = "Filter or search your local vault",
                detail = "Try combining terms like \"unread OTPs\", \"flagged today\", \"recovered\", or any sender keyword. Everything runs deterministically on-device.",
            )
        }

        val lower = raw.lowercase(Locale.getDefault())
        val (window, withoutWindow) = parseTimeWindow(lower, now, zone)

        val wantRevoked = revokedIntentRegex.containsMatchIn(lower)
        val wantStarred = starredIntentRegex.containsMatchIn(lower)
        val wantUnread = unreadIntentRegex.containsMatchIn(lower)
        val wantOtp = otpIntentRegex.containsMatchIn(lower)
        val wantFlagged = flaggedIntentRegex.containsMatchIn(lower)
        val wantFinance = financeIntentRegex.containsMatchIn(lower)
        val wantDelivery = deliveryIntentRegex.containsMatchIn(lower)
        val wantPromo = promoIntentRegex.containsMatchIn(lower)
        val wantReminder = reminderIntentRegex.containsMatchIn(lower)

        val qualifierLabels = buildList {
            if (wantUnread) add("unread")
            if (wantStarred) add("starred")
            if (wantRevoked) add("recovered")
            if (wantReminder) add("reminded")
        }
        val qualifierPrefix = if (qualifierLabels.isNotEmpty()) {
            qualifierLabels.joinToString(" ") + " "
        } else {
            ""
        }

        val scoped = records
            .asSequence()
            .filter { rec -> window == null || (rec.postedAt in window.from..window.to) }
            .filter { rec -> !wantRevoked || rec.wasRevoked }
            .filter { rec -> !wantStarred || rec.starred }
            .filter { rec -> !wantUnread || !rec.isRead }
            .filter { rec -> !wantReminder || rec.remindAt != null }
            .sortedByDescending { it.postedAt }
            .toList()

        val suffix = window?.let { " (${it.label.lowercase(Locale.getDefault())})" }.orEmpty()

        return when {
            wantOtp -> {
                val matchesWithCode = scoped.mapNotNull { rec ->
                    val code = NotificationClassifier.extractOtp(rec) ?: return@mapNotNull null
                    rec to code
                }
                val suggested = HistoryFilter(
                    from = window?.from,
                    to = window?.to,
                    signalKind = SignalKind.SECURITY,
                    onlyRevoked = wantRevoked,
                    onlyStarred = wantStarred,
                    onlyUnread = wantUnread,
                    hasReminder = wantReminder,
                )
                if (matchesWithCode.isEmpty()) {
                    AssistantAnswer(
                        headline = "No ${qualifierPrefix}OTP codes found$suffix",
                        detail = "Verification codes captured while Noticifai is running will show up here for one-tap copy.",
                        suggestedFilter = suggested,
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
                        headline = "${matchesWithCode.size} ${qualifierPrefix}OTP $noun found$suffix",
                        detail = "Tap a code pill below to copy it instantly.",
                        otps = otps,
                        matches = matchesWithCode.map { it.first }.take(6),
                        suggestedFilter = suggested,
                        dateLabel = window?.label,
                    )
                }
            }

            wantFlagged -> {
                val hits = scoped.filter {
                    NotificationClassifier.assessRisk(it, trustedSenders).isFlagged
                }
                val suggested = HistoryFilter(
                    from = window?.from,
                    to = window?.to,
                    onlyFlagged = true,
                    onlyRevoked = wantRevoked,
                    onlyStarred = wantStarred,
                    onlyUnread = wantUnread,
                    hasReminder = wantReminder,
                )
                if (hits.isEmpty()) {
                    AssistantAnswer(
                        headline = "All clear$suffix",
                        detail = "Scam Guard found no matching ${qualifierPrefix}suspicious alerts in this range.",
                        suggestedFilter = suggested,
                        dateLabel = window?.label,
                    )
                } else {
                    val noun = if (hits.size == 1) "alert" else "alerts"
                    AssistantAnswer(
                        headline = "${hits.size} ${qualifierPrefix}suspicious $noun flagged$suffix",
                        detail = "Check these locally before tapping any links. Trusted senders are excluded.",
                        matches = hits.take(6),
                        suggestedFilter = suggested,
                        dateLabel = window?.label,
                    )
                }
            }

            wantFinance -> {
                val hits = scoped.filter { NotificationClassifier.classify(it) == SignalKind.FINANCE }
                val noun = if (hits.size == 1) "finance alert" else "finance alerts"
                AssistantAnswer(
                    headline = "${hits.size} $qualifierPrefix$noun found$suffix",
                    detail = if (hits.isEmpty()) {
                        "No banking, payment, or receipt alerts matched in this range."
                    } else {
                        "Detected locally from payment keywords and currency amounts."
                    },
                    matches = hits.take(6),
                    suggestedFilter = HistoryFilter(
                        from = window?.from,
                        to = window?.to,
                        signalKind = SignalKind.FINANCE,
                        onlyRevoked = wantRevoked,
                        onlyStarred = wantStarred,
                        onlyUnread = wantUnread,
                        hasReminder = wantReminder,
                    ),
                    dateLabel = window?.label,
                )
            }

            wantDelivery -> {
                val hits = scoped.filter { NotificationClassifier.classify(it) == SignalKind.DELIVERY }
                val noun = if (hits.size == 1) "order alert" else "order alerts"
                AssistantAnswer(
                    headline = "${hits.size} $qualifierPrefix$noun found$suffix",
                    detail = if (hits.isEmpty()) {
                        "No order, shipping, or delivery alerts matched in this range."
                    } else {
                        "Detected locally from shipping and tracking keywords."
                    },
                    matches = hits.take(6),
                    suggestedFilter = HistoryFilter(
                        from = window?.from,
                        to = window?.to,
                        signalKind = SignalKind.DELIVERY,
                        onlyRevoked = wantRevoked,
                        onlyStarred = wantStarred,
                        onlyUnread = wantUnread,
                        hasReminder = wantReminder,
                    ),
                    dateLabel = window?.label,
                )
            }

            wantPromo -> {
                val hits = scoped.filter { NotificationClassifier.classify(it) == SignalKind.PROMO }
                val noun = if (hits.size == 1) "promo" else "promos"
                AssistantAnswer(
                    headline = "${hits.size} $qualifierPrefix$noun found$suffix",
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
                        onlyRevoked = wantRevoked,
                        onlyStarred = wantStarred,
                        onlyUnread = wantUnread,
                        hasReminder = wantReminder,
                    ),
                    dateLabel = window?.label,
                )
            }

            wantRevoked -> {
                val suggested = HistoryFilter(
                    from = window?.from,
                    to = window?.to,
                    onlyRevoked = true,
                    onlyStarred = wantStarred,
                    onlyUnread = wantUnread,
                    hasReminder = wantReminder,
                )
                if (scoped.isEmpty()) {
                    AssistantAnswer(
                        headline = "No ${qualifierPrefix.trim()} alerts$suffix",
                        detail = "No notifications removed or replaced by an app matched in this range.",
                        suggestedFilter = suggested,
                        dateLabel = window?.label,
                    )
                } else {
                    val count = scoped.size
                    val noun = if (count == 1) "alert" else "alerts"
                    AssistantAnswer(
                        headline = "$count $qualifierPrefix$noun$suffix",
                        detail = "Kept locally after the app cleared or replaced them.",
                        matches = scoped.take(6),
                        suggestedFilter = suggested,
                        dateLabel = window?.label,
                    )
                }
            }

            wantReminder -> {
                val dueWindow = if (todayRegex.containsMatchIn(lower)) {
                    val anchorDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                    val todayStart = anchorDate.atStartOfDay(zone).toInstant().toEpochMilli()
                    val todayEnd = anchorDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                    TimeWindow("Today", todayStart, todayEnd)
                } else {
                    window
                }
                val dueScoped = records
                    .asSequence()
                    .filter { rec -> rec.remindAt != null }
                    .filter { rec -> !wantRevoked || rec.wasRevoked }
                    .filter { rec -> !wantStarred || rec.starred }
                    .filter { rec -> !wantUnread || !rec.isRead }
                    .filter { rec ->
                        val remindAt = rec.remindAt ?: return@filter false
                        dueWindow == null || remindAt in dueWindow.from..dueWindow.to
                    }
                    .sortedBy { it.remindAt ?: Long.MAX_VALUE }
                    .toList()
                val dueSuffix = dueWindow?.let { " (${it.label.lowercase(Locale.getDefault())})" }.orEmpty()
                val suggested = HistoryFilter(
                    hasReminder = true,
                    onlyRevoked = wantRevoked,
                    onlyStarred = wantStarred,
                    onlyUnread = wantUnread,
                )
                if (dueScoped.isEmpty()) {
                    AssistantAnswer(
                        headline = "No reminders found$dueSuffix",
                        detail = "Set a local follow-up reminder from any notification's detail sheet.",
                        suggestedFilter = suggested,
                        dateLabel = dueWindow?.label,
                    )
                } else {
                    val noun = if (dueScoped.size == 1) "reminder" else "reminders"
                    AssistantAnswer(
                        headline = "${dueScoped.size} $noun scheduled$dueSuffix",
                        detail = "Sorted soonest / overdue first.",
                        matches = dueScoped.take(6),
                        suggestedFilter = suggested,
                        dateLabel = dueWindow?.label,
                    )
                }
            }

            wantStarred || wantUnread -> {
                val noun = if (scoped.size == 1) "notification" else "notifications"
                AssistantAnswer(
                    headline = "${scoped.size} $qualifierPrefix$noun$suffix",
                    detail = if (scoped.isEmpty()) {
                        "No matching notifications in this range."
                    } else {
                        "Sorted from newest to oldest."
                    },
                    matches = scoped.take(6),
                    suggestedFilter = HistoryFilter(
                        from = window?.from,
                        to = window?.to,
                        onlyStarred = wantStarred,
                        onlyUnread = wantUnread,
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
            lastQuarterRegex.containsMatchIn(lower) ->
                lastQuarterRegex to TimeWindow("Last 90d", now - 90L * dayMs, now)
            allTimeRegex.containsMatchIn(lower) ->
                return null to lower.replace(allTimeRegex, " ").trim()
            else -> null
        }

        return if (match != null) {
            match.second to lower.replace(match.first, " ").trim()
        } else {
            null to lower
        }
    }
}
