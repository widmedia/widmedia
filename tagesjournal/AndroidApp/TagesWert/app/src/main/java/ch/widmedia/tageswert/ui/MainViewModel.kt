package ch.widmedia.tageswert.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ch.widmedia.tageswert.R
import ch.widmedia.tageswert.data.model.TagEintrag
import ch.widmedia.tageswert.data.repository.EintragRepository
import ch.widmedia.tageswert.security.SecurityManager
import ch.widmedia.tageswert.utils.DateUtil
import ch.widmedia.tageswert.utils.ExportImportUtil
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

enum class TutorialStep {
    NONE,
    WELCOME,      // Point to calendar
    RATING,       // Point to rating scale
    NOTES,        // Point to entry text
    SAVE,         // Point to save button
    COLOR_EXPLANATION, // Back on main screen, explain color
    SETTINGS_DATA, // Settings page, explain export/import
    RESTART_INFO; // Main screen, point to restart button

    fun getStepNumber(): Int = when (this) {
        NONE -> 0
        WELCOME -> 1
        RATING -> 2
        NOTES -> 3
        SAVE -> 4
        COLOR_EXPLANATION -> 5
        SETTINGS_DATA -> 6
        RESTART_INFO -> 7
    }

    companion object {
        const val TOTAL_STEPS = 7
    }
}

data class MonatsStatistik(
    val label: String,
    val durchschnitt: Double,
    val anzahl: Int
)

data class UiState(
    val isLoading: Boolean = false,
    val errorResId: Int? = null,
    val successResId: Int? = null,
    val monatBewertungen: Map<String, Int> = emptyMap(),
    val lastExportTime: Long = 0L,
    val firstStartTime: Long = 0L,
    val isIntroShown: Boolean = false,
    val isPreferencesLoaded: Boolean = false,
    val tutorialStep: TutorialStep = TutorialStep.NONE,
    val targetRect: Rect? = null,
    val aktuellerMonat: LocalDate = LocalDate.now().withDayOfMonth(1),
    val currentLoginStreak: Int = 1,
    val longestLoginStreak: Int = 0,
    val isStreakProcessed: Boolean = true,
    val currentEntryStreak: Int = 0,
    val longestEntryStreak: Int = 0,
)

data class ImportSummary(
    val existingCount: Int,
    val newCount: Int,
    val startDate: String?,
    val endDate: String?,
    val neueEintraege: List<TagEintrag>
)

class MainViewModel(private val repository: EintragRepository) : ViewModel() {

