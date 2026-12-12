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
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
private const val MAX_IMPORT_BYTES = 50_000_000

/** Places to find chord sheets, tabs and song packs to import. Opens in the phone's browser. */
private val SONG_SITES = listOf(
    Triple("Ultimate Guitar", "Largest collection of chords and tabs", "https://www.ultimate-guitar.com"),
    Triple("Chordie", "Chords and lyrics, with ChordPro view", "https://www.chordie.com"),
    Triple("E-Chords", "Chords and tabs for popular songs", "https://www.e-chords.com"),
    Triple("Songsterr", "Guitar tablature", "https://www.songsterr.com"),
    Triple("AZ Chords", "Chords and tabs by artist", "https://www.azchords.com"),
    Triple("Cifra Club", "Chords for popular songs", "https://www.cifraclub.com"),
    Triple("Classic Country Song Lyrics", "Country lyrics with chords", "https://www.classic-country-song-lyrics.com"),
    Triple("Traditional Music Library", "Folk, bluegrass and old-time songbooks", "https://www.traditionalmusic.co.uk"),
    Triple("ChordPro song packs on GitHub", "Downloadable collections of ChordPro files", "https://github.com/search?q=chordpro+songbook&type=repositories"),
    Triple("ChordPro format", "How to write your own song files", "https://www.chordpro.org"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(repository: Repository, onOpen: (Screen) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val allSongs = repository.songs // read here so the lists refresh after an import
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.trim().lowercase()
    var showAbout by remember { mutableStateOf(false) }
    if (showAbout) AboutDialog(repository) { showAbout = false }

    // Import: pick text files (ChordPro, or chords written over lyrics) or zip packs of them.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showImport by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importResult by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            var added = 0
            var skipped = 0
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    try {
                        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        } ?: "Imported song"
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        if (bytes == null || bytes.size > MAX_IMPORT_BYTES) {
                            skipped++
                        } else {
                            val (a, s) = repository.importFile(name, bytes)
                            added += a
                            skipped += s
                        }
                    } catch (e: Exception) {
                        skipped++
                    }
                }
            }
            importing = false
            importResult = buildString {
                append(if (added == 1) "Added 1 song." else "Added $added songs.")
                if (added > 0) append(" Find them under Genres, in My songs.")
                if (skipped > 0) append(" Skipped $skipped file${if (skipped == 1) "" else "s"} with no chords or tab in them.")
            }
        }
    }
    if (showImport) {
        ImportDialog(
            onPick = {
                showImport = false
                picker.launch(arrayOf("*/*"))
            },
            onDismiss = { showImport = false },
        )
    }
    if (importing) {
        AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text("Importing") }, text = { Text("Adding your songs.") })
    }
    importResult?.let { message ->
        AlertDialog(
            onDismissRequest = { importResult = null },
            confirmButton = { TextButton(onClick = { importResult = null }) { Text("OK") } },
            title = { Text("Import") },
            text = { Text(message) },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Guitar Tabs", fontWeight = FontWeight.Bold) },
                actions = {
                    TextButton(onClick = { showImport = true }) { Text("Add songs") }
                    TextButton(onClick = { showAbout = true }) { Text("About") }
                },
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
                    songs = repository.songs.let { all -> remember(needle, all) { all.filter { needle in it.searchText } } },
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
                Text("Guitar Tabs works fully offline, with ${repository.songs.size} songs on this phone. Use Add songs to bring in your own chord sheets or tabs from text files.")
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

@Composable
private fun ImportDialog(onPick: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Add songs") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Import text files with chords over lyrics, ChordPro files, tabs, or a zip pack of them. Imported songs stay on this phone.")
                Button(onClick = onPick, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Text("Import from files")
                }
                Text("Where to find songs", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                Text(
                    "Copy a song into a text file, or download a pack, then import it here.",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                SONG_SITES.forEach { (name, description, url) ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (e: Exception) {
                                    // No browser installed: nothing to open the link with.
                                }
                            }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(name, color = Accent, fontWeight = FontWeight.SemiBold)
                        Text(description, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
    )
}
