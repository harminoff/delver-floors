"""The steps of the townsfolk, from the three pictures there are of each (folk_art.png): stood facing, walking to the left, from behind.

The game's people walk in four pictures: a foot forward, the body risen a dot over the feet together, the other foot
forward, risen again; the arms swing against the feet, and what is carried goes with the body. So do these. Each
picture is taken apart where RIG says (the legs from the first row under the clothes, the arms from the shoulder down)
and put together again for every step; the legs seen from the side are drawn here.

Eight frames a side: stood, the four of the walk, an arm up to strike, the blow, and one to spare.
"""
from PIL import Image

import folk

T = 32
CLEAR, OUT = (0, 0, 0, 0), folk.rgb(folk.OUT)

# For each side: the first row of the legs, then the arms that swing: first and last column, first and last row.
# Seen from the side it is the near arm, and what comes last is the first row of the hand.
RIG = {
    'Marta': dict(f=(30, (6, 10, 20, 29), (21, 24, 20, 29)), b=(30, (4, 7, 20, 28), (21, 25, 20, 28)), l=(29, (14, 18, 19, 27, 23))),
    'Bram': dict(f=(28, (6, 9, 21, 29), (21, 24, 21, 29)), b=(28, (6, 9, 20, 29), (21, 25, 20, 29)), l=(28, (12, 17, 21, 28, 23))),
    'Nell': dict(f=(29, (5, 8, 21, 26), (23, 26, 21, 26)), b=(29, (4, 8, 21, 27), (22, 26, 21, 27)), l=(28, (14, 18, 20, 26, 21))),
    'Wick': dict(f=(28, (6, 9, 21, 28), (20, 23, 21, 28)), b=(29, (5, 9, 21, 28), (21, 26, 21, 28)), l=(28, (15, 20, 22, 28, 24))),
    'Edda': dict(f=(30, None, (22, 26, 20, 27)), b=(30, (4, 7, 21, 28), (22, 26, 21, 28)), l=(30, None)),
    'Garrick': dict(f=(28, None, (21, 25, 21, 28)), b=(28, (7, 10, 21, 28), None), l=(28, (13, 18, 23, 28, 24))),
    'Lysa': dict(f=(30, (6, 10, 23, 29), (21, 25, 23, 29)), b=(30, (6, 8, 21, 29), (21, 24, 21, 29)), l=(30, (15, 19, 21, 29, 24))),
    'Father Aldo': dict(f=(30, (4, 8, 20, 30), (21, 26, 20, 29)), b=(30, (4, 7, 20, 29), (22, 26, 20, 29)), l=(30, None)),
    'Dunn': dict(f=(29, (3, 7, 17, 29), (22, 26, 17, 29)), b=(29, (4, 8, 20, 29), (22, 26, 20, 29)), l=(28, (12, 17, 22, 28, 23))),
    'Wynn': dict(f=(28, (5, 8, 20, 28), (22, 26, 20, 28)), b=(28, (4, 7, 20, 28), (21, 26, 20, 28)), l=(28, (11, 17, 22, 28, 22))),
    'Rosalind': dict(f=(29, None, (21, 24, 22, 28)), b=(29, (5, 7, 22, 28), (22, 24, 22, 28)), l=(29, (14, 18, 22, 27, 23))),
    'Ansel': dict(f=(28, (5, 8, 19, 28), (22, 26, 19, 28)), b=(29, (5, 9, 20, 29), (21, 25, 20, 29)), l=(28, (15, 19, 21, 28, 25))),
}


def flip(im):
    return im.transpose(Image.FLIP_LEFT_RIGHT)


def cut(im, box):
    """A part taken out of the picture, and left clear there."""
    part = im.crop(box)
    im.paste(CLEAR, box)
    return part


def put(im, part, x, y):
    b = Image.new('RGBA', (T, T), CLEAR)
    b.paste(part, (x, y))
    im.alpha_composite(b)


