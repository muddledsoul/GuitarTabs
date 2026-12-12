package com.muddledsoul.guitartabs.core

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A guitar tuning as MIDI note numbers from the lowest string to the highest. */
data class Tuning(val id: String, val shortName: String, val notes: List<Int>, val aliases: List<String> = emptyList()) {
    /** String names from low to high, for example "D A D G B E". */
    val letters: String get() = notes.joinToString(" ") { Notes.NAMES[it % 12] }

    val name: String get() = "$shortName ($letters)"

    /** Pitch class of each open string, low to high. */
    val pitchClasses: List<Int> get() = notes.map { it % 12 }

    val isStandard: Boolean get() = id == "standard"

    companion object {
        val ALL = listOf(
            Tuning("standard", "Standard", listOf(40, 45, 50, 55, 59, 64), listOf("standard tuning", "e standard")),
            Tuning("drop-d", "Drop D", listOf(38, 45, 50, 55, 59, 64), listOf("dropped d")),
            Tuning("half-step-down", "Half step down", listOf(39, 44, 49, 54, 58, 63), listOf("eb standard", "e flat", "eb", "half step", "1/2 step down", "d# standard")),
            Tuning("whole-step-down", "Whole step down", listOf(38, 43, 48, 53, 57, 62), listOf("d standard", "full step down", "whole step", "1 step down")),
            Tuning("double-drop-d", "Double drop D", listOf(38, 45, 50, 55, 59, 62), listOf("double dropped d")),
            Tuning("dadgad", "DADGAD", listOf(38, 45, 50, 55, 57, 62), listOf("celtic")),
            Tuning("open-g", "Open G", listOf(38, 43, 50, 55, 59, 62), listOf("spanish tuning")),
            Tuning("open-d", "Open D", listOf(38, 45, 50, 54, 57, 62), listOf("vestapol")),
            Tuning("open-e", "Open E", listOf(40, 47, 52, 56, 59, 64)),
            Tuning("open-a", "Open A", listOf(40, 45, 52, 57, 61, 64)),
            Tuning("open-c", "Open C", listOf(36, 43, 48, 55, 60, 64)),
            Tuning("drop-c", "Drop C", listOf(36, 43, 48, 53, 57, 62), listOf("dropped c")),
        )
        val STANDARD = ALL[0]

        fun byId(id: String?): Tuning = ALL.firstOrNull { it.id == id } ?: STANDARD

        /**
         * Works out the tuning from text in a song, such as "Drop D", "Open G", "Eb" or "D A D G A D".
         * Blank or unrecognised text counts as standard.
         */
        fun find(text: String?): Tuning {
            val clean = text.orEmpty().trim().lowercase().replace('♭', 'b').replace('♯', '#')
            if (clean.isEmpty()) return STANDARD
            ALL.firstOrNull { clean == it.id || clean == it.shortName.lowercase() || clean in it.aliases }?.let { return it }
            // Spelled out as string names: "DADGBE", "D A D G B E", "D-A-D-G-B-E".
            val parts = clean.split(Regex("[^a-g#b]+")).filter { it.isNotEmpty() }
            val compact = parts.joinToString("")
            val spelled = when {
                parts.size == 6 && parts.all { it.matches(Regex("[a-g][#b]?")) } -> parts
                compact.length == 6 && parts.size == 1 -> compact.map { it.toString() } // "dadgbe": b is a note, not a flat
                else -> Regex("[a-g][#b]?").findAll(compact).map { it.value }.toList()
            }
            if (spelled.size == 6) {
                val classes = spelled.map { Notes.pitchClass(it.replaceFirstChar { c -> c.uppercaseChar() }) }
                ALL.firstOrNull { it.pitchClasses == classes }?.let { return it }
            }
            return ALL.filter { !it.isStandard }.firstOrNull { t ->
                clean.contains(t.shortName.lowercase()) || t.aliases.any { clean.contains(it) && it.length > 2 }
            } ?: STANDARD
        }
    }
}

object Pitch {
    fun frequency(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    /** Note name with octave, for example "E2". */
    fun name(midi: Int): String = Notes.NAMES[((midi % 12) + 12) % 12] + (midi / 12 - 1)

    /** How far [frequency] is from the note, in cents. Negative means flat. */
    fun cents(frequency: Double, midi: Int): Double = 1200.0 * ln(frequency / frequency(midi)) / ln(2.0)

    fun nearestMidi(frequency: Double): Int = (69 + 12 * ln(frequency / 440.0) / ln(2.0)).roundToInt()

    /** Index of the string in [tuning] closest to [frequency]. */
    fun nearestString(frequency: Double, tuning: Tuning): Int =
        tuning.notes.indices.minBy { abs(cents(frequency, tuning.notes[it])) }
}

/** Finds the pitch of a plucked string with the YIN method. Works from about 55 Hz to 500 Hz. */
object PitchDetector {
    private const val MIN_FREQUENCY = 55.0
    private const val MAX_FREQUENCY = 500.0
    private const val THRESHOLD = 0.15f
    private const val SILENCE = 0.01f

    /** Returns the frequency in Hz, or null when the sound is too quiet or has no clear pitch. */
    fun detect(samples: FloatArray, sampleRate: Int): Double? {
        val maxLag = (sampleRate / MIN_FREQUENCY).toInt()
        val minLag = (sampleRate / MAX_FREQUENCY).toInt()
        val window = samples.size - maxLag - 1
        if (window < maxLag) return null

        var energy = 0.0
        for (i in 0 until window) energy += samples[i] * samples[i]
        if (sqrt(energy / window) < SILENCE) return null

        // Difference function, then the cumulative mean normalised version of it.
        val normalised = FloatArray(maxLag + 1)
        normalised[0] = 1f
        var running = 0.0
        for (lag in 1..maxLag) {
            var sum = 0.0
            for (i in 0 until window) {
                val d = samples[i] - samples[i + lag]
                sum += d * d
            }
            running += sum
            normalised[lag] = if (running == 0.0) 1f else (sum * lag / running).toFloat()
        }

        var lag = minLag
        while (lag < maxLag) {
            if (normalised[lag] < THRESHOLD) {
                while (lag + 1 < maxLag && normalised[lag + 1] < normalised[lag]) lag++
                break
            }
            lag++
        }
        if (lag >= maxLag) return null

        // Parabolic interpolation around the dip for accuracy finer than one sample.
        val a = normalised[lag - 1]
        val b = normalised[lag]
        val c = normalised[lag + 1]
        val denominator = a - 2 * b + c
        val shift = if (denominator == 0f) 0f else 0.5f * (a - c) / denominator
        return sampleRate / (lag + shift).toDouble()
    }
}
