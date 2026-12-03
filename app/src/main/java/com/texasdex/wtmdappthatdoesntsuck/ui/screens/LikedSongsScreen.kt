package com.texasdex.wtmdappthatdoesntsuck.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.texasdex.wtmdappthatdoesntsuck.WTMDApplication
import com.texasdex.wtmdappthatdoesntsuck.domain.model.Song
import com.texasdex.wtmdappthatdoesntsuck.ui.utils.MusicServiceHelper
import com.texasdex.wtmdappthatdoesntsuck.ui.viewmodel.LikedSongsViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LikedSongsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToSettings: (String?) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as WTMDApplication
    val repository = app.repository
    val syncManager = app.syncManager
    val viewModel: LikedSongsViewModel = viewModel(
        factory = LikedSongsViewModel.Factory(repository, syncManager)
    )

    val songs by viewModel.likedSongs.collectAsState()
    val artistGroups by viewModel.artistGroups.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val selectedYear by viewModel.selectedYear.collectAsState()
    val availableYears by viewModel.availableYears.collectAsState()
    val preferredService by repository.preferredServiceFlow.collectAsState(initial = repository.getPreferredService())

    val listState = rememberLazyListState()

    LaunchedEffect(sortOrder, selectedYear, query) {
        listState.scrollToItem(0)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Liked Songs") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    var showMenu by remember { mutableStateOf(false) }
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Export")
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Export as TXT") },
                            onClick = {
                                showMenu = false
                                exportSongs(context, songs, "txt")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export as CSV") },
                            onClick = {
                                showMenu = false
                                exportSongs(context, songs, "csv")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy for $preferredService") },
                            onClick = {
                                showMenu = false
                                MusicServiceHelper.exportToPlaylistInService(context, songs, preferredService)
                            }
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.setSearchQuery(it) },
                label = { Text("Filter by Artist/Title") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                trailingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = sortOrder == LikedSongsViewModel.SortOrder.ARTIST,
                    onClick = { viewModel.setSortOrder(LikedSongsViewModel.SortOrder.ARTIST) },
                    label = { Text("Artist") }
                )
                FilterChip(
                    selected = sortOrder == LikedSongsViewModel.SortOrder.TITLE,
                    onClick = { viewModel.setSortOrder(LikedSongsViewModel.SortOrder.TITLE) },
                    label = { Text("Title") }
                )
                FilterChip(
                    selected = sortOrder == LikedSongsViewModel.SortOrder.RECENT,
                    onClick = { viewModel.setSortOrder(LikedSongsViewModel.SortOrder.RECENT) },
                    label = { Text("Recent") }
                )
                FilterChip(
                    selected = sortOrder == LikedSongsViewModel.SortOrder.MOST_LIKED,
                    onClick = { viewModel.setSortOrder(LikedSongsViewModel.SortOrder.MOST_LIKED) },
                    label = { Text("Most Liked") }
                )
                FilterChip(
                    selected = sortOrder == LikedSongsViewModel.SortOrder.MOST_LIKED_ARTIST,
                    onClick = { viewModel.setSortOrder(LikedSongsViewModel.SortOrder.MOST_LIKED_ARTIST) },
                    label = { Text("Top Artists") }
                )
            }

            if (availableYears.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.Start
                ) {
                    Text("Year: ", modifier = Modifier.align(Alignment.CenterVertically))
                    FilterChip(
                        selected = selectedYear == null,
                        onClick = { viewModel.setSelectedYear(null) },
                        label = { Text("All") }
                    )
                    availableYears.forEach { year ->
                        Spacer(Modifier.width(4.dp))
                        FilterChip(
                            selected = selectedYear == year,
                            onClick = { viewModel.setSelectedYear(year) },
                            label = { Text(year.toString()) }
                        )
                    }
                }
            }

            if (sortOrder == LikedSongsViewModel.SortOrder.MOST_LIKED_ARTIST) {
                var expandedArtists by remember { mutableStateOf(setOf<String>()) }

                LazyColumn(state = listState) {
                    items(artistGroups, key = { it.artist }) { group ->
                        val isExpanded = expandedArtists.contains(group.artist)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .clickable {
                                    expandedArtists = if (isExpanded) {
                                        expandedArtists - group.artist
                                    } else {
                                        expandedArtists + group.artist
                                    }
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = group.artist,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        val songCountText = if (group.songs.size == 1) "1 song" else "${group.songs.size} songs"
                                        val likeCountText = if (group.totalLikes == 1) "1 total like" else "${group.totalLikes} total likes"
                                        Text(
                                            text = "$songCountText • $likeCountText",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (isExpanded) {
                                    HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
                                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                                        group.songs.forEach { song ->
                                            SongItemRow(
                                                song = song,
                                                onLikeClick = { viewModel.removeLike(song) },
                                                onArtClick = {
                                                    if (preferredService == "NOT_SET") {
                                                        onNavigateToSettings("music")
                                                    } else if (preferredService != "None") {
                                                        MusicServiceHelper.openSongInService(context, song, preferredService)
                                                    }
                                                },
                                                showCount = true
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(state = listState) {
                    items(songs, key = { "${it.artist}|${it.title}" }) { song ->
                        SongItemRow(
                            song = song,
                            onLikeClick = { viewModel.removeLike(song) },
                            onArtClick = {
                                if (preferredService == "NOT_SET") {
                                    onNavigateToSettings("music")
                                } else if (preferredService != "None") {
                                    MusicServiceHelper.openSongInService(context, song, preferredService)
                                }
                            },
                            showCount = true
                        )
                    }
                }
            }
        }
    }
}

fun exportSongs(context: Context, songs: List<Song>, format: String) {
    val fileName = "liked_songs.$format"
    val content = when (format) {
        "csv" -> {
            val sb = StringBuilder("Title,Artist,Timestamp\n")
            songs.forEach { sb.append("\"${it.title}\",\"${it.artist}\",\"${it.timestamp}\"\n") }
            sb.toString()
        }
        else -> {
            val sb = StringBuilder()
            songs.forEach { sb.append("${it.title} - ${it.artist} (${it.timestamp})\n") }
            sb.toString()
        }
    }

    val file = File(context.cacheDir, fileName)
    file.writeText(content)

    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = if (format == "csv") "text/csv" else "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export Liked Songs"))
}
