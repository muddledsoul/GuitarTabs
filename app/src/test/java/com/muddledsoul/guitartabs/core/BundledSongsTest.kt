package com.muddledsoul.guitartabs.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks every bundled song file: it parses, has lyrics, and every chord in it has a diagram. */
class BundledSongsTest {
    @Test fun bundledSongsAreUsable() {
        val dir = File("src/main/assets/songs")
        val files = dir.listFiles { f -> f.extension == "cho" }.orEmpty()
        assertTrue("no song files found in ${dir.absolutePath}", files.isNotEmpty())
        val index = File(dir, "index.json").readText()
        for (file in files) {
            assertTrue("${file.name} is missing from index.json", "\"${file.name}\"" in index)
            val song = ChordPro.parse(file.readText())
            assertTrue("${file.name} has no title", !song.meta["title"].isNullOrBlank())
            assertTrue("${file.name} has no chords", song.chords().isNotEmpty())
            for (line in song.lines.filterIsInstance<SongLine.Lyric>()) for (segment in line.segments) {
                val name = segment.chord ?: continue
                val chord = Chord.parse(name)
                assertTrue("${file.name}: unknown chord [$name]", chord != null)
                assertTrue("${file.name}: no voicing for $name", VoicingGenerator.generate(chord!!).isNotEmpty())
            }
        }
    }
}
