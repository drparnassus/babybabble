package com.drparnassus.babybabble

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.drparnassus.babybabble.data.BabyBabbleRepository
import com.drparnassus.babybabble.data.Child
import com.drparnassus.babybabble.data.Clip
import com.drparnassus.babybabble.data.Session
import com.drparnassus.babybabble.ingest.RecordingService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
    val child: Child,
    val sessions: List<Session>,
)

sealed interface AppUiState {
    data object Loading : AppUiState
    data object FirstLaunch : AppUiState
    data class Home(val home: HomeState) : AppUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    application: Application,
    private val repository: BabyBabbleRepository,
) : AndroidViewModel(application) {

    val uiState: StateFlow<AppUiState> = repository.observeChildren()
        .flatMapLatest { children ->
            val child = children.firstOrNull()
            if (child == null) {
                flowOf(AppUiState.FirstLaunch)
            } else {
                repository.observeSessions(child.id).map { sessions ->
                    AppUiState.Home(HomeState(child, sessions))
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppUiState.Loading,
        )

    private val _showRecorder = MutableStateFlow(false)
    val showRecorder: StateFlow<Boolean> = _showRecorder.asStateFlow()

    private val _playlistSessionId = MutableStateFlow<Long?>(null)
    val playlistSessionId: StateFlow<Long?> = _playlistSessionId.asStateFlow()

    val playlistClips: StateFlow<List<Clip>> = _playlistSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList()) else repository.observeClips(sessionId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val recording: StateFlow<RecordingService.Snapshot?> = RecordingService.state

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            RecordingService.errors.collect { message ->
                _messages.tryEmit(message)
            }
        }
    }

    fun createChild(displayName: String, birthDateEpochDay: Long?) {
        val name = displayName.trim()
        if (name.isEmpty()) return
        viewModelScope.launch {
            repository.createChild(name, birthDateEpochDay)
        }
    }

    fun openRecorder() {
        _showRecorder.value = true
    }

    fun closeRecorder() {
        viewModelScope.launch {
            if (RecordingService.state.value != null) {
                RecordingService.discard(getApplication())
            }
            _showRecorder.value = false
        }
    }

    fun startRecording() {
        RecordingService.start(getApplication())
    }

    fun stopRecording() {
        viewModelScope.launch {
            val home = (uiState.value as? AppUiState.Home)?.home ?: return@launch
            val outcome = RecordingService.stop(getApplication())
            val error = outcome.error
            val result = outcome.result
            if (error != null) {
                _messages.tryEmit(error)
                return@launch
            }
            if (result == null || result.durationMs <= 0L) {
                _messages.tryEmit(getApplication<Application>().getString(R.string.record_empty))
                return@launch
            }
            repository.enqueueRecording(home.child.id, result.file)
            _showRecorder.value = false
        }
    }

    fun importUri(uri: Uri) {
        viewModelScope.launch {
            val home = (uiState.value as? AppUiState.Home)?.home ?: return@launch
            repository.enqueueImport(home.child.id, uri)
        }
    }

    fun cancelSession(sessionId: Long) {
        viewModelScope.launch {
            repository.cancelSession(sessionId)
        }
    }

    fun openPlaylist(sessionId: Long) {
        _playlistSessionId.value = sessionId
    }

    fun closePlaylist() {
        _playlistSessionId.value = null
    }

    fun clipPlayFailed() {
        _messages.tryEmit(getApplication<Application>().getString(R.string.playlist_play_failed))
    }

    companion object {
        fun factory(application: Application, repository: BabyBabbleRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(application, repository) as T
                }
            }
    }
}
