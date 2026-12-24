"""Draws Carbon Wide: Persian in the shape of Archivo Expanded, the face of Noir's titles.

Vazirmatn (SIL OFL) is carried past its bold, in height and in width apart, and then stretched, so that
its strokes come out as thick as Archivo Expanded's and its letters as wide. Its dots stand
upright like Archivo's. The Latin letters, digits and signs are Archivo Expanded's own (SIL OFL), so a
Persian title with an English word in it stays one face. The result has a name of its own, as the
licence asks. Run from the repository's root: python tools/wide_font.py [out-dir]
"""
import copy, os, sys
from fontTools import subset
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import GlyphCoordinates

FONTS = 'shared/src/commonMain/composeResources/font/'
UPM = 1000
DOT = 0.385

ARABIC = (list(range(0x600, 0x700)) + list(range(0x750, 0x780)) + list(range(0xFB50, 0xFE00)) + list(range(0xFE70, 0xFF00))
          + [0x200B, 0x200C, 0x200D, 0x200E, 0x200F, 0x2066, 0x2067, 0x2068, 0x2069, 0x202A, 0x202B, 0x202C, 0xAB, 0xBB, 0x25CC])


def arabic(path):
    font = TTFont(path)
    o = subset.Options(layout_features=['*'], name_IDs=['*'], notdef_outline=True, glyph_names=True, hinting=False, drop_tables=[])
    s = subset.Subsetter(o)
    s.populate(unicodes=ARABIC)
    s.subset(font)
    return font


def build(light, bold, latin, out, name, style, weight, tx, ty, sx, sy, squeeze):
    """tx, ty: how far from regular (0) to bold (1) and beyond, for widths and for heights."""
    a, b = arabic(FONTS + light), arabic(FONTS + bold)
    k = UPM / b['head'].unitsPerEm
    glyf_a, glyf_b = a['glyf'], b['glyf']
    order = b.getGlyphOrder()
    fx, fy = k * sx, k * sy

    def mix(p, q, t): return p + (q - p) * t

    skipped = []
    for g in order:
        A, B = glyf_a[g], glyf_b[g]
        wa, wb = a['hmtx'][g][0], b['hmtx'][g][0]
        adv = mix(wa, wb, tx) * fx if wb else 0
        if B.isComposite():
            for ca, cb in zip(A.components, B.components):
                cb.x = round(mix(ca.x, cb.x, tx) * fx); cb.y = round(mix(ca.y, cb.y, ty) * fy)
        elif B.numberOfContours > 0:
            pairs = matched(A, B)
            if pairs is None:
                skipped.append(g); pairs = matched(B, B)
            pen = TTGlyphPen(None)
            put = lambda p, q: (round(mix(p[0], q[0], tx) * fx), round(mix(p[1], q[1], ty) * fy))
            for start, segs in pairs:
                pen.moveTo(put(*start))
                for seg in segs:
                    if len(seg) == 1: pen.lineTo(put(*seg[0]))
                    else: pen.qCurveTo(*[put(*q) for q in seg])
                pen.closePath()
            glyf_b[g] = pen.glyph()
        b['hmtx'][g] = (max(0, round(adv - (squeeze if adv else 0))), 0)
    if skipped: print('  not matched, scaled only:', len(skipped), skipped[:8])
    square_dots(b)
    for g in order:
        gl = glyf_b[g]
        if gl.isComposite() or gl.numberOfContours > 0:
            gl.recalcBounds(glyf_b); b['hmtx'][g] = (b['hmtx'][g][0], gl.xMin)

    # Marks and joins sit where the letters now are.
    if 'GPOS' in b:
        ga, gb = a['GPOS'].table, b['GPOS'].table
        move(ga, gb, lambda p, q: mix(p, q, tx) * fx, lambda p, q: mix(p, q, ty) * fy)

    b['head'].unitsPerEm = UPM
    for t, fields in (('hhea', ['ascent', 'descent', 'lineGap']), ('OS/2', ['sTypoAscender', 'sTypoDescender', 'sTypoLineGap', 'usWinAscent', 'usWinDescent', 'ySubscriptYSize', 'ySuperscriptYSize'])):
        for f in fields: setattr(b[t], f, round(getattr(b[t], f) * k))
    add_latin(b, TTFont(FONTS + latin))
    rename(b, name, style, weight)
    b.save(out)
    print(out, os.path.getsize(out))