    val alleEintraege: StateFlow<List<TagEintrag>> = repository.alleEintraege()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monatsStatistiken: StateFlow<List<MonatsStatistik>> = repository.alleEintraege()
        .map { eintraege ->
            val now = LocalDate.now()
            val last12Months = (0..11).map { YearMonth.from(now.minusMonths(it.toLong())) }.reversed()
            
            val grouped = eintraege.groupBy { 
                try {
                    YearMonth.parse(it.datum.substring(0, 7))
                } catch (_: Exception) {
                    null
                }
            }
            
            last12Months.map { ym ->
                val entries = grouped[ym] ?: emptyList()
                val avg = if (entries.isNotEmpty()) entries.map { it.bewertung }.average() else 0.0
                MonatsStatistik(
                    label = ym.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    durchschnitt = avg,
                    anzahl = entries.size
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    // Export password, loaded from the encrypted DB (null = not loaded yet)
    private val _exportPasswort = MutableStateFlow<String?>(null)
    val exportPasswort: StateFlow<String?> = _exportPasswort.asStateFlow()

    /**
     * Loads the export password from the encrypted DB. An old password from the
     * unprotected storage is moved into the DB first and then deleted there.
     */
    fun ladeExportPasswort(context: Context) {
        viewModelScope.launch {
            try {
                SecurityManager.getLegacyExportPassword(context)?.let { legacy ->
                    if (repository.exportPasswort() == null) {
                        repository.exportPasswortSpeichern(legacy)
                    }
                    SecurityManager.removeLegacyExportPassword(context)
                }
                _exportPasswort.value = repository.exportPasswort() ?: ""
            } catch (_: Exception) {
                _exportPasswort.value = ""
            }
        }
    }

    // Inactivity and locking
    private var inactivityJob: Job? = null
    private val _shouldLock = MutableStateFlow(false)
    val shouldLock: StateFlow<Boolean> = _shouldLock.asStateFlow()

    // Current editing state for autosave
    var editingEintrag by mutableStateOf<TagEintrag?>(null)
        private set

    init {
        ladeMonatBewertungen(LocalDate.now())
        resetInactivityTimer()
    }

    fun initStreaks(context: Context) {
        viewModelScope.launch {
            alleEintraege.collect { eintraege ->
                val streaks = calculateEntryStreaks(context, eintraege)
                _uiState.value = _uiState.value.copy(
                    currentEntryStreak = streaks.first,
                    longestEntryStreak = streaks.second
                )
            }
        }
    }

    private fun calculateEntryStreaks(context: Context, eintraege: List<TagEintrag>): Pair<Int, Int> {
        if (eintraege.isEmpty()) return 0 to SecurityManager.getLongestEntryStreak(context)

        val entryDates = eintraege.mapNotNull {
            try { LocalDate.parse(it.datum, DateUtil.ISO_FORMAT) } catch (_: Exception) { null }
        }.toSet()

        if (entryDates.isEmpty()) return 0 to SecurityManager.getLongestEntryStreak(context)

        val today = LocalDate.now()
        
        // Calculate current streak
        var currentStreak = 0
        var checkDate = today
        if (!entryDates.contains(today)) {
            checkDate = today.minusDays(1)
        }
        while (entryDates.contains(checkDate)) {
            currentStreak++
            checkDate = checkDate.minusDays(1)
        }

        // Calculate longest streak ever (including history)
        var maxStreak = 0
        var tempStreak = 0
        var lastDate: LocalDate? = null

        // Sort ascending to find streaks in history
        entryDates.sorted().forEach { date ->
            if (lastDate == null || date == lastDate.plusDays(1)) {
                tempStreak++
            } else {
                if (tempStreak > maxStreak) maxStreak = tempStreak
                tempStreak = 1
            }
            lastDate = date
        }
        if (tempStreak > maxStreak) maxStreak = tempStreak

        val savedLongest = SecurityManager.getLongestEntryStreak(context)
        if (maxStreak > savedLongest) {
            SecurityManager.saveLongestEntryStreak(context, maxStreak)
        } else {
            maxStreak = savedLongest
        }

        return currentStreak to maxStreak
    }

    fun loadLastExportTime(context: Context) {
        val time = SecurityManager.getLastExportTime(context)
        val firstStart = SecurityManager.getOrCreateFirstStartTime(context)
        val introShown = SecurityManager.isIntroShown(context)
        val longestEntry = SecurityManager.getLongestEntryStreak(context)
        _uiState.value = _uiState.value.copy(
            lastExportTime = time,
            firstStartTime = firstStart,
            isIntroShown = introShown,
            isPreferencesLoaded = true,
            longestEntryStreak = longestEntry
        )
        initStreaks(context)
    }

    private var streakChecked = false

    fun checkStreak(context: Context) {
        if (streakChecked) return
        streakChecked = true
        viewModelScope.launch {
            val (current, longest) = SecurityManager.updateAndGetStreak(context)
            _uiState.value = _uiState.value.copy(
                currentLoginStreak = current,
                longestLoginStreak = longest,
                isStreakProcessed = false
            )
        }
    }

    fun markStreakProcessed() {
        _uiState.value = _uiState.value.copy(isStreakProcessed = true)
    }

    fun setIntroShown(context: Context) {
        SecurityManager.setIntroShown(context, true)
        _uiState.value = _uiState.value.copy(isIntroShown = true)
    }

    fun startTutorial() {
        _uiState.value = _uiState.value.copy(
            tutorialStep = TutorialStep.WELCOME
        )
    }

    fun setTargetRect(rect: Rect?) {
        _uiState.value = _uiState.value.copy(targetRect = rect)
    }

    fun advanceTutorial(context: Context, onNavigate: (String) -> Unit, onBack: () -> Unit) {
        val current = _uiState.value.tutorialStep
        // Reset target rect for next step
        setTargetRect(null)

        when (current) {
            TutorialStep.WELCOME -> {
                // Navigate to entry screen for today
                val today = LocalDate.now()
                onNavigate(DateUtil.toIso(today))
                _uiState.value = _uiState.value.copy(tutorialStep = TutorialStep.RATING)
            }
            TutorialStep.RATING -> {
                _uiState.value = _uiState.value.copy(tutorialStep = TutorialStep.NOTES)
            }
            TutorialStep.NOTES -> {
                // Write bogus text and set rating
                updateEditing(bewertung = 9, notizen = "Ein schicker Tag. Gut vorangekommen und schönes Wetter.")
                _uiState.value = _uiState.value.copy(tutorialStep = TutorialStep.SAVE)
            }
            TutorialStep.SAVE -> {
                // Save and navigate back
                editingEintrag?.let {
                    speichern(it) {
                        onBack()
                        _uiState.value = _uiState.value.copy(
                            tutorialStep = TutorialStep.COLOR_EXPLANATION
                        )
                    }
                }
            }
            TutorialStep.COLOR_EXPLANATION -> {
                // Navigate to settings
                onNavigate(Ziel.Einstellungen.route)
                _uiState.value = _uiState.value.copy(tutorialStep = TutorialStep.SETTINGS_DATA)
            }
            TutorialStep.SETTINGS_DATA -> {
                onBack()
                _uiState.value = _uiState.value.copy(tutorialStep = TutorialStep.RESTART_INFO)
            }
            TutorialStep.RESTART_INFO -> {
                deleteTutorialEntry()
                setIntroShown(context)
                _uiState.value = _uiState.value.copy(tutorialStep = TutorialStep.NONE)
            }
            else -> {}
        }
    }

    fun skipTutorial(context: Context) {
        deleteTutorialEntry()
        setIntroShown(context)
        _uiState.value = _uiState.value.copy(tutorialStep = TutorialStep.NONE)
    }

    private fun deleteTutorialEntry() {
        viewModelScope.launch {
            val today = DateUtil.toIso(LocalDate.now())
            repository.eintraegeFuerDatum(today)?.let {
                repository.loeschen(it)
                ladeMonatBewertungen(LocalDate.now())
            }
        }
    }

    fun restartTutorial(context: Context) {
        SecurityManager.setIntroShown(context, false)
        _uiState.value = _uiState.value.copy(
            isIntroShown = false,
            tutorialStep = TutorialStep.NONE
        )
    }

    fun updateLastExportTime(context: Context) {
        val now = System.currentTimeMillis()
        SecurityManager.saveLastExportTime(context, now)
        _uiState.value = _uiState.value.copy(lastExportTime = now)
    }

    fun resetInactivityTimer() {
        _shouldLock.value = false
        inactivityJob?.cancel()
        inactivityJob = viewModelScope.launch {
            delay((10 * 60 * 1000).milliseconds) // 10 minutes
            autosave()
            _shouldLock.value = true
        }
    }

    private suspend fun autosave() {
        editingEintrag?.let {
            repository.speichern(it)
        }
    }

    fun startEditing(datum: String) {
        viewModelScope.launch {
            editingEintrag = repository.eintraegeFuerDatum(datum) ?: TagEintrag(datum = datum, bewertung = 5)
            // Sync current month with the entry being edited
            ladeMonatBewertungen(LocalDate.parse(datum, DateUtil.ISO_FORMAT))
        }
    }

    fun updateEditing(bewertung: Int? = null, notizen: String? = null) {
        editingEintrag = editingEintrag?.copy(
            bewertung = bewertung ?: editingEintrag?.bewertung ?: 5,
            notizen = notizen ?: editingEintrag?.notizen ?: ""
        )
    }

    fun stopEditing() {
        editingEintrag = null
    }

    fun ladeMonatBewertungen(datum: LocalDate) {
        viewModelScope.launch {
            val firstOfMonth = datum.withDayOfMonth(1)
            val bis = firstOfMonth.withDayOfMonth(firstOfMonth.lengthOfMonth())
            val bewertungen = repository.bewertungenFuerZeitraum(
                DateUtil.toIso(firstOfMonth),
                DateUtil.toIso(bis)
            )
            val map = bewertungen.associate { it.datum to it.bewertung }
            _uiState.value = _uiState.value.copy(
                monatBewertungen = map,
                aktuellerMonat = firstOfMonth
            )
        }
    }

    fun speichern(eintrag: TagEintrag, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.speichern(eintrag)
            // Refresh evaluations (using the date of the entry to ensure correct month is updated if visible)
            ladeMonatBewertungen(LocalDate.parse(eintrag.datum, DateUtil.ISO_FORMAT))
            _uiState.value = _uiState.value.copy(successResId = R.string.entry_saved)
            onDone()
        }
    }

    fun loeschen(eintrag: TagEintrag, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.loeschen(eintrag)
            ladeMonatBewertungen(LocalDate.parse(eintrag.datum, DateUtil.ISO_FORMAT))
            _uiState.value = _uiState.value.copy(successResId = R.string.entry_deleted)
            onDone()
        }
    }

    fun alleLoeschen(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.alleLoeschen()
            _uiState.value = _uiState.value.copy(
                monatBewertungen = emptyMap(),
                successResId = R.string.entries_deleted
            )
            onDone()
        }
    }

