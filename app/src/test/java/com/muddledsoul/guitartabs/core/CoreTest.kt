package com.muddledsoul.guitartabs.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    private fun shapes(name: String) =
        VoicingGenerator.generate(Chord.parse(name)!!).map { v -> v.frets.joinToString("") { if (it < 0) "x" else it.toString(36) } }

    @Test fun parsesChords() {
        assertEquals(1, Chord.parse("C#m7")!!.root)
        assertEquals(6, Chord.parse("D/F#")!!.bass)
        assertNull(Chord.parse("N.C."))
        assertNull(Chord.parse("Verse"))
    }

    @Test fun transposes() {
        assertEquals("A", Chord.transposeName("G", 2))
        assertEquals("Bbm7", Chord.transposeName("Am7", 1))
        assertEquals("E/Ab", Chord.transposeName("D/F#", 2))
        assertEquals("F", Chord.transposeName("G", -2))
        assertEquals("N.C.", Chord.transposeName("N.C.", 3))
        assertEquals("C#m", Chord.transposeName("C#m", 12))
    }

    @Test fun commonOpenShapesComeFirst() {
        assertEquals("x32010", shapes("C").first())
        assertEquals("022100", shapes("E").first())
        assertEquals("x02210", shapes("Am").first())
        assertEquals("xx0232", shapes("D").first())
        assertEquals("133211", shapes("F").first())
        assertTrue("320003" in shapes("G").take(3))
        assertTrue("x21202" in shapes("B7"))
        assertTrue("x24432" in shapes("Bm"))
        assertTrue("200232" in shapes("D/F#"))
    }

    @Test fun everySupportedChordHasVoicings() {
        val suffixes = listOf("", "m", "7", "maj7", "m7", "sus2", "sus4", "dim", "aug", "6", "m6", "9", "add9", "5", "m7b5", "dim7", "7sus4", "13", "11")
        for (root in Notes.NAMES) for (s in suffixes) {
            val v = VoicingGenerator.generate(Chord.parse(root + s)!!)
            assertTrue("$root$s has ${v.size}", v.size >= 2)
            v.forEach { assertTrue(it.fingers.max() <= 4) }
        }
    }

    @Test fun libraryCanAddSuffixes() {
        assertNull(Chord.parse("C69"))
        Chord.extraSuffixes = setOf("69", "6/9")
        try {
            assertEquals("D69", Chord.transposeName("C69", 2))
            assertEquals("D6/9", Chord.transposeName("C6/9", 2))
            assertEquals(4, Chord.parse("C6/9/E")!!.bass)
            assertNull(Chord.parse("Chorus"))
        } finally {
            Chord.extraSuffixes = emptySet()
        }
    }

    @Test fun barreGetsFingerOne() {
        val f = VoicingGenerator.generate(Chord.parse("F")!!).first()
        assertEquals(listOf(Barre(1, 0, 5)), f.barres)
        assertEquals(listOf(1, 3, 4, 2, 1, 1), f.fingers)
    }

    @Test fun parsesChordPro() {
        val song = ChordPro.parse("{title: Test}\n{c: Verse 1}\n[G]Hello [N.C.]there [D7]world\n\n{sot}\ne|--0--|\n{eot}\nplain")
        assertEquals("Test", song.meta["title"])
        assertEquals(SongLine.Section("Verse 1"), song.lines[0])
        val lyric = song.lines[1] as SongLine.Lyric
        assertEquals(listOf(Segment("G", "Hello "), Segment("N.C.", "there "), Segment("D7", "world")), lyric.segments)
        assertEquals(SongLine.Tab("e|--0--|"), song.lines[3])
        assertEquals(listOf("G", "D7"), song.chords())
    }

    @Test fun laysOutAndWraps() {
        val segs = (ChordPro.parse("[G]Amazing [G7]grace, how [C]sweet the [G]sound that saved a wretch like me").lines[0] as SongLine.Lyric).segments
        val one = ChordLayout.layout(segs, 100)
        assertEquals(1, one.size)
        assertEquals(listOf(0, 8, 19, 29), one[0].chords.map { it.column })
        val rows = ChordLayout.layout(segs, 24)
        assertTrue(rows.size >= 3)
        rows.forEach { r ->
            assertTrue(r.lyric.length <= 24)
            r.chords.forEach { assertTrue(it.column >= 0 && it.column + it.name.length <= 24) }
        }
        assertEquals("Amazing grace, how sweet the sound that saved a wretch like me", rows.joinToString(" ") { it.lyric.trim() })
        // chords stay above their syllable
        val c = rows.first { row -> row.chords.any { it.name == "C" } }
        assertTrue(c.lyric.substring(c.chords.first { it.name == "C" }.column).startsWith("sweet"))
        // crowded chords never overlap
        val crowded = ChordLayout.layout(listOf(Segment("Gmaj7", ""), Segment("Am7", ""), Segment("D", "x")), 40)[0]
        assertEquals(listOf(0, 6, 10), crowded.chords.map { it.column })
        assertNotNull(crowded)
    }
}