def edged(im):
    """The dark line put back wherever a part was moved away from it."""
    p, q = im.load(), im.copy()
    o = q.load()
    for y in range(T):
        for x in range(T):
            if not p[x, y][3] and any(0 <= x + a < T and 0 <= y + b < T and p[x + a, y + b][3] and sum(p[x + a, y + b][:3]) > 170 for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                o[x, y] = OUT
    return q


def swung(im, part, x, y, by):
    """An arm put back at the side, seen from the front or behind: hanging (0), forward (1) a dot longer and in towards the
    middle, back (-1) three shorter, or up to strike (2)."""
    h, w = part.height, part.width
    if by == 0:
        put(im, part, x, y)
    elif by == 1:
        put(im, part.crop((0, 0, w, 3)), x, y)
        put(im, part.crop((0, 2, w, h)), x + (1 if x < 15 else -1), min(y + 3, 31 - h + 2))
    elif by == -1:
        put(im, part.crop((0, 4, w, h)), x, y + 1)
        put(im, part.crop((0, 0, w, 1)), x, y)
    else:
        put(im, part.crop((0, 2, w, h)).transpose(Image.FLIP_TOP_BOTTOM), x, y - h + 5)


def facing(art, rig, who, left, right, risen, arms):
    """From the front or behind. left, right: how far each foot is off the ground, None for stood on it."""
    first, *swings = rig
    im = art.copy()
    loose = [(cut(im, (q[0], q[2], q[1] + 1, q[3] + 1)), q[0], q[2], by) for q, by in zip(swings, arms) if q]
    legs = cut(im, (0, first, T, T))
    held = {}
    if who.get('spear'):                      # the shaft goes with the body, not with the legs
        held = {(x, y): legs.getpixel((x, y)) for x in range(T) for y in range(legs.height) if x < 8 or x > 24}
        for q in held:
            legs.putpixel(q, CLEAR)
    for part, x, y, by in loose:
        swung(im, part, x, y, by)
    b = Image.new('RGBA', (T, T), CLEAR)
    for x0, x1, up in ((0, 15, left), (15, T, right)):
        part = legs.crop((x0, 0, x1, legs.height))
        if risen and not up:
            put(b, part, x0, first - 1)       # the leg a dot longer under the risen body
        put(b, part, x0, first - up)
    put(b, im, 0, -risen)
    for (x, y), c in held.items():
        if c[3]:
            b.putpixel((x, first + y - risen), c)
    return edged(b)


def side(art, rig, who, stride, risen, arm):
    """From the side, going left. stride: the near foot forward (1), the far one (-1), together with one lifted (0), stood (None)."""
    first, swing = rig
    im = art.copy()
    front = (8 if who.get('spear') else 12) if who.get('spear') or who.get('basket') else 0
    held = im.crop((0, first, front, T))
    im.paste(CLEAR, (0, first, T, T))
    if front:
        im.paste(held, (0, first))
    if swing and arm:
        x0, x1, y0, y1, hand = swing
        part = cut(im, (x0, y0, x1 + 1, y1 + 1))
        p = im.load()
        for y in range(y0, min(y1 + 1, first)):       # the clothes behind it
            a, z = (p[x0 - 1, y], p[x1 + 1, y]) if x1 < T - 1 else (p[x0 - 1, y],) * 2
            for x in range(x0, x1 + 1):
                near = a if x - x0 < (x1 - x0) / 2 else z
                p[x, y] = near if near[3] and sum(near[:3]) > 130 else (a if a[3] and sum(a[:3]) > 130 else z)
        put(im, part.crop((0, 0, part.width, hand - y0)), x0 - min(arm, 1), y0 - (2 if arm == 2 else 0))
        put(im, part.crop((0, hand - y0, part.width, part.height)), x0 - (7 if arm == 2 else 3 * arm), hand - (4 if arm == 2 else 1))
    # The legs, under the clothes: a hip in the middle, short, with the boots a dot longer to the front.
    ramp = who.get('legs', who.get('breeches', ['#3f1c21', '#5e2423', '#8d3b33']))
    boot = who.get('boots', '#5e2423')
    solid = [x for x in range(front, T) if im.getpixel((x, first - 1))[3]]
    cx = (solid[0] + solid[-1]) // 2
    p = folk.Pic()
    top = first - 2 - risen

    def leg(dx, lift, near):
        c, b = (ramp[1], boot) if near else (ramp[0], '#3f1c21')
        for y in range(top, 31 - lift):
            t = (y - top) / max(1, 30 - lift - top)
            x = round(cx + dx * t)
            p.box(x - 1, y, x + 1, y, c)
        p.box(cx + dx - 2, 29 - lift, cx + dx + 1, 30 - lift, b)
        if near:
            p.dot(cx + dx - 1, 29 - lift, '#8d3b33')
    if stride is None:
        leg(1, 0, False), leg(0, 0, True)
    elif stride == 0:
        leg(3, 2, False), leg(0, 0, True)
    else:
        leg(4, 1, stride < 0), leg(-4, 0, stride > 0)
    b = folk.lined(p)
    put(b, im, 0, -risen)
    return edged(b)


def hammer(im, x, y, up, before=False):
    """The smith's, in the hand at x, y: over it, or down in front."""
    p = folk.Pic()
    if up:
        p.box(x, y - 4, x, y, '#8d6043'); p.box(x - 2, y - 7, x + 2, y - 5, '#8595a1'); p.box(x - 2, y - 5, x + 2, y - 5, '#495b79')
    else:
        p.box(x - 4, y, x, y, '#8d6043'); p.box(x - 7, y - 1, x - 5, y + 2, '#8595a1'); p.box(x - 5, y - 1, x - 5, y + 2, '#495b79')
    a, b = (im.copy(), folk.lined(p)) if before else (folk.lined(p), im)
    a.alpha_composite(b)
    return a


def frames(who, front, left, back):
    """All 32: eight from the front, from behind, to the left and to the right."""
    if who.get('still'):       # behind a counter or by the strongbox, and never away from it
        return [front] * 8 + [back] * 8 + [left] * 8 + [flip(left)] * 8
    r, out = RIG[who['name']], []
    for art, v in ((front, 'f'), (back, 'b')):
        q = r[v]
        out += [art, facing(art, q, who, 0, 2, 0, (-1, 1)), facing(art, q, who, 0, 1, 1, (0, 0)), facing(art, q, who, 2, 0, 0, (1, -1)), facing(art, q, who, 1, 0, 1, (0, 0)),
                facing(art, q, who, 0, 0, 0, (0, 2)), facing(art, q, who, 0, 0, 0, (0, 1)), art]
    q = r['l']
    row = [side(left, q, who, None, 0, 0), side(left, q, who, -1, 0, 1), side(left, q, who, 0, 1, 0), side(left, q, who, 1, 0, -1), side(left, q, who, 0, 1, 0),
           side(left, q, who, None, 0, 2), side(left, q, who, None, 0, 1), side(left, q, who, None, 0, 0)]
    if who['name'] == 'Dunn':
        out[5], out[6] = hammer(out[5], 24, 12, True), hammer(out[6], 21, 26, False, True)
        out[13], out[14] = hammer(out[13], 24, 13, True), out[14]
        row[5], row[6] = hammer(row[5], 5, 18, True), hammer(row[6], 9, 24, False)
    return out + row + [flip(f) for f in row]
