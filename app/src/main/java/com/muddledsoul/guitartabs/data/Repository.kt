package com.muddledsoul.guitartabs.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.muddledsoul.guitartabs.core.Barre
import com.muddledsoul.guitartabs.core.CatalogFormat
import com.muddledsoul.guitartabs.core.Chord
import com.muddledsoul.guitartabs.core.ChordPro
import com.muddledsoul.guitartabs.core.SongLine
import com.muddledsoul.guitartabs.core.TabImport
import com.muddledsoul.guitartabs.core.Tuning
import com.muddledsoul.guitartabs.core.Notes
import com.muddledsoul.guitartabs.core.Voicing
import com.muddledsoul.guitartabs.core.VoicingGenerator
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

data class SongInfo(
    val id: String,
    val title: String,
    val artist: String,
    val genre: String,
    val key: String,
    val capo: Int,
    val file: String,
    /** Id of the tuning the song is played in, see [Tuning.ALL]. */
    val tuning: String = "standard",
    /** True for a song the user imported on this phone, stored outside the APK. */
    val imported: Boolean = false,
    /** Line number in the bundled chords-only catalog, or -1 for a song with its own file. */
    val catalogLine: Int = -1,
    /** Extra groups the song is listed under on the Genres tab, such as "Campfire & Party". */
    val tags: List<String> = emptyList(),
) {
    val searchText: String = "$title $artist".lowercase()
    val sortKey: String = title.lowercase()
    val chordsOnly: Boolean get() = catalogLine >= 0
}

/**
 * Everything the app reads comes from the APK's assets folder, so it works with no network:
 *   assets/songs/index.json   list of songs (id, title, artist, genre, key, capo, file)
 *   assets/songs/<file>       one ChordPro text file per song
 *   assets/chords.json        chord voicings library (a copy of chords/chords.json)
 *   assets/tunings/<id>.json  the same for alternate tunings (copies of chords/tunings/)
 *   assets/licenses/          license texts shown on the About screen
 */
