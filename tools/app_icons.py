"""Draws the app's optional icons and writes them for Android's launcher and for the picker page.
Usage: python tools/app_icons.py   (from the repository's root)

Once a release has had an id it must never be taken away: a phone that has it chosen has the default icon switched off, and
would be left with no icon at all after the update."""
import math, os, re, glob
RES = 'app/src/main/res/'; SHARED = 'shared/src/commonMain/composeResources/drawable/'
KT = 'shared/src/commonMain/kotlin/com/carbonvpn/app/ui/settings/AppIcons.kt'
MANIFEST = 'app/src/main/AndroidManifest.xml'
n = lambda v: ('%.2f' % v).rstrip('0').rstrip('.')

# ---- shapes on a 108 by 108 sheet; launchers show the middle 72, and a circle of 33 is always seen ----
def circle(x, y, r, ry=None):
    ry = ry or r; return f'M{n(x-r)},{n(y)}a{n(r)},{n(ry)} 0 1,0 {n(2*r)},0a{n(r)},{n(ry)} 0 1,0 {n(-2*r)},0z'
def rect(x, y, w, h, r=0):
    r = min(r, w/2, h/2)
    if not r: return f'M{n(x)},{n(y)}h{n(w)}v{n(h)}h{n(-w)}z'
    a = f'a{n(r)},{n(r)} 0 0,1 '
    return f'M{n(x+r)},{n(y)}h{n(w-2*r)}{a}{n(r)},{n(r)}v{n(h-2*r)}{a}{n(-r)},{n(r)}h{n(2*r-w)}{a}{n(-r)},{n(-r)}v{n(2*r-h)}{a}{n(r)},{n(-r)}z'
def poly(*p): return 'M' + 'L'.join(f'{n(a)},{n(b)}' for a, b in p) + 'z'
def star(x, y, k, r1, r2, turn=0):
    return poly(*[(x + (r1 if i % 2 == 0 else r2) * math.sin(math.pi*i/k + turn), y - (r1 if i % 2 == 0 else r2) * math.cos(math.pi*i/k + turn)) for i in range(2*k)])
def mark(cx, cy, h):
    k = h / 290.14; pts = [(188.03,110.93),(332.02,110.93),(375.96,164.35),(188.03,164.35),(188.03,346.58),(375.96,346.58),(332.02,401.07),(136.04,401.07),(136.04,164.35)]
    return poly(*[(cx + (x-256)*k, cy + (y-256)*k) for x, y in pts])
def pix(rows, colors, x, y, u):
    out = []
    for ch, color in colors.items():
        d = ''
        for j, row in enumerate(rows):
            i = 0
            while i < len(row):
                if row[i] != ch: i += 1; continue
                e = i
                while e < len(row) and row[e] == ch: e += 1
                d += rect(x + i*u, y + j*u, (e-i)*u + .05, u + .05); i = e
        if d: out.append((d, color))
    return out
def line(d, color, w, cap='round'): return (d, None, color, w, cap)
def lin(c1, c2, x1=54, y1=0, x2=54, y2=108, mid=None): return ('lin', [c1] + ([mid] if mid else []) + [c2], x1, y1, x2, y2)
def rad(c1, c2, x=54, y=54, r=60): return ('rad', [c1, c2], x, y, r)
FULL = rect(0, 0, 108, 108)
def bg(c): return [(FULL, c)]
def eyes(x1, x2, y, r=3, c='#1B1B1F', shine=True):
    o = [(circle(x1, y, r) + circle(x2, y, r), c)]
    return o + ([(circle(x1 + r*.32, y - r*.36, r*.32) + circle(x2 + r*.32, y - r*.36, r*.32), '#FFFFFF')] if shine else [])
def smile(x, y, w, h, c='#1B1B1F', s=2): return line(f'M{n(x-w)},{n(y)}Q{n(x)},{n(y+h)} {n(x+w)},{n(y)}', c, s)

ICONS = []   # id, group, English, Persian, background, foreground, launcher label if it hides
def icon(id, group, en, fa, back, fore, label=None): ICONS.append((id, group, en, fa, back, fore, label))

