package com.texasdex.wtmdappthatdoesntsuck.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.texasdex.wtmdappthatdoesntsuck.WTMDApplication
import com.texasdex.wtmdappthatdoesntsuck.domain.model.Song
import com.texasdex.wtmdappthatdoesntsuck.ui.utils.MusicServiceHelper
import com.texasdex.wtmdappthatdoesntsuck.ui.viewmodel.RecentSongsViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentSongsScreen(
    onNavigateToLiked: () -> Unit,
    onNavigateToSettings: (String?) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as WTMDApplication
    val repository = app.repository
    val syncManager = app.syncManager
    val viewModel: RecentSongsViewModel = viewModel(
        factory = RecentSongsViewModel.Factory(repository, syncManager)
    )

    val songs by viewModel.songs.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isIdle by viewModel.isIdle.collectAsState()
    val webDavError by viewModel.webDavError.collectAsState()
    val isWebDavEnabled = viewModel.isWebDavEnabled()
    val preferredService by repository.preferredServiceFlow.collectAsState(initial = repository.getPreferredService())

    val listState = rememberLazyListState()
    var previousSongs by remember { mutableStateOf<List<Song>>(emptyList()) }

    LaunchedEffect(songs) {
        if (previousSongs.isNotEmpty()) {
            val newSongsCount = songs.count { newSong ->
                previousSongs.none { oldSong ->
                    oldSong.artist == newSong.artist &&
                            oldSong.title == newSong.title &&
                            oldSong.timestamp == newSong.timestamp
                }
            }
            if (newSongsCount > 20) {
                listState.animateScrollToItem(0)
            }
        }
        previousSongs = songs
    }

    var showManualAddDialog by remember { mutableStateOf(false) }
    var showErrorDialog by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadRecentSongs(isUserInitiated = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showManualAddDialog) {
        var artist by remember { mutableStateOf("") }
        var title by remember { mutableStateOf("") }
        
        AlertDialog(
            onDismissRequest = { showManualAddDialog = false },
            title = { Text("Add Song Manually") },
            text = {
                Column {
                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        label = { Text("Artist") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (artist.isNotBlank() && title.isNotBlank()) {
                            viewModel.addManualLike(artist.trim(), title.trim())
                            showManualAddDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showErrorDialog != null) {
        AlertDialog(
            onDismissRequest = { showErrorDialog = null },
            title = { Text("Sync Error") },
            text = { Text(showErrorDialog!!) },
            confirmButton = {
                TextButton(onClick = { showErrorDialog = null }) {
                    Text("OK")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recent Songs") },
                actions = {
                    if (isWebDavEnabled) {
                        val isSyncing by viewModel.isSyncing.collectAsState()
                        val (icon, color, description) = when {
                            isSyncing -> Triple(Icons.Default.CloudSync, Color.LightGray, "Syncing...")
                            webDavError != null -> Triple(Icons.Default.Warning, Color.Red, "Sync Error")
                            else -> Triple(Icons.Default.CloudDone, Color(0xFF2E7D32), "Sync Successful")
                        }
                        IconButton(onClick = {
                            if (webDavError != null) {
                                showErrorDialog = webDavError
                            }
                        }) {
                            Icon(
                                imageVector = icon,
                                contentDescription = description,
                                tint = color
                            )
                        }
                    }
                    IconButton(onClick = { showManualAddDialog = true }) {
                        Icon(Icons.Default.EditNote, contentDescription = "Add song manually")
                    }
                    IconButton(onClick = { viewModel.loadRecentSongs(isUserInitiated = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = onNavigateToLiked) {
                        Icon(Icons.Default.Favorite, contentDescription = "Liked Songs")
                    }
                    IconButton(onClick = { onNavigateToSettings(null) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = { viewModel.loadRecentSongs(isUserInitiated = true) },
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isIdle) {
                    Text(
                        text = "Not auto-fetching due to inactivity, refresh to start",
                        color = Color.Red,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }

                if (songs.isEmpty() && isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        state = listState
                    ) {
                        items(songs) { song ->
                            SongItemRow(
                                song = song,
                                onLikeClick = { viewModel.toggleLike(song) },
                                onArtClick = {
                                    if (preferredService == "NOT_SET") {
                                        onNavigateToSettings("music")
                                    } else if (preferredService != "None") {
                                        MusicServiceHelper.openSongInService(context, song, preferredService)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongItemRow(
    song: Song,
    onLikeClick: () -> Unit,
    onArtClick: () -> Unit,
    showCount: Boolean = false
) {
    var showUnlikeReminder by remember { mutableStateOf(false) }

    LaunchedEffect(showUnlikeReminder) {
        if (showUnlikeReminder) {
            delay(2000)
            showUnlikeReminder = false
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(8.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = song.localCoverArtPath ?: song.coverArt,
                contentDescription = "Open in Music Service",
                placeholder = rememberVectorPainter(Icons.Default.MusicNote),
                error = rememberVectorPainter(Icons.Default.MusicNote),
                modifier = Modifier
                    .size(80.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onArtClick() },
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(song.artist, style = MaterialTheme.typography.bodyMedium)
                Text(song.timestamp, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showCount && song.likeCount > 1) {
                    Text(
                        text = song.likeCount.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    if (song.isLiked) {
                                        showUnlikeReminder = true
                                    } else {
                                        onLikeClick()
                                    }
                                },
                                onLongClick = {
                                    if (song.isLiked) {
                                        onLikeClick()
                                    }
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (song.isLiked || song.isLikedBefore) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (song.isLiked) "Hold to unlike" else "Like",
                            tint = if (song.isLiked) Color.Red else if (song.isLikedBefore) Color(0xFFFFC0CB) else Color.Gray
                        )
                    }
                    if (showUnlikeReminder) {
                        Text(
                            text = "Hold to unlike",
                            color = Color.Red,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}
