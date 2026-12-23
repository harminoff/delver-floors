"""The town's hens, dog and cat: as they are first drawn, for the art model to redraw (redraw.py), and their steps.

The game has no such beasts; what it has that is nearest (its spider, its worm, its bat, the shaggy sleeper by the fire)
says how they should be: drawn at the size they are, so that a dot of a hen is as big as a dot of a person; a big head
low before the body; a coat in clumps, dark, with little light on it; four pictures to a walk, the body never still in
two of them; and at rest they breathe. No dot of the game's pictures is in them.

Six pictures of each: from the side (looking left), the front and behind, on its feet and then at rest: a hen with its
head down, a dog or a cat sat. Each letter is a dot, the lowest row is the ground; the dark line round them comes after.
"""
from PIL import Image

T = 32
VIEWS = 'lsfgbc'
CLEAR = (0, 0, 0, 0)
OUT = '#321724'

# a, b, c, d: the coat from its shadow to its light, and the paler belly or muzzle.
WAYS = {
    'dog': {'l': """
.....bbb...............c
...bccccba............cb
..bccccbaaa...........cb
..cocccbaaaa..........bb
.ccewcbbaaaa.........cba
dddddcbbaaaabbbbcbb.ccba
ooddddcboaabcccccccccbba
.dddddcbrraccccbcccccbba
..oodcbrrrrbcccbbccbbbaa
.....bbrrbbbcbbbbbbbbbaa
......dbbbbbbbabbbabbaaa
......ddcbbabbaabbabbbaa
.......dcba.baaa..acbaaa
.......cba..aba....bbaaa
.......cba...ba....cb.aa
.......cb....ba....cb.ba
......dcb...dba...dcb.ba
""", 's': """
.....bbb..........
...bccccba........
..bccccbaaa.......
..cocccbaaaa......
.ccewcbbaaaa......
dddddcbbaaaa......
ooddddcboaab......
.dddddcbrrabb.....
..oodcbrrrrbbb....
.....bbrrbbcbbb...
.....dccbbbccbbb..
.....ddccbbbccbba.
.....ddcbabbcccbba
.....dccbabcccccba
......ccbabccccbba
......ccbabbccbbaa.cc
......ccb.abbcbbaabcc
.....ddcb.dccbbaabbb.
""", 'f': """
....bccccb....
..abccccccba..
.aabccccccbaa.
aaabocccocbaaa
aaacewccwecaaa
aaacccddcccaaa
aaabcdoodcbaaa
.aabddoodddaa.
..aabddddcba..
...brrooorrb..
..bcrrrrrrcb..
..bccdddddcba.
..bcddddddcba.
..bccddddccba.
..bcbdddbbcba.
..bcb.bb.bcba.
..bcb....bcb..
..dcd....dcd..
""", 'g': """
....bccccb....
..abccccccba..
.aabccccccbaa.
aaabocccocbaaa
aaacewccwecaaa
aaacccddcccaaa
aaabcdoodcbaaa
.aabddoodddaa.
..aabddddcba..
...brrooorrb..
..bccrrrrccb..
..bcddddddcb..
.bccdddddccbb.
.bbcddddddcbb.
bbbccddddccbba
bcbccbddbccbba
bccbccbabccbca
.dccdcbabcdccd
""", 'b': """
....bccccb....
..abccccccba..
.aabccccccbaa.
aaabbccccbbaaa
aaabbbccbbbaaa
aaabbbbbbbbaaa
aaaabbccbbaaaa
.aa.bbccbb.aa.
...rrrccrrrr..
...bbbccbbba..
..bccbcbccbb..
..bccccccbcba.
..bcccccccbba.
..bbccccbcbba.
..bcbbbbbbcba.
..bcb.aa.bcba.
..bcb....bcb..
..bcb....bcb..
""", 'c': """
....bccccb....
..abccccccba..
.aabccccccbaa.
aaabbccccbbaaa
aaabbbccbbbaaa
aaabbbbbbbbaaa
aaaabbbbbbaaaa
.aa.bbbbbb.aa.
...rrrrrrrrr..
...bbbcbbbba..
..bcccccbbba..
..bccccccbbba.
.bbcccccccbba.
.bcccccccbbbaa
.bcccccccbbbaa
.bbccccccbbbaa
bbbbbccccbbaaacc
.bbbabbbcbbaccc.
"""},
    'cat': {'l': """
.b...b..........b.
.bb.bbb........cb.
cbbbbbba.......b..
bcbcbbbba......b..
beybeybba......ab.
bbdpdbba........b.
.dddbbaabcbabbabb.
...abbacbbabbabbba
...bbbbbbabbabbbaa
...dbbabbabbabbbaa
....ddddbaaab.bbaa
....cba..aa..cbaa.
....cb...aa..cb.a.
....db...da.db.da.
""", 's': """
.b...b......
.bb.bbb.....
cbbbbbba....
bcbcbbbba...
beybeybba...
bbdpdbba....
.dddbbaa....
..dbbbaba...
..ddbbbabb..
..ddbbabbba.
..ddbabbaba.
...dbabbbbaa
...cbabbabaa
...cbaabbbaa
..dcb.dbbbaabb.
""", 'f': """
b.......b
bb.....bb
bcbbbbbcb
bbcabacba
beybbbyea
bbddpddba
.bddpddba
..abddba.
..bcddba.
.bbdddbba
.bcbddbba
.bcb.bcba
.cb...cb.
.db...db.
""", 'g': """
b.......b
bb.....bb
bcbbbbbcb
bbcabacba
beybbbyea
bbddpddba
.bddpddba
..abddba..
..bcdddb..
.bbdddbba.
.bcdddbbb.
bbccdcbbba
bacbdcbaba
bacbacbaba
bbcbacbbba.
bdcddcdbabbb
""", 'b': """
b.......b
bb.....bb
bbbbbbbbb
bbabababa
bbbbbbbba
bbabababa
.bbbbbba.
...bcba...
..bbcbba..
.bbabaaba.
.bcbbbbba.
.bcabbaba.
.cba.acba.
.cb...cb..
.cb...cb..
""", 'c': """
b.......b
bb.....bb
bbbbbbbbb
bbabababa
bbbbbbbba
bbabababa
.bbbbbba..
..bbcbba..
.bbbcbbba.
.babbbaba.
bbbbcbbbba
babbbbbaba
bbbabaabba
babbbbbbaa
bbbbbbbbaabb
.bbbbbaaabbb
"""},
    'hen': {'l': """
..r........
.rrr.......
.ccb.....b.
yecbb...bcb
yybbb..bccb
.rbbbbbbccb
.rcbbbccbba
..ccbccccba
..cccaccba.
...ccbaaa..
....bbba...
.....yy....
.....yy....
....yy.....
""", 's': """
.........b.
........bcb
.....bbbccb
...bbcccbcb
..bbccccbba
.bbccaccba.
.bbbccaaba.
.rcbbbaaa..
rrccb.yy...
.recb.yy...
..yy.yy....
""", 'f': """
...rr...
...rr...
..cccb..
.eccbeb.
..cyybb.
..crrbb.
.bcrrbba
bcccbbba
bccccbba
bcacbaba
.bccbba.
..bbba..
..y..y..
..y..y..
.yy..yy.
""", 'g': """
....cb....
...cccb...
..bbccbb..
.bccbbccb.
bccccccbba
bcacbcacba
bcaccbacba
.bcrrrcba.
..brrrba..
..eccbeb..
.yycyybyy.
""", 'b': """
...rr...
...rr...
..ccbb..
..cbbb..
..cccb..
.bccbba.
bccccbba
bcbcbbba
bcccbaba
bbccbbaa
.bbcbba.
..bbba..
..y..y..
..y..y..
.yy..yy.
""", 'c': """
....cb....
...cccb...
..bcccbb..
.bbccbbba.
.bcccccba.
bbcbcbbaba
bccccbbbba
.bccbbbba.
..bbbbba..
..y..y....
.yy..yy...
"""}}

