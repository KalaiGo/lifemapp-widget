package com.kalai73.lifemapp.widgets.core.data.repository

import com.kalai73.lifemapp.widgets.core.crypto.Aes
import com.kalai73.lifemapp.widgets.core.crypto.Pbkdf2
import com.kalai73.lifemapp.widgets.core.data.api.DiaryApi
import com.kalai73.lifemapp.widgets.core.model.DiaryEncryptionMetadata
import com.kalai73.lifemapp.widgets.core.model.DiaryEntry
import com.kalai73.lifemapp.widgets.core.model.DiaryRow
import com.kalai73.lifemapp.widgets.core.model.EncryptedDiaryPayload
import com.kalai73.lifemapp.widgets.core.model.LifeMappJson
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

sealed interface DiaryLoadResult {
    data class Ok(val entry: DiaryEntry?) : DiaryLoadResult
    data object Locked : DiaryLoadResult
}

sealed interface DiaryHistoryResult {
    data class Ok(val entries: List<DiaryEntry>, val hasLockedEntries: Boolean = false) : DiaryHistoryResult
    data object Locked : DiaryHistoryResult
}

/**
 * Daily journal & mood repository (port of lifeMappWeb/frontend/src/services/diary-service.ts).
 *
 * Uses dual-key AES-256-GCM encryption:
 * - `key_type = "e2e"` when E2E encryption is enabled and unlocked (user's master DEK).
 * - `key_type = "user_derived"` when E2E is disabled (PBKDF2-HMAC-SHA256 from `lm-diary-<userId>`).
 */
class DiaryRepository(
    private val api: DiaryApi,
    private val userId: suspend () -> String?,
    private val dataKey: suspend () -> String?,
    private val encryptionEnabled: suspend () -> Boolean,
) {
    private val derivedKeyCache = ConcurrentHashMap<String, String>()

    internal fun deriveUserDiaryKey(uid: String): String =
        derivedKeyCache.getOrPut(uid) { Pbkdf2.deriveKey("lm-diary-$uid", DIARY_USER_DERIVED_SALT) }

    internal fun decryptRow(row: DiaryRow, uid: String, e2eKey: String?): Pair<DiaryEntry?, Boolean> {
        val meta = row.encryptionMetadata ?: return null to false
        if (meta.iv.isBlank() || meta.tag.isBlank() || row.encryptedData.isBlank()) return null to false
        val key = when (meta.keyType) {
            "e2e" -> e2eKey ?: return null to true
            else -> deriveUserDiaryKey(uid)
        }
        val plaintext = Aes.decryptOrNull(Aes.EncryptedData(row.encryptedData, meta.iv, meta.tag), key)
            ?: return null to (meta.keyType == "e2e")
        val payload = runCatching { LifeMappJson.decodeFromString(EncryptedDiaryPayload.serializer(), plaintext) }.getOrNull()
            ?: return null to false
        return DiaryEntry(
            id = row.id,
            entryDate = row.entryDate,
            moodScore = payload.moodScore,
            description = payload.description,
            updatedAt = row.updatedAt,
        ) to false
    }

    internal fun encryptPayload(
        payload: EncryptedDiaryPayload,
        key: String,
        keyType: String,
    ): Pair<String, DiaryEncryptionMetadata> {
        val plaintext = LifeMappJson.encodeToString(EncryptedDiaryPayload.serializer(), payload)
        val enc = Aes.encrypt(plaintext, key)
        return enc.encrypted to DiaryEncryptionMetadata(
            iv = enc.iv,
            tag = enc.tag,
            version = "1.0",
            keyType = keyType,
        )
    }

    suspend fun loadEntry(entryDate: String): DiaryLoadResult {
        val uid = userId() ?: return DiaryLoadResult.Ok(null)
        val row = api.getEntryForDate(uid, entryDate) ?: return DiaryLoadResult.Ok(null)
        val (entry, locked) = decryptRow(row, uid, dataKey())
        return if (locked) DiaryLoadResult.Locked else DiaryLoadResult.Ok(entry)
    }

    suspend fun loadHistory(daysBack: Int = 90): DiaryHistoryResult {
        val uid = userId() ?: return DiaryHistoryResult.Ok(emptyList())
        val startDate = LocalDate.now().minusDays(daysBack.toLong()).toString()
        val rows = api.getHistory(uid, startDate, limit = daysBack.coerceIn(30, 365))
        val key = dataKey()
        var lockedAny = false
        val entries = rows.mapNotNull { row ->
            val (entry, locked) = decryptRow(row, uid, key)
            if (locked) lockedAny = true
            entry
        }
        return if (entries.isEmpty() && lockedAny) DiaryHistoryResult.Locked
        else DiaryHistoryResult.Ok(entries, hasLockedEntries = lockedAny)
    }

    /** @return false if encryption is enabled but currently locked */
    suspend fun saveEntry(entryDate: String, moodScore: Int?, description: String?): Boolean {
        val uid = userId() ?: return false
        val e2e = encryptionEnabled()
        val (key, keyType) = if (e2e) {
            val k = dataKey() ?: return false
            k to "e2e"
        } else {
            deriveUserDiaryKey(uid) to "user_derived"
        }
        val cleanDesc = description?.takeIf { it.isNotBlank() }
        val (encrypted, meta) = encryptPayload(EncryptedDiaryPayload(moodScore, cleanDesc), key, keyType)
        api.upsertEntry(uid, entryDate, encrypted, meta)
        return true
    }

    suspend fun deleteEntry(entryDate: String) {
        val uid = userId() ?: return
        api.deleteEntry(uid, entryDate)
    }

    companion object {
        /** Base64 for 'life-mapp-diary-salt-v1' (matches diary-service.ts) */
        const val DIARY_USER_DERIVED_SALT = "bGlmZS1tYXBwLWRpYXJ5LXNhbHQtdjE="
    }
}
