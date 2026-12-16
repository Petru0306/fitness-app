#!/usr/bin/env python3
"""
The app's logo: a crested Greek helmet seen from behind, a braid bound in gold vertebrae down the
back, on blue fog (an original drawing, in the mood of the film, not taken from it). Drawn here once
as path data in a 100 x 100 design space, and written out as
  - the Android adaptive launcher icon (vector foreground, background, monochrome),
  - the Compose ImageVector used inside the app (ui/theme/OdysseyLogo.kt),
  - an SVG (ops/branding/logo.svg) and a layer list that RenderIcon.java turns into PNGs
    (the iOS app icon, previews).
Run from the repository root:  python3 ops/branding/generate_logo.py && java ops/branding/RenderIcon.java
Everything generated is committed; edit this file, not the outputs.
"""
import math
import os

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

# Palette: bronze as in ui/theme/Tokens.kt; steel, night and fog are the logo's own.
GOLD_LIGHT = "E3C478"
GOLD = "C9A24A"
GOLD_DEEP = "9A7428"
ENGRAVE = "3B2C10"
STEEL_LIGHT = "3E566C"
STEEL = "26364A"
STEEL_EDGE = "6F8CA6"
HAIR = "07090C"
HAIR_STRAND = "26323F"
CLOAK = "0F161E"
CLOAK_LIGHT = "1A2531"
FOG = "4C6A85"   # backdrop centre (launcher background, in-app medallion)
NIGHT = "0F1822"  # backdrop edge

# Seen from behind: the helmet's back, a horsehair crest, a cloak collar, and the braid of hair
# down the back bound in gold vertebrae (the "spine" of the journey).
CREST_CENTER = (50, 40)


def polar(r, deg):
    a = math.radians(deg)
    return CREST_CENTER[0] + r * math.cos(a), CREST_CENTER[1] - r * math.sin(a)


def crest():
    """A tall mane of horsehair over the top of the helmet, highest in the middle, ragged at the edge."""
    n = 61
    outer = []
    for i in range(n):
        u = i / (n - 1)
        deg = 170 - u * 160
        r = 20 + 17.5 * math.sin(math.pi * u) ** 0.6 + (1.1 if i % 2 == 0 else -0.9) + 0.9 * math.sin(i * 2.7)
        outer.append(polar(r, deg))
    inner = [polar(19.5, 170 - i * (160 / 12)) for i in range(13)]
    pts = outer + inner[::-1]
    return "M" + " L".join("%.2f,%.2f" % p for p in pts) + " Z"


def crest_strands():
    """Lighter hairs combed up through the mane."""
    lines = []
    for i in range(1, 40):
        u = i / 40
        deg = 168 - u * 156
        r1 = 20 + 15 * math.sin(math.pi * u) ** 0.6 + 1.2 * math.sin(i * 2.3)
        r0 = 20.5 + (r1 - 20.5) * (0.25 + 0.2 * (0.5 + 0.5 * math.sin(i * 1.7)))
        (x0, y0), (x1, y1) = polar(r0, deg), polar(r1, deg + 1.2 * math.sin(i))
        lines.append("M%.2f,%.2f L%.2f,%.2f" % (x0, y0, x1, y1))
    return " ".join(lines)


def vertebra(cx, cy, w, h):
    """A vertebra seen from behind: transverse processes swept up, a knobbed body, a short spinous tip."""
    def p(dx, dy):
        return "%.2f,%.2f" % (cx + dx * w, cy + dy * h)
    return (f"M{p(-0.5, -0.22)} C{p(-0.44, -0.5)} {p(-0.3, -0.52)} {p(-0.19, -0.4)} "
            f"C{p(-0.1, -0.54)} {p(0.1, -0.54)} {p(0.19, -0.4)} "
            f"C{p(0.3, -0.52)} {p(0.44, -0.5)} {p(0.5, -0.22)} "
            f"C{p(0.42, 0.02)} {p(0.3, 0.02)} {p(0.21, 0.06)} "
            f"C{p(0.2, 0.32)} {p(0.11, 0.5)} {p(0, 0.5)} "
            f"C{p(-0.11, 0.5)} {p(-0.2, 0.32)} {p(-0.21, 0.06)} "
            f"C{p(-0.3, 0.02)} {p(-0.42, 0.02)} {p(-0.5, -0.22)} Z")


def _vertebrae():
    out, y = [], 24.5
    for i in range(8):
        w, h = 22 - i * 1.9, 10.4 - i * 0.7
        out.append((50, y + h / 2, w, h))
        y += h * 0.86
    return out


