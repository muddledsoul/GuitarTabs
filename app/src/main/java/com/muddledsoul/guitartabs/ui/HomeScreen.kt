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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.material3.OutlinedTextField as Field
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
import com.muddledsoul.guitartabs.core.Tuning
import com.muddledsoul.guitartabs.data.Repository
import com.muddledsoul.guitartabs.data.Updater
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
    val clipboard = LocalClipboardManager.current
    var pasted by remember { mutableStateOf<String?>(null) }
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
            onPaste = {
                showImport = false
                pasted = clipboard.getText()?.text.orEmpty()
            },
            onDismiss = { showImport = false },
        )
    }
    pasted?.let { text ->
        SaveSongDialog(
            text = text,
            repository = repository,
            onSaved = { id ->
                pasted = null
                if (id != null) onOpen(Screen.Song(id))
            },
            onDismiss = { pasted = null },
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
                    TextButton(onClick = { showImport = true }) { Text("Add") }
                    TextButton(onClick = { onOpen(Screen.Tuner) }) { Text("Tuner") }
                    TextButton(onClick = { showAbout = true }) { Text("Settings") }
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
            Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                TuningPicker(repository.myTuning, label = "My tuning: ") { repository.chooseTuning(it) }
            }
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
    val myTuning = repository.myTuning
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
                    val matches = song.tuning == myTuning.id
                    Text(
                        "${song.artist} · ${song.genre}" + if (song.tuning != "standard" || !myTuning.isStandard) " · " + Tuning.byId(song.tuning).shortName else "",
                        color = if (matches && !myTuning.isStandard) Accent else Muted,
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

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Updater.Release) : UpdateState
    data class Downloading(val progress: Float) : UpdateState
    data class Failed(val message: String) : UpdateState
}

@Composable
private fun AboutDialog(repository: Repository, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val licenses = remember { repository.licenses() }
    val build = remember { Updater.installedBuild(context) }
    var update by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("My tuning", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                TuningPicker(repository.myTuning) { repository.chooseTuning(it) }

                Text("Updates", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                Text(
                    "Version ${Updater.installedVersion(context)}, build $build. The app only goes online when you press this button, or Get lyrics on a song.",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                val busy = update is UpdateState.Checking || update is UpdateState.Downloading
                Button(
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    onClick = {
                        val available = (update as? UpdateState.Available)?.release
                        scope.launch {
                            try {
                                if (available == null) {
                                    update = UpdateState.Checking
                                    val latest = withContext(Dispatchers.IO) { Updater.latest() }
                                    update = if (latest != null && latest.build > build) UpdateState.Available(latest) else UpdateState.UpToDate
                                } else {
                                    update = UpdateState.Downloading(0f)
                                    val apk = withContext(Dispatchers.IO) {
                                        Updater.download(context, available) { update = UpdateState.Downloading(it) }
                                    }
                                    update = UpdateState.Idle
                                    Updater.install(context, apk)
                                }
                            } catch (e: Exception) {
                                update = UpdateState.Failed("Could not reach GitHub. Check that you are online and try again.")
                            }
                        }
                    },
                ) {
                    Text(
                        when (val state = update) {
                            UpdateState.Checking -> "Checking"
                            is UpdateState.Available -> "Download and install build ${state.release.build}"
                            is UpdateState.Downloading -> "Downloading ${(state.progress * 100).toInt()}%"
                            else -> "Check for updates"
                        }
                    )
                }
                when (val state = update) {
                    UpdateState.UpToDate -> Text("You have the newest build.", modifier = Modifier.padding(top = 4.dp))
                    is UpdateState.Available -> Text(
                        "${state.release.name} is available (${state.release.sizeBytes / 1_000_000} MB). Your songs and favorites are kept.",
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    is UpdateState.Failed -> Text(state.message, color = Accent, modifier = Modifier.padding(top = 4.dp))
                    else -> {}
                }

                Text("About", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                Text("${repository.songs.size} songs are on this phone and work offline. Use Add to bring in your own chord sheets or tabs.")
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
private fun ImportDialog(onPick: () -> Unit, onPaste: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Add songs") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Save songs with lyrics, chords and tabs onto this phone. They work offline with scrolling, transpose and chord diagrams, and never leave the phone.")
                Button(onClick = onPick, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text("Import from files")
                }
                Button(onClick = onPaste, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Text("Paste a copied song")
                }
                Text("Where to find songs", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                Text(
                    "While online, select a song's chords and lyrics or tab on any site, then either copy it and use Paste here, or tap Share and pick Guitar Tabs. It is then saved for offline use.",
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

/** Asks for a title and artist, then saves pasted or shared text as a song on this phone. */
@Composable
fun SaveSongDialog(text: String, repository: Repository, onSaved: (String?) -> Unit, onDismiss: () -> Unit) {
    val firstLine = remember(text) { text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty() }
    val looksLikeLink = remember(text) { text.trim().lines().size <= 2 && firstLine.startsWith("http") }
    // Many pages head the text with "Title by Artist" or "Artist - Title".
    val guess = remember(firstLine) {
        val cleaned = firstLine.replace(Regex("(?i)\\s*(chords|tabs?|ukulele|lyrics)\\b.*$"), "").take(80)
        when {
            looksLikeLink || cleaned.length > 60 -> "" to ""
            cleaned.contains(" by ", ignoreCase = true) -> cleaned.substringBefore(" by ").trim() to cleaned.substringAfter(" by ").trim()
            cleaned.contains(" - ") -> cleaned.substringAfter(" - ").trim() to cleaned.substringBefore(" - ").trim()
            else -> "" to ""
        }
    }
    val viewed = repository.lastViewed?.takeIf { it.chordsOnly }
    var title by remember(text) { mutableStateOf(guess.first.ifEmpty { viewed?.title.orEmpty() }) }
    var artist by remember(text) { mutableStateOf(guess.second.ifEmpty { viewed?.artist.orEmpty() }) }
    var failed by remember(text) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save song") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when {
                    text.isBlank() -> Text("The clipboard is empty. Copy a song's chords and lyrics or tab first.")
                    looksLikeLink -> Text("That is only a link. This app works offline and cannot open web pages, so select the song's text on the page and copy or share that.")
                    failed -> Text("No chords or tab were found in that text, so it was not saved.")
                    else -> {
                        Field(value = title, onValueChange = { title = it }, label = { Text("Song title") }, singleLine = true)
                        Field(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, singleLine = true, modifier = Modifier.padding(top = 8.dp))
                        Text(
                            text.trim().take(300),
                            color = Muted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (text.isNotBlank() && !looksLikeLink && !failed) {
                TextButton(
                    enabled = title.isNotBlank(),
                    onClick = {
                        val id = repository.importText(title.trim(), artist.trim(), text)
                        if (id == null) failed = true else onSaved(id)
                    },
                ) { Text("Save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (failed || looksLikeLink || text.isBlank()) "Close" else "Cancel") } },
    )
}
