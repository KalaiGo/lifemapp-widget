package com.kalai73.lifemapp.widgets.ui.clinic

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalai73.lifemapp.widgets.R
import com.kalai73.lifemapp.widgets.core.designsystem.LoadingSpinner
import com.kalai73.lifemapp.widgets.core.designsystem.LucideIcons
import com.kalai73.lifemapp.widgets.core.model.ClinicProfile
import com.kalai73.lifemapp.widgets.core.model.MedicationEntry
import com.kalai73.lifemapp.widgets.core.model.SymptomEntry
import com.kalai73.lifemapp.widgets.core.model.TreatmentEntry
import com.kalai73.lifemapp.widgets.ui.ActionButton
import com.kalai73.lifemapp.widgets.ui.Ic
import com.kalai73.lifemapp.widgets.ui.LocalTok
import com.kalai73.lifemapp.widgets.ui.framed
import com.kalai73.lifemapp.widgets.ui.sidepanel.PanelChip
import com.kalai73.lifemapp.widgets.ui.sidepanel.PanelIconButton
import com.kalai73.lifemapp.widgets.ui.sidepanel.SaveStatus
import java.time.LocalDate
import kotlin.math.roundToInt

/** Native Health / Clinic History panel hosted in SidePanelHost (PanelMode.HEALTH). */
@Composable
internal fun ClinicHistoryPane(
    vm: ClinicHistoryViewModel,
    onUnlock: () -> Unit,
) {
    val t = LocalTok.current
    val state by vm.state.collectAsState()

    LaunchedEffect(Unit) { vm.load() }

    var editingMed by remember { mutableStateOf<MedicationEntry?>(null) }
    var editingTreatment by remember { mutableStateOf<TreatmentEntry?>(null) }
    var editingSymptom by remember { mutableStateOf<SymptomEntry?>(null) }

    editingMed?.let { med ->
        MedicationDialog(
            initial = med,
            onDismiss = { editingMed = null },
            onSave = { vm.upsertMedication(it); editingMed = null },
        )
    }
    editingTreatment?.let { tr ->
        TreatmentDialog(
            initial = tr,
            onDismiss = { editingTreatment = null },
            onSave = { vm.upsertTreatment(it); editingTreatment = null },
        )
    }
    editingSymptom?.let { sym ->
        SymptomDialog(
            initial = sym,
            onDismiss = { editingSymptom = null },
            onSave = { vm.upsertSymptom(it); editingSymptom = null },
        )
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        // Tab bar
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PanelChip(stringResource(R.string.clinic_tab_profile), state.tab == ClinicTab.PROFILE) { vm.setTab(ClinicTab.PROFILE) }
            PanelChip(stringResource(R.string.clinic_tab_medications), state.tab == ClinicTab.MEDICATIONS, count = state.data.medications.size) { vm.setTab(ClinicTab.MEDICATIONS) }
            PanelChip(stringResource(R.string.clinic_tab_treatments), state.tab == ClinicTab.TREATMENTS, count = state.data.treatments.size) { vm.setTab(ClinicTab.TREATMENTS) }
            PanelChip(stringResource(R.string.clinic_tab_symptoms), state.tab == ClinicTab.SYMPTOMS, count = state.data.symptoms.size) { vm.setTab(ClinicTab.SYMPTOMS) }
        }

        if (state.saveStatus == SaveStatus.SAVING || state.saveStatus == SaveStatus.SAVED || state.error != null) {
            Spacer(Modifier.height(6.dp))
            val statusText = when {
                state.error != null -> state.error!!
                state.saveStatus == SaveStatus.SAVING -> "Saving…"
                else -> "Saved"
            }
            Text(statusText, style = t.caption(10.sp, if (state.error != null) t.destructive else t.accent))
        }

        Spacer(Modifier.height(10.dp))

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LoadingSpinner(Modifier.size(24.dp), color = t.accent)
            }
            state.locked -> Column(
                Modifier.fillMaxWidth().framed(t, t.well, edge = t.line, cut = 8.dp).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Ic(LucideIcons.LOCK, 24.dp, t.ink)
                Text(stringResource(R.string.clinic_locked), style = t.body(13.sp, t.text))
                ActionButton(Modifier.fillMaxWidth(), LucideIcons.LOCK, stringResource(R.string.unlock_button), onClick = onUnlock)
            }
            else -> when (state.tab) {
                ClinicTab.PROFILE -> ProfileTab(state.data.profile, vm::saveProfile)
                ClinicTab.MEDICATIONS -> MedicationsTab(
                    items = state.data.medications,
                    onAdd = { editingMed = MedicationEntry(id = "", startDate = LocalDate.now().toString()) },
                    onEdit = { editingMed = it },
                    onDelete = vm::deleteMedication,
                )
                ClinicTab.TREATMENTS -> TreatmentsTab(
                    items = state.data.treatments,
                    onAdd = { editingTreatment = TreatmentEntry(id = "", date = LocalDate.now().toString()) },
                    onEdit = { editingTreatment = it },
                    onDelete = vm::deleteTreatment,
                )
                ClinicTab.SYMPTOMS -> SymptomsTab(
                    items = state.data.symptoms,
                    onAdd = { editingSymptom = SymptomEntry(id = "", date = LocalDate.now().toString()) },
                    onEdit = { editingSymptom = it },
                    onDelete = vm::deleteSymptom,
                )
            }
        }
    }
}

