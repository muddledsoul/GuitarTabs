#!/usr/bin/env python3
"""Render chord diagrams from chords.json to a static HTML page for eyeballing.

  python3 chords/tools/preview.py C Am F G7 "D/F#" > /tmp/chords.html
  python3 chords/tools/preview.py --tuning openG G C D Em > /tmp/openg.html
With no arguments it renders every chord type for C.
Generated (non-curated) voicings get a dashed border.
"""
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def svg(v):
    f, g = v["f"], v["g"]
    fretted = [x for x in f if x > 0]
    base = 1 if not fretted or max(fretted) <= 4 else min(fretted)
    W, H, x0, y0, dx, dy = 110, 140, 20, 30, 14, 20
    out = ['<svg width="%d" height="%d" xmlns="http://www.w3.org/2000/svg" font-family="sans-serif" font-size="10">' % (W, H)]
    for s in range(6):
        x = x0 + s * dx
        out.append('<line x1="%d" y1="%d" x2="%d" y2="%d" stroke="#333"/>' % (x, y0, x, y0 + 5 * dy))
    for r in range(6):
        y = y0 + r * dy
        w = 3 if (r == 0 and base == 1) else 1
        out.append('<line x1="%d" y1="%d" x2="%d" y2="%d" stroke="#333" stroke-width="%d"/>' % (x0, y, x0 + 5 * dx, y, w))
    if base > 1:
        out.append('<text x="%d" y="%d">%dfr</text>' % (x0 + 5 * dx + 5, y0 + dy // 2 + 4, base))
    for b in v.get("b", []):
        y = y0 + (b[0] - base) * dy + dy // 2
        out.append('<rect x="%d" y="%d" width="%d" height="12" rx="6" fill="#06c"/>' % (x0 + b[1] * dx - 6, y - 6, (b[2] - b[1]) * dx + 12))
    for s in range(6):
        x = x0 + s * dx
        if f[s] < 0:
            out.append('<text x="%d" y="%d" text-anchor="middle">x</text>' % (x, y0 - 6))
        elif f[s] == 0:
            out.append('<circle cx="%d" cy="%d" r="4" fill="none" stroke="#333"/>' % (x, y0 - 9))
        else:
            y = y0 + (f[s] - base) * dy + dy // 2
            out.append('<circle cx="%d" cy="%d" r="6" fill="#06c"/>' % (x, y))
            out.append('<text x="%d" y="%d" fill="#fff" text-anchor="middle">%d</text>' % (x, y + 4, g[s]))
    out.append("</svg>")
    return "".join(out)


def main(names):
    path = os.path.join(ROOT, "chords.json")
    if names[:1] == ["--tuning"]:
        if names[1] != "standard":
            path = os.path.join(ROOT, "tunings", names[1] + ".json")
        names = names[2:]
    lib = json.load(open(path))
    chords = lib["chords"]
    if not names:
        names = ["C" + t["id"] for t in lib["types"]]
    html = ["<html><body style='font-family:sans-serif'><h2>%s</h2>" % lib["tuning"]["name"]]
    for n in names:
        root = n[:2] if len(n) > 1 and n[1] in "#b" else n[:1]
        suffix = n[len(root):]
        vs = chords.get(root, {}).get(suffix)
        html.append("<h3 style='margin:8px 0 2px'>%s</h3><div style='display:flex;flex-wrap:wrap'>" % n)
        for v in vs or []:
            border = "1px dashed #c60" if v.get("s") == "g" else "1px solid #ccc"
            html.append("<div style='border:%s;margin:2px'>%s</div>" % (border, svg(v)))
        html.append("</div>")
    html.append("</body></html>")
    print("\n".join(html))


if __name__ == "__main__":
    main(sys.argv[1:])