# Rows left out of a picture from the front or behind, so that a beast is as tall there as it is from the side.
SPARE = {'dog': {'f': (11, 24, 25, 26), 'g': (11, 24, 25), 'b': (11, 12, 21, 23), 'c': (12, 23, 24)}, 'cat': {'f': (27,), 'g': (25,)}}
# Dots put right by hand: a stray one taken out, an eye that was lost.
MEND = {'Brown hen': {'f': {(13, 20): 'c', (14, 20): 'o', (17, 20): 'o', (18, 20): 'b', (14, 19): 'c', (15, 19): 'c', (16, 19): 'c', (17, 19): 'b', (15, 21): 'r', (16, 21): 'r', (14, 31): 'y', (19, 31): 'y', (18, 31): 'y'}}, 'Button': {'f': {(23, 31): None}}, 'The cat': {'s': {(8, 21): 'y'}}}

# Where each is taken apart, in those pictures: the head, the tail's tip, the first row of the legs. From the side the hips too,
# fore and hind; a box is its first and last column, first and last row. "tail" is where one is drawn that the picture has not.
RIG = {
    'White hen': dict(l=dict(legs=29, hips=(15,), head=(9, 15, 16, 24)), f=dict(legs=29, head=(10, 21, 14, 23)), b=dict(legs=30, head=(10, 21, 14, 21)),
                      s=dict(head=(8, 13, 25, 31)), g=dict(head=(13, 18, 26, 31))),
    'Brown hen': dict(l=dict(legs=29, hips=(15,), head=(9, 14, 15, 23)), f=dict(legs=29, head=(11, 20, 15, 22)), b=dict(legs=29, head=(12, 19, 14, 20)),
                      s=dict(head=(8, 12, 25, 31)), g=dict(head=(13, 18, 26, 31))),
    'Button': dict(l=dict(legs=27, hips=(11, 25), head=(2, 14, 12, 22), tail=(25, 28, 12, 17)), f=dict(legs=28, head=(6, 26, 7, 21)), b=dict(legs=27, head=(7, 26, 7, 20)),
                   s=dict(head=(2, 15, 12, 21), tail=(20, 26, 27, 31)), g=dict(head=(5, 24, 9, 22)), c=dict(head=(5, 24, 9, 20))),
    'The cat': dict(l=dict(legs=29, hips=(13, 23), head=(6, 14, 17, 25), tail=(21, 25, 17, 20)), f=dict(legs=29, head=(9, 21, 14, 24)), b=dict(legs=28, head=(9, 21, 15, 23)),
                    s=dict(head=(6, 14, 16, 23), tail=(20, 25, 28, 31)), g=dict(head=(9, 21, 14, 24)), c=dict(head=(9, 21, 15, 22))),
}


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def paint(who):
    a, b, c = who['coat'][:3]
    return {'a': a, 'b': b, 'c': c, 'd': who['coat'][-1], 'o': OUT, 'e': OUT, 'w': '#deeed6', 'r': '#8b292a' if who['beast'] == 'dog' else '#d04648',
            'y': '#e5ca55' if who['beast'] == 'cat' else '#da8b31', 'p': '#a55946'}