@Composable
private fun ProfileTab(profile: ClinicProfile, onSave: (ClinicProfile) -> Unit) {
    var bloodType by remember(profile) { mutableStateOf(profile.bloodType) }
    var allergies by remember(profile) { mutableStateOf(profile.allergies) }
    var conditions by remember(profile) { mutableStateOf(profile.chronicConditions) }
    var doctor by remember(profile) { mutableStateOf(profile.primaryDoctor) }
    var emergency by remember(profile) { mutableStateOf(profile.emergencyContact) }
    var notes by remember(profile) { mutableStateOf(profile.notes) }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { OutlinedTextField(bloodType, { bloodType = it }, label = { Text(stringResource(R.string.clinic_blood_type)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(allergies, { allergies = it }, label = { Text(stringResource(R.string.clinic_allergies)) }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(conditions, { conditions = it }, label = { Text(stringResource(R.string.clinic_conditions)) }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(doctor, { doctor = it }, label = { Text(stringResource(R.string.clinic_doctor)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(emergency, { emergency = it }, label = { Text(stringResource(R.string.clinic_emergency)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.clinic_notes)) }, minLines = 3, modifier = Modifier.fillMaxWidth()) }
        item {
            ActionButton(Modifier.fillMaxWidth(), LucideIcons.CHECK, stringResource(R.string.item_done)) {
                onSave(ClinicProfile(bloodType, allergies, conditions, doctor, emergency, notes))
            }
        }
    }
}

@Composable
private fun MedicationsTab(
    items: List<MedicationEntry>,
    onAdd: () -> Unit,
    onEdit: (MedicationEntry) -> Unit,
    onDelete: (String) -> Unit,
) {
    val t = LocalTok.current
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ActionButton(Modifier.fillMaxWidth(), LucideIcons.ADD, stringResource(R.string.clinic_add_medication), onClick = onAdd) }
        if (items.isEmpty()) {
            item { Text(stringResource(R.string.clinic_empty), style = t.body(13.sp, t.dim), modifier = Modifier.padding(top = 8.dp)) }
        } else {
            items(items, key = { it.id }) { m ->
                Row(
                    Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.35f), edge = t.line, cut = 6.dp)
                        .clickable { onEdit(m) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(m.name.ifBlank { "Untitled" }, style = t.body(14.sp, t.ink, FontWeight.Bold))
                        val meta = listOfNotNull(m.dosage.takeIf { it.isNotBlank() }, m.frequency.takeIf { it.isNotBlank() }, m.status.uppercase()).joinToString(" · ")
                        Text(meta, style = t.caption(11.sp, t.dim))
                        if (m.notes.isNotBlank()) Text(m.notes, style = t.body(12.sp, t.text))
                    }
                    PanelIconButton(LucideIcons.TRASH, stringResource(R.string.item_delete), tint = t.destructive) { onDelete(m.id) }
                }
            }
        }
    }
}

@Composable
private fun TreatmentsTab(
    items: List<TreatmentEntry>,
    onAdd: () -> Unit,
    onEdit: (TreatmentEntry) -> Unit,
    onDelete: (String) -> Unit,
) {
    val t = LocalTok.current
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ActionButton(Modifier.fillMaxWidth(), LucideIcons.ADD, stringResource(R.string.clinic_add_treatment), onClick = onAdd) }
        if (items.isEmpty()) {
            item { Text(stringResource(R.string.clinic_empty), style = t.body(13.sp, t.dim), modifier = Modifier.padding(top = 8.dp)) }
        } else {
            items(items, key = { it.id }) { tr ->
                Row(
                    Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.35f), edge = t.line, cut = 6.dp)
                        .clickable { onEdit(tr) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr.title.ifBlank { "Untitled" }, style = t.body(14.sp, t.ink, FontWeight.Bold))
                        val meta = listOfNotNull(tr.category.uppercase(), tr.date.takeIf { it.isNotBlank() }, tr.provider.takeIf { it.isNotBlank() }, tr.status.uppercase()).joinToString(" · ")
                        Text(meta, style = t.caption(11.sp, t.dim))
                        if (tr.outcome.isNotBlank()) Text(tr.outcome, style = t.body(12.sp, t.text))
                    }
                    PanelIconButton(LucideIcons.TRASH, stringResource(R.string.item_delete), tint = t.destructive) { onDelete(tr.id) }
                }
            }
        }
    }
}

