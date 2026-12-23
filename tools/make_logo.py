"""Draws the Gloss logo as Android vector drawables from the Libre Caslon Display "g". Needs fonttools."""
import os
from fontTools.misc.transform import Transform
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

RES = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")
INK, LILAC, GREEN = "#FF1A1718", "#FFDAC9FB", "#FFCBEAB6"
font = TTFont(os.path.join(RES, "font", "caslon.ttf"))
glyphs = font.getGlyphSet()
name = font.getBestCmap()[ord("g")]
k = 74 / font["head"].unitsPerEm
pen = SVGPathPen(glyphs, lambda v: f"{v:.2f}".rstrip("0").rstrip("."))
glyphs[name].draw(TransformPen(pen, Transform(k, 0, 0, -k, 46 - glyphs[name].width * k / 2, 67)))
G = f'<path android:fillColor="{INK}" android:pathData="{pen.getCommands()}"/>'
BAR = f'<path android:fillColor="{GREEN}" android:pathData="M{{x}} 46H74V67H{{x}}Z"/>'
LINE = f'<path android:strokeColor="{INK}" android:strokeWidth="1.8" android:pathData="M80 {{a}}V{{b}}"/>'


def vector(size, body):
    return (f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{size}dp" '
            f'android:height="{size}dp" android:viewportWidth="100" android:viewportHeight="100">\n{body}\n</vector>\n')


def save(path, text):
    with open(os.path.join(RES, path), "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


bg = f'<path android:fillColor="{LILAC}" android:pathData="M0 0H100V100H0Z"/>'
save("drawable/logo.xml", vector(48, "\n".join([bg, BAR.format(x=0), LINE.format(a=0, b=100), G])))
# Adaptive icon: art scaled into the safe zone; bar and line run past the edges so any mask crops them cleanly.
art = "\n".join([BAR.format(x=-60), LINE.format(a=-60, b=160), G])
save("drawable/ic_launcher_foreground.xml", vector(
    108, f'<group android:pivotX="50" android:pivotY="50" android:scaleX="0.62" android:scaleY="0.62">\n{art}\n</group>'))
mono = "\n".join([LINE.format(a=-60, b=160), G])
save("drawable/ic_launcher_monochrome.xml", vector(
    108, f'<group android:pivotX="50" android:pivotY="50" android:scaleX="0.62" android:scaleY="0.62">\n{mono}\n</group>'))


def word_path(text, size):
    """The outline of a word with its baseline at y = size, and its width."""
    scale, x, pen = size / font["head"].unitsPerEm, 0, SVGPathPen(glyphs, lambda v: f"{v:.2f}".rstrip("0").rstrip("."))
    for char in text:
        glyph = glyphs[font.getBestCmap()[ord(char)]]
        glyph.draw(TransformPen(pen, Transform(scale, 0, 0, -scale, x, size)))
        x += glyph.width * scale
    return pen.getCommands(), x


# Widget art follows light and dark mode through the colour resources.
def themed(body):
    return body.replace(INK, "@color/ink").replace(GREEN, "@color/green")


save("drawable/widget_mark.xml", themed(
    '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="35dp" android:height="42dp" '
    'android:viewportWidth="83" android:viewportHeight="100">\n'
    + "\n".join([BAR.format(x=0), LINE.format(a=0, b=100), G]) + "\n</vector>\n"))
path, width = word_path("halcyon", 58)
save("drawable/widget_sample_word.xml", themed(
    f'<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:tools="http://schemas.android.com/tools" '
    f'tools:ignore="VectorPath" android:width="{width:.0f}dp" android:height="76dp" '
    f'android:viewportWidth="{width:.2f}" android:viewportHeight="76">\n'
    f'<path android:fillColor="{INK}" android:pathData="{path}"/>\n</vector>\n'))
