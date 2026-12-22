package com.notifvault.app.util

import com.notifvault.app.data.HistoryFilter
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

enum class SearchChipKind {
    TYPE,
    APP,
    FROM,
    HAS,
    FLAG,
    DATE,
}

data class ActiveSearchChip(
    val id: String,
    val label: String,
    val kind: SearchChipKind,
)

data class SearchSuggestion(
    val token: String,
    val label: String,
    val hint: String,
)

data class ParsedSearchInput(
    val filterPatch: HistoryFilter,
    val dateLabel: String?,
    val hasDatePatch: Boolean,
    val remainingText: String,
    val recognizedCount: Int,
)

/**
 * Deterministic offline structured token parser for Noticifai search.
 * Converts typed tokens (e.g. type:otp, has:link, app:whatsapp, from:alice, date:7d)
 * into interactive [HistoryFilter] fields and removable chips — zero AI claims.
 */
object SearchQueryParser {

    val allSuggestions: List<SearchSuggestion> = listOf(
        SearchSuggestion("type:otp", "type:otp", "Verification codes & security"),
        SearchSuggestion("type:finance", "type:finance", "Banking, payments & receipts"),
        SearchSuggestion("type:delivery", "type:delivery", "Orders & package tracking"),
        SearchSuggestion("type:messages", "type:messages", "Direct & group chats"),
        SearchSuggestion("type:flagged", "type:flagged", "Scam Guard warnings"),
        SearchSuggestion("type:recovered", "type:recovered", "Cleared or unsent alerts"),
        SearchSuggestion("type:promos", "type:promos", "Deals & promotional alerts"),
        SearchSuggestion("has:link", "has:link", "Contains a URL"),
        SearchSuggestion("has:phone", "has:phone", "Contains a phone number"),
        SearchSuggestion("has:email", "has:email", "Contains an email"),
        SearchSuggestion("has:note", "has:note", "Has your private note"),
        SearchSuggestion("has:otp", "has:otp", "Contains a verification code"),
        SearchSuggestion("has:image", "has:image", "Included an image"),
        SearchSuggestion("has:reminder", "has:reminder", "Has a follow-up reminder"),
        SearchSuggestion("is:unread", "is:unread", "Unread only"),
        SearchSuggestion("is:starred", "is:starred", "Starred only"),
        SearchSuggestion("date:today", "date:today", "Since midnight"),
        SearchSuggestion("date:yesterday", "date:yesterday", "Previous calendar day"),
        SearchSuggestion("date:7d", "date:7d", "Last 7 days"),
        SearchSuggestion("date:30d", "date:30d", "Last 30 days"),
        SearchSuggestion("app:", "app:", "Filter by app name/package"),
        SearchSuggestion("from:", "from:", "Filter by sender or group"),
    )

    private val knownTokenKeys = setOf(
        "type", "category", "cat", "has", "is", "unread", "starred",
        "flagged", "recovered", "revoked", "note", "notes", "remind", "reminder",
        "app", "from", "sender", "date", "when",
    )

    /**
     * Strips a trailing incomplete token like `type:ot` or `has:` when computing the live
     * free-text query so typing a token does not trigger wasted DB decrypt scans or flash
     * "Nothing found" before the user finishes typing.
     */
    fun stripTrailingIncompleteToken(input: String): String {
        val trimmed = input.trimEnd()
        if (trimmed.isEmpty()) return ""
        val lastToken = trimmed.substringAfterLast(' ')
        val colonIdx = lastToken.indexOf(':')
        if (colonIdx > 0) {
            val key = lastToken.substring(0, colonIdx).lowercase(Locale.ROOT)
            if (key in knownTokenKeys) {
                return if (trimmed.contains(' ')) trimmed.substringBeforeLast(' ').trim() else ""
            }
        }
        return trimmed
    }

    // Matches key:"quoted value" OR key:value
    private val tokenRegex = Regex("""\b([a-zA-Z]+):(?:"([^"]+)"|([^\s]+))""")

