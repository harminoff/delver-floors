"""The townsfolk as they are first drawn, for the art model to redraw as the game's own artist would (redraw.py).

Each is drawn here, by code and in the game's colours, from three sides: from the front (turned a little to one side, as
the game's people are), from the side in mid-stride, walking to the left (or stood, 's'), and from behind. Built as the game's people
are: a big head, a heavy brow, small eyes, a red ear, thick bare arms, short legs. No dot of the game's pictures is in them.
"""
from PIL import Image

import beasts

T = 32
VIEWS = 'fwb'

FAIR = ['#5e2423', '#8d3b33', '#be6e4c', '#ee9f7d', '#f1c9b6']
TAN = ['#4a222b', '#6b291c', '#a55946', '#d78e5c', '#ee9f7d']
DARK = ['#321724', '#321724', '#3f1c21', '#5e2423', '#8d3b33']
OUT = '#321724'
EAR = '#d04648'


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


class Pic:
    def __init__(self):
        self.im = Image.new('RGBA', (T, T), (0, 0, 0, 0))
        self.p = self.im.load()

    def dot(self, x, y, c):
        if 0 <= x < T and 0 <= y < T:
            self.p[x, y] = rgb(c) if c else (0, 0, 0, 0)

    def box(self, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.dot(x, y, c)

    def row(self, y, x0, x1, ramp, light=0.35, dark=0.75):
        """A row lit from the left: the ramp's light, its middle and its shadow, dark at both ends."""
        for x in range(x0, x1 + 1):
            k = (x - x0) / max(1, x1 - x0)
            self.dot(x, y, ramp[2] if k < light else ramp[1] if k < dark else ramp[0])


def arm(p, x, y, sleeve, skin, long_, wide=4, tall=7):
    """An arm hanging, thick, a hand at the end of it; x, y its top left."""
    for k in range(tall):
        w = wide - (1 if k in (0, tall - 1) else 0)
        cloth = k < (tall - 2 if long_ else 3)
        r = sleeve if cloth else skin[1:4]
        for i in range(w):
            p.dot(x + i, y + k, r[2] if i < w - 1 else r[0] if k > tall - 3 else r[1])
    p.dot(x, y + tall - 1, skin[2])


def lined(p):
    """With a dark line round it."""
    im = p.im.copy()
    q = im.load()
    for y in range(T):
        for x in range(T):
            if not p.p[x, y][3] and any(0 <= x + a < T and 0 <= y + b < T and p.p[x + a, y + b][3] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                q[x, y] = rgb(OUT)
    return im


def draw(who, view):
    if 'beast' in who:
        return beasts.draw(who, view)
    p = Pic()
    child = who.get('child', False)
    sk = who.get('skin', FAIR)
    hair, cloth = who['hair'], who['cloth']
    legs, skirt = who.get('legs', ['#3f1c21', '#5e2423', '#8d3b33']), who.get('skirt')
    boots = who.get('boots', '#3f1c21')
    side = view in 'sw'
    foot = 30
    top = 20 if not child else 23                   # the shoulders
    x0, x1 = (10, 20) if not side else (11, 19)     # the body
    if child:
        x0, x1 = x0 + 1, x1 - 1
    if who.get('stout'):
        x0, x1 = x0 - 1, x1 + 1
    # The legs: two, apart, short.
    if view == 'w':
        p.box(9, foot - 2, 12, foot - 1, legs[1]); p.box(8, foot - 1, 10, foot, boots)
        p.box(17, foot - 2, 19, foot - 1, legs[0]); p.box(18, foot - 1, 21, foot - 1, boots); p.box(20, foot - 2, 21, foot - 2, boots)
    elif view == 's':
        p.box(13, foot - 2, 17, foot - 1, legs[1]); p.box(17, foot - 2, 17, foot - 1, legs[0]); p.box(12, foot, 17, foot, boots)
    else:
        p.box(x0 + 1, foot - 2, x0 + 3, foot - 1, legs[1]); p.box(x0, foot, x0 + 3, foot, boots)
        p.box(x1 - 3, foot - 2, x1 - 1, foot - 1, legs[0]); p.box(x1 - 3, foot, x1, foot, boots)
    # The far arm, behind the body.
    long_ = who.get('sleeves') == 'long'
    tall = 7 if not child else 5
    if view in 'fb':
        arm(p, x1 - 1, top + 1, [cloth[0], cloth[0], cloth[1]], sk, long_, 5, tall)
    # The body.
    hem = foot - (1 if skirt else 3)
    waist = top + (5 if not child else 3)
    for y in range(top, hem + 1):
        r = skirt if skirt and y > waist else cloth if y <= waist else who.get('breeches', cloth)
        out = 1 if skirt and y > waist + 1 else 0
        p.row(y, x0 - out, x1 + out, r)
    if skirt and not who.get('robe'):
        for x in range(x0 + 1, x1, 4):
            p.box(x, waist + 2, x, hem, skirt[0])
    p.box(x0, waist, x1, waist, who.get('belt', '#3f1c21'))
    front = view == 'f'
    if who.get('apron'):
        a = who['apron']
        if front:
            p.box(x0 + 3, top + 2, x1 - 2, hem - 1, a[1]); p.box(x1 - 3, top + 2, x1 - 2, hem - 1, a[0]); p.box(x0 + 3, waist, x1 - 2, waist, a[0])
        elif side:
            p.box(x0, top + 2, x0 + 2, hem - 1, a[1]); p.box(x0, waist, x0 + 2, waist, a[0])
        else:
            p.box(x0, waist, x1, waist, a[1]); p.box(14, waist + 1, 16, waist + 3, a[0])
    if who.get('collar'):
        p.box(x0, top, x1, top + 1, who['collar'][1]); p.box(x0, top, x0 + 4, top, who['collar'][2])
    if who.get('open') and front:
        p.box(15, top + 1, 16, waist - 1, who['open'])
    if who.get('strap'):
        for k in range(waist - top + 2):
            p.box(x0 + 1 + k, top + k, x0 + 2 + k, top + k, who['strap'])
    if who.get('rope'):
        p.box(x0, waist, x1, waist, '#e5ca55')
        if front:
            p.box(16, waist + 1, 16, waist + 3, '#a67219')
    if who.get('buckle') and front:
        p.box(15, waist - 1, 17, waist + 1, '#e5ca55'); p.dot(16, waist, '#a67219')
    # The near arm.
    if side:
        arm(p, 13 if view == 's' else 11, top + 1, cloth, sk, long_, 5, tall)
    else:
        arm(p, x0 - 3, top + 1, cloth, sk, long_, 5, tall + 1)
    # The head: no wider than the body, a little forward of it.
    ht = top - 11
    a0, a1 = 10, 20
    if side:
        a0, a1 = 10, 19
    chin = top
    for y in range(ht, chin + 1):
        cut = 1 if y in (ht, chin) else 0
        for x in range(a0 + cut, a1 - cut + 1):
            p.dot(x, y, sk[3] if x < a1 - 2 else sk[2])
    p.box(a0 + 1, chin, a1 - 1, chin, sk[2])
    eye = ht + 6
    brow = who.get('brow', hair[0])
    mood = who.get('mood', 'flat')
    if front:
        # Square to whoever looks: two eyes, two ears, the nose in the middle.
        p.box(11, eye - 1, 13, eye - 1, brow); p.box(17, eye - 1, 19, eye - 1, brow)
        p.dot(12, eye, '#deeed6'); p.dot(13, eye, OUT)
        p.dot(17, eye, OUT); p.dot(18, eye, '#deeed6')
        p.box(15, eye + 1, 15, eye + 2, sk[2])
        if mood == 'grin':
            p.box(13, eye + 4, 17, eye + 4, '#deeed6'); p.box(14, eye + 5, 16, eye + 5, sk[1])
        elif mood == 'smile':
            p.box(13, eye + 4, 17, eye + 4, sk[0]); p.dot(12, eye + 3, sk[0]); p.dot(18, eye + 3, sk[0])
        else:
            p.box(13, eye + 4, 17, eye + 4, sk[0])
        p.box(9, eye, 9, eye + 2, EAR); p.box(21, eye, 21, eye + 2, EAR)
    elif side:
        p.box(10, eye - 1, 13, eye - 1, brow)
        p.dot(11, eye, '#deeed6'); p.dot(12, eye, OUT)
        p.box(9, eye + 1, 9, eye + 2, sk[3])
        p.box(10, eye + 4, 12, eye + 4, '#deeed6' if mood == 'grin' else sk[0])
        if mood != 'flat':
            p.dot(13, eye + 3, sk[0])
        p.box(16, eye, 17, eye + 2, EAR); p.dot(16, eye + 1, sk[1])
    else:
        p.dot(9, eye + 1, sk[2]); p.dot(21, eye + 1, sk[1])
    # The beard.
    b = who.get('beard')
    if b and view != 'b':
        c0, c1 = (10, 20) if front else (9, 15)
        for y in range(eye + 2, eye + 9):
            cut = max(0, y - eye - 5)
            for x in range(c0 + cut, c1 - cut + 1):
                if y == eye + 2 and (11 < x < 19 if front else x < 13):
                    continue
                p.dot(x, y, b[2] if (x + y) % 4 == 0 and x < c1 - 2 else b[1] if x < c1 - 1 else b[0])
        p.box(*((13, eye + 4, 17, eye + 4) if front else (10, eye + 4, 12, eye + 4)), '#deeed6' if mood == 'grin' else OUT)
    # The hair: a cap of it with an uneven top, then what hangs.
    style = who.get('style', 'short')
    if style != 'bald':
        rough = who.get('rough', [0, 1, 1, 2, 1, 2, 2, 1, 2, 1, 1, 0])      # how high it stands, from the front of the head to the back
        h0 = a0 - 1
        for i, up in enumerate(rough):
            x = h0 + i
            low = ht + (3 if view != 'b' else 6)
            if front and 10 < x < 20:
                low = ht + 3 + (1 if x in (12, 16, 17) else 0) - (1 if x == 14 else 0)
            if side and x < 14:
                low = ht + (3 if x != 11 else 4)
            for y in range(ht - up + 1, low + 1):
                p.dot(x, y, hair[2] if (x + y) % 5 in (0, 1) and x < h0 + 7 and y < low else hair[1] if x < h0 + 9 else hair[0])
        end = h0 + len(rough) - 1
        if front:
            p.box(10, ht + 3, 10, eye - 1, hair[1]); p.box(end - 1, ht + 3, end, eye - 1, hair[0])
            if style in ('long', 'braids'):
                p.box(end - 1, eye, end, eye + 2, hair[0])
            if style == 'long':
                for y in range(eye + 2, top + 5):
                    w = 2 + (y > top) - (y > top + 3)
                    p.box(10 - w, y, 10, y, hair[1]); p.dot(10 - w + y % 2, y, hair[2])
                p.box(end - 1, eye + 2, end + (1 if style == 'long' else 0), top + 3, hair[0]); p.box(end - 1, eye + 3, end - 1, top + 2, hair[1])
        elif side:
            low = {'short': eye + 2, 'bun': eye + 2, 'braids': eye + 3, 'long': top + 6}[style]
            for y in range(ht + 3, low + 1):
                a = 14 if y < eye else 18
                z = end + (1 if y > top else 0) - (1 if y == low else 0)
                for x in range(a, z + 1):
                    p.dot(x, y, hair[2] if (x + y // 2) % 4 == 0 else hair[1] if x < z - 1 else hair[0])
        else:
            low = {'short': eye + 3, 'bun': eye + 2, 'braids': eye + 3, 'long': top + 6}[style]
            for y in range(ht + 3, low + 1):
                cut = (max(0, y - low + 2) if style != 'long' else 1 if y == low else 0) - (1 if style == 'long' and y > top else 0)
                for x in range(h0 + cut, end - cut + 1):
                    p.dot(x, y, hair[2] if (x + y // 2) % 5 == 0 and x < end - 3 else hair[1] if x < end - 2 else hair[0])
        if style == 'bun':
            bx = 14 if not side else 18
            p.box(bx, ht - 5, bx + 4, ht - 2, hair[1]); p.box(bx + 1, ht - 6, bx + 3, ht - 6, hair[1]); p.box(bx + 1, ht - 5, bx + 2, ht - 5, hair[2]); p.box(bx + 4, ht - 5, bx + 4, ht - 2, hair[0]); p.dot(bx + 3, ht - 3, hair[0])
        if style == 'braids':
            for bx in {'f': (7, 22), 'b': (7, 22), 's': (18,), 'w': (18,)}[view]:
                for y in range(eye + 2, top + 5):
                    p.box(bx, y, bx + 1, y, hair[2] if y % 3 else hair[0])
                p.box(bx, top + 5, bx + 1, top + 5, '#d04648')
    else:
        p.box(13, ht + 1, 14, ht + 2, sk[4])
    # What is on the head.
    hat = who.get('hat')
    if hat == 'straw':
        s = ['#a67219', '#da8b31', '#e5ca55']
        for y, a, z in ((ht - 3, 13, 17), (ht - 2, 12, 19), (ht - 1, 12, 19), (ht, 11, 20)):
            p.row(y, a, z, s)
        p.box(11, ht + 1, 20, ht + 1, '#8b292a')
        p.row(ht + 2, 6, 24, s); p.row(ht + 3, 5, 26, s); p.box(5, ht + 4, 8, ht + 4, '#a67219'); p.box(22, ht + 4, 25, ht + 4, '#a67219'); p.box(9, ht + 4, 21, ht + 4, '#5e2423')
    elif hat == 'helm':
        s = ['#495b79', '#8595a1', '#9cc2cd']
        for y, a, z in ((ht - 3, 13, 18), (ht - 2, 11, 19), (ht - 1, 10, 20), (ht, 9, 21), (ht + 1, 9, 21), (ht + 2, 9, 21)):
            p.row(y, a, z, s)
        p.box(12, ht - 1, 13, ht, '#deeed6'); p.box(8, ht + 3, 22, ht + 3, '#495b79'); p.box(8, ht + 3, 13, ht + 3, '#8595a1')
        if front:
            p.box(16, ht + 3, 16, eye + 1, '#8595a1')
    elif hat == 'scarf':
        s = who['hatc']
        for y in range(ht - 1, ht + 4):
            a, z = (10, 21) if y > ht - 1 else (12, 19)
            p.row(y, a - (side and y > ht - 1), z, s)
        for x in (11, 15, 18):
            p.dot(x, ht + 1, '#f1c9b6'); p.dot(x + 2, ht + 3, '#f1c9b6')
        if front:
            p.box(9, ht + 3, 10, top - 1, s[1]); p.box(10, top, 11, top, s[1]); p.box(21, ht + 3, 21, top, s[0]); p.box(13, top + 1, 18, top + 1, s[2]); p.box(14, top + 2, 15, top + 3, s[1])
        else:
            for y in range(ht + 4, top + 3):
                p.row(y, (15 if side else 10) + max(0, y - top), 21 - max(0, y - top), s)
    elif hat == 'cap':
        s = who['hatc']
        for y, a, z in ((ht - 2, 13, 20), (ht - 1, 11, 22), (ht, 10, 23), (ht + 1, 10, 23), (ht + 2, 10, 22)):
            p.row(y, a, z, s)
        p.box(10, ht + 3, 20, ht + 3, s[0])
    if who.get('spear'):
        sx = {'f': 5, 's': 6, 'w': 6, 'b': 5}[view]
        p.box(sx, 6, sx, 30, '#8d3b33'); p.box(sx + 1, 6, sx + 1, 30, '#5e2423')
        p.box(sx - 1, 3, sx + 2, 5, '#8595a1'); p.box(sx, 1, sx, 5, '#9cc2cd'); p.dot(sx, 0, '#deeed6')
        hy = top + 3
        p.box(sx - 1, hy, sx + 2, hy + 3, sk[3]); p.box(sx + 2, hy, sx + 2, hy + 3, sk[2])
    if who.get('basket') and view != 'b':
        bx, by = (3, top + 5) if front else (9, top + 6)
        p.box(bx, by, bx + 8, by + 4, '#69493a'); p.box(bx + 1, by + 1, bx + 6, by + 1, '#d78e5c'); p.box(bx + 1, by + 3, bx + 5, by + 3, '#8d6043')
        for k, c in enumerate(who['basket']):
            p.box(bx + 1 + 2 * k, by - 1 - k % 2, bx + 2 + 2 * k, by, c)
    return lined(p)


BLUE, TEAL, GREEN, PLUM, RUST, EARTH = ['#14214b', '#223553', '#495b79'], ['#223553', '#23869f', '#52c4e2'], ['#1d5732', '#428236', '#88ad2e'], ['#591c34', '#8a276e', '#b651c5'], ['#591c34', '#8b292a', '#d04648'], ['#3c2626', '#563930', '#8d6043']

# In the order OverworldFolk has them. `say` is what the art model is told each is.
FOLK = [
    dict(name='Marta', say='a sturdy innkeeper woman with auburn hair tied up in a bun on top of her head, a teal blue dress and a cream apron',
         hair=['#3f1c21', '#5e2423', '#8d3b33'], style='bun', cloth=TEAL, skirt=['#223553', '#23869f', '#23869f'], apron=['#d9867a', '#f1c9b6'], mood='smile'),
    dict(name='Bram', say='an old farmer with a wide yellow straw hat, a short grey beard, a brown shirt and green trousers',
         hair=['#615c54', '#7e7c78', '#a89ea3'], beard=['#615c54', '#908d90', '#a89ea3'], cloth=['#3f1c21', '#6b291c', '#a55946'], breeches=['#1d5732', '#428236', '#428236'], legs=['#1d5732', '#428236', '#428236'], hat='straw', skin=TAN, mood='grin'),
    dict(name='Nell', say='a small girl child with yellow blond hair in two braids and an orange dress', child=True,
         hair=['#a67219', '#da8b31', '#e5ca55'], style='braids', cloth=['#8d3b33', '#d78e5c', '#ee9f7d'], skirt=['#7d2b2c', '#bc484a', '#d04648'], legs=['#be6e4c', '#ee9f7d', '#ee9f7d'], mood='grin', brow='#a67219'),
    dict(name='Wick', say='a small boy child with messy dark brown hair, a green shirt and brown shorts', child=True,
         hair=['#321724', '#3f1c21', '#5e2423'], cloth=GREEN, breeches=['#3f1c21', '#6b291c', '#8d3b33'], legs=['#a55946', '#d78e5c', '#d78e5c'], skin=TAN, mood='grin', rough=[0, 1, 2, 1, 3, 1, 3, 2, 3, 1, 2, 0]),
    dict(name='Edda', say='an old woman with a red spotted headscarf tied under her chin and a dark plum dress, carrying a wicker basket of bread',
         hair=['#615c54', '#908d90', '#a89ea3'], cloth=['#300d36', '#412f56', '#8a525e'], skirt=['#300d36', '#412f56', '#412f56'], hat='scarf', hatc=['#591c34', '#8b292a', '#d04648'], basket=['#da8b31', '#d78e5c', '#da8b31'], mood='smile'),
    dict(name='Garrick', say='a town watchman with a round steel helmet, a thick dark brown beard and a dark blue tunic with a brass buckle, holding an upright spear',
         hair=['#321724', '#3f1c21', '#563930'], beard=['#321724', '#3f1c21', '#563930'], cloth=BLUE, breeches=BLUE, legs=['#25241e', '#3c343f', '#3c343f'], hat='helm', buckle=True, spear=True),
    dict(name='Lysa', say='a young grocer woman with long loose golden blond hair and a green dress',
         hair=['#a67219', '#da8b31', '#e5ca55'], style='long', cloth=['#1d5732', '#285f41', '#4d905c'], skirt=['#1d5732', '#285f41', '#285f41'], collar=['#1d5732', '#4d905c', '#6aba7b'], mood='smile', brow='#8d3b33'),
    dict(name='Father Aldo', say='a priest with short brown hair and a long brown monk robe tied with a yellow rope',
         hair=['#3c2626', '#563930', '#8d6043'], cloth=EARTH, skirt=['#3c2626', '#563930', '#69493a'], sleeves='long', rope=True, robe=True, stout=True, mood='smile', collar=['#3c2626', '#69493a', '#8d6043']),
    dict(name='Dunn', say='a strong young blacksmith with dark brown skin, short black hair, a short black beard, a yellow ochre shirt and a brown leather apron',
         hair=['#1b1b26', '#1b1b26', '#2e212d'], beard=['#1b1b26', '#1b1b26', '#2e212d'], cloth=['#a67219', '#da8b31', '#e5ca55'], legs=['#25241e', '#3c343f', '#3c343f'], breeches=['#25241e', '#3c343f', '#3c343f'], apron=['#69493a', '#8d6043'], skin=DARK, stout=True),
    dict(name='Wynn', say='a stout baker with a bushy orange beard, a floppy teal blue cap and a cream white shirt',
         hair=['#6b291c', '#a55946', '#da8b31'], beard=['#8d3b33', '#be6e4c', '#da8b31'], cloth=['#8d6043', '#f1c9b6', '#f3f3f3'], breeches=['#223553', '#495b79', '#6b84a1'], legs=['#223553', '#495b79', '#6b84a1'], hat='cap', hatc=TEAL, stout=True, mood='grin'),
    dict(name='Rosalind', say='a young flower seller with long bright red hair and a purple dress, carrying a basket of flowers',
         hair=['#7d2b2c', '#bc484a', '#d78e5c'], style='long', cloth=PLUM, skirt=['#4b1454', '#8a276e', '#8a276e'], basket=['#d04648', '#f3f3f3', '#e5ca55'], mood='grin', brow='#7d2b2c'),
    dict(name='Ansel', say='an old traveller with dark brown skin, short white hair, a short white beard, a dark green coat and a leather satchel strap',
         hair=['#8595a1', '#a89ea3', '#f3f3f3'], cloth=['#222d2b', '#285f41', '#4d905c'], breeches=['#3c2626', '#563930', '#69493a'], legs=['#3c2626', '#563930', '#69493a'], skin=DARK, open='#be6e4c', sleeves='long', strap='#6b291c', beard=['#a89ea3', '#deeed6', '#f3f3f3'], brow='#a89ea3'),
]

# The town's beasts, after the twelve in every sheet (beasts.py draws them): a coat's shadow, middle and light, and its belly.
FOLK += [
    dict(name='White hen', beast='hen', say='a plump white farm hen with a red comb and a yellow beak', coat=['#8595a1', '#c4ccc0', '#f1efe0']),
    dict(name='Brown hen', beast='hen', say='a plump russet brown farm hen with a red comb and a yellow beak', coat=['#5e2423', '#8c4a34', '#be6e4c']),
    dict(name='Button', beast='dog', say='a shaggy brown farm dog with a big head, drooping dark ears, a pale muzzle and a dark red collar', coat=['#443424', '#7a5038', '#a87850', '#d9b08c']),
    dict(name='The cat', beast='cat', say='a grey tabby cat with a big head, pointed ears and yellow eyes', coat=['#3a3438', '#615c54', '#8d8780', '#c9c4b8']),
]

# Who stands where the game's own Joff and mage did, now that those two sit by the fire in the square: Bran the smith, and
# the keepers of the weapons and the potions. They keep to their places, so they have no steps.
FOLK += [
    dict(name='Bran', say='a broad old blacksmith with a bald head, a huge grey moustache and beard, a dark red shirt and a heavy dark brown leather apron',
         hair=['#495b79', '#7e7c78', '#a89ea3'], beard=['#495b79', '#7e7c78', '#a89ea3'], cloth=['#4a222b', '#7d2b2c', '#a53a36'], breeches=['#25241e', '#3c343f', '#3c343f'], legs=['#25241e', '#3c343f', '#3c343f'], apron=['#3c2626', '#69493a'], style='bald', skin=TAN, stout=True, still=True),
    dict(name='Isolde', say='a tall swordswoman shopkeeper with short straight black hair, a steel blue tunic and a tan leather sword strap across the chest',
         hair=['#1b1b26', '#2e212d', '#412f56'], cloth=['#223553', '#495b79', '#6b84a1'], breeches=['#3c2626', '#563930', '#563930'], legs=['#3c2626', '#563930', '#563930'], strap='#d78e5c', buckle=True, still=True),
    dict(name='Sabine', say='a thin old apothecary with wild white hair, a long emerald green robe with a pale yellow collar',
         hair=['#8595a1', '#a89ea3', '#f3f3f3'], cloth=GREEN, skirt=GREEN, sleeves='long', robe=True, collar=['#a67219', '#e5ca55', '#e5ca55'], brow='#a89ea3', mood='smile', rough=[2, 1, 3, 2, 3, 1, 3, 2, 3, 1, 3, 2], still=True),
]


if __name__ == '__main__':
    import sys
    S = 5
    b = Image.new('RGB', (len(FOLK) * T * S, len(VIEWS) * T * S), (90, 92, 104))
    for i, w in enumerate(FOLK):
        for j, v in enumerate(VIEWS):
            g = draw(w, v).resize((T * S, T * S), 0)
            b.paste(g, (i * T * S, j * T * S), g)
    b.save(sys.argv[1])
