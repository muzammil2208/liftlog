"""Detailed muscle-map shapes for LiftLog (original artwork).

Coordinates are in a 200 x 440 box per figure. Shapes are the figure's right half (x >= 100) and are
mirrored to the left at draw time. Each muscle has a fibre angle (degrees, 0 = horizontal) used for the
hatching that gives the illustration its texture.

    python tools/anatomy.py <preview-dir> [<kotlin-output>]
"""
import math, os, re, sys

# Body silhouette, right half, closed along the centre line.
SILHOUETTE = (
    "M100,6 C112,6 120,15 120,30 C120,40 117,48 112,53 C111,58 111,62 112,66 C122,70 136,72 148,76 "
    "C162,80 172,90 174,104 C176,118 176,128 178,140 C181,156 186,170 190,186 C194,202 196,214 197,226 "
    "C199,232 202,240 202,250 C202,262 196,270 190,270 C184,270 182,262 182,254 C181,246 180,238 180,232 "
    "C176,216 170,200 166,186 C162,176 158,164 156,152 C154,142 152,132 150,124 C148,140 146,156 144,170 "
    "C142,182 142,192 146,204 C150,216 152,232 150,250 C148,272 144,292 140,310 C139,318 139,326 140,334 "
    "C143,352 143,370 138,392 C136,402 135,410 136,418 C140,424 146,428 146,432 C146,436 140,438 130,438 "
    "L114,438 C112,430 113,422 114,416 C112,400 108,384 108,366 C108,350 110,338 110,330 C110,320 108,312 106,304 "
    "C104,286 102,264 101,248 L100,246 Z"
)

# (muscle, path, fibre angle)
FRONT = [
    ("NECK", "M114,48 C112,56 108,64 103,72 L100,72 L100,69 C105,62 109,55 111,48 Z", 115),
    ("TRAPS", "M113,62 C122,68 136,72 150,76 C140,78 128,78 116,76 C114,72 113,67 113,62 Z", 160),
    ("SHOULDERS", "M138,80 C148,76 160,80 166,90 C170,98 170,108 168,118 C162,112 156,104 150,98 C144,92 140,86 138,80 Z", 70),
    ("SHOULDERS", "M166,90 C172,96 176,106 176,118 C176,126 174,132 171,138 C170,130 169,124 168,118 C170,108 170,98 166,90 Z", 85),
    ("CHEST", "M102,80 C114,77 130,78 140,82 C146,86 150,92 150,98 C136,96 118,96 102,98 Z", 165),
    ("CHEST", "M102,100 C118,98 136,98 150,100 C152,108 150,116 144,122 C134,130 116,132 102,128 Z", 10),
    ("BICEPS", "M152,118 C160,116 168,122 171,134 C174,146 172,158 166,166 C160,162 156,152 154,142 C152,134 151,126 152,118 Z", 78),
    ("BICEPS", "M171,138 C175,146 176,156 174,166 L168,170 C172,160 173,150 171,138 Z", 80),
    ("FOREARMS", "M168,172 C176,172 184,182 189,196 C192,206 193,216 192,224 C186,212 178,198 172,188 C168,182 166,176 168,172 Z", 65),
    ("FOREARMS", "M162,176 C168,184 176,198 182,212 C185,220 186,226 184,232 L178,232 C174,218 168,204 164,192 C161,186 160,180 162,176 Z", 68),
    ("ABS", "M102,134 C108,132 114,132 118,134 L118,150 C113,151 107,151 102,151 Z", 90),
    ("ABS", "M102,155 C107,154 113,154 118,155 L118,171 C113,172 107,172 102,172 Z", 90),
    ("ABS", "M102,176 C107,175 113,175 118,176 L118,192 C113,193 107,193 102,193 Z", 90),
    ("ABS", "M102,197 C107,196 113,196 117,197 C117,214 112,230 102,240 Z", 90),
    ("OBLIQUES", "M121,136 C130,132 140,134 145,142 C146,160 144,178 142,194 C138,206 130,216 121,222 C122,196 122,164 121,136 Z", 125),
    ("OBLIQUES", "M146,126 C150,126 152,130 150,134 L143,136 Z", 150),
    ("OBLIQUES", "M146,138 C150,138 151,142 149,146 L143,148 Z", 150),
    ("ABDUCTORS", "M144,206 C150,212 152,224 150,236 C146,230 142,222 138,216 C140,212 142,208 144,206 Z", 100),
    ("ADDUCTORS", "M101,248 C106,242 112,240 117,244 C116,258 112,272 106,282 C104,270 102,260 101,248 Z", 110),
    ("QUADS", "M124,232 C130,228 136,230 138,238 C140,258 138,280 133,300 C130,304 126,304 124,300 C122,280 122,256 124,232 Z", 92),
    ("QUADS", "M139,236 C146,240 150,256 148,276 C146,292 142,304 136,312 C138,296 141,276 140,256 C140,248 139,242 139,236 Z", 100),
    ("QUADS", "M110,282 C114,276 120,276 122,286 C123,296 122,306 118,312 C112,312 108,306 108,298 C108,292 108,286 110,282 Z", 70),
    ("QUADS", "M118,244 C121,250 122,262 121,276 C118,272 115,268 112,266 C114,258 116,250 118,244 Z", 80),
    ("CALVES", "M110,338 C114,332 120,334 121,344 C122,360 120,374 116,384 C112,378 109,364 108,352 C108,346 108,342 110,338 Z", 88),
    ("CALVES", "M126,336 C132,334 138,340 139,352 C140,368 136,384 130,398 C128,388 126,374 125,360 C124,350 124,342 126,336 Z", 95),
    ("CALVES", "M139,354 C142,364 141,378 137,388 L134,390 C137,378 139,366 139,354 Z", 95),
]

