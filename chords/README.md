# Chord voicings library

`chords.json` is an offline chord-diagram library for standard-tuning guitar, meant to be
bundled in the Android app (copy it to `app/src/main/assets/chords.json`, and the `tunings/`
folder next to it).

Alternate tunings each get their own file in the same format under `tunings/`:

| id | tuning | file | where the shapes come from |
| --- | --- | --- | --- |
| standard | E A D G B E | `chords.json` | curated + generated |
| halfStepDown | Eb Ab Db Gb Bb Eb | `tunings/halfStepDown.json` | standard shapes, names moved down 1 semitone |
| wholeStepDown | D G C F A D | `tunings/wholeStepDown.json` | standard shapes, names moved down 2 |
| dropD | D A D G B E | `tunings/dropD.json` | generated |
| dropC | C G C F A D | `tunings/dropC.json` | Drop D shapes, names moved down 2 |
| dadgad | D A D G A D | `tunings/dadgad.json` | generated |
| openG | D G D G B D | `tunings/openG.json` | generated |
| openD | D A D F# A D | `tunings/openD.json` | generated |
| openE | E B E G# B E | `tunings/openE.json` | Open D shapes, names moved up 2 |
| openC | C G C G C E | `tunings/openC.json` | generated |

`chords.json` lists them all under `"tunings"` (also in `tunings/index.json`). Chord names in
every file are the **sounding** pitch: in half-step-down, the open "E shape" is filed under Eb.
In the open tunings and DADGAD a chord may have its open fifth ringing in the bass (open G's
`0 0 0 0 0 0` is G with a low D), since that is how those tunings are played. Each chord in an
alternate tuning lists its best-scoring shape first, then the rest low to high.

* 12 roots × 32 chord types = 384 chords, plus 264 major/minor slash chords (every bass note)
* 8 voicings per chord (5,128 total), spread from the nut up to fret 15
* fret positions, finger numbers and barres for every voicing
* 281 KB raw, about 44 KB gzipped (APK assets are compressed); all 10 tunings together are about 2.8 MB raw, roughly 430 KB in the APK

`android/ChordLibrary.kt` loads the file, parses chord names as they appear in tabs
(`Am7`, `C#m(maj7)`, `Dsus`, `Bø`, `G/B`, `E7(#9)`…), looks up voicings and transposes names.
It only needs `org.json`, which Android already includes.

## Where the voicings come from

1. **Curated:** [chords-db](https://github.com/tombatossals/chords-db) by David Rubert, MIT License
   (vendored in `third_party/chords-db/`). The build checks every curated shape note by note.
   - Shapes with wrong notes or missing chord tones are dropped (about 60).
   - Shapes whose low string should have been muted (for example Bm listed as `2 2 4 4 3 2`)
     are repaired by muting strings from the bass up until the root is lowest (171 repaired).
   - Remaining inversions (bass not the root, 113) are dropped, because a tab that says `C` means a C bass.
2. **Generated:** `tools/build_chords.py` searches every fret window for playable shapes
   (max 3-fret stretch, max 4 fingers, barre detection, at most one damped inner string for
   4-note chords, no open strings in high shapes except an open bass) and ranks them.
   It fills each chord up to 8 voicings, preferring new areas of the neck. These are marked `"s":"g"`.

The build plays every shipped shape back through the real string pitches of its tuning and
fails if any note is wrong. `build-report.txt` lists every curated shape that was dropped or repaired, and why.

## Format

```jsonc
{
  "format": 1,
  "tuning": {"id": "standard", "name": "Standard (E A D G B E)", "strings": ["E2","A2","D3","G3","B3","E4"]},
  "tunings": [{"id":"dropD","name":"Drop D (D A D G B E)","strings":[...],"file":"tunings/dropD.json"}, ...],  // chords.json only
  "roots": ["C","C#","D","Eb","E","F","F#","G","Ab","A","Bb","B"],
  "enharmonics": {"Db":"C#", "D#":"Eb", ...},        // map other spellings onto roots
  "types": [{"id":"m7","name":"minor 7th","intervals":[0,3,7,10],
             "aliases":["m7","min7","-7","mi7","minor7"]}, ...],
  "slashBaseTypes": ["", "m"],
  "chords": {
    "C": {
      "":    [ {"f":[-1,3,2,0,1,0], "g":[0,3,2,0,1,0]},
               {"f":[-1,3,5,5,5,3], "g":[0,1,2,3,4,1], "b":[[3,1,5]]}, ... ],
      "m7":  [ ... ],
      "/E":  [ ... ],      // C/E
      "m/Eb":[ ... ]       // Cm/Eb
    }, ...
  }
}
```

Per voicing (arrays are indexed by string, **0 = lowest (6th) string … 5 = highest (1st)**):

| key | meaning |
| --- | --- |
| `f` | absolute fret: `-1` muted, `0` open, `1+` fretted |
| `g` | finger: `0` none, `1` index, `2` middle, `3` ring, `4` pinky |
| `b` | optional barres: `[fret, fromString, toString]` |
| `s` | `"g"` if generated; absent if curated |

Order within a chord: curated shapes first (most common first), then generated ones low to high.
Use the first one as the default diagram.

Diagram window: if every fretted note is at fret 4 or below, draw from the nut; otherwise
start at the lowest fretted fret and label it (for example "5fr").

### Looking up a chord from a tab

1. Split off the root (`[A-G][#b]?`) and map it through `enharmonics`.
2. If the rest ends in `/<note>`, that is the bass.
3. Match the remaining suffix against the `aliases` of each type (also try without spaces and
   parentheses). The matching type's `id` is the key.
4. Look up `chords[root][id + "/" + bass]`, and fall back to `chords[root][id]` when a slash
   chord isn't bundled (only major and minor slash chords are).

`ChordLibrary.kt` does all of this.

## Chord types

major, m, 5, 6, m6, 69, m69, 7, maj7, m7, mmaj7, m7b5, dim, dim7, aug, aug7, 7b5,
sus2, sus4, 7sus4, 9sus4, add9, madd9, add11, 9, m9, maj9, 7b9, 7#9, 11, m11, 13.

## Rebuilding

```sh
python3 chords/tools/build_chords.py          # writes chords.json and build-report.txt
python3 chords/tools/preview.py C Am "D/F#" > /tmp/chords.html   # draw diagrams to check by eye
python3 chords/tools/preview.py --tuning openG G C D > /tmp/openg.html
```

Tunables (voicings per chord, highest fret, max stretch) are constants at the top of the script.

## Licensing

The curated voicings are © David Rubert under the MIT License; keep
`third_party/chords-db/LICENSE` with the app (an "Open source licenses" screen is enough).
Chord shapes themselves are musical facts, and the generated voicings carry no third-party terms.
