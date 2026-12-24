"""Writes PixelIcons.kt: the drawn icons of pixel_icons.txt, and the rest sampled from GlassIcons.kt."""
import re, sys
from collections import defaultdict
from PIL import Image, ImageDraw, ImageChops
import numpy as np
ui = 'shared/src/commonMain/kotlin/com/carbonvpn/app/ui/'
N = 12
def outline(cells):
    out = defaultdict(list)
    for x, y in cells:
        if (x, y - 1) not in cells: out[(x, y)].append((x + 1, y))
        if (x + 1, y) not in cells: out[(x + 1, y)].append((x + 1, y + 1))
        if (x, y + 1) not in cells: out[(x + 1, y + 1)].append((x, y + 1))
        if (x - 1, y) not in cells: out[(x, y + 1)].append((x, y))
    d = ''
    while out:
        s = p = min(out); d += 'M%d %d' % p; last = None
        while True:
            opts = out[p]; q = opts[0]
            if len(opts) > 1 and last: q = next((n for n in opts if (n[0]-p[0], n[1]-p[1]) == (-last[1], last[0])), q)
            opts.remove(q)
            if not opts: del out[p]
            step = (q[0]-p[0], q[1]-p[1])
            if step == last: run += 1
            else:
                if last: d += ('h%d' % (last[0]*run)) if last[0] else ('v%d' % (last[1]*run))
                run = 1
            last = step; p = q
            if p == s: break
        d += 'z'
    return d
drawn = {}
lines = open('tools/pixel_icons.txt').read().split('\n')
i = 0
while i < len(lines):
    if not lines[i].strip(): i += 1; continue
    rows = lines[i+1:i+1+N]; assert all(len(r) == N for r in rows), (lines[i], [len(r) for r in rows])
    drawn[lines[i]] = {(x, y) for y, r in enumerate(rows) for x, ch in enumerate(r) if ch == '#'}; i += N + 1
src = open(ui + 'glass/GlassIcons.kt', encoding='utf-8').read()
def sample(d, evenodd):
    SS = 20; polys = []; cur = []; p = (0, 0)
    for c, a in re.findall(r'([MLCZHV])([^MLCZHV]*)', d):
        v = [float(t) for t in re.findall(r'-?(?:\d+\.?\d*|\.\d+)(?:[eE]-?\d+)?', a)]
        if c == 'M': cur = [(v[0], v[1])]; polys.append(cur); v = v[2:]; c = 'L'
        if c == 'L': cur += list(zip(v[::2], v[1::2]))
        elif c == 'H': cur += [(t, cur[-1][1]) for t in v]
        elif c == 'V': cur += [(cur[-1][0], t) for t in v]
        elif c == 'C':
            for k in range(0, len(v), 6):
                a0 = cur[-1]; a1, a2, a3 = (v[k], v[k+1]), (v[k+2], v[k+3]), (v[k+4], v[k+5])
                for s in range(1, 9):
                    t = s/8; u = 1-t; cur.append(tuple(u**3*a0[j]+3*u*u*t*a1[j]+3*u*t*t*a2[j]+t**3*a3[j] for j in (0, 1)))
    acc = np.zeros((N*SS, N*SS), int); k = N*SS/56
    for c in polys:
        im = Image.new('1', (N*SS, N*SS)); ImageDraw.Draw(im).polygon([(x*k, y*k) for x, y in c], fill=1)
        area = sum(a[0]*b[1]-b[0]*a[1] for a, b in zip(c, c[1:]+c[:1])); acc += np.array(im).astype(int) * (1 if evenodd or area > 0 else -1)
    ink = (acc % 2 == 1) if evenodd else (acc != 0)
    cov = ink.reshape(N, SS, N, SS).mean(axis=(1, 3))
    return {(x, y) for y in range(N) for x in range(N) if cov[y, x] > 0.42}
allicons = {}
for name, d, eo in re.findall(r'val (\w+)Ios by lazy \{ iosIcon\("\w+", "([^"]+)", (?:evenOdd = )?(\w+)', src):
    allicons[name] = drawn.get(name) or sample(d, eo == 'true')
print(len(allicons), 'icons; sampled:', [n for n in allicons if n not in drawn], 'unknown:', [n for n in drawn if n not in allicons])
with open(ui + 'theme/PixelIcons.kt', 'w', encoding='utf-8', newline='\n') as f:
    f.write('package com.carbonvpn.app.ui.theme\n\n/** The icons on a 12 by 12 grid, for the pixel-art design. Made by tools/pixel_icons.py. */\ninternal val PixelIconPaths: Map<String, String> = mapOf(\n')
    for n, c in allicons.items(): f.write('    "%s" to "%s",\n' % (n, outline(c)))
    f.write(')\n')
if len(sys.argv) > 1:
    im = Image.new('RGB', (13*92, 7*92), '#0d0f1c'); g = ImageDraw.Draw(im)
    for k, (n, c) in enumerate(allicons.items()):
        ox, oy = k % 13 * 92 + 10, k // 13 * 92 + 6
        for x, y in c: g.rectangle((ox+x*6, oy+y*6, ox+x*6+5, oy+y*6+5), fill='#fff1e8' if n in drawn else '#ffa300')
        g.text((ox, oy+74), n[:13], fill='#83769c')
    im.save(sys.argv[1])
