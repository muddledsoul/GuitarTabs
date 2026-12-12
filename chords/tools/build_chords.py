#!/usr/bin/env python3
"""Build the offline guitar chord voicings library (chords/chords.json).

Two sources are merged:
  1. Curated voicings from chords-db (MIT, vendored in chords/third_party/chords-db).
     Every curated voicing is checked note-by-note against the chord's spelling;
     voicings with wrong notes, missing chord tones, or a non-root bass are dropped.
  2. Algorithmically generated voicings, used to fill gaps and add variety up the neck.
     These are marked with "s": "g" in the output so the app (or a human) can tell
     them apart from curated shapes.

Run:  python3 chords/tools/build_chords.py
Python 3.8+, no third-party packages.
"""
import itertools
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
CHORDS_DB = os.path.join(ROOT, "third_party", "chords-db", "guitar.json")
OUT = os.path.join(ROOT, "chords.json")
REPORT = os.path.join(ROOT, "build-report.txt")

# String 0 = low E (6th string) ... string 5 = high e (1st string).
TUNING_NAMES = ["E2", "A2", "D3", "G3", "B3", "E4"]
TUNING_MIDI = [40, 45, 50, 55, 59, 64]

ROOTS = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"]
PC = {n: i for i, n in enumerate(ROOTS)}
ENHARMONIC = {
    "Db": "C#", "D#": "Eb", "Gb": "F#", "G#": "Ab", "A#": "Bb",
    "Cb": "B", "B#": "C", "E#": "F", "Fb": "E",
}

# id, display name, intervals (semitones from root), required intervals, aliases.
# Aliases are the suffix spellings commonly seen in tab sites; the app normalises a
# chord name by matching its suffix against these (see README.md).
TYPES = [
    ("", "major", [0, 4, 7], [0, 4, 7], ["", "M", "maj", "major"]),
    ("m", "minor", [0, 3, 7], [0, 3, 7], ["m", "min", "minor", "-", "mi"]),
    ("5", "power chord", [0, 7], [0, 7], ["5", "no3"]),
    ("6", "major 6th", [0, 4, 7, 9], [0, 4, 9], ["6", "maj6", "M6", "add6"]),
    ("m6", "minor 6th", [0, 3, 7, 9], [0, 3, 9], ["m6", "min6", "-6"]),
    ("69", "6/9", [0, 2, 4, 7, 9], [0, 2, 4, 9], ["69", "6/9", "6add9", "6(add9)"]),
    ("m69", "minor 6/9", [0, 2, 3, 7, 9], [0, 2, 3, 9], ["m69", "m6/9", "-69", "min69"]),
    ("7", "dominant 7th", [0, 4, 7, 10], [0, 4, 10], ["7", "dom7", "dom"]),
    ("maj7", "major 7th", [0, 4, 7, 11], [0, 4, 11], ["maj7", "M7", "ma7", "Maj7", "Δ", "Δ7", "j7", "major7"]),
    ("m7", "minor 7th", [0, 3, 7, 10], [0, 3, 10], ["m7", "min7", "-7", "mi7", "minor7"]),
    ("mmaj7", "minor-major 7th", [0, 3, 7, 11], [0, 3, 11], ["mmaj7", "mM7", "m(maj7)", "minmaj7", "m/maj7", "-maj7", "mMaj7", "m(M7)", "-Δ7"]),
    ("m7b5", "half-diminished", [0, 3, 6, 10], [0, 3, 6, 10], ["m7b5", "m7-5", "ø", "ø7", "-7b5", "min7b5", "m7(b5)"]),
    ("dim", "diminished", [0, 3, 6], [0, 3, 6], ["dim", "°", "o", "mb5", "m(b5)"]),
    ("dim7", "diminished 7th", [0, 3, 6, 9], [0, 3, 6, 9], ["dim7", "°7", "o7"]),
    ("aug", "augmented", [0, 4, 8], [0, 4, 8], ["aug", "+", "#5", "(#5)", "+5"]),
    ("aug7", "augmented 7th", [0, 4, 8, 10], [0, 4, 8, 10], ["aug7", "+7", "7#5", "7+", "7(#5)", "7+5"]),
    ("7b5", "7th flat 5", [0, 4, 6, 10], [0, 4, 6, 10], ["7b5", "7-5", "7(b5)"]),
    ("sus2", "suspended 2nd", [0, 2, 7], [0, 2, 7], ["sus2", "2"]),
    ("sus4", "suspended 4th", [0, 5, 7], [0, 5], ["sus4", "sus", "4"]),
    ("7sus4", "7th suspended 4th", [0, 5, 7, 10], [0, 5, 10], ["7sus4", "7sus", "7(sus4)"]),
    ("9sus4", "9th suspended 4th", [0, 2, 5, 7, 10], [0, 2, 5, 10], ["9sus4", "9sus", "9(sus4)"]),
    ("add9", "add 9", [0, 2, 4, 7], [0, 2, 4], ["add9", "add2", "(add9)", "2add", "add 9"]),
    ("madd9", "minor add 9", [0, 2, 3, 7], [0, 2, 3], ["madd9", "m(add9)", "madd2", "-add9", "minadd9"]),
    ("add11", "add 11", [0, 4, 5, 7], [0, 4, 5], ["add11", "add4", "(add11)", "(add4)"]),
    ("9", "dominant 9th", [0, 2, 4, 7, 10], [0, 2, 4, 10], ["9", "dom9", "7(9)"]),
    ("m9", "minor 9th", [0, 2, 3, 7, 10], [0, 2, 3, 10], ["m9", "min9", "-9"]),
    ("maj9", "major 9th", [0, 2, 4, 7, 11], [0, 2, 4, 11], ["maj9", "M9", "Δ9", "ma9"]),
    ("7b9", "7th flat 9", [0, 1, 4, 7, 10], [0, 1, 4, 10], ["7b9", "7-9", "7(b9)"]),
    ("7#9", "7th sharp 9", [0, 3, 4, 7, 10], [0, 3, 4, 10], ["7#9", "7+9", "7(#9)"]),
    ("11", "dominant 11th", [0, 2, 4, 5, 7, 10], [0, 5, 10], ["11", "dom11"]),
    ("m11", "minor 11th", [0, 2, 3, 5, 7, 10], [0, 3, 5, 10], ["m11", "min11", "-11"]),
    ("13", "dominant 13th", [0, 2, 4, 7, 9, 10], [0, 4, 9, 10], ["13", "dom13", "7(13)"]),
]
TYPE_BY_ID = {t[0]: t for t in TYPES}

