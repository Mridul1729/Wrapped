package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ArtistRotationItem
import com.example.data.ListeningWindow
import com.example.data.PhasesAnalytics
import com.example.data.PhasesRepositoryData
import com.example.data.RecapTemplateId
import com.example.data.RotationDisplayMode
import com.example.data.TemplateCategory
import com.example.data.ThemePreferencesRepository
import com.example.data.WindowSnapshot
import com.example.data.local.ArtworkCacheManager
import com.example.data.local.ListeningEventEntity
import com.example.data.local.ListeningVaultRepository
import com.example.data.local.PhasesDatabase
import com.example.data.local.SpotifyHistoryParser
import com.example.service.LiveNowPlaying
import com.example.service.LivePlaybackMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PhasesUiState(
    val isDarkTheme: Boolean = true,
    val selectedWindow: ListeningWindow = ListeningWindow.THIS_CYCLE,
    val snapshot: WindowSnapshot = PhasesRepositoryData.emptySnapshot(ListeningWindow.THIS_CYCLE),
    val year2026Snapshot: WindowSnapshot = PhasesRepositoryData.emptySnapshot(ListeningWindow.YEAR_2026),
    val rotationDisplayMode: RotationDisplayMode = RotationDisplayMode.ARTISTS,
    val activeArtistIndex: Int = 0,
    val liveNowPlaying: LiveNowPlaying? = null,
    val isLiveListenerEnabled: Boolean = false,
    val sessionScrobblesCount: Int = 0,
    val currentStorySlide: Int = 0,
    val totalStorySlides: Int = 7,
    val selectedTemplateCategory: TemplateCategory = TemplateCategory.ALL,
    val showVaultSheet: Boolean = false,
    val previewTemplate: RecapTemplateId? = null,
    val importStatusMessage: String? = null,
) {
    val activeArtist: ArtistRotationItem?
        get() = snapshot.rotation.getOrNull(activeArtistIndex) ?: snapshot.rotation.firstOrNull()

    val filteredTemplates: List<RecapTemplateId>
        get() = if (selectedTemplateCategory == TemplateCategory.ALL) {
            RecapTemplateId.entries
        } else {
            RecapTemplateId.entries.filter { it.category == selectedTemplateCategory }
        }
}

class PhasesViewModel(application: Application) : AndroidViewModel(application) {
    private val themeRepository = ThemePreferencesRepository(application.applicationContext)
    private val artworkCacheManager = ArtworkCacheManager(application.applicationContext)
    private val vaultRepository = ListeningVaultRepository(
        PhasesDatabase.getInstance(application.applicationContext).listeningDao(),
        artworkCacheManager,
    )

    private val selectedWindowFlow = MutableStateFlow(ListeningWindow.THIS_CYCLE)
    private val _uiState = MutableStateFlow(PhasesUiState())
    val uiState: StateFlow<PhasesUiState> = _uiState.asStateFlow()

    init {
        refreshLiveListenerStatus()

        viewModelScope.launch {
            combine(
                themeRepository.isDarkMoonTheme,
                vaultRepository.allEvents,
                selectedWindowFlow,
                LivePlaybackMonitor.nowPlaying,
                LivePlaybackMonitor.scrobbledCountThisSession,
            ) { isDark, events, window, liveNow, sessionScrobbles ->
                val windowSnap = PhasesAnalytics.computeSnapshot(events, window)
                val yearSnap = if (window == ListeningWindow.YEAR_2026) {
                    windowSnap
                } else {
                    PhasesAnalytics.computeSnapshot(events, ListeningWindow.YEAR_2026)
                }
                DataSnapshotBundle(isDark, window, windowSnap, yearSnap, liveNow, sessionScrobbles)
            }.collect { bundle ->
                _uiState.update { state ->
                    val safeArtistIdx = if (bundle.snapshot.rotation.isEmpty()) {
                        0
                    } else {
                        state.activeArtistIndex.coerceIn(0, bundle.snapshot.rotation.lastIndex)
                    }
                    state.copy(
                        isDarkTheme = bundle.isDark,
                        selectedWindow = bundle.window,
                        snapshot = bundle.snapshot,
                        year2026Snapshot = bundle.year2026Snapshot,
                        activeArtistIndex = safeArtistIdx,
                        liveNowPlaying = bundle.liveNow,
                        sessionScrobblesCount = bundle.sessionScrobbles,
                    )
                }
            }
        }
    }

