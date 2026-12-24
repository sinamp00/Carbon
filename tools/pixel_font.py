"""Builds the pixel-art design's typeface: hand-set 5x7 Latin, and Persian drawn on a finer grid from
Vazirmatn (OFL), whose joining rules it keeps. Usage: python tools/pixel_font.py FONT_DIR"""
import sys, os
from collections import defaultdict
from fontTools.ttLib import TTFont
from fontTools.pens.basePen import BasePen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from PIL import Image, ImageDraw, ImageChops

LATIN = """
20 0000000000|21 00005F0000|22 0007000700|23 147F147F14|24 242A7F2A12|25 2313086462|26 3649552250|27 0000030000|28 001C224100
29 0041221C00|2A 14083E0814|2B 08083E0808|2C 0080600000|2D 0808080808|2E 0060600000|2F 2010080402|30 3E4141413E|31 00427F4000
32 4261514946|33 2141454B31|34 1814127F10|35 2745454539|36 3C4A494930|37 0171090503|38 3649494936|39 064949291E|3A 0036360000
3B 0080760000|3C 0814224100|3D 1414141414|3E 0041221408|3F 0201510906|40 324979413E|41 7E1111117E|42 7F49494936|43 3E41414122
44 7F4141221C|45 7F49494941|46 7F09090901|47 3E4149497A|48 7F0808087F|49 00417F4100|4A 2040413F01|4B 7F08142241|4C 7F40404040
4D 7F020C027F|4E 7F0408107F|4F 3E4141413E|50 7F09090906|51 3E4151215E|52 7F09192946|53 4649494931|54 01017F0101|55 3F4040403F
56 1F2040201F|57 3F4038403F|58 6314081463|59 0708700807|5A 6151494543|5B 007F414100|5C 0204081020|5D 0041417F00|5E 0402010204
5F 4040404040|60 0001020400|61 2054545478|62 7F48444438|63 3844444420|64 384444487F|65 3854545418|66 087E090102|67 18A4A4A47C
68 7F08040478|69 00447D4000|6A 4080847D00|6B 7F10284400|6C 00417F4000|6D 7C04180478|6E 7C08040478|6F 3844444438|70 FC24242418
71 18242418FC|72 7C08040408|73 4854545420|74 043F444020|75 3C4040207C|76 1C2040201C|77 3C4030403C|78 4428102844|79 1CA0A0A07C
7A 4464544C44|7B 0008364100|7C 00007F0000|7D 0041360800|7E 0804081008|B7 0000180000|2022 00183C1800|2013 0808080808|2014 0808080808
B0 0006090906|D7 0022140822|2026 4000400040|203A 0022140800|2039 0008142200|AB 0814221422|BB 2214221408|2192 08082A1C08|2190 081C2A0808
2191 04027F0204|2193 10207F2010|2713 1020100804|2715 2214081422|BF 3048454020|A1 00007D0000|2019 0000030000|2018 0000030000
201C 0003000300|201D 0003000300|2212 0808080808|2264 4448544442|2265 4244544840
"""
# Letters whose strokes would run together if they were simply thickened.
BOLD = {'m': '7C7C047C7C0478', 'M': '7F7F060C067F7F', 'w': '3C7C4038407C3C', 'W': '3F7F4038407F3F', '%': '4323100804626100', '#': '147F7F147F7F14'}
ACCENTS = {0xE1:'a',0xE9:'e',0xED:'i',0xF3:'o',0xFA:'u',0xC1:'A',0xC9:'E',0xCD:'I',0xD3:'O',0xDA:'U',0xF1:'n',0xD1:'N',0xFC:'u'}
EM_LATIN = 10     # pixels to the em: capitals are 7 tall
EM_PERSIAN = 20   # Persian needs finer steps for its dots
SS = 24           # samples per pixel while drawing Persian