class Repository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("guitartabs", Context.MODE_PRIVATE)

    // Loaded first, because it also teaches the chord parser its suffixes.
    private val library: ChordLibrary? = loadChordLibrary()

    private val importDir = File(app.filesDir, "songs").apply { mkdirs() }
    private val bundled: List<SongInfo> = loadIndex() + loadCatalog()

    var songs: List<SongInfo> by mutableStateOf(emptyList())
        private set
    private var byId: Map<String, SongInfo> = emptyMap()
    var artists: List<Pair<String, Int>> = emptyList()
        private set
    var genres: List<Pair<String, Int>> = emptyList()
        private set


    /** The tuning the user's guitar is in. Songs in it are listed first and chord shapes are drawn for it. */
    var myTuning: Tuning by mutableStateOf(Tuning.byId(prefs.getString(KEY_TUNING, null)))
        private set

    fun chooseTuning(tuning: Tuning) {
        myTuning = tuning
        prefs.edit().putString(KEY_TUNING, tuning.id).apply()
        refresh()
    }

    /** Tuning to draw chord shapes in: the song's own when it names one, otherwise the user's. */
    fun tuningFor(song: SongInfo): Tuning = if (song.tuning != "standard") Tuning.byId(song.tuning) else myTuning

    init {
        refresh()
    }

    private fun refresh() {
        val mine = myTuning.id
        // Songs in the user's tuning first, then by title.
        val all = (bundled + loadImported()).sortedWith(compareBy({ it.tuning != mine }, { it.sortKey }))
        byId = all.associateBy { it.id }
        artists = all.groupingBy { it.artist }.eachCount().toList().sortedBy { it.first.lowercase() }
        val genreCounts = HashMap<String, Int>()
        for (song in all) {
            genreCounts[song.genre] = (genreCounts[song.genre] ?: 0) + 1
            for (tag in song.tags) genreCounts[tag] = (genreCounts[tag] ?: 0) + 1
        }
        genres = genreCounts.toList().sortedBy { it.first.lowercase() }
        songs = all
    }

    private fun loadImported(): List<SongInfo> = importDir.listFiles().orEmpty().filter { it.extension == "cho" }.mapNotNull { file ->
        try {
            val meta = ChordPro.parse(file.readText()).meta
            SongInfo(
                id = file.nameWithoutExtension,
                title = meta["title"] ?: file.nameWithoutExtension,
                artist = meta["artist"] ?: "Unknown artist",
                genre = meta["genre"] ?: IMPORTED_GENRE,
                key = meta["key"].orEmpty(),
                capo = meta["capo"]?.toIntOrNull() ?: 0,
                file = file.name,
                tuning = Tuning.find(meta["tuning"]).id,
                imported = true,
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Saves a text sheet the user picked as a song on this phone. Plain "chords over lyrics"
     * text is converted to ChordPro. 
     */
    /** Saves pasted or shared text as a song. Returns the new song's id, or null if the text had no chords or tab. */
    fun importText(title: String, artist: String, text: String): String? {
        val name = if (artist.isBlank()) "$title.txt" else "$artist - $title.txt"
        return saveImport(name, text)?.also { refresh() }
    }

    /**
     * Imports a picked file. A zip is treated as a song pack: every text sheet inside it is imported.
     * Returns how many songs were added and how many files were skipped.
     */
    fun importFile(fileName: String, bytes: ByteArray): Pair<Int, Int> {
        var added = 0
        var skipped = 0
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) {
            if (saveImport(fileName, bytes.toString(Charsets.UTF_8)) != null) added++ else skipped++
        } else {
            ZipInputStream(bytes.inputStream()).use { zip ->
                var entries = 0
                while (entries++ < MAX_PACK_FILES) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.substringAfterLast('/')
                    if (entry.isDirectory || name.startsWith(".") || name.substringAfterLast('.', "").lowercase() !in SHEET_EXTENSIONS) continue
                    val buffer = ByteArray(MAX_IMPORT_CHARS * 2)
                    var size = 0
                    while (size < buffer.size) {
                        val read = zip.read(buffer, size, buffer.size - size)
                        if (read <= 0) break
                        size += read
                    }
                    if (saveImport(name, String(buffer, 0, size, Charsets.UTF_8)) != null) added++ else skipped++
                }
            }
        }
        if (added > 0) refresh()
        return added to skipped
    }

    private fun saveImport(fileName: String, text: String): String? {
        var body = TabImport.toChordPro(text.take(MAX_IMPORT_CHARS))
        val parsed = ChordPro.parse(body)
        if (parsed.chords().isEmpty() && parsed.lines.none { it is SongLine.Tab }) return null
        val (nameTitle, nameArtist) = TabImport.titleFromFileName(fileName)
        val title = parsed.meta["title"] ?: nameTitle
        val header = StringBuilder()
        if (parsed.meta["title"] == null) header.append("{title: $title}\n")
        if (parsed.meta["artist"] == null && nameArtist != null) header.append("{artist: $nameArtist}\n")
        body = header.toString() + body
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "song" }
        val id = "my-" + slug + "-" + Integer.toHexString(body.hashCode())
        File(importDir, "$id.cho").writeText(body)
        return id
    }

    fun deleteImported(song: SongInfo) {
        if (!song.imported) return
        File(importDir, song.file).delete()
        if (song.id in favorites) toggleFavorite(song.id)
        refresh()
    }
    private val voicingCache = HashMap<String, List<Voicing>>()

    var favorites: Set<String> by mutableStateOf(prefs.getStringSet(KEY_FAVORITES, emptySet())!!.toSet())
        private set

    fun song(id: String): SongInfo? = byId[id]

    /** The song opened most recently, used to prefill the title when its full version is shared back in. */
    var lastViewed: SongInfo? = null

    fun songsInGenre(name: String): List<SongInfo> = songs.filter { it.genre == name || name in it.tags }

    fun body(song: SongInfo): String = try {
        if (song.chordsOnly) catalogBody(song)
        else if (song.imported) File(importDir, song.file).readText()
        else app.assets.open("songs/${song.file}").bufferedReader().use { it.readText() }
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

    /**
     * Voicings for a chord in a tuning, from the bundled chord library for that tuning.
     * Tunings and chords the library lacks are worked out on the spot.
     */
    fun voicings(chordName: String, tuning: Tuning = Tuning.STANDARD): List<Voicing> {
        val chord = Chord.parse(chordName) ?: return emptyList()
        return voicingCache.getOrPut(tuning.id + ":" + chord.canonicalName) {
            val fromLibrary = libraryFor(tuning)?.voicings(chord).orEmpty()
            fromLibrary.ifEmpty { VoicingGenerator.generate(chord, tuning.pitchClasses) }
        }
    }

    /**
     * The chords-only catalog: assets/catalog/index.tsv has one line per song
     * (id, title, artist, genre, tags), and the chords for line N are line N % 500
     * of assets/catalog/b<N / 500>.txt, so opening a song reads one small file.
     */
    private fun loadCatalog(): List<SongInfo> = try {
        app.assets.open("catalog/index.tsv").bufferedReader().useLines { lines ->
            lines.mapIndexedNotNull { index, line ->
                val parts = line.split('\t')
                if (parts.size < 4) null
                else SongInfo(
                    id = parts[0], title = parts[1], artist = parts[2], genre = parts[3], key = "", capo = 0, file = "",
                    catalogLine = index,
                    tags = parts.getOrNull(4)?.takeIf { it.isNotEmpty() }?.split('|').orEmpty(),
                )
            }.toList()
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun catalogBody(song: SongInfo): String {
        val chunk = song.catalogLine / CATALOG_CHUNK
        val line = app.assets.open("catalog/b$chunk.txt").bufferedReader().useLines { it.elementAt(song.catalogLine % CATALOG_CHUNK) }
        val lyrics = lyricsFile(song).takeIf { it.exists() }?.readText()
        return if (lyrics == null) CatalogFormat.toChordPro(line, song.title, song.artist)
        else CatalogFormat.withLyrics(line, lyrics, song.title, song.artist)
    }

    // Lyrics the user fetched for a catalog song, kept on the phone.
    private val lyricsDir = File(app.filesDir, "lyrics")
    private fun lyricsFile(song: SongInfo) = File(lyricsDir, song.id + ".txt")

    fun hasLyrics(song: SongInfo): Boolean = lyricsFile(song).exists()

    fun saveLyrics(song: SongInfo, lyrics: String) {
        lyricsDir.mkdirs()
        lyricsFile(song).writeText(lyrics)
    }

    fun removeLyrics(song: SongInfo) {
        lyricsFile(song).delete()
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
                tuning = Tuning.find(o.optString("tuning", "")).id,
            )
        }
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

    private fun loadChordLibrary(asset: String = "chords.json"): ChordLibrary? = try {
        ChordLibrary(JSONObject(app.assets.open(asset).bufferedReader().use { it.readText() }))
    } catch (e: Exception) {
        null
    }

    private val tuningLibraries = HashMap<String, ChordLibrary?>()

    /** Each alternate tuning has its own library file (assets/tunings/<id>.json), read the first time it is needed. */
    private fun libraryFor(tuning: Tuning): ChordLibrary? =
        if (tuning.isStandard) library else tuningLibraries.getOrPut(tuning.id) { loadChordLibrary("tunings/${tuning.id}.json") }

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
        const val KEY_TUNING = "my_tuning"
        const val CATALOG_CHUNK = 500
        const val IMPORTED_GENRE = "My songs"
        const val MAX_IMPORT_CHARS = 200_000
        const val MAX_PACK_FILES = 20_000
        val SHEET_EXTENSIONS = setOf("cho", "crd", "chopro", "chordpro", "pro", "chord", "tab", "txt")
    }
}
