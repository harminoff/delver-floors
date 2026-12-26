"""Makes the town's buildings and the things in its streets (mod/DelverFloors/meshes/dfo/*.obj) and town.txt, which tells the
mod of each what it can't see in a shape: how big it is, what stops a body, where its lamps, its smoke and its rooms are,
and where somebody could stand or sit in it.

Each is made with its front to the south, from its north-west corner, x east, y south, h up, in the map's squares. People
are 0.75 tall, a door 0.9, a room 1.2. Run by tools\\make-town.ps1.
"""
import math
import os
import sys
from pictures import TOWN
from shapes import Building, Side, RAW, LIT, MID, DARK, GLOW

ROOM = 1.2     # to a room's ceiling
STOREY = 1.38  # to the floor over it
EAVES = 1.56   # to the eaves of a house of one storey: the player's eye is at 0.7, and must see under them
FOOT = 0.26    # the stones a wall stands on
MADE = []


def make(name, w, d):
    b = Building(name, w, d)
    b.tiles = dict((n, i) for i, (n, _) in enumerate(TOWN))
    MADE.append(b)
    return b


def sides(b, grow=0.0):
    return dict((n, Side(-grow, -grow, b.w + grow, b.d + grow, n)) for n in 'SNEW')


def footing(b, side, holes, h=FOOT, tex='footing'):
    """The stones along the foot of a wall, a little proud of it."""
    cuts = [0.0 - 0.10] + [c for a, z, _ in holes for c in (a, z)] + [side.length + 0.10]
    for a, z in zip(cuts[::2], cuts[1::2]):
        b.side_box(side, a, z, 0, h, 0.05, 0.10, tex, 'SNEWT')


def shell(b, doors, plaster='plaster', storey=STOREY, inner='plaster', posts=True, stone=False):
    """The ground storey: four walls, the doors cut in them, stones at the foot, timbers."""
    s = sides(b)
    for n, side in s.items():
        holes = [(a0, a1, t) for m, a0, a1, t in doors if m == n]
        if stone:
            b.wall(side, [(0, storey, stone)], holes, inner=inner)
        else:
            b.wall(side, [(0, FOOT, 'footing'), (FOOT, FOOT + 1, plaster + '_low'), (FOOT + 1, storey, plaster)], holes, inner=inner)
            footing(b, side, holes)
            L = side.length
            if posts:
                n_ = max(1, int(round(L / 2.0)))
                at = [0.0] + [L * k / n_ for k in range(1, n_)] + [L]
                at = [a for a in at if not any(p - 0.16 < a < q + 0.16 for p, q, _ in holes)]
                b.frame(side, FOOT, storey, at, rails=[storey - 0.06, FOOT + 0.06], skip=[(p, q) for p, q, _ in holes])
    # The boards of the room's skirting would only be seen close to; its corners are posts.
    for x, y in ((0.06, 0.06), (b.w - 0.06, 0.06), (0.06, b.d - 0.06), (b.w - 0.06, b.d - 0.06)):
        x0, y0 = (x, y) if x < 1 and y < 1 else (x - 0.09 if x > 1 else x, y - 0.09 if y > 1 else y)
        b.box(x0, y0, 0, x0 + 0.09, y0 + 0.09, ROOM, 'beam', 'SNEW', grain=True)
    return s


def rafters(b, along='x', every=1.0, top=ROOM):
    """A room's ceiling of dark boards, and the beams under it."""
    b.rect((0.06, b.d - 0.06, top - 0.02), (1, 0, 0), (0, -1, 0), b.w - 0.12, b.d - 0.12, 'roof_under')
    n = b.w if along == 'y' else b.d
    k = every / 2
    while k < n:
        if along == 'x':
            b.box(0.06, k - 0.05, top - 0.09, b.w - 0.06, k + 0.05, top, 'beam', 'SNB', grain=True)
        else:
            b.box(k - 0.05, 0.06, top - 0.09, k + 0.05, b.d - 0.06, top, 'beam', 'EWB', grain=True)
        k += every


def ivy(b, side, a, h, wide, tall, out=0.075):
    b.pic(side.at(a, h + tall, out), side.right, (0, 0, -1), wide, tall, 'ivy')


# ---- the inn: two storeys, the upper standing out over the street, a gable over its door

def inn(name, east):
    """The stack stands on its east or its west end: whichever is away from the street."""
    b = make(name, 6, 5)
    door = ('S', 4.15, 4.85, 0.95)
    s = shell(b, [door], 'plaster_warm')
    J, H = 0.28, STOREY
    U = H + 1.15
    up = sides(b, J)
    # The upper storey, on beam ends that show under it.
    for n, side in up.items():
        b.rect(side.at(0, U, 0), side.right, (0, 0, -1), side.length, U - H, 'plaster_warm_high', RAW, 8, 0)
        L = side.length
        k = max(2, int(round(L / 1.1)))
        at = [L * i / k for i in range(k + 1)]
        b.frame(side, H, U, at, out=0.0, rails=[H + 0.06, U - 0.06])
        if n in 'EW':
            b.bar(side, at[0] + 0.06, H + 0.12, at[1] - 0.06, U - 0.12, 0.10, 0.0, 0.035)
            b.bar(side, at[-1] - 0.06, H + 0.12, at[-2] + 0.06, U - 0.12, 0.10, 0.0, 0.035)
        for i in range(int(L / 0.5)):
            a = 0.25 + i * 0.5
            if a < L - 0.1:
                b.side_box(side, a - 0.05, a + 0.05, H - 0.13, H, -0.24, 0.05, 'beam', 'SNEWB', grain=True)
        b.rect(side.at(L, H, 0), tuple(-c for c in side.right), tuple(-c for c in side.out), L, J, 'roof_under', DARK)
    top = b.gable_roof(-J, -J, 6 + J, 5 + J, U, 1.0, 'x', 'tiles_red', gable='plaster_warm')
    # A gable over the door, standing out of the roof as a room of its own.
    roof_at = lambda y: U + (5 + J - y) * 1.0 + 0.15
    b.dormer(4.5, 5.12, 1.5, 0.62, roof_at, 1.0, 'tiles_red', 'plaster_warm', pitch=1.1)
    b.dormer(1.4, 4.75, 0.95, 0.42, roof_at, 1.0, 'tiles_red', 'plaster_warm')
    b.dormer(2.8, 4.75, 0.95, 0.42, roof_at, 1.0, 'tiles_red', 'plaster_warm')
    x = 6.42 if east else -0.95
    b.chimney(x, 2.0, x + 0.53, 2.6, top + 0.55, wide=0.14, foot=1.3)
    S, N, E, W = s['S'], s['N'], s['E'], s['W']
    b.doorway(S, 4.15, 4.85, 0.95, 'door_green', open_to=1, lamp=False)
    b.lantern(S, 3.82, 0.92)
    b.lantern(S, 5.72, 0.92, light=False)
    for a in (1.05, 2.75):
        b.window(S, a, 0.52, 0.62, 0.50, shutters='shutter_green', flowers=True, inside=True)
    b.window(E, 1.3, 0.55, 0.5, 0.5, shutters='shutter_green', inside=True)
    b.window(E, 3.9, 0.55, 0.5, 0.5, shutters='shutter_green', inside=True)
    for a in (1.05, 2.75, 4.75):
        b.window(up['S'], a + J, H + 0.32, 0.5, 0.5, out=0.0, shutters='shutter_green', flowers=a < 4)
    for a in (1.6, 4.0):
        b.window(up['N'], a + J, H + 0.32, 0.5, 0.5, out=0.0, shutters='shutter_green')
    b.window(up['E'], 1.55, H + 0.32, 0.5, 0.5, out=0.0, shutters='shutter_green')
    b.window(up['W'], 4.3, H + 0.32, 0.5, 0.5, out=0.0, shutters='shutter_green')
    b.sign(S, 3.55, 1.52, 'sign_mug', 0.28)
    ivy(b, W, 3.6, 0, 1.0, 1.0, 0.115)
    ivy(b, W, 3.7, 1.0, 0.9, 0.34)
    # The room: a counter with the casks behind it, a hearth, tables, a stair that goes up out of sight.
    b.room(0, 0, 6, 5, ROOM, 13, 13)
    rafters(b, 'x', 1.0)
    b.counter(0.95, 0.75, 1.25, 3.3, 0.42)
    b.counter(0.95, 3.0, 1.9, 3.3, 0.42)
    b.shelves(W, 0.6, 2.6, 0.45, 1.1, 'shelf_food')
    for y in (0.75, 1.25, 1.75):
        b.round(0.30, y, 0, 0.40, 0.17, 0.17, 'boards', 'boards', 8, solid=True)
    b.spot('keeper', 0.68, 2.55, 1, 0)
    b.hearth(N, 3.1, 1.3, ROOM, 0.40)
    b.rug(2.2, 0.75, 3.7, 1.55, 'rug_red')
    b.table(2.55, 2.35, 0.8, 0.55)
    b.stool(2.0, 2.35)
    b.stool(3.1, 2.35)
    b.stool(2.55, 1.92)
    b.table(5.1, 2.55, 0.8, 0.55)
    b.stool(4.55, 2.55)
    b.stool(5.1, 2.1)
    b.bench(5.1, 3.0, 'x', 0.8)
    b.table(2.2, 4.35, 0.8, 0.5)
    b.stool(1.65, 4.35)
    b.stool(2.75, 4.35)
    b.candle(2.62, 2.30, 0.34)
    b.candle(5.05, 2.50, 0.34, False)
    b.candle(2.2, 4.38, 0.34, False)
    b.hanging_lamp(3.6, 3.3, 0.86, ROOM, 3.6)
    b.hanging_lamp(1.6, 1.9, 0.86, ROOM, 2.8)
    for k in range(6):   # the stair, along the east of the north wall
        x = 4.55 + k * 0.23
        b.box(x, 0.08, 0, x + 0.23, 0.72, 0.17 * (k + 1), 'boards', 'SWT')
        if k < 4:
            b.solid(x, 0.08, x + 0.23, 0.72, 0, 0.17 * (k + 1) + 0.4)
    b.solid(5.4, 0.08, 5.94, 0.72, 0, 1.2)
    b.spot('seat', 1.98, 2.35, 1, 0)
    b.spot('seat', 5.1, 2.08, 0, 1)
    b.spot('seat', 2.77, 4.35, -1, 0)
    b.spot('inside', 3.9, 1.9, 0, 1)
    b.spot('inside', 1.55, 2.2, -1, 0)
    b.spot('door', 4.5, 5.6)