def contours(gl):
    """Each contour as its points on the line and what lies between them."""
    start = 0; out = []
    for end in gl.endPtsOfContours:
        pts = [tuple(p) for p in gl.coordinates[start:end + 1]]; on = [f & 1 for f in gl.flags[start:end + 1]]; start = end + 1
        if 1 not in on: return None
        i = on.index(1); pts = pts[i:] + pts[:i]; on = on[i:] + on[:i]
        segs = []; off = []
        for p, o in list(zip(pts, on))[1:] + [(pts[0], 1)]:
            if o: segs.append((off, p)); off = []
            else: off.append(p)
        out.append((pts[0], segs))
    return out


def curve(p0, off, p1, t):
    """A point of a run of quadratics cut evenly from one cubic, by that cubic's own time."""
    if not off: return (p0[0] + (p1[0] - p0[0]) * t, p0[1] + (p1[1] - p0[1]) * t)
    n = len(off); i = min(n - 1, int(t * n)); u = t * n - i
    a = p0 if i == 0 else ((off[i - 1][0] + off[i][0]) / 2, (off[i - 1][1] + off[i][1]) / 2)
    b = p1 if i == n - 1 else ((off[i][0] + off[i + 1][0]) / 2, (off[i][1] + off[i + 1][1]) / 2)
    c = off[i]
    return tuple((1 - u) ** 2 * a[k] + 2 * u * (1 - u) * c[k] + u * u * b[k] for k in (0, 1))


def turns(one):
    start, segs = one
    for i in range(len(segs)):
        yield (start if i == 0 else segs[i - 1][1], segs[i:] + segs[:i])


def fit(p, q):
    """How far apart two contours are, point by point, and by the length of their lines."""
    d = 0; a, b = p[0], q[0]
    for (oa, ea), (ob, eb) in zip(p[1], q[1]):
        d += abs(ea[0] - eb[0]) + abs(ea[1] - eb[1]) + (400 if bool(oa) != bool(ob) else 0)
        d += abs((ea[0] - a[0]) - (eb[0] - b[0])) + abs((ea[1] - a[1]) - (eb[1] - b[1])); a, b = ea, eb
    return (d,)


def matched(A, B):
    """Two weights of a letter, point against point. The same curve is cut into fewer or more pieces from
    weight to weight, so curves are cut again, alike in both."""
    ca, cb = contours(A), contours(B)
    if ca is None or cb is None or len(ca) != len(cb): return None
    out = []
    for (sb, gb) in cb:
        # The drawing may begin elsewhere on the letter from one weight to the next, so the best fit is looked for.
        best = min((fit(turned, (sb, gb)) + (turned,) for one in ca if len(one[1]) == len(gb) for turned in turns(one)), key=lambda c: c[0], default=None)
        if best is None: return None
        sa, ga = best[1]
        segs = []; pa, pb = sa, sb
        for (oa, ea), (ob, eb) in zip(ga, gb):
            if not oa and not ob: segs.append([(ea, eb)])
            else:
                n = max(len(oa), len(ob), 2); la, lb = pa, pb
                for i in range(n):
                    t1 = (i + 1) / n; tm = (i + 0.5) / n
                    na, nb = curve(pa, oa, ea, t1), curve(pb, ob, eb, t1); ma, mb = curve(pa, oa, ea, tm), curve(pb, ob, eb, tm)
                    qa = tuple(2 * m - (x + y) / 2 for m, x, y in zip(ma, la, na)); qb = tuple(2 * m - (x + y) / 2 for m, x, y in zip(mb, lb, nb))
                    segs.append([(qa, qb), (na, nb)]); la, lb = na, nb
            pa, pb = ea, eb
        out.append(((sa, sb), segs))
    return out


