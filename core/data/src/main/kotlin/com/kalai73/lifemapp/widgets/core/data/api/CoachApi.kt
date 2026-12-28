package com.kalai73.lifemapp.widgets.core.data.api

import com.kalai73.lifemapp.widgets.core.model.CoachChatMessage
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Admin-gated Coach Pillar & Chat API (`/api/coach`, `/api/coach/chat`). */
class CoachApi internal constructor(client: ApiClient) : ApiArea(client) {

    suspend fun loadRaw(): JsonObject {
        val response = authorized { token ->
            http.get("${config.webUrl}/api/coach") {
                bearerAuth(token)
            }
        }
        return response.body()
    }

    suspend fun pulseExperiment(experimentId: String, date: String, status: String) {
        val body = buildJsonObject {
            put("action", "pulse_experiment")
            put("experimentId", experimentId)
            put("date", date)
            put("status", status)
        }
        authorized { token ->
            http.patch("${config.webUrl}/api/coach") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
    }

    suspend fun deleteSession(sessionId: String) {
        authorized { token ->
            http.delete("${config.webUrl}/api/coach") {
                bearerAuth(token)
                parameter("sessionId", sessionId)
            }
        }
    }

    suspend fun sendChat(
        messages: List<CoachChatMessage>,
        domainsContext: JsonArray,
        focusedDomainIds: List<String>,
        tasksContext: JsonArray,
        viewMode: String,
    ): JsonObject {
        val body = buildJsonObject {
            put("messages", buildJsonArray {
                messages.forEach { msg ->
                    add(buildJsonObject {
                        put("role", msg.role)
                        put("content", msg.content)
                    })
                }
            })
            put("domains", domainsContext)
            put("focusedDomainIds", buildJsonArray { focusedDomainIds.forEach { add(JsonPrimitive(it)) } })
            put("tasks", tasksContext)
            put("viewMode", viewMode)
        }
        val response = authorized { token ->
            http.post("${config.webUrl}/api/coach/chat") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
        return response.body()
    }
}