def trace(cells, unit, dx=0, dy=0):
    """The outline of a set of (x, y) cells, holes included, as a TrueType glyph."""
    out = defaultdict(list)
    for x, y in cells:
        if (x, y + 1) not in cells: out[(x, y + 1)].append((x + 1, y + 1))
        if (x + 1, y) not in cells: out[(x + 1, y + 1)].append((x + 1, y))
        if (x, y - 1) not in cells: out[(x + 1, y)].append((x, y))
        if (x - 1, y) not in cells: out[(x, y)].append((x, y + 1))
    pen = TTGlyphPen(None)
    while out:
        start = next(iter(out)); p = start; pts = []; last = None
        while True:
            nxt = out[p]
            if len(nxt) > 1 and last:  # a corner two cells share: turn right, so they stay apart
                want = (last[1], -last[0])
                q = next((n for n in nxt if (n[0] - p[0], n[1] - p[1]) == want), nxt[0])
            else: q = nxt[0]
            nxt.remove(q)
            if not nxt: del out[p]
            d = (q[0] - p[0], q[1] - p[1])
            if d != last: pts.append(p)
            last = d; p = q
            if p == start: break
        if len(pts) > 1 and (pts[1][0] - pts[0][0]) * last[1] == (pts[1][1] - pts[0][1]) * last[0]: pts = pts[1:]
        pen.moveTo((round(pts[0][0] * unit + dx), round(pts[0][1] * unit + dy)))
        for q in pts[1:]: pen.lineTo((round(q[0] * unit + dx), round(q[1] * unit + dy)))
        pen.closePath()
    return pen.glyph()


class Flat(BasePen):
    def __init__(self, gs): super().__init__(gs); self.c = []
    def _moveTo(self, p): self.c.append([p])
    def _lineTo(self, p): self.c[-1].append(p)
    def _curveToOne(self, a, b, c):
        p = self.c[-1][-1]
        for i in range(1, 9):
            t = i / 8; u = 1 - t
            self.c[-1].append(tuple(u**3*p[k] + 3*u*u*t*a[k] + 3*u*t*t*b[k] + t**3*c[k] for k in (0, 1)))


def persian_cells(gs, name, upm, threshold):
    adv = gs[name].width
    cols = max(1, round(adv * EM_PERSIAN / upm)) if adv else 0
    pen = Flat(gs); gs[name].draw(pen)
    if not pen.c: return set(), cols
    k = EM_PERSIAN / upm; kx = cols / adv if adv else k   # whole pixels wide, so joined letters meet
    xs = [p[0] * kx for c in pen.c for p in c]; ys = [p[1] * k for c in pen.c for p in c]
    x0, y0, x1, y1 = int(min(xs)) - 2, int(min(ys)) - 2, int(max(xs)) + 3, int(max(ys)) + 3
    size = ((x1 - x0) * SS, (y1 - y0) * SS)
    plus = Image.new('L', size); minus = Image.new('L', size)
    for c in pen.c:
        area = sum(a[0]*b[1] - b[0]*a[1] for a, b in zip(c, c[1:] + c[:1]))
        poly = [((p[0]*kx - x0) * SS, (y1 - p[1]*k) * SS) for p in c]
        if len(poly) > 2: ImageDraw.Draw(plus if area < 0 else minus).polygon(poly, fill=255)
    small = ImageChops.subtract(plus, minus).resize((x1 - x0, y1 - y0), Image.BOX)
    px = small.load()
    return {(x + x0, y1 - 1 - y) for y in range(small.height) for x in range(small.width) if px[x, y] >= 255 * threshold}, cols


def latin_cells(hexes, bold):
    cols = [int(hexes[i:i + 2], 16) for i in range(0, len(hexes), 2)]
    used = [i for i, c in enumerate(cols) if c]
    if not used: return set(), 3
    cells = {(i - used[0], 6 - b) for i in used for b in range(8) if cols[i] >> b & 1}
    w = used[-1] - used[0] + 1
    if bold: cells |= {(x + 1, y) for x, y in cells}; w += 1
    return cells, w + 1


