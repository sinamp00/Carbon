"""Makes what the XP design needs: its typeface and its wallpaper.

The typeface, Carbon Luna, is DejaVu Sans (free licence, see NOTICE) drawn narrower, cut down to the letters
the app uses, under a name of its own. The wallpaper is painted here out of noise: a sky, clouds and a hill.
Run from the repository's root: python tools/xp_art.py <folder with DejaVuSans.ttf and DejaVuSans-Bold.ttf>
"""
import os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import GlyphCoordinates

RES = 'shared/src/commonMain/composeResources/'
LETTERS = (list(range(0x20, 0x250)) + list(range(0x400, 0x460)) + list(range(0x600, 0x700)) + list(range(0xFB50, 0xFE00))
           + list(range(0xFE70, 0xFF00)) + list(range(0x2010, 0x2070)) + [0x20AC, 0x2116, 0x2122, 0x2190, 0x2191, 0x2192, 0x2193, 0x2212, 0x2713, 0x25CF, 0x25CC, 0x25B2, 0x25BC])


def font(src, out, style, narrow):
    f = TTFont(src)
    o = subset.Options(layout_features=['*'], name_IDs=['*'], notdef_outline=True, hinting=False)
    s = subset.Subsetter(o); s.populate(unicodes=LETTERS); s.subset(f)
    glyf = f['glyf']
    for g in f.getGlyphOrder():
        gl = glyf[g]
        if gl.isComposite():
            for c in gl.components: c.x = round(c.x * narrow)
        elif gl.numberOfContours > 0:
            gl.coordinates = GlyphCoordinates([(round(x * narrow), y) for x, y in gl.coordinates])
        gl.recalcBounds(glyf)
        w, l = f['hmtx'][g]; f['hmtx'][g] = (round(w * narrow), round(l * narrow))

    def scale(v):
        if v is not None:
            for k in ('XPlacement', 'XAdvance'):
                if hasattr(v, k): setattr(v, k, round(getattr(v, k) * narrow))
    def anchor(a):
        if a is not None: a.XCoordinate = round(a.XCoordinate * narrow)
    if 'GPOS' in f and f['GPOS'].table.LookupList:
        for lu in f['GPOS'].table.LookupList.Lookup:
            for st in lu.SubTable:
                st = getattr(st, 'ExtSubTable', st)
                n = type(st).__name__
                if n == 'PairPos':
                    if st.Format == 1:
                        for ps in st.PairSet:
                            for r in ps.PairValueRecord: scale(r.Value1); scale(r.Value2)
                    else:
                        for r1 in st.Class1Record:
                            for r2 in r1.Class2Record: scale(r2.Value1); scale(r2.Value2)
                elif n in ('MarkBasePos', 'MarkMarkPos'):
                    for m in (st.MarkArray if n == 'MarkBasePos' else st.Mark1Array).MarkRecord: anchor(m.MarkAnchor)
                    for b in (st.BaseArray.BaseRecord if n == 'MarkBasePos' else st.Mark2Array.Mark2Record):
                        for a in (b.BaseAnchor if n == 'MarkBasePos' else b.Mark2Anchor): anchor(a)
    for t in ('kern', 'FFTM', 'GDEF_', 'MATH'):
        if t in f: del f[t]
    f['name'].names = [n for n in f['name'].names if n.nameID in (0, 13, 14)]
    for i, v in ((1, 'Carbon Luna'), (2, style), (3, 'CarbonLuna-' + style), (4, 'Carbon Luna ' + style), (6, 'CarbonLuna-' + style)):
        f['name'].setName(v, i, 3, 1, 0x409)
    f['hhea'].advanceWidthMax = max(w for w, _ in f['hmtx'].metrics.values())
    f.save(out); print(out, os.path.getsize(out))


def noise(w, h, cell, seed, stretch=1.0):
    r = np.random.default_rng(seed)
    gw, gh = int(w / (cell * stretch)) + 3, int(h / cell) + 3
    g = Image.fromarray((r.random((gh, gw)) * 255).astype('uint8'))
    big = g.resize((int(gw * cell * stretch), int(gh * cell)), Image.BICUBIC)
    return np.asarray(big, 'float32')[:h, :w] / 255


def fbm(w, h, cell, seed, stretch=1.0, octaves=6):
    out = np.zeros((h, w), 'float32'); a, total = 1.0, 0.0
    for k in range(octaves):
        c = max(cell / 2 ** k, 1.5)
        out += a * noise(w, h, c, seed + k, stretch); total += a; a *= 0.55
    return out / total


def mix(a, b, t): return a + (b - a) * t[..., None]


