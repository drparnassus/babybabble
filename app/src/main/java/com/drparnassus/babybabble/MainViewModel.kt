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
import com.drparnassus.babybabble.data.SessionStatus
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

data class SessionStats(
    val session: Session,
    val keptCount: Int,
    val droppedCount: Int,
    val favoriteCount: Int,
    val labelCounts: List<Pair<String, Int>>,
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

    private val _openSessionId = MutableStateFlow<Long?>(null)

    private val _showDebugPlaylist = MutableStateFlow(false)
    val showDebugPlaylist: StateFlow<Boolean> = _showDebugPlaylist.asStateFlow()

    private val _reviewing = MutableStateFlow(false)
    val reviewing: StateFlow<Boolean> = _reviewing.asStateFlow()

    private val _sessionStats = MutableStateFlow<SessionStats?>(null)
    val sessionStats: StateFlow<SessionStats?> = _sessionStats.asStateFlow()

    private val _showFavorites = MutableStateFlow(false)
    val showFavorites: StateFlow<Boolean> = _showFavorites.asStateFlow()

    val boardSessionId: StateFlow<Long?> = _openSessionId

    val boardClips: StateFlow<List<Clip>> = boardSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList()) else repository.observeClips(sessionId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val favoriteClips: StateFlow<List<Clip>> = uiState
        .flatMapLatest { state ->
            val childId = (state as? AppUiState.Home)?.home?.child?.id
            if (childId == null) flowOf(emptyList()) else repository.observeFavorited(childId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _pendingDelete = MutableSharedFlow<Clip>(extraBufferCapacity = 1)
    val pendingDelete = _pendingDelete.asSharedFlow()
    private var pendingDeletedClip: Clip? = null

    val recording: StateFlow<RecordingService.Snapshot?> = RecordingService.state

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            RecordingService.errors.collect { message ->
                _messages.tryEmit(message)
            }
        }
        viewModelScope.launch {
            var primed = false
            val seenDone = mutableSetOf<Long>()
            uiState.collect { state ->
                val home = (state as? AppUiState.Home)?.home ?: return@collect
                val doneIds = home.sessions
                    .filter { it.status == SessionStatus.DONE }
                    .map { it.id }
                    .toSet()
                if (!primed) {
                    seenDone.addAll(doneIds)
                    primed = true
                    return@collect
                }
                val newest = home.sessions
                    .filter { it.id in (doneIds - seenDone) }
                    .maxByOrNull { it.updatedAtEpochMs }
                seenDone.clear()
                seenDone.addAll(doneIds)
                if (newest != null && !_showRecorder.value) {
                    openBoard(newest.id)
                }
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

    fun openBoard(sessionId: Long) {
        _openSessionId.value = sessionId
        _showDebugPlaylist.value = false
        _showFavorites.value = false
        _reviewing.value = false
    }

    fun closeBoard() {
        _openSessionId.value = null
        _showDebugPlaylist.value = false
        _reviewing.value = false
    }

    fun openFavorites() {
        _openSessionId.value = null
        _showDebugPlaylist.value = false
        _reviewing.value = false
        _showFavorites.value = true
        _sessionStats.value = null
    }

    fun closeFavorites() {
        _showFavorites.value = false
    }

    fun openDebugPlaylist() {
        if (boardSessionId.value != null) {
            _showDebugPlaylist.value = true
        }
    }

    fun closeDebugPlaylist() {
        _showDebugPlaylist.value = false
    }

    fun acceptSession() {
        val sessionId = boardSessionId.value ?: return
        viewModelScope.launch {
            repository.acceptSession(sessionId)
            _reviewing.value = false
        }
    }

    fun toggleReview() {
        _reviewing.value = !_reviewing.value
    }

    fun renameClip(clip: Clip, name: String) {
        viewModelScope.launch {
            repository.renameClip(clip, name)
        }
    }

    fun renameSession(session: Session, name: String) {
        viewModelScope.launch {
            repository.renameSession(session, name)
        }
    }

    fun toggleFavorite(clip: Clip) {
        viewModelScope.launch {
            repository.setClipFavorited(clip, !clip.favorited)
        }
    }

    fun openSessionDetails(session: Session) {
        viewModelScope.launch {
            val clips = repository.clipsForSession(session.id)
            val labels = clips
                .filter { it.kept }
                .map { it.label?.takeIf { name -> name.isNotBlank() } ?: "" }
                .filter { it.isNotEmpty() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key to it.value }
            _sessionStats.value = SessionStats(
                session = session,
                keptCount = clips.count { it.kept },
                droppedCount = clips.count { !it.kept },
                favoriteCount = clips.count { it.favorited },
                labelCounts = labels,
            )
        }
    }

    fun closeSessionDetails() {
        _sessionStats.value = null
    }

    fun restoreClip(clip: Clip) {
        viewModelScope.launch {
            repository.setClipKept(clip, true)
        }
    }

    fun deleteClip(clip: Clip) {
        viewModelScope.launch {
            commitDelete()
            repository.removeClipRow(clip)
            pendingDeletedClip = clip
            _pendingDelete.tryEmit(clip)
        }
    }

    fun undoDelete() {
        viewModelScope.launch {
            val clip = pendingDeletedClip ?: return@launch
            pendingDeletedClip = null
            repository.restoreClipRow(clip)
        }
    }

    fun commitDelete() {
        val clip = pendingDeletedClip ?: return
        pendingDeletedClip = null
        repository.deleteClipFile(clip)
    }

    fun clipPlayFailed() {
        _messages.tryEmit(getApplication<Application>().getString(R.string.playlist_play_failed))
    }

    override fun onCleared() {
        commitDelete()
        super.onCleared()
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