# Slash chords are built for these base types over every other bass note.
SLASH_BASE_TYPES = ["", "m"]

# chords-db suffix -> our type id
DB_SUFFIX_MAP = {
    "major": "", "minor": "m", "5": "5", "6": "6", "m6": "m6", "69": "69", "m69": "m69",
    "7": "7", "maj7": "maj7", "m7": "m7", "mmaj7": "mmaj7", "m7b5": "m7b5", "dim": "dim",
    "dim7": "dim7", "aug": "aug", "aug7": "aug7", "7b5": "7b5", "sus2": "sus2",
    "sus4": "sus4", "7sus4": "7sus4", "add9": "add9", "madd9": "madd9", "add11": "add11",
    "9": "9", "m9": "m9", "maj9": "maj9", "7b9": "7b9", "7#9": "7#9", "11": "11",
    "m11": "m11", "13": "13",
}
DB_KEY_MAP = {"Csharp": "C#", "Fsharp": "F#"}

MAX_VOICINGS = 8   # per chord
MAX_FRET = 15      # highest fret the generator will use
MAX_SPAN = 3       # fretted span (max - min) for generated shapes


def norm_note(n):
    return ENHARMONIC.get(n, n)


# ---------------------------------------------------------------- fingering

def finger_voicing(frets):
    """Return (fingers, barres) for absolute frets, or None if unplayable.

    fingers: list of 6 ints, 0 = open/muted, 1-4 = index..pinky.
    barres: list of [fret, fromString, toString] (strings 0=low E .. 5=high e).
    """
    fretted = [(s, f) for s, f in enumerate(frets) if f > 0]
    fingers = [0] * 6
    if not fretted:
        return fingers, []
    min_f = min(f for _, f in fretted)
    at_min = [s for s, f in fretted if f == min_f]
    barre = None
    if len(at_min) >= 2:
        lo, hi = min(at_min), max(at_min)
        if all(frets[s] >= min_f for s in range(lo, hi + 1)):
            barre = [min_f, lo, hi]
    remaining = []
    for s, f in fretted:
        if barre and f == min_f and barre[1] <= s <= barre[2]:
            fingers[s] = 1
        else:
            remaining.append((f, s))
    remaining.sort()
    start = 2 if barre else 1
    if start + len(remaining) - 1 > 4:
        return None
    # If not barred, let a lone lowest note use finger 1 and push the rest up so the
    # finger number roughly tracks the fret (pinky on the highest fret).
    nxt = start
    for i, (f, s) in enumerate(remaining):
        left = len(remaining) - i
        # skip a finger when there is a fret gap and fingers to spare
        if i > 0 and f - remaining[i - 1][0] >= 2 and nxt + left - 1 < 4:
            nxt += 1
        fingers[s] = nxt
        nxt += 1
    return fingers, ([barre] if barre else [])