# ---- the hall: grey stone, tall lit windows, a bell in a tower on its front

def hall():
    b = make('hall', 5, 6)
    door = ('S', 2.05, 2.95, 1.05)
    H, T = 2.5, 1.15
    s = shell(b, [door], storey=H, stone='hall_stone', inner='plaster', posts=False)
    # Inside it is higher than a room: the walls' upper part.
    for n, side in s.items():
        back = tuple(-c for c in side.right)
        b.rect(side.at(side.length - 0.06, 2.3, -0.06), back, (0, 0, -1), side.length - 0.12, 1.1, 'plaster', RAW, 8, 0)
    top = b.gable_roof(0 - 0.06, 0 - 0.06, 5.06, 6.06, H, T, 'y', 'tiles_slate', gable='hall_stone', rafters=False, over=0.30, gover=0.16)
    S, N, E, W = s['S'], s['N'], s['E'], s['W']
    for n, side in s.items():
        for p, q in ((-0.14, 1.9), (3.1, 5.14)) if n == 'S' else ((-0.14, side.length + 0.14),):
            b.side_box(side, p, q, 0, 0.30, 0.05, 0.14, 'footing', 'SNEWT')
        b.side_box(side, -0.12, side.length + 0.12, H - 0.16, H - 0.02, 0.05, 0.12, 'hall_stone', 'SNEWTB')
    for side in (E, W):   # buttresses, tall windows between them
        for a in (0.12, 2.0, 4.0, 5.88):
            b.side_box(side, a - 0.13, a + 0.13, 0, 1.5, 0.05, 0.36, 'hall_stone', 'SNEWT', solid=True)
            b.side_box(side, a - 0.13, a + 0.13, 1.5, 2.0, 0.05, 0.22, 'hall_stone', 'SNEWT')
        for a in (1.05, 3.0, 4.95):
            b.pic(side.at(a - 0.25, 1.95, 0.072), side.right, (0, 0, -1), 0.5, 1.15, 'glass', GLOW)
            b.pic(side.at(a + 0.25, 1.95, -0.072), tuple(-c for c in side.right), (0, 0, -1), 0.5, 1.15, 'glass', GLOW)
            for x in (a - 0.29, a + 0.29):
                b.side_box(side, x - 0.04, x + 0.04, 0.72, 2.03, 0.05, 0.11, 'footing', 'SNEWT')
            b.side_box(side, a - 0.37, a + 0.37, 0.70, 0.80, 0.05, 0.15, 'footing', 'SNEWTB')
            b.side_box(side, a - 0.33, a + 0.33, 1.95, 2.05, 0.05, 0.13, 'footing', 'SNEWTB')
    # The front: a porch round the door, a round window over it, the tower standing on the ridge.
    b.doorway(S, 2.05, 2.95, 1.05, None, lamp=False)
    for a, k in ((1.99, -1), (3.01, 1)):   # a pair of doors, both open
        b.side_box(S, a - (0.47 if k < 0 else 0), a + (0 if k < 0 else 0.47), 0.04, 1.02, 0.09, 0.13, 'beam', 'SNEWT')
        b.pic(S.at(a - (0.47 if k < 0 else 0), 1.02, 0.132), S.right, (0, 0, -1), 0.47, 0.98, 'door', crop=(0, 0, 0.5, 1) if k < 0 else (0.5, 0, 0, 1))
    for a in (1.35, 3.65):
        b.side_box(S, a - 0.10, a + 0.10, 0, 1.55, 0.05, 0.62, 'hall_stone', 'SNEWT')
        b.side_box(S, a - 0.07, a + 0.07, 0, 1.55, 0.62, 0.64, 'hall_stone', 'S')
    p0 = Side(1.15, 5.9, 3.85, 6.75, 'S')
    for sign in (-1, 1):   # the porch's roof
        c = 1 / math.sqrt(1 + 0.8 * 0.8)
        n = 1.5 / c
        o = (2.5, 6.82, 1.55 + 1.35 * 0.8 + 0.06) if sign > 0 else (2.5, 5.95, 1.55 + 1.35 * 0.8 + 0.06)
        r, dn = ((0, -1, 0), (c, 0, -0.8 * c)) if sign > 0 else ((0, 1, 0), (-c, 0, -0.8 * c))
        b.rect(o, r, dn, 0.87, n, 'tiles_slate', LIT if sign > 0 else MID)
        under = (2.5, 5.95, o[2] - 0.05) if sign > 0 else (2.5, 6.82, o[2] - 0.05)
        b.rect(under, tuple(-v for v in r), dn, 0.87, n, 'roof_under', DARK)
        b.bar(p0, 1.35, o[2] - 0.05, 1.35 + sign * 1.5, o[2] - 0.05 - 1.2, 0.13, 0.04, 0.05)
    b.pic((2.05, 6.075, 3.45), (1, 0, 0), (0, 0, -1), 0.9, 0.9, 'glass', GLOW, crop=(0.2, 0.08, 0.8, 0.68))
    ring = Side(0, 0, 5, 6.06, 'S')
    for q in range(8):
        a0, a1 = math.pi / 4 * q + math.pi / 8, math.pi / 4 * (q + 1) + math.pi / 8
        b.bar(ring, 2.5 + 0.50 * math.cos(a0), 3.0 + 0.50 * math.sin(a0), 2.5 + 0.50 * math.cos(a1), 3.0 + 0.50 * math.sin(a1), 0.13, 0.0, 0.07, 'footing')
    # The tower: stone up to the belfry, four posts round the bell, a spire with a gold ball.
    x0, x1, y0, y1 = 1.65, 3.35, 4.45, 6.13
    b.box(x0, y0, 3.62, x1, y1, 5.7, 'hall_stone', 'SE', level=LIT)
    b.box(x0, y0, 3.62, x1, y1, 5.7, 'hall_stone', 'NW', level=MID)
    b.box(x0, y0, 3.62, x1, y1, 5.7, 'hall_stone', 'B', level=DARK)
    b.box(x0 - 0.07, y0 - 0.07, 5.60, x1 + 0.07, y1 + 0.07, 5.74, 'hall_stone', 'SNEWTB', level=LIT)
    b.box(x0 - 0.05, y0 - 0.05, 4.35, x1 + 0.05, y1 + 0.05, 4.45, 'hall_stone', 'SNEWTB', level=LIT)
    for side in (Side(x0, y0, x1, y1, n) for n in 'SEW'):
        b.pic(side.at(0.60, 5.38, 0.012), side.right, (0, 0, -1), 0.5, 0.66, 'window', GLOW, crop=(0, 0, 1, 1))
        for a in (0.57, 1.13):
            b.bar(side, a, 5.44, a, 4.68, 0.07, 0.0, 0.05, 'footing', level=MID)
        for h in (4.70, 5.41):
            b.bar(side, 0.52, h, 1.18, h, 0.07, 0.0, 0.07, 'footing', level=MID)
    for px in (x0 + 0.13, x1 - 0.13):
        for py in (y0 + 0.13, y1 - 0.13):
            b.box(px - 0.13, py - 0.13, 5.74, px + 0.13, py + 0.13, 6.75, 'hall_stone', 'SNEW', level=MID)
    b.box(x0, y0, 6.63, x1, y1, 6.80, 'hall_stone', 'SNEW', level=LIT)
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    b.box(cx - 0.05, y0 + 0.1, 6.50, cx + 0.05, y1 - 0.1, 6.60, 'beam', 'SNEWTB', level=MID, grain=True)
    b.round(cx, cy, 6.05, 6.28, 0.30, 0.20, 'gold', None, 8, LIT)
    b.round(cx, cy, 6.28, 6.50, 0.20, 0.10, 'gold', 'gold', 8, LIT)
    b.round(cx, cy, 5.98, 6.05, 0.06, 0.06, 'iron', None, 6, MID)
    b.spire(x0, y0, x1, y1, 6.80, 9.3, 'tiles_slate')
    b.round(cx, cy, 9.18, 9.50, 0.03, 0.03, 'iron', None, 4, MID)
    b.round(cx, cy, 9.50, 9.60, 0.05, 0.11, 'gold', None, 6, LIT)
    b.round(cx, cy, 9.60, 9.72, 0.11, 0.03, 'gold', 'gold', 6, LIT)
    # The room: benches either side of a blue runner, the table at its head under the coloured glass.
    b.room(0, 0, 5, 6, 2.3, 22, 13)
    for y in (1.0, 2.6, 4.2):
        b.box(0.06, y - 0.07, 2.12, 4.94, y + 0.07, 2.3, 'beam', 'SNB', grain=True)
        for x, q in ((0.06, 1), (4.94, -1)):
            b.box(min(x, x + 0.14 * q), y - 0.07, 0, max(x, x + 0.14 * q), y + 0.07, 2.12, 'beam', 'SNEW', grain=True)
    b.pic(N.at(3.1, 2.05, -0.075), (1, 0, 0), (0, 0, -1), 1.2, 1.2, 'glass', GLOW)
    b.rug(2.05, 1.5, 2.95, 2.95, 'rug_blue')
    b.rug(2.05, 2.95, 2.95, 4.4, 'rug_blue')
    b.rug(2.05, 4.4, 2.95, 5.85, 'rug_blue')
    b.box(1.3, 0.25, 0, 3.7, 1.15, 0.10, 'boards', 'SNEWT')
    b.table(2.5, 0.72, 1.3, 0.4, 0.46)
    b.box(1.95, 0.51, 0.445, 3.05, 0.93, 0.47, 'cloth_blue', 'SNEWT')
    b.candle(2.05, 0.72, 0.47)
    b.candle(2.95, 0.72, 0.47, False)
    b.box(2.38, 0.64, 0.47, 2.62, 0.80, 0.50, 'linen', 'SNEWT')
    for y in (2.1, 2.9, 3.7, 4.5):
        b.bench(1.15, y, 'x', 1.35, 0.22)
        b.bench(3.85, y, 'x', 1.35, 0.22)
    b.shelves(W, 0.35, 1.35, 0.0, 1.1, 'shelf_books')
    b.hanging_lamp(2.5, 2.3, 1.45, 2.3, 4.2)
    b.hanging_lamp(2.5, 4.6, 1.45, 2.3, 4.2)
    b.light(2.5, 0.5, 1.5, (0.62, 0.50, 0.95), 2.6)
    b.spot('keeper', 2.5, 0.38, 0, 1)
    b.spot('seat', 1.0, 2.12, 0, -1)
    b.spot('seat', 3.9, 2.92, 0, -1)
    b.spot('inside', 2.5, 1.75, 0, -1)
    b.spot('door', 2.5, 7.2)


