"""Muscle-map shapes. Coordinates are in a 200 x 420 box per figure; right half only (x >= 100),
mirrored to the left at draw time unless marked center=True. Generates a preview SVG and Kotlin."""
import sys, os

# (muscle, path, center)
FRONT_BASE = [
    # head, neck, torso, arm, hand, leg, foot (silhouette pieces, drawn as body colour)
    ("M100,4 C114,4 121,16 121,30 C121,42 116,52 108,56 L100,57 Z", False),
    ("M100,52 L111,52 L113,68 L100,70 Z", False),
    ("M100,64 L116,66 C130,68 146,70 156,76 C166,82 170,94 168,106 L150,116 C147,140 142,160 140,176 "
     "C144,188 148,200 148,214 C140,222 120,226 100,228 Z", False),
    ("M152,86 C164,88 172,98 174,114 C176,132 178,150 182,170 C186,188 190,206 192,222 "
     "C193,230 192,238 188,242 L176,242 C174,232 172,224 170,214 C166,198 160,182 156,166 "
     "C152,150 150,132 148,114 Z", False),
    ("M176,238 L190,238 C196,248 196,262 190,270 C184,274 176,270 174,262 C172,254 172,246 176,238 Z", False),
    ("M100,214 L148,208 C152,236 150,262 142,296 C140,306 140,314 142,324 C144,344 140,364 134,386 "
     "C134,394 134,400 136,404 L112,404 C112,398 112,392 112,386 C108,364 106,344 108,324 "
     "C109,314 108,306 106,298 C102,276 100,252 100,234 Z", False),
    ("M112,402 L136,402 C142,406 146,412 142,416 L114,416 C110,414 110,408 112,402 Z", False),
]

FRONT = [
    ("NECK", "M102,50 C106,56 110,62 114,68 L108,70 C105,64 103,58 102,50 Z", False),
    ("TRAPS", "M111,58 C120,64 132,68 146,72 L120,74 C116,70 113,64 111,58 Z", False),
    ("SHOULDERS", "M144,72 C158,72 170,82 172,98 C173,110 168,120 162,128 C158,116 152,104 146,96 "
                  "C141,88 140,80 144,72 Z", False),
    ("CHEST", "M102,78 C114,74 132,74 144,82 C150,90 151,102 146,112 C138,122 118,124 102,118 Z", False),
    ("BICEPS", "M151,112 C160,108 170,116 173,132 C175,146 172,158 166,164 C159,158 154,146 152,134 "
               "C150,126 149,118 151,112 Z", False),
    ("FOREARMS", "M163,168 C172,168 180,180 184,198 C187,212 188,224 187,234 L178,236 C175,222 171,208 166,194 "
                 "C162,184 160,174 163,168 Z", False),
    ("ABS", "M102,124 L117,122 C119,129 119,135 118,140 L102,141 Z", False),
    ("ABS", "M102,145 L118,144 C119,151 119,157 118,162 L102,163 Z", False),
    ("ABS", "M102,167 L118,166 C119,173 119,179 118,184 L102,185 Z", False),
    ("ABS", "M102,189 L118,188 C118,200 112,210 102,214 Z", False),
    ("OBLIQUES", "M122,124 C131,122 140,126 143,136 C145,152 143,172 139,190 C133,198 127,204 121,206 "
                 "C123,182 124,152 122,124 Z", False),
    ("ADDUCTORS", "M102,222 C108,218 114,220 117,226 C116,242 110,256 104,264 C102,250 101,236 102,222 Z", False),
    ("ABDUCTORS", "M141,204 C148,208 150,220 148,232 C145,224 140,216 136,212 Z", False),
    ("QUADS", "M119,218 C130,212 142,214 147,222 C150,246 146,270 138,294 C132,300 126,300 122,296 "
              "C119,270 117,244 119,218 Z", False),
    ("QUADS", "M107,262 C111,252 117,248 119,258 C120,274 121,288 120,298 C114,302 109,298 107,290 "
              "C105,280 105,270 107,262 Z", False),
    ("CALVES", "M112,318 C116,312 121,312 122,320 C123,338 121,356 117,372 C113,366 110,352 110,338 "
               "C110,330 110,324 112,318 Z", False),
    ("CALVES", "M126,320 C130,312 137,314 139,324 C140,340 136,358 130,374 C127,368 125,354 124,340 "
               "C124,332 125,326 126,320 Z", False),
]

BACK_BASE = FRONT_BASE