def barres_from_db(frets, fingers, db_barres):
    """Convert chords-db barre frets into explicit [fret, from, to] spans."""
    out = []
    for bf in db_barres:
        strings = [s for s in range(6) if frets[s] == bf and fingers[s] > 0]
        if not strings:
            continue
        # the finger on the barre is the one most of those strings share
        fing = max(set(fingers[s] for s in strings), key=lambda x: sum(1 for s in strings if fingers[s] == x))
        strings = [s for s in strings if fingers[s] == fing]
        if len(strings) >= 2:
            out.append([bf, min(strings), max(strings)])
    return out


# ---------------------------------------------------------------- theory

def sounded(frets):
    return [(s, TUNING_MIDI[s] + f) for s, f in enumerate(frets) if f >= 0]


def check_voicing(frets, root_pc, intervals, required, bass_pc=None):
    """Return None if the voicing is a correct spelling, else a reason string."""
    notes = sounded(frets)
    if len(notes) < 2:
        return "fewer than 2 notes"
    allowed = {(root_pc + i) % 12 for i in intervals}
    need = {(root_pc + i) % 12 for i in required}
    if bass_pc is not None:
        allowed.add(bass_pc)
        need.add(bass_pc)
    want_bass = root_pc if bass_pc is None else bass_pc
    pcs = {m % 12 for _, m in notes}
    extra = pcs - allowed
    if extra:
        return "foreign notes " + ",".join(ROOTS[p] for p in sorted(extra))
    missing = need - pcs
    if missing:
        return "missing " + ",".join(ROOTS[p] for p in sorted(missing))
    lowest = min(m for _, m in notes)
    if lowest % 12 != want_bass:
        return "bass is " + ROOTS[lowest % 12] + " not " + ROOTS[want_bass]
    return None


# ---------------------------------------------------------------- generator

def score(frets, fingers, barres, root_pc, intervals, required, bass_pc):
    notes = sounded(frets)
    n = len(notes)
    fretted = [f for f in frets if f > 0]
    min_f = min(fretted) if fretted else 0
    max_f = max(fretted) if fretted else 0
    pcs = {m % 12 for _, m in notes}
    optional = {(root_pc + i) % 12 for i in intervals} - {(root_pc + i) % 12 for i in required}
    played_strings = [s for s, f in enumerate(frets) if f >= 0]
    lo, hi = min(played_strings), max(played_strings)
    interior_mutes = sum(1 for s in range(lo, hi + 1) if frets[s] < 0)
    opens = sum(1 for f in frets if f == 0)
    used_fingers = len({x for x in fingers if x > 0})

    sc = 0.0
    sc -= 0.9 * n
    sc += 3.5 * interior_mutes
    sc += 0.6 * (max_f - min_f)
    sc += 0.45 * used_fingers
    sc += 0.12 * min_f
    sc += 1.2 * len(optional - pcs)          # e.g. missing fifth
    if opens and min_f > 4:
        sc += 1.5 * opens                     # open strings with a high shape: awkward
    else:
        sc -= 0.4 * opens
    if frets[5] < 0:
        sc += 0.6                             # muted high e
    if barres and opens == 0:
        sc += 0.3
    # top voice: prefer root, 3rd or 5th over tensions on top for basic triads
    return sc


