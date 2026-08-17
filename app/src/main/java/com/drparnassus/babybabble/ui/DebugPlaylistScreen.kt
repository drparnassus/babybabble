package com.drparnassus.babybabble.ui

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drparnassus.babybabble.R
import com.drparnassus.babybabble.data.Clip
import com.drparnassus.babybabble.data.Session

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugPlaylistScreen(
    session: Session,
    clips: List<Clip>,
    onBack: () -> Unit,
    onRestore: (Clip) -> Unit,
    onPlayFailed: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val player = remember { ClipPlayer(context, onPlayFailed) }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.playlist_title))
                        Text(
                            text = "${clips.size} · ${formatTimestamp(session.durationMs ?: 0L)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.playlist_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (clips.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 32.dp),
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
                    text = stringResource(R.string.playlist_empty),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(clips, key = { _, clip -> clip.id }) { index, clip ->
                    ClipRow(
                        index = index,
                        clip = clip,
                        playing = player.playingId == clip.id,
                        onToggle = { player.toggle(clip) },
                        onRestore = if (!clip.kept) {
                            { onRestore(clip) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipRow(
    index: Int,
    clip: Clip,
    playing: Boolean,
    onToggle: () -> Unit,
    onRestore: (() -> Unit)?,
) {
    Card(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (playing) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        R.string.playlist_clip,
                        formatTimestamp(clip.startMs),
                        formatTimestamp(clip.endMs),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (clip.kept) {
                        "${index + 1} · ${formatTimestamp(clip.endMs - clip.startMs)}"
                    } else {
                        stringResource(
                            R.string.playlist_dropped,
                            clip.label ?: stringResource(R.string.playlist_dropped_unknown),
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (clip.kept) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
            if (onRestore != null) {
                IconButton(onClick = onRestore) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.board_restore),
                    )
                }
            }
            Icon(
                imageVector = if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                contentDescription = stringResource(
                    if (playing) R.string.playlist_stop else R.string.playlist_play,
                ),
            )
        }
    }
}

internal class ClipPlayer(
    private val context: Context,
    private val onPlayFailed: () -> Unit,
) {
    private var player: MediaPlayer? = null
    var playingId: Long? by mutableStateOf(null)
        private set

    fun toggle(clip: Clip) {
        if (playingId == clip.id) {
            stop()
            return
        }
        stop()
        val next = MediaPlayer()
        try {
            next.setDataSource(context, Uri.parse(clip.mediaUri))
            next.setOnCompletionListener { stop() }
            next.setOnErrorListener { _, _, _ ->
                stop()
                onPlayFailed()
                true
            }
            next.prepare()
            next.start()
            player = next
            playingId = clip.id
        } catch (_: Exception) {
            next.release()
            onPlayFailed()
        }
    }

    fun stop() {
        player?.run {
            setOnCompletionListener(null)
            setOnErrorListener(null)
            try {
                reset()
            } catch (_: Exception) {
            }
            release()
        }
        player = null
        playingId = null
    }

    fun release() = stop()
}

internal fun formatTimestamp(durationMs: Long): String {
    val totalTenths = (durationMs.coerceAtLeast(0L) / 100L)
    val minutes = totalTenths / 600
    val seconds = (totalTenths % 600) / 10
    val tenths = totalTenths % 10
    return "%d:%02d.%d".format(minutes, seconds, tenths)
}
