// Drop-in loader + lookup for chords.json (see chords/README.md).
// Uses only org.json, which ships with Android. Change the package to suit the app.
package com.guitartabs.chords

import org.json.JSONObject

/** One way to play a chord. Strings are indexed 0 = low E (6th) .. 5 = high e (1st). */
data class Voicing(
    /** Absolute fret per string: -1 muted, 0 open, 1+ fretted. */
    val frets: IntArray,
    /** Finger per string: 0 none, 1 index, 2 middle, 3 ring, 4 pinky. */
    val fingers: IntArray,
    val barres: List<Barre>,
    /** true when the shape was generated rather than taken from the curated set. */
    val generated: Boolean,
) {
    /** First fret to draw in a 4- or 5-fret diagram window (1 means show the nut). */
    val baseFret: Int
        get() {
            val fretted = frets.filter { it > 0 }
            if (fretted.isEmpty() || fretted.max() <= 4) return 1
            return fretted.min()
        }
}

/** A tuning listed in chords.json; [file] is the asset path relative to chords.json. */
data class TuningInfo(val id: String, val name: String, val strings: List<String>, val file: String)

data class Barre(val fret: Int, val fromString: Int, val toString: Int)

/** A parsed chord name such as "C#m7/G#". [suffix] is the canonical type id ("" = major). */
data class ChordName(val root: String, val suffix: String, val bass: String?) {
    override fun toString() = root + suffix + (bass?.let { "/$it" } ?: "")
}

/**
 * One tuning's chord library. Load `chords.json` for standard tuning, or the file named in
 * [tunings] (e.g. `tunings/openG.json`) for another tuning. Every file has the same format.
 */
class ChordLibrary(json: String) {
    /** Tuning of this file, e.g. "openG". */
    val tuningId: String
    val tuningName: String
    /** String pitches low to high, e.g. ["D2","G2","D3","G3","B3","D4"]. */
    val tuningStrings: List<String>
    /** All bundled tunings (listed in chords.json only; empty in the per-tuning files). */
    val tunings: List<TuningInfo>
    private val roots: List<String>
    private val enharmonics: Map<String, String>
    private val aliasToType: Map<String, String>
    private val typeNames: Map<String, String>
    private val slashBaseTypes: Set<String>
    private val chords: JSONObject

    init {
        val o = JSONObject(json)
        val tu = o.getJSONObject("tuning")
        tuningId = tu.optString("id", "standard")
        tuningName = tu.getString("name")
        val ts = tu.getJSONArray("strings")
        tuningStrings = List(ts.length()) { ts.getString(it) }
        val idx = o.optJSONArray("tunings")
        tunings = if (idx == null) emptyList() else List(idx.length()) {
            val t = idx.getJSONObject(it)
            val st = t.getJSONArray("strings")
            TuningInfo(t.getString("id"), t.getString("name"), List(st.length()) { i -> st.getString(i) }, t.getString("file"))
        }
        val r = o.getJSONArray("roots")
        roots = List(r.length()) { r.getString(it) }
        val e = o.getJSONObject("enharmonics")
        enharmonics = e.keys().asSequence().associateWith { e.getString(it) }
        val aliases = HashMap<String, String>()
        val names = HashMap<String, String>()
        val types = o.getJSONArray("types")
        for (i in 0 until types.length()) {
            val t = types.getJSONObject(i)
            val id = t.getString("id")
            names[id] = t.getString("name")
            val a = t.getJSONArray("aliases")
            for (j in 0 until a.length()) aliases.putIfAbsent(a.getString(j), id)
        }
        aliasToType = aliases
        typeNames = names
        val s = o.getJSONArray("slashBaseTypes")
        slashBaseTypes = (0 until s.length()).map { s.getString(it) }.toSet()
        chords = o.getJSONObject("chords")
    }

    fun typeName(suffix: String): String? = typeNames[suffix]

    /** Canonical root spelling ("Db" -> "C#"), or null if not a note name. */
    fun normalizeNote(n: String): String? {
        val note = n.replaceFirstChar { it.uppercaseChar() }.replace('♯', '#').replace('♭', 'b')
        val c = enharmonics[note] ?: note
        return if (c in roots) c else null
    }

    /**
     * Parse a chord name as written in a tab ("Am7", "C#m(maj7)", "Dsus", "G/B", "Bb7(#9)").
     * Returns null when the root or suffix is not recognised.
     */
    fun parse(name: String): ChordName? {
        val m = NAME.matchEntire(name.trim()) ?: return null
        val root = normalizeNote(m.groupValues[1]) ?: return null
        var rawSuffix = m.groupValues[2]
        var bass: String? = null
        val slash = rawSuffix.lastIndexOf('/')
        if (slash >= 0) {
            val b = normalizeNote(rawSuffix.substring(slash + 1))
            if (b != null) {
                bass = b
                rawSuffix = rawSuffix.substring(0, slash)
            }
        }
        val suffix = matchSuffix(rawSuffix) ?: return null
        return ChordName(root, suffix, if (bass == root) null else bass)
    }

    private fun matchSuffix(raw: String): String? {
        aliasToType[raw]?.let { return it }
        // Tolerate spacing and stray parentheses: "m (add9)", "7(b9)", "maj7 "
        val squashed = raw.replace(" ", "")
        aliasToType[squashed]?.let { return it }
        aliasToType[squashed.replace("(", "").replace(")", "")]?.let { return it }
        // Case-insensitive last resort, but keep "M"/"m" distinct (major vs minor).
        if (!squashed.startsWith("M") && !squashed.startsWith("m")) {
            aliasToType.entries.firstOrNull { it.key.equals(squashed, ignoreCase = true) }?.let { return it.value }
        }
        return null
    }

    /**
     * Voicings for a chord name. Slash chords fall back to the plain chord when the
     * library has no shape for that bass (only major/minor slash chords are bundled).
     */
    fun voicings(name: String): List<Voicing> = parse(name)?.let { voicings(it) } ?: emptyList()

    fun voicings(c: ChordName): List<Voicing> {
        val byRoot = chords.optJSONObject(c.root) ?: return emptyList()
        val key = c.suffix + (c.bass?.let { "/$it" } ?: "")
        val arr = byRoot.optJSONArray(key) ?: byRoot.optJSONArray(c.suffix) ?: return emptyList()
        return List(arr.length()) { i ->
            val v = arr.getJSONObject(i)
            val f = v.getJSONArray("f")
            val g = v.getJSONArray("g")
            val b = v.optJSONArray("b")
            Voicing(
                frets = IntArray(6) { f.getInt(it) },
                fingers = IntArray(6) { g.getInt(it) },
                barres = if (b == null) emptyList() else List(b.length()) {
                    val x = b.getJSONArray(it)
                    Barre(x.getInt(0), x.getInt(1), x.getInt(2))
                },
                generated = v.optString("s") == "g",
            )
        }
    }

    /** Transpose a parsed chord by [semitones] (any sign). Uses the library's spellings. */
    fun transpose(c: ChordName, semitones: Int): ChordName {
        fun shift(n: String) = roots[Math.floorMod(roots.indexOf(n) + semitones, 12)]
        return ChordName(shift(c.root), c.suffix, c.bass?.let(::shift))
    }

    companion object {
        private val NAME = Regex("""^([A-Ga-g][#b♯♭]?)(.*)$""")
    }
}
