"""Cuts the picture logos out of their sheets and writes them for the launcher, the picker page and the website.

Each sheet is one generated picture (Google Gemini, on Carbon's own outline of the C) with three columns and two
rows. Usage: python tools/cut_logos.py <folder of sheets> [website assets folder]
The sheets are named after the keys below, with any picture ending.
"""
import glob, os, sys
import numpy as np
from PIL import Image

RES = 'app/src/main/res/'; SHARED = 'shared/src/commonMain/composeResources/drawable/'
SHEETS = {
    'materials1': ['fire', 'flowers', 'planet', 'chrome', 'neon', 'slime'],
    'materials2': ['ice', 'lava', 'fur', 'balloon', 'fiber', 'donut'],
    'materials3': ['gold', 'water', 'wool', 'amethyst', 'lightning', 'honey'],
    'memes1': ['bananacat', 'toastcat', 'hamster', 'bonk', 'goose', 'penguin'],
    'memes2': ['shark', 'sideeye', 'hippo', 'moai', 'goat', 'lasercat'],
    'memes3': ['raccoon', 'brain', 'melting', 'skeleton', 'seal', 'unicycle'],
    'football': ['blaugrana', 'royal', 'reds', 'blues', 'trophy', 'leather'],
    'beach': ['vice', 'drift', 'flamingo', 'cash', 'gator', 'palmneon'],
    'trends': ['pistachio', 'matcha', 'racer', 'coquette', 'butterfly', 'cyber'],
}
# The C is this much of a cell's height in the outline given to the generator, and this many dp on the icon's sheet
# of 108: any larger and a round launcher would cut its tips.
SHARE, TALL, INSET = 470 / 768, 50, 8


def cells(path):
    im = Image.open(path).convert('RGB'); W, H = im.size
    for r in range(2):
        for c in range(3):
            box = [round(W * c / 3) + INSET, round(H * r / 2) + INSET, round(W * (c + 1) / 3) - INSET, round(H * (r + 1) / 2) - INSET]
            side = round(H / 2 * SHARE / TALL * 108)
            a = np.asarray(im.crop(box)); h, w = a.shape[:2]
            # Beyond the cell, where only a launcher's sway ever looks, the picture is mirrored.
            y, x = max(0, side - h), max(0, side - w)
            a = np.pad(a, ((y // 2, y - y // 2), (x // 2, x - x // 2), (0, 0)), mode='reflect')
            y0, x0 = (a.shape[0] - side) // 2, (a.shape[1] - side) // 2
            yield Image.fromarray(a[y0:y0 + side, x0:x0 + side])


def save(im, size, path, quality):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.resize((size, size), Image.LANCZOS).save(path, quality=quality, method=6); return os.path.getsize(path)


def main():
    folder, site = sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None
    total = 0
    for sheet, ids in SHEETS.items():
        found = glob.glob(f'{folder}/{sheet}.*')
        if not found: print('missing sheet:', sheet); continue
        for id, im in zip(ids, cells(found[0])):
            side = im.width; seen = im.crop((side // 6, side // 6, side - side // 6, side - side // 6))   # the middle 72 of 108
            total += save(im, 432, f'{RES}drawable-nodpi/appicon_{id}_back.webp', 88)
            total += save(seen, 192, f'{RES}drawable-xxxhdpi/appicon_{id}.webp', 86)
            total += save(seen, 256, f'{SHARED}appicon_{id}.webp', 84)
            if site: save(seen, 192, f'{site}/{id}.webp', 82)
    print(total // 1024, 'KB in the app')


if __name__ == '__main__': main()
