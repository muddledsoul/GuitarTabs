package com.muddledsoul.guitartabs.core

/** Pure Kotlin chord maths: parsing, transposing and chord tones. No Android imports in this package. */
object Notes {
    /** Spelling used after transposing: the names guitarists most often see. */
    val NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val LETTERS = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)

    fun pitchClass(name: String): Int? {
        if (name.isEmpty()) return null
        var pc = LETTERS[name[0]] ?: return null
        when (name.drop(1)) {
            "" -> {}
            "#" -> pc += 1
            "b" -> pc -= 1
            else -> return null
        }
        return ((pc % 12) + 12) % 12
    }
}

data class Chord(val root: Int, val suffix: String, val bass: Int?, val original: String) {

    /** Root plus suffix with a standard root spelling, used as the lookup key for the chord library. */
    val canonicalName: String
        get() = Notes.NAMES[root] + suffix + (bass?.let { "/" + Notes.NAMES[it] } ?: "")

    fun transposed(semitones: Int): Chord {
        val s = ((semitones % 12) + 12) % 12
        if (s == 0) return this
        val c = Chord((root + s) % 12, suffix, bass?.let { (it + s) % 12 }, "")
        return c.copy(original = c.canonicalName)
    }

    /** Pitch classes of the chord tones, root first. Null when the suffix is not recognised. */
    fun tones(): List<Int>? = INTERVALS[normalise(suffix)]?.map { (root + it) % 12 }

    companion object {
        private val PATTERN = Regex("^([A-G][#b]?)(.*?)(?:/([A-G][#b]?))?$")

        /** Extra chord suffixes the bundled chord library knows, for example "69" or "ø". */
        @Volatile var extraSuffixes: Set<String> = emptySet()

        fun parse(name: String): Chord? {
            val m = PATTERN.matchEntire(name.trim()) ?: return null
            val root = Notes.pitchClass(m.groupValues[1]) ?: return null
            val suffix = m.groupValues[2]
            if (!INTERVALS.containsKey(normalise(suffix)) && suffix !in extraSuffixes && normalise(suffix) !in extraSuffixes) return null
            val bass = m.groupValues[3].takeIf { it.isNotEmpty() }?.let { Notes.pitchClass(it) }
            return Chord(root, suffix, bass, name.trim())
        }

        /** Transposes a chord name. Anything that is not a chord (for example "N.C.") is returned unchanged. */
        fun transposeName(name: String, semitones: Int): String {
            if (semitones % 12 == 0) return name
            return parse(name)?.transposed(semitones)?.original ?: name
        }

        fun normalise(suffix: String): String =
            suffix.replace("(", "").replace(")", "").replace(" ", "")

        private val INTERVALS: Map<String, List<Int>> = buildMap {
            fun add(tones: List<Int>, vararg names: String) = names.forEach { put(it, tones) }
            add(listOf(0, 4, 7), "", "maj", "M")
            add(listOf(0, 3, 7), "m", "min", "-")
            add(listOf(0, 7), "5")
            add(listOf(0, 4, 7, 10), "7", "dom7")
            add(listOf(0, 4, 7, 11), "maj7", "M7", "Maj7")
            add(listOf(0, 3, 7, 10), "m7", "min7", "-7")
            add(listOf(0, 3, 7, 11), "mmaj7", "mM7", "mMaj7")
            add(listOf(0, 4, 7, 9), "6")
            add(listOf(0, 3, 7, 9), "m6")
            add(listOf(0, 2, 7), "sus2")
            add(listOf(0, 5, 7), "sus4", "sus")
            add(listOf(0, 5, 7, 10), "7sus4", "7sus")
            add(listOf(0, 3, 6), "dim")
            add(listOf(0, 3, 6, 9), "dim7")
            add(listOf(0, 3, 6, 10), "m7b5")
            add(listOf(0, 4, 8), "aug", "+")
            add(listOf(0, 4, 8, 10), "7#5", "aug7", "+7")
            add(listOf(0, 4, 6, 10), "7b5")
            add(listOf(0, 4, 7, 2), "add9", "add2")
            add(listOf(0, 3, 7, 2), "madd9", "madd2")
            add(listOf(0, 4, 5, 7), "add4", "add11")
            add(listOf(0, 4, 7, 10, 2), "9")
            add(listOf(0, 4, 7, 11, 2), "maj9", "M9")
            add(listOf(0, 3, 7, 10, 2), "m9")
            add(listOf(0, 4, 7, 10, 1), "7b9")
            add(listOf(0, 4, 7, 10, 3), "7#9")
            add(listOf(0, 7, 10, 2, 5), "11")
            add(listOf(0, 3, 7, 10, 5), "m11")
            add(listOf(0, 4, 7, 10, 9), "13")
        }
    }
}
