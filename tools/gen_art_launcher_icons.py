"""Generates the colour launcher icons (Sunset, Aurora, Ocean, Gold, Neon, Rainbow).

Usage: python tools/gen_art_launcher_icons.py app/src/main/res
Each icon is an adaptive icon built from the same Carbon mark as the default icon. To add one,
add an entry to `icons`, an <activity-alias> in AndroidManifest.xml, a LauncherIconOption and
its alias in LauncherIconManager, and a preview in ThemeSettingsScreen.
"""
import os, sys
RES = sys.argv[1]
MARK = "M400.93,274.96 L636.21,274.96 L708.02,362.25 L400.93,362.25 L400.93,660.00 L708.02,660.00 L636.21,749.04 L315.98,749.04 L315.98,362.25 Z"
HDR = '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="1024"
    android:viewportHeight="1024">
'''
def grad(stops, x0, y0, x1, y1):
    items = "\n".join(f'                <item android:offset="{o}" android:color="{c}" />' for o, c in stops)
    return f'''        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="{x0}" android:startY="{y0}" android:endX="{x1}" android:endY="{y1}">
{items}
            </gradient>
        </aapt:attr>
'''
def gradStroke(stops, x0, y0, x1, y1):
    return grad(stops, x0, y0, x1, y1).replace("android:fillColor", "android:strokeColor")
def path(d, fill=None, gradient=None, extra=""):
    if gradient:
        return f'    <path android:pathData="{d}"{extra}>\n{gradient}    </path>\n'
    return f'    <path android:pathData="{d}" android:fillColor="{fill}"{extra} />\n'
FULL = "M0,0h1024v1024h-1024z"

icons = {
  # Warm sunset gradient plate, white mark.
  "sunset": dict(
    bg=path(FULL, gradient=grad([(0, "#FFFFC857"), (0.35, "#FFFF6B3D"), (0.7, "#FFE8306E"), (1, "#FF8E3BD9")], 0, 1024, 1024, 0)),
    fg=path(MARK, "#FFFFFFFF")),
  # Teal -> blue -> violet aurora, white mark.
  "aurora": dict(
    bg=path(FULL, gradient=grad([(0, "#FF00C9A7"), (0.5, "#FF4D7CFE"), (1, "#FFA855F7")], 0, 0, 1024, 1024)),
    fg=path(MARK, "#FFFFFFFF")),
  # Bright to deep ocean blue, white mark.
  "ocean": dict(
    bg=path(FULL, gradient=grad([(0, "#FF00C6FB"), (1, "#FF005BEA")], 512, 0, 512, 1024)),
    fg=path(MARK, "#FFFFFFFF")),
  # Black plate, brushed-gold mark.
  "gold": dict(
    bg=path(FULL, gradient=grad([(0, "#FF2A2A2A"), (1, "#FF0B0B0B")], 512, 0, 512, 1024)),
    fg=path(MARK, gradient=grad([(0, "#FFFFE9A8"), (0.45, "#FFE0B13C"), (1, "#FF8C6510")], 316, 275, 708, 749))),
  # Ink plate, cyan -> magenta mark with a soft glow stroke.
  "neon": dict(
    bg=path(FULL, "#FF0A0A16"),
    fg=path(MARK, gradient=gradStroke([(0, "#5500F0FF"), (1, "#55FF2BD6")], 316, 275, 708, 749),
            extra=' android:strokeWidth="34" android:strokeLineJoin="round" android:fillColor="#00000000"')
       + path(MARK, gradient=grad([(0, "#FF00F0FF"), (1, "#FFFF2BD6")], 316, 275, 708, 749))),
  # Six-stripe rainbow plate, white mark with a hairline so it reads on yellow.
  "rainbow": dict(
    bg="".join(path(f"M0,{i*1024/6:.2f}h1024v{1024/6+1:.2f}h-1024z", c) for i, c in enumerate(
        ["#FFE40303", "#FFFF8C00", "#FFFFED00", "#FF008026", "#FF004DFF", "#FF750787"])),
    fg=path(MARK, "#FFFFFFFF", extra=' android:strokeColor="#40000000" android:strokeWidth="10" android:strokeLineJoin="round"')),
}
for name, art in icons.items():
    for layer in ("bg", "fg"):
        fn = f"ic_launcher_{name}_{'background' if layer == 'bg' else 'foreground'}.xml"
        with open(os.path.join(RES, "drawable", fn), "w", encoding="utf-8", newline="\n") as f:
            f.write(HDR + art[layer] + "</vector>\n")
    adaptive = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- No monochrome layer on purpose: a colour icon the user picked stays in colour even with
     themed icons turned on. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_{name}_background" />
    <foreground android:drawable="@drawable/ic_launcher_{name}_foreground" />
</adaptive-icon>
'''
    for suffix in ("", "_round"):
        with open(os.path.join(RES, "mipmap-anydpi-v26", f"ic_launcher_{name}{suffix}.xml"), "w", encoding="utf-8", newline="\n") as f:
            f.write(adaptive)
print("generated", len(icons))