VERTEBRAE = _vertebrae()
SPINE = " ".join(vertebra(*v) for v in VERTEBRAE)
# Engraved seam across each vertebra (where the body meets the processes).
SPINE_SEAMS = " ".join(
    "M%.2f,%.2f Q%.2f,%.2f %.2f,%.2f" % (cx - 0.19 * w, cy - 0.2 * h, cx, cy - 0.02 * h, cx + 0.19 * w, cy - 0.2 * h)
    for cx, cy, w, h in VERTEBRAE)

CREST = crest()
CREST_STRANDS = crest_strands()
HELMET = ("M50,18 C35,18 28.5,30 28.5,45 C28.5,56 27,64 21,72 Q50,80 79,72 "
          "C73,64 71.5,56 71.5,45 C71.5,30 65,18 50,18 Z")
# Raised bands over the dome and the flare of the neck guard, catching the light.
HELMET_BANDS = "M30,35 C38,27.5 62,27.5 70,35 M28.5,44 C38,37 62,37 71.5,44"
NECK_EDGE = "M22.5,71 Q50,78.5 77.5,71"
BRAID = "M46,21 Q50,16.5 54,21 C55,45 56,68 55,78 C54,88 52,94 50,99 C48,94 46,88 45,78 C44,68 45,45 46,21 Z"
CLOAK_PATH = ("M6,100 C8,87 18,78 30,74 Q50,82 70,74 C82,78 92,87 94,100 Z")

# Layers, bottom to top: (kind, color, clip, path, stroke width)
#   clip "left": only the left half (x < 50) — the lit side.
LAYERS = [
    ("fill", HAIR, None, CREST, 0),
    ("stroke", HAIR_STRAND, None, CREST_STRANDS, 0.8),
    ("fill", CLOAK, None, CLOAK_PATH, 0),
    ("fill", CLOAK_LIGHT, "left", CLOAK_PATH, 0),
    ("fill", STEEL, None, HELMET, 0),
    ("fill", STEEL_LIGHT, "left", HELMET, 0),
    ("stroke", STEEL_EDGE, None, HELMET_BANDS, 1.1),
    ("stroke", STEEL_EDGE, None, NECK_EDGE, 1.0),
    ("fill", HAIR, None, BRAID, 0),
    ("fill", GOLD_DEEP, None, SPINE, 0),
    ("fill", GOLD, "left", SPINE, 0),
    ("stroke", ENGRAVE, None, SPINE_SEAMS, 0.7),
]

# In the app the logo sits on a dark screen, so it is drawn as a medallion: a fog-blue disc,
# everything clipped to it. The launcher icons have their own (same) background instead.
MEDALLION_SCALE = 0.84
MEDALLION_DY = 6
DISC = "M50,1 C77.06,1 99,22.94 99,50 C99,77.06 77.06,99 50,99 C22.94,99 1,77.06 1,50 C1,22.94 22.94,1 50,1 Z"

# Android adaptive icon: 108 x 108, everything important inside the central 66 circle.
ICON_SCALE = 0.60
ICON_OFFSET = (108 - 100 * ICON_SCALE) / 2


def write(path, text):
    full = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w", newline="\n") as f:
        f.write(text)


def android_paths(monochrome):
    out = []
    for kind, color, clip, data, width in LAYERS:
        if monochrome and (clip or kind == "stroke"):
            continue  # one silhouette: no lighting, no engraving
        paint = "#FF000000" if monochrome else "#FF" + color
        if kind == "fill":
            attrs = f'android:fillColor="{paint}"'
        else:
            attrs = (f'android:strokeColor="{paint}" android:strokeWidth="{width}" '
                     f'android:strokeLineCap="round" android:strokeLineJoin="round"')
        if clip == "left":
            out.append('        <group>\n'
                       '            <clip-path android:pathData="M0,0 L50,0 L50,100 L0,100 Z" />\n'
                       f'            <path {attrs}\n                android:pathData="{data}" />\n'
                       '        </group>')
        else:
            out.append(f'        <path {attrs}\n            android:pathData="{data}" />')
    return "\n".join(out)


def android_vector(monochrome):
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by ops/branding/generate_logo.py — do not edit. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group
        android:scaleX="{ICON_SCALE}"
        android:scaleY="{ICON_SCALE}"
        android:translateX="{ICON_OFFSET}"
        android:translateY="{ICON_OFFSET + 1.5}">
{android_paths(monochrome)}
    </group>
</vector>
"""


ANDROID_BACKGROUND = f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by ops/branding/generate_logo.py — do not edit. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:pathData="M0,0 L108,0 L108,108 L0,108 Z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="radial"
                android:centerX="54"
                android:centerY="44"
                android:gradientRadius="76">
                <item android:offset="0" android:color="#FF{FOG}" />
                <item android:offset="1" android:color="#FF{NIGHT}" />
            </gradient>
        </aapt:attr>
    </path>
</vector>
"""

