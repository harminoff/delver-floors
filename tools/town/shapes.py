"""The parts the town's buildings are put together from (buildings.py): faces cut to the picture's squares, boxes, walls,
timbers, roofs, windows.

A place is (x, y, h): x east, y south, h up, in the map's squares. Everything is made with its front to the south; the mod
turns it (OverworldTown.put). A face is given its right and its down as seen from its front, so its front is always right.

Two kinds of face. RAW is lit by the game where it stands, lamps and all. The rest is drawn as it is painted: LIT, MID and
DARK, the sheet as the evening sky lights it, for what stands over a room (the game would light it as the dark room under
it), and GLOW, at full light, for lamps and windows.
"""
import math
import random

RAW, LIT, MID, DARK, GLOW = 'raw', 'lit', 'mid', 'dark', 'glow'
# Where each is, in pictures: RAW on dfo_town.png, 8 along; the rest on dfo_town_evening.png or dfo_town_night.png, 16 along.
PART = {RAW: (0, 0), GLOW: (0, 0), LIT: (8, 0), MID: (0, 8), DARK: (8, 8)}
WHOLE = ('lamp', 'apples', 'turnips', 'loaves')   # pictures of a whole thing, never cut from


def add(a, b, k=1.0):
    return (a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k)


def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def unit(a):
    n = math.sqrt(dot(a, a)) or 1.0
    return (a[0] / n, a[1] / n, a[2] / n)


def clip(poly, axis, at, below):
    """The part of a polygon on one side of a line."""
    out = []
    for i in range(len(poly)):
        a, b = poly[i], poly[(i + 1) % len(poly)]
        ina = a[axis] <= at + 1e-7 if below else a[axis] >= at - 1e-7
        inb = b[axis] <= at + 1e-7 if below else b[axis] >= at - 1e-7
        if ina:
            out.append(a)
        if ina != inb:
            t = (at - a[axis]) / (b[axis] - a[axis])
            out.append((a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t))
    return out


def area(poly):
    s = 0.0
    for i in range(len(poly)):
        a, b = poly[i], poly[(i + 1) % len(poly)]
        s += a[0] * b[1] - b[0] * a[1]
    return s / 2


class Side:
    """One side of an upright box: from its left end as seen from outside, its right, and out of it."""

    def __init__(self, x0, y0, x1, y1, name):
        self.name = name
        self.o, self.right, self.out, self.length = {
            'S': ((x0, y1, 0), (1, 0, 0), (0, 1, 0), x1 - x0), 'N': ((x1, y0, 0), (-1, 0, 0), (0, -1, 0), x1 - x0),
            'E': ((x1, y1, 0), (0, -1, 0), (1, 0, 0), y1 - y0), 'W': ((x0, y0, 0), (0, 1, 0), (-1, 0, 0), y1 - y0)}[name]

    def at(self, a, h, out=0.0):
        p = add(add(self.o, self.right, a), self.out, out)
        return (p[0], p[1], h)


