package com.kalai73.lifemapp.widgets.core.data.api

import com.kalai73.lifemapp.widgets.core.model.DiaryEncryptionMetadata
import com.kalai73.lifemapp.widgets.core.model.DiaryRow
import com.kalai73.lifemapp.widgets.core.model.LifeMappJson
import io.ktor.client.call.body
import io.ktor.client.request.delete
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

/** Daily journal / mood entries stored in Supabase `lm_diary_entries` (mirror of diary-service.ts). */
class DiaryApi internal constructor(client: ApiClient) : ApiArea(client) {

    suspend fun getEntryForDate(userId: String, entryDate: String): DiaryRow? {
        val rows = authorized { token ->
            http.get("${config.supabaseUrl}/rest/v1/lm_diary_entries") {
                supabase(token)
                parameter("select", "id,user_id,entry_date,encrypted_data,encryption_metadata,updated_at")
                parameter("user_id", "eq.$userId")
                parameter("entry_date", "eq.$entryDate")
            }
        }.body<JsonArray>()
        val row = rows.firstOrNull() as? JsonObject ?: return null
        return parseRow(row)
    }

    suspend fun getHistory(userId: String, startDate: String, limit: Int = 90): List<DiaryRow> {
        val rows = authorized { token ->
            http.get("${config.supabaseUrl}/rest/v1/lm_diary_entries") {
                supabase(token)
                parameter("select", "id,user_id,entry_date,encrypted_data,encryption_metadata,updated_at")
                parameter("user_id", "eq.$userId")
                parameter("entry_date", "gte.$startDate")
                parameter("order", "entry_date.desc")
                parameter("limit", limit)
            }
        }.body<JsonArray>()
        return rows.mapNotNull { (it as? JsonObject)?.let(::parseRow) }
    }

    suspend fun upsertEntry(
        userId: String,
        entryDate: String,
        encryptedData: String,
        metadata: DiaryEncryptionMetadata,
    ) {
        val body = buildJsonObject {
            put("user_id", JsonPrimitive(userId))
            put("entry_date", JsonPrimitive(entryDate))
            put("encrypted_data", JsonPrimitive(encryptedData))
            put("encryption_metadata", LifeMappJson.encodeToJsonElement(DiaryEncryptionMetadata.serializer(), metadata))
            put("updated_at", JsonPrimitive(Instant.now().toString()))
        }
        authorized { token ->
            http.post("${config.supabaseUrl}/rest/v1/lm_diary_entries") {
                supabase(token)
                parameter("on_conflict", "user_id,entry_date")
                header("Prefer", "resolution=merge-duplicates,return=minimal")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
    }

    suspend fun deleteEntry(userId: String, entryDate: String) {
        authorized { token ->
            http.delete("${config.supabaseUrl}/rest/v1/lm_diary_entries") {
                supabase(token)
                parameter("user_id", "eq.$userId")
                parameter("entry_date", "eq.$entryDate")
            }
        }
    }

    private fun parseRow(o: JsonObject): DiaryRow? {
        val date = text(o["entry_date"]) ?: return null
        val metaObj = blob(o["encryption_metadata"])
        val meta = metaObj?.let { runCatching { LifeMappJson.decodeFromJsonElement<DiaryEncryptionMetadata>(it) }.getOrNull() }
        return DiaryRow(
            id = text(o["id"]).orEmpty(),
            userId = text(o["user_id"]).orEmpty(),
            entryDate = date,
            encryptedData = text(o["encrypted_data"]).orEmpty(),
            encryptionMetadata = meta,
            updatedAt = text(o["updated_at"]),
        )
    }
}