BACK = [
    ("TRAPS", "M100,52 C106,58 112,64 116,66 C126,70 138,72 150,76 C140,80 128,82 116,84 C110,80 104,76 100,74 Z", 160),
    ("TRAPS", "M100,76 C106,80 114,84 124,86 C134,88 142,90 146,94 C136,104 124,120 114,140 C108,150 104,156 100,160 Z", 125),
    ("SHOULDERS", "M146,80 C158,78 168,86 172,98 C174,108 172,118 168,124 C162,114 156,104 150,96 C147,90 145,84 146,80 Z", 110),
    ("UPPER_BACK", "M126,96 C134,92 142,94 146,100 C148,110 144,118 136,122 C130,124 124,120 122,114 C120,106 122,100 126,96 Z", 20),
    ("UPPER_BACK", "M136,124 C142,122 148,124 150,130 C148,136 142,140 136,140 C132,136 132,128 136,124 Z", 30),
    ("LATS", "M116,142 C126,132 138,134 148,138 C150,152 148,170 142,186 C134,198 122,206 110,210 C108,190 110,164 116,142 Z", 60),
    ("LOWER_BACK", "M101,160 C106,164 110,176 112,192 C113,206 111,218 106,226 L101,226 Z", 90),
    ("TRICEPS", "M150,104 C156,104 160,110 162,120 C164,134 164,148 160,160 C156,152 153,140 152,128 C151,118 150,110 150,104 Z", 85),
    ("TRICEPS", "M162,104 C170,106 175,116 176,128 C177,140 174,150 168,158 C166,146 165,132 164,120 C163,112 162,108 162,104 Z", 80),
    ("FOREARMS", "M166,170 C174,172 182,184 188,198 C192,210 193,220 192,228 L184,232 C180,216 174,202 168,190 C164,182 163,174 166,170 Z", 66),
    ("ABDUCTORS", "M128,212 C138,206 148,208 150,218 C150,226 146,232 140,234 C134,230 128,224 128,212 Z", 120),
    ("GLUTES", "M101,228 C110,220 124,220 136,226 C146,232 152,244 150,258 C146,270 134,276 120,276 C110,276 104,272 101,268 Z", 140),
    ("ADDUCTORS", "M101,272 C106,276 112,278 114,284 C112,296 108,306 104,312 C102,300 101,288 101,272 Z", 100),
    ("HAMSTRINGS", "M114,284 C118,280 124,282 125,290 C126,306 124,322 120,332 C114,330 110,322 108,312 C110,302 112,292 114,284 Z", 92),
    ("HAMSTRINGS", "M128,282 C136,278 146,282 148,292 C148,308 142,322 134,332 C130,332 127,328 126,322 C127,308 127,294 128,282 Z", 98),
    ("CALVES", "M108,342 C112,334 120,334 121,344 C122,358 120,372 116,380 C110,374 106,362 106,352 C106,348 106,344 108,342 Z", 88),
    ("CALVES", "M124,342 C128,334 136,336 139,346 C140,358 137,370 131,380 C127,374 124,364 123,354 C123,350 123,346 124,342 Z", 92),
    ("CALVES", "M114,384 C118,386 124,386 130,384 C130,394 126,404 122,412 L118,412 C116,402 114,394 114,384 Z", 90),
]

