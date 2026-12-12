package com.muddledsoul.guitartabs.core

/**
 * One way to finger a chord. Lists run from the low E string to the high E string.
 * frets: -1 muted, 0 open, otherwise the fret number. fingers: 0 none, 1 to 4.
 */
data class Voicing(val frets: List<Int>, val fingers: List<Int>, val barres: List<Barre> = emptyList()) {
    val lowestFret: Int get() = frets.filter { it > 0 }.minOrNull() ?: 0
    val highestFret: Int get() = frets.maxOrNull() ?: 0

    /** First fret shown in the diagram. 1 means the diagram starts at the nut. */
    val baseFret: Int get() = if (highestFret <= 4) 1 else lowestFret
}

/** A finger laid across several strings, from string index [from] to [to] (0 is the low E). */
data class Barre(val fret: Int, val from: Int, val to: Int)

/**
 * Works out playable voicings for any chord in standard tuning, as a fallback
 * for chords the bundled chord library has no entry for.
 */
object VoicingGenerator {
    private val STANDARD = listOf(4, 9, 2, 7, 11, 4) // E A D G B E as pitch classes
    private const val SPAN = 3
    private const val MAX_RESULTS = 12

    /** [open] is the pitch class of each open string, low to high, so any tuning works. */
    fun generate(chord: Chord, open: List<Int> = STANDARD): List<Voicing> {
        val OPEN = open
        val tones = chord.tones() ?: return emptyList()
        val bass = chord.bass ?: chord.root
        val allowed = (tones + bass).toSet()
        val fifth = (chord.root + 7) % 12
        // The fifth is the note players drop first in bigger chords.
        val required = if (tones.size >= 4) tones.filter { it != fifth }.toSet() else tones.toSet()
        val minStrings = if (tones.size <= 2) 3 else 4

        val scored = HashMap<List<Int>, Pair<Voicing, Double>>()
        for (start in 1..12) {
            val options = OPEN.map { note ->
                val list = mutableListOf(-1)
                if (start <= 2 && note in allowed) list.add(0)
                for (f in start..start + SPAN) if ((note + f) % 12 in allowed) list.add(f)
                list
            }
            val frets = IntArray(6)
            fun walk(string: Int) {
                if (string == 6) {
                    val candidate = frets.toList()
                    if (candidate in scored) return
                    val result = evaluate(candidate, OPEN, bass, required, tones.toSet(), minStrings) ?: return
                    scored[candidate] = result
                    return
                }
                for (f in options[string]) {
                    frets[string] = f
                    walk(string + 1)
                }
            }
            walk(0)
        }
        // Keep a spread of neck positions instead of many near copies of one shape.
        val perPosition = HashMap<Int, Int>()
        return scored.values.sortedBy { it.second }
            .filter { (voicing, _) ->
                val count = perPosition.getOrDefault(voicing.lowestFret, 0)
                perPosition[voicing.lowestFret] = count + 1
                count < 2
            }
            .take(MAX_RESULTS).map { it.first }
    }

    private fun evaluate(
        frets: List<Int>, OPEN: List<Int>, bass: Int, required: Set<Int>, tones: Set<Int>, minStrings: Int
    ): Pair<Voicing, Double>? {
        val first = frets.indexOfFirst { it >= 0 }
        val last = frets.indexOfLast { it >= 0 }
        if (first < 0) return null
        val played = last - first + 1
        if (played < minStrings) return null
        if ((first..last).any { frets[it] < 0 }) return null // no muted string inside the shape
        val power = tones.size <= 2
        if (!power && last < 4) return null // shapes that stop below the B string sound muddy
        if ((OPEN[first] + frets[first]) % 12 != bass) return null
        val sounding = (first..last).map { (OPEN[it] + frets[it]) % 12 }.toSet()
        if (!sounding.containsAll(required)) return null

        val fretted = (first..last).filter { frets[it] > 0 }
        val low = fretted.minOfOrNull { frets[it] } ?: 0
        val high = fretted.maxOfOrNull { frets[it] } ?: 0
        if (high - low > SPAN) return null

        val fingers = IntArray(6)
        var barre: Barre? = null
        if (fretted.size <= 4) {
            fretted.sortedWith(compareBy({ frets[it] }, { it })).forEachIndexed { i, s -> fingers[s] = i + 1 }
        } else {
            val barreStart = fretted.first { frets[it] == low }
            if ((barreStart..last).any { frets[it] < low }) return null
            val others = fretted.filter { frets[it] > low }
            if (others.size > 3) return null
            if (others.any { it < barreStart }) return null
            barre = Barre(low, barreStart, last)
            fretted.filter { frets[it] == low }.forEach { fingers[it] = 1 }
            others.sortedWith(compareBy({ frets[it] }, { it })).forEachIndexed { i, s -> fingers[s] = i + 2 }
        }

        var score = high.toDouble()
        if (power) {
            score += played // power chords are best on two or three strings
        } else {
            score += (6 - played) * 2
            if (last < 5) score += 3
        }
        if (high >= 4 && (first..last).any { frets[it] == 0 }) score += 2 // open strings far from the hand
        if (!sounding.containsAll(tones)) score += 3
        if (barre != null) score += 1
        score += fretted.size * 0.1 // fewer fingers wins a tie
        return Voicing(frets, fingers.toList(), listOfNotNull(barre)) to score
    }
}
