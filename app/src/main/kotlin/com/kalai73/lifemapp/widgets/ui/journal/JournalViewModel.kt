package com.kalai73.lifemapp.widgets.ui.journal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kalai73.lifemapp.widgets.core.data.LifeMappGraph
import com.kalai73.lifemapp.widgets.core.data.repository.DiaryHistoryResult
import com.kalai73.lifemapp.widgets.core.data.repository.DiaryLoadResult
import com.kalai73.lifemapp.widgets.core.model.DiaryEntry
import com.kalai73.lifemapp.widgets.ui.sidepanel.SaveStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class JournalUiState(
    val selectedDate: String = LocalDate.now().toString(),
    val moodScore: Int? = null,
    val description: String = "",
    val todayMoodScore: Int? = null,
    val history: List<DiaryEntry> = emptyList(),
    val maxChars: Int = 300,
    val historyDays: Int = 30,
    val loading: Boolean = false,
    val locked: Boolean = false,
    val saveStatus: SaveStatus = SaveStatus.IDLE,
    val error: String? = null,
) {
    val isSelectedDateLocked: Boolean
        get() {
            val target = runCatching { LocalDate.parse(selectedDate) }.getOrNull() ?: return false
            val diff = ChronoUnit.DAYS.between(target, LocalDate.now())
            return diff > historyDays
        }
}

class JournalViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = LifeMappGraph.get(app)
    private val _state = MutableStateFlow(JournalUiState())
    val state: StateFlow<JournalUiState> = _state.asStateFlow()

    private var autosaveJob: Job? = null

    init {
        refreshLimitsAndToday()
    }

    fun refreshLimitsAndToday() {
        viewModelScope.launch {
            val limits = runCatching { graph.items.planLimits() }.getOrNull()
            if (limits != null) {
                _state.update { it.copy(maxChars = limits.maxJournalChars, historyDays = limits.journalHistoryDays) }
            }
            loadHistory()
            selectDate(_state.value.selectedDate)
        }
    }

    fun loadHistory() {
        viewModelScope.launch {
            val days = _state.value.historyDays.coerceAtLeast(30)
            when (val res = runCatching { graph.diary.loadHistory(days) }.getOrNull()) {
                is DiaryHistoryResult.Ok -> {
                    val todayStr = LocalDate.now().toString()
                    val todayEntry = res.entries.firstOrNull { it.entryDate == todayStr }
                    _state.update {
                        it.copy(
                            history = res.entries,
                            todayMoodScore = todayEntry?.moodScore ?: it.todayMoodScore,
                            locked = res.hasLockedEntries && res.entries.isEmpty(),
                        )
                    }
                }
                is DiaryHistoryResult.Locked -> _state.update { it.copy(locked = true) }
                null -> Unit
            }
        }
    }

    fun selectDate(date: String) {
        autosaveJob?.cancel()
        _state.update { it.copy(selectedDate = date, loading = true, error = null, saveStatus = SaveStatus.IDLE) }
        val cached = _state.value.history.firstOrNull { it.entryDate == date }
        if (cached != null) {
            _state.update {
                it.copy(
                    moodScore = cached.moodScore,
                    description = cached.description.orEmpty(),
                    loading = false,
                    locked = false,
                )
            }
            return
        }
        viewModelScope.launch {
            try {
                when (val res = graph.diary.loadEntry(date)) {
                    is DiaryLoadResult.Ok -> {
                        val todayStr = LocalDate.now().toString()
                        _state.update {
                            it.copy(
                                moodScore = res.entry?.moodScore,
                                description = res.entry?.description.orEmpty(),
                                todayMoodScore = if (date == todayStr) res.entry?.moodScore else it.todayMoodScore,
                                loading = false,
                                locked = false,
                            )
                        }
                    }
                    is DiaryLoadResult.Locked -> _state.update { it.copy(loading = false, locked = true) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message) }
            }
        }
    }

    /** Called when tapping one of the 5 mood icons in Integrity: opens today with that mood selected and saves it. */
    fun selectMoodForToday(score: Int) {
        val todayStr = LocalDate.now().toString()
        val cached = _state.value.history.firstOrNull { it.entryDate == todayStr }
        _state.update {
            it.copy(
                selectedDate = todayStr,
                moodScore = score,
                todayMoodScore = score,
                description = if (it.selectedDate == todayStr) it.description else cached?.description.orEmpty(),
                loading = false,
                error = null,
            )
        }
        scheduleSave(immediate = true)
    }

    fun setMoodScore(score: Int?) {
        val todayStr = LocalDate.now().toString()
        _state.update {
            it.copy(
                moodScore = score,
                todayMoodScore = if (it.selectedDate == todayStr) score else it.todayMoodScore,
            )
        }
        scheduleSave(immediate = true)
    }

    fun setDescription(text: String) {
        val capped = text.take(_state.value.maxChars)
        _state.update { it.copy(description = capped) }
        scheduleSave(immediate = false)
    }

    fun saveNow() = scheduleSave(immediate = true)

    private fun scheduleSave(immediate: Boolean) {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            if (!immediate) delay(800)
            val snap = _state.value
            if (snap.isSelectedDateLocked) return@launch
            if (snap.moodScore == null && snap.description.isBlank()) return@launch
            _state.update { it.copy(saveStatus = SaveStatus.SAVING, error = null) }
            try {
                val ok = graph.diary.saveEntry(snap.selectedDate, snap.moodScore, snap.description)
                if (!ok) {
                    _state.update { it.copy(locked = true, saveStatus = SaveStatus.FAILED) }
                } else {
                    val updatedEntry = DiaryEntry(
                        entryDate = snap.selectedDate,
                        moodScore = snap.moodScore,
                        description = snap.description.takeIf { it.isNotBlank() },
                    )
                    _state.update { s ->
                        val nextHistory = (listOf(updatedEntry) + s.history.filterNot { it.entryDate == snap.selectedDate })
                            .sortedByDescending { it.entryDate }
                        s.copy(
                            history = nextHistory,
                            todayMoodScore = if (snap.selectedDate == LocalDate.now().toString()) snap.moodScore else s.todayMoodScore,
                            saveStatus = SaveStatus.SAVED,
                            locked = false,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saveStatus = SaveStatus.FAILED, error = e.message) }
            }
        }
    }

    fun deleteSelectedEntry() {
        autosaveJob?.cancel()
        val date = _state.value.selectedDate
        viewModelScope.launch {
            try {
                graph.diary.deleteEntry(date)
                val todayStr = LocalDate.now().toString()
                _state.update { s ->
                    s.copy(
                        moodScore = null,
                        description = "",
                        todayMoodScore = if (date == todayStr) null else s.todayMoodScore,
                        history = s.history.filterNot { it.entryDate == date },
                        saveStatus = SaveStatus.IDLE,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message) }
            }
        }
    }
}
