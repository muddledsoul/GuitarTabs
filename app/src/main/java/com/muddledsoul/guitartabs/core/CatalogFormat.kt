package com.muddledsoul.guitartabs.core

/**
 * The bundled chords-only catalog stores each song on one line to stay small:
 *   "Intro|C G;Verse 1|F C E7 Am;Chorus 1|F C G"
 * This turns a line back into ChordPro so it displays like any other song.
 */
object CatalogFormat {
    private const val CHORDS_PER_ROW = 4
    private const val GAP = "      "

    fun toChordPro(line: String, title: String, artist: String): String = buildString {
        append("{title: ").append(title).append("}\n{artist: ").append(artist).append("}\n")
        for (section in line.split(';')) {
            val bar = section.indexOf('|')
            val label = if (bar >= 0) section.substring(0, bar) else ""
            val chords = section.substring(bar + 1).split(' ').filter { it.isNotEmpty() }
            if (chords.isEmpty()) continue
            append('\n')
            if (label.isNotEmpty()) append("{c: ").append(label).append("}\n")
            chords.chunked(CHORDS_PER_ROW).forEach { row ->
                row.forEach { append('[').append(it).append(']').append(GAP) }
                append('\n')
            }
        }
    }

    /** Splits a catalog line into its sections: label to chords. */
    fun sections(line: String): List<Pair<String, List<String>>> = line.split(';').mapNotNull { section ->
        val bar = section.indexOf('|')
        val chords = section.substring(bar + 1).split(' ').filter { it.isNotEmpty() }
        if (chords.isEmpty()) null else (if (bar >= 0) section.substring(0, bar) else "") to chords
    }

    private val INSTRUMENTAL = listOf("intro", "solo", "interlude", "instrumental", "outro")

    /**
     * Lays plain lyrics under a song's chords. The catalog knows which chords each section has but not
     * which word each chord falls on, so this is an estimate: verses of lyrics are matched to the sung
     * sections in order, a section's chords are shared out over its lines, and within a line they are
     * spread evenly across the words.
     */
    fun withLyrics(line: String, lyrics: String, title: String, artist: String): String {
        val sections = sections(line)
        val stanzas = lyrics.replace("\r", "").trim().split(Regex("\n\\s*\n"))
            .map { stanza -> stanza.lines().map { it.trim().replace('[', '(').replace(']', ')') }.filter { it.isNotEmpty() } }
            .filter { it.isNotEmpty() }
        val sung = sections.filter { (label, _) -> INSTRUMENTAL.none { label.lowercase().startsWith(it) } }
        if (stanzas.isEmpty() || sung.isEmpty()) return toChordPro(line, title, artist)

        val out = StringBuilder()
        out.append("{title: ").append(title).append("}\n{artist: ").append(artist).append("}\n")
        out.append("\n{c: Chord placement is estimated}\n")
        var next = 0
        fun stanza(label: String, chords: List<String>, lines: List<String>) {
            out.append('\n')
            if (label.isNotEmpty()) out.append("{c: ").append(label).append("}\n")
            val perLine = maxOf(1, Math.round(chords.size.toFloat() / lines.size)).coerceAtMost(6)
            lines.forEachIndexed { i, text ->
                val words = text.split(' ').filter { it.isNotEmpty() }
                val count = minOf(perLine, words.size)
                val at = HashMap<Int, String>()
                for (j in 0 until count) at[j * words.size / count] = chords[(i * perLine + j) % chords.size]
                words.forEachIndexed { w, word ->
                    if (w > 0) out.append(' ')
                    at[w]?.let { out.append('[').append(it).append(']') }
                    out.append(word)
                }
                out.append('\n')
            }
        }
        for ((label, chords) in sections) {
            val isSung = INSTRUMENTAL.none { label.lowercase().startsWith(it) }
            if (isSung && next < stanzas.size) {
                stanza(label, chords, stanzas[next++])
            } else {
                out.append('\n')
                if (label.isNotEmpty()) out.append("{c: ").append(label).append("}\n")
                chords.chunked(CHORDS_PER_ROW).forEach { row ->
                    row.forEach { out.append('[').append(it).append(']').append(GAP) }
                    out.append('\n')
                }
            }
        }
        // More verses of lyrics than sections of chords: keep cycling through the sung sections.
        var extra = 0
        while (next < stanzas.size) {
            val (_, chords) = sung[extra++ % sung.size]
            stanza("", chords, stanzas[next++])
        }
        return out.toString()
    }
}
