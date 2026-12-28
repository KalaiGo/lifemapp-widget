package com.kalai73.lifemapp.widgets.ui.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalai73.lifemapp.widgets.R
import com.kalai73.lifemapp.widgets.core.designsystem.LoadingSpinner
import com.kalai73.lifemapp.widgets.core.designsystem.LucideIcons
import com.kalai73.lifemapp.widgets.core.presentation.IntegrityUi
import com.kalai73.lifemapp.widgets.core.presentation.TaskUi
import com.kalai73.lifemapp.widgets.ui.Ic
import com.kalai73.lifemapp.widgets.ui.LocalTok
import com.kalai73.lifemapp.widgets.ui.domainName
import com.kalai73.lifemapp.widgets.ui.framed
import com.kalai73.lifemapp.widgets.ui.sidepanel.PanelChip
import com.kalai73.lifemapp.widgets.ui.sidepanel.PanelIconButton
import java.time.LocalDate

private val TODAY_PROMPTS = listOf(
    "What I am missing..." to "Review my life domains, scores, and active tasks and tell me what blind spots or neglected areas I might be missing right now.",
    "Make a decision..." to "I want to make a decision and evaluate it against my long-term goals, values, and current capacity. Ask me about it.",
    "Run experiments" to "Help me design or review 1–3 concrete, measurable daily behavioral experiments based on my life pillars for the next 14 days.",
)

private val FOLLOW_UP_CHIPS = listOf(
    "Turn into tasks" to "Turn the concrete next steps from this conversation into concise Life Mapp tasks.",
    "Challenge assumptions" to "Challenge my assumptions here—what blind spot or tradeoff am I missing?",
    "1 daily experiment" to "Distill this into one concrete, measurable daily experiment I can track for 14 days.",
)

/** Admin-gated AI Coach panel hosted in SidePanelHost (PanelMode.COACH). */
@Composable
internal fun CoachPane(
    vm: CoachViewModel,
    domains: List<IntegrityUi>,
    tasks: List<TaskUi>,
    viewMode: String,
) {
    val t = LocalTok.current
    val state by vm.state.collectAsState()

    LaunchedEffect(Unit) { vm.load() }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PanelChip(stringResource(R.string.coach_tab_chat), state.tab == CoachTab.CHAT) { vm.setTab(CoachTab.CHAT) }
            PanelChip(stringResource(R.string.coach_tab_experiments), state.tab == CoachTab.EXPERIMENTS, count = state.data.experiments.size) { vm.setTab(CoachTab.EXPERIMENTS) }
            PanelChip(stringResource(R.string.coach_tab_decisions), state.tab == CoachTab.DECISIONS, count = state.data.decisions.size) { vm.setTab(CoachTab.DECISIONS) }
            PanelChip(stringResource(R.string.coach_tab_sessions), state.tab == CoachTab.SESSIONS, count = state.data.sessions.size) { vm.setTab(CoachTab.SESSIONS) }
        }

        state.error?.let { err ->
            Spacer(Modifier.height(6.dp))
            Text(err, style = t.caption(11.sp, t.destructive))
        }

        Spacer(Modifier.height(10.dp))

        when (state.tab) {
            CoachTab.CHAT -> CoachChatTab(vm, state, domains, tasks, viewMode)
            CoachTab.EXPERIMENTS -> CoachExperimentsTab(vm, state)
            CoachTab.DECISIONS -> CoachDecisionsTab(state)
            CoachTab.SESSIONS -> CoachSessionsTab(vm, state)
        }
    }
}