def wallpaper(out):
    W, H = 900, 1950
    y = np.linspace(0, 1, H, dtype='float32')[:, None] * np.ones((1, W), 'float32')
    x = np.linspace(0, 1, W, dtype='float32')[None, :] * np.ones((H, 1), 'float32')
    hor = 0.66
    t = np.clip(y / hor, 0, 1)
    c = lambda *v: np.array(v, 'float32')
    sky = mix(np.ones((H, W, 3), 'float32') * c(38, 92, 196), c(104, 160, 236), np.clip(t * 1.5, 0, 1))
    sky = mix(sky, c(190, 217, 248), np.clip((t - 0.55) / 0.45, 0, 1) ** 1.3)
    # Clouds: large soft masses torn by finer noise, thinner and flatter towards the horizon.
    warp = (fbm(W, H, 260, 5) - 0.5) * 0.20
    base = fbm(W, H, 330, 11, 1.7, 7)
    fine = fbm(W, H, 70, 31, 2.2, 5)
    d = base * 0.78 + fine * 0.30 + warp
    cover = np.clip((d - (0.565 - 0.05 * np.sin(y * 9 + 1))) / 0.17, 0, 1)
    cover = cover * cover * (3 - 2 * cover)
    light = np.clip(0.80 + (np.roll(d, 22, 0) - d) * -2.4, 0.72, 1.0)
    white = np.ones((H, W, 3), 'float32') * 255 * light[..., None]
    white[..., 2] = np.minimum(255, white[..., 2] * 1.03)
    img = mix(sky, white, cover * (0.93 - 0.25 * t))
    # The far ridge and the hill, lit from the left; the light on them moves with the clouds.
    def hill(top, a, b, seed, grain):
        nonlocal img
        depth = np.clip((y - top) / 0.34, 0, 1)
        g = fbm(W, H, 5, seed, 1.0, 3) - 0.5
        blades = np.asarray(Image.fromarray(((np.random.default_rng(seed).random((H, W))) * 255).astype('uint8')).filter(ImageFilter.GaussianBlur(0.8)), 'float32') / 255 - 0.5
        patch = fbm(W, H, 190, seed + 9, 2.6, 4) - 0.5
        col = mix(np.ones((H, W, 3), 'float32') * c(*a), c(*b), depth)
        col = col * (1 + patch * 0.62 + (g * 0.22 + blades * 0.75) * grain * (0.35 + depth))[..., None]
        edge = np.clip((y - top) * H / 1.6, 0, 1)
        img = mix(img, np.clip(col, 0, 255), edge)
    far = 0.655 - 0.022 * np.sin(x * 2.4 + 0.5) - 0.012 * np.sin(x * 5.1 + 2)
    hill(far, (96, 142, 74), (70, 120, 48), 71, 0.35)
    near = 0.735 - 0.085 * np.exp(-((x - 0.70) / 0.42) ** 2) - 0.01 * np.sin(x * 4)
    hill(near, (134, 188, 58), (58, 122, 24), 91, 1.0)
    im = Image.fromarray(np.clip(img, 0, 255).astype('uint8')).resize((720, 1560), Image.LANCZOS)
    im.save(out, quality=82, method=6); print(out, os.path.getsize(out))