    fun refreshLiveListenerStatus() {
        val enabled = LivePlaybackMonitor.isNotificationListenerEnabled(getApplication())
        _uiState.update { it.copy(isLiveListenerEnabled = enabled) }
    }

    fun toggleMoonTheme() {
        val nextDark = !_uiState.value.isDarkTheme
        _uiState.update { it.copy(isDarkTheme = nextDark) }
        viewModelScope.launch {
            themeRepository.setDarkMoonTheme(nextDark)
        }
    }

    fun setMoonTheme(isDark: Boolean) {
        _uiState.update { it.copy(isDarkTheme = isDark) }
        viewModelScope.launch {
            themeRepository.setDarkMoonTheme(isDark)
        }
    }

    fun selectWindow(window: ListeningWindow) {
        selectedWindowFlow.value = window
    }

    fun setRotationDisplayMode(mode: RotationDisplayMode) {
        _uiState.update { it.copy(rotationDisplayMode = mode) }
    }

    fun selectActiveArtist(index: Int) {
        _uiState.update { state ->
            val maxIdx = (state.snapshot.rotation.size - 1).coerceAtLeast(0)
            state.copy(activeArtistIndex = index.coerceIn(0, maxIdx))
        }
    }

    fun setStorySlide(index: Int) {
        _uiState.update { state ->
            state.copy(currentStorySlide = index.coerceIn(0, state.totalStorySlides - 1))
        }
    }

    fun selectTemplateCategory(category: TemplateCategory) {
        _uiState.update { it.copy(selectedTemplateCategory = category) }
    }

    fun openVaultSheet() {
        refreshLiveListenerStatus()
        _uiState.update { it.copy(showVaultSheet = true, importStatusMessage = null) }
    }

    fun dismissVaultSheet() {
        _uiState.update { it.copy(showVaultSheet = false, importStatusMessage = null) }
    }

    fun openTemplatePreview(templateId: RecapTemplateId) {
        _uiState.update { it.copy(previewTemplate = templateId) }
    }

    fun dismissTemplatePreview() {
        _uiState.update { it.copy(previewTemplate = null) }
    }

    fun importSpotifyJsonUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val importedEvents = withContext(Dispatchers.IO) {
                val resolver = getApplication<Application>().contentResolver
                val collected = mutableListOf<ListeningEventEntity>()
                uris.forEach { uri ->
                    runCatching {
                        resolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                            collected.addAll(SpotifyHistoryParser.parseJson(reader.readText()))
                        }
                    }
                }
                collected
            }

            if (importedEvents.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    vaultRepository.importSpotifyHistory(importedEvents)
                }
                _uiState.update {
                    it.copy(importStatusMessage = "Imported ${importedEvents.size} plays into local vault")
                }
            } else {
                _uiState.update {
                    it.copy(importStatusMessage = "No valid plays (>15s) found in selected JSON")
                }
            }
        }
    }

    fun deletePlay(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            vaultRepository.deleteEvent(id)
        }
    }

    fun clearVault() {
        viewModelScope.launch(Dispatchers.IO) {
            vaultRepository.clearAll()
        }
        _uiState.update { it.copy(importStatusMessage = "Local vault cleared") }
    }

    private data class DataSnapshotBundle(
        val isDark: Boolean,
        val window: ListeningWindow,
        val snapshot: WindowSnapshot,
        val year2026Snapshot: WindowSnapshot,
        val liveNow: LiveNowPlaying?,
        val sessionScrobbles: Int,
    )
}
