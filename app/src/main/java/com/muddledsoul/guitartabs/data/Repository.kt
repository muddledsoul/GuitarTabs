package com.muddledsoul.guitartabs.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.muddledsoul.guitartabs.core.Chord
import com.muddledsoul.guitartabs.core.Voicing
import com.muddledsoul.guitartabs.core.VoicingGenerator
import org.json.JSONObject

data class SongInfo(
    val id: String,
    val title: String,
    val artist: String,
    val genre: String,
    val key: String,
    val capo: Int,
    val file: String,
) {
    val searchText: String = "$title $artist".lowercase()
}

/**
 * Everything the app reads comes from the APK's assets folder, so it works with no network:
 *   assets/songs/index.json   list of songs (id, title, artist, genre, key, capo, file)
 *   assets/songs/<file>       one ChordPro text file per song
 *   assets/chords.json        optional hand-picked voicings, shown before the generated ones
 */
class Repository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("guitartabs", Context.MODE_PRIVATE)

    val songs: List<SongInfo> = loadIndex()
    private val byId = songs.associateBy { it.id }
    val artists: List<Pair<String, Int>> = songs.groupingBy { it.artist }.eachCount().toList().sortedBy { it.first.lowercase() }
    val genres: List<Pair<String, Int>> = songs.groupingBy { it.genre }.eachCount().toList().sortedBy { it.first.lowercase() }

    private val library: Map<String, List<Voicing>> = loadChordLibrary()
    private val voicingCache = HashMap<String, List<Voicing>>()

    var favorites: Set<String> by mutableStateOf(prefs.getStringSet(KEY_FAVORITES, emptySet())!!.toSet())
        private set

    fun song(id: String): SongInfo? = byId[id]

    fun body(song: SongInfo): String = try {
        app.assets.open("songs/${song.file}").bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        "{c: This song could not be loaded}"
    }

    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        prefs.edit().putStringSet(KEY_FAVORITES, favorites).apply()
    }

    fun transposeFor(id: String): Int = prefs.getInt("transpose_$id", 0)
    fun saveTranspose(id: String, value: Int) = prefs.edit().putInt("transpose_$id", value).apply()

    var scrollSpeed: Float
        get() = prefs.getFloat(KEY_SPEED, 5f)
        set(value) = prefs.edit().putFloat(KEY_SPEED, value).apply()

    var fontSize: Float
        get() = prefs.getFloat(KEY_FONT, 14f)
        set(value) = prefs.edit().putFloat(KEY_FONT, value).apply()

    /** Library voicings first, then generated ones, without repeats. */
    fun voicings(chordName: String): List<Voicing> {
        val chord = Chord.parse(chordName) ?: return emptyList()
        return voicingCache.getOrPut(chord.canonicalName) {
            val fromLibrary = library[chord.canonicalName].orEmpty()
            val seen = fromLibrary.map { it.frets }.toHashSet()
            fromLibrary + VoicingGenerator.generate(chord).filter { seen.add(it.frets) }
        }
    }

    private fun loadIndex(): List<SongInfo> = try {
        val text = app.assets.open("songs/index.json").bufferedReader().use { it.readText() }
        val array = JSONObject(text).getJSONArray("songs")
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            SongInfo(
                id = o.getString("id"),
                title = o.getString("title"),
                artist = o.optString("artist", "Unknown"),
                genre = o.optString("genre", "Other"),
                key = o.optString("key", ""),
                capo = o.optInt("capo", 0),
                file = o.optString("file", o.getString("id") + ".cho"),
            )
        }.sortedBy { it.title.lowercase() }
    } catch (e: Exception) {
        emptyList()
    }

    private fun loadChordLibrary(): Map<String, List<Voicing>> = try {
        val text = app.assets.open("chords.json").bufferedReader().use { it.readText() }
        val chords = JSONObject(text).getJSONObject("chords")
        val result = HashMap<String, List<Voicing>>()
        for (name in chords.keys()) {
            val key = Chord.parse(name)?.canonicalName ?: continue
            val list = chords.getJSONArray(name)
            result[key] = (0 until list.length()).mapNotNull { i ->
                val o = list.getJSONObject(i)
                val frets = o.getJSONArray("frets").let { a -> (0 until a.length()).map { a.getInt(it) } }
                val fingers = o.optJSONArray("fingers")?.let { a -> (0 until a.length()).map { a.getInt(it) } }
                    ?: List(6) { 0 }
                if (frets.size != 6 || fingers.size != 6) null
                else Voicing(frets, fingers, if (o.has("barre")) o.getInt("barre") else null)
            }
        }
        result
    } catch (e: Exception) {
        emptyMap()
    }

    private companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_SPEED = "scroll_speed"
        const val KEY_FONT = "font_size"
    }
}