def move(x, y, fx, fy):
    """Walks two equal GPOS trees and rewrites every anchor and every shift of the second."""
    stack, seen = [(x, y)], set()
    while stack:
        p, q = stack.pop()
        if q is None or id(q) in seen: continue
        if isinstance(q, (list, tuple)):
            stack.extend(zip(p, q)); continue
        if not hasattr(q, '__dict__'): continue
        seen.add(id(q))
        n = type(q).__name__
        if n == 'Anchor':
            q.XCoordinate = round(fx(p.XCoordinate, q.XCoordinate)); q.YCoordinate = round(fy(p.YCoordinate, q.YCoordinate)); q.Format = 1
            for d in ('XDeviceTable', 'YDeviceTable', 'AnchorPoint'):
                if hasattr(q, d): delattr(q, d)
            continue
        if n == 'ValueRecord':
            for f, h in (('XPlacement', fx), ('XAdvance', fx), ('YPlacement', fy), ('YAdvance', fy)):
                if hasattr(q, f): setattr(q, f, round(h(getattr(p, f, getattr(q, f)), getattr(q, f))))
            continue
        for f, v in vars(q).items():
            if isinstance(v, (int, float, str, bytes)) or v is None: continue
            u = getattr(p, f, None)
            if isinstance(v, dict): stack.extend((u[key], v[key]) for key in v if u and key in u)
            else: stack.append((u, v))


def square_dots(font):
    """The dots stand upright, as on Archivo's i."""
    glyf = font['glyf']; n = 0
    for g in font.getGlyphOrder():
        gl = glyf[g]
        if gl.isComposite() or gl.numberOfContours <= 0: continue
        pen = TTGlyphPen(None); start = 0; changed = False
        for end in gl.endPtsOfContours:
            pts = [tuple(p) for p in gl.coordinates[start:end + 1]]; on = [f & 1 for f in gl.flags[start:end + 1]]; start = end + 1
            xs = [p[0] for p in pts]; ys = [p[1] for p in pts]; w = max(xs) - min(xs); h = max(ys) - min(ys)
            area = abs(sum(pts[i][0] * pts[i - 1][1] - pts[i - 1][0] * pts[i][1] for i in range(len(pts)))) / 2
            fill = area / (w * h) if w and h else 0
            # Vazirmatn's dots are squares on their corner, so they fill half of the box round them.
            dot = 90 < w < 330 and 60 < h < 260 and 0.6 < h * 1.26 / w < 1.6 and 0.44 < fill < 0.6 and len(pts) <= 12
            if dot:
                cw = sum(pts[i][0] * pts[i - 1][1] - pts[i - 1][0] * pts[i][1] for i in range(len(pts))) > 0
                cx, cy = (max(xs) + min(xs)) / 2, (max(ys) + min(ys)) / 2
                # About the same ink as the square on its corner had, or the letter would grow heavier.
                hw, hh = w * DOT, h * DOT
                box = [(cx - hw, cy - hh), (cx - hw, cy + hh), (cx + hw, cy + hh), (cx + hw, cy - hh)]
                if not cw: box.reverse()
                pen.moveTo(tuple(map(round, box[0])))
                for p in box[1:]: pen.lineTo(tuple(map(round, p)))
                pen.closePath(); changed = True; n += 1
            else:
                redraw(pen, pts, on)
        if changed: glyf[g] = pen.glyph()
    print('  square dots:', n)


def redraw(pen, pts, on):
    if 1 not in on:
        pen.qCurveTo(*pts, None); pen.closePath(); return
    i = on.index(1); pts = pts[i:] + pts[:i]; on = on[i:] + on[:i]
    pen.moveTo(pts[0]); off = []
    for p, o in list(zip(pts, on))[1:] + [(pts[0], 1)]:
        if not o: off.append(p); continue
        if off: pen.qCurveTo(*off, p); off = []
        else: pen.lineTo(p)
    pen.closePath()


