package com.muddledsoul.guitartabs.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.TabRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muddledsoul.guitartabs.data.Repository
import com.muddledsoul.guitartabs.data.SongInfo

private val TABS = listOf("Songs", "Artists", "Genres", "Favorites")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(repository: Repository, onOpen: (Screen) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.trim().lowercase()
    var showAbout by remember { mutableStateOf(false) }
    if (showAbout) AboutDialog(repository) { showAbout = false }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Guitar Tabs", fontWeight = FontWeight.Bold) },
                actions = { TextButton(onClick = { showAbout = true }) { Text("About") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                singleLine = true,
                placeholder = { Text("Search songs and artists") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
            )
            TabRow(selectedTabIndex = tab) {
                TABS.forEachIndexed { index, label ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(label, maxLines = 1) },
                    )
                }
            }
            when (tab) {
                0 -> SongList(
                    songs = remember(needle) { repository.songs.filter { needle in it.searchText } },
                    repository = repository,
                    onOpen = onOpen,
                    emptyText = "No songs match your search.",
                )
                1 -> GroupList(
                    groups = repository.artists.filter { needle in it.first.lowercase() },
                    onClick = { onOpen(Screen.Artist(it)) },
                )
                2 -> GroupList(
                    groups = repository.genres.filter { needle in it.first.lowercase() },
                    onClick = { onOpen(Screen.Genre(it)) },
                )
                else -> {
                    val favorites = repository.favorites
                    SongList(
                        songs = repository.songs.filter { it.id in favorites && needle in it.searchText },
                        repository = repository,
                        onOpen = onOpen,
                        emptyText = "Tap the heart on a song to keep it here.",
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongListScreen(
    title: String,
    songs: List<SongInfo>,
    repository: Repository,
    onBack: () -> Unit,
    onOpen: (Screen) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            SongList(songs, repository, onOpen, "No songs here yet.")
        }
    }
}

@Composable
private fun SongList(
    songs: List<SongInfo>,
    repository: Repository,
    onOpen: (Screen) -> Unit,
    emptyText: String,
) {
    if (songs.isEmpty()) {
        EmptyMessage(emptyText)
        return
    }
    val favorites = repository.favorites
    LazyColumn(Modifier.fillMaxSize()) {
        items(songs, key = { it.id }) { song ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(Screen.Song(song.id)) }
                    .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${song.artist} · ${song.genre}",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val favorite = song.id in favorites
                IconButton(onClick = { repository.toggleFavorite(song.id) }) {
                    Icon(
                        if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                        tint = if (favorite) Accent else Muted,
                    )
                }
            }
            HorizontalDivider(color = Panel)
        }
    }
}

@Composable
private fun GroupList(groups: List<Pair<String, Int>>, onClick: (String) -> Unit) {
    if (groups.isEmpty()) {
        EmptyMessage("Nothing matches your search.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(groups, key = { it.first }) { (name, count) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick(name) }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (count == 1) "1 song" else "$count songs", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider(color = Panel)
        }
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Muted)
    }
}

@Composable
private fun AboutDialog(repository: Repository, onDismiss: () -> Unit) {
    val licenses = remember { repository.licenses() }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("About") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Guitar Tabs works fully offline. ${repository.songs.size} songs are bundled.")
                Text(
                    "Open source licenses",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                Text("Chord voicings include shapes from chords-db by David Rubert.", modifier = Modifier.padding(bottom = 8.dp))
                Text(licenses, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}
