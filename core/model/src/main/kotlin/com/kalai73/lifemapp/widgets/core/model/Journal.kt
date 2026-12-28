package com.kalai73.lifemapp.widgets.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Decrypted daily journal entry (mirror of lifeMappWeb/frontend/src/types/diary.types.ts). */
@Serializable
data class DiaryEntry(
    val id: String = "",
    @SerialName("entry_date") val entryDate: String,
    @SerialName("mood_score") val moodScore: Int? = null,
    val description: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class EncryptedDiaryPayload(
    @SerialName("mood_score") val moodScore: Int? = null,
    val description: String? = null,
)

@Serializable
data class DiaryEncryptionMetadata(
    val iv: String = "",
    val tag: String = "",
    val version: String = "1.0",
    @SerialName("key_type") val keyType: String = "user_derived",
)

@Serializable
data class DiaryRow(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("entry_date") val entryDate: String,
    @SerialName("encrypted_data") val encryptedData: String = "",
    @SerialName("encryption_metadata") val encryptionMetadata: DiaryEncryptionMetadata? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)
