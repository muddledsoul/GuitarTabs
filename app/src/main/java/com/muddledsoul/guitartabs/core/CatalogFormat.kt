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
}