ADAPTIVE = """<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by ops/branding/generate_logo.py — do not edit. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
"""


def kotlin_logo():
    def kpath(kind, color, data, width, tint):
        fill = "tint ?: SolidColor(Color(0xFF%s))" % color if tint else "SolidColor(Color(0xFF%s))" % color
        if kind == "fill":
            return f'            addPath(pathData = addPathNodes("{data}"), fill = {fill})'
        return (f'            addPath(pathData = addPathNodes("{data}"), stroke = {fill}, strokeLineWidth = {width}f,\n'
                f'                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)')

    full, mono = [], []
    for kind, color, clip, data, width in LAYERS:
        line = kpath(kind, color, data, width, False)
        if clip == "left":
            line = ('            group(clipPathData = addPathNodes("M0,0 L50,0 L50,100 L0,100 Z")) {\n    '
                    + line + "\n            }")
        full.append(line)
        if not clip and kind == "fill":
            mono.append(kpath(kind, color, data, width, True))
    return f"""// Generated by ops/branding/generate_logo.py — do not edit.
package com.odyssey.fitnessapp.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/** The helmet from behind, as on the launcher icon, in a round medallion of blue fog. */
val OdysseyHelmet: ImageVector by lazy {{
    ImageVector.Builder("OdysseyHelmet", 100.dp, 100.dp, 100f, 100f).apply {{
        group(clipPathData = addPathNodes("{DISC}")) {{
            addPath(
                pathData = addPathNodes("{DISC}"),
                fill = Brush.radialGradient(listOf(Color(0xFF{FOG}), Color(0xFF{NIGHT})), Offset(50f, 38f), 62f),
            )
            group(pivotX = 50f, pivotY = 50f, scaleX = {MEDALLION_SCALE}f, scaleY = {MEDALLION_SCALE}f, translationY = {MEDALLION_DY}f) {{
{chr(10).join("    " + l.replace(chr(10), chr(10) + "    ") for l in full)}
            }}
        }}
    }}.build()
}}

/** The helmet, crest and shoulders as one silhouette, in [tint] (or bronze): small sizes, watermarks, empty states. */
fun odysseyHelmetSilhouette(tint: Brush? = null): ImageVector =
    ImageVector.Builder("OdysseyHelmetSilhouette", 100.dp, 100.dp, 100f, 100f).apply {{
{chr(10).join(mono)}
    }}.build()
"""


def svg():
    body = []
    for kind, color, clip, data, width in LAYERS:
        clip_attr = ' clip-path="url(#left)"' if clip else ""
        if kind == "fill":
            body.append(f'  <path d="{data}" fill="#{color}"{clip_attr}/>')
        else:
            body.append(f'  <path d="{data}" fill="none" stroke="#{color}" stroke-width="{width}" '
                        f'stroke-linecap="round" stroke-linejoin="round"{clip_attr}/>')
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">\n'
            '  <defs>\n'
            '    <clipPath id="left"><rect x="0" y="0" width="50" height="100"/></clipPath>\n'
            f'    <clipPath id="disc"><path d="{DISC}"/></clipPath>\n'
            f'    <radialGradient id="fog" cx="50" cy="38" r="62" gradientUnits="userSpaceOnUse">'
            f'<stop offset="0" stop-color="#{FOG}"/><stop offset="1" stop-color="#{NIGHT}"/></radialGradient>\n'
            '  </defs>\n'
            '  <g clip-path="url(#disc)">\n'
            f'  <path d="{DISC}" fill="url(#fog)"/>\n'
            f'  <g transform="translate(0 {MEDALLION_DY}) translate(50 50) scale({MEDALLION_SCALE}) translate(-50 -50)">\n'
            + "\n".join(body) + "\n  </g>\n  </g>\n</svg>\n")


def layers_txt():
    return "\n".join(f"{kind}\t{color}\t{clip or '-'}\t{width}\t{data}" for kind, color, clip, data, width in LAYERS) + "\n"


res = "mobile/androidApp/src/main/res/"
write(res + "drawable/ic_launcher_foreground.xml", android_vector(False))
write(res + "drawable/ic_launcher_monochrome.xml", android_vector(True))
write(res + "drawable/ic_launcher_background.xml", ANDROID_BACKGROUND)
write(res + "mipmap-anydpi-v26/ic_launcher.xml", ADAPTIVE)
write(res + "mipmap-anydpi-v26/ic_launcher_round.xml", ADAPTIVE)
write("mobile/shared/src/commonMain/kotlin/com/odyssey/fitnessapp/ui/theme/OdysseyLogo.kt", kotlin_logo())
write("ops/branding/logo.svg", svg())
write("ops/branding/layers.txt", layers_txt())
print("generated")
