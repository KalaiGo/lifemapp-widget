package com.kalai73.lifemapp.widgets.core.data.repository

import com.kalai73.lifemapp.widgets.core.crypto.EncryptedField
import com.kalai73.lifemapp.widgets.core.data.api.CoachApi
import com.kalai73.lifemapp.widgets.core.model.CoachChatMessage
import com.kalai73.lifemapp.widgets.core.model.CoachChatReply
import com.kalai73.lifemapp.widgets.core.model.CoachData
import com.kalai73.lifemapp.widgets.core.model.CoachDecision
import com.kalai73.lifemapp.widgets.core.model.CoachExperiment
import com.kalai73.lifemapp.widgets.core.model.CoachSession
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Admin-gated AI Coach repository: fetches encrypted Coach entities from `/api/coach`,
 * decrypts fields on-device with the unlocked DEK, and sends contextual chat requests.
 */
class CoachRepository(
    private val api: CoachApi,
    private val dataKey: suspend () -> String?,
) {
    suspend fun load(): CoachData {
        val raw = api.loadRaw()
        val key = dataKey()

        fun str(o: JsonObject, field: String): String? = (o[field] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        fun dec(o: JsonObject, encField: String, plainField: String): String {
            val enc = str(o, encField)
            if (enc != null) {
                val decrypted = key?.let { EncryptedField.decrypt(enc, it) }
                if (decrypted != null) return decrypted
                return str(o, plainField)?.takeUnless { it == "[encrypted]" } ?: "Encrypted"
            }
            return str(o, plainField).orEmpty()
        }

        val experiments = (raw["experiments"] as? JsonArray).orEmpty().mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = str(o, "id") ?: return@mapNotNull null
            val logs = (o["daily_logs"] as? JsonObject)?.mapNotNull { (k, v) ->
                (v as? JsonPrimitive)?.contentOrNull?.let { k to it }
            }?.toMap().orEmpty()
            CoachExperiment(
                id = id,
                title = dec(o, "encrypted_title", "title"),
                hypothesis = dec(o, "encrypted_hypothesis", "hypothesis"),
                status = str(o, "status") ?: "active",
                dailyLogs = logs,
                createdAt = str(o, "created_at").orEmpty(),
            )
        }

        val sessions = (raw["sessions"] as? JsonArray).orEmpty().mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = str(o, "id") ?: return@mapNotNull null
            CoachSession(
                id = id,
                sessionDate = str(o, "session_date").orEmpty(),
                title = dec(o, "encrypted_title", "title").ifBlank { str(o, "session_date").orEmpty() },
                summary = dec(o, "encrypted_summary", "summary"),
            )
        }

        val decisions = (raw["decisions"] as? JsonArray).orEmpty().mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = str(o, "id") ?: return@mapNotNull null
            CoachDecision(
                id = id,
                title = dec(o, "encrypted_title", "title"),
                rationale = dec(o, "encrypted_rationale", "rationale"),
                status = str(o, "status") ?: "open",
                decidedAt = str(o, "decided_at").orEmpty(),
                actualOutcome = dec(o, "encrypted_actual_outcome", "actual_outcome").takeIf { it.isNotBlank() && it != "Encrypted" },
            )
        }

        val pending = (raw["pendingProposalsCount"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
        return CoachData(
            experiments = experiments,
            sessions = sessions,
            decisions = decisions,
            pendingProposalsCount = pending,
        )
    }

    suspend fun pulseExperiment(experimentId: String, date: String, status: String) {
        api.pulseExperiment(experimentId, date, status)
    }

    suspend fun deleteSession(sessionId: String) {
        api.deleteSession(sessionId)
    }

    suspend fun chat(
        messages: List<CoachChatMessage>,
        domainsContext: JsonArray,
        focusedDomainIds: List<String>,
        tasksContext: JsonArray,
        viewMode: String,
    ): CoachChatReply {
        val resp = api.sendChat(messages, domainsContext, focusedDomainIds, tasksContext, viewMode)
        val reply = (resp["reply"] as? JsonPrimitive)?.contentOrNull
            ?: (resp["message"] as? JsonPrimitive)?.contentOrNull
            ?: (resp["error"] as? JsonPrimitive)?.contentOrNull
            ?: ""
        val credits = (resp["creditsRemaining"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        return CoachChatReply(reply = reply, creditsRemaining = credits)
    }
}