# ---- Carbon ----
C = mark(54, 54, 46)
icon('black', 'carbon', 'Black', 'سیاه', bg('#0A0A0A'), [(C, '#F2F2EF')])
icon('white', 'carbon', 'White', 'سفید', bg('#FFFFFF'), [(C, '#0A0A0A')])
# ---- Pictures: cut from their sheets by tools/cut_logos.py, which writes the files these names point at ----
PHOTOS = []   # id, group, English, Persian
def photos(group, *items): PHOTOS.extend((id, group, en, fa) for id, en, fa in items)
photos('materials', ('fire', 'Fire', 'آتش'), ('chrome', 'Liquid chrome', 'کروم مایع'), ('gold', 'Gold', 'طلا'), ('slime', 'Slime', 'اسلایم'), ('flowers', 'Balloon flowers', 'گل بادکنکی'), ('planet', 'Planet', 'سیاره'),
    ('neon', 'Neon', 'نئون'), ('lava', 'Lava', 'گدازه'), ('ice', 'Ice', 'یخ'), ('lightning', 'Lightning', 'صاعقه'), ('fiber', 'Carbon fibre', 'فیبر کربن'), ('fur', 'Pink fur', 'خز صورتی'),
    ('balloon', 'Foil balloon', 'بادکنک فویلی'), ('donut', 'Donut', 'دونات'), ('honey', 'Honey', 'عسل'), ('water', 'Water', 'آب'), ('amethyst', 'Amethyst', 'آمتیست'), ('wool', 'Knitted', 'بافتنی'))
photos('memes', ('bananacat', 'Banana cat', 'گربهٔ موزی'), ('hamster', 'Sad hamster', 'همستر غمگین'), ('goose', 'Goose with a knife', 'غاز چاقوکش'), ('toastcat', 'Toast cat', 'گربه‌تست'), ('bonk', 'Bonk', 'بونک'), ('penguin', 'Lonely penguin', 'پنگوئن تنها'),
    ('shark', 'Shark in sneakers', 'کوسهٔ کتونی‌پوش'), ('sideeye', 'Side-eye', 'نگاه مشکوک'), ('lasercat', 'Laser cat', 'گربهٔ لیزری'), ('goat', 'Screaming goat', 'بز جیغ‌زن'), ('hippo', 'Baby hippo', 'بچه اسب آبی'), ('moai', 'Moai', 'موآی'),
    ('skeleton', 'Still waiting', 'هنوز منتظرم'), ('unicycle', 'Here he comes', 'قورباغهٔ تک‌چرخ'), ('melting', 'I am fine', 'حالم خوبه'), ('brain', 'Big brain', 'مغز کهکشانی'), ('raccoon', 'Caught', 'مچش رو گرفتیم'), ('seal', 'Laughing seal', 'فوک خندان'))
photos('football', ('blaugrana', 'Blue and garnet', 'آبی‌اناری'), ('royal', 'Royal white', 'سفید سلطنتی'), ('reds', 'Reds', 'قرمزها'), ('blues', 'Blues', 'آبی‌ها'), ('trophy', 'Champions', 'قهرمان'), ('leather', 'Football', 'توپ فوتبال'))
photos('beach', ('vice', 'Sunset', 'غروب ساحل'), ('drift', 'Drift', 'دریفت'), ('flamingo', 'Flamingo', 'فلامینگو'), ('cash', 'Cash', 'پول'), ('gator', 'Gator', 'تمساح'), ('palmneon', 'Night palm', 'نخل نئونی'))
photos('trends', ('pistachio', 'Pistachio chocolate', 'شکلات دبی'), ('matcha', 'Iced matcha', 'ماچا'), ('racer', 'Race car', 'ماشین مسابقه'), ('coquette', 'Pink bow', 'پاپیون صورتی'), ('butterfly', 'Butterfly', 'پروانه‌ای'), ('cyber', 'Cyberpunk', 'سایبرپانک'))
PHOTOS = [i for i in PHOTOS if os.path.exists(f'{RES}drawable-nodpi/appicon_{i[0]}_back.webp')]