# ---- the four shops

def shop(name, w, d, roof, plaster, shutters, sign, door_at, trade, leaf='door', awning=None):
    """A shop of one storey under a steep roof with a window in it: a counter across it, the trade's wares behind."""
    b = make(name, w, d)
    a0, a1 = door_at - 0.35, door_at + 0.35
    s = shell(b, [('S', a0, a1, 0.95)], plaster, EAVES)
    S, N, E, W = s['S'], s['N'], s['E'], s['W']
    H, pitch = EAVES, 1.05
    top = b.gable_roof(-0.06, -0.06, w + 0.06, d + 0.06, H, pitch, 'x', roof, gable=plaster, over=0.36)
    roof_at = lambda y: H + (d + 0.06 - y) * pitch + 0.16
    b.dormer(w * 0.5, d - 0.30, 0.95, 0.42, roof_at, pitch, roof, plaster)
    b.doorway(S, a0, a1, 0.95, leaf, open_to=1 if door_at < w - 1.4 else -1)
    b.sign(S, a0 - 0.62 if door_at > w / 2 else a1 + 0.95, 1.0, sign, 0.40)
    glass = door_at - 1.35 if door_at > w / 2 else door_at + 1.55
    b.window(S, glass, 0.50, 0.75, 0.52, shutters=None if awning else shutters, flowers=not awning, inside=True)
    b.window(E, d / 2, 0.55, 0.45, 0.48, shutters=shutters, inside=False)
    b.window(W, d / 2, 0.55, 0.45, 0.48, shutters=shutters, inside=False)
    b.room(0, 0, w, d, ROOM, 13, 13)
    rafters(b, 'x', 1.0)
    # The counter runs across the room, a gap at one end for whoever keeps the shop.
    cy = 1.25 if d <= 3 else 1.55
    gap = 0.62
    left = door_at > w / 2
    b.counter(0.62 + (gap - 0.56 if left else 0) if left else 0.10, cy, w - 0.10 if left else w - 0.62, cy + 0.30, 0.42)
    b.solid(0.0, cy, w, cy + 0.12, 0, 0.42)
    b.spot('keeper', door_at, cy - 0.36, 0, 1)
    b.shelves(N, 0.35, w - 0.35, 0.42, 1.08, trade, deep=0.16)
    b.hanging_lamp(w / 2, cy + 0.75, 0.84, ROOM, 3.4)
    b.light(door_at, cy - 0.45, 0.85, (0.66, 0.47, 0.28), 2.4)
    b.rug(door_at - 0.45, cy + 0.50, door_at + 0.45, cy + 1.15 if d <= 3 else cy + 1.7, 'rug_red' if roof != 'tiles_slate' else 'rug_blue')
    b.spot('inside', door_at + (-0.15 if left else 0.15), cy + 0.75, 0, -1)
    b.spot('door', door_at, d + 0.65)
    return b, s, cy, top


def potions():
    b, s, cy, top = shop('potions', 4, 3, 'tiles_moss', 'plaster', 'shutter_green', 'sign_flask', 2.7, 'shelf_flasks', leaf='door_green')
    b.chimney(4.38, 0.9, 4.82, 1.4, top + 0.35, wide=0.10)
    ivy(b, s['S'], -0.05, 0, 0.72, 1.0, 0.115)
    ivy(b, s['W'], 1.95, 0, 1.0, 1.0, 0.115)
    ivy(b, s['W'], 0.0, 0, 0.7, 0.9, 0.115)
    # A pot on the boil in the corner, bottles on the counter.
    b.round(0.55, 2.35, 0.08, 0.36, 0.20, 0.25, 'iron', None, 8, solid=True)
    b.round(0.55, 2.35, 0.30, 0.31, 0.20, 0.21, 'cabbage', 'cloth_green', 8, GLOW)
    b.box(0.38, 2.18, 0, 0.72, 2.52, 0.07, 'coals', 'SNEWT', level=GLOW)
    b.light(0.55, 2.35, 0.55, (0.45, 0.95, 0.45), 1.8)
    b.thing('steam', 0.55, 2.35, 0.40)
    for x, c in ((1.2, 'cloth_red'), (1.42, 'cloth_blue'), (1.62, 'cloth_green')):
        b.round(x, cy + 0.14, 0.42, 0.53, 0.05, 0.05, c, c, 6)
        b.round(x, cy + 0.14, 0.53, 0.60, 0.02, 0.02, 'linen', 'beam', 6)


def scrolls():
    b, s, cy, top = shop('scrolls', 4, 3, 'tiles_slate', 'plaster', 'shutter_blue', 'sign_scroll', 1.3, 'shelf_books', awning='blue')
    b.awning(s['S'], 2.25, 3.55, 1.24, 0.07, 0.55, 'blue')
    b.table(2.85, 3.42, 1.1, 0.34, 0.34)
    b.pic((2.34, 3.27, 0.40), (1, 0, 0), (0, 0.98, -0.17), 1.02, 0.30, 'shelf_books', crop=(0, 0, 1, 0.32))
    b.shelves(s['E'], 0.25, 1.45, 0.0, 1.08, 'shelf_books')
    b.table(3.2, 2.45, 0.6, 0.4, 0.34)
    b.box(3.05, 2.35, 0.34, 3.30, 2.52, 0.36, 'linen', 'SNEWT')
    b.candle(3.40, 2.36, 0.34)
    b.stool(2.72, 2.45)
    b.box(2.5, cy + 0.06, 0.42, 2.72, cy + 0.22, 0.50, 'shelf_books', 'SNEWT', top='shutter_red')
    b.box(2.52, cy + 0.07, 0.50, 2.70, cy + 0.21, 0.55, 'shutter_blue', 'SNEWT')
    b.chimney(-0.82, 0.9, -0.38, 1.4, top + 0.35, wide=0.10)


def weapons():
    b = make('weapons', 5, 4)
    s = arms_shop(b, 'tiles_red', 'plaster', 'shutter_red', 'sign_sword', 'rack_arms', True)
    # A grindstone and a barrel of blades by the window.
    b.round(4.3, 3.15, 0, 0.36, 0.16, 0.18, 'boards', 'iron', 8, solid=True)
    for k, (dx, dy) in enumerate(((-0.06, 0.02), (0.05, -0.04), (0.03, 0.07))):
        b.pic((4.3 + dx - 0.06, 3.15 + dy, 0.80 - 0.05 * k), (1, 0, 0), (0, 0, -1), 0.12, 0.60, 'rack_arms', crop=(0.03, 0.05, 0.24, 0.92), double=True)


