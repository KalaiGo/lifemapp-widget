package com.kalai73.lifemapp.widgets.core.data.api

import com.kalai73.lifemapp.widgets.core.model.ClinicEncryptionMetadata
import com.kalai73.lifemapp.widgets.core.model.ClinicHistoryRow
import com.kalai73.lifemapp.widgets.core.model.LifeMappJson
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import java.time.Instant

/** Supabase PostgREST API for `lm_clinic_history` (mirror of clinic-history-service.ts). */
class ClinicHistoryApi internal constructor(client: ApiClient) : ApiArea(client) {

    suspend fun load(userId: String): ClinicHistoryRow? {
        val rows = authorized { token ->
            http.get("${config.supabaseUrl}/rest/v1/lm_clinic_history") {
                supabase(token)
                parameter("select", "encrypted_data,encryption_metadata,updated_at")
                parameter("user_id", "eq.$userId")
            }
        }.body<JsonArray>()
        val row = rows.firstOrNull() as? JsonObject ?: return null
        val encryptedData = text(row["encrypted_data"]) ?: return null
        val metaObj = blob(row["encryption_metadata"])
        val meta = metaObj?.let { runCatching { LifeMappJson.decodeFromJsonElement<ClinicEncryptionMetadata>(it) }.getOrNull() }
            ?: ClinicEncryptionMetadata()
        return ClinicHistoryRow(
            encryptedData = encryptedData,
            metadata = meta,
            updatedAt = text(row["updated_at"]),
        )
    }

    suspend fun upsert(
        userId: String,
        encryptedData: String,
        metadata: ClinicEncryptionMetadata,
    ) {
        val body = buildJsonObject {
            put("user_id", JsonPrimitive(userId))
            put("encrypted_data", JsonPrimitive(encryptedData))
            put("encryption_metadata", LifeMappJson.encodeToJsonElement(ClinicEncryptionMetadata.serializer(), metadata))
            put("updated_at", JsonPrimitive(Instant.now().toString()))
        }
        authorized { token ->
            http.post("${config.supabaseUrl}/rest/v1/lm_clinic_history") {
                supabase(token)
                parameter("on_conflict", "user_id")
                header("Prefer", "resolution=merge-duplicates,return=minimal")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
    }
}