    /**
     * Parses completed tokens inside [input] and merges them onto [base].
     * When [onlyCompleted] is true (live typing), trailing partial tokens without a
     * space are left in [remainingText] so users can finish typing smoothly.
     */
    fun parse(
        input: String,
        base: HistoryFilter,
        onlyCompleted: Boolean = false,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): ParsedSearchInput {
        if (input.isBlank()) {
            return ParsedSearchInput(base, null, false, "", 0)
        }

        var next = base
        var dateLabel: String? = null
        var hasDatePatch = false
        var count = 0
        val keptParts = mutableListOf<String>()
        var cursor = 0

        for (match in tokenRegex.findAll(input)) {
            val range = match.range
            val isTrailing = range.last == input.lastIndex && !input.endsWith(" ")
            val before = input.substring(cursor, range.first)
            if (before.isNotBlank()) keptParts += before.trim()

            if (onlyCompleted && isTrailing) {
                keptParts += match.value
                cursor = range.last + 1
                continue
            }

            val key = match.groupValues[1].lowercase(Locale.ROOT)
            val value = match.groupValues[2].ifEmpty { match.groupValues[3] }.trim()
            val valueLower = value.lowercase(Locale.ROOT)
            var matched = true

            when (key) {
                "type", "category", "cat" -> when (valueLower) {
                    "otp", "code", "codes", "security", "2fa" -> {
                        next = next.copy(signalKind = SignalKind.SECURITY, onlyFlagged = false, onlyRevoked = false)
                    }
                    "message", "messages", "msg", "chat", "chats" -> {
                        next = next.copy(signalKind = SignalKind.MESSAGE, onlyFlagged = false, onlyRevoked = false)
                    }
                    "finance", "banking", "bank", "money", "pay", "payments" -> {
                        next = next.copy(signalKind = SignalKind.FINANCE, onlyFlagged = false, onlyRevoked = false)
                    }
                    "delivery", "order", "orders", "shopping", "shipping", "parcel", "package" -> {
                        next = next.copy(signalKind = SignalKind.DELIVERY, onlyFlagged = false, onlyRevoked = false)
                    }
                    "promo", "promos", "deal", "deals", "offer", "offers" -> {
                        next = next.copy(signalKind = SignalKind.PROMO, onlyFlagged = false, onlyRevoked = false)
                    }
                    "general", "other" -> {
                        next = next.copy(signalKind = SignalKind.GENERAL, onlyFlagged = false, onlyRevoked = false)
                    }
                    "flagged", "scam", "scams", "risk", "risky", "suspicious" -> {
                        next = next.copy(signalKind = null, onlyFlagged = true, onlyRevoked = false)
                    }
                    "recovered", "revoked", "deleted", "unsent" -> {
                        next = next.copy(signalKind = null, onlyFlagged = false, onlyRevoked = true)
                    }
                    else -> matched = false
                }

                "has" -> when (valueLower) {
                    "link", "links", "url", "urls" -> next = next.copy(hasLink = true)
                    "phone", "phones", "number", "numbers", "tel" -> next = next.copy(hasPhone = true)
                    "email", "emails", "mail" -> next = next.copy(hasEmail = true)
                    "note", "notes" -> next = next.copy(hasNote = true)
                    "otp", "code", "codes" -> next = next.copy(hasOtp = true)
                    "image", "img", "photo" -> next = next.copy(hasImage = true)
                    "reminder", "reminders", "remind", "alarm" -> next = next.copy(hasReminder = true)
                    else -> matched = false
                }

                "is" -> when (valueLower) {
                    "unread" -> next = next.copy(onlyUnread = true)
                    "starred", "star", "pinned" -> next = next.copy(onlyStarred = true)
                    "flagged", "scam", "risky" -> next = next.copy(onlyFlagged = true, signalKind = null, onlyRevoked = false)
                    "recovered", "revoked", "deleted" -> next = next.copy(onlyRevoked = true, signalKind = null, onlyFlagged = false)
                    "note", "noted" -> next = next.copy(hasNote = true)
                    "reminded", "reminder", "scheduled" -> next = next.copy(hasReminder = true)
                    else -> matched = false
                }

                "unread" -> if (valueLower == "true" || valueLower == "1" || valueLower == "yes") {
                    next = next.copy(onlyUnread = true)
                } else matched = false

                "starred" -> if (valueLower == "true" || valueLower == "1" || valueLower == "yes") {
                    next = next.copy(onlyStarred = true)
                } else matched = false

                "flagged" -> if (valueLower == "true" || valueLower == "1" || valueLower == "yes") {
                    next = next.copy(onlyFlagged = true, signalKind = null, onlyRevoked = false)
                } else matched = false

                "recovered", "revoked" -> if (valueLower == "true" || valueLower == "1" || valueLower == "yes") {
                    next = next.copy(onlyRevoked = true, signalKind = null, onlyFlagged = false)
                } else matched = false

                "note", "notes" -> if (valueLower == "true" || valueLower == "1" || valueLower == "yes") {
                    next = next.copy(hasNote = true)
                } else matched = false

                "remind", "reminder" -> if (valueLower == "true" || valueLower == "1" || valueLower == "yes") {
                    next = next.copy(hasReminder = true)
                } else matched = false

                "app" -> if (value.isNotEmpty()) {
                    next = next.copy(appQuery = value)
                } else matched = false

                "from", "sender" -> if (value.isNotEmpty()) {
                    next = next.copy(senderQuery = value)
                } else matched = false

                "date", "when" -> {
                    val window = parseDateToken(valueLower, now, zone)
                    if (window != null) {
                        next = next.copy(from = window.first, to = window.second)
                        dateLabel = window.third
                        hasDatePatch = true
                    } else {
                        matched = false
                    }
                }

                else -> matched = false
            }

            if (matched) {
                count++
            } else {
                keptParts += match.value
            }
            cursor = range.last + 1
        }

        if (cursor < input.length) {
            val tail = input.substring(cursor)
            if (tail.isNotBlank()) keptParts += tail.trim()
        }

        return ParsedSearchInput(
            filterPatch = next,
            dateLabel = dateLabel,
            hasDatePatch = hasDatePatch,
            remainingText = keptParts.joinToString(" ").trim(),
            recognizedCount = count,
        )
    }