def build(src, dst, bold):
    f = TTFont(src); upm = f['head'].unitsPerEm; gs = f.getGlyphSet(); cmap = f.getBestCmap(); glyf = f['glyf']; hmtx = f['hmtx']
    f2 = {}
    for name in f.getGlyphOrder():
        cells, cols = persian_cells(gs, name, upm, 0.42 if bold else 0.40)
        u = upm / EM_PERSIAN; f2[name] = (trace(cells, u) if cells else TTGlyphPen(None).glyph(), round(cols * u))
    table = {int(k, 16): v for k, v in (e.split() for e in LATIN.replace('\n', '|').split('|') if e.strip())}
    u = upm / EM_LATIN
    def put(cp, cells, w):
        name = cmap.get(cp)
        if name is None:
            name = 'px%04X' % cp; f.setGlyphOrder(f.getGlyphOrder() + [name])
            for t in f['cmap'].tables:
                if t.isUnicode(): t.cmap[cp] = name
        f2[name] = (trace(cells, u, dx=0) if cells else TTGlyphPen(None).glyph(), round(w * u))
    for cp, h in table.items():
        own = BOLD.get(chr(cp)) if bold else None
        cells, w = latin_cells(own or h, bold and not own)
        if 0x30 <= cp <= 0x39:   # digits share one width, so running numbers do not jump
            full = 7 if bold else 6; off = (full - w) // 2 if w < full else 0
            cells = {(x + off, y) for x, y in cells}; w = full
        put(cp, cells, w)
    for cp, base in ACCENTS.items():
        cells, w = latin_cells(table[ord(base)], bold); cells = set(cells); top = 8 if base.isupper() else 6
        if base == 'i': cells = {(x, y) for x, y in cells if y != 6}
        mark = {'n': [(0,0),(1,1),(2,0),(3,1)], 'N': [(0,0),(1,1),(2,0),(3,1)]}.get(base) or ([(1,0),(3,0)] if cp == 0xFC else [(1,0),(2,1)])
        put(cp, cells | {(x, top + y) for x, y in mark}, w)
    for name, (g, w) in f2.items():
        glyf[name] = g; g.recalcBounds(glyf); hmtx[name] = (w, getattr(g, 'xMin', 0) or 0)
    for lk in f['GSUB'].table.LookupList.Lookup:   # no fi and fl: a pixel f and i stand apart
        for st in lk.SubTable:
            st = getattr(st, 'ExtSubTable', st)
            if getattr(st, 'LookupType', 0) == 4:
                for first in [g for g in st.ligatures if g in ('f', cmap.get(0x66))]: del st.ligatures[first]
    if 'GPOS' in f:
        fl = f['GPOS'].table.FeatureList; keep = [i for i, r in enumerate(fl.FeatureRecord) if r.FeatureTag != 'kern']
        remap = {o: n for n, o in enumerate(keep)}
        for s in f['GPOS'].table.ScriptList.ScriptRecord:
            for ls in [s.Script.DefaultLangSys] + [l.LangSys for l in s.Script.LangSysRecord]:
                if ls: ls.FeatureIndex = [remap[i] for i in ls.FeatureIndex if i in remap]; ls.FeatureCount = len(ls.FeatureIndex)
        fl.FeatureRecord = [fl.FeatureRecord[i] for i in keep]; fl.FeatureCount = len(keep)
    for t in ('fpgm', 'prep', 'cvt ', 'gasp', 'DSIG', 'hdmx', 'VDMX', 'LTSH'):
        if t in f: del f[t]
    for r in f['name'].names:
        if r.nameID in (1, 3, 4, 6, 16):
            s = 'Carbon Pixel' + (' Bold' if bold and r.nameID in (3, 4, 6) else '')
            f['name'].setName(s.replace(' ', '') if r.nameID == 6 else s, r.nameID, r.platformID, r.platEncID, r.langID)
    f.save(dst); print(dst, os.path.getsize(dst))


if __name__ == '__main__':
    d = sys.argv[1]
    build(os.path.join(d, 'vazirmatn_medium.ttf'), os.path.join(d, 'carbonpixel_regular.ttf'), False)
    build(os.path.join(d, 'vazirmatn_bold.ttf'), os.path.join(d, 'carbonpixel_bold.ttf'), True)
