# Guitar Tabs

An offline guitar tabs app for Android, in the style of a chords-over-lyrics tab site. Everything it shows is stored on the phone. It goes online only when you press Check for updates in Settings or Get lyrics on a song, and it uses the microphone only in the tuner.

## What it does

- Chords above lyrics in a fixed-width font, wrapped to the screen so each chord stays over its syllable
- Autoscroll with a speed from 1 to 20, and the screen stays on while it scrolls
- Transpose up and down, remembered per song
- Tap any chord to see a fretboard diagram with finger numbers, and step through other voicings
- Favorites
- Search, and browse by artist and genre
- Tab blocks (six-line tablature) scroll sideways instead of wrapping
- Tuner: listens through the microphone and covers standard, drop D, half and whole step down, double drop D, DADGAD, open G, D, E, A and C, and drop C
- My tuning: pick the tuning your guitar is in, and songs in that tuning sort to the top while chord diagrams show shapes for it
- Save a song from a web page: select its text, then copy and paste it in, or share it to the app
- Check for updates: a button in Settings looks at this repo's GitHub releases and installs a newer build. Nothing else in the app uses the network.
- Get lyrics: on a chords-only song, downloads the lyrics from LRCLIB when pressed, keeps them on the phone, and spreads the chords over the lines as an estimate
- Add songs: import your own text files (chords over lyrics, ChordPro or tabs) or a zip pack of them, with links to sites where chord sheets can be found. Imported songs are stored on the phone, not in the APK.

## Build it

**Android Studio:** open this folder, let Gradle sync, then Build > Build APK(s). The APK lands in `app/build/outputs/apk/debug/app-debug.apk`.

**Command line:** `./gradlew assembleDebug`

**GitHub:** every push runs the "Build APK" workflow, which uploads the debug APK as a downloadable artifact on the workflow run page.

Copy the APK to a phone and open it to install. Android will ask you to allow installs from that source.

## Add songs

Songs live in `app/src/main/assets/songs/`. Each song is a ChordPro text file, listed in `index.json`:

```json
{ "id": "amazing-grace", "title": "Amazing Grace", "artist": "John Newton",
  "genre": "Gospel", "key": "G", "capo": 0, "file": "amazing-grace.cho" }
```

A song file looks like this:

```
{title: Amazing Grace}
{key: G}

{c: Verse 1}
A[G]mazing [G7]grace, how [C]sweet the [G]sound

{sot}
e|--0--2--3--|
{eot}
```

Add `{tuning: Drop D}` (or `"tuning": "Drop D"` in `index.json`) for a song that is not in standard tuning. Names like `Open G` or string names like `D A D G A D` both work.

`[G]` puts a chord over the next syllable, `{c: ...}` is a section heading, and `{sot}` to `{eot}` wraps tablature.

The 16 songs in `songs/` are traditional or public domain and have full lyrics.

## Chords-only catalog

`app/src/main/assets/catalog/` holds tens of thousands of popular songs as chords per section with no lyrics, taken from the [Chordonomicon](https://huggingface.co/datasets/ailsntua/Chordonomicon) dataset (CC BY-NC 4.0, so non-commercial use only). `index.tsv` lists id, title, artist, genre and tags, and the `b<N>.txt` files hold the chords, 500 songs per file. `tools/build_catalog.py` writes these files from a list of picked songs and their titles.

## Chord diagrams

Voicings come from the chord library in `chords/` (648 chords, 8 voicings each, see `chords/README.md`). The app reads the copy at `app/src/main/assets/chords.json`, so after rebuilding the library, copy `chords/chords.json` over it. Alternate tunings work the same way: `chords/tunings/openG.json` is copied to `app/src/main/assets/tunings/open-g.json`. For a chord the library does not have, the app works out voicings itself (`core/Voicing.kt`).

The library includes shapes from chords-db by David Rubert (MIT). Its license is in `app/src/main/assets/licenses/` and shows under About in the app.

## Code layout

- `core/` chord parsing, transposing, voicing generation, ChordPro parsing and line layout. Plain Kotlin with unit tests in `app/src/test`.
- `data/Repository.kt` loads songs and chords from assets, and stores favorites and settings.
- `ui/` the Jetpack Compose screens.