def lined(im):
    """With a dark line round it."""
    p, q = im.load(), im.copy()
    o = q.load()
    for y in range(T):
        for x in range(T):
            if not p[x, y][3] and any(0 <= x + a < T and 0 <= y + b < T and p[x + a, y + b][3] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                o[x, y] = rgb(OUT)
    return q


def draw(who, view):
    rows = WAYS[who['beast']][view].strip('\n').split('\n')
    wide = max(map(len, WAYS[who['beast']][{'l': 'l', 's': 'l'}.get(view, 'f')].strip('\n').split('\n')))
    im, c = Image.new('RGBA', (T, T), CLEAR), paint(who)
    p = im.load()
    x0, y0 = (T - wide) // 2, T - len(rows)
    for y, row in enumerate(rows):
        for x, k in enumerate(row):
            if k != '.':
                p[x0 + x, y0 + y] = rgb(c[k])
    return lined(im)


def settled(who, view, im):
    """A picture of folk_art.png made ready: the spare rows out, what was lost put back, its feet on the ground."""
    out = SPARE.get(who['beast'], {}).get(view, ())
    b = Image.new('RGBA', (T, T), CLEAR)
    kept = [y for y in range(T) if y not in out]
    for k, y in enumerate(kept):
        b.paste(im.crop((0, y, T, y + 1)), (0, k + len(out)))
    c = paint(who)
    for q, k in MEND.get(who['name'], {}).get(view, {}).items():
        b.putpixel(q, rgb(c[k]) if k else CLEAR)
    return b


def moved(im, box, dx, dy, held=True):
    """A part shifted a dot or so. What it leaves behind on the body's side (under it, and to its right) stays as it was
    when it is held; elsewhere nothing is left."""
    if not (dx or dy):
        return im
    x0, x1, y0, y1 = box[0], box[1] + 1, box[2], box[3] + 1
    part, im = im.crop((x0, y0, x1, y1)), im.copy()
    im.paste(CLEAR, (x0, y0, x1 + (min(dx, 0) if held else 0), y1 + (min(dy, 0) if held else 0)))
    b = Image.new('RGBA', (T, T), CLEAR)
    b.paste(part, (x0 + dx, y0 + dy))
    im.alpha_composite(b)
    return im


def strip(who, dots, k='b', tip=None):
    """A tail or a leg: a line of dots two wide, with its dark edge."""
    im, c = Image.new('RGBA', (T, T), CLEAR), paint(who)
    for i, (x, y) in enumerate(dots):
        for a in (0, 1):
            if 0 <= x + a < T and 0 <= y < T:
                im.putpixel((x + a, y), rgb(c[tip if tip and i >= len(dots) - 2 else k]))
    return lined(im)


def under(im, part):
    part = part.copy()
    part.alpha_composite(im)
    return part


def over(im, part):
    im = im.copy()
    im.alpha_composite(part)
    return im


def on_foot(who, art, rig, step):
    """A step of the walk to the left, 1 to 4: a pair of legs forward (a fore leg and the hind leg across from it), the body
    risen over them together, the other pair, risen again."""
    first, kind, c = rig['legs'], who['beast'], paint(who)
    apart, risen = step % 2 == 1, 1 - step % 2
    near = 1 if step in (1, 2) else -1          # the near fore leg goes forward, or the far one
    im = art.copy()
    im.paste(CLEAR, (0, first, T, T))
    if kind == 'hen':
        im = moved(im, rig['head'], -1 if apart else 0, 0)          # the head goes first, and the body after it
    elif kind == 'dog':
        im = moved(im, rig['head'], 0, 1 if apart else 0)
        im = moved(im, rig['tail'], (0, 1, 0, -1)[step - 1], 0, False)
    else:
        im = moved(im, rig['head'], 0, risen)                       # a cat's head keeps its height while its shoulders roll
        im = moved(im, rig['tail'], (0, 1, 0, -1)[step - 1], 0, False)
    legs = Image.new('RGBA', (T, T), CLEAR)

    def leg(hip, reach, lift, close):
        p = Image.new('RGBA', (T, T), CLEAR)
        top = first - 1 - risen
        for y in range(top, T - lift):
            x = round(hip + reach * (y - top) / max(1, T - 1 - top))
            wide = 1 if kind == 'hen' else 3 if kind == 'dog' and close else 2
            for k in range(wide):
                p.putpixel((x + k, y), rgb('#da8b31' if kind == 'hen' and close else '#9c5a28' if kind == 'hen' else c['c' if k == 0 and kind == 'dog' else 'b'] if close else c['a']))
        x, y = round(hip + reach), T - 1 - lift
        if kind == 'hen':
            p.putpixel((x - 1, y), rgb('#da8b31' if close else '#9c5a28'))
            if apart and reach < 0:
                p.putpixel((x - 2, y), rgb('#da8b31' if close else '#9c5a28'))
        else:
            p.putpixel((x - 1, y), rgb(c['d'] if close else c['b']))
            p.putpixel((x, y), rgb(c['d'] if close else c['b']))
        legs.alpha_composite(lined(p))

    far = 1 if kind == 'hen' else 2
    if kind == 'hen':
        hip = rig['hips'][0]
        for close in (False, True):
            ahead = near if close else -near
            leg(hip + (0 if close else far), (-3 if ahead > 0 else 2) if apart else 0, 0 if ahead > 0 else 1 if apart else 2, close)
    else:
        fore, hind = rig['hips']
        by = 3 if kind == 'dog' else 2
        for close in (False, True):
            ahead = near if close else -near
            for hip, way in ((hind, -ahead), (fore, ahead)):       # legs across from each other go together
                leg(hip + (0 if close else -far), (-by if way > 0 else by - 1) if apart else 0, 0 if apart or way > 0 else 2 if kind == 'dog' else 1, close)
    b = Image.new('RGBA', (T, T), CLEAR)
    b.alpha_composite(legs)
    b.alpha_composite(im.transform((T, T), Image.AFFINE, (1, 0, 0, 0, 1, risen)))
    return b


def ahead_or_behind(who, art, rig, step, view):
    """The same step from the front or from behind: one foot up and then the other, the head going from side to side."""
    first, kind = rig['legs'], who['beast']
    apart, risen, side = step % 2 == 1, 1 - step % 2, 1 if step in (1, 2) else -1
    legs = art.crop((0, first, T, T))
    im = art.copy()
    im.paste(CLEAR, (0, first, T, T))
    im = moved(im, rig['head'], side if apart else 0, 1 if kind == 'dog' and apart else 0)
    b = Image.new('RGBA', (T, T), CLEAR)
    mid = (rig['head'][0] + rig['head'][1] + 1) // 2
    for x0, x1, k in ((0, mid, 1), (mid, T, -1)):
        lift = (2 if kind != 'hen' else 1) if apart and k == side else 1 if not apart and k == side and kind != 'hen' else 0
        part = legs.crop((x0, 0, x1, legs.height))
        if risen and not lift:
            b.alpha_composite(part.crop((0, 0, x1 - x0, 1)), (x0, first - 1))
        b.alpha_composite(part, (x0, first - lift))
    b.alpha_composite(im.transform((T, T), Image.AFFINE, (1, 0, 0, 0, 1, risen)))
    if view == 'b' and kind != 'hen':
        b = over(b, raised(who, (0, 1, 0, -1)[step - 1] + (0 if apart else side), -risen))
    return b


def raised(who, sway, dy=0):
    """A tail held up, seen from behind."""
    if who['beast'] == 'dog':
        return strip(who, [(16 + (sway * k + 2) // 4, 25 - k + dy) for k in range(6)], 'c', 'd')
    return strip(who, [(14 + (sway * k + 2) // 4, 28 - k + dy) for k in range(6)], 'c', 'b')


def at_rest(who, art, rig, view):
    """Three pictures at rest. A hen's head down, half up, and drawn back, stood; a dog sat, breathing in, its tail across;
    a cat the same, but that in the third its eyes are shut."""
    up, down = art[0], art[1]
    if who['beast'] == 'hen':
        half = moved(down, rig[1]['head'], 0, -2 if view == 'l' else -1) if rig[1] else down.transform((T, T), Image.AFFINE, (1, 0, 0, 0, 1, 1))
        if not rig[1]:
            half.paste(down.crop((0, 29, T, T)), (0, 29))
        return [down, half, moved(up, rig[0]['head'], 1 if view != 'b' else -1, 0)]
    q = rig[1]
    breath = moved(down, q['head'], 0, -1)
    if who['beast'] == 'dog':
        if view == 'l':
            wag = moved(down, q['tail'], 0, -2)
        elif view == 'f':
            down, breath, wag = [under(f, strip(who, [(x, 28 - k) for k in range(5)], 'b', 'd')) for f, x in ((down, 23), (breath, 23), (down, 5))]
        else:
            down, breath, wag = [over(f, strip(who, [(15 + s * (k + 1), 30 - k // 3) for k in range(9)], 'c', 'd')) for f, s in ((down, 1), (breath, 1), (down, -1))]
        return [down, breath, wag]
    shut, c = down.copy(), paint(who)
    for y in range(T):
        for x in range(T):
            if shut.getpixel((x, y)) == rgb(c['y']):
                shut.putpixel((x, y), rgb(OUT))
    if view == 'l':
        shut = moved(shut, q['tail'], 0, -1)
    return [down, breath, shut]


def frames(who, six):
    """All 32 of a beast, from the six in folk_art.png: eight from the front, from behind, to the left and to the right. Stood,
    the four of the walk, and three at rest."""
    art = {v: settled(who, v, im) for v, im in zip(VIEWS, six)}
    r, out = RIG[who['name']], {}
    for v, w in (('f', 'g'), ('b', 'c'), ('l', 's')):
        walk = [on_foot(who, art[v], r[v], k) if v == 'l' else ahead_or_behind(who, art[v], r[v], k, v) for k in (1, 2, 3, 4)]
        stood = over(art[v], raised(who, 0)) if v == 'b' and who['beast'] != 'hen' else art[v]
        out[v] = [stood] + walk + at_rest(who, (art[v], art[w]), (r[v], r.get(w)), v)
    return out['f'] + out['b'] + out['l'] + [f.transpose(Image.FLIP_LEFT_RIGHT) for f in out['l']]


if __name__ == '__main__':       # python beasts.py OUT.png: the lot of them, to look at
    import sys

    import folk
    all_ = [w for w in folk.FOLK if 'beast' in w]
    b = Image.new('RGBA', (len(VIEWS) * T, len(all_) * T), (92, 94, 104, 255))
    for y, w in enumerate(all_):
        for x, v in enumerate(VIEWS):
            b.alpha_composite(draw(w, v), (x * T, y * T))
    b.resize((b.width * 7, b.height * 7), 0).save(sys.argv[1])