# ---- In disguise: another app's kind of icon, and its name ----
icon('calculator', 'hidden', 'Calculator', 'ماشین حساب', bg('#2F3136'), [(rect(31, 27, 46, 54, 7), '#45484F'), (rect(36, 32, 36, 13, 3), '#C9F2D0'), (''.join(rect(36 + c*9.500, 49 + r*9.500, 7.500, 7.500, 2) for r in range(3) for c in range(3)), '#E8EAED'), (rect(64.500, 49, 7.500, 7.500, 2) + rect(64.500, 58.500, 7.500, 17, 2), '#FF9F0A'), (rect(56, 35, 12, 7, 1), '#2F5E3A')], ('Calculator', 'ماشین حساب'))
icon('notes', 'hidden', 'Notes', 'یادداشت', bg('#FFFFFF'), [(rect(32, 26, 44, 56, 5), '#FFF6D6'), (rect(32, 26, 44, 13, 5) + rect(32, 33, 44, 6), '#FFC83D'), line('M38,48H70M38,56H70M38,64H70M38,72H57', '#C9B98A', 2.400)], ('Notes', 'یادداشت'))
icon('clock', 'hidden', 'Clock', 'ساعت', bg('#111318'), [(circle(54, 54, 29), '#FFFFFF'), line(''.join(f'M{n(54+25*math.sin(k*math.pi/6))},{n(54-25*math.cos(k*math.pi/6))}L{n(54+22*math.sin(k*math.pi/6))},{n(54-22*math.cos(k*math.pi/6))}' for k in range(12)), '#9AA0AA', 1.800), line('M54,54V36M54,54L66,61', '#111318', 3.600), line('M54,60V33', '#FF5A36', 1.400), (circle(54, 54, 2.600), '#FF5A36')], ('Clock', 'ساعت'))
icon('weather', 'hidden', 'Weather', 'آب‌وهوا', bg(lin('#5AB2FF', '#2F80ED')), [(circle(66, 43, 13), '#FFD54A'), ('M36,74a12,12 0 0,1 -1,-24a16,16 0 0,1 30,-3a13.500,13.500 0 0,1 5,27z', '#FFFFFF')], ('Weather', 'آب‌وهوا'))
icon('music', 'hidden', 'Music', 'موسیقی', bg(lin('#FF5F8F', '#FF2D55')), [('M46,34l26,-6v36.500a8,6.500 0 1,1 -5,-6V41l-16,3.700v25.800a8,6.500 0 1,1 -5,-6z', '#FFFFFF')], ('Music', 'موسیقی'))
icon('book', 'hidden', 'Dictionary', 'لغت‌نامه', bg('#E9F1EC'), [(rect(33, 27, 42, 54, 5), '#1F6F54'), (rect(33, 27, 8, 54, 4), '#17553F'), (rect(38, 74, 37, 5, 1), '#F7F3E6'), (rect(46, 37, 23, 14, 2), '#F7F3E6'), line('M50,42H65M50,46.500H60', '#1F6F54', 1.800)], ('Dictionary', 'لغت‌نامه'))

# Carbon's C stays in every icon but the disguises: it frames the drawing, in this colour.
# (colour, how large the drawing is, where its middle goes)

GROUPS = [('carbon', 'Carbon', 'کربن'), ('materials', '3D materials', 'سه‌بعدی'), ('memes', 'Memes', 'میم‌ها'), ('trends', 'Trending', 'داغ این روزها'), ('beach', 'Sunny crime city', 'شهر ساحلی'), ('football', 'Football', 'فوتبالی'), ('hidden', 'In disguise', 'پنهان')]

# ---- writing ----
def color(c): return c.upper() if len(c) == 9 else '#FF' + c[1:].upper()
def path(item, pad='    '):
    if item[0] == 'group':
        move = f' android:translateX="{n(item[3])}" android:translateY="{n(item[4])}"' if len(item) > 3 else ''
        return f'{pad}<group android:pivotX="54" android:pivotY="54" android:scaleX="{n(item[1])}" android:scaleY="{n(item[1])}"{move}>\n' + ''.join(path(i, pad + '    ') for i in item[2]) + f'{pad}</group>\n'
    d, fill = item[0], item[1]; stroke = item[2:] if len(item) > 2 else None
    s = f'{pad}<path android:pathData="{d}"'
    if stroke: s += f' android:strokeColor="{color(stroke[0])}" android:strokeWidth="{n(stroke[1])}" android:strokeLineCap="{stroke[2]}" android:strokeLineJoin="round"'
    if fill is None: return s + ' />\n'
    if isinstance(fill, str): return s + f' android:fillColor="{color(fill)}" />\n'
    kind, stops = fill[0], fill[1]
    at = f'android:type="linear" android:startX="{n(fill[2])}" android:startY="{n(fill[3])}" android:endX="{n(fill[4])}" android:endY="{n(fill[5])}"' if kind == 'lin' else f'android:type="radial" android:centerX="{n(fill[2])}" android:centerY="{n(fill[3])}" android:gradientRadius="{n(fill[4])}"'
    items = ''.join(f'<item android:offset="{n(i/(len(stops)-1))}" android:color="{color(c)}" />' for i, c in enumerate(stops))
    return s + f'>\n{pad}    <aapt:attr name="android:fillColor"><gradient {at}>{items}</gradient></aapt:attr>\n{pad}</path>\n'
def vector(items, crop=False):
    head = '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"'
    body = ''.join(path(i) for i in items)
    if crop: return f'{head} android:width="72dp" android:height="72dp" android:viewportWidth="72" android:viewportHeight="72">\n    <group android:translateX="-18" android:translateY="-18">\n{body}    </group>\n</vector>\n'
    return f'{head} android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n{body}</vector>\n'