    fun getEncryptedExportData(context: Context, password: String, onResult: (ByteArray?) -> Unit) {
        viewModelScope.launch {
            try {
                val eintraege = repository.alleEintraegeListe()
                repository.exportPasswortSpeichern(password)
                _exportPasswort.value = password
                val data = ExportImportUtil.getEncryptedExportData(eintraege, password)
                onResult(data)
            } catch (_: Exception) {
                onResult(null)
            }
        }
    }

    fun prepareImport(
        context: Context,
        uri: Uri,
        password: String,
        onSuccess: (ImportSummary) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val neueEintraege = ExportImportUtil.importieren(context, uri, password)
                val existingEintraege = repository.alleEintraegeListe()

                val sorted = neueEintraege.sortedBy { it.datum }
                val startDate = sorted.firstOrNull()?.datum
                val endDate = sorted.lastOrNull()?.datum

                onSuccess(
                    ImportSummary(
                        existingCount = existingEintraege.size,
                        newCount = neueEintraege.size,
                        startDate = startDate,
                        endDate = endDate,
                        neueEintraege = neueEintraege
                    )
                )
            } catch (e: Exception) {
                onError(e.message ?: context.getString(R.string.error_unknown))
            }
        }
    }

    fun executeImport(eintraege: List<TagEintrag>, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.alleLoeschen()
            eintraege.forEach { repository.speichern(it.copy(id = 0)) }
            ladeMonatBewertungen(LocalDate.now())
            onSuccess()
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorResId = null, successResId = null)
    }

    class Factory(private val repository: EintragRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