def armour():
    b = make('armour', 5, 4)
    s = arms_shop(b, 'tiles_moss', 'plaster_warm', 'shutter_blue', 'sign_shield', 'rack_armour', False)
    # Two stands with a suit on each.
    for x in (0.55, 4.45):
        b.box(x - 0.02, 3.18, 0, x + 0.02, 3.22, 0.30, 'beam', 'SNEW', grain=True)
        b.box(x - 0.14, 3.08, 0, x + 0.14, 3.32, 0.04, 'boards', 'SNEWT')
        crop = (0.02, 0.03, 0.5, 0.92) if x < 1 else (0.5, 0.03, 0.98, 0.92)
        b.cross(x, 3.2, 0.44, 0.72, 'rack_armour', 0.10, crop)
        b.solid(x - 0.15, 3.05, x + 0.15, 3.35, 0, 0.8)


def arms_shop(b, roof, plaster, shutters, sign, rack, gable_front):
    """The smith's kind of shop: wider, its door in the middle, its wares on racks round the walls."""
    w, d = b.w, b.d
    s = shell(b, [('S', 2.12, 2.88, 0.95)], plaster, EAVES)
    S, N, E, W = s['S'], s['N'], s['E'], s['W']
    H, pitch = EAVES, 1.05
    if gable_front:
        J = 0.24
        for a in range(10):
            b.side_box(S, 0.2 + a * 0.5, 0.3 + a * 0.5, H - 0.12, H, 0.0, J + 0.10, 'beam', 'SNEWB', grain=True)
        top = b.gable_roof(-0.06, -0.06, w + 0.06, d + 0.06 + J, H, pitch, 'y', roof, gable=plaster, over=0.30, rafters='plain')
        b.rect((-0.06, d + 0.06 + J, H), (1, 0, 0), (0, -1, 0), w + 0.12, J, 'roof_under', DARK)
        front = Side(-0.06, 0, w + 0.06, d + 0.06 + J, 'S')
        for x in (1.86, 3.14):
            b.window(front, x + 0.06, H + 0.36, 0.46, 0.50, out=0.0, flowers=True)
        b.window(front, 2.56, H + 1.42, 0.40, 0.40, out=0.0)
    else:
        top = b.gable_roof(-0.06, -0.06, w + 0.06, d + 0.06, H, pitch, 'x', roof, gable=plaster, over=0.36)
        roof_at = lambda y: H + (d + 0.06 - y) * pitch + 0.16
        for x in (1.25, 3.75):
            b.dormer(x, d - 0.30, 0.95, 0.42, roof_at, pitch, roof, plaster)
        b.chimney(-0.82, 1.6, -0.38, 2.2, top + 0.40, wide=0.12)
    b.doorway(S, 2.12, 2.88, 0.95, 'door', open_to=1)
    b.sign(S, 1.42, 1.0, sign, 0.40)
    b.window(S, 0.72, 0.52, 0.62, 0.50, shutters=None, flowers=True, inside=True)
    b.window(S, 4.33, 0.52, 0.55, 0.50, shutters=None, flowers=True, inside=True)
    b.window(E, 2.0, 0.55, 0.45, 0.48, shutters=shutters)
    b.window(W, 2.0, 0.55, 0.45, 0.48, shutters=shutters)
    b.room(0, 0, 5, 4, ROOM, 13, 13)
    rafters(b, 'x', 1.0)
    b.counter(0.75, 1.45, 4.94, 1.75, 0.42)
    b.solid(0, 1.5, 0.75, 1.7, 0, 0.3)
    b.spot('keeper', 2.5, 1.08, 0, 1)
    for k in range(4):
        b.hung(N, 0.75 + k * 1.16, 0.34, 0.84, 0.72, rack)
    for side in (E, W):
        for a in ((0.72, 3.1) if side is W else (0.85, 3.2)):
            b.hung(side, a, 0.34, 0.84, 0.72, rack)
    b.rug(2.0, 2.15, 3.0, 3.6, 'rug_red')
    b.hanging_lamp(2.5, 2.7, 0.84, ROOM, 3.8)
    b.light(2.5, 0.8, 0.85, (0.66, 0.47, 0.28), 3.0)
    b.spot('inside', 2.35, 2.35, 0, -1)
    b.spot('inside', 3.6, 2.5, 1, 0)
    b.spot('door', 2.5, 4.65)
    return s


# ---- the townsfolk's own houses

def cottage(name, roof, plaster, shutters, leaf, blanket, hip=False):
    b = make(name, 4, 3)
    s = shell(b, [('S', 1.05, 1.75, 0.92)], plaster, EAVES)
    S, N, E, W = s['S'], s['N'], s['E'], s['W']
    H, pitch = EAVES, 1.0
    thatch = roof == 'thatch'
    top = b.gable_roof(-0.06, -0.06, 4.06, 3.06, H, pitch, 'x', roof, gable=plaster, over=0.42 if thatch else 0.34, thick=0.20 if thatch else 0.11)
    roof_at = lambda y: H + (3.06 - y) * pitch + (0.26 if thatch else 0.16)
    b.dormer(2.35 if name != 'cottage_red' else 1.5, 2.74, 0.95, 0.42, roof_at, pitch, roof, plaster)
    b.chimney(4.38, 1.1, 4.84, 1.7, top + 0.42, wide=0.10)
    b.doorway(S, 1.05, 1.75, 0.92, leaf, open_to=-1)
    b.window(S, 3.0, 0.52, 0.62, 0.50, shutters=shutters, flowers=True, inside=True)
    b.window(W, 1.5, 0.55, 0.45, 0.48, shutters=shutters, inside=True)
    b.window(N, 1.1, 0.55, 0.45, 0.48, shutters=shutters)
    b.window(N, 2.9, 0.55, 0.45, 0.48, shutters=shutters)
    if name in ('cottage_thatch', 'cottage_moss'):
        ivy(b, N, 0.0, 0, 0.8, 1.0, 0.115)
        ivy(b, S, 3.45, 0, 0.62, 0.9, 0.115)
    b.room(0, 0, 4, 3, ROOM, 13, 13)
    rafters(b, 'x', 1.0)
    b.hearth(E, 1.6, 1.1, ROOM, 0.38)
    b.bed(0.10, 0.14, blanket, 'N')
    if name in ('cottage_red', 'cottage_moss'):
        b.bed(0.10, 1.70, 'blanket_green' if blanket == 'blanket_red' else 'blanket_red', 'S')
    else:
        b.shelves(W, 1.95, 2.85, 0.0, 1.0, 'shelf_food')
    b.table(2.15, 1.05, 0.7, 0.5)
    b.stool(1.62, 1.05)
    b.stool(2.68, 1.05)
    b.stool(2.15, 1.45)
    b.candle(2.2, 1.0, 0.34)
    b.rug(1.7, 1.75, 3.1, 2.55, 'rug_blue' if roof == 'tiles_red' else 'rug_red')
    b.shelves(N, 1.2, 2.2, 0.62, 1.08, 'shelf_food', deep=0.13)
    b.box(3.30, 2.50, 0, 3.86, 2.84, 0.30, 'boards', 'SNEWT', top='beam', solid=True)
    b.box(3.28, 2.48, 0.18, 3.88, 2.86, 0.22, 'iron', 'SNEW')
    b.hanging_lamp(2.3, 2.1, 0.86, ROOM, 3.0)
    b.spot('seat', 1.60, 1.05, 1, 0)
    b.spot('inside', 2.9, 1.85, 1, 0)
    b.spot('inside', 1.4, 2.2, 0, 1)
    b.spot('door', 1.4, 3.65)


# ---- the barn, the forge

