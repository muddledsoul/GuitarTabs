package com.muddledsoul.guitartabs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muddledsoul.guitartabs.core.Chord
import com.muddledsoul.guitartabs.core.ChordLayout
import com.muddledsoul.guitartabs.core.ChordPro
import com.muddledsoul.guitartabs.core.SongLine
import com.muddledsoul.guitartabs.core.Tuning
import com.muddledsoul.guitartabs.data.LyricsFetcher
import com.muddledsoul.guitartabs.data.Repository
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.muddledsoul.guitartabs.data.SongInfo
import kotlin.math.roundToInt

private const val MIN_SPEED = 1f
private const val MAX_SPEED = 20f
private const val MIN_FONT = 10f
private const val MAX_FONT = 24f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongScreen(song: SongInfo, repository: Repository, onBack: () -> Unit) {
    var lyricsVersion by remember(song.id) { mutableIntStateOf(0) } // bumped when lyrics are added or removed
    val parsed = remember(song.id, lyricsVersion) { ChordPro.parse(repository.body(song)) }
    val scope = rememberCoroutineScope()
    var lyricsStatus by remember(song.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(song.id) { repository.lastViewed = song }
    var transpose by remember(song.id) { mutableIntStateOf(repository.transposeFor(song.id)) }
    var speed by remember { mutableFloatStateOf(repository.scrollSpeed) }
    var fontSize by remember { mutableFloatStateOf(repository.fontSize) }
    var playing by remember(song.id) { mutableStateOf(false) }
    var openChord by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this song?") },
            text = { Text("It will be removed from this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onBack()
                    repository.deleteImported(song)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    val density = LocalDensity.current

    // Autoscroll: move a little on every frame so it stays smooth at any speed.
    LaunchedEffect(playing, speed) {
        if (!playing) return@LaunchedEffect
        val pixelsPerSecond = with(density) { (speed * 4).dp.toPx() }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = (now - last) / 1_000_000_000f
            last = now
            if (!scroll.isScrollInProgress) scroll.dispatchRawDelta(pixelsPerSecond * seconds)
            if (scroll.maxValue > 0 && scroll.value >= scroll.maxValue) {
                playing = false
                break
            }
        }
    }

    val view = LocalView.current
    DisposableEffect(playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (song.imported) TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
                    val favorite = song.id in repository.favorites
                    IconButton(onClick = { repository.toggleFavorite(song.id) }) {
                        Icon(
                            if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                            tint = if (favorite) Accent else Muted,
                        )
                    }
                },
            )
        },
        bottomBar = {
            Controls(
                transpose = transpose,
                onTranspose = { change ->
                    var next = transpose + change
                    if (next > 11 || next < -11) next = 0
                    transpose = next
                    repository.saveTranspose(song.id, next)
                },
                onResetTranspose = {
                    transpose = 0
                    repository.saveTranspose(song.id, 0)
                },
                fontSize = fontSize,
                onFont = { change ->
                    fontSize = (fontSize + change).coerceIn(MIN_FONT, MAX_FONT)
                    repository.fontSize = fontSize
                },
                playing = playing,
                onPlay = {
                    if (!playing && scroll.maxValue > 0 && scroll.value >= scroll.maxValue) {
                        scroll.dispatchRawDelta(-scroll.value.toFloat())
                    }
                    playing = !playing
                },
                speed = speed,
                onSpeed = {
                    speed = it.coerceIn(MIN_SPEED, MAX_SPEED)
                    repository.scrollSpeed = speed
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = fontSize.sp, lineHeight = (fontSize * 1.35f).sp)
            val measurer = rememberTextMeasurer()
            val charWidth = remember(fontSize, density) { measurer.measure("MMMMMMMMMM", style).size.width / 10f }
            val sidePadding = 12.dp
            val available = with(density) { (maxWidth - sidePadding * 2).toPx() }
            val columns = (available / charWidth).toInt().coerceAtLeast(12)

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = sidePadding, vertical = 8.dp)
            ) {
                SongHeader(song, parsed.meta, transpose, repository.tuningFor(song))
                if (song.chordsOnly) {
                    // The catalog has chords but no lyrics. This opens the phone's browser on a search,
                    // and the page's text can then be shared back to the app to keep it offline.
                    val context = LocalContext.current
                    val hasLyrics = remember(song.id, lyricsVersion) { repository.hasLyrics(song) }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeaderButton(if (hasLyrics) "Remove lyrics" else "Get lyrics") {
                            if (hasLyrics) {
                                repository.removeLyrics(song)
                                lyricsStatus = null
                                lyricsVersion++
                            } else {
                                lyricsStatus = "Looking for lyrics"
                                scope.launch {
                                    lyricsStatus = try {
                                        val lyrics = withContext(Dispatchers.IO) { LyricsFetcher.fetch(song.title, song.artist) }
                                        if (lyrics == null) {
                                            "No lyrics were found for this song. Try Find online."
                                        } else {
                                            repository.saveLyrics(song, lyrics)
                                            lyricsVersion++
                                            null
                                        }
                                    } catch (e: Exception) {
                                        "Could not get lyrics. Check that you are online and try again."
                                    }
                                }
                            }
                        }
                        HeaderButton("Find online") {
                            val query = "${song.title} ${song.artist} chords"
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
                            } catch (e: Exception) {
                                // No browser installed.
                            }
                        }
                    }
                    Text(
                        lyricsStatus ?: if (hasLyrics) "Lyrics are saved on this phone. Chords are spread over each line as an estimate. For exact placement, use Find online, then share the page's chords and lyrics to Guitar Tabs."
                        else "Get lyrics downloads this song's lyrics once and keeps them offline. Find online opens your browser, where you can share a full chord sheet back to Guitar Tabs.",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                val chords = remember(parsed, transpose) { parsed.chords().map { Chord.transposeName(it, transpose) }.distinct() }
                if (chords.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        chords.forEach { name ->
                            Text(
                                name,
                                color = Accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Panel)
                                    .clickable { openChord = name }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                val chordLinks = TextLinkStyles(SpanStyle(color = Accent, fontWeight = FontWeight.Bold))
                parsed.lines.forEach { line ->
                    when (line) {
                        SongLine.Blank -> Spacer(Modifier.height((fontSize * 0.9f).dp))
                        is SongLine.Section -> Text(
                            line.label,
                            color = Muted,
                            fontWeight = FontWeight.Bold,
                            fontSize = fontSize.sp,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                        )
                        is SongLine.Tab -> Text(
                            line.text,
                            style = style,
                            softWrap = false,
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        )
                        is SongLine.Lyric -> {
                            val rows = remember(line, columns, transpose) { ChordLayout.layout(line.segments, columns, transpose) }
                            rows.forEach { row ->
                                if (row.chords.isNotEmpty()) {
                                    val text = buildAnnotatedString {
                                        var column = 0
                                        row.chords.forEach { placed ->
                                            if (placed.column > column) append(" ".repeat(placed.column - column))
                                            if (Chord.parse(placed.name) != null) {
                                                withLink(
                                                    LinkAnnotation.Clickable(
                                                        tag = placed.name,
                                                        styles = chordLinks,
                                                        linkInteractionListener = { openChord = placed.name },
                                                    )
                                                ) { append(placed.name) }
                                            } else {
                                                append(placed.name)
                                            }
                                            column = placed.column + placed.name.length
                                        }
                                    }
                                    Text(text, style = style, color = Muted, softWrap = false, maxLines = 1)
                                }
                                if (row.lyric.isNotBlank()) {
                                    Text(row.lyric, style = style, softWrap = false, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(240.dp)) // room to scroll the last line up the screen
            }
        }
    }

    openChord?.let { name ->
        val tuning = repository.tuningFor(song)
        ChordSheet(name = name, voicings = remember(name, tuning) { repository.voicings(name, tuning) }, tuning = tuning, onDismiss = { openChord = null })
    }
}

@Composable
private fun SongHeader(song: SongInfo, meta: Map<String, String>, transpose: Int, tuning: Tuning) {
    val details = buildList {
        val key = meta["key"] ?: song.key
        if (key.isNotBlank()) add("Key: " + Chord.transposeName(key, transpose))
        val capo = meta["capo"]?.toIntOrNull() ?: song.capo
        if (capo > 0) add("Capo: fret $capo")
        add("Tuning: " + tuning.shortName)
        add(song.genre)
        if (song.chordsOnly) add("Chords only")
    }
    Text(details.joinToString("   "), color = Muted, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Controls(
    transpose: Int,
    onTranspose: (Int) -> Unit,
    onResetTranspose: () -> Unit,
    fontSize: Float,
    onFont: (Float) -> Unit,
    playing: Boolean,
    onPlay: () -> Unit,
    speed: Float,
    onSpeed: (Float) -> Unit,
) {
    Surface(color = Panel) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Transpose", color = Muted, style = MaterialTheme.typography.labelMedium)
                StepButton("−", "Transpose down") { onTranspose(-1) }
                TextButton(onClick = onResetTranspose) {
                    Text(if (transpose > 0) "+$transpose" else transpose.toString(), fontWeight = FontWeight.Bold)
                }
                StepButton("+", "Transpose up") { onTranspose(1) }
                Spacer(Modifier.weight(1f))
                Text("Text", color = Muted, style = MaterialTheme.typography.labelMedium)
                StepButton("A−", "Smaller text") { onFont(-1f) }
                StepButton("A+", "Bigger text") { onFont(1f) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = onPlay) {
                    Text(if (playing) "Pause" else "Scroll", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(4.dp))
                StepButton("−", "Slower") { onSpeed(speed - 1f) }
                Slider(
                    value = speed,
                    onValueChange = { onSpeed(it.roundToInt().toFloat()) },
                    valueRange = MIN_SPEED..MAX_SPEED,
                    modifier = Modifier.weight(1f),
                )
                StepButton("+", "Faster") { onSpeed(speed + 1f) }
                Text(speed.roundToInt().toString(), modifier = Modifier.width(24.dp), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HeaderButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Accent,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun StepButton(label: String, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Accent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}