@Composable
private fun SymptomsTab(
    items: List<SymptomEntry>,
    onAdd: () -> Unit,
    onEdit: (SymptomEntry) -> Unit,
    onDelete: (String) -> Unit,
) {
    val t = LocalTok.current
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ActionButton(Modifier.fillMaxWidth(), LucideIcons.ADD, stringResource(R.string.clinic_add_symptom), onClick = onAdd) }
        if (items.isEmpty()) {
            item { Text(stringResource(R.string.clinic_empty), style = t.body(13.sp, t.dim), modifier = Modifier.padding(top = 8.dp)) }
        } else {
            items(items, key = { it.id }) { sym ->
                Row(
                    Modifier.fillMaxWidth().framed(t, t.well.copy(alpha = 0.35f), edge = t.line, cut = 6.dp)
                        .clickable { onEdit(sym) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${sym.name.ifBlank { "Untitled" }} (${sym.severity}/10)", style = t.body(14.sp, t.ink, FontWeight.Bold))
                        val meta = listOfNotNull(sym.date.takeIf { it.isNotBlank() }, sym.duration.takeIf { it.isNotBlank() }, sym.status.uppercase()).joinToString(" · ")
                        Text(meta, style = t.caption(11.sp, t.dim))
                        if (sym.triggers.isNotBlank()) Text("Triggers: ${sym.triggers}", style = t.body(12.sp, t.text))
                    }
                    PanelIconButton(LucideIcons.TRASH, stringResource(R.string.item_delete), tint = t.destructive) { onDelete(sym.id) }
                }
            }
        }
    }
}

@Composable
private fun MedicationDialog(initial: MedicationEntry, onDismiss: () -> Unit, onSave: (MedicationEntry) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var dosage by remember { mutableStateOf(initial.dosage) }
    var frequency by remember { mutableStateOf(initial.frequency) }
    var status by remember { mutableStateOf(initial.status) }
    var notes by remember { mutableStateOf(initial.notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clinic_add_medication)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dosage, { dosage = it }, label = { Text("Dosage") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(frequency, { frequency = it }, label = { Text("Frequency") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("active", "paused", "stopped").forEach { s ->
                        PanelChip(s.replaceFirstChar { it.uppercase() }, status == s) { status = s }
                    }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.clinic_notes)) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(name = name, dosage = dosage, frequency = frequency, status = status, notes = notes)) }) {
                Text(stringResource(R.string.item_done))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.item_close)) } },
    )
}

@Composable
private fun TreatmentDialog(initial: TreatmentEntry, onDismiss: () -> Unit, onSave: (TreatmentEntry) -> Unit) {
    var title by remember { mutableStateOf(initial.title) }
    var category by remember { mutableStateOf(initial.category) }
    var provider by remember { mutableStateOf(initial.provider) }
    var date by remember { mutableStateOf(initial.date) }
    var status by remember { mutableStateOf(initial.status) }
    var outcome by remember { mutableStateOf(initial.outcome) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clinic_add_treatment)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("visit", "treatment", "procedure", "therapy", "vaccination", "lab").forEach { c ->
                        PanelChip(c.replaceFirstChar { it.uppercase() }, category == c) { category = c }
                    }
                }
                OutlinedTextField(provider, { provider = it }, label = { Text("Provider") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("scheduled", "ongoing", "completed").forEach { s ->
                        PanelChip(s.replaceFirstChar { it.uppercase() }, status == s) { status = s }
                    }
                }
                OutlinedTextField(outcome, { outcome = it }, label = { Text("Outcome / Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(title = title, category = category, provider = provider, date = date, status = status, outcome = outcome)) }) {
                Text(stringResource(R.string.item_done))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.item_close)) } },
    )
}

@Composable
private fun SymptomDialog(initial: SymptomEntry, onDismiss: () -> Unit, onSave: (SymptomEntry) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var severity by remember { mutableIntStateOf(initial.severity.coerceIn(1, 10)) }
    var date by remember { mutableStateOf(initial.date) }
    var triggers by remember { mutableStateOf(initial.triggers) }
    var status by remember { mutableStateOf(initial.status) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clinic_add_symptom)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Symptom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Severity: $severity / 10", fontSize = 12.sp)
                Slider(value = severity.toFloat(), onValueChange = { severity = it.roundToInt() }, valueRange = 1f..10f, steps = 8)
                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(triggers, { triggers = it }, label = { Text("Triggers") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("active", "resolved").forEach { s ->
                        PanelChip(s.replaceFirstChar { it.uppercase() }, status == s) { status = s }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(name = name, severity = severity, date = date, triggers = triggers, status = status)) }) {
                Text(stringResource(R.string.item_done))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.item_close)) } },
    )
}