def barn():
    b = make('barn', 5, 4)
    s = sides(b)
    H = 1.75
    door = (1.6, 3.4, 1.45)
    for n, side in s.items():
        holes = [door] if n == 'S' else []
        b.wall(side, [(0, H - 1, 'barn'), (H - 1, H, 'barn')], holes, inner='barn', inner_top=1.6)
        footing(b, side, holes, 0.18)
        L = side.length
        at = [a for a in ([0, L / 3, 2 * L / 3, L] if n != 'S' else [0, L])]
        b.frame(side, 0.18, H, at, rails=[H - 0.06])
        if n != 'S':
            b.bar(side, 0.1, 0.3, L / 3 - 0.1, H - 0.15, 0.10)
            b.bar(side, L - 0.1, 0.3, 2 * L / 3 + 0.1, H - 0.15, 0.10)
    top = b.gable_roof(-0.06, -0.06, 5.06, 4.06, H, 0.95, 'y', 'thatch', gable='barn', over=0.40, thick=0.20)
    S, N, E, W = s['S'], s['N'], s['E'], s['W']
    b.doorway(S, door[0], door[1], door[2], None, step=False, lamp=False)
    for a0, a1 in ((0.62, 1.5), (3.5, 4.38)):   # its two doors, open, with a cross of timber on each
        b.side_box(S, a0, a1, 0.06, 1.40, 0.10, 0.15, 'barn', 'SNEWT')
        for h in (0.14, 1.32):
            b.bar(S, a0, h, a1, h, 0.10, 0.15, 0.02, 'linen')
        b.bar(S, a0 + 0.04, 1.28, a1 - 0.04, 0.18, 0.09, 0.15, 0.02, 'linen')
    front = Side(-0.06, 0, 5.06, 4.06, 'S')
    b.side_box(front, 2.16, 2.96, H + 0.42, H + 1.12, 0.0, 0.03, 'iron', 'S')   # the hay door over it, its beam and hook
    b.pic(front.at(2.24, H + 0.86, 0.04), (1, 0, 0), (0, 0, -1), 0.64, 0.44, 'hay')
    for x in (2.16, 2.96):
        b.bar(front, x, H + 1.18, x, H + 0.38, 0.08, 0.0, 0.06)
    b.bar(front, 2.12, H + 1.15, 3.0, H + 1.15, 0.08, 0.0, 0.06)
    b.side_box(front, 2.52, 2.60, H + 1.42, H + 1.50, -0.1, 0.55, 'beam', 'SNEWTB', grain=True)
    b.side_box(front, 2.55, 2.57, H + 0.95, H + 1.42, 0.45, 0.47, 'iron', 'SNEW')
    b.lantern(S, 1.35 - 0.95, 1.05)
    b.room(0, 0, 5, 4, 1.6, 12, 13)
    rafters(b, 'x', 1.3, 1.6)
    # Hay heaped to the roof, sacks, two stalls.
    for x0, y0, x1, y1, h in ((0.15, 0.15, 1.35, 0.95, 0.95), (1.35, 0.15, 2.3, 0.80, 0.50), (0.15, 0.95, 0.95, 1.65, 0.48), (4.0, 2.7, 4.85, 3.4, 0.45)):
        b.box(x0, y0, 0, x1, y1, h, 'hay', 'SNEWT', solid=True)
    b.box(3.30, 0.12, 0, 3.38, 1.6, 0.52, 'boards', 'SNEWT', solid=True)
    b.box(3.30, 1.52, 0, 3.40, 1.62, 0.95, 'beam', 'SNEWT', grain=True)
    b.box(3.45, 0.12, 0.0, 4.9, 0.42, 0.24, 'boards', 'SNEW', top='hay', solid=True)
    for x, y in ((0.45, 2.9), (0.75, 3.1), (0.42, 3.3)):
        b.round(x, y, 0, 0.30, 0.15, 0.11, 'linen', 'linen', 7, solid=True)
    b.hanging_lamp(2.5, 2.2, 1.05, 1.6, 3.6)
    b.spot('inside', 2.4, 1.6, 0, -1)
    b.spot('inside', 3.7, 2.2, 0, -1)
    b.spot('door', 2.5, 4.7)


def forge():
    """The smith's lean-to: a tiled roof on posts, the fire under its hood, the anvil."""
    b = make('forge', 3, 2)
    c, s = 1 / math.sqrt(1 + 0.45 * 0.45), 0.45 / math.sqrt(1 + 0.45 * 0.45)
    n = 2.45 / c
    hi, lo = 2.25, 2.25 - 2.45 * 0.45
    b.rect((-0.15, -0.15, hi), (1, 0, 0), (0, c, -s), 3.3, n, 'tiles_red', LIT)
    b.rect((3.15, -0.15, hi - 0.10), (-1, 0, 0), (0, c, -s), 3.3, n, 'roof_under', DARK)
    b.rect((-0.15, 2.30, lo), (1, 0, 0), (0, 0, -1), 3.3, 0.10, 'beam', RAW)
    b.rect((3.15, -0.15, hi), (-1, 0, 0), (0, 0, -1), 3.3, 0.10, 'beam', RAW)
    for name, x in (('E', 3.15), ('W', -0.15)):
        side = Side(-0.15, -0.15, 3.15, 2.30, name)
        L = side.length
        a, z = (L, 0) if name == 'E' else (0, L)
        b.bar(side, a, hi - 0.04, z, lo - 0.04, 0.16, 0.0, 0.04)
    for x in (0.10, 2.90):
        for y, h in ((0.05, 2.06), (2.05, 1.18)):
            b.box(x - 0.06, y - 0.06, 0, x + 0.06, y + 0.06, h, 'beam', 'SNEW', grain=True, solid=True)
    # The fire: a stone hearth, waist high to a smith, its hood going up through the roof.
    b.box(0.35, 0.10, 0, 1.55, 0.85, 0.36, 'footing', 'SNEWT', solid=True)
    b.box(0.50, 0.22, 0.36, 1.40, 0.75, 0.42, 'coals', 'SNEWT', level=GLOW)
    b.box(0.35, 0.10, 0.36, 1.55, 0.17, 0.95, 'chimney', 'SN')
    b.box(0.35, 0.10, 0.95, 1.55, 0.72, 1.15, 'chimney', 'SNEWB')
    b.floor(0, 0, 3, 2, 2)
    b.box(0.35, 0.10, 0.36, 0.50, 0.40, 0.95, 'chimney', 'SNEW')
    b.box(1.40, 0.10, 0.36, 1.55, 0.40, 0.95, 'chimney', 'SNEW')
    b.box(0.55, 0.12, 1.15, 1.35, 0.60, 3.1, 'chimney', 'SNEW')
    b.box(0.50, 0.07, 2.95, 1.40, 0.65, 3.12, 'chimney', 'SNEWTB')
    b.thing('smoke', 0.95, 0.35, 3.2)
    b.thing('fire', 0.95, 0.50, 0.42)
    b.light(0.95, 0.95, 0.75, (1.0, 0.45, 0.16), 3.6)
    # The anvil on its block, a trough, tools on the rail, coal.
    b.round(1.95, 1.20, 0, 0.22, 0.17, 0.15, 'beam', 'boards', 8)
    b.box(1.80, 1.12, 0.22, 2.10, 1.28, 0.28, 'iron', 'SNEWT')
    b.box(1.87, 1.15, 0.28, 2.03, 1.25, 0.34, 'iron', 'SNEW')
    b.box(1.72, 1.10, 0.34, 2.14, 1.30, 0.42, 'iron', 'SNEWTB')
    b.box(2.14, 1.16, 0.37, 2.26, 1.24, 0.42, 'iron', 'SNEWTB')
    b.solid(1.72, 1.05, 2.26, 1.35, 0, 0.42)
    b.box(2.30, 0.10, 0, 2.80, 0.42, 0.26, 'boards', 'SNEW', solid=True)
    b.rect((2.30, 0.10, 0.23), (1, 0, 0), (0, 1, 0), 0.50, 0.32, 'shutter_blue')
    b.box(0.35, 1.55, 0, 0.85, 1.95, 0.14, 'iron', 'SNEWT')
    b.pic((1.75, 0.16, 1.32), (1, 0, 0), (0, 0, -1), 0.62, 0.55, 'rack_arms', double=True)
    b.bar_free((1.55, 0.14, 1.10), (2.90, 0.14, 1.10), 0.05, 'beam')
    b.spot('smith', 1.95, 0.74, 0, 1)
    b.spot('inside', 1.35, 1.35, 0, -1)


# ---- in the streets

def stall(name, colour, crates):
    b = make(name, 2, 1)
    back = Side(0, 0, 2, 0.95, 'S')
    for x in (0.06, 1.94):
        for y, h in ((0.06, 1.60), (0.94, 1.32)):
            b.box(x - 0.03, y - 0.03, 0, x + 0.03, y + 0.03, h, 'beam', 'SNEW', grain=True)
    n = math.sqrt(1.2 * 1.2 + 0.34 * 0.34)
    down = (0, 1.2 / n, -0.34 / n)
    b.rect((-0.06, -0.06, 1.64), (1, 0, 0), down, 2.12, n, 'cloth_' + colour)
    b.rect((2.06, -0.06, 1.63), (-1, 0, 0), down, 2.12, n, 'cloth_' + colour)
    # High enough that whoever keeps it is seen between its edge and the crates.
    for x, w in ((-0.06, 1.0), (0.94, 1.0), (1.94, 0.12)):
        b.pic((x, 1.14, 1.30), (1, 0, 0), (0, 0, -1), w, 0.28, 'edge_' + colour, crop=(0, 0.08, w, 0.36), double=True)
    # The board, its front, and what is on it: crates tipped towards whoever comes.
    b.box(0.04, 0.46, 0, 1.96, 0.94, 0.34, 'boards', 'SNEW')
    b.box(0.0, 0.42, 0.34, 2.0, 0.98, 0.38, 'beam', 'SNEWTB', top='boards', grain=True)
    b.solid(0.0, 0.42, 2.0, 0.98, 0, 0.40)
    for k, tex in enumerate(crates):
        x = 0.08 + k * 0.63
        c, s = math.cos(0.45), math.sin(0.45)
        b.box(x, 0.50, 0.38, x + 0.58, 0.94, 0.44, 'boards', 'SEW')
        b.pic((x, 0.50, 0.62), (1, 0, 0), (0, c, -s), 0.58, 0.47, tex, crop=(0, 0, 1, 0.8))
        b.face((x, 0.50, 0.62), (0, 1, 0), (0, 0, -1), [(0, 0), (0.42, 0.20), (0, 0.24)], 'boards')
        b.face((x + 0.58, 0.92, 0.62), (0, -1, 0), (0, 0, -1), [(0.42, 0), (0, 0.20), (0.42, 0.24)], 'boards')
    b.box(0.1, 0.02, 0, 0.6, 0.34, 0.26, 'boards', 'SNEWT', top=crates[-1])
    b.lantern(Side(0, 0, 2, 0.94, 'S'), 1.0, 1.20, 0.0, light=False)
    b.light(1.0, 1.1, 1.1, (0.55, 0.38, 0.22), 2.6)
    b.spot('keeper', 1.2, 0.18, 0, 1)
    b.spot('buyer', 0.7, 1.42, 0, -1)
    b.spot('buyer', 1.5, 1.45, 0, -1)


