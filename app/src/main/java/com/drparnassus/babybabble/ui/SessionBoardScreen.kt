package com.drparnassus.babybabble.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drparnassus.babybabble.R
import com.drparnassus.babybabble.data.Clip
import com.drparnassus.babybabble.data.Session

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionBoardScreen(
    session: Session,
    clips: List<Clip>,
    reviewing: Boolean,
    onBack: () -> Unit,
    onAccept: () -> Unit,
    onToggleReview: () -> Unit,
    onRename: (Clip, String) -> Unit,
    onRestore: (Clip) -> Unit,
    onDelete: (Clip) -> Unit,
    onFavorite: (Clip) -> Unit,
    onDebugCuts: () -> Unit,
    onPlayFailed: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val player = remember { ClipPlayer(context, onPlayFailed) }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }
    LaunchedEffect(clips) {
        val playing = player.playingId
        if (playing != null && clips.none { it.id == playing }) {
            player.stop()
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    var starring by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    val pads = clips.filter { it.kept }
    val dropped = clips.filter { !it.kept }
    val editing = clips.find { it.id == editingId }
    val showDropped = reviewing && dropped.isNotEmpty()

    LaunchedEffect(reviewing) {
        if (reviewing) starring = false
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(sessionHeading(session)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.playlist_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.board_more),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.board_debug_cuts)) },
                            onClick = {
                                menuOpen = false
                                onDebugCuts()
                            },
                        )
                        if (!reviewing && !starring) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.board_star_mode)) },
                                onClick = {
                                    menuOpen = false
                                    player.stop()
                                    starring = true
                                },
                            )
                        }
                        if (session.accepted && !reviewing && !starring) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.board_review)) },
                                onClick = {
                                    menuOpen = false
                                    onToggleReview()
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (reviewing) {
                BottomAppBar {
                    Button(
                        onClick = onToggleReview,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(stringResource(R.string.board_review_done))
                    }
                }
            } else if (starring) {
                BottomAppBar {
                    Button(
                        onClick = { starring = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(stringResource(R.string.board_review_done))
                    }
                }
            } else if (!session.accepted) {
                BottomAppBar {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onToggleReview,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.board_review))
                        }
                        Button(
                            onClick = onAccept,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.board_accept))
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (pads.isEmpty() && !showDropped) {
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
                    text = stringResource(R.string.board_empty),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                val visibleCount = if (showDropped) pads.size + dropped.size else pads.size
                val columns = padColumns(visibleCount.coerceAtLeast(1), maxWidth.value)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(pads, key = { _, clip -> clip.id }) { index, clip ->
                        SoundPad(
                            index = index,
                            clip = clip,
                            columns = columns,
                            playing = player.playingId == clip.id,
                            dropped = false,
                            onClick = {
                                when {
                                    reviewing -> editingId = clip.id
                                    starring -> onFavorite(clip)
                                    else -> player.toggle(clip)
                                }
                            },
                        )
                    }
                    if (showDropped) {
                        item(
                            key = "dropped-header",
                            span = { GridItemSpan(columns) },
                        ) {
                            Text(
                                text = stringResource(R.string.board_dropped_section),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            )
                        }
                        itemsIndexed(dropped, key = { _, clip -> clip.id }) { index, clip ->
                            SoundPad(
                                index = pads.size + index,
                                clip = clip,
                                columns = columns,
                                playing = player.playingId == clip.id,
                                dropped = true,
                                onClick = { editingId = clip.id },
                            )
                        }
                    }
                }
            }
        }
    }

    if (editing != null) {
        ModalBottomSheet(onDismissRequest = { editingId = null }) {
            ClipEditSheet(
                clip = editing,
                playing = player.playingId == editing.id,
                onListen = { player.toggle(editing) },
                onRename = { name -> onRename(editing, name) },
                onRestore = if (!editing.kept) {
                    {
                        onRestore(editing)
                        editingId = null
                    }
                } else {
                    null
                },
                onDelete = {
                    onDelete(editing)
                    editingId = null
                },
            )
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesBoardScreen(
    clips: List<Clip>,
    onBack: () -> Unit,
    onFavorite: (Clip) -> Unit,
    onRename: (Clip, String) -> Unit,
    onDelete: (Clip) -> Unit,
    onPlayFailed: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val player = remember { ClipPlayer(context, onPlayFailed) }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }
    LaunchedEffect(clips) {
        val playing = player.playingId
        if (playing != null && clips.none { it.id == playing }) {
            player.stop()
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    var starring by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    val editing = clips.find { it.id == editingId }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.favorites_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.playlist_back),
                        )
                    }
                },
                actions = {
                    if (!starring && !reviewing && clips.isNotEmpty()) {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.board_more),
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.board_star_mode)) },
                                onClick = {
                                    menuOpen = false
                                    player.stop()
                                    starring = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.board_review)) },
                                onClick = {
                                    menuOpen = false
                                    player.stop()
                                    reviewing = true
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (starring || reviewing) {
                BottomAppBar {
                    Button(
                        onClick = {
                            starring = false
                            reviewing = false
                            editingId = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(stringResource(R.string.board_review_done))
                    }
                }
            }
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
                    imageVector = Icons.Outlined.Star,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.favorites_empty),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                val columns = padColumns(clips.size, maxWidth.value)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(clips, key = { _, clip -> clip.id }) { index, clip ->
                        SoundPad(
                            index = index,
                            clip = clip,
                            columns = columns,
                            playing = player.playingId == clip.id,
                            dropped = false,
                            onClick = {
                                when {
                                    reviewing -> editingId = clip.id
                                    starring -> onFavorite(clip)
                                    else -> player.toggle(clip)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (editing != null) {
        ModalBottomSheet(onDismissRequest = { editingId = null }) {
            ClipEditSheet(
                clip = editing,
                playing = player.playingId == editing.id,
                onListen = { player.toggle(editing) },
                onRename = { name -> onRename(editing, name) },
                onRestore = null,
                onDelete = {
                    onDelete(editing)
                    editingId = null
                },
            )
        }
    }
    }
}

@Composable
private fun SoundPad(
    index: Int,
    clip: Clip,
    columns: Int,
    playing: Boolean,
    dropped: Boolean,
    onClick: () -> Unit,
) {
    val minHeight = when (columns) {
        1 -> 200.dp
        2 -> 140.dp
        3 -> 108.dp
        else -> 88.dp
    }
    val title = clip.label?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.board_pad, index + 1)
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .then(if (columns == 1) Modifier.aspectRatio(1.6f) else Modifier.aspectRatio(1f)),
        colors = CardDefaults.cardColors(
            containerColor = when {
                playing -> MaterialTheme.colorScheme.secondaryContainer
                dropped -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        border = if (clip.favorited) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = formatTimestamp(clip.endMs - clip.startMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClipEditSheet(
    clip: Clip,
    playing: Boolean,
    onListen: () -> Unit,
    onRename: (String) -> Unit,
    onRestore: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    var draft by remember(clip.id, clip.label) { mutableStateOf(clip.label.orEmpty()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = clip.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.board_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Button(onClick = onListen, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(stringResource(if (playing) R.string.playlist_stop else R.string.board_listen))
        }
        if (onRestore != null) {
            Button(onClick = onRestore, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(stringResource(R.string.board_restore))
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.board_name_label)) },
            singleLine = true,
        )
        OutlinedButton(
            onClick = { onRename(draft) },
            enabled = draft.trim().isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.board_rename_save))
        }
        OutlinedButton(
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(stringResource(R.string.board_delete))
        }
    }
}

internal fun padColumns(clipCount: Int, widthDp: Float): Int {
    if (clipCount <= 0) return 1
    val byCount = when {
        clipCount <= 1 -> 1
        clipCount <= 4 -> 2
        clipCount <= 9 -> 3
        else -> 4
    }
    val byWidth = (widthDp / 96f).toInt().coerceAtLeast(1)
    return minOf(byCount, byWidth)
}