    /** Returns Triple(from, to, label) or null if unrecognized. `all` returns (null, null, null). */
    fun parseDateToken(
        valueLower: String,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Triple<Long?, Long?, String?>? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val hourMs = 60L * 60L * 1000L
        val dayMs = 24L * hourMs
        return when (valueLower) {
            "all", "any", "ever" -> Triple(null, null, null)
            "today" -> Triple(todayStart, now, "Today")
            "yesterday" -> {
                val yesterdayStart = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                Triple(yesterdayStart, todayStart - 1L, "Yesterday")
            }
            "1h", "hour" -> Triple(now - hourMs, now, "Last 1h")
            "24h", "day", "1d" -> Triple(now - dayMs, now, "Last 24h")
            "7d", "week" -> Triple(now - 7L * dayMs, now, "Last 7d")
            "30d", "month" -> Triple(now - 30L * dayMs, now, "Last 30d")
            "90d", "quarter" -> Triple(now - 90L * dayMs, now, "Last 90d")
            else -> null
        }
    }

    /** Context-aware token suggestions for the currently typed search box text. */
    fun suggestionsFor(currentInput: String): List<SearchSuggestion> {
        val lastWord = currentInput.substringAfterLast(' ').lowercase(Locale.ROOT)
        if (lastWord.isEmpty()) {
            return listOf(
                allSuggestions.first { it.token == "type:otp" },
                allSuggestions.first { it.token == "type:finance" },
                allSuggestions.first { it.token == "type:delivery" },
                allSuggestions.first { it.token == "has:link" },
                allSuggestions.first { it.token == "has:phone" },
                allSuggestions.first { it.token == "has:note" },
                allSuggestions.first { it.token == "type:flagged" },
                allSuggestions.first { it.token == "type:recovered" },
            )
        }
        return allSuggestions
            .filter {
                it.token.lowercase(Locale.ROOT).startsWith(lastWord) ||
                    it.label.lowercase(Locale.ROOT).contains(lastWord)
            }
            .take(8)
    }