def well():
    b = make('well', 1, 1)
    b.round(0.5, 0.5, 0, 0.36, 0.44, 0.42, 'footing', None, 8)
    b.round(0.5, 0.5, 0.02, 0.36, 0.30, 0.30, 'footing', None, 8, MID, inside=True)
    for k in range(8):   # its rim
        a0, a1 = 2 * math.pi * k / 8 + math.pi / 8, 2 * math.pi * (k + 1) / 8 + math.pi / 8
        p = lambda r, a, h: (0.5 + r * math.cos(a), 0.5 + r * math.sin(a), h)
        b.quad(p(0.46, a1, 0.40), p(0.46, a1, 0.32), p(0.46, a0, 0.32), p(0.46, a0, 0.40), 'hall_stone', (0.1, 0.03, 0.4, 0.12))
        b.quad(p(0.28, a1, 0.40), p(0.46, a1, 0.40), p(0.46, a0, 0.40), p(0.28, a0, 0.40), 'hall_stone', (0.05, 0.03, 0.35, 0.22))
        b.quad(p(0.28, a0, 0.40), p(0.28, a0, 0.32), p(0.28, a1, 0.32), p(0.28, a1, 0.40), 'hall_stone', (0.1, 0.03, 0.3, 0.12))
    b.round(0.5, 0.5, 0.10, 0.12, 0.29, 0.29, 'iron', 'shutter_blue', 8, DARK)
    b.solid(0.06, 0.06, 0.94, 0.94, 0, 0.5)
    for x in (0.02, 0.98):
        b.box(x - 0.04, 0.46, 0, x + 0.04, 0.54, 1.12, 'beam', 'SNEW', grain=True)
    b.box(0.02, 0.47, 0.80, 0.98, 0.53, 0.86, 'beam', 'SNTB', grain=True)
    b.round(0.62, 0.5, 0.40, 0.55, 0.06, 0.075, 'boards', 'iron', 7)
    b.box(0.615, 0.495, 0.55, 0.625, 0.505, 0.80, 'linen', 'SNEW')
    b.gable_roof(-0.06, 0.12, 1.06, 0.88, 1.10, 0.85, 'x', 'tiles_red', over=0.16, gover=0.10, thick=0.06, gable='boards', rafters=False)


def lamppost():
    b = make('lamppost', 1, 1)
    b.box(0.41, 0.41, 0, 0.59, 0.59, 0.14, 'footing', 'SNEWT')
    b.box(0.46, 0.46, 0.14, 0.54, 0.54, 1.45, 'beam', 'SNEW', grain=True)
    b.box(0.46, 0.46, 1.38, 0.54, 0.86, 1.44, 'beam', 'SNEWTB', grain=True)
    b.bar_free((0.5, 0.52, 1.20), (0.5, 0.72, 1.40), 0.035, 'beam')
    b.box(0.495, 0.755, 1.28, 0.505, 0.765, 1.38, 'iron', 'SNEW')
    b.box(0.435, 0.695, 1.08, 0.565, 0.825, 1.24, 'lamp', 'SNEW', level=GLOW)
    b.box(0.415, 0.675, 1.24, 0.585, 0.845, 1.28, 'iron', 'SNEWTB')
    b.box(0.425, 0.685, 1.05, 0.575, 0.835, 1.08, 'iron', 'SNEWTB')
    b.light(0.5, 0.76, 1.12, (1.0, 0.68, 0.38), 4.6)
    b.solid(0.42, 0.42, 0.58, 0.58, 0, 1.4)


def notice_board():
    """The town's notices: boards between two posts under a small roof of their own. The papers are the mod's (OverworldBoard)."""
    b = make('notices', 3, 1)
    for x in (0.42, 2.58):
        b.box(x - 0.05, 0.42, 0, x + 0.05, 0.52, 1.22, 'beam', 'SNEW', grain=True)
        b.box(x - 0.09, 0.38, 0, x + 0.09, 0.56, 0.12, 'footing', 'SNEWT')
    b.box(0.47, 0.44, 0.28, 2.53, 0.50, 1.00, 'plaster_warm', 'SN')
    for h in (0.26, 0.98):
        b.box(0.40, 0.41, h, 2.60, 0.53, h + 0.07, 'beam', 'SNEWTB', grain=True)
    for x in (1.2, 1.8):
        b.box(x - 0.02, 0.50, 0.33, x + 0.02, 0.515, 0.98, 'beam', 'SEW', grain=True)
    b.solid(0.36, 0.38, 2.64, 0.56, 0, 1.2)
    b.gable_roof(0.35, 0.33, 2.65, 0.61, 1.16, 0.8, 'x', 'tiles_moss', over=0.16, gover=0.08, thick=0.06, gable='boards', rafters=False)
    b.lantern(Side(0, 0.42, 3, 0.52, 'S'), 0.42, 0.86, 0.0)


def gate():
    """An arch over the end of a street, tiled, the town's colours hung from it."""
    b = make('gate', 5, 1)
    for x in (0.55, 4.45):
        b.box(x - 0.30, 0.20, 0, x + 0.30, 0.80, 0.55, 'footing', 'SNEWT')
        b.box(x - 0.10, 0.40, 0.55, x + 0.10, 0.60, 2.05, 'beam', 'SNEW', grain=True)
        b.solid(x - 0.30, 0.20, x + 0.30, 0.80, 0, 2.0)
    side = Side(0, 0.42, 5, 0.58, 'S')
    b.box(0.25, 0.42, 1.92, 4.75, 0.58, 2.08, 'beam', 'SNEWTB', grain=True)
    for x, k in ((0.65, 1), (4.35, -1)):
        b.bar_free((x, 0.5, 1.45), (x + 0.45 * k, 0.5, 1.94), 0.09, 'beam')
    b.gable_roof(0.25, 0.25, 4.75, 0.75, 2.08, 0.9, 'x', 'tiles_red', over=0.22, gover=0.12, thick=0.08, gable='boards', rafters=False)
    for x in (1.0, 2.0, 3.0):
        b.pic((x, 0.60, 1.93), (1, 0, 0), (0, 0, -1), 1.0, 0.36, 'pennants', crop=(0, 0, 1, 0.36), double=True)
    for n in 'SN':
        b.lantern(Side(0, 0.4, 5, 0.6, n), 0.55, 1.30, 0.0)


def pennants(name, n):
    """A string of flags n squares long, hanging a little; its ends at 2.2 up."""
    b = make(name, n, 1)
    sag = lambda x: 2.15 - 0.42 * (1 - (2.0 * x / n - 1) ** 2)
    for k in range(n * 2):
        x0, x1 = k / 2.0, (k + 1) / 2.0
        u = (k % 2) / 2.0
        b.quad((x0, 0.5, sag(x0)), (x0, 0.5, sag(x0) - 0.36), (x1, 0.5, sag(x1) - 0.36), (x1, 0.5, sag(x1)), 'pennants', (u, 0, u + 0.5, 0.36), RAW, True)