BODY_TOP, BODY_BOTTOM, OUTLINE = "#565C66", "#3D4249", "#2A2E34"
IDLE_A, IDLE_B, SEAM = "#6E747E", "#585E67", "#32363C"
HOT_LOW, HOT_HIGH = (0x8E, 0x1F, 0x26), (0xE8, 0x30, 0x3A)


def mirror(d):
    return re.sub(r"(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)", lambda m: f"{200 - float(m.group(1)):g},{m.group(2)}", d)


def heat(v):
    c = tuple(int(HOT_LOW[i] + (HOT_HIGH[i] - HOT_LOW[i]) * v) for i in range(3))
    return "#%02x%02x%02x" % c


def svg(intensity, fname):
    defs = [f'<linearGradient id="body" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{BODY_TOP}"/><stop offset="1" stop-color="{BODY_BOTTOM}"/></linearGradient>',
            '<linearGradient id="shade" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".16"/>'
            '<stop offset=".55" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".22"/></linearGradient>']
    angles = sorted({a for _, _, a in FRONT + BACK} | {180 - a for _, _, a in FRONT + BACK})
    for a in angles:
        defs.append(f'<pattern id="f{a}" width="3.2" height="3.2" patternUnits="userSpaceOnUse" patternTransform="rotate({a})">'
                    f'<line x1="0" y1="0" x2="3.2" y2="0" stroke="#000" stroke-opacity=".16" stroke-width=".6"/></pattern>')
    parts = []
    for ox, muscles in ((0, FRONT), (220, BACK)):
        parts.append(f'<g transform="translate({ox},0)">')
        both = SILHOUETTE + " " + mirror(SILHOUETTE)
        parts.append(f'<path d="{both}" fill="url(#body)"/>')
        for m, d, a in muscles:
            for dd, ang in ((d, a), (mirror(d), 180 - a)):
                v = intensity.get(m, 0)
                fill = heat(v) if v > 0 else IDLE_A
                parts.append(f'<path d="{dd}" fill="{fill}"/><path d="{dd}" fill="url(#f{ang})"/><path d="{dd}" fill="url(#shade)"/>'
                             f'<path d="{dd}" fill="none" stroke="{SEAM}" stroke-width="1.1" stroke-linejoin="round"/>')
        parts.append('</g>')
    s = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 420 440" width="840" height="880" style="background:#282D34">'
         f'<defs>{"".join(defs)}</defs>{"".join(parts)}</svg>')
    open(fname, "w").write(s)


def kotlin(fname):
    def lst(name, items):
        rows = [f'        P(Muscle.{m}, "{d}", {a}f),' for m, d, a in items]
        return f"    val {name} = listOf(\n" + "\n".join(rows) + "\n    )\n"
    out = ("package com.liftlog.app.ui.components\n\n"
           "import com.liftlog.app.data.Muscle\n\n"
           "/** Generated by tools/anatomy.py: 200 x 440 box, right half only, mirrored at draw time. */\n"
           "internal object AnatomyPaths {\n"
           "    class P(val muscle: Muscle, val d: String, val fibreAngle: Float)\n\n"
           f'    const val silhouette = "{SILHOUETTE}"\n\n'
           + lst("front", FRONT) + lst("back", BACK) + "}\n")
    open(fname, "w").write(out)


if __name__ == "__main__":
    outdir = sys.argv[1]
    svg({"CHEST": 1.0, "TRICEPS": 0.45, "SHOULDERS": 0.45}, os.path.join(outdir, "preview_bench.svg"))
    allm = sorted({m for m, _, _ in FRONT + BACK})
    svg({m: (i % 4 + 1) / 4 for i, m in enumerate(allm)}, os.path.join(outdir, "preview_all.svg"))
    if len(sys.argv) > 2:
        kotlin(sys.argv[2])
