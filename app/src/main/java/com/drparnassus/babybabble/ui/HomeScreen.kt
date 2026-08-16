package com.drparnassus.babybabble.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drparnassus.babybabble.HomeState
import com.drparnassus.babybabble.R
import com.drparnassus.babybabble.data.Session
import com.drparnassus.babybabble.data.SessionSource
import com.drparnassus.babybabble.data.SessionStatus
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeState,
    onRecord: () -> Unit,
    onImport: (Uri) -> Unit,
    onCancel: (Long) -> Unit,
    onOpenSession: (Long) -> Unit,
) {
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImport(uri)
    }
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        importLauncher.launch(arrayOf("audio/*", "video/*"))
    }

    fun startImport() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            importLauncher.launch(arrayOf("audio/*", "video/*"))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.child.displayName) },
            )
        },
        bottomBar = {
            BottomAppBar(
                actions = {
                    OutlinedButton(
                        onClick = { startImport() },
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileOpen,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(stringResource(R.string.home_import))
                    }
                },
                floatingActionButton = {
                    FloatingActionButton(onClick = onRecord) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = stringResource(R.string.home_record),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.sessions.isEmpty()) {
            EmptySessions(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                onRecord = onRecord,
                onImport = { startImport() },
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.sessions, key = { it.id }) { session ->
                    SessionCard(
                        session = session,
                        onCancel = onCancel,
                        onOpen = onOpenSession,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptySessions(
    modifier: Modifier,
    onRecord: () -> Unit,
    onImport: () -> Unit,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_empty_board),
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            text = stringResource(R.string.home_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRecord, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(stringResource(R.string.home_record))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = Icons.Outlined.FileOpen,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(stringResource(R.string.home_import))
        }
    }
}

@Composable
private fun SessionCard(
    session: Session,
    onCancel: (Long) -> Unit,
    onOpen: (Long) -> Unit,
) {
    val canCancel = session.status == SessionStatus.QUEUED || session.status == SessionStatus.RUNNING
    val canOpen = session.status == SessionStatus.DONE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (canOpen) {
                    Modifier.clickable(
                        onClickLabel = stringResource(R.string.session_open_cuts),
                        onClick = { onOpen(session.id) },
                    )
                } else {
                    Modifier
                },
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(sourceLabel(session.sourceType)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = runningStatusText(session),
                        style = MaterialTheme.typography.bodyMedium,
                        color = when (session.status) {
                            SessionStatus.FAILED -> MaterialTheme.colorScheme.error
                            SessionStatus.QUEUED, SessionStatus.RUNNING -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                if (canCancel) {
                    IconButton(onClick = { onCancel(session.id) }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.session_cancel),
                        )
                    }
                }
            }
            if (canCancel) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
            session.errorMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (session.status == SessionStatus.DONE) {
                Text(
                    text = stringResource(
                        R.string.session_ingest_summary,
                        formatDuration(session.durationMs ?: 0L),
                        session.sourceSampleRateHz ?: 0,
                        session.clipCount ?: 0,
                        session.decodeDurationMs ?: 0L,
                        session.segmentDurationMs ?: 0L,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

private fun sourceLabel(source: SessionSource): Int = when (source) {
    SessionSource.RECORD -> R.string.session_source_record
    SessionSource.AUDIO_IMPORT -> R.string.session_source_audio
    SessionSource.VIDEO_IMPORT -> R.string.session_source_video
}

@Composable
private fun runningStatusText(session: Session): String {
    if (session.status != SessionStatus.RUNNING && session.status != SessionStatus.QUEUED) {
        return stringResource(statusLabel(session.status))
    }
    var now by remember(session.id, session.status) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.id, session.status, session.updatedAtEpochMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val elapsedMs = (now - session.updatedAtEpochMs).coerceAtLeast(0L)
    val label = if (session.status == SessionStatus.QUEUED) {
        R.string.session_status_queued_elapsed
    } else {
        R.string.session_status_running_elapsed
    }
    return stringResource(label, formatDuration(elapsedMs))
}

private fun statusLabel(status: SessionStatus): Int = when (status) {
    SessionStatus.QUEUED -> R.string.session_status_queued
    SessionStatus.RUNNING -> R.string.session_status_running
    SessionStatus.DONE -> R.string.session_status_done
    SessionStatus.FAILED -> R.string.session_status_failed
    SessionStatus.CANCELLED -> R.string.session_status_cancelled
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
