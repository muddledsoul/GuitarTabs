#!/usr/bin/env python3
"""Writes the chords-only catalog into app/src/main/assets/catalog/.

Input: picked.json (songs chosen from the Chordonomicon dataset, each with its
artist name and genre bucket) and titles.json (Spotify track id -> title).
Chordonomicon: https://huggingface.co/datasets/ailsntua/Chordonomicon (CC BY-NC 4.0).

Usage: build_catalog.py picked.json titles.json app/src/main/assets/catalog
"""
import collections, json, os, re, shutil, sys

CHUNK = 500
SUFFIX = {
    "": "", "min": "m", "no3d": "5", "7": "7", "min7": "m7", "maj7": "maj7", "sus4": "sus4", "sus2": "sus2",
    "add9": "add9", "add13": "6", "dim": "dim", "9": "9", "add11": "add11", "7sus4": "7sus4", "min9": "m9",
    "dim7": "dim7", "maj9": "maj9", "minadd13": "m6", "aug": "aug", "min11": "m11", "13": "13", "11": "11",
    "minadd9": "madd9", "minmaj7": "mmaj7", "7b9": "7b9",
}
TOKEN = re.compile(r"^([A-G])(s(?!us)|b)?(.*?)(?:/([A-G])(s|b)?)?$")

# Songs people sing together. Matched on title and artist to tag them "Campfire & Party".
CAMPFIRE = """Wagon Wheel|Old Crow Medicine Show;Wagon Wheel|Darius Rucker;Friends in Low Places|Garth Brooks;
Take Me Home, Country Roads|John Denver;Sweet Caroline|Neil Diamond;Chicken Fried|Zac Brown Band;Toes|Zac Brown Band;
Sweet Home Alabama|Lynyrd Skynyrd;Free Fallin'|Tom Petty;American Pie|Don McLean;Brown Eyed Girl|Van Morrison;
Wonderwall|Oasis;Piano Man|Billy Joel;Margaritaville|Jimmy Buffett;Tennessee Whiskey|Chris Stapleton;
Family Tradition|Hank Williams, Jr.;The Gambler|Kenny Rogers;Ring of Fire|Johnny Cash;Folsom Prison Blues|Johnny Cash;
Bad Moon Rising|Creedence Clearwater Revival;Have You Ever Seen the Rain|Creedence Clearwater Revival;
Proud Mary|Creedence Clearwater Revival;Dead Flowers|The Rolling Stones;You Can't Always Get What You Want|The Rolling Stones;
Hey Jude|The Beatles;Let It Be|The Beatles;Twist and Shout|The Beatles;Don't Stop Believin'|Journey;
Livin' on a Prayer|Bon Jovi;Mr. Brightside|The Killers;Semi-Charmed Life|Third Eye Blind;What's Up?|4 Non Blondes;
I Want It That Way|Backstreet Boys;All the Small Things|blink-182;Basket Case|Green Day;Good Riddance (Time of Your Life)|Green Day;
Santeria|Sublime;What I Got|Sublime;Three Little Birds|Bob Marley & The Wailers;Stand by Me|Ben E. King;
Ain't No Sunshine|Bill Withers;Lean on Me|Bill Withers;Hallelujah|Leonard Cohen;Knockin' on Heaven's Door|Bob Dylan;
Mr. Tambourine Man|Bob Dylan;Me and Bobby McGee|Janis Joplin;Jolene|Dolly Parton;9 to 5|Dolly Parton;
Mammas Don't Let Your Babies Grow Up to Be Cowboys|Waylon Jennings;On the Road Again|Willie Nelson;
Whiskey River|Willie Nelson;Copperhead Road|Steve Earle;Fishin' in the Dark|Nitty Gritty Dirt Band;
Dixieland Delight|Alabama;Mountain Music|Alabama;Should've Been a Cowboy|Toby Keith;Beer for My Horses|Toby Keith;
I Love This Bar|Toby Keith;Red Solo Cup|Toby Keith;Drunk on a Plane|Dierks Bentley;Beer Never Broke My Heart|Luke Combs;
When It Rains It Pours|Luke Combs;Whiskey Glasses|Morgan Wallen;Something in the Orange|Zach Bryan;Revival|Zach Bryan;
Feathered Indians|Tyler Childers;Sleeping on the Blacktop|Colter Wall;Cover Me Up|Jason Isbell;Simple Man|Lynyrd Skynyrd;
Ho Hey|The Lumineers;Riptide|Vance Joy;I'm Yours|Jason Mraz;Hey Soul Sister|Train;Drops of Jupiter|Train;
Closing Time|Semisonic;Save Tonight|Eagle-Eye Cherry;Wish You Were Here|Pink Floyd;Hotel California|Eagles;
Take It Easy|Eagles;Peaceful Easy Feeling|Eagles;Learning to Fly|Tom Petty and the Heartbreakers;
Mary Jane's Last Dance|Tom Petty and the Heartbreakers;Jack & Diane|John Mellencamp;Summer of '69|Bryan Adams;
Rocky Mountain High|John Denver;Fire and Rain|James Taylor;Country Roads|John Denver;Cotton Eye Joe|Rednex;
Tubthumping|Chumbawamba;Shut Up and Dance|WALK THE MOON;Love Story|Taylor Swift;You Belong With Me|Taylor Swift"""