def small():
    """Benches, carts, fences, beds of flowers, what stands about a town."""
    b = make('bench', 1, 1)
    b.bench(0.5, 0.45, 'x', 0.95, 0.21)
    b.box(0.05, 0.31, 0.26, 0.95, 0.345, 0.44, 'boards', 'SNEWTB', grain=True)
    for x in (0.12, 0.88):
        b.box(x - 0.025, 0.30, 0, x + 0.025, 0.34, 0.44, 'beam', 'SNEWT', grain=True)
    b.spot('seat', 0.5, 0.50, 0, 1)

    b = make('table_set', 2, 1)
    b.table(1.0, 0.5, 0.95, 0.5)
    b.bench(1.0, 0.08, 'x', 0.9)
    b.bench(1.0, 0.92, 'x', 0.9)
    b.round(0.82, 0.45, 0.34, 0.42, 0.035, 0.035, 'boards', 'linen', 6)
    b.round(1.25, 0.55, 0.34, 0.42, 0.035, 0.035, 'boards', 'linen', 6)
    b.box(0.95, 0.40, 0.34, 1.12, 0.54, 0.36, 'linen', 'SNEWT')
    b.box(0.98, 0.43, 0.36, 1.09, 0.51, 0.41, 'loaves', 'SNEWT')
    b.spot('seat', 0.8, 0.02, 0, 1)

    b = make('cart', 2, 1)   # a hand cart full of hay
    b.box(0.35, 0.12, 0.30, 1.55, 0.88, 0.36, 'boards', 'SNEWTB', grain=True)
    for y0, y1 in ((0.10, 0.14), (0.86, 0.90)):
        b.box(0.33, y0, 0.34, 1.57, y1, 0.56, 'boards', 'SNEWT')
    b.box(0.33, 0.12, 0.34, 0.37, 0.88, 0.56, 'boards', 'SNEWT')
    b.box(0.38, 0.15, 0.36, 1.52, 0.85, 0.66, 'hay', 'SNEWT')
    b.box(0.55, 0.28, 0.66, 1.30, 0.72, 0.80, 'hay', 'SNEWT')
    for y in (0.14, 0.86):
        b.bar_free((1.5, y, 0.32), (2.05, y, 0.06), 0.05, 'beam')
    for y in (0.05, 0.95):   # its wheels
        for k in range(8):
            a0, a1 = math.pi / 4 * k, math.pi / 4 * (k + 1)
            p, q = (0.85 + 0.27 * math.cos(a0), y, 0.28 + 0.27 * math.sin(a0)), (0.85 + 0.27 * math.cos(a1), y, 0.28 + 0.27 * math.sin(a1))
            b.bar_free(p, q, 0.05, 'beam')
            if k < 4:
                b.bar_free(p, (0.85 - 0.27 * math.cos(a0), y, 0.28 - 0.27 * math.sin(a0)), 0.03, 'boards')
    b.solid(0.33, 0.05, 1.57, 0.95, 0, 0.8)

    b = make('woodpile', 2, 1)
    b.box(0.10, 0.30, 0, 1.90, 0.75, 0.55, 'beam', 'EWT', grain=True)
    b.rect((0.10, 0.75, 0.55), (1, 0, 0), (0, 0, -1), 1.80, 0.55, 'log_ends')
    b.rect((1.90, 0.30, 0.55), (-1, 0, 0), (0, 0, -1), 1.80, 0.55, 'log_ends')
    for x in (0.06, 1.94):
        b.box(x - 0.03, 0.49, 0, x + 0.03, 0.55, 0.72, 'beam', 'SNEWT', grain=True)
    b.solid(0.08, 0.30, 1.92, 0.75, 0, 0.55)

    b = make('hay', 1, 1)
    b.box(0.08, 0.18, 0, 0.92, 0.82, 0.44, 'hay', 'SNEWT', solid=True)
    for x in (0.30, 0.70):
        b.box(x - 0.012, 0.172, 0, x + 0.012, 0.828, 0.448, 'beam', 'SNT')

    b = make('barrel', 1, 1)
    b.round(0.5, 0.5, 0, 0.21, 0.15, 0.19, 'boards', None, 8)
    b.round(0.5, 0.5, 0.21, 0.42, 0.19, 0.15, 'boards', 'boards', 8)
    for h in (0.08, 0.32):
        b.round(0.5, 0.5, h, h + 0.03, 0.182, 0.182, 'iron', None, 8)
    b.solid(0.32, 0.32, 0.68, 0.68, 0, 0.42)

    b = make('crates', 1, 1)
    b.box(0.10, 0.20, 0, 0.55, 0.65, 0.42, 'boards', 'SNEW', top='turnips', solid=True)
    b.box(0.60, 0.30, 0, 0.95, 0.65, 0.32, 'boards', 'SNEW', top='apples', solid=True)
    b.box(0.35, 0.70, 0, 0.75, 0.98, 0.26, 'boards', 'SNEW', top='loaves', solid=True)

    b = make('trough', 2, 1)
    b.box(0.20, 0.30, 0, 1.80, 0.70, 0.30, 'footing', 'SNEW', top=None, solid=True)
    b.rect((0.20, 0.30, 0.26), (1, 0, 0), (0, 1, 0), 1.6, 0.4, 'shutter_blue')
    for x0, y0, x1, y1 in ((0.20, 0.30, 1.80, 0.36), (0.20, 0.64, 1.80, 0.70), (0.20, 0.36, 0.26, 0.64), (1.74, 0.36, 1.80, 0.64)):
        b.box(x0, y0, 0.24, x1, y1, 0.31, 'footing', 'SNEWT')

    b = make('washing', 3, 1)   # a line of washing between two posts
    for x in (0.10, 2.90):
        b.box(x - 0.04, 0.46, 0, x + 0.04, 0.54, 1.15, 'beam', 'SNEWT', grain=True, solid=True)
        b.box(x - 0.03, 0.30, 1.05, x + 0.03, 0.70, 1.10, 'beam', 'SNEWTB', grain=True)
    for x, y in ((0.12, 0.5), (1.02, 0.5), (1.92, 0.5)):
        b.pic((x, y, 1.18), (1, 0, 0), (0, 0, -1), 0.92, 0.80, 'wash', crop=(0, 0, 1, 0.85), double=True)

    b = make('fence', 1, 1)   # a square of fence, along the square's middle
    for h in (0.16, 0.34):
        b.box(0.0, 0.48, h, 1.0, 0.52, h + 0.06, 'boards', 'SNEWTB', grain=True)
    for x in (0.0, 0.5):
        b.box(x - 0.035, 0.46, 0, x + 0.035, 0.54, 0.48, 'beam', 'SNEWT', grain=True)
    b.solid(-0.03, 0.44, 1.03, 0.56, 0, 0.9)

    b = make('hedge', 1, 1)
    b.box(0.0, 0.34, 0, 1.0, 0.66, 0.36, 'tiles_moss', 'SNEWT')

    b = make('coop', 2, 1)   # the hens' house
    for x in (0.20, 1.70):
        for y in (0.15, 0.85):
            b.box(x - 0.03, y - 0.03, 0, x + 0.03, y + 0.03, 0.16, 'beam', 'SNEW')
    b.box(0.15, 0.10, 0.14, 1.75, 0.90, 0.62, 'barn', 'SNEWB')
    side = Side(0.15, 0.10, 1.75, 0.90, 'S')
    b.pic(side.at(0.30, 0.50, 0.012), side.right, (0, 0, -1), 0.30, 0.34, 'iron')
    b.bar_free((0.60, 0.92, 0.18), (0.60, 1.35, 0.02), 0.16, 'boards')
    b.gable_roof(0.15, 0.10, 1.75, 0.90, 0.62, 0.8, 'x', 'thatch', over=0.14, gover=0.10, thick=0.09, gable='barn', rafters=False)
    b.solid(0.15, 0.10, 1.75, 0.90, 0, 1.0)

    b = make('flowerbed', 2, 1)
    b.box(0.05, 0.20, 0, 1.95, 0.80, 0.10, 'footing', 'SNEW')
    b.rect((0.05, 0.20, 0.10), (1, 0, 0), (0, 1, 0), 1.9, 0.6, 'roof_under')
    for k in range(4):
        b.cross(0.30 + k * 0.47, 0.5, 0.62, 0.46, 'flowers', 0.08, (0, 0.30, 1, 1), 0.3 * k)

    b = make('sunflowers', 1, 1)
    b.cross(0.3, 0.45, 0.75, 0.95, 'sunflower')
    b.cross(0.75, 0.6, 0.70, 0.85, 'sunflower', turn=0.4)

    b = make('wheat', 1, 1)
    for y in (0.17, 0.5, 0.83):
        b.pic((0, y, 0.66), (1, 0, 0), (0, 0, -1), 1.0, 0.66, 'wheat', crop=(0, 0.12, 1, 1), double=True)
    for x in (0.25, 0.75):
        b.pic((x, 0, 0.62), (0, 1, 0), (0, 0, -1), 1.0, 0.62, 'wheat', crop=(0, 0.12, 1, 1), double=True)

    b = make('cabbages', 1, 1)
    for x in (0.27, 0.77):
        for y in (0.25, 0.75):
            b.cross(x, y, 0.40, 0.28, 'cabbage', 0.0, (0.02, 0.58, 0.5, 0.98), x + y)

    b = make('scarecrow', 1, 1)
    b.cross(0.5, 0.5, 1.0, 1.05, 'scarecrow')
    b.solid(0.44, 0.44, 0.56, 0.56, 0, 1.0)

    b = make('ringbench', 2, 2)   # round the old tree
    for k in range(8):
        a0, a1 = 2 * math.pi * k / 8 + math.pi / 8, 2 * math.pi * (k + 1) / 8 + math.pi / 8
        p = lambda r, a, h: (1 + r * math.cos(a), 1 + r * math.sin(a), h)
        b.quad(p(0.55, a1, 0.21), p(0.80, a1, 0.21), p(0.80, a0, 0.21), p(0.55, a0, 0.21), 'boards', (0.02, 0, 0.23, 0.6))
        b.quad(p(0.80, a1, 0.21), p(0.80, a1, 0.16), p(0.80, a0, 0.16), p(0.80, a0, 0.21), 'beam', (0.1, 0, 0.15, 0.6))
        x, y, _ = p(0.68, a0, 0)
        b.box(x - 0.03, y - 0.03, 0, x + 0.03, y + 0.03, 0.17, 'beam', 'SNEW')
    b.solid(0.30, 0.30, 1.70, 1.70, 0, 0.21)
    b.spot('seat', 1.0, 1.72, 0, 1)
    b.spot('seat', 1.72, 1.0, 1, 0)

    b = make('strawbed', 1, 1)
    b.box(0.05, 0.05, 0, 0.95, 0.95, 0.05, 'hay', 'SNEWT')