BACK = [
    ("TRAPS", "M100,56 C106,60 112,66 118,70 C130,72 142,74 148,80 C136,90 122,104 112,128 "
              "C108,138 104,144 100,146 Z", False),
    ("SHOULDERS", "M146,76 C158,74 168,84 171,98 C172,110 167,118 162,124 C156,112 150,102 144,94 "
                  "C141,88 141,80 146,76 Z", False),
    ("UPPER_BACK", "M120,96 C130,88 142,88 147,98 C149,108 146,116 140,122 C132,124 124,122 118,118 "
                   "C116,110 116,102 120,96 Z", False),
    ("LATS", "M114,128 C124,124 138,122 146,128 C148,144 145,164 139,180 C131,192 119,198 108,200 "
             "C108,178 109,152 114,128 Z", False),
    ("LOWER_BACK", "M101,150 C106,154 110,166 112,180 C112,194 110,204 106,210 L101,210 Z", False),
    ("TRICEPS", "M151,104 C161,102 171,112 174,128 C176,142 173,152 168,158 C160,152 155,140 152,128 "
                "C150,120 149,110 151,104 Z", False),
    ("FOREARMS", "M163,166 C173,166 181,180 185,198 C188,212 188,224 187,234 L178,236 C175,222 171,208 166,194 "
                 "C162,182 160,172 163,166 Z", False),
    ("ABDUCTORS", "M134,200 C144,196 150,204 149,216 C145,212 140,208 134,206 Z", False),
    ("GLUTES", "M101,212 C116,200 138,200 147,214 C152,230 149,248 137,256 C124,262 110,259 101,252 Z", False),
    ("HAMSTRINGS", "M104,260 C110,256 118,256 121,260 C121,280 120,298 118,308 C112,308 108,302 106,292 "
                   "C104,282 103,270 104,260 Z", False),
    ("HAMSTRINGS", "M124,258 C131,254 140,256 144,262 C144,280 140,298 133,308 C129,310 125,310 122,306 "
                   "C123,290 124,274 124,258 Z", False),
    ("CALVES", "M109,316 C115,308 121,310 122,318 C123,336 121,352 117,364 C111,358 107,344 107,330 "
               "C107,322 107,318 109,316 Z", False),
    ("CALVES", "M125,318 C130,308 138,310 140,320 C142,336 138,352 131,364 C127,360 124,350 123,338 "
               "C123,330 123,322 125,318 Z", False),
]


def mirror(d):
    # mirror x -> 200 - x for every coordinate pair
    out = []
    tok = d.replace(',', ' , ').split()
    i = 0
    res = []
    import re
    def mx(m):
        x = float(m.group(1)); y = m.group(2)
        return f"{200 - x:g},{y}"
    return re.sub(r"(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)", mx, d)


def svg(intensity, fname):
    body = "#2a2a30"; off = "#3a3a42"
    def col(m):
        v = intensity.get(m, 0)
        if v <= 0: return off
        # lerp dark red -> accent
        a = (0x5c, 0x16, 0x1b); b = (0xe8, 0x30, 0x3a)
        c = tuple(int(a[i] + (b[i] - a[i]) * v) for i in range(3))
        return "#%02x%02x%02x" % c
    parts = []
    for ox, base, muscles in ((0, FRONT_BASE, FRONT), (220, BACK_BASE, BACK)):
        g = [f'<g transform="translate({ox},0)">']
        for d, c in base:
            g.append(f'<path d="{d}" fill="{body}"/>')
            if not c: g.append(f'<path d="{mirror(d)}" fill="{body}"/>')
        for m, d, c in muscles:
            for dd in ([d] if c else [d, mirror(d)]):
                g.append(f'<path d="{dd}" fill="{col(m)}" stroke="#17171a" stroke-width="1.2" stroke-linejoin="round"/>')
        g.append('</g>')
        parts += g
    s = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 420 420" width="840" height="840" style="background:#17171a">{"".join(parts)}</svg>'
    open(fname, "w").write(s)


def kotlin(fname):
    def lst(name, items, with_muscle):
        rows = []
        for it in items:
            if with_muscle:
                m, d, c = it
                rows.append(f'        P(Muscle.{m}, "{d}", {str(c).lower()}),')
            else:
                d, c = it
                rows.append(f'        P(null, "{d}", {str(c).lower()}),')
        return f"    val {name} = listOf(\n" + "\n".join(rows) + "\n    )\n"
    body = ("package com.liftlog.app.ui.components\n\n"
            "import com.liftlog.app.data.Muscle\n\n"
            "/** Generated muscle-map shapes (200 x 420 box, right half, mirrored at draw time). */\n"
            "internal object AnatomyPaths {\n"
            "    class P(val muscle: Muscle?, val d: String, val center: Boolean)\n\n"
            + lst("frontBase", FRONT_BASE, False) + lst("front", FRONT, True)
            + lst("back", BACK, True) + "}\n")
    open(fname, "w").write(body)


if __name__ == "__main__":
    outdir = sys.argv[1]
    svg({"CHEST": 1.0, "TRICEPS": 0.5, "SHOULDERS": 0.5}, os.path.join(outdir, "preview_bench.svg"))
    allm = ["NECK","TRAPS","SHOULDERS","CHEST","BICEPS","FOREARMS","ABS","OBLIQUES","ADDUCTORS","ABDUCTORS","QUADS","CALVES",
            "UPPER_BACK","LATS","LOWER_BACK","TRICEPS","GLUTES","HAMSTRINGS"]
    svg({m: (i % 4 + 1) / 4 for i, m in enumerate(allm)}, os.path.join(outdir, "preview_all.svg"))
    if len(sys.argv) > 2: kotlin(sys.argv[2])
