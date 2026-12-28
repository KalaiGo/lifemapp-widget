package com.kalai73.lifemapp.widgets.core.data.repository

import com.kalai73.lifemapp.widgets.core.crypto.Aes
import com.kalai73.lifemapp.widgets.core.data.api.ClinicHistoryApi
import com.kalai73.lifemapp.widgets.core.model.ClinicEncryptionMetadata
import com.kalai73.lifemapp.widgets.core.model.ClinicHistoryData
import com.kalai73.lifemapp.widgets.core.model.ClinicHistoryRow
import com.kalai73.lifemapp.widgets.core.model.LifeMappJson

sealed interface ClinicLoadResult {
    data class Ok(val data: ClinicHistoryData, val updatedAt: String?) : ClinicLoadResult
    data object Empty : ClinicLoadResult
    data object Locked : ClinicLoadResult
    data class Error(val message: String) : ClinicLoadResult
}

/**
 * Clinic / Health History repository (port of clinic-history-service.ts).
 * Encrypts the whole ClinicHistoryData JSON with AES-256-GCM when E2E is enabled,
 * or stores plaintext JSON with `metadata.plaintext = true` when E2E is disabled.
 */
class ClinicHistoryRepository(
    private val api: ClinicHistoryApi,
    private val userId: suspend () -> String?,
    private val dataKey: suspend () -> String?,
    private val encryptionEnabled: suspend () -> Boolean,
) {
    internal fun decryptRow(row: ClinicHistoryRow, key: String?): ClinicLoadResult {
        val meta = row.metadata
        val jsonText = if (meta.plaintext == true) {
            row.encryptedData
        } else {
            val k = key ?: return ClinicLoadResult.Locked
            val iv = meta.iv ?: return ClinicLoadResult.Error("Missing encryption metadata")
            val tag = meta.tag ?: return ClinicLoadResult.Error("Missing encryption metadata")
            Aes.decryptOrNull(Aes.EncryptedData(row.encryptedData, iv, tag), k)
                ?: return ClinicLoadResult.Error("Failed to decrypt health history")
        }
        val parsed = runCatching { LifeMappJson.decodeFromString(ClinicHistoryData.serializer(), jsonText) }.getOrNull()
            ?: return ClinicLoadResult.Error("Malformed health history payload")
        return ClinicLoadResult.Ok(parsed, row.updatedAt)
    }

    internal fun encryptPayload(data: ClinicHistoryData, key: String?): Pair<String, ClinicEncryptionMetadata> {
        val jsonText = LifeMappJson.encodeToString(ClinicHistoryData.serializer(), data)
        if (key == null) {
            return jsonText to ClinicEncryptionMetadata(plaintext = true, version = "1.0")
        }
        val enc = Aes.encrypt(jsonText, key)
        return enc.encrypted to ClinicEncryptionMetadata(iv = enc.iv, tag = enc.tag, version = "1.0")
    }

    suspend fun load(): ClinicLoadResult {
        val uid = userId() ?: return ClinicLoadResult.Empty
        val row = api.load(uid) ?: return ClinicLoadResult.Empty
        return decryptRow(row, dataKey())
    }

    /** @return false when encryption is enabled but currently locked */
    suspend fun save(data: ClinicHistoryData): Boolean {
        val uid = userId() ?: return false
        val e2e = encryptionEnabled()
        val key = if (e2e) dataKey() ?: return false else null
        val (encoded, meta) = encryptPayload(data, key)
        api.upsert(uid, encoded, meta)
        return true
    }
}
