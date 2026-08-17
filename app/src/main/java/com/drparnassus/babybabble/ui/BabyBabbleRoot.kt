package com.drparnassus.babybabble.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drparnassus.babybabble.AppUiState
import com.drparnassus.babybabble.MainViewModel
import com.drparnassus.babybabble.R

@Composable
fun BabyBabbleRoot(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showRecorder by viewModel.showRecorder.collectAsStateWithLifecycle()
    val boardSessionId by viewModel.boardSessionId.collectAsStateWithLifecycle()
    val boardClips by viewModel.boardClips.collectAsStateWithLifecycle()
    val showDebugPlaylist by viewModel.showDebugPlaylist.collectAsStateWithLifecycle()
    val reviewing by viewModel.reviewing.collectAsStateWithLifecycle()
    val sessionStats by viewModel.sessionStats.collectAsStateWithLifecycle()
    val showFavorites by viewModel.showFavorites.collectAsStateWithLifecycle()
    val favoriteClips by viewModel.favoriteClips.collectAsStateWithLifecycle()
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val deletedMessage = stringResource(R.string.board_deleted)
    val undoLabel = stringResource(R.string.board_undo)

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.pendingDelete.collect {
            val result = snackbarHostState.showSnackbar(
                message = deletedMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoDelete()
            } else {
                viewModel.commitDelete()
            }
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
                val boardSession = boardSessionId?.let { id ->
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
                    showDebugPlaylist && boardSession != null -> DebugPlaylistScreen(
                        session = boardSession,
                        clips = boardClips,
                        onBack = viewModel::closeDebugPlaylist,
                        onRestore = viewModel::restoreClip,
                        onPlayFailed = viewModel::clipPlayFailed,
                    )
                    showFavorites -> FavoritesBoardScreen(
                        clips = favoriteClips,
                        onBack = viewModel::closeFavorites,
                        onFavorite = viewModel::toggleFavorite,
                        onRename = viewModel::renameClip,
                        onDelete = viewModel::deleteClip,
                        onPlayFailed = viewModel::clipPlayFailed,
                    )
                    boardSession != null -> SessionBoardScreen(
                        session = boardSession,
                        clips = boardClips,
                        reviewing = reviewing,
                        onBack = viewModel::closeBoard,
                        onAccept = viewModel::acceptSession,
                        onToggleReview = viewModel::toggleReview,
                        onRename = viewModel::renameClip,
                        onRestore = viewModel::restoreClip,
                        onDelete = viewModel::deleteClip,
                        onFavorite = viewModel::toggleFavorite,
                        onDebugCuts = viewModel::openDebugPlaylist,
                        onPlayFailed = viewModel::clipPlayFailed,
                    )
                    else -> HomeScreen(
                        state = state.home,
                        sessionStats = sessionStats,
                        onRecord = viewModel::openRecorder,
                        onImport = viewModel::importUri,
                        onCancel = viewModel::cancelSession,
                        onOpenSession = viewModel::openBoard,
                        onRenameSession = viewModel::renameSession,
                        onOpenDetails = viewModel::openSessionDetails,
                        onCloseDetails = viewModel::closeSessionDetails,
                        onOpenFavorites = viewModel::openFavorites,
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
