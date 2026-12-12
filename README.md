# Guitar Tabs

An offline guitar tabs app for Android, in the style of a chords-over-lyrics tab site. Everything it shows is bundled in the APK, so it needs no network and asks for no permissions.

## What it does

- Chords above lyrics in a fixed-width font, wrapped to the screen so each chord stays over its syllable
- Autoscroll with a speed from 1 to 20, and the screen stays on while it scrolls
- Transpose up and down, remembered per song
- Tap any chord to see a fretboard diagram with finger numbers, and step through other voicings
- Favorites
- Search, and browse by artist and genre
- Tab blocks (six-line tablature) scroll sideways instead of wrapping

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

`[G]` puts a chord over the next syllable, `{c: ...}` is a section heading, and `{sot}` to `{eot}` wraps tablature.

The 16 bundled songs are traditional or public domain, as a sample set until the real catalog is ready.

## Chord diagrams

The app works out playable voicings for any chord it understands (`core/Voicing.kt`), so every chord has diagrams. To add hand-picked voicings that show first, create `app/src/main/assets/chords.json`:

```json
{ "chords": { "C": [ { "frets": [-1, 3, 2, 0, 1, 0], "fingers": [0, 3, 2, 0, 1, 0] },
                     { "frets": [8, 10, 10, 9, 8, 8], "fingers": [1, 3, 4, 2, 1, 1], "barre": 8 } ] } }
```

Lists run from the low E string to the high E string. In `frets`, -1 is muted and 0 is open. In `fingers`, 0 means no finger.

## Code layout

- `core/` chord parsing, transposing, voicing generation, ChordPro parsing and line layout. Plain Kotlin with unit tests in `app/src/test`.
- `data/Repository.kt` loads songs and chords from assets, and stores favorites and settings.
- `ui/` the Jetpack Compose screens.
