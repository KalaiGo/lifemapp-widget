package com.kalai73.lifemapp.widgets.ui.clinic

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kalai73.lifemapp.widgets.core.data.LifeMappGraph
import com.kalai73.lifemapp.widgets.core.data.repository.ClinicLoadResult
import com.kalai73.lifemapp.widgets.core.model.ClinicHistoryData
import com.kalai73.lifemapp.widgets.core.model.ClinicProfile
import com.kalai73.lifemapp.widgets.core.model.MedicationEntry
import com.kalai73.lifemapp.widgets.core.model.SymptomEntry
import com.kalai73.lifemapp.widgets.core.model.TreatmentEntry
import com.kalai73.lifemapp.widgets.ui.sidepanel.SaveStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

enum class ClinicTab { PROFILE, MEDICATIONS, TREATMENTS, SYMPTOMS }

data class ClinicUiState(
    val tab: ClinicTab = ClinicTab.PROFILE,
    val data: ClinicHistoryData = ClinicHistoryData(),
    val loading: Boolean = false,
    val locked: Boolean = false,
    val saveStatus: SaveStatus = SaveStatus.IDLE,
    val error: String? = null,
)

class ClinicHistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = LifeMappGraph.get(app)
    private val _state = MutableStateFlow(ClinicUiState())
    val state: StateFlow<ClinicUiState> = _state.asStateFlow()

    fun setTab(tab: ClinicTab) {
        _state.update { it.copy(tab = tab) }
    }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                when (val res = graph.clinicHistory.load()) {
                    is ClinicLoadResult.Ok -> _state.update { it.copy(data = res.data, loading = false, locked = false) }
                    is ClinicLoadResult.Empty -> _state.update { it.copy(data = ClinicHistoryData(), loading = false, locked = false) }
                    is ClinicLoadResult.Locked -> _state.update { it.copy(loading = false, locked = true) }
                    is ClinicLoadResult.Error -> _state.update { it.copy(loading = false, error = res.message) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message) }
            }
        }
    }

    fun saveProfile(profile: ClinicProfile) {
        persist { it.copy(profile = profile) }
    }

    fun upsertMedication(entry: MedicationEntry) {
        val withId = if (entry.id.isBlank()) entry.copy(id = UUID.randomUUID().toString(), createdAt = Instant.now().toString()) else entry
        persist { d ->
            val exists = d.medications.any { it.id == withId.id }
            d.copy(medications = if (exists) d.medications.map { if (it.id == withId.id) withId else it } else listOf(withId) + d.medications)
        }
    }

    fun deleteMedication(id: String) {
        persist { d -> d.copy(medications = d.medications.filterNot { it.id == id }) }
    }

    fun upsertTreatment(entry: TreatmentEntry) {
        val withId = if (entry.id.isBlank()) entry.copy(id = UUID.randomUUID().toString(), createdAt = Instant.now().toString()) else entry
        persist { d ->
            val exists = d.treatments.any { it.id == withId.id }
            d.copy(treatments = if (exists) d.treatments.map { if (it.id == withId.id) withId else it } else listOf(withId) + d.treatments)
        }
    }

    fun deleteTreatment(id: String) {
        persist { d -> d.copy(treatments = d.treatments.filterNot { it.id == id }) }
    }

    fun upsertSymptom(entry: SymptomEntry) {
        val withId = if (entry.id.isBlank()) entry.copy(id = UUID.randomUUID().toString(), createdAt = Instant.now().toString()) else entry
        persist { d ->
            val exists = d.symptoms.any { it.id == withId.id }
            d.copy(symptoms = if (exists) d.symptoms.map { if (it.id == withId.id) withId else it } else listOf(withId) + d.symptoms)
        }
    }

    fun deleteSymptom(id: String) {
        persist { d -> d.copy(symptoms = d.symptoms.filterNot { it.id == id }) }
    }

    private fun persist(transform: (ClinicHistoryData) -> ClinicHistoryData) {
        val next = transform(_state.value.data)
        _state.update { it.copy(data = next, saveStatus = SaveStatus.SAVING, error = null) }
        viewModelScope.launch {
            try {
                val ok = graph.clinicHistory.save(next)
                if (!ok) {
                    _state.update { it.copy(locked = true, saveStatus = SaveStatus.FAILED) }
                } else {
                    _state.update { it.copy(saveStatus = SaveStatus.SAVED, locked = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saveStatus = SaveStatus.FAILED, error = e.message) }
            }
        }
    }
}
