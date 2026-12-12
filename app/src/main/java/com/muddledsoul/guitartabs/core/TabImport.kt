package com.muddledsoul.guitartabs.core

/**
 * Turns a pasted or downloaded text sheet into ChordPro. Handles the common
 * "chords on one line, lyrics on the next" layout, "[Verse]" headings and six-line tablature.
 * Text that is already ChordPro is passed through unchanged.
 */
object TabImport {
    private val HEADING = Regex("^\\[([^\\]]+)]$")
    private val INLINE_CHORD = Regex("\\[([A-G][^\\]\\s]*)]")
    private val TAB_LINE = Regex("^\\s*[A-Ga-g]?[#b]?\\s*[|:]?[-0-9hpbrsx/\\\\~^()<>|.* ]*-{2,}[-0-9hpbrsx/\\\\~^()<>|.* ]*$")
    private val FILLER = setOf("|", "||", "-", "/", "%", "N.C.", "NC", "n.c.")
    private val REPEAT = Regex("^\\(?[xX]\\d+\\)?$")

    fun isChordPro(text: String): Boolean {
        if (Regex("(?m)^\\s*\\{\\s*(title|t|artist|subtitle|st|sot|start_of_tab|c|comment|soc|start_of_chorus|key)\\b").containsMatchIn(text)) return true
        // Chords written inside lyric lines, like "A[G]mazing [C]grace".
        return text.lines().count { line ->
            val trimmed = line.trim()
            !HEADING.matches(trimmed) && INLINE_CHORD.findAll(trimmed).any { Chord.parse(it.groupValues[1]) != null } &&
                INLINE_CHORD.replace(trimmed, "").any { it.isLetter() }
        } >= 2
    }

    fun isChordLine(line: String): Boolean {
        val tokens = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        var chords = 0
        for (token in tokens) {
            when {
                Chord.parse(token) != null -> chords++
                token in FILLER || REPEAT.matches(token) -> {}
                else -> return false
            }
        }
        return chords > 0
    }

    fun toChordPro(text: String): String {
        val clean = text.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ")
        if (isChordPro(clean)) return clean
        val lines = clean.lines()
        val out = ArrayList<String>()
        var inTab = false
        fun endTab() { if (inTab) { out.add("{eot}"); inTab = false } }
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trimEnd()
            val trimmed = line.trim()
            val heading = HEADING.matchEntire(trimmed)
            when {
                TAB_LINE.matches(line) -> {
                    if (!inTab) { out.add("{sot}"); inTab = true }
                    out.add(line)
                }
                heading != null && Chord.parse(heading.groupValues[1]) == null -> {
                    endTab()
                    out.add("{c: ${heading.groupValues[1].trim()}}")
                }
                isChordLine(line) -> {
                    endTab()
                    val next = lines.getOrNull(i + 1)?.trimEnd()
                    val nextIsLyric = next != null && next.isNotBlank() && !isChordLine(next) &&
                        !TAB_LINE.matches(next) && !HEADING.matches(next.trim())
                    if (nextIsLyric) {
                        out.add(merge(line, next!!))
                        i++
                    } else {
                        out.add(merge(line, ""))
                    }
                }
                else -> {
                    if (trimmed.isNotEmpty()) endTab()
                    if (inTab) endTab()
                    out.add(escape(line))
                }
            }
            i++
        }
        endTab()
        return out.joinToString("\n")
    }

    /** Drops each chord into the lyric at the column where it stood above it. */
    private fun merge(chordLine: String, lyric: String): String {
        val chords = Regex("\\S+").findAll(chordLine).map { it.range.first to it.value }.toList()
        if (lyric.isEmpty()) return chords.joinToString(" ") { "[${it.second}]" }
        val text = StringBuilder(escape(lyric))
        for ((column, name) in chords.asReversed()) {
            while (text.length < column) text.append(' ')
            text.insert(column, "[$name]")
        }
        return text.toString()
    }

    /** Square brackets in plain lyrics would be read as chords. */
    private fun escape(line: String) = line.replace('[', '(').replace(']', ')')

    /** Splits "Artist - Title.txt" into its parts. Returns title to artist. */
    fun titleFromFileName(fileName: String): Pair<String, String?> {
        val base = fileName.substringBeforeLast('.').replace('_', ' ').trim()
        val parts = base.split(" - ", limit = 2)
        return if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) parts[1].trim() to parts[0].trim()
        else base.ifEmpty { "Untitled" } to null
    }
}