class TabImportTest {
    @Test fun convertsChordsOverLyrics() {
        val text = "[Intro]\nG  D  Em  C\n\n[Verse 1]\nG            D\nHello there, world\n   Em\nA day [live]\n\ne|--0--2--3--|\nB|--1--3--0--|\n\nplain line\nAm"
        val out = TabImport.toChordPro(text).lines()
        assertEquals(
            listOf(
                "{c: Intro}", "[G] [D] [Em] [C]", "", "{c: Verse 1}", "[G]Hello there, [D]world", "A d[Em]ay (live)", "",
                "{sot}", "e|--0--2--3--|", "B|--1--3--0--|", "{eot}", "", "plain line", "[Am]",
            ),
            out,
        )
        val song = ChordPro.parse(out.joinToString("\n"))
        assertEquals(listOf("G", "D", "Em", "C", "Am"), song.chords())
    }

    @Test fun leavesChordProAlone() {
        val a = "{title: X}\n[G]Hello"
        assertEquals(a, TabImport.toChordPro(a))
        val b = "A[G]mazing [C]grace\nhow [D]sweet the sound"
        assertEquals(b, TabImport.toChordPro(b))
    }

    @Test fun padsShortLyrics() {
        assertEquals("[C]Hi   [G]", TabImport.toChordPro("C    G\nHi"))
    }

    @Test fun fileNames() {
        assertEquals("Song Two" to "Some Band", TabImport.titleFromFileName("Some Band - Song Two.txt"))
        assertEquals("my song" to null, TabImport.titleFromFileName("my_song.cho"))
    }
}

class TunerTest {
    private fun pluck(frequency: Double, rate: Int = 44100, size: Int = 4096) = FloatArray(size) { i ->
        val t = i.toDouble() / rate
        // A string has strong overtones, sometimes stronger than the fundamental.
        (0.3 * Math.sin(2 * Math.PI * frequency * t) + 0.4 * Math.sin(2 * Math.PI * 2 * frequency * t + 0.5) +
            0.2 * Math.sin(2 * Math.PI * 3 * frequency * t + 1.1)).toFloat() * 0.5f
    }

    @Test fun detectsEveryStringOfEveryTuning() {
        for (tuning in Tuning.ALL) for (note in tuning.notes) for (offset in listOf(-30.0, 0.0, 20.0)) {
            val target = Pitch.frequency(note) * Math.pow(2.0, offset / 1200)
            val found = PitchDetector.detect(pluck(target), 44100)
            assertNotNull("${tuning.name} ${Pitch.name(note)}", found)
            assertEquals("${tuning.name} ${Pitch.name(note)}", offset, Pitch.cents(found!!, note), 2.0)
        }
    }

    @Test fun ignoresSilenceAndNoise() {
        assertNull(PitchDetector.detect(FloatArray(4096), 44100))
        val random = java.util.Random(1)
        assertNull(PitchDetector.detect(FloatArray(4096) { (random.nextFloat() - 0.5f) * 0.2f }, 44100))
    }