def generate(root_pc, type_id, bass_pc=None):
    _, _, intervals, required, _ = TYPE_BY_ID[type_id]
    allowed = {(root_pc + i) % 12 for i in intervals}
    if bass_pc is not None:
        allowed.add(bass_pc)
    min_strings = 2 if type_id == "5" else (3 if len(intervals) <= 3 and bass_pc is None else 4)
    if len(required) + (1 if bass_pc is not None and bass_pc not in {(root_pc + i) % 12 for i in required} else 0) >= 5:
        min_strings = 5
    results = {}
    for base in range(0, MAX_FRET - MAX_SPAN + 1):
        window = range(max(1, base), base + MAX_SPAN + 1)
        options = []
        for s in range(6):
            opts = [-1]
            if (TUNING_MIDI[s]) % 12 in allowed:
                opts.append(0)
            for f in window:
                if (TUNING_MIDI[s] + f) % 12 in allowed:
                    opts.append(f)
            options.append(opts)
        for frets in itertools.product(*options):
            frets = list(frets)
            if sum(1 for f in frets if f >= 0) < min_strings:
                continue
            fretted = [f for f in frets if f > 0]
            if fretted and max(fretted) - min(fretted) > MAX_SPAN:
                continue
            if type_id == "5":
                # power chords: root + fifth (+ octave) on adjacent low strings only
                played = [s for s, f in enumerate(frets) if f >= 0]
                if len(played) > 3 or played != list(range(played[0], played[0] + len(played))) or played[0] > 2:
                    continue
            played = [s for s, f in enumerate(frets) if f >= 0]
            interior = sum(1 for s in range(played[0], played[-1] + 1) if frets[s] < 0)
            if interior > (1 if len(intervals) >= 4 else 0):
                continue
            # open strings only make sense near the nut, or as an open bass note
            if fretted and max(fretted) > 5 and any(frets[s] == 0 for s in played[1:]):
                continue
            if check_voicing(frets, root_pc, intervals, required, bass_pc):
                continue
            fb = finger_voicing(frets)
            if fb is None:
                continue
            fingers, barres = fb
            # an interior muted string needs a finger to damp it; disallow inside a barre
            if barres and any(frets[s] < 0 for s in range(barres[0][1], barres[0][2] + 1)):
                continue
            key = tuple(frets)
            if key not in results:
                results[key] = (score(frets, fingers, barres, root_pc, intervals, required, bass_pc), frets, fingers, barres)
    return sorted(results.values(), key=lambda r: r[0])


def region(frets):
    fretted = [f for f in frets if f > 0]
    return min(fretted) if fretted else 0


def pick_diverse(cands, existing, limit):
    """Pick up to `limit` total voicings, preferring ones in new neck regions."""
    chosen = list(existing)
    seen = {tuple(v["f"]) for v in chosen}
    regions = [region(v["f"]) for v in chosen]

    def far(r, gap):
        return all(abs(r - x) >= gap for x in regions)

    for gap in (3, 2, 1, 0):
        for sc, frets, fingers, barres in cands:
            if len(chosen) >= limit:
                return chosen
            if tuple(frets) in seen:
                continue
            r = region(frets)
            if gap and not far(r, gap):
                continue
            chosen.append({"f": frets, "g": fingers, "b": barres, "s": "g", "_score": sc})
            seen.add(tuple(frets))
            regions.append(r)
    return chosen


# ---------------------------------------------------------------- main

def load_db():
    with open(CHORDS_DB) as fh:
        db = json.load(fh)
    out = {}
    for dbkey, lst in db["chords"].items():
        key = DB_KEY_MAP.get(dbkey, dbkey)
        for ch in lst:
            out[(key, ch["suffix"])] = ch["positions"]
    return out


def db_voicings(positions, root_pc, type_id, bass_pc, log, label):
    _, _, intervals, required, _ = TYPE_BY_ID[type_id]
    keep = []
    for p in positions:
        base = p.get("baseFret", 1)
        frets = [f if f <= 0 else f + base - 1 for f in p["frets"]]
        fingers = [max(0, x) for x in p["fingers"]]
        for s in range(6):
            if frets[s] <= 0:
                fingers[s] = 0
        why = check_voicing(frets, root_pc, intervals, required, bass_pc)
        if why and why.startswith("bass is"):
            # chords-db often forgets to mute the low string(s) of a shape
            # (e.g. Bm listed as 2 2 4 4 3 2). Mute from the bass up until the
            # lowest note is the right one, if enough strings remain.
            fixed = list(frets)
            for s in range(6):
                if fixed[s] < 0:
                    continue
                fixed[s] = -1
                fingers[s] = 0
                if sum(1 for f in fixed if f >= 0) < (2 if type_id == "5" else 4):
                    break
                if check_voicing(fixed, root_pc, intervals, required, bass_pc) is None:
                    log.append("repair curated %-8s %s -> %s" % (label, fmt(frets), fmt(fixed)))
                    frets, why = fixed, None
                    break
        if why:
            log.append("drop curated %-8s %s: %s" % (label, fmt(frets), why))
            continue
        if any(frets[s] > 0 and fingers[s] == 0 for s in range(6)) or max(fingers) > 4:
            fb = finger_voicing(frets)
            if fb is None:
                log.append("drop curated %-8s %s: bad fingering" % (label, fmt(frets)))
                continue
            fingers, barres = fb
            log.append("refinger curated %-8s %s" % (label, fmt(frets)))
        else:
            # chords-db barre frets are relative to baseFret, like its frets
            barres = barres_from_db(frets, fingers, [b + base - 1 for b in p.get("barres", [])])
        if tuple(frets) in {tuple(v["f"]) for v in keep}:
            continue
        keep.append({"f": frets, "g": fingers, "b": barres})
    return keep


