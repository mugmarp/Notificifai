package com.notifvault.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.notifvault.app.util.NotificationClassifier
import com.notifvault.app.util.VaultCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * The local vault: a SQLite database holding captured notifications with
 * sensitive text fields encrypted at rest via AES-256-GCM (AndroidKeyStore).
 *
 * Everything is local. No network permission is declared anywhere in this app.
 */
class VaultDb private constructor(
    context: Context,
    private val crypto: VaultCrypto,
    dbName: String? = DB_NAME,
) : SQLiteOpenHelper(context.applicationContext, dbName, null, DB_VERSION) {

    /**
     * Bumped on every write. The UI collects this and re-queries, which is how
     * new notifications appear in the History list without a manual refresh.
     */
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision

    // ThreadFactory, not a lambda: ExecutorService has many methods, so it
    // cannot be SAM-converted.
    private val writeExecutor: java.util.concurrent.ExecutorService =
        java.util.concurrent.Executors.newSingleThreadExecutor(
            java.util.concurrent.ThreadFactory { runnable ->
                Thread(runnable, "vault-writer").apply { isDaemon = true }
            },
        )

    private fun touch() {
        _revision.update { it + 1 }
    }

    // ------------------------------------------------------------- lifecycle

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                id               INTEGER PRIMARY KEY AUTOINCREMENT,
                sbn_key          TEXT    NOT NULL UNIQUE,
                package_name     TEXT    NOT NULL,
                app_label        TEXT    NOT NULL,
                title            TEXT    NOT NULL DEFAULT '',
                body             TEXT    NOT NULL DEFAULT '',
                sub_text         TEXT,
                sender           TEXT,
                conversation     TEXT,
                group_key        TEXT,
                posted_at        INTEGER NOT NULL,
                is_ongoing       INTEGER NOT NULL DEFAULT 0,
                is_clearable     INTEGER NOT NULL DEFAULT 1,
                channel_id       TEXT,
                category         TEXT,
                has_image        INTEGER NOT NULL DEFAULT 0,
                actions          TEXT    NOT NULL DEFAULT '',
                remote_inputs    INTEGER NOT NULL DEFAULT 0,
                during_quiet     INTEGER NOT NULL DEFAULT 0,
                is_read          INTEGER NOT NULL DEFAULT 0,
                starred          INTEGER NOT NULL DEFAULT 0,
                was_revoked      INTEGER NOT NULL DEFAULT 0,
                revoked_at       INTEGER,
                note             TEXT,
                remind_at        INTEGER
            )
            """.trimIndent(),
        )
        // The History list is always ordered newest-first and is almost always
        // scoped to one app, so both columns get an index.
        db.execSQL("CREATE INDEX idx_posted_at ON $TABLE (posted_at DESC)")
        db.execSQL("CREATE INDEX idx_package ON $TABLE (package_name, posted_at DESC)")
        db.execSQL("CREATE INDEX idx_starred ON $TABLE (starred, posted_at DESC)")
        db.execSQL("CREATE INDEX idx_revoked ON $TABLE (was_revoked, posted_at DESC)")
        db.execSQL("CREATE INDEX idx_remind_at ON $TABLE (remind_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN was_revoked INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN revoked_at INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_revoked ON $TABLE (was_revoked, posted_at DESC)")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN note TEXT")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN remind_at INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_remind_at ON $TABLE (remind_at)")
        }
    }

    // ------------------------------------------------------------------ write

    /**
     * Inserts a notification, or refreshes the existing row with the same key.
     *
     * Apps routinely post the *same* notification several times (a progress
     * update, a re-fired message, a redelivered push), and each re-post arrives
     * here as another callback with an unchanged key. Upserting on that key
     * keeps one row per real-world notification instead of a pile of duplicates.
     */
    private fun <T> runWriteSync(block: () -> T): T =
        writeExecutor.submit(java.util.concurrent.Callable { block() }).get()

    fun saveAsync(record: NotificationRecord) {
        writeExecutor.execute {
            try {
                saveSyncInternal(record, preserveReadState = true)
            } catch (e: Exception) {
                android.util.Log.e(TAG, "saveAsync failed", e)
            }
        }
    }

    fun saveSync(record: NotificationRecord, preserveReadState: Boolean = true) {
        runWriteSync { saveSyncInternal(record, preserveReadState) }
    }

    private fun saveSyncInternal(record: NotificationRecord, preserveReadState: Boolean) {
        // Encrypt incoming text before acquiring the SQLite write lock so Keystore
        // work does not block concurrent readers or writers.
        val encTitle = crypto.encrypt(record.title).orEmpty()
        val encBody = crypto.encrypt(record.body).orEmpty()
        val encSubText = crypto.encrypt(record.subText)
        val encSender = crypto.encrypt(record.sender)
        val encConversation = crypto.encrypt(record.conversationTitle)
        val encNote = record.note?.trim()?.takeIf { it.isNotEmpty() }?.let { crypto.encrypt(it) }

        val db = writableDatabase
        db.beginTransaction()
        try {
            var existingId: Long? = null
            var oldRawTitle = ""
            var oldRawBody = ""
            var oldRawSubText: String? = null
            var oldRawSender: String? = null
            var oldRawConversation: String? = null
            var oldTitle: String? = null
            var oldBody: String? = null
            var oldSubText: String? = null
            var oldSender: String? = null
            var oldConversation: String? = null
            var oldPostedAt = record.postedAt
            var oldHasImage = 0
            var oldActions = ""
            var oldRemoteInputs = 0
            var oldRead = 0
            var oldStarred = 0
            var oldWasRevoked = 0
            var oldRevokedAt: Long? = null

            db.rawQuery(
                "SELECT id, title, body, sub_text, sender, conversation, posted_at, has_image, " +
                    "actions, remote_inputs, is_read, starred, was_revoked, revoked_at " +
                    "FROM $TABLE WHERE sbn_key = ? LIMIT 1",
                arrayOf(record.key),
            ).use { c ->
                if (c.moveToFirst()) {
                    existingId = c.getLong(0)
                    oldRawTitle = c.getString(1)
                    oldRawBody = c.getString(2)
                    oldRawSubText = if (c.isNull(3)) null else c.getString(3)
                    oldRawSender = if (c.isNull(4)) null else c.getString(4)
                    oldRawConversation = if (c.isNull(5)) null else c.getString(5)
                    oldTitle = crypto.decrypt(oldRawTitle).orEmpty()
                    oldBody = crypto.decrypt(oldRawBody).orEmpty()
                    oldSubText = crypto.decrypt(oldRawSubText)
                    oldSender = crypto.decrypt(oldRawSender)
                    oldConversation = crypto.decrypt(oldRawConversation)
                    oldPostedAt = c.getLong(6)
                    oldHasImage = c.getInt(7)
                    oldActions = c.getString(8)
                    oldRemoteInputs = c.getInt(9)
                    oldRead = c.getInt(10)
                    oldStarred = c.getInt(11)
                    oldWasRevoked = c.getInt(12)
                    oldRevokedAt = if (c.isNull(13)) null else c.getLong(13)
                }
            }

            // If a messaging app replaces a real message with a "This message was deleted"
            // placeholder under the same notification key, keep the original captured text
            // and metadata and flag the row as recovered so nothing is lost.
            val incomingIsDeletionNotice = existingId != null &&
                isDeletionPlaceholder(record.body) &&
                !oldBody.isNullOrBlank() &&
                !isDeletionPlaceholder(oldBody.orEmpty())

            val keepOldTitle = incomingIsDeletionNotice && !oldTitle.isNullOrBlank()
            val effectiveTitle = if (keepOldTitle) oldTitle.orEmpty() else record.title
            val effectiveBody = if (incomingIsDeletionNotice) oldBody.orEmpty() else record.body
            val effectiveSender = if (incomingIsDeletionNotice && oldSender != null) oldSender else record.sender
            val effectivePostedAt = if (incomingIsDeletionNotice) oldPostedAt else record.postedAt
            val effectiveHasImage = if (incomingIsDeletionNotice) oldHasImage else if (record.hasImage) 1 else 0
            val effectiveActions = if (incomingIsDeletionNotice && record.actions.isBlank()) oldActions else record.actions
            val effectiveRemoteInputs = if (incomingIsDeletionNotice && record.remoteInputCount == 0) oldRemoteInputs else record.remoteInputCount

            val outTitle = if (keepOldTitle) {
                if (crypto.isEncrypted(oldRawTitle)) oldRawTitle else crypto.encrypt(oldTitle).orEmpty()
            } else encTitle
            val outBody = if (incomingIsDeletionNotice) {
                if (crypto.isEncrypted(oldRawBody)) oldRawBody else crypto.encrypt(oldBody).orEmpty()
            } else encBody
            val outSubText = if (incomingIsDeletionNotice && oldSubText != null) {
                if (crypto.isEncrypted(oldRawSubText)) oldRawSubText else crypto.encrypt(oldSubText)
            } else encSubText
            val outSender = if (incomingIsDeletionNotice && oldSender != null) {
                if (crypto.isEncrypted(oldRawSender)) oldRawSender else crypto.encrypt(oldSender)
            } else encSender
            val outConversation = if (incomingIsDeletionNotice && oldConversation != null) {
                if (crypto.isEncrypted(oldRawConversation)) oldRawConversation else crypto.encrypt(oldConversation)
            } else encConversation

            val values = ContentValues().apply {
                put("sbn_key", record.key)
                put("package_name", record.packageName)
                put("app_label", record.appLabel)
                put("title", outTitle)
                put("body", outBody)
                put("sub_text", outSubText)
                put("sender", outSender)
                put("conversation", outConversation)
                put("group_key", record.groupKey)
                put("posted_at", effectivePostedAt)
                put("is_ongoing", if (record.isOngoing) 1 else 0)
                put("is_clearable", if (record.isClearable) 1 else 0)
                put("channel_id", record.channelId)
                put("category", record.category)
                put("has_image", effectiveHasImage)
                put("actions", effectiveActions)
                put("remote_inputs", effectiveRemoteInputs)
                put("during_quiet", if (record.duringQuietHours) 1 else 0)
            }

            val id = existingId
            if (id == null) {
                values.put("is_read", if (record.isRead) 1 else 0)
                values.put("starred", if (record.starred) 1 else 0)
                values.put("was_revoked", if (record.wasRevoked) 1 else 0)
                if (record.revokedAt != null) values.put("revoked_at", record.revokedAt)
                if (encNote != null) {
                    values.put(COLUMN_NOTE, encNote)
                }
                if (record.remindAt != null) {
                    values.put(COLUMN_REMIND_AT, record.remindAt)
                }
                db.insertOrThrow(TABLE, null, values)
            } else {
                val contentChanged = oldTitle != effectiveTitle ||
                    oldBody != effectiveBody ||
                    oldSender != effectiveSender
                val keepRead = if (preserveReadState || !contentChanged) {
                    oldRead
                } else {
                    if (record.isRead) 1 else 0
                }
                values.put("is_read", keepRead)
                values.put("starred", oldStarred)
                val nowRevoked = oldWasRevoked == 1 || incomingIsDeletionNotice || record.wasRevoked
                values.put("was_revoked", if (nowRevoked) 1 else 0)
                val revokedTimestamp = oldRevokedAt
                    ?: if (incomingIsDeletionNotice) System.currentTimeMillis() else record.revokedAt
                if (revokedTimestamp != null) values.put("revoked_at", revokedTimestamp)
                db.update(TABLE, values, "id = ?", arrayOf(id.toString()))
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        touch()
    }

    /**
     * Writes one of the two boolean columns. The column name is a constant
     * chosen by the two wrappers below, never anything from a query string or
     * a user-facing value, so it cannot be steered by input.
     */
    private fun setFlagAsync(id: Long, column: String, value: Boolean) {
        writeExecutor.execute {
            try {
                val values = ContentValues().apply { put(column, if (value) 1 else 0) }
                writableDatabase.update(TABLE, values, "id = ?", arrayOf(id.toString()))
                touch()
            } catch (e: Exception) { /* ignore */ }
        }
    }

    fun setStarred(id: Long, value: Boolean) = setFlagAsync(id, COLUMN_STARRED, value)

    fun setRead(id: Long, value: Boolean) = setFlagAsync(id, COLUMN_READ, value)

    /** Saves or clears a user-authored private note, encrypted at rest via AES-256-GCM. */
    fun setNote(id: Long, note: String?) {
        writeExecutor.execute {
            try {
                val cleaned = note?.trim().orEmpty()
                val values = ContentValues().apply {
                    if (cleaned.isEmpty()) putNull(COLUMN_NOTE)
                    else put(COLUMN_NOTE, crypto.encrypt(cleaned))
                }
                val updated = writableDatabase.update(TABLE, values, "id = ?", arrayOf(id.toString()))
                if (updated > 0) touch()
            } catch (e: Exception) {
                android.util.Log.e(TAG, "setNote failed", e)
            }
        }
    }

    /** Schedules or clears a local follow-up reminder timestamp for [id]. */
    fun setReminder(id: Long, remindAt: Long?) {
        writeExecutor.execute {
            try {
                val values = ContentValues().apply {
                    if (remindAt == null) putNull(COLUMN_REMIND_AT)
                    else put(COLUMN_REMIND_AT, remindAt)
                }
                val updated = writableDatabase.update(TABLE, values, "id = ?", arrayOf(id.toString()))
                if (updated > 0) touch()
            } catch (e: Exception) {
                android.util.Log.e(TAG, "setReminder failed", e)
            }
        }
    }

    /** Synchronous reminder write for unit tests and boot/receiver workflows. */
    fun setReminderSync(id: Long, remindAt: Long?): Boolean = runWriteSync {
        val values = ContentValues().apply {
            if (remindAt == null) putNull(COLUMN_REMIND_AT)
            else put(COLUMN_REMIND_AT, remindAt)
        }
        val updated = writableDatabase.update(TABLE, values, "id = ?", arrayOf(id.toString()))
        if (updated > 0) touch()
        updated > 0
    }

    fun setReadForKey(sbnKey: String, read: Boolean) {
        writeExecutor.execute {
            try {
                val values = ContentValues().apply { put("is_read", if (read) 1 else 0) }
                val updated = writableDatabase.update(TABLE, values, "sbn_key = ?", arrayOf(sbnKey))
                if (updated > 0) touch()
            } catch (e: Exception) { /* ignore */ }
        }
    }

    /**
     * Marks a notification as removed/revoked by its owning app (e.g. unsent message
     * or app-initiated cancellation) while preserving its originally captured content.
     */
    fun markRevokedForKey(sbnKey: String, revokedAt: Long = System.currentTimeMillis()) {
        writeExecutor.execute {
            try {
                val stmt = writableDatabase.compileStatement(
                    "UPDATE $TABLE SET was_revoked = 1, " +
                        "revoked_at = COALESCE(revoked_at, ?) WHERE sbn_key = ?",
                )
                stmt.use {
                    it.bindLong(1, revokedAt)
                    it.bindString(2, sbnKey)
                    if (it.executeUpdateDelete() > 0) touch()
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "markRevokedForKey failed", e)
            }
        }
    }

    fun delete(id: Long) {
        writeExecutor.execute {
            try {
                val deleted = writableDatabase.delete(TABLE, "id = ?", arrayOf(id.toString()))
                if (deleted > 0) touch()
            } catch (e: Exception) { /* ignore */ }
        }
    }

    fun markAllRead() {
        writeExecutor.execute {
            try {
                val values = ContentValues().apply { put(COLUMN_READ, 1) }
                val updated = writableDatabase.update(TABLE, values, "is_read = 0", null)
                if (updated > 0) touch()
            } catch (e: Exception) { /* ignore */ }
        }
    }

    fun deleteAll() {
        writeExecutor.execute {
            try {
                writableDatabase.delete(TABLE, null, null)
                touch()
            } catch (e: Exception) { /* ignore */ }
        }
    }

    /** Atomically captures active reminder IDs and clears the table on the writer thread. */
    fun deleteAllAndRemovedReminderIds(): List<Long> = try {
        runWriteSync {
            val ids = allReminderIds()
            writableDatabase.delete(TABLE, null, null)
            touch()
            ids
        }
    } catch (e: Exception) {
        android.util.Log.w(TAG, "deleteAllAndRemovedReminderIds failed: ${e.javaClass.simpleName}")
        emptyList()
    }

    /** Encrypts any legacy plaintext rows created before AES-GCM storage was enabled. */
    fun migratePlaintextToEncrypted() {
        writeExecutor.execute {
            migratePlaintextToEncryptedInternal()
        }
    }

    /** Synchronous migration returning true when the scan completes cleanly. */
    fun migratePlaintextToEncryptedSync(): Boolean = try {
        runWriteSync { migratePlaintextToEncryptedInternal() }
    } catch (e: Exception) {
        android.util.Log.e(TAG, "migratePlaintextToEncryptedSync failed", e)
        false
    }

    private fun migratePlaintextToEncryptedInternal(): Boolean {
        return try {
            val db = writableDatabase
            db.beginTransaction()
            var changed = 0
            try {
                db.rawQuery(
                    "SELECT id, title, body, sub_text, sender, conversation, $COLUMN_NOTE FROM $TABLE",
                    null,
                ).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val title = c.getString(1)
                        val body = c.getString(2)
                        val subText = if (c.isNull(3)) null else c.getString(3)
                        val sender = if (c.isNull(4)) null else c.getString(4)
                        val conv = if (c.isNull(5)) null else c.getString(5)
                        val note = if (c.isNull(6)) null else c.getString(6)

                        val needsUpgrade = (!title.isNullOrEmpty() && !crypto.isEncrypted(title)) ||
                            (!body.isNullOrEmpty() && !crypto.isEncrypted(body)) ||
                            (!subText.isNullOrEmpty() && !crypto.isEncrypted(subText)) ||
                            (!sender.isNullOrEmpty() && !crypto.isEncrypted(sender)) ||
                            (!conv.isNullOrEmpty() && !crypto.isEncrypted(conv)) ||
                            (!note.isNullOrEmpty() && !crypto.isEncrypted(note))
                        if (!needsUpgrade) continue

                        val values = ContentValues().apply {
                            put("title", crypto.encrypt(title).orEmpty())
                            put("body", crypto.encrypt(body).orEmpty())
                            put("sub_text", crypto.encrypt(subText))
                            put("sender", crypto.encrypt(sender))
                            put("conversation", crypto.encrypt(conv))
                            if (!note.isNullOrEmpty()) {
                                put(COLUMN_NOTE, crypto.encrypt(note))
                            }
                        }
                        db.update(TABLE, values, "id = ?", arrayOf(id.toString()))
                        changed++
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            if (changed > 0) touch()
            true
        } catch (e: Exception) {
            android.util.Log.e(TAG, "migratePlaintextToEncrypted failed", e)
            false
        }
    }

    /**
     * Retention sweep: drops anything past the age limit, then trims the oldest
     * rows until the table is back under the hard cap. Returns rows removed.
     */
    fun sweep(retentionDays: Int, maxStored: Int, now: Long): Int = try {
        runWriteSync { sweepInternal(retentionDays, maxStored, now) }
    } catch (e: Exception) {
        0
    }

    /**
     * Runs the retention sweep atomically on the writer thread and returns any
     * reminder-bearing row IDs removed so callers can cancel orphaned alarms.
     */
    fun sweepAndRemovedReminderIds(retentionDays: Int, maxStored: Int, now: Long): List<Long> = try {
        runWriteSync {
            val before = allReminderIds()
            if (before.isEmpty()) {
                sweepInternal(retentionDays, maxStored, now)
                return@runWriteSync emptyList()
            }
            val removed = sweepInternal(retentionDays, maxStored, now)
            if (removed <= 0) return@runWriteSync emptyList()
            val remaining = allReminderIds().toHashSet()
            before.filter { it !in remaining }
        }
    } catch (e: Exception) {
        android.util.Log.w(TAG, "sweepAndRemovedReminderIds failed: ${e.javaClass.simpleName}")
        emptyList()
    }

    /** Number of AES-GCM decryption failures observed during this process lifetime. */
    fun decryptFailureCount(): Int = crypto.decryptFailureCount()

    /** Clears the in-memory decryption failure counter (e.g., after wiping the vault). */
    fun resetDecryptFailureCount() = crypto.resetDecryptFailureCount()

    private fun sweepInternal(retentionDays: Int, maxStored: Int, now: Long): Int {
        var removed = 0
        if (retentionDays > 0) {
            val cutoff = now - retentionDays * 24L * 60L * 60L * 1000L
            removed += writableDatabase.delete(TABLE, "posted_at < ?", arrayOf(cutoff.toString()))
        }
        if (maxStored > 0) {
            // countAll() runs after the retention delete above, so the two
            // passes cannot both claim the same row.
            val count = countAll()
            if (count > maxStored) {
                var trimmed = 0
                val boundary = timestampAtOffset(maxStored - 1)
                if (boundary != null) {
                    // Strictly older rows are the bulk, and posted_at is
                    // indexed, so this is a range delete rather than a sort of
                    // the whole table into a temporary set.
                    trimmed += writableDatabase.delete(
                        TABLE,
                        "posted_at < ?",
                        arrayOf(boundary.toString()),
                    )
                    // Notifications sharing the cut-off second are a tie the
                    // ordering cannot break, so drop exactly as many of those
                    // as we are still over the cap by.
                    val excess = count - maxStored - trimmed
                    if (excess > 0) {
                        trimmed += writableDatabase.delete(
                            TABLE,
                            "id IN (SELECT id FROM $TABLE WHERE posted_at = ? ORDER BY id ASC LIMIT ?)",
                            arrayOf(boundary.toString(), excess.toString()),
                        )
                    }
                }
                removed += trimmed
            }
        }
        if (removed > 0) touch()
        return removed
    }

    // ------------------------------------------------------------------- read

    fun countAll(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    /**
     * Runs the History screen's query.
     *
     * Text search uses LIKE rather than SQLite FTS. With a retention-capped
     * vault (a few thousand rows) this returns in well under a millisecond, and
     * it removes the FTS content-sync triggers, which are the usual source of
     * subtle "search misses rows" bugs.
     */
    private fun requiresDecryptFilter(filter: HistoryFilter): Boolean =
        filter.text.trim().isNotEmpty() ||
            filter.appQuery.trim().isNotEmpty() ||
            filter.senderQuery.trim().isNotEmpty() ||
            filter.signalKind != null ||
            filter.onlyFlagged ||
            filter.hasLink ||
            filter.hasPhone ||
            filter.hasEmail ||
            filter.hasOtp

    private fun matchesContentFilter(record: NotificationRecord, filter: HistoryFilter): Boolean {
        val term = filter.text.trim()
        if (term.isNotEmpty()) {
            val hay = record.searchableText()
            if (term.any(Char::isWhitespace)) {
                val words = term.split(whitespaceRegex).filter { it.isNotBlank() }
                if (!words.all { hay.contains(it, ignoreCase = true) }) return false
            } else {
                if (!hay.contains(term, ignoreCase = true)) return false
            }
        }
        val appTerm = filter.appQuery.trim()
        if (appTerm.isNotEmpty() &&
            !record.appLabel.contains(appTerm, ignoreCase = true) &&
            !record.packageName.contains(appTerm, ignoreCase = true)
        ) {
            return false
        }
        val senderTerm = filter.senderQuery.trim()
        if (senderTerm.isNotEmpty() &&
            !(record.sender?.contains(senderTerm, ignoreCase = true) == true ||
                record.conversationTitle?.contains(senderTerm, ignoreCase = true) == true)
        ) {
            return false
        }
        val targetKind = filter.signalKind
        if (targetKind != null && NotificationClassifier.classify(record) != targetKind) {
            return false
        }
        if (filter.onlyFlagged &&
            !NotificationClassifier.assessRisk(record, filter.trustedSenders).isFlagged
        ) {
            return false
        }
        if (filter.hasOtp && NotificationClassifier.extractOtp(record) == null) {
            return false
        }
        if (filter.hasLink || filter.hasPhone || filter.hasEmail) {
            val entities = com.notifvault.app.util.EntityExtractor.extract(record)
            if (filter.hasLink && entities.urls.isEmpty()) return false
            if (filter.hasPhone && entities.phones.isEmpty()) return false
            if (filter.hasEmail && entities.emails.isEmpty()) return false
        }
        return true
    }

    fun query(
        filter: HistoryFilter,
        limit: Int = PAGE_SIZE,
        offset: Int = 0,
    ): List<NotificationRecord> {
        val (where, whereArgs) = buildNonTextWhere(filter)
        val needsDecryptFilter = requiresDecryptFilter(filter)

        if (!needsDecryptFilter) {
            val sql = buildString {
                append("SELECT * FROM $TABLE")
                if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
                append(" ORDER BY posted_at DESC LIMIT ? OFFSET ?")
            }
            val args = whereArgs + limit.toString() + offset.toString()
            return readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
                val idx = RecordCursorIndices(c)
                buildList { while (c.moveToNext()) add(c.toRecord(idx)) }
            }
        }

        val sql = buildString {
            append("SELECT * FROM $TABLE")
            if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
            append(" ORDER BY posted_at DESC")
        }
        return readableDatabase.rawQuery(sql, whereArgs.toTypedArray()).use { c ->
            val idx = RecordCursorIndices(c)
            val out = mutableListOf<NotificationRecord>()
            var matched = 0
            while (c.moveToNext()) {
                val rec = c.toRecord(idx)
                if (matchesContentFilter(rec, filter)) {
                    if (matched >= offset) {
                        out += rec
                        if (out.size >= limit) break
                    }
                    matched++
                }
            }
            out
        }
    }

    /**
     * Runs [query] and computes the total match count in a single decrypted pass
     * whenever text or signal filtering requires row decryption.
     */
    fun queryAndCount(
        filter: HistoryFilter,
        limit: Int = PAGE_SIZE,
        offset: Int = 0,
    ): Pair<List<NotificationRecord>, Int> {
        val (where, whereArgs) = buildNonTextWhere(filter)
        val needsDecryptFilter = requiresDecryptFilter(filter)
        if (!needsDecryptFilter) {
            return query(filter, limit, offset) to countMatching(filter)
        }

        val sql = buildString {
            append("SELECT * FROM $TABLE")
            if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
            append(" ORDER BY posted_at DESC")
        }
        return readableDatabase.rawQuery(sql, whereArgs.toTypedArray()).use { c ->
            val idx = RecordCursorIndices(c)
            val out = mutableListOf<NotificationRecord>()
            var matched = 0
            while (c.moveToNext()) {
                val rec = c.toRecord(idx)
                if (matchesContentFilter(rec, filter)) {
                    if (matched >= offset && out.size < limit) {
                        out += rec
                    }
                    matched++
                }
            }
            out to matched
        }
    }

    /** How many rows a filter matches. Uses SQL COUNT when no text/signal search is active. */
    fun countMatching(filter: HistoryFilter): Int {
        val (where, args) = buildNonTextWhere(filter)
        val needsDecryptFilter = requiresDecryptFilter(filter)
        if (!needsDecryptFilter) {
            val sql = buildString {
                append("SELECT COUNT(*) FROM $TABLE")
                if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
            }
            return readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        }
        val sql = buildString {
            append("SELECT * FROM $TABLE")
            if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
        }
        return readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            val idx = RecordCursorIndices(c)
            var count = 0
            while (c.moveToNext()) {
                if (matchesContentFilter(c.toRecord(idx), filter)) count++
            }
            count
        }
    }

    /** Turns non-text filter criteria into an indexed SQL WHERE clause plus bind arguments. */
    private fun buildNonTextWhere(filter: HistoryFilter): Pair<List<String>, List<String>> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (filter.packages.isNotEmpty()) {
            where += "package_name IN (${filter.packages.joinToString(",") { "?" }})"
            args += filter.packages.toList()
        }
        if (filter.excludedPackages.isNotEmpty()) {
            where += "package_name NOT IN (${filter.excludedPackages.joinToString(",") { "?" }})"
            args += filter.excludedPackages.toList()
        }
        filter.from?.let { where += "posted_at >= ?"; args += it.toString() }
        filter.to?.let { where += "posted_at <= ?"; args += it.toString() }
        if (filter.onlyUnread) where += "is_read = 0"
        if (filter.onlyStarred) where += "starred = 1"
        if (filter.hideQuietHours) where += "during_quiet = 0"
        if (filter.onlyRevoked) where += "was_revoked = 1"
        if (filter.hasImage) where += "has_image = 1"
        if (filter.hasNote) where += "note IS NOT NULL AND note != ''"
        if (filter.hasReminder) where += "$COLUMN_REMIND_AT IS NOT NULL"

        return where to args
    }

    /** posted_at of the row [offset] places down the newest-first ordering. */
    private fun timestampAtOffset(offset: Int): Long? =
        readableDatabase.rawQuery(
            "SELECT posted_at FROM $TABLE ORDER BY posted_at DESC LIMIT 1 OFFSET ?",
            arrayOf(offset.toString()),
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    /** Distinct apps present in the vault, alphabetically by label. */
    fun packagesInVault(): List<Pair<String, String>> =
        readableDatabase.rawQuery(
            "SELECT package_name, MAX(app_label) FROM $TABLE GROUP BY package_name " +
                "ORDER BY MAX(app_label) COLLATE NOCASE ASC",
            null,
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) }
        }

    private fun excludedClause(excludedPackages: Set<String>): Pair<String, List<String>> =
        if (excludedPackages.isEmpty()) "" to emptyList()
        else {
            val placeholders = excludedPackages.joinToString(",") { "?" }
            " AND package_name NOT IN ($placeholders)" to excludedPackages.toList()
        }

    fun distinctAppCount(
        since: Long,
        excludedPackages: Set<String> = emptySet(),
        until: Long? = null,
    ): Int {
        val (exclSql, exclArgs) = excludedClause(excludedPackages)
        val untilSql = if (until != null) " AND posted_at <= ?" else ""
        val untilArgs = if (until != null) listOf(until.toString()) else emptyList()
        val args = (listOf(since.toString()) + untilArgs + exclArgs).toTypedArray()
        return readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT package_name) FROM $TABLE WHERE posted_at >= ?$untilSql$exclSql",
            args,
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Busiest apps since [since], for the Analytics screen. */
    fun topApps(
        since: Long,
        limit: Int = 20,
        excludedPackages: Set<String> = emptySet(),
        until: Long? = null,
    ): List<AppCount> {
        val (exclSql, exclArgs) = excludedClause(excludedPackages)
        val untilSql = if (until != null) " AND posted_at <= ?" else ""
        val untilArgs = if (until != null) listOf(until.toString()) else emptyList()
        val args = (listOf(since.toString()) + untilArgs + exclArgs + limit.toString()).toTypedArray()
        return readableDatabase.rawQuery(
            "SELECT package_name, MAX(app_label) AS label, COUNT(*) AS n FROM $TABLE " +
                "WHERE posted_at >= ?$untilSql$exclSql GROUP BY package_name ORDER BY n DESC LIMIT ?",
            args,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(AppCount(c.getString(0), c.getString(1), c.getInt(2)))
                }
            }
        }
    }

    /** How many notifications landed in each hour-of-day bucket since [since]. */
    fun hourlyHistogram(
        since: Long,
        excludedPackages: Set<String> = emptySet(),
        until: Long? = null,
    ): IntArray {
        val buckets = IntArray(24)
        val (exclSql, exclArgs) = excludedClause(excludedPackages)
        val untilSql = if (until != null) " AND posted_at <= ?" else ""
        val untilArgs = if (until != null) listOf(until.toString()) else emptyList()
        val args = (listOf(since.toString()) + untilArgs + exclArgs).toTypedArray()
        readableDatabase.rawQuery(
            "SELECT CAST(strftime('%H', posted_at / 1000, 'unixepoch', 'localtime') AS INTEGER) " +
                "AS h, COUNT(*) FROM $TABLE WHERE posted_at >= ?$untilSql$exclSql GROUP BY h",
            args,
        ).use { c ->
            while (c.moveToNext()) {
                val hour = c.getInt(0)
                if (hour in 0..23) buckets[hour] = c.getInt(1)
            }
        }
        return buckets
    }

    /** Per-day counts, oldest first, for the analytics sparkline. */
    fun dailyCounts(
        since: Long,
        until: Long,
        excludedPackages: Set<String> = emptySet(),
    ): List<Pair<String, Int>> {
        val (exclSql, exclArgs) = excludedClause(excludedPackages)
        val args = (listOf(since.toString(), until.toString()) + exclArgs).toTypedArray()
        return readableDatabase.rawQuery(
            "SELECT date(posted_at / 1000, 'unixepoch', 'localtime') AS d, COUNT(*) " +
                "FROM $TABLE WHERE posted_at >= ? AND posted_at <= ?$exclSql GROUP BY d ORDER BY d ASC",
            args,
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) }
        }
    }

    fun countBetween(from: Long, to: Long, excludedPackages: Set<String> = emptySet()): Int {
        val (exclSql, exclArgs) = excludedClause(excludedPackages)
        val args = (listOf(from.toString(), to.toString()) + exclArgs).toTypedArray()
        return readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE WHERE posted_at >= ? AND posted_at <= ?$exclSql",
            args,
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Count of notifications removed/revoked by their owning app (excluding hidden apps). */
    fun revokedCount(excludedPackages: Set<String> = emptySet()): Int {
        val (exclSql, exclArgs) = excludedClause(excludedPackages)
        return readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE WHERE was_revoked = 1$exclSql",
            exclArgs.toTypedArray(),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Count of alerts with an active or overdue follow-up reminder. */
    fun reminderCount(): Int =
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE WHERE $COLUMN_REMIND_AT IS NOT NULL",
            null,
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    /** All alerts with a follow-up reminder set, earliest/overdue first. */
    fun allReminders(): List<NotificationRecord> =
        readableDatabase.rawQuery(
            "SELECT * FROM $TABLE WHERE $COLUMN_REMIND_AT IS NOT NULL ORDER BY $COLUMN_REMIND_AT ASC",
            null,
        ).use { c ->
            val idx = RecordCursorIndices(c)
            buildList { while (c.moveToNext()) add(c.toRecord(idx)) }
        }

    /** Future (id, remind_at) pairs for AlarmManager rescheduling after boot/time change. */
    fun futureReminderSchedules(now: Long): List<Pair<Long, Long>> =
        readableDatabase.rawQuery(
            "SELECT id, $COLUMN_REMIND_AT FROM $TABLE WHERE $COLUMN_REMIND_AT IS NOT NULL AND $COLUMN_REMIND_AT > ?",
            arrayOf(now.toString()),
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0) to c.getLong(1)) }
        }

    /**
     * Future (id, app_label, remind_at) tuples without decrypting message bodies,
     * avoiding N+1 Keystore calls during boot/clock-change rescheduling.
     */
    fun futureReminderSchedulesWithLabel(now: Long): List<Triple<Long, String, Long>> =
        readableDatabase.rawQuery(
            "SELECT id, app_label, $COLUMN_REMIND_AT FROM $TABLE WHERE $COLUMN_REMIND_AT IS NOT NULL AND $COLUMN_REMIND_AT > ?",
            arrayOf(now.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Triple(c.getLong(0), c.getString(1).orEmpty(), c.getLong(2)))
                }
            }
        }

    /** Cheap non-decrypting existence check used before displaying reminder alerts. */
    fun recordExists(id: Long): Boolean =
        readableDatabase.rawQuery(
            "SELECT 1 FROM $TABLE WHERE id = ? LIMIT 1",
            arrayOf(id.toString()),
        ).use { c -> c.moveToFirst() }

    /** Every record ID currently holding a reminder (used to cancel alarms on wipe/sweep). */
    fun allReminderIds(): List<Long> =
        readableDatabase.rawQuery(
            "SELECT id FROM $TABLE WHERE $COLUMN_REMIND_AT IS NOT NULL",
            null,
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0)) }
        }

    /**
     * Streams every record matching [filter] without materialising a full list,
     * cutting memory pressure for Insights aggregation over large windows.
     */
    fun forEachMatching(filter: HistoryFilter, onEach: (NotificationRecord) -> Unit) {
        val (where, args) = buildNonTextWhere(filter)
        val needsDecryptFilter = requiresDecryptFilter(filter)
        val sql = buildString {
            append("SELECT * FROM $TABLE")
            if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
            append(" ORDER BY posted_at ASC")
        }
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            val idx = RecordCursorIndices(c)
            while (c.moveToNext()) {
                val rec = c.toRecord(idx)
                if (!needsDecryptFilter || matchesContentFilter(rec, filter)) {
                    onEach(rec)
                }
            }
        }
    }

    /** Looks up a single notification by row id, or null if deleted. */
    fun recordById(id: Long): NotificationRecord? =
        readableDatabase.rawQuery(
            "SELECT * FROM $TABLE WHERE id = ? LIMIT 1",
            arrayOf(id.toString()),
        ).use { c ->
            if (c.moveToFirst()) c.toRecord(RecordCursorIndices(c)) else null
        }

    /** Every record matching [filter], oldest first - used by the exporters. */
    fun exportMatching(filter: HistoryFilter): List<NotificationRecord> = buildList {
        forEachMatching(filter) { add(it) }
    }

    // -------------------------------------------------------------- internal

    private class RecordCursorIndices(c: Cursor) {
        val id = c.getColumnIndexOrThrow("id")
        val key = c.getColumnIndexOrThrow("sbn_key")
        val packageName = c.getColumnIndexOrThrow("package_name")
        val appLabel = c.getColumnIndexOrThrow("app_label")
        val title = c.getColumnIndexOrThrow("title")
        val body = c.getColumnIndexOrThrow("body")
        val subText = c.getColumnIndexOrThrow("sub_text")
        val sender = c.getColumnIndexOrThrow("sender")
        val conversation = c.getColumnIndexOrThrow("conversation")
        val groupKey = c.getColumnIndexOrThrow("group_key")
        val postedAt = c.getColumnIndexOrThrow("posted_at")
        val isOngoing = c.getColumnIndexOrThrow("is_ongoing")
        val isClearable = c.getColumnIndexOrThrow("is_clearable")
        val channelId = c.getColumnIndexOrThrow("channel_id")
        val category = c.getColumnIndexOrThrow("category")
        val hasImage = c.getColumnIndexOrThrow("has_image")
        val actions = c.getColumnIndexOrThrow("actions")
        val remoteInputs = c.getColumnIndexOrThrow("remote_inputs")
        val duringQuiet = c.getColumnIndexOrThrow("during_quiet")
        val isRead = c.getColumnIndexOrThrow("is_read")
        val starred = c.getColumnIndexOrThrow("starred")
        val wasRevoked = c.getColumnIndexOrThrow("was_revoked")
        val revokedAt = c.getColumnIndexOrThrow("revoked_at")
        val note = c.getColumnIndexOrThrow(COLUMN_NOTE)
        val remindAt = c.getColumnIndexOrThrow(COLUMN_REMIND_AT)
    }

    private fun Cursor.toRecord(idx: RecordCursorIndices): NotificationRecord = NotificationRecord(
        id = getLong(idx.id),
        key = getString(idx.key),
        packageName = getString(idx.packageName),
        appLabel = getString(idx.appLabel),
        title = crypto.decrypt(getString(idx.title)).orEmpty(),
        body = crypto.decrypt(getString(idx.body)).orEmpty(),
        subText = crypto.decrypt(if (isNull(idx.subText)) null else getString(idx.subText)),
        sender = crypto.decrypt(if (isNull(idx.sender)) null else getString(idx.sender)),
        conversationTitle = crypto.decrypt(if (isNull(idx.conversation)) null else getString(idx.conversation)),
        groupKey = if (isNull(idx.groupKey)) null else getString(idx.groupKey),
        postedAt = getLong(idx.postedAt),
        isOngoing = getInt(idx.isOngoing) == 1,
        isClearable = getInt(idx.isClearable) == 1,
        channelId = if (isNull(idx.channelId)) null else getString(idx.channelId),
        category = if (isNull(idx.category)) null else getString(idx.category),
        hasImage = getInt(idx.hasImage) == 1,
        actions = getString(idx.actions),
        remoteInputCount = getInt(idx.remoteInputs),
        duringQuietHours = getInt(idx.duringQuiet) == 1,
        isRead = getInt(idx.isRead) == 1,
        starred = getInt(idx.starred) == 1,
        wasRevoked = getInt(idx.wasRevoked) == 1,
        revokedAt = if (isNull(idx.revokedAt)) null else getLong(idx.revokedAt),
        note = crypto.decrypt(if (isNull(idx.note)) null else getString(idx.note)),
        remindAt = if (isNull(idx.remindAt)) null else getLong(idx.remindAt),
    )

    companion object {
        private const val TAG = "VaultDb"
        private const val DB_NAME = "notification_vault.db"
        private const val DB_VERSION = 4
        private const val TABLE = "notifications"

        private val deletionPlaceholderRegex = Regex(
            """^(?:[^:\n]{1,40}:\s*)?(?:this message was deleted|you deleted this message|message was deleted|message deleted|you unsent a message|unsent a message|this message was removed|message was removed)[.!…]*$""",
            RegexOption.IGNORE_CASE,
        )

        private val whitespaceRegex = Regex("""\s+""")

        internal fun isDeletionPlaceholder(text: String): Boolean {
            val normalized = text.trim().replace(Regex("""^[\p{So}\p{Sk}\s]+"""), "")
            return normalized.isNotEmpty() &&
                normalized.length <= 80 &&
                deletionPlaceholderRegex.matches(normalized)
        }

        /** Rows fetched per History page; the screen loads more on scroll. */
        const val PAGE_SIZE = 300

        private const val COLUMN_STARRED = "starred"
        private const val COLUMN_READ = "is_read"
        private const val COLUMN_NOTE = "note"
        private const val COLUMN_REMIND_AT = "remind_at"

        @Volatile
        private var instance: VaultDb? = null

        fun get(context: Context): VaultDb =
            instance ?: synchronized(this) {
                instance ?: VaultDb(context, VaultCrypto.forAndroidKeyStore()).also { instance = it }
            }

        @androidx.annotation.VisibleForTesting
        fun createForTest(context: Context, crypto: VaultCrypto, dbName: String? = null): VaultDb =
            VaultDb(context, crypto, dbName)
    }
}
