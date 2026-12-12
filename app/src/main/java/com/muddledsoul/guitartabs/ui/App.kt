package com.muddledsoul.guitartabs.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import com.muddledsoul.guitartabs.data.Repository

sealed interface Screen {
    data object Home : Screen
    data class Artist(val name: String) : Screen
    data class Genre(val name: String) : Screen
    data class Song(val id: String) : Screen
    data object Tuner : Screen
}

@Composable
fun App(repository: Repository, sharedText: String? = null, onSharedTextHandled: () -> Unit = {}) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.size - 1) }
    BackHandler(enabled = stack.size > 1, onBack = back)

    val open: (Screen) -> Unit = { stack.add(it) }
    // Text shared from another app: offer to save it as a song, whatever screen is showing.
    if (sharedText != null) {
        SaveSongDialog(
            text = sharedText,
            repository = repository,
            onSaved = { id ->
                onSharedTextHandled()
                if (id != null) open(Screen.Song(id))
            },
            onDismiss = onSharedTextHandled,
        )
    }
    when (val screen = stack.last()) {
        Screen.Tuner -> TunerScreen(repository, back)
        Screen.Home -> HomeScreen(repository, open)
        is Screen.Artist -> SongListScreen(
            title = screen.name,
            songs = repository.songs.filter { it.artist == screen.name },
            repository = repository,
            onBack = back,
            onOpen = open,
        )
        is Screen.Genre -> SongListScreen(
            title = screen.name,
            songs = repository.songs.filter { it.genre == screen.name },
            repository = repository,
            onBack = back,
            onOpen = open,
        )
        is Screen.Song -> {
            val song = repository.song(screen.id)
            if (song == null) LaunchedEffect(screen) { back() } else SongScreen(song, repository, back)
        }
    }
}