def write(p, s):
    os.makedirs(os.path.dirname(p), exist_ok=True); open(p, 'w', encoding='utf-8', newline='\n').write(s)

def main():
    for f in glob.glob(RES + '**/appicon_*.xml', recursive=True) + glob.glob(SHARED + 'appicon_*.xml'): os.remove(f)
    aliases, en, fa = '', '', ''
    write(f'{SHARED}appicon_auto.xml', vector([(FULL, '#0A0A0A'), (poly((108, 0), (108, 108), (0, 108)), '#FFFFFF'), (C, '#8A8A86')], crop=True))
    # Pictures that no list names any more go too.
    named = {i[0] for i in PHOTOS}
    for f in glob.glob(RES + 'drawable-*dpi/appicon_*.webp') + glob.glob(SHARED + 'appicon_*.webp'):
        if re.sub(r'^appicon_|_back$|\.webp$', '', os.path.basename(f)[:-5]) not in named: os.remove(f)
    def adaptive(id, back, fore): write(f'{RES}drawable-anydpi-v26/appicon_{id}.xml', f'<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="{back}" />\n    <foreground android:drawable="{fore}" />\n</adaptive-icon>\n')
    for id, *_ in PHOTOS: adaptive(id, f'@drawable/appicon_{id}_back', '@android:color/transparent')
    for id, group, e, f, back, fore, label in ICONS:
        write(f'{RES}drawable/appicon_{id}_back.xml', vector(back)); write(f'{RES}drawable/appicon_{id}_fore.xml', vector(fore))
        write(f'{RES}drawable/appicon_{id}.xml', vector(back + fore, crop=True))   # before Android 8, which has no layered icons
        adaptive(id, f'@drawable/appicon_{id}_back', f'@drawable/appicon_{id}_fore')
        write(f'{SHARED}appicon_{id}.xml', vector(back + fore, crop=True))
    for id, label in [(i[0], None) for i in PHOTOS] + [(i[0], i[6]) for i in ICONS]:
        name = '@string/app_name'
        if label: name = f'@string/appicon_{id}'; en += f'    <string name="appicon_{id}">{label[0]}</string>\n'; fa += f'    <string name="appicon_{id}">{label[1]}</string>\n'
        aliases += f'''        <activity-alias
            android:name="com.carbonvpn.app.icon.{id}"
            android:enabled="false"
            android:exported="true"
            android:icon="@drawable/appicon_{id}"
            android:roundIcon="@drawable/appicon_{id}"
            android:label="{name}"
            android:targetActivity=".MainActivity">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
        </activity-alias>
'''
    write(RES + 'values/appicons.xml', f'<resources>\n{en}</resources>\n'); write(RES + 'values-fa/appicons.xml', f'<resources>\n{fa}</resources>\n')
    m = open(MANIFEST, encoding='utf-8', newline='').read(); crlf = '\r\n' in m; m = m.replace('\r\n', '\n')
    a, b = '        <!-- Optional icons, by tools/app_icons.py. -->\n', '        <!-- End of the optional icons. -->\n'
    if a in m: m = m[:m.index(a)] + m[m.index(b) + len(b):]
    at = m.index('        <provider\n'); m = m[:at] + a + aliases + b + m[at:]
    open(MANIFEST, 'w', encoding='utf-8', newline='').write(m.replace('\n', '\r\n') if crlf else m)
    q = lambda s: s.replace('"', '\\"')
    write(KT, 'package com.carbonvpn.app.ui.settings\n\nimport com.carbonvpn.app.shared.resources.*\nimport com.carbonvpn.app.shared.resources.Res\nimport org.jetbrains.compose.resources.DrawableResource\n\n'
        '/** One icon the app can wear. Made by tools/app_icons.py. */\nclass AppIcon(val id: String, val en: String, val fa: String, val art: DrawableResource)\n\nclass AppIconGroup(val id: String, val en: String, val fa: String, val icons: List<AppIcon>)\n\nval AppIconGroups: List<AppIconGroup> = listOf(\n'
        + ''.join(f'    AppIconGroup("{g}", "{ge}", "{gf}", listOf(\n' + ('        AppIcon("auto", "Follows the phone", "هماهنگ با گوشی", Res.drawable.appicon_auto),\n' if g == 'carbon' else '') + ''.join(f'        AppIcon("{i[0]}", "{q(i[2])}", "{q(i[3])}", Res.drawable.appicon_{i[0]}),\n' for i in ICONS + PHOTOS if i[1] == g) + '    )),\n' for g, ge, gf in GROUPS if any(i[1] == g for i in ICONS + PHOTOS)) + ')\n')
    print(len(ICONS) + len(PHOTOS), 'icons')

if __name__ == '__main__': main()