@Composable
private fun CoachChatTab(
    vm: CoachViewModel,
    state: CoachUiState,
    domains: List<IntegrityUi>,
    tasks: List<TaskUi>,
    viewMode: String,
) {
    val t = LocalTok.current
    var input by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.messages.isEmpty()) {
                item("prompts") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TODAY_PROMPTS.forEach { (label, prompt) ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .framed(t, t.well.copy(alpha = 0.4f), edge = t.line, cut = 6.dp)
                                    .clickable { vm.sendMessage(prompt, domains, tasks, viewMode) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, style = t.body(13.sp, t.ink, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                                Ic(LucideIcons.CHEVRON_RIGHT, 14.dp, t.dim)
                            }
                        }
                    }
                }
            } else {
                items(state.messages) { msg ->
                    val isUser = msg.role == "user"
                    Box(
                        Modifier.fillMaxWidth().padding(start = if (isUser) 32.dp else 0.dp, end = if (isUser) 0.dp else 16.dp),
                        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart,
                    ) {
                        Column(
                            Modifier
                                .framed(
                                    t,
                                    if (isUser) t.accent.copy(alpha = 0.14f) else t.well.copy(alpha = 0.45f),
                                    edge = if (isUser) t.accent else t.line,
                                    cut = 6.dp,
                                )
                                .padding(10.dp),
                        ) {
                            Text(msg.content, style = t.body(13.sp, t.text))
                        }
                    }
                }
                if (!state.sendingChat) {
                    item("followups") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FOLLOW_UP_CHIPS.forEach { (label, prompt) ->
                                PanelChip(label, false) { vm.sendMessage(prompt, domains, tasks, viewMode) }
                            }
                            PanelChip(stringResource(R.string.coach_new_chat), false) { vm.newChat() }
                        }
                    }
                }
            }
            if (state.sendingChat) {
                item("loading") {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.CenterStart) {
                        LoadingSpinner(Modifier.size(18.dp), color = t.accent)
                    }
                }
            }
        }

        // Chat Context picker above composer (2f5b16f1)
        if (domains.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.coach_context), style = t.caption(10.sp, t.dim))
                state.creditsRemaining?.let { Text("$it credits", style = t.caption(10.sp, t.accent)) }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                domains.take(10).forEach { d ->
                    PanelChip(domainName(d), d.domainId in state.focusedDomainIds) { vm.toggleFocusedDomain(d.domainId) }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.4f), edge = t.line, cut = 6.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (input.isEmpty()) Text(stringResource(R.string.coach_input_hint), style = t.body(13.sp, t.dim))
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    textStyle = t.body(13.sp, t.text),
                    cursorBrush = SolidColor(t.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            TextButton(
                enabled = input.isNotBlank() && !state.sendingChat,
                onClick = {
                    val toSend = input
                    input = ""
                    vm.sendMessage(toSend, domains, tasks, viewMode)
                },
            ) {
                Text(stringResource(R.string.coach_send), color = t.accent, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CoachExperimentsTab(vm: CoachViewModel, state: CoachUiState) {
    val t = LocalTok.current
    val today = LocalDate.now().toString()
    if (state.loadingData) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingSpinner(Modifier.size(22.dp), color = t.accent) }
        return
    }
    if (state.data.experiments.isEmpty()) {
        Text(stringResource(R.string.coach_empty), style = t.body(13.sp, t.dim))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.data.experiments, key = { it.id }) { exp ->
            val todayStatus = exp.dailyLogs[today]
            Column(
                Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.35f), edge = t.line, cut = 6.dp).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(exp.title.ifBlank { "Experiment" }, style = t.body(14.sp, t.ink, FontWeight.Bold))
                if (exp.hypothesis.isNotBlank()) Text(exp.hypothesis, style = t.body(12.sp, t.dim))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PanelChip("Kept", todayStatus == "kept") { vm.pulseExperiment(exp.id, today, "kept") }
                    PanelChip("Missed", todayStatus == "missed") { vm.pulseExperiment(exp.id, today, "missed") }
                    PanelChip("N/A", todayStatus == "na") { vm.pulseExperiment(exp.id, today, "na") }
                }
            }
        }
    }
}

@Composable
private fun CoachDecisionsTab(state: CoachUiState) {
    val t = LocalTok.current
    if (state.data.decisions.isEmpty()) {
        Text(stringResource(R.string.coach_empty), style = t.body(13.sp, t.dim))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.data.decisions, key = { it.id }) { dec ->
            Column(
                Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.35f), edge = t.line, cut = 6.dp).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(dec.title.ifBlank { "Decision" }, style = t.body(14.sp, t.ink, FontWeight.Bold))
                Text(listOfNotNull(dec.status.uppercase(), dec.decidedAt.take(10).takeIf { it.isNotBlank() }).joinToString(" · "), style = t.caption(10.sp, t.dim))
                if (dec.rationale.isNotBlank()) Text(dec.rationale, style = t.body(12.sp, t.text))
            }
        }
    }
}

@Composable
private fun CoachSessionsTab(vm: CoachViewModel, state: CoachUiState) {
    val t = LocalTok.current
    if (state.data.sessions.isEmpty()) {
        Text(stringResource(R.string.coach_empty), style = t.body(13.sp, t.dim))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.data.sessions, key = { it.id }) { s ->
            Row(
                Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.35f), edge = t.line, cut = 6.dp).padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(s.title, style = t.body(14.sp, t.ink, FontWeight.Bold))
                    if (s.summary.isNotBlank()) Text(s.summary, style = t.body(12.sp, t.text))
                }
                Spacer(Modifier.width(6.dp))
                PanelIconButton(LucideIcons.TRASH, stringResource(R.string.item_delete), tint = t.destructive) {
                    vm.deleteSession(s.id)
                }
            }
        }
    }
}