def world(out):
    """The world as an atlas on a disc would show it: relief, deserts, ice, and shallow water round the coasts."""
    raw = open(RES + 'files/map/world.bin', 'rb').read()
    o = 4
    def u16():
        nonlocal o
        v = raw[o] | raw[o + 1] << 8; o += 2; return v
    W, H, K = 2048, 1024, 2
    land = Image.new('L', (W * K, H * K)); lines = Image.new('L', (W * K, H * K))
    dl, db = ImageDraw.Draw(land), ImageDraw.Draw(lines)
    ice = Image.new('L', (W, H)); di = ImageDraw.Draw(ice)
    for _ in range(u16()):
        code = raw[o:o + 2].decode(); o += 6
        n = raw[o]; o += 1
        for _ in range(n):
            pts = [(u16() / 65535 * W * K, u16() * 0.5 / 32767.5 * H * K) for _ in range(u16())]
            dl.polygon(pts, fill=255); db.line(pts + pts[:1], fill=255, width=2)
            if code in ('GL', 'AQ'): di.polygon([(x / K, y / K) for x, y in pts], fill=255)
    # The outlines were simplified one by one, so hair-wide cracks run between neighbours: close them.
    land = land.filter(ImageFilter.MaxFilter(7)).filter(ImageFilter.MinFilter(7))
    f = lambda im: np.asarray(im.resize((W, H), Image.LANCZOS), 'float32') / 255
    m, border = f(land), f(lines)
    blur = lambda im, r: np.asarray(Image.fromarray((im * 255).astype('uint8')).filter(ImageFilter.GaussianBlur(r)), 'float32') / 255
    wide, close = blur(m, 16), blur(m, 4)
    lat = np.linspace(90, -90, H, dtype='float32')[:, None] * np.ones((1, W), 'float32')
    lon = np.linspace(-180, 180, W, dtype='float32')[None, :] * np.ones((H, 1), 'float32')
    c = lambda *v: np.ones((H, W, 3), 'float32') * np.array(v, 'float32')
    rough = fbm(W, H, 90, 3, 1.4, 6); wob = (fbm(W, H, 60, 77, 1.2, 4) - 0.5)
    def zone(x0, x1, y0, y1, soft=5):
        a = np.clip((lon - x0) / soft + wob * 3, 0, 1) * np.clip((x1 - lon) / soft + wob * 3, 0, 1) * np.clip((lat - y0) / soft + wob * 3, 0, 1) * np.clip((y1 - lat) / soft + wob * 3, 0, 1)
        return a
    dry = np.zeros((H, W), 'float32')
    for z in ((-18, 40, 13, 32), (33, 62, 12, 37), (50, 76, 22, 46), (76, 114, 36, 47), (114, 146, -33, -18), (-118, -101, 24, 40), (12, 27, -30, -18), (-72, -67, -30, -15)): dry = np.maximum(dry, zone(*z))
    high = np.zeros((H, W), 'float32')
    for z in ((70, 104, 27, 38), (-79, -66, -50, 9), (-126, -105, 34, 62), (5, 16, 44.5, 48), (38, 50, 40.5, 44), (44, 57, 28, 38), (65, 77, 33, 42), (5, 17, 59, 69), (35, 42, 5, 14), (57, 62, 50, 68), (138, 162, 60, 70)): high = np.maximum(high, zone(*z, soft=3))
    a = np.abs(lat + wob * 9)
    col = mix(c(74, 128, 52), c(38, 98, 40), np.clip((14 - a) / 9, 0, 1))
    col = mix(col, c(104, 138, 74), np.clip((a - 46) / 12, 0, 1))
    col = mix(col, c(142, 154, 118), np.clip((a - 61) / 6, 0, 1))
    col = mix(col, c(216, 186, 128), dry * 0.94)
    col = mix(col, c(150, 122, 86), high * 0.55)
    # The light comes from the upper left, over noise that is steeper where the mountains are.
    fine = fbm(W, H, 20, 19, 1.2, 4)
    slope = lambda n: n - np.roll(np.roll(n, 2, 0), 2, 1)
    relief = slope(rough) * (0.5 + 1.3 * high) + slope(fine) * (0.16 + 0.75 * high)
    col = col * (1 + np.clip(relief * 5.2, -0.42, 0.42))[..., None]
    white = np.maximum(np.clip((a - 72) / 4, 0, 1), np.asarray(ice, 'float32') / 255)
    white = np.maximum(white, high * np.clip((fine - 0.56) * 7, 0, 1) * np.clip((np.maximum(a, zone(68, 104, 26, 42) * 60) - 40) / 8, 0, 1) * 0.85)
    col = mix(col, c(240, 246, 252) * (1 + np.clip(relief * 2, -0.12, 0.05))[..., None], white)
    col = mix(col, col * 0.52, border * 0.55)
    sea = mix(c(16, 50, 118), c(30, 86, 164), np.clip(fbm(W, H, 240, 55, 1.5, 4) * 1.6 - 0.4, 0, 1))
    sea = mix(sea, c(74, 146, 206), np.clip(wide * 1.7, 0, 1) * 0.55)
    sea = mix(sea, c(150, 208, 236), np.clip(close * 1.8, 0, 1) * 0.55)
    grid = np.zeros((H, W), 'float32'); grid[::int(H / 12), :] = 1; grid[:, ::int(W / 24)] = 1
    sea = mix(sea, c(170, 206, 240), blur(grid, 0.6) * 0.42)
    img = mix(sea, col, m)
    im = Image.fromarray(np.clip(img, 0, 255).astype('uint8')); im.save(out, quality=80, method=6); print(out, os.path.getsize(out)); return im


if __name__ == '__main__':
    font(os.path.join(sys.argv[1], 'DejaVuSans.ttf'), RES + 'font/carbonluna_regular.ttf', 'Regular', 0.89)
    font(os.path.join(sys.argv[1], 'DejaVuSans-Bold.ttf'), RES + 'font/carbonluna_bold.ttf', 'Bold', 0.86)
    wallpaper(RES + 'drawable/xp_hill.webp')
    world(RES + 'drawable/xp_world.webp')
