package com.kalai73.lifemapp.widgets.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CoachExperiment(
    val id: String,
    val title: String = "",
    val hypothesis: String = "",
    val status: String = "active",
    @SerialName("daily_logs") val dailyLogs: Map<String, String> = emptyMap(),
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class CoachSession(
    val id: String,
    @SerialName("session_date") val sessionDate: String = "",
    val title: String = "",
    val summary: String = "",
    val commitments: List<String> = emptyList(),
)

@Serializable
data class CoachDecision(
    val id: String,
    val title: String = "",
    val rationale: String = "",
    val status: String = "open",
    @SerialName("decided_at") val decidedAt: String = "",
    @SerialName("actual_outcome") val actualOutcome: String? = null,
)

data class CoachData(
    val experiments: List<CoachExperiment> = emptyList(),
    val sessions: List<CoachSession> = emptyList(),
    val decisions: List<CoachDecision> = emptyList(),
    val pendingProposalsCount: Int = 0,
)

@Serializable
data class CoachChatMessage(
    val role: String,
    val content: String,
)

data class CoachChatReply(
    val reply: String,
    val creditsRemaining: Int? = null,
)