def signpost():
    """A post with one board, its point to the east: where a trail leaves the road (OverworldTrail turns it the trail's way)."""
    b = make('signpost', 1, 1)
    b.box(0.38, 0.38, 0, 0.62, 0.62, 0.10, 'footing', 'SNEWT')
    b.box(0.455, 0.455, 0.10, 0.545, 0.545, 1.30, 'beam', 'SNEW', grain=True)
    b.box(0.43, 0.43, 1.30, 0.57, 0.57, 1.36, 'iron', 'SNEWTB')
    x0, x1, x2, h0, h1, y0, y1 = 0.30, 0.98, 1.16, 0.92, 1.18, 0.55, 0.60
    mid = (h0 + h1) / 2
    b.face((0, y1, h1), (1, 0, 0), (0, 0, -1), [(x0, 0), (x1, 0), (x2, h1 - mid), (x1, h1 - h0), (x0, h1 - h0)], 'boards')
    b.face((x2, y0, h1), (-1, 0, 0), (0, 0, -1), [(x2 - x0, 0), (x2 - x1, 0), (0, h1 - mid), (x2 - x1, h1 - h0), (x2 - x0, h1 - h0)], 'boards')
    b.box(x0, y0, h0, x1, y1, h1, 'beam', 'WTB', grain=True)
    b.quad((x1, y0, h1), (x1, y1, h1), (x2, y1, mid), (x2, y0, mid), 'beam', (0, 0, 0.3, 0.2), RAW, True)
    b.quad((x1, y0, h0), (x1, y1, h0), (x2, y1, mid), (x2, y0, mid), 'beam', (0, 0, 0.3, 0.2), RAW, True)
    # A white mark painted on both its faces, so it is seen from a way off.
    for y, r, o in ((y1 + 0.004, (1, 0, 0), x0 + 0.12), (y0 - 0.004, (-1, 0, 0), x1 - 0.06)):
        b.pic((o, y, mid + 0.035), r, (0, 0, -1), x1 - x0 - 0.18, 0.07, 'linen')


def mouths():
    """
    The ways in at the land's cave mouths (OverworldDoors): a frame across the back of the mouth's hall, three squares wide, with
    a hole a square wide and a square high in its middle for one of the game's doors, by what lies behind it; and the steps
    behind the door, going down into the dark.
    """
    def frame(name, post, wide, lintel, over, fill, out=0.62):
        b = make(name, 3, 1)
        for x0, x1 in ((1.0 - wide, 1.0), (2.0, 2.0 + wide)):
            b.box(x0, 0.30, -0.05, x1, out, 1.0, post, 'SNEW', grain=post == 'beam')
        b.box(1.0 - wide - over, 0.30, 1.0, 2.0 + wide + over, out + 0.03, 1.0 + lintel, post, 'SNEWTB', grain=post == 'beam')
        b.box(0.0, 0.40, 1.0 + lintel, 3.0, 0.54, 2.4, fill, 'S')
        b.box(1.0, 0.36, -0.05, 2.0, 0.66, 0.02, 'footing', 'SNT')
        return b

    b = frame('mouth_cellar', 'beam', 0.14, 0.15, 0.08, 'boards')            # a cellar's timbers
    b = frame('mouth_maze', 'chimney', 0.24, 0.22, 0.10, 'footing', 0.64)    # rough stones round a barred door
    b = frame('mouth_mine', 'beam', 0.20, 0.22, 0.24, 'barn', 0.66)          # a shaft's head: heavy timbers, braced
    for x, k in ((1.0 - 0.10, -1), (2.0 + 0.10, 1)):
        b.bar_free((x + 0.55 * k, 0.60, 0.0), (x, 0.60, 0.98), 0.11, 'beam')
    b = frame('mouth_halls', 'hall_stone', 0.34, 0.30, 0.10, 'hall_stone', 0.68)   # dressed stone, a keystone over it
    b.box(1.36, 0.30, 0.98, 1.64, 0.76, 1.38, 'footing', 'SEWTB')
    for x0, x1 in ((0.60, 1.0), (2.0, 2.40)):
        b.box(x0, 0.30, -0.05, x1, 0.74, 0.16, 'footing', 'SNEWT')

    # Two doors of ours beside the game's: hung by it, so made as its own are, from the hinge along, up from the ground, about
    # the middle of its thickness (a shape no squares across is written from its corner).
    for name, wood, dark in (('leaf_mine', 'barn', 'beam'), ('leaf_halls', 'beam', 'iron')):
        b = make(name, 0, 0)
        b.box(0.0, -0.045, 0.0, 1.0, 0.045, 1.0, wood, 'SNEWT')
        for y0, y1, n in ((0.045, 0.075, 'SEWTB'), (-0.075, -0.045, 'NEWTB')):
            for h in ((0.10, 0.76) if wood == 'barn' else (0.08, 0.46, 0.84)):
                b.box(0.0, y0, h, 1.0, y1, h + (0.12 if wood == 'barn' else 0.08), dark, n, grain=dark == 'beam')
            out = y1 + 0.002 if y1 > 0 else y0 - 0.002
            if wood == 'barn':     # a brace from corner to corner
                b.bar_free((0.06, (y0 + y1) / 2, 0.20), (0.94, (y0 + y1) / 2, 0.80), 0.09, 'beam')
            else:                  # studs along its bands
                for h in (0.12, 0.50, 0.88):
                    for x in (0.12, 0.31, 0.50, 0.69, 0.88):
                        b.pic((x - 0.02 if y1 > 0 else x + 0.02, out, h + 0.02), (1, 0, 0) if y1 > 0 else (-1, 0, 0), (0, 0, -1), 0.04, 0.04, 'gold')
            side = 1 if y1 > 0 else -1
            b.box(0.80, min(out, out + 0.05 * side), 0.56, 0.88, max(out, out + 0.05 * side), 0.70, 'gold' if wood != 'barn' else 'iron', 'SNEWTB')

    b = make('mouth_steps', 1, 1)
    n, drop = 4, 0.51    # as OverworldLand.entranceRocks slopes the ground under them
    for k in range(n):
        b.box(0.0, 1.0 - (k + 1.0) / n, -drop - 0.2, 1.0, 1.0 - k * 1.0 / n, 0.012 - drop * k / n, 'footing', 'SNT')
    # The dark they go down into: no wood or stone in it, or it looks like another door shut in the first.
    b.pic((0.0, -0.10, 2.0), (1, 0, 0), (0, 0, -1), 1.0, 2.8, 'iron', DARK, (0.4, 0.4, 0.6, 0.6))



def main(out):
    os.makedirs(out, exist_ok=True)
    for f in os.listdir(out):
        if f.endswith('.obj') or f == 'town.txt':
            os.remove(os.path.join(out, f))
    inn('inn', False)
    inn('inn_east', True)
    hall()
    potions()
    scrolls()
    weapons()
    armour()
    cottage('cottage_thatch', 'thatch', 'plaster', 'shutter_green', 'door_green', 'blanket_green')
    cottage('cottage_red', 'tiles_red', 'plaster_warm', 'shutter_blue', 'door', 'blanket_red')
    cottage('cottage_slate', 'tiles_slate', 'plaster', 'shutter_red', 'door', 'blanket_red')
    cottage('cottage_moss', 'tiles_moss', 'plaster_warm', 'shutter_red', 'door_green', 'blanket_green')
    barn()
    forge()
    stall('stall_food', 'red', ['apples', 'turnips', 'loaves'])
    stall('stall_bread', 'green', ['loaves', 'apples', 'loaves'])
    well()
    lamppost()
    notice_board()
    gate()
    pennants('pennants_9', 9)
    pennants('pennants_4', 4)
    small()
    signpost()
    mouths()
    total = 0
    with open(os.path.join(out, 'town.txt'), 'w', newline='\n') as f:
        f.write('# made by tools/town/buildings.py: what the mod must know of each shape (OverworldTown reads it)\n')
        for b in MADE:
            raw, day = b.write(out)
            total += raw + day
            print('%-16s %5d lit by the game, %5d as painted' % (b.name, raw, day))
            assert raw * 3 < 30000 and day * 3 < 30000, b.name + ' is too much for one of the game\'s meshes'
            f.write('building %s %d %d %d %d\n' % (b.name, b.w, b.d, 1 if raw else 0, 1 if day else 0))
            f.write(''.join(n + '\n' for n in b.notes))
    print('%d shapes, %d triangles' % (len(MADE), total))


if __name__ == '__main__':
    main(sys.argv[1])
