package com.kalai73.lifemapp.widgets.core.data.api

import com.kalai73.lifemapp.widgets.core.crypto.EncryptedField
import com.kalai73.lifemapp.widgets.core.model.Integrity
import com.kalai73.lifemapp.widgets.core.model.LifeMappJson
import com.kalai73.lifemapp.widgets.core.model.Shortcut
import com.kalai73.lifemapp.widgets.core.model.Topic
import com.kalai73.lifemapp.widgets.core.model.TopicItem
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

/** Reads and updates user life domains and their nested subdomains and items directly via Supabase PostgREST. */
class DomainsApi internal constructor(client: ApiClient) : ApiArea(client) {

    /**
     * Fetches all life domains for [userId] with nested subdomains and items in position order.
     * Encrypted values arrive normalized to self-contained JSON ({"encrypted","iv","tag"}).
     */
    suspend fun fetchDomains(userId: String): List<Integrity> {
        val select = "id,position,name,encrypted_name,info_box,encrypted_info_box,rating,encrypted_rating,color,encryption_metadata," +
            "quick_links,encrypted_quick_links," +
            "subdomains:lm_life_subdomains(id,domain_id,name,encrypted_name,encryption_metadata,position,is_collapsed,tags," +
            "subsubdomains:lm_life_subsubdomains(id,subdomain_id,name,encrypted_name,encryption_metadata,position,status,is_image,content,encrypted_content,is_collapsed," +
            "tags,reminder_date,reminder_recurrence_rule,reminder_lead_days,reminder_task_created_at,updated_at,created_at))"

        val response = authorized { token ->
            http.get("${config.supabaseUrl}/rest/v1/lm_life_domains") {
                supabase(token)
                parameter("select", select)
                parameter("user_id", "eq.$userId")
                parameter("order", "position.asc")
            }
        }

        val rows = response.body<JsonArray>()
        return rows.mapNotNull { element ->
            val d = element as? JsonObject ?: return@mapNotNull null
            parseDomain(d)
        }
    }