    /** Materializes active structured constraints into removable UI chips. */
    fun activeChips(filter: HistoryFilter, dateLabel: String?): List<ActiveSearchChip> = buildList {
        if (filter.appQuery.isNotBlank()) {
            add(ActiveSearchChip("app", "App: ${filter.appQuery}", SearchChipKind.APP))
        }
        if (filter.senderQuery.isNotBlank()) {
            add(ActiveSearchChip("from", "From: ${filter.senderQuery}", SearchChipKind.FROM))
        }
        if (filter.hasLink) add(ActiveSearchChip("has_link", "Has: Link", SearchChipKind.HAS))
        if (filter.hasPhone) add(ActiveSearchChip("has_phone", "Has: Phone", SearchChipKind.HAS))
        if (filter.hasEmail) add(ActiveSearchChip("has_email", "Has: Email", SearchChipKind.HAS))
        if (filter.hasNote) add(ActiveSearchChip("has_note", "Has: Note", SearchChipKind.HAS))
        if (filter.hasOtp) add(ActiveSearchChip("has_otp", "Has: OTP", SearchChipKind.HAS))
        if (filter.hasImage) add(ActiveSearchChip("has_image", "Has: Image", SearchChipKind.HAS))
        if (filter.hasReminder) add(ActiveSearchChip("has_reminder", "Has: Reminder", SearchChipKind.HAS))
        if (filter.onlyUnread) add(ActiveSearchChip("unread", "Unread", SearchChipKind.FLAG))
        if (filter.onlyStarred) add(ActiveSearchChip("starred", "Starred", SearchChipKind.FLAG))
        if (filter.hideQuietHours) add(ActiveSearchChip("hide_quiet", "Hide quiet", SearchChipKind.FLAG))
        if (filter.from != null) {
            add(ActiveSearchChip("date", dateLabel ?: "Date range", SearchChipKind.DATE))
        }
    }

    fun removeChip(filter: HistoryFilter, chipId: String): HistoryFilter = when (chipId) {
        "app" -> filter.copy(appQuery = "")
        "from" -> filter.copy(senderQuery = "")
        "has_link" -> filter.copy(hasLink = false)
        "has_phone" -> filter.copy(hasPhone = false)
        "has_email" -> filter.copy(hasEmail = false)
        "has_note" -> filter.copy(hasNote = false)
        "has_otp" -> filter.copy(hasOtp = false)
        "has_image" -> filter.copy(hasImage = false)
        "has_reminder" -> filter.copy(hasReminder = false)
        "unread" -> filter.copy(onlyUnread = false)
        "starred" -> filter.copy(onlyStarred = false)
        "hide_quiet" -> filter.copy(hideQuietHours = false)
        "date" -> filter.copy(from = null, to = null)
        else -> filter
    }

    /** Human-readable matching caption, e.g. "Matching: OTP · Has: Link · Last 7d · 4 results". */
    fun matchingCaption(filter: HistoryFilter, dateLabel: String?, matchCount: Int): String {
        val parts = buildList {
            filter.signalKind?.let { add(it.label) }
            if (filter.onlyFlagged) add("Flagged")
            if (filter.onlyRevoked) add("Recovered")
            if (filter.appQuery.isNotBlank()) add("App: ${filter.appQuery}")
            if (filter.senderQuery.isNotBlank()) add("From: ${filter.senderQuery}")
            if (filter.hasLink) add("Has link")
            if (filter.hasPhone) add("Has phone")
            if (filter.hasEmail) add("Has email")
            if (filter.hasNote) add("Has note")
            if (filter.hasOtp) add("Has OTP")
            if (filter.hasImage) add("Has image")
            if (filter.hasReminder) add("Has reminder")
            if (filter.onlyUnread) add("Unread")
            if (filter.onlyStarred) add("Starred")
            if (filter.hideQuietHours) add("Hide quiet")
            if (filter.packages.isNotEmpty()) add("${filter.packages.size} app(s)")
            if (filter.text.isNotBlank()) add("\"${filter.text.trim()}\"")
            if (filter.from != null) add(dateLabel ?: "Date range")
        }
        val noun = if (matchCount == 1) "match" else "matches"
        return if (parts.isEmpty()) {
            "$matchCount $noun"
        } else {
            "Matching: ${parts.joinToString(" · ")} · $matchCount $noun"
        }
    }
}