def norm(text):
    text = re.sub(r"\s*[-(\[].*?(remaster|version|live|mono|stereo|edit|deluxe|acoustic|single|feat|from ).*$", "", text, flags=re.I)
    return re.sub(r"[^a-z0-9]", "", text.lower().replace("&", "and"))


def clean_title(title):
    return re.sub(r"\s*-\s*(\d{4}\s*)?(remaster(ed)?|mono|stereo|single|album)( version| edit)?(\s*\d{4})?\s*$", "", title, flags=re.I).strip()


def chord(token):
    m = TOKEN.match(token)
    if not m:
        return None
    root = m.group(1) + {"s": "#", "b": "b", None: ""}[m.group(2)]
    raw = m.group(3)
    if raw in SUFFIX:
        suffix = SUFFIX[raw]
    elif raw.startswith("minmaj"):
        suffix = "mmaj7"
    elif raw.startswith("min"):
        suffix = "m7" if re.search(r"7|9|11|13", raw) else "m"
    elif raw.startswith("dim"):
        suffix = "dim"
    elif raw.startswith("aug"):
        suffix = "aug"
    elif raw.startswith("maj"):
        suffix = "maj7"
    elif re.match(r"\d", raw):
        suffix = "7"
    else:
        suffix = ""
    bass = "/" + m.group(4) + {"s": "#", "b": "b", None: ""}[m.group(5)] if m.group(4) else ""
    return root + suffix + bass


def body(chords):
    sections, label, current = [], "", []

    def flush():
        if current:
            sections.append(label + "|" + " ".join(current))

    for token in chords.split():
        if token.startswith("<"):
            flush()
            current = []
            name, _, number = token.strip("<>").partition("_")
            label = name.capitalize() + (" " + number if number else "")
        else:
            c = chord(token)
            if c:
                current.append(c)
    flush()
    return ";".join(sections)


def main(picked_path, titles_path, out):
    picked = json.load(open(picked_path))
    titles = json.load(open(titles_path))
    campfire = {(norm(t), norm(a)) for t, _, a in (x.strip().partition("|") for x in CAMPFIRE.replace("\n", "").split(";"))}
    seen, rows = set(), []
    for song in picked:
        title = titles.get(song["sid"])
        if not title:
            continue
        title = clean_title(title).replace("\t", " ")
        artist = song["artist"].replace("\t", " ")
        key = (norm(title), norm(artist))
        if not key[0] or key in seen:
            continue
        b = body(song["chords"])
        if len(b) < 12:
            continue
        seen.add(key)
        tags = "Campfire & Party" if key in campfire else ""
        rows.append(("s" + song["sid"], title, artist, song["bucket"], tags, b))
    rows.sort(key=lambda r: (r[2].lower(), r[1].lower()))
    shutil.rmtree(out, ignore_errors=True)
    os.makedirs(out)
    with open(os.path.join(out, "index.tsv"), "w") as index:
        for row in rows:
            index.write("\t".join(row[:5]) + "\n")
    for start in range(0, len(rows), CHUNK):
        with open(os.path.join(out, "b%d.txt" % (start // CHUNK)), "w") as chunk:
            for row in rows[start:start + CHUNK]:
                chunk.write(row[5] + "\n")
    print(len(rows), "songs,", len({r[2] for r in rows}), "artists")
    print(collections.Counter(r[3] for r in rows).most_common())
    print("campfire:", sum(1 for r in rows if r[4]))


if __name__ == "__main__":
    main(*sys.argv[1:4])
