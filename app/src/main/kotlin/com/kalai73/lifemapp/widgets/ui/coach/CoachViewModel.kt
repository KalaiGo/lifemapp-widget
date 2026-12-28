package com.kalai73.lifemapp.widgets.ui.coach

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kalai73.lifemapp.widgets.core.data.LifeMappGraph
import com.kalai73.lifemapp.widgets.core.model.CoachChatMessage
import com.kalai73.lifemapp.widgets.core.model.CoachData
import com.kalai73.lifemapp.widgets.core.presentation.IntegrityUi
import com.kalai73.lifemapp.widgets.core.presentation.TaskUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class CoachTab { CHAT, EXPERIMENTS, DECISIONS, SESSIONS }

data class CoachUiState(
    val tab: CoachTab = CoachTab.CHAT,
    val data: CoachData = CoachData(),
    val messages: List<CoachChatMessage> = emptyList(),
    val focusedDomainIds: Set<String> = emptySet(),
    val loadingData: Boolean = false,
    val sendingChat: Boolean = false,
    val creditsRemaining: Int? = null,
    val error: String? = null,
)

class CoachViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = LifeMappGraph.get(app)
    private val _state = MutableStateFlow(CoachUiState())
    val state: StateFlow<CoachUiState> = _state.asStateFlow()

    fun setTab(tab: CoachTab) { _state.update { it.copy(tab = tab) } }

    fun toggleFocusedDomain(domainId: String) {
        _state.update { s ->
            val next = if (domainId in s.focusedDomainIds) s.focusedDomainIds - domainId else s.focusedDomainIds + domainId
            s.copy(focusedDomainIds = next)
        }
    }

    fun newChat() {
        _state.update { it.copy(messages = emptyList(), error = null) }
    }

    fun load() {
        _state.update { it.copy(loadingData = true, error = null) }
        viewModelScope.launch {
            try {
                val data = graph.coach.load()
                _state.update { it.copy(data = data, loadingData = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingData = false, error = e.message) }
            }
        }
    }

    fun pulseExperiment(experimentId: String, date: String, status: String) {
        viewModelScope.launch {
            _state.update { s ->
                s.copy(
                    data = s.data.copy(
                        experiments = s.data.experiments.map { exp ->
                            if (exp.id == experimentId) exp.copy(dailyLogs = exp.dailyLogs + (date to status)) else exp
                        },
                    ),
                )
            }
            try {
                graph.coach.pulseExperiment(experimentId, date, status)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message) }
                load()
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            try {
                graph.coach.deleteSession(sessionId)
                _state.update { s -> s.copy(data = s.data.copy(sessions = s.data.sessions.filterNot { it.id == sessionId })) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message) }
            }
        }
    }

    fun sendMessage(
        prompt: String,
        domains: List<IntegrityUi>,
        tasks: List<TaskUi>,
        viewMode: String,
    ) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || _state.value.sendingChat) return
        val nextMessages = _state.value.messages + CoachChatMessage(role = "user", content = trimmed)
        _state.update { it.copy(messages = nextMessages, sendingChat = true, error = null) }

        val domainsJson = buildJsonArray {
            domains.forEach { d ->
                add(buildJsonObject {
                    put("id", d.domainId)
                    put("name", d.name ?: "Domain ${d.position}")
                    d.rating?.let { put("rating", it) }
                    d.infoBox?.let { put("infoBox", it) }
                })
            }
        }
        val tasksJson = buildJsonArray {
            tasks.take(40).forEach { task ->
                add(buildJsonObject {
                    put("id", task.id)
                    put("title", task.title ?: "Encrypted task")
                    put("priority", task.priority)
                    task.dueDate?.let { put("dueDate", it.toString()) }
                    task.listName?.let { put("projectName", it) }
                })
            }
        }

        viewModelScope.launch {
            try {
                val res = graph.coach.chat(
                    messages = nextMessages,
                    domainsContext = domainsJson,
                    focusedDomainIds = _state.value.focusedDomainIds.toList(),
                    tasksContext = tasksJson,
                    viewMode = viewMode,
                )
                val assistant = CoachChatMessage(role = "assistant", content = res.reply.ifBlank { "No response." })
                _state.update {
                    it.copy(
                        messages = nextMessages + assistant,
                        sendingChat = false,
                        creditsRemaining = res.creditsRemaining ?: it.creditsRemaining,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sendingChat = false, error = e.message) }
            }
        }
    }
}
