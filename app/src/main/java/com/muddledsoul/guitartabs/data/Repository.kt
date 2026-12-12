package com.muddledsoul.guitartabs.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.muddledsoul.guitartabs.core.Barre
import com.muddledsoul.guitartabs.core.Chord
import com.muddledsoul.guitartabs.core.Notes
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
 *   assets/chords.json        chord voicings library (a copy of chords/chords.json)
 *   assets/licenses/          license texts shown on the About screen
 */
class Repository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("guitartabs", Context.MODE_PRIVATE)

    val songs: List<SongInfo> = loadIndex()
    private val byId = songs.associateBy { it.id }
    val artists: List<Pair<String, Int>> = songs.groupingBy { it.artist }.eachCount().toList().sortedBy { it.first.lowercase() }
    val genres: List<Pair<String, Int>> = songs.groupingBy { it.genre }.eachCount().toList().sortedBy { it.first.lowercase() }

    // Loaded before the songs are shown, because it also teaches the chord parser its suffixes.
    private val library: ChordLibrary? = loadChordLibrary()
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

    /** Voicings from the bundled chord library, or worked out on the spot when it has none. */
    fun voicings(chordName: String): List<Voicing> {
        val chord = Chord.parse(chordName) ?: return emptyList()
        return voicingCache.getOrPut(chord.canonicalName) {
            library?.voicings(chord).orEmpty().ifEmpty { VoicingGenerator.generate(chord) }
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

    /**
     * Reads chords.json (format described in chords/README.md): voicings keyed by root,
     * then by chord type id, with a table of the suffix spellings each type goes by.
     */
    private inner class ChordLibrary(json: JSONObject) {
        private val chords = json.getJSONObject("chords")
        private val aliasToType = HashMap<String, String>()

        init {
            val types = json.getJSONArray("types")
            for (i in 0 until types.length()) {
                val type = types.getJSONObject(i)
                val aliases = type.getJSONArray("aliases")
                for (j in 0 until aliases.length()) aliasToType.putIfAbsent(aliases.getString(j), type.getString("id"))
            }
            Chord.extraSuffixes = aliasToType.keys.toSet()
        }

        fun voicings(chord: Chord): List<Voicing> {
            val type = aliasToType[chord.suffix] ?: aliasToType[Chord.normalise(chord.suffix)] ?: return emptyList()
            val byRoot = chords.optJSONObject(Notes.NAMES[chord.root]) ?: return emptyList()
            val bass = chord.bass?.takeIf { it != chord.root }
            val list = bass?.let { byRoot.optJSONArray(type + "/" + Notes.NAMES[it]) }
                ?: byRoot.optJSONArray(type)
                ?: return emptyList()
            return (0 until list.length()).mapNotNull { i ->
                val o = list.getJSONObject(i)
                val frets = o.getJSONArray("f").let { a -> (0 until a.length()).map { a.getInt(it) } }
                val fingers = o.optJSONArray("g")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: List(6) { 0 }
                val barres = o.optJSONArray("b")?.let { a ->
                    (0 until a.length()).map { a.getJSONArray(it).let { b -> Barre(b.getInt(0), b.getInt(1), b.getInt(2)) } }
                }.orEmpty()
                if (frets.size != 6 || fingers.size != 6) null else Voicing(frets, fingers, barres)
            }
        }
    }

    private fun loadChordLibrary(): ChordLibrary? = try {
        ChordLibrary(JSONObject(app.assets.open("chords.json").bufferedReader().use { it.readText() }))
    } catch (e: Exception) {
        null
    }

    /** Text of the open source licenses for bundled data, shown on the About screen. */
    fun licenses(): String = try {
        app.assets.list("licenses").orEmpty().sorted().joinToString("\n\n") { name ->
            app.assets.open("licenses/$name").bufferedReader().use { it.readText() }.trim()
        }
    } catch (e: Exception) {
        ""
    }

    private companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_SPEED = "scroll_speed"
        const val KEY_FONT = "font_size"
    }
}
