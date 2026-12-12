package com.muddledsoul.guitartabs.core

/** One piece of a lyric line: an optional chord that sits above the start of the text. */
data class Segment(val chord: String?, val text: String)

sealed interface SongLine {
    data class Section(val label: String) : SongLine
    data class Lyric(val segments: List<Segment>) : SongLine
    data class Tab(val text: String) : SongLine
    data object Blank : SongLine
}

data class ParsedSong(val meta: Map<String, String>, val lines: List<SongLine>) {
    /** Chords in the order they first appear. */
    fun chords(): List<String> = lines.filterIsInstance<SongLine.Lyric>()
        .flatMap { line -> line.segments.mapNotNull { it.chord } }
        .filter { Chord.parse(it) != null }
        .distinct()
}

/** Reads songs written in the ChordPro format, for example "[G]Amazing [C]grace". */
object ChordPro {
    private val DIRECTIVE = Regex("^\\{\\s*([A-Za-z_]+)\\s*(?::\\s*(.*?))?\\s*\\}$")

    fun parse(source: String): ParsedSong {
        val meta = LinkedHashMap<String, String>()
        val lines = ArrayList<SongLine>()
        var inTab = false
        for (raw in source.lines()) {
            val line = raw.trimEnd()
            val directive = DIRECTIVE.matchEntire(line.trim())
            if (directive != null) {
                val name = directive.groupValues[1].lowercase()
                val value = directive.groupValues[2]
                when (name) {
                    "title", "t" -> meta["title"] = value
                    "artist", "subtitle", "st" -> meta["artist"] = value
                    "key", "capo", "tuning", "tempo", "time", "genre" -> meta[name] = value
                    "comment", "c", "ci", "comment_italic" -> lines.add(SongLine.Section(value))
                    "start_of_chorus", "soc" -> lines.add(SongLine.Section(value.ifEmpty { "Chorus" }))
                    "start_of_verse", "sov" -> lines.add(SongLine.Section(value.ifEmpty { "Verse" }))
                    "start_of_bridge", "sob" -> lines.add(SongLine.Section(value.ifEmpty { "Bridge" }))
                    "start_of_tab", "sot" -> {
                        inTab = true
                        if (value.isNotEmpty()) lines.add(SongLine.Section(value))
                    }
                    "end_of_tab", "eot" -> inTab = false
                }
                continue
            }
            when {
                inTab -> lines.add(SongLine.Tab(line))
                line.startsWith("#") -> {}
                line.isBlank() -> if (lines.isNotEmpty() && lines.last() != SongLine.Blank) lines.add(SongLine.Blank)
                else -> lines.add(SongLine.Lyric(parseLyric(line)))
            }
        }
        while (lines.lastOrNull() == SongLine.Blank) lines.removeAt(lines.size - 1)
        return ParsedSong(meta, lines)
    }

    private fun parseLyric(line: String): List<Segment> {
        val segments = ArrayList<Segment>()
        var chord: String? = null
        val text = StringBuilder()
        var i = 0
        while (i < line.length) {
            val close = if (line[i] == '[') line.indexOf(']', i) else -1
            if (close > i) {
                if (chord != null || text.isNotEmpty()) segments.add(Segment(chord, text.toString()))
                text.clear()
                chord = line.substring(i + 1, close).trim()
                i = close + 1
            } else {
                text.append(line[i])
                i++
            }
        }
        if (chord != null || text.isNotEmpty()) segments.add(Segment(chord, text.toString()))
        return segments
    }
}

data class PlacedChord(val column: Int, val name: String)

/** A chord row and the lyric row under it, ready to draw in a fixed-width font. */
data class ChordRow(val chords: List<PlacedChord>, val lyric: String)

object ChordLayout {
    /**
     * Places chords above the lyric and wraps the pair to [width] columns,
     * so a chord always stays above the syllable it belongs to.
     */
    fun layout(segments: List<Segment>, width: Int, transpose: Int = 0): List<ChordRow> {
        val lyric = StringBuilder()
        val chords = ArrayList<PlacedChord>()
        var chordEnd = 0
        for (segment in segments) {
            if (segment.chord != null) {
                while (chords.isNotEmpty() && lyric.length < chordEnd + 1) lyric.append(' ')
                val name = Chord.transposeName(segment.chord, transpose)
                chords.add(PlacedChord(lyric.length, name))
                chordEnd = lyric.length + name.length
            }
            lyric.append(segment.text)
        }
        val rows = ArrayList<ChordRow>()
        wrap(chords, lyric.toString().trimEnd(), maxOf(width, 12), rows)
        return rows
    }

    private fun wrap(chords: List<PlacedChord>, lyric: String, width: Int, out: MutableList<ChordRow>) {
        val length = maxOf(lyric.length, chords.maxOfOrNull { it.column + it.name.length } ?: 0)
        if (length <= width) {
            out.add(ChordRow(chords, lyric))
            return
        }
        fun splitsChord(at: Int) = chords.any { it.column < at && at < it.column + it.name.length }
        var cut = -1
        for (at in width downTo width / 2) {
            val atSpace = at >= lyric.length || lyric[at] == ' ' || lyric[at - 1] == ' '
            if (atSpace && !splitsChord(at)) { cut = at; break }
        }
        if (cut < 0) {
            cut = width
            while (cut > 1 && splitsChord(cut)) cut--
        }
        val head = lyric.take(cut).trimEnd()
        var tail = lyric.drop(cut)
        val tailChords = chords.filter { it.column >= cut }
        val firstChord = tailChords.minOfOrNull { it.column - cut } ?: Int.MAX_VALUE
        val strip = minOf(tail.length - tail.trimStart().length, firstChord)
        tail = tail.drop(strip)
        out.add(ChordRow(chords.filter { it.column < cut }, head))
        wrap(tailChords.map { PlacedChord(it.column - cut - strip, it.name) }, tail, width, out)
    }
}