class Building:
    def __init__(self, name, w, d, seed=0):
        self.name, self.w, self.d = name, w, d
        self.r = random.Random(seed or name)
        self.tiles = None            # the pictures' places, by name
        self.faces = {'raw': [], 'day': []}
        self.notes = []              # what the mod is told besides (town.txt)

    # ---- what the mod is told: places from the middle of the building

    def note(self, kind, *values):
        self.notes.append(kind + ' ' + ' '.join(v if isinstance(v, str) else ('%.3f' % v).rstrip('0').rstrip('.') for v in values))

    def solid(self, x0, y0, x1, y1, h0=0.0, h1=1.0):
        cx, cy = self.w / 2, self.d / 2
        self.note('solid', min(x0, x1) - cx, min(y0, y1) - cy, max(x0, x1) - cx, max(y0, y1) - cy, h0, h1)

    def light(self, x, y, h, colour=(1.0, 0.66, 0.36), reach=3.2):
        self.note('light', x - self.w / 2, y - self.d / 2, h, colour[0], colour[1], colour[2], reach)

    def spot(self, name, x, y, fx=0, fy=1):
        """A place for somebody, and the way they face there."""
        self.note('spot', name, x - self.w / 2, y - self.d / 2, fx, fy)
        if name == 'keeper':      # the step they stand on (OverworldTown.STEP)
            self.box(x - 0.24, y - 0.16, 0, x + 0.24, y + 0.16, 0.25, 'boards')

    def thing(self, kind, x, y, h):
        """Smoke, sparks."""
        self.note(kind, x - self.w / 2, y - self.d / 2, h)

    def room(self, x0, y0, x1, y1, ceiling, floor=13, roof=13):
        """Squares under a roof (whole squares, from the building's corner)."""
        self.note('room', x0, y0, x1, y1, ceiling, floor, roof)

    def floor(self, x0, y0, x1, y1, picture):
        self.note('floor', x0, y0, x1, y1, picture)

    # ---- faces

    def raw_poly(self, pts, uvs, level):
        self.faces['raw' if level == RAW else 'day'].append((pts, uvs))

    def uv(self, tex, u, v, level):
        i = self.tiles[tex]
        px, py = PART[level]
        sheet = 8.0 if level == RAW else 16.0
        e = 0.0016   # a hair inside the picture, so none of the next one shows
        return ((px + i % 8 + e + u * (1 - 2 * e)) / sheet, 1.0 - (py + i // 8 + e + v * (1 - 2 * e)) / sheet)

    def face(self, o, right, down, poly, tex, level=RAW, uo=0.0, vo=0.0):
        """A flat shape (points along right and down from o), its picture a square to a unit, cut where the picture ends."""
        if area([(a, -b) for a, b in poly]) < 0:
            poly = poly[::-1]
        us, vs = [p[0] + uo for p in poly], [p[1] + vo for p in poly]
        for i in range(int(math.floor(min(us) + 1e-6)), int(math.ceil(max(us) - 1e-6))):
            col = clip(clip([(a + uo, b + vo) for a, b in poly], 0, i, False), 0, i + 1, True)
            if len(col) < 3:
                continue
            for j in range(int(math.floor(min(vs) + 1e-6)), int(math.ceil(max(vs) - 1e-6))):
                cell = clip(clip(col, 1, j, False), 1, j + 1, True)
                if len(cell) < 3 or abs(area(cell)) < 1e-5:
                    continue
                pts = [add(add(o, right, a - uo), down, b - vo) for a, b in cell]
                self.raw_poly(pts, [self.uv(tex, min(1, max(0, a - i)), min(1, max(0, b - j)), level) for a, b in cell], level)

    def rect(self, o, right, down, wide, tall, tex, level=RAW, uo=0.0, vo=0.0):
        self.face(o, right, down, [(0, 0), (wide, 0), (wide, tall), (0, tall)], tex, level, uo, vo)

    def pic(self, o, right, down, wide, tall, tex, level=RAW, crop=(0, 0, 1, 1), double=False):
        """A whole picture (or a part of it) stretched over a flat place."""
        u0, v0, u1, v1 = crop
        pts = [o, add(o, down, tall), add(add(o, down, tall), right, wide), add(o, right, wide)]
        uvs = [self.uv(tex, u0, v0, level), self.uv(tex, u0, v1, level), self.uv(tex, u1, v1, level), self.uv(tex, u1, v0, level)]
        self.raw_poly(pts, uvs, level)
        if double:
            self.raw_poly(pts[::-1], uvs[::-1], level)

    def quad(self, tl, bl, br, tr, tex, crop=(0, 0, 1, 1), level=RAW, double=False):
        u0, v0, u1, v1 = crop
        uvs = [self.uv(tex, u0, v0, level), self.uv(tex, u0, v1, level), self.uv(tex, u1, v1, level), self.uv(tex, u1, v0, level)]
        self.raw_poly([tl, bl, br, tr], uvs, level)
        if double:
            self.raw_poly([tr, br, bl, tl], uvs[::-1], level)

    # ---- solid shapes

    def box(self, x0, y0, h0, x1, y1, h1, tex, sides='SNEWT', level=RAW, top=None, grain=False, solid=False, fixed=None):
        """An upright box. grain: the picture's upright grain runs along the box's longest way."""
        dx, dy, dh = x1 - x0, y1 - y0, h1 - h0
        off = (lambda: 0.0) if not grain and fixed is None else (lambda: self.r.randrange(0, 32) / 32.0) if fixed is None else (lambda: fixed)
        long_ = max(dx, dy, dh)
        for s in 'SNEW':
            if s not in sides:
                continue
            side = Side(x0, y0, x1, y1, s)
            if tex in WHOLE:
                self.pic(side.at(0, h1), side.right, (0, 0, -1), side.length, dh, tex, level)
                continue
            if grain and dh < long_ - 1e-6 and side.length > dh:   # lying along: its picture on its side
                self.face(side.at(0, h0), (0, 0, 1), side.right, [(0, 0), (dh, 0), (dh, side.length), (0, side.length)], tex, level, off(), off())
            else:
                self.rect(side.at(0, h1), side.right, (0, 0, -1), side.length, dh, tex, level, off(), off())
        for s, h in (('T', h1), ('B', h0)):
            if s not in sides:
                continue
            t = top or tex
            if s == 'T':
                if t in WHOLE:
                    self.pic((x0, y0, h), (1, 0, 0), (0, 1, 0), dx, dy, t, level)
                elif grain and dx > dy:
                    self.face((x0, y1, h), (0, -1, 0), (1, 0, 0), [(0, 0), (dy, 0), (dy, dx), (0, dx)], t, level, off(), off())
                else:
                    self.rect((x0, y0, h), (1, 0, 0), (0, 1, 0), dx, dy, t, level, off(), off())
            else:
                self.rect((x0, y1, h), (1, 0, 0), (0, -1, 0), dx, dy, t, level, off(), off())
        if solid:
            self.solid(x0, y0, x1, y1, h0, h1)

    def side_box(self, side, a0, a1, h0, h1, out0, out1, tex, sides='SNEWT', **more):
        """A box given along a side: from a0 to a1, and from out0 to out1 out of it."""
        p, q = side.at(a0, 0, out0), side.at(a1, 0, out1)
        self.box(min(p[0], q[0]), min(p[1], q[1]), h0, max(p[0], q[0]), max(p[1], q[1]), h1, tex, sides, **more)

    def bar(self, side, a0, h0, a1, h1, wide, out=0.06, deep=0.045, tex='beam', level=RAW):
        """A timber flat on a side, from one place on it to another."""
        p, q = side.at(a0, h0, out + deep), side.at(a1, h1, out + deep)
        t = unit(sub(q, p))
        n = math.sqrt(dot(sub(q, p), sub(q, p)))
        tr, td = dot(t, side.right), -t[2]                     # along the side, and down it
        r = add(tuple(c * td for c in side.right), (0, 0, 1), tr)   # across the timber, to its right as it is gone down
        o, k = add(p, r, -wide / 2), self.r.randrange(0, 32) / 32.0
        self.face(o, r, t, [(0, 0), (wide, 0), (wide, n), (0, n)], tex, level, k, self.r.random())
        back = tuple(-c for c in side.out)
        self.face(add(o, r, wide), back, t, [(0, 0), (deep, 0), (deep, n), (0, n)], tex, level, k)
        self.face(add(o, side.out, -deep), side.out, t, [(0, 0), (deep, 0), (deep, n), (0, n)], tex, level, k)

    def round(self, x, y, h0, h1, r0, r1, tex, top=None, sides=8, level=RAW, inside=False, solid=False):
        """A barrel, a ring, a post: straight-sided, r0 wide at the bottom and r1 at the top."""
        def ring(r, h):
            return [(x + r * math.cos(2 * math.pi * k / sides + math.pi / sides), y + r * math.sin(2 * math.pi * k / sides + math.pi / sides), h) for k in range(sides)]
        lo, hi = ring(r0, h0), ring(r1, h1)
        wide = 2 * math.pi * max(r0, r1) / sides
        for k in range(sides):
            j = (k + 1) % sides
            crop = ((k * wide) % 1.0, 0, min(1.0, (k * wide) % 1.0 + wide), min(1.0, h1 - h0))
            if inside:
                self.quad(hi[k], lo[k], lo[j], hi[j], tex, crop, level)
            else:
                self.quad(hi[j], lo[j], lo[k], hi[k], tex, crop, level)
        if top:
            c = (x, y, h1)
            for k in range(sides):
                j = (k + 1) % sides
                a, b = hi[k], hi[j]
                f = lambda p: self.uv(top, 0.5 + (p[0] - x) * 0.98 / (2 * r1), 0.5 + (p[1] - y) * 0.98 / (2 * r1), level)
                self.raw_poly([c, b, a], [f(c), f(b), f(a)], level)
        if solid:
            r = max(r0, r1)
            self.solid(x - r, y - r, x + r, y + r, h0, h1)

    # ---- houses

    def wall(self, side, bands, holes=(), out=0.06, inner=None, inner_top=1.2, thick=0.12):
        """
        A wall along a side: bands (from height, to height, picture) up its outside, inner up its inside, holes (from, to,
        height) for doors cut in both. Its ends meet the walls beside it, out as far as this one.
        """
        L = side.length
        down = (0, 0, -1)

        def lay(x0, x1, right, put, h0, h1, tex, vtop):
            cuts = sorted(set([x0, x1] + [min(x1, max(x0, c)) for a, b, _ in holes for c in ((a, b) if right > 0 else (L - b, L - a))]))
            for a, b in zip(cuts, cuts[1:]):
                if b - a < 1e-5:
                    continue
                mid = (a + b) / 2 if right > 0 else L - (a + b) / 2
                low = max([h0] + [min(h1, hh) for p, q, hh in holes if p < mid < q])
                if h1 - low > 1e-5:
                    put(a, b, low, h1, tex, vtop - h1)

        def outer(a, b, low, high, tex, vo):
            self.rect(side.at(a, high, out), side.right, down, b - a, high - low, tex, RAW, a + 8, vo % 1.0)

        def inside(a, b, low, high, tex, vo):
            back = tuple(-c for c in side.right)
            self.rect(side.at(L - a, high, out - thick), back, down, b - a, high - low, tex, RAW, a + 8, vo % 1.0)

        for h0, h1, tex in bands:
            lay(-out, L + out, 1, outer, h0, h1, tex, h1)
        if inner:
            k = thick - out
            lay(k, L - k, -1, inside, 0.0, inner_top, inner, inner_top)
        # What stops a body: the wall, but for its doors.
        cuts = sorted(set([0.0, L] + [c for a, b, _ in holes for c in (a, b)]))
        for a, b in zip(cuts, cuts[1:]):
            if any(p < (a + b) / 2 < q for p, q, _ in holes):
                continue
            p, q = side.at(a, 0, 0.09), side.at(b, 0, -0.09)
            self.solid(p[0], p[1], q[0], q[1], 0, bands[-1][1])

    def doorway(self, side, a0, a1, tall, leaf='door', out=0.06, frame='beam', open_to=1, step=True, lamp=True):
        """The frame round a hole in a wall, its door standing open flat against the wall beside it, a step and a lantern."""
        w = 0.09
        for a, b in ((a0 - w + 0.02, a0 + 0.02), (a1 - 0.02, a1 + w - 0.02)):
            self.side_box(side, a, b, 0, tall, -0.10, out + 0.06, frame, 'SNEW', grain=True)
        self.side_box(side, a0 - w - 0.02, a1 + w + 0.02, tall, tall + 0.12, -0.10, out + 0.08, frame, 'SNEWTB', grain=True)
        if step:
            self.side_box(side, a0 - 0.06, a1 + 0.06, 0, 0.035, -0.06, out + 0.30, 'footing')
        if leaf:
            wide = a1 - a0
            l0 = a1 + 0.06 if open_to > 0 else a0 - 0.06 - wide
            o = side.at(l0, tall - 0.02, out + 0.13)
            self.pic(o, side.right, (0, 0, -1), wide, tall - 0.06, leaf, crop=(0, 0, 1, 1) if open_to > 0 else (1, 0, 0, 1))
            self.side_box(side, l0, l0 + wide, 0.04, tall - 0.02, out + 0.07, out + 0.129, 'beam', 'SNEWT')
        if lamp:
            self.lantern(side, (a0 - 0.32) if open_to > 0 else (a1 + 0.32), tall * 0.92, out)

    def lantern(self, side, a, h, out=0.06, light=True):
        """A lantern on an iron arm."""
        self.side_box(side, a - 0.015, a + 0.015, h + 0.10, h + 0.13, out, out + 0.22, 'iron', 'SNEWTB')
        self.side_box(side, a - 0.045, a + 0.045, h - 0.09, h + 0.05, out + 0.11, out + 0.20, 'lamp', 'SNEW', level=GLOW)
        self.side_box(side, a - 0.06, a + 0.06, h + 0.05, h + 0.08, out + 0.095, out + 0.215, 'iron', 'SNEWTB')
        self.side_box(side, a - 0.055, a + 0.055, h - 0.115, h - 0.09, out + 0.10, out + 0.21, 'iron', 'SNEWTB')
        if light:
            p = side.at(a, h, out + 0.35)
            self.light(p[0], p[1], h, (1.0, 0.62, 0.30), 2.6)

    def window(self, side, a, h, wide=0.5, tall=0.5, out=0.06, shutters=None, flowers=False, tex='window', inside=False, sill=True):
        """A lit window: its panes, its frame, its shutters standing open and a box of flowers under it."""
        down = (0, 0, -1)
        self.pic(side.at(a - wide / 2, h + tall, out + 0.012), side.right, down, wide, tall, tex, GLOW)
        w = 0.06
        self.bar(side, a, h + tall + w / 2, a, h - w / 2, 0.001, out)   # keeps the frame's dice in step
        for x in (a - wide / 2 - w / 2, a + wide / 2 + w / 2):
            self.bar(side, x, h + tall + w, x, h - w, w, out)
        self.bar(side, a - wide / 2, h + tall + w / 2, a + wide / 2, h + tall + w / 2, w, out)
        if sill:
            self.side_box(side, a - wide / 2 - 0.09, a + wide / 2 + 0.09, h - 0.07, h, out, out + 0.10, 'beam', 'SNEWTB', grain=True)
        if shutters:
            sw = wide * 0.46
            for x in (a - wide / 2 - w - sw, a + wide / 2 + w):
                self.side_box(side, x, x + sw, h - 0.02, h + tall + 0.02, out, out + 0.035, shutters, 'SNEWTB')
        if flowers:
            self.side_box(side, a - wide / 2 - 0.02, a + wide / 2 + 0.02, h - 0.16, h - 0.05, out + 0.08, out + 0.22, 'boards', 'SNEWTB')
            for o in (0.12, 0.18):
                self.pic(side.at(a - wide / 2 - 0.02, h + 0.17, out + o), side.right, down, wide + 0.04, 0.23, 'flowers', crop=(0, 0.36, 1, 1), double=True)
        if inside:   # seen from in the room
            p = side.at(a + wide / 2, h + tall, out - 0.135)
            self.pic(p, tuple(-c for c in side.right), down, wide, tall, tex, GLOW)

    def frame(self, side, h0, h1, posts, out=0.06, w=0.13, braces=(), rails=(), skip=()):
        """The timbers of one storey on one side: posts at places along it, rails at heights, braces between places."""
        for a in posts:
            self.bar(side, a, h1, a, h0, w, out)
        for h in rails:   # a low one stops at the doors (skip)
            pieces = [(-out, side.length + out)]
            for p, q in skip if h < 0.9 else ():
                pieces = [r for a, b in pieces for r in ((a, min(b, p)), (max(a, q), b)) if r[1] - r[0] > 0.02]
            for a, b in pieces:
                self.bar(side, a, h, b, h, w, out, 0.055)
        for a0, b0, a1, b1 in braces:
            self.bar(side, a0, b0, a1, b1, w * 0.8, out, 0.035)

    def gable_roof(self, x0, y0, x1, y1, eave, pitch, ridge, tex, over=0.35, gover=0.28, thick=0.11, gable='plaster', rafters=True, boards='beam'):
        """
        A pitched roof over a box, its ridge along x or y; the ends between the walls and the roof filled in and timbered.
        Gives the ridge's height.
        """
        alongx = ridge == 'x'
        half = ((y1 - y0) if alongx else (x1 - x0)) / 2.0
        top = eave + half * pitch
        c = 1.0 / math.sqrt(1 + pitch * pitch)
        s = pitch * c
        n = (half + over) / c
        length = ((x1 - x0) if alongx else (y1 - y0)) + 2 * gover
        for front in (True, False):
            if alongx:
                o = (x0 - gover, (y0 + y1) / 2, top + thick) if front else (x1 + gover, (y0 + y1) / 2, top + thick)
                right, down = ((1, 0, 0), (0, c, -s)) if front else ((-1, 0, 0), (0, -c, -s))
            else:
                o = ((x0 + x1) / 2, y1 + gover, top + thick) if front else ((x0 + x1) / 2, y0 - gover, top + thick)
                right, down = ((0, -1, 0), (c, 0, -s)) if front else ((0, 1, 0), (-c, 0, -s))
            self.rect(o, right, down, length, n, tex, LIT if front else MID, 0.0, 0.0 if tex != 'thatch' else 0.5)
            # Its underside, seen under the eaves, and the edge along them.
            low = add(o, (0, 0, -1), thick)
            far = add(low, right, length)
            self.rect(far, tuple(-v for v in right), down, length, n, 'roof_under', DARK)
            e = add(o, down, n)
            self.rect(e, right, (0, 0, -1), length, thick, tex, DARK, 0.0, 0.8)
        # The ridge: a row of cap tiles.
        if alongx:
            ym = (y0 + y1) / 2
            self.box(x0 - gover, ym - 0.09, top + thick - 0.08, x1 + gover, ym + 0.09, top + thick + 0.06, tex, 'SNEWT', level=MID, fixed=0.3)
        else:
            xm = (x0 + x1) / 2
            self.box(xm - 0.09, y0 - gover, top + thick - 0.08, xm + 0.09, y1 + gover, top + thick + 0.06, tex, 'SNEWT', level=MID, fixed=0.3)
        # The gables, and the boards along the roof's ends.
        for name in ('EW' if alongx else 'SN'):
            wall = Side(x0, y0, x1, y1, name)
            L = wall.length
            if gable:
                self.face(wall.at(0, top), wall.right, (0, 0, -1), [(0, top - eave), (L / 2, 0), (L, top - eave)], gable, RAW, 8, 0.0)
                if rafters:
                    k = eave + half * pitch * 0.5
                    self.bar(wall, L / 2, top - 0.15, L / 2, eave, 0.11, 0.0)
                    if rafters != 'plain':
                        for a0, a1 in ((L * 0.20, L * 0.40), (L * 0.80, L * 0.60)):
                            self.bar(wall, a0, eave + 0.02, a1, k, 0.10, 0.0, 0.035)
                    self.bar(wall, L * 0.27, eave + half * pitch * 0.5, L * 0.73, eave + half * pitch * 0.5, 0.11, 0.0, 0.055)
            for a1 in (-over, L + over):
                self.bar(wall, L / 2, top + thick - 0.045, a1, top - (half + over) * pitch + thick - 0.045, 0.17, gover - 0.02, 0.05, boards)
        return top

    def dormer(self, xm, yf, wide, tall, roof_at, pitch_main, tex, wall='plaster', pitch=1.0, over=0.14, shutters=None):
        """A window standing out of a roof that falls to the south. roof_at(y): the roof's height there."""
        h0 = roof_at(yf)
        eave = h0 + tall
        top = eave + wide / 2 * pitch
        back = lambda h: yf - (h - h0) / pitch_main
        x0, x1 = xm - wide / 2, xm + wide / 2
        front = Side(x0, yf - 1, x1, yf, 'S')
        self.face((x0, yf, top), (1, 0, 0), (0, 0, -1), [(0, top - eave), (wide / 2, 0), (wide, top - eave), (wide, top - h0 + 0.1), (0, top - h0 + 0.1)], wall, LIT)
        for x, right, sign in ((x0, (0, 1, 0), -1), (x1, (0, -1, 0), 1)):   # its cheeks
            o = (x, back(eave), eave) if sign < 0 else (x, yf, eave)
            run = yf - back(eave)
            poly = [(0, 0), (run, 0), (run, tall)] if sign < 0 else [(0, 0), (run, 0), (0, tall)]
            self.face(o, right, (0, 0, -1), poly, wall, MID)
        c = 1.0 / math.sqrt(1 + pitch * pitch)
        s = pitch * c
        n = (wide / 2 + over) / c
        t = 0.07
        fall = over * pitch
        for sign in (-1, 1):   # its own small roof, running back into the big one
            f = yf + 0.16
            r0, r1 = f - back(top + t), f - back(eave - fall + t)
            if sign > 0:
                o, right, down = (xm, f, top + t), (0, -1, 0), (c, 0, -s)
                poly = [(0, 0), (r0, 0), (r1, n), (0, n)]
            else:
                o, right, down = (xm, f, top + t), (0, 1, 0), (-c, 0, -s)
                poly = [(0, 0), (-r0, 0), (-r1, n), (0, n)]
            self.face(o, right, down, poly, tex, LIT if sign > 0 else MID, 8)
            self.bar(front, wide / 2, top + t - 0.03, wide / 2 + sign * (wide / 2 + over), eave - fall + t - 0.03, 0.09, 0.13, 0.035, level=MID)
        ww = wide * 0.52
        self.pic((xm - ww / 2, yf + 0.012, h0 + 0.16 + ww), (1, 0, 0), (0, 0, -1), ww, ww, 'window', GLOW)
        for a in (wide / 2 - ww / 2 - 0.03, wide / 2 + ww / 2 + 0.03):
            self.bar(front, a, h0 + 0.19 + ww, a, h0 + 0.10, 0.06, 0.0, 0.03, level=MID)
        self.bar(front, wide / 2 - ww / 2 - 0.06, h0 + 0.13, wide / 2 + ww / 2 + 0.06, h0 + 0.13, 0.06, 0.0, 0.06, level=MID)

    def spire(self, x0, y0, x1, y1, h0, h1, tex, over=0.2):
        """A four-sided pointed roof."""
        x0, y0, x1, y1 = x0 - over, y0 - over, x1 + over, y1 + over
        for name, level in (('S', LIT), ('E', MID), ('N', MID), ('W', LIT)):
            side = Side(x0, y0, x1, y1, name)
            reach = ((y1 - y0) if name in 'SN' else (x1 - x0)) / 2.0
            slope = math.sqrt(reach * reach + (h1 - h0) ** 2)
            down = (side.out[0] * reach / slope, side.out[1] * reach / slope, -(h1 - h0) / slope)
            top = ((x0 + x1) / 2, (y0 + y1) / 2, h1)
            self.face(top, side.right, down, [(0, 0), (side.length / 2, slope), (-side.length / 2, slope)], tex, level, 8)
        self.rect((x0, y1, h0), (1, 0, 0), (0, -1, 0), x1 - x0, y1 - y0, 'roof_under', DARK)

    def chimney(self, x0, y0, x1, y1, top, wide=0.18, foot=1.1, level=RAW, smoke=True, solid=True):
        """A stack of stone, wider at its foot, with two pots and smoke."""
        self.box(x0 - wide, y0 - wide / 2, 0, x1 + wide, y1 + wide / 2, foot, 'chimney', 'SNEWT', level=level)
        self.box(x0, y0, foot, x1, y1, top, 'chimney', 'SNEW', level=level)
        self.box(x0 - 0.05, y0 - 0.05, top - 0.16, x1 + 0.05, y1 + 0.05, top - 0.04, 'chimney', 'SNEWTB', level=level)
        self.box(x0, y0, top - 0.04, x1, y1, top, 'iron', 'SNEWT', level=level)
        xm, ym = (x0 + x1) / 2, (y0 + y1) / 2
        for dx in (-0.12, 0.12):
            self.round(xm + dx, ym, top, top + 0.16, 0.07, 0.06, 'tiles_red', 'iron', 6, level)
        if smoke:
            self.thing('smoke', xm, ym, top + 0.2)
        if solid:
            self.solid(x0 - wide, y0 - wide / 2, x1 + wide, y1 + wide / 2, 0, top)

    def sign(self, side, a, h, picture, out=0.06):
        """A trade's sign, hung from an iron arm out over the street, painted on both sides."""
        s, reach = 0.46, 0.60
        self.side_box(side, a - 0.018, a + 0.018, h + s + 0.05, h + s + 0.09, out, out + reach + 0.05, 'iron', 'SNEWTB')
        self.bar_free(side.at(a, h + s - 0.12, out + 0.01), side.at(a, h + s + 0.05, out + 0.20), 0.025, 'iron')
        for o in (0.18, reach - 0.06):
            self.side_box(side, a - 0.008, a + 0.008, h + s - 0.03, h + s + 0.06, out + o - 0.008, out + o + 0.008, 'iron', 'SNEW')
        o = side.at(a + 0.018, h + s, out + 0.12)
        back = tuple(-c for c in side.out)
        crop = (0.06, 0.09, 0.94, 0.91)
        self.pic(side.at(a + 0.018, h + s, out + 0.12 + s), back, (0, 0, -1), s, s, picture, crop=crop)
        self.pic(side.at(a - 0.018, h + s, out + 0.12), side.out, (0, 0, -1), s, s, picture, crop=crop)
        self.side_box(side, a - 0.017, a + 0.017, h, h + s, out + 0.12, out + 0.12 + s, 'beam', 'SNEWTB', grain=True)

    def bar_free(self, p, q, wide, tex, level=RAW):
        """A thin rod between two places."""
        t = unit(sub(q, p))
        n = math.sqrt(dot(sub(q, p), sub(q, p)))
        up = (0, 0, 1) if abs(t[2]) < 0.9 else (1, 0, 0)
        a = unit((t[1] * up[2] - t[2] * up[1], t[2] * up[0] - t[0] * up[2], t[0] * up[1] - t[1] * up[0]))
        b = unit((t[1] * a[2] - t[2] * a[1], t[2] * a[0] - t[0] * a[2], t[0] * a[1] - t[1] * a[0]))
        for r, out in ((a, b), (b, a), (a, tuple(-c for c in b)), (b, tuple(-c for c in a))):
            o = add(add(p, r, -wide / 2), out, wide / 2)
            self.pic(o, r, t, wide, n, tex, level, (0.1, 0, 0.16, min(1, n)), double=True)

    def awning(self, side, a0, a1, h, out, reach, colour, posts=False, drop=0.30):
        """A striped cloth sloping out from a wall, its edge hanging."""
        L = a1 - a0
        n = math.sqrt(reach * reach + drop * drop)
        down = (side.out[0] * reach / n, side.out[1] * reach / n, -drop / n)
        o = side.at(a0, h, out)
        self.rect(o, side.right, down, L, n, 'cloth_' + colour)
        self.rect(side.at(a1, h - 0.012, out), tuple(-c for c in side.right), down, L, n, 'cloth_' + colour)
        e = side.at(a0, h - drop, out + reach)
        k = 0.0
        while k < L - 1e-6:
            w = min(1.0, L - k)
            self.pic(add(e, side.right, k), side.right, (0, 0, -1), w, 0.36, 'edge_' + colour, crop=(0, 0, w, 0.36), double=True)
            k += w
        if posts:
            for a in (a0 + 0.05, a1 - 0.05):
                self.side_box(side, a - 0.03, a + 0.03, 0, h - drop, out + reach - 0.08, out + reach - 0.02, 'beam', 'SNEW', grain=True)

    # ---- in the rooms

    def counter(self, x0, y0, x1, y1, h=0.40, front='boards'):
        self.box(x0 + 0.03, y0 + 0.03, 0, x1 - 0.03, y1 - 0.03, h - 0.05, front, 'SNEW')
        self.box(x0, y0, h - 0.05, x1, y1, h, 'beam', 'SNEWTB', grain=True)
        self.solid(x0, y0, x1, y1, 0, h)

    def table(self, x, y, wide=0.8, deep=0.5, h=0.34):
        x0, y0, x1, y1 = x - wide / 2, y - deep / 2, x + wide / 2, y + deep / 2
        self.box(x0, y0, h - 0.045, x1, y1, h, 'beam', 'SNEWTB', top='boards', grain=True)
        for px in (x0 + 0.05, x1 - 0.05):
            for py in (y0 + 0.05, y1 - 0.05):
                self.box(px - 0.03, py - 0.03, 0, px + 0.03, py + 0.03, h - 0.045, 'beam', 'SNEW', grain=True)
        self.solid(x0, y0, x1, y1, 0, h)

    def stool(self, x, y, h=0.20, r=0.11):
        self.round(x, y, h - 0.04, h, r, r, 'beam', 'boards', 8)
        for a in range(3):
            q = 2 * math.pi * a / 3
            px, py = x + 0.07 * math.cos(q), y + 0.07 * math.sin(q)
            self.box(px - 0.015, py - 0.015, 0, px + 0.015, py + 0.015, h - 0.03, 'beam', 'SNEW', grain=True)

    def bench(self, x, y, along='x', length=0.9, h=0.21):
        a, b = (length / 2, 0.11) if along == 'x' else (0.11, length / 2)
        self.box(x - a, y - b, h - 0.04, x + a, y + b, h, 'boards', 'SNEWTB', grain=True)
        for s in (-1, 1):
            cx, cy = (x + s * (a - 0.10), y) if along == 'x' else (x, y + s * (b - 0.10))
            self.box(cx - (0.025 if along == 'x' else 0.09), cy - (0.09 if along == 'x' else 0.025), 0, cx + (0.025 if along == 'x' else 0.09), cy + (0.09 if along == 'x' else 0.025), h - 0.04, 'beam', 'SNEW', grain=True)
        self.solid(x - a, y - b, x + a, y + b, 0, h)

    def bed(self, x0, y0, blanket='blanket_red', head='N', wide=0.62, length=1.05):
        x1, y1 = x0 + wide, y0 + length
        hy = y0 if head == 'N' else y1
        self.box(x0, y0, 0.05, x1, y1, 0.16, 'beam', 'SNEW', grain=True)
        self.box(x0 + 0.03, y0 + 0.03, 0.16, x1 - 0.03, y1 - 0.03, 0.24, 'linen', 'SNEWT')
        by0, by1 = (y0 + 0.36, y1 - 0.02) if head == 'N' else (y0 + 0.02, y1 - 0.36)
        self.box(x0 + 0.015, by0, 0.12, x1 - 0.015, by1, 0.265, blanket, 'SNEWT')
        py0 = y0 + 0.06 if head == 'N' else y1 - 0.26
        self.box(x0 + 0.10, py0, 0.24, x1 - 0.10, py0 + 0.20, 0.30, 'linen', 'SNEWT')
        self.box(x0 - 0.02, hy - 0.03, 0, x1 + 0.02, hy + 0.03, 0.46, 'boards', 'SNEWT')
        fy = y1 if head == 'N' else y0
        self.box(x0 - 0.02, fy - 0.03, 0, x1 + 0.02, fy + 0.03, 0.28, 'boards', 'SNEWT')
        self.solid(x0, y0, x1, y1, 0, 0.27)

    def shelves(self, side, a0, a1, h0, h1, tex, inset=0.06, deep=0.20):
        """Shelves against the inside of a wall, their goods a picture set back between their boards."""
        back = tuple(-c for c in side.right)
        self.side_box(side, a0, a1, h0, h1, -inset - deep, -inset, 'boards', 'SNEWT')
        n = max(1, int(round(a1 - a0)))
        w = (a1 - a0) / n
        for k in range(n):
            self.pic(side.at(a1 - k * w, h1 - 0.04, -inset - deep - 0.012), back, (0, 0, -1), w, h1 - h0 - 0.04, tex)
        self.side_box(side, a0 - 0.03, a1 + 0.03, h1 - 0.045, h1, -inset - deep - 0.05, -inset, 'beam', 'SNEWTB', grain=True)
        p, q = side.at(a0, 0, -inset - deep), side.at(a1, 0, -inset)
        if h0 < 0.3:
            self.solid(p[0], p[1], q[0], q[1], h0, h1)

    def hung(self, side, a, h, wide, tall, tex, inset=0.06):
        """A flat picture hung on the inside of a wall."""
        self.pic(side.at(a + wide / 2, h + tall, -inset - 0.03), tuple(-c for c in side.right), (0, 0, -1), wide, tall, tex)

    def rug(self, x0, y0, x1, y1, tex='rug_red', turn=False):
        self.pic((x0, y0, 0.012), (1, 0, 0), (0, 1, 0), x1 - x0, y1 - y0, tex)

    def hearth(self, side, a, wide=1.1, tall=1.2, deep=0.42, inset=0.06, fire=True):
        """A stone hearth on the inside of a wall, coals burning in it."""
        w = 0.2
        for x0, x1 in ((a - wide / 2, a - wide / 2 + w), (a + wide / 2 - w, a + wide / 2)):
            self.side_box(side, x0, x1, 0, 0.62, -inset - deep, -inset, 'footing')
        self.side_box(side, a - wide / 2, a + wide / 2, 0.55, 0.72, -inset - deep, -inset, 'footing', 'SNEWTB')
        self.side_box(side, a - wide / 2 - 0.05, a + wide / 2 + 0.05, 0.72, 0.78, -inset - deep - 0.06, -inset, 'beam', 'SNEWTB', grain=True)
        self.side_box(side, a - wide * 0.34, a + wide * 0.34, 0.78, tall, -inset - deep * 0.7, -inset, 'chimney')
        self.side_box(side, a - wide / 2 + w, a + wide / 2 - w, 0, 0.55, -inset - 0.05, -inset, 'iron')
        if fire:
            self.side_box(side, a - wide / 2 + w, a + wide / 2 - w, 0, 0.10, -inset - deep + 0.06, -inset - 0.05, 'coals', 'SNEWT', level=GLOW)
            for k in (-0.10, 0.06):
                self.side_box(side, a + k - 0.13, a + k + 0.15, 0.10, 0.17, -inset - 0.26 - k, -inset - 0.18 - k, 'beam', 'SNEWT', grain=True)
            p = side.at(a, 0, -inset - deep - 0.12)
            self.light(p[0], p[1], 0.45, (0.80, 0.38, 0.15), 3.4)
            q = side.at(a, 0, -inset - 0.22)
            self.thing('fire', q[0], q[1], 0.10)
        p, q = side.at(a - wide / 2, 0, -inset - deep), side.at(a + wide / 2, 0, -inset)
        self.solid(p[0], p[1], q[0], q[1], 0, tall)

    def candle(self, x, y, h, light=True):
        self.box(x - 0.02, y - 0.02, h, x + 0.02, y + 0.02, h + 0.09, 'linen', 'SNEWT')
        self.box(x - 0.012, y - 0.012, h + 0.09, x + 0.012, y + 0.012, h + 0.14, 'gold', 'SNEWT', level=GLOW)
        if light:
            self.light(x, y, h + 0.25, (1.0, 0.70, 0.40), 2.4)

    def hanging_lamp(self, x, y, h, top, reach=3.4, colour=(0.66, 0.45, 0.25)):
        """A lamp on a chain from the ceiling."""
        self.box(x - 0.008, y - 0.008, h + 0.12, x + 0.008, y + 0.008, top, 'iron', 'SNEW')
        self.box(x - 0.055, y - 0.055, h - 0.06, x + 0.055, y + 0.055, h + 0.09, 'lamp', 'SNEW', level=GLOW)
        self.box(x - 0.075, y - 0.075, h + 0.09, x + 0.075, y + 0.075, h + 0.12, 'iron', 'SNEWTB')
        self.box(x - 0.065, y - 0.065, h - 0.085, x + 0.065, y + 0.065, h - 0.06, 'iron', 'SNEWTB')
        self.light(x, y, h - 0.05, colour, reach)

    def cross(self, x, y, wide, tall, tex, h=0.0, crop=(0, 0, 1, 1), turn=0.0):
        """A plant: two flat pictures standing across each other."""
        for q in (turn + math.pi / 4, turn + 3 * math.pi / 4):
            r = (math.cos(q), math.sin(q), 0)
            self.pic(add((x, y, h + tall), r, -wide / 2), r, (0, 0, -1), wide, tall, tex, crop=crop, double=True)

    # ---- out

    def write(self, folder):
        """Writes <name>.obj (lit by the game) and <name>_day.obj (as painted); gives how many faces each has."""
        counts = []
        for key, end in (('raw', ''), ('day', '_day')):
            faces = self.faces[key]
            counts.append(sum(len(p) - 2 for p, _ in faces))
            if not faces:
                continue
            vs, ts, lines = {}, {}, []
            cx, cy = self.w / 2.0, self.d / 2.0
            for pts, uvs in faces:
                ids = []
                for p, t in zip(pts, uvs):
                    v = '%.3f %.3f %.3f' % (p[0] - cx, p[2], p[1] - cy)
                    q = '%.5f %.5f' % t
                    ids.append('%d/%d' % (vs.setdefault(v, len(vs) + 1), ts.setdefault(q, len(ts) + 1)))
                for k in range(1, len(ids) - 1):
                    lines.append('f %s %s %s' % (ids[0], ids[k], ids[k + 1]))
            with open('%s/%s%s.obj' % (folder, self.name, end), 'w', newline='\n') as f:
                f.write('# made by tools/town/buildings.py\no %s%s\n' % (self.name, end))
                f.write(''.join('v %s\n' % v.replace('-0.000', '0.000') for v in vs))
                f.write(''.join('vt %s\n' % t for t in ts))
                f.write('\n'.join(lines) + '\n')
        return counts
