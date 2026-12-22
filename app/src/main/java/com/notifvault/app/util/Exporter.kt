package com.notifvault.app.util

import com.notifvault.app.data.NotificationRecord
import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Turns vault records into files the user can keep elsewhere.
 *
 * Exports are streamed as UTF-8 text and handed to Android's document picker,
 * so the user chooses the destination and the app never needs storage permissions.
 */
object Exporter {

    enum class Format(val extension: String, val mimeType: String) {
        CSV("csv", "text/csv"),
        JSON("json", "application/json"),
    }

    private val fileStampFormat = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)
    private val isoFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

    fun fileName(format: Format, prefix: String = "noticifai"): String =
        "$prefix-${fileStampFormat.format(Instant.now().atZone(ZoneId.systemDefault()))}.${format.extension}"

    fun writeTo(records: List<NotificationRecord>, format: Format, out: OutputStream) {
        BufferedWriter(OutputStreamWriter(out, StandardCharsets.UTF_8)).use { writer ->
            when (format) {
                Format.CSV -> writeCsv(records, writer)
                Format.JSON -> writeJson(records, writer)
            }
            writer.flush()
        }
    }

    fun render(records: List<NotificationRecord>, format: Format): String = when (format) {
        Format.CSV -> buildString { writeCsv(records, this) }
        Format.JSON -> buildString { writeJson(records, this) }
    }

    // -------------------------------------------------------------------- CSV

    private fun writeCsv(records: List<NotificationRecord>, out: Appendable) {
        out.append(
            "timestamp,app,package,title,sender,conversation,body,sub_text,actions," +
                "channel,category,is_ongoing,is_read,starred,during_quiet_hours,was_revoked,revoked_at,remind_at,note\n",
        )
        records.forEach { r ->
            val cells = listOf(
                iso(r.postedAt),
                r.appLabel,
                r.packageName,
                r.title,
                r.sender,
                r.conversationTitle,
                r.body,
                r.subText,
                r.actions,
                r.channelId,
                r.category,
                r.isOngoing.toString(),
                r.isRead.toString(),
                r.starred.toString(),
                r.duringQuietHours.toString(),
                r.wasRevoked.toString(),
                r.revokedAt?.let(::iso),
                r.remindAt?.let(::iso),
                r.note,
            )
            out.append(cells.joinToString(",") { escapeCsv(it) })
            out.append('\n')
        }
    }

    /**
     * Quotes a CSV cell, doubling embedded quotes and neutralizing leading
     * formula-trigger characters (=, +, -, @, tab, CR) from untrusted senders.
     */
    private fun escapeCsv(value: String?): String {
        val raw = value.orEmpty()
        val safe = if (raw.isNotEmpty() && raw[0] in FORMULA_PREFIXES) "'$raw" else raw
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    private val FORMULA_PREFIXES = charArrayOf('=', '+', '-', '@', '\t', '\r')

    // ------------------------------------------------------------------- JSON

    private fun writeJson(records: List<NotificationRecord>, out: Appendable) {
        out.append("{\n")
        out.append("  \"generator\": \"Noticifai\",\n")
        out.append("  \"exported_at\": \"${iso(System.currentTimeMillis())}\",\n")
        out.append("  \"count\": ${records.size},\n")
        out.append("  \"notifications\": [\n")
        records.forEachIndexed { index, r ->
            out.append("    {")
            out.append("\"timestamp\": \"${iso(r.postedAt)}\", ")
            out.append("\"app\": ${jsonString(r.appLabel)}, ")
            out.append("\"package\": ${jsonString(r.packageName)}, ")
            out.append("\"title\": ${jsonString(r.title)}, ")
            out.append("\"sender\": ${jsonString(r.sender)}, ")
            out.append("\"conversation\": ${jsonString(r.conversationTitle)}, ")
            out.append("\"body\": ${jsonString(r.body)}, ")
            out.append("\"sub_text\": ${jsonString(r.subText)}, ")
            out.append("\"actions\": ${jsonString(r.actions)}, ")
            out.append("\"channel\": ${jsonString(r.channelId)}, ")
            out.append("\"category\": ${jsonString(r.category)}, ")
            out.append("\"is_ongoing\": ${r.isOngoing}, ")
            out.append("\"is_read\": ${r.isRead}, ")
            out.append("\"starred\": ${r.starred}, ")
            out.append("\"during_quiet_hours\": ${r.duringQuietHours}, ")
            out.append("\"was_revoked\": ${r.wasRevoked}, ")
            out.append("\"revoked_at\": ${jsonString(r.revokedAt?.let(::iso))}, ")
            out.append("\"remind_at\": ${jsonString(r.remindAt?.let(::iso))}, ")
            out.append("\"note\": ${jsonString(r.note)}")
            out.append("}")
            if (index != records.lastIndex) out.append(',')
            out.append('\n')
        }
        out.append("  ]\n")
        out.append("}\n")
    }

    /** Quotes a JSON string, escaping the characters JSON requires. */
    private fun jsonString(value: String?): String {
        if (value == null) return "null"
        val sb = StringBuilder("\"")
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch < ' ') sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        return sb.append('"').toString()
    }

    // ------------------------------------------------------------------ dates

    private fun iso(epochMillis: Long): String =
        isoFormat.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
}