def fmt(frets):
    return " ".join("x" if f < 0 else str(f) for f in frets)


def main():
    db = load_db()
    log = []
    chords = {}
    stats = {"curated": 0, "generated": 0, "chords": 0}

    jobs = []
    for root in ROOTS:
        for t in TYPES:
            jobs.append((root, t[0], None))
        for bt in SLASH_BASE_TYPES:
            for bass in ROOTS:
                if bass != root:
                    jobs.append((root, bt, bass))

    for root, type_id, bass in jobs:
        root_pc = PC[root]
        bass_pc = PC[bass] if bass else None
        suffix = type_id + ("/" + bass if bass else "")
        label = root + suffix
        if bass:
            db_suffix = ("m" if type_id == "m" else "") + "/" + bass
            # chords-db spells some basses differently
            positions = db.get((root, db_suffix)) or db.get((root, ("m" if type_id == "m" else "") + "/" + {"Eb": "D#", "Ab": "G#"}.get(bass, bass))) or []
        else:
            db_suffix = next((k for k, v in DB_SUFFIX_MAP.items() if v == type_id), None)
            positions = db.get((root, db_suffix), []) if db_suffix else []
        curated = db_voicings(positions, root_pc, type_id, bass_pc, log, label)
        cands = generate(root_pc, type_id, bass_pc)
        voicings = pick_diverse(cands, curated[:MAX_VOICINGS], MAX_VOICINGS)
        if not voicings:
            log.append("EMPTY " + label)
            continue
        # curated shapes keep chords-db's order (most common first); generated follow, low to high
        voicings.sort(key=lambda v: (v.get("s") == "g", region(v["f"]) if v.get("s") == "g" else 0))
        for v in voicings:
            v.pop("_score", None)
            if not v["b"]:
                del v["b"]
            # final sanity check on everything we ship
            t = TYPE_BY_ID[type_id]
            assert check_voicing(v["f"], root_pc, t[2], t[3], bass_pc) is None, (label, v)
            stats["generated" if v.get("s") == "g" else "curated"] += 1
        chords.setdefault(root, {})[suffix] = voicings
        stats["chords"] += 1
        if len(voicings) < 3:
            log.append("few voicings (%d) %s" % (len(voicings), label))

    lib = {
        "format": 1,
        "instrument": "guitar",
        "tuning": {"name": "standard", "strings": TUNING_NAMES},
        "stringOrder": "index 0 = low E (6th string), index 5 = high e (1st string)",
        "roots": ROOTS,
        "enharmonics": ENHARMONIC,
        "types": [
            {"id": t[0], "name": t[1], "intervals": t[2], "aliases": t[4]} for t in TYPES
        ],
        "slashBaseTypes": SLASH_BASE_TYPES,
        "attribution": "Curated voicings from chords-db by David Rubert (MIT License, https://github.com/tombatossals/chords-db). Voicings marked s=g are generated.",
        "chords": chords,
    }
    with open(OUT, "w") as fh:
        json.dump(lib, fh, separators=(",", ":"), ensure_ascii=False)
    with open(REPORT, "w") as fh:
        fh.write("chords: %(chords)d  curated voicings: %(curated)d  generated voicings: %(generated)d\n" % stats)
        fh.write("\n".join(log) + "\n")
    print("chords %(chords)d, curated %(curated)d, generated %(generated)d" % stats)
    print("wrote", OUT, os.path.getsize(OUT), "bytes")


if __name__ == "__main__":
    sys.exit(main())
