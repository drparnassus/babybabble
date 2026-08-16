package com.drparnassus.babybabble.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drparnassus.babybabble.AppUiState
import com.drparnassus.babybabble.MainViewModel

@Composable
fun BabyBabbleRoot(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showRecorder by viewModel.showRecorder.collectAsStateWithLifecycle()
    val playlistSessionId by viewModel.playlistSessionId.collectAsStateWithLifecycle()
    val playlistClips by viewModel.playlistClips.collectAsStateWithLifecycle()
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    when (val state = uiState) {
        AppUiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        AppUiState.FirstLaunch -> {
            FirstLaunchScreen(onContinue = viewModel::createChild)
        }
        is AppUiState.Home -> {
            Box(Modifier.fillMaxSize()) {
                val playlistSession = playlistSessionId?.let { id ->
                    state.home.sessions.firstOrNull { it.id == id }
                }
                when {
                    showRecorder -> RecordScreen(
                        childName = state.home.child.displayName,
                        recording = recording,
                        onClose = viewModel::closeRecorder,
                        onStart = viewModel::startRecording,
                        onStop = viewModel::stopRecording,
                    )
                    playlistSession != null -> DebugPlaylistScreen(
                        session = playlistSession,
                        clips = playlistClips,
                        onBack = viewModel::closePlaylist,
                        onPlayFailed = viewModel::clipPlayFailed,
                    )
                    else -> HomeScreen(
                        state = state.home,
                        onRecord = viewModel::openRecorder,
                        onImport = viewModel::importUri,
                        onCancel = viewModel::cancelSession,
                        onOpenSession = viewModel::openPlaylist,
                    )
                }
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