    @Test fun findsTuningsFromText() {
        assertEquals("standard", Tuning.find(null).id)
        assertEquals("standard", Tuning.find("Standard").id)
        assertEquals("standard", Tuning.find("E A D G B E").id)
        assertEquals("drop-d", Tuning.find("Drop D").id)
        assertEquals("drop-d", Tuning.find("DADGBE").id)
        assertEquals("dadgad", Tuning.find("D A D G A D").id)
        assertEquals("open-g", Tuning.find("Open G tuning").id)
        assertEquals("open-g", Tuning.find("D-G-D-G-B-D").id)
        assertEquals("half-step-down", Tuning.find("Eb Ab Db Gb Bb Eb").id)
        assertEquals("half-step-down", Tuning.find("Half step down").id)
        assertEquals("double-drop-d", Tuning.find("Double Drop D").id)
        assertEquals("D G D G B D", Tuning.byId("open-g").letters)
    }

    @Test fun voicingsFollowTheTuning() {
        fun shapes(name: String, tuning: String) = VoicingGenerator.generate(Chord.parse(name)!!, Tuning.byId(tuning).pitchClasses)
            .map { v -> v.frets.joinToString("") { if (it < 0) "x" else it.toString(36) } }
        assertEquals("x00000", shapes("G", "open-g").first()) // the low string is a D, so the root starts on the next one
        assertTrue("x55555" in shapes("C", "open-g"))
        assertEquals("000000", shapes("D", "open-d").first())
        assertTrue("000232" in shapes("D", "drop-d"))
        // Every tuning can play the everyday chords, and every note in a shape belongs to the chord.
        for (tuning in Tuning.ALL) for (name in listOf("C", "G", "D", "A", "E", "F", "Am", "Em", "Dm", "Bm", "G7", "D7", "A7", "E7", "B7", "C7")) {
            val chord = Chord.parse(name)!!
            val found = VoicingGenerator.generate(chord, tuning.pitchClasses)
            assertTrue("$name in ${tuning.name}", found.isNotEmpty())
            for (v in found) v.frets.forEachIndexed { s, f ->
                if (f >= 0) assertTrue("$name ${tuning.id} ${v.frets}", (tuning.pitchClasses[s] + f) % 12 in chord.tones()!!)
            }
        }
    }

    @Test fun namesAndStrings() {
        assertEquals("E2", Pitch.name(40))
        assertEquals("A4", Pitch.name(69))
        assertEquals(82.41, Pitch.frequency(40), 0.01)
        assertEquals(1, Pitch.nearestString(112.0, Tuning.ALL[0]))
        assertEquals(6, Tuning.ALL.minOf { it.notes.size })
    }
}

class CatalogFormatTest {
    @Test fun expandsACatalogLine() {
        val song = ChordPro.parse(CatalogFormat.toChordPro("Intro|C G;Verse 1|F C E7 Am Dm;|G", "T", "A"))
        assertEquals("T", song.meta["title"])
        assertEquals(listOf("C", "G", "F", "E7", "Am", "Dm"), song.chords())
        assertEquals(SongLine.Section("Intro"), song.lines[0])
        val verse = song.lines.filterIsInstance<SongLine.Lyric>()[1]
        val row = ChordLayout.layout(verse.segments, 40).single()
        assertEquals(listOf(0, 6, 12, 18), row.chords.map { it.column })
    }

    @Test fun laysLyricsUnderChords() {
        val text = CatalogFormat.withLyrics(
            "Intro|C G;Verse 1|F C G Am;Chorus 1|F G",
            "one two three four\nfive six seven eight\n\nla la la\n\nlast verse [x]",
            "T", "A",
        )
        val lines = text.lines()
        assertTrue("[F]one two [C]three four" in lines)
        assertTrue("[G]five six [Am]seven eight" in lines)
        assertTrue("[F]la [G]la la" in lines)
        assertTrue("[F]last [C]verse [G](x)" in lines) // extra verse reuses the first sung section
        val song = ChordPro.parse(text)
        assertEquals(listOf("C", "G", "F", "Am"), song.chords())
        assertEquals(SongLine.Section("Chord placement is estimated"), song.lines[0])
        // No lyrics, or nothing sung: falls back to the plain chord chart.
        assertEquals(CatalogFormat.toChordPro("Intro|C G", "T", "A"), CatalogFormat.withLyrics("Intro|C G", "words", "T", "A"))
    }
}