    private fun parseDomain(d: JsonObject): Integrity? {
        val domainId = text(d["id"]) ?: return null
        val position = (d["position"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 1
        val domainMeta = blob(d["encryption_metadata"])

        val rawSubdomains = d["subdomains"] as? JsonArray ?: JsonArray(emptyList())
        val sortedTopics = rawSubdomains.mapNotNull { subElem ->
            val s = subElem as? JsonObject ?: return@mapNotNull null
            val subId = text(s["id"]) ?: return@mapNotNull null
            val subPos = (s["position"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 0
            val subMeta = blob(s["encryption_metadata"])
            val isCollapsed = (s["is_collapsed"] as? JsonPrimitive)?.contentOrNull == "true"

            val rawItems = s["subsubdomains"] as? JsonArray ?: JsonArray(emptyList())
            val items = rawItems.mapNotNull { itemElem ->
                val i = itemElem as? JsonObject ?: return@mapNotNull null
                val itemId = text(i["id"]) ?: return@mapNotNull null
                val itemPos = (i["position"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 0
                val itemMeta = blob(i["encryption_metadata"])
                val status = text(i["status"])
                val isImage = (i["is_image"] as? JsonPrimitive)?.contentOrNull == "true"
                val itemCollapsed = (i["is_collapsed"] as? JsonPrimitive)?.contentOrNull == "true"

                itemPos to TopicItem(
                    id = itemId,
                    name = text(i["name"]),
                    encryptedName = selfContained(text(i["encrypted_name"]), itemMeta),
                    warning = status == "warning",
                    isImage = isImage,
                    content = text(i["content"]),
                    encryptedContent = selfContained(text(i["encrypted_content"]), itemMeta),
                    collapsed = itemCollapsed,
                    tags = strings(i["tags"]),
                    reminderDate = text(i["reminder_date"]),
                    reminderRule = text(i["reminder_recurrence_rule"]),
                    reminderLeadDays = (i["reminder_lead_days"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 0,
                    reminderTaskCreated = text(i["reminder_task_created_at"]) != null,
                    updatedAt = text(i["updated_at"]) ?: text(i["created_at"]),
                )
            }.sortedBy { it.first }.map { it.second }

            subPos to Topic(
                id = subId,
                name = text(s["name"]),
                encryptedName = selfContained(text(s["encrypted_name"]), subMeta),
                reminders = false,
                collapsed = isCollapsed,
                count = items.size,
                items = items,
                tags = strings(s["tags"]),
            )
        }.sortedBy { it.first }.map { it.second }

        val topics = if (position == 1) {
            val matchedByName = sortedTopics.any { isRemindersName(it.name) }
            sortedTopics.mapIndexed { idx, topic ->
                val isReminders = if (matchedByName) isRemindersName(topic.name) else idx == 0
                topic.copy(reminders = isReminders, collapsed = topic.collapsed && !isReminders)
            }
        } else sortedTopics

        val warnings = topics.sumOf { t -> t.items.count { it.warning } }

        return Integrity(
            domainId = domainId,
            position = position,
            name = text(d["name"]),
            encryptedName = selfContained(text(d["encrypted_name"]), domainMeta),
            infoBox = text(d["info_box"]),
            encryptedInfoBox = selfContained(text(d["encrypted_info_box"]), domainMeta),
            rating = (d["rating"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull(),
            encryptedRating = text(d["encrypted_rating"]),
            color = text(d["color"]),
            topics = topics,
            warnings = warnings,
            quickLinks = parseQuickLinks(d["quick_links"]),
            encryptedQuickLinks = selfContained(text(d["encrypted_quick_links"]), domainMeta),
        )
    }

    /**
     * Persists a life domain's quick links on `lm_life_domains`.
     * When encrypted, [encrypted] holds the self-contained EncryptedField JSON and `quick_links` is cleared to `[]`.
     */
    suspend fun saveQuickLinks(
        userId: String,
        domainId: String,
        plain: List<Shortcut>,
        encrypted: String?,
    ) {
        val body = buildJsonObject {
            if (encrypted != null) {
                put("quick_links", JsonArray(emptyList()))
                put("encrypted_quick_links", JsonPrimitive(encrypted))
            } else {
                put("quick_links", LifeMappJson.encodeToJsonElement(ListSerializer(Shortcut.serializer()), plain))
                put("encrypted_quick_links", JsonNull)
            }
        }
        authorized { token ->
            http.patch("${config.supabaseUrl}/rest/v1/lm_life_domains") {
                supabase(token)
                parameter("id", "eq.$domainId")
                parameter("user_id", "eq.$userId")
                header("Prefer", "return=minimal")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
    }

    private fun parseQuickLinks(element: JsonElement?): List<Shortcut> = when (element) {
        is JsonArray -> runCatching {
            LifeMappJson.decodeFromJsonElement(ListSerializer(Shortcut.serializer()), element)
        }.getOrDefault(emptyList())
        is JsonPrimitive -> element.contentOrNull?.let { raw ->
            runCatching { LifeMappJson.decodeFromString(ListSerializer(Shortcut.serializer()), raw) }.getOrNull()
        }.orEmpty()
        else -> emptyList()
    }

    /** A text[] column: its strings, empty when missing */
    private fun strings(element: kotlinx.serialization.json.JsonElement?): List<String> =
        (element as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }.orEmpty()

    private fun isRemindersName(name: String?): Boolean =
        name != null && REMINDERS_NAMES.any { name.lowercase().contains(it) }

    private companion object {
        val REMINDERS_NAMES = listOf("reminders", "recordatorios", "erinnerungen")
    }

    private fun selfContained(value: String?, metadata: JsonObject?): String? {
        if (value == null) return null
        if (EncryptedField.parse(value) != null) return value
        val iv = (metadata?.get("iv") as? JsonPrimitive)?.contentOrNull ?: return null
        val tag = (metadata["tag"] as? JsonPrimitive)?.contentOrNull ?: return null
        return JsonObject(mapOf("encrypted" to JsonPrimitive(value), "iv" to JsonPrimitive(iv), "tag" to JsonPrimitive(tag))).toString()
    }
}

