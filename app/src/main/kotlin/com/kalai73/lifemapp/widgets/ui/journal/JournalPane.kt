package com.kalai73.lifemapp.widgets.ui.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalai73.lifemapp.widgets.R
import com.kalai73.lifemapp.widgets.core.designsystem.LoadingSpinner
import com.kalai73.lifemapp.widgets.core.designsystem.LucideIcons
import com.kalai73.lifemapp.widgets.ui.ActionButton
import com.kalai73.lifemapp.widgets.ui.Ic
import com.kalai73.lifemapp.widgets.ui.LocalTok
import com.kalai73.lifemapp.widgets.ui.framed
import com.kalai73.lifemapp.widgets.ui.sidepanel.PanelIconButton
import com.kalai73.lifemapp.widgets.ui.sidepanel.SaveStatus
import java.time.LocalDate

/** Native Journal panel hosted inside SidePanelHost (PanelMode.JOURNAL). */
@Composable
internal fun JournalPane(
    vm: JournalViewModel,
    onUnlock: () -> Unit,
) {
    val t = LocalTok.current
    val state by vm.state.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }

    val selectedLocal = runCatching { LocalDate.parse(state.selectedDate) }.getOrDefault(LocalDate.now())
    val today = LocalDate.now()
    val canGoNext = selectedLocal.isBefore(today)

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.journal_delete)) },
            text = { Text(stringResource(R.string.journal_delete_confirm, state.selectedDate)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.deleteSelectedEntry() }) {
                    Text(stringResource(R.string.item_delete), color = t.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.item_close)) }
            },
        )
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.locked) {
            item("locked") {
                Column(
                    Modifier.fillMaxWidth().framed(t, t.well, edge = t.line, cut = 8.dp).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Ic(LucideIcons.LOCK, 24.dp, t.ink)
                    Text(stringResource(R.string.journal_locked_e2e), style = t.body(13.sp, t.text))
                    ActionButton(Modifier.fillMaxWidth(), LucideIcons.LOCK, stringResource(R.string.unlock_button), onClick = onUnlock)
                }
            }
        }

        // Date switcher
        item("date-nav") {
            Row(
                Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.5f), edge = t.line, cut = 6.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PanelIconButton(LucideIcons.CHEVRON_LEFT, stringResource(R.string.rating_back)) {
                    vm.selectDate(selectedLocal.minusDays(1).toString())
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (selectedLocal == today) "${stringResource(R.string.panel_today)} · ${state.selectedDate}" else state.selectedDate,
                        style = if (t.predator) t.label(14.sp, t.ink) else t.body(14.sp, t.ink, FontWeight.Bold),
                    )
                    when (state.saveStatus) {
                        SaveStatus.SAVING -> Text("Saving…", style = t.caption(10.sp, t.dim))
                        SaveStatus.SAVED -> Text("Saved", style = t.caption(10.sp, t.accent))
                        SaveStatus.FAILED -> Text(state.error ?: "Save failed", style = t.caption(10.sp, t.destructive))
                        SaveStatus.IDLE -> Unit
                    }
                }
                PanelIconButton(LucideIcons.CHEVRON_RIGHT, stringResource(R.string.rating_next), enabled = canGoNext) {
                    if (canGoNext) vm.selectDate(selectedLocal.plusDays(1).toString())
                }
            }
        }

        if (state.isSelectedDateLocked) {
            item("date-locked") {
                Text(
                    stringResource(R.string.journal_locked_date),
                    style = t.body(13.sp, t.dim),
                    modifier = Modifier.fillMaxWidth().framed(t, t.well, edge = t.line, cut = 6.dp).padding(12.dp),
                )
            }
        } else {
            // Mood picker
            item("mood-picker") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MOOD_OPTIONS.forEach { option ->
                        val selected = state.moodScore == option.score
                        val shape = if (t.predator) t.shape(4.dp) else RoundedCornerShape(10.dp)
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(if (selected) option.color.copy(alpha = 0.2f) else t.well.copy(alpha = 0.4f))
                                .border(if (selected) 1.5.dp else 1.dp, if (selected) option.color else t.line, shape)
                                .clickable { vm.setMoodScore(if (selected) null else option.score) }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Ic(
                                res = option.icon,
                                size = 20.dp,
                                tint = if (selected) option.color else option.color.copy(alpha = 0.7f),
                                desc = stringResource(option.labelRes),
                            )
                            Text("${option.score}", style = t.caption(10.sp, if (selected) option.color else t.dim))
                        }
                    }
                }
            }

            // Note editor
            item("editor") {
                Column(
                    Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.35f), edge = t.line, cut = 6.dp).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.loading) {
                        Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                            LoadingSpinner(Modifier.size(20.dp), color = t.accent)
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().heightIn(min = 110.dp)) {
                            if (state.description.isEmpty()) {
                                Text(stringResource(R.string.journal_note_hint), style = t.body(14.sp, t.dim))
                            }
                            BasicTextField(
                                value = state.description,
                                onValueChange = vm::setDescription,
                                textStyle = t.body(14.sp, t.text),
                                cursorBrush = SolidColor(t.accent),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${state.description.length} / ${state.maxChars}", style = t.caption(11.sp, t.dim))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (state.moodScore != null || state.description.isNotBlank()) {
                                PanelIconButton(LucideIcons.TRASH, stringResource(R.string.journal_delete), tint = t.destructive) {
                                    confirmDelete = true
                                }
                            }
                            TextButton(onClick = vm::saveNow) {
                                Text(stringResource(R.string.item_done), color = t.accent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // History header
        item("history-header") {
            Text(
                t.s(stringResource(R.string.journal_history)),
                style = if (t.predator) t.label(12.sp, t.dim) else t.caption(12.sp, t.dim).copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (state.history.isEmpty()) {
            item("empty") {
                Text(stringResource(R.string.journal_empty), style = t.body(13.sp, t.dim))
            }
        } else {
            items(state.history, key = { it.entryDate }) { entry ->
                val active = entry.entryDate == state.selectedDate
                val moodOpt = MOOD_OPTIONS.firstOrNull { it.score == entry.moodScore }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .framed(t, if (active) t.accent.copy(alpha = 0.12f) else t.well.copy(alpha = 0.3f), edge = if (active) t.accent else t.line, cut = 6.dp)
                        .clickable { vm.selectDate(entry.entryDate) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (moodOpt != null) {
                        Ic(moodOpt.icon, 18.dp, moodOpt.color, stringResource(moodOpt.labelRes))
                    } else {
                        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                            Text("·", style = t.body(16.sp, t.dim))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.entryDate, style = if (t.predator) t.label(12.sp, t.ink) else t.body(13.sp, t.ink, FontWeight.SemiBold))
                        entry.description?.takeIf { it.isNotBlank() }?.let { note ->
                            Text(note, style = t.body(12.sp, t.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