def add_latin(font, latin):
    cmap = latin.getBestCmap(); gs = latin.getGlyphSet(); k = UPM / latin['head'].unitsPerEm
    have = font.getBestCmap(); glyf = font['glyf']; order = font.getGlyphOrder(); new = {}
    for u, g in cmap.items():
        if u in have and u not in (0x20, 0xA0, 0xAB, 0xBB): continue
        if not (0x20 <= u < 0x250 or 0x2010 <= u <= 0x2044 or u in (0x20AC, 0x2122, 0x2190, 0x2191, 0x2192, 0x2193, 0x2212, 0x221E, 0x2248)): continue
        n = f'lat.{u:04X}'
        pen = TTGlyphPen(None); gs[g].draw(TransformPen(DecomposingPen(pen, gs), (k, 0, 0, k, 0, 0)))
        glyf.glyphs[n] = pen.glyph(); order.append(n)
        gl = glyf.glyphs[n]; gl.recalcBounds(glyf) if gl.numberOfContours else None
        font['hmtx'].metrics[n] = (round(latin['hmtx'][g][0] * k), getattr(gl, 'xMin', 0) or 0); new[u] = n
    font.setGlyphOrder(order); glyf.glyphOrder = order
    for t in font['cmap'].tables:
        if t.isUnicode(): t.cmap.update({u: n for u, n in new.items() if u < 0x10000 or t.format == 12})


class DecomposingPen:
    def __init__(self, pen, gs): self.pen, self.gs = pen, gs
    def __getattr__(self, a): return getattr(self.pen, a)
    def addComponent(self, g, t): self.gs[g].draw(TransformPen(self, t))


def rename(font, name, style, weight):
    n = font['name']
    n.names = [r for r in n.names if r.nameID in (0, 13, 14)]
    n.setName('Copyright 2015 The Vazirmatn Project Authors (https://github.com/rastikerdar/vazirmatn); Copyright 2020 The Archivo Project Authors (https://github.com/Omnibus-Type/Archivo); Copyright 2024 The Geist Project Authors (https://github.com/vercel/geist-font); changed for Carbon, 2026.', 0, 3, 1, 0x409)
    for i, v in ((1, name), (2, style), (3, f'{name} {style}'), (4, f'{name} {style}'), (6, f'{name}-{style}'.replace(' ', ''))): n.setName(v, i, 3, 1, 0x409)
    font['OS/2'].usWeightClass = weight; font['OS/2'].usWidthClass = 7
    font['OS/2'].achVendID = 'CRBN'


if __name__ == '__main__':
    out = sys.argv[1] if len(sys.argv) > 1 else FONTS
    build('vazirmatn_regular.ttf', 'vazirmatn_bold.ttf', 'archivo_expanded_extrabold.ttf', os.path.join(out, 'carbonwide_extrabold.ttf'), 'Carbon Wide', 'ExtraBold', 800, 1.45, 1.4, 1.26, 1.0, 10)
    build('vazirmatn_regular.ttf', 'vazirmatn_bold.ttf', 'archivo_expanded_bold.ttf', os.path.join(out, 'carbonwide_bold.ttf'), 'Carbon Wide', 'Bold', 700, 1.1, 1.05, 1.24, 1.0, 6)
    # The terminal design's Persian: Geist Mono's even line and roomy letters.
    build('vazirmatn_regular.ttf', 'vazirmatn_bold.ttf', 'geistmono_medium.ttf', os.path.join(out, 'carbonterm_medium.ttf'), 'Carbon Term', 'Medium', 500, 0.05, 0.1, 1.16, 1.0, 0)
    build('vazirmatn_regular.ttf', 'vazirmatn_bold.ttf', 'geistmono_semibold.ttf', os.path.join(out, 'carbonterm_semibold.ttf'), 'Carbon Term', 'SemiBold', 600, 0.55, 0.6, 1.16, 1.0, 0)
