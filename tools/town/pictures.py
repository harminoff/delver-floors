"""Draws the town's own pictures (mod/DelverFloors/dfo_town.png and dfo_folk.png), every dot of them ours.

dfo_town.png: 8 by 8 pictures of 32 dots for the town's buildings and things (buildings.py), a picture to a square of the
map as the game's are; dfo_town_evening.png and dfo_town_night.png are the same in those skies' lights. dfo_folk.png:
the townsfolk, two rows each of 16 frames of 32 dots: eight towards the eye, away, to the left and to the right, made by
steps.py from the three pictures of each in folk_art.png (folk.py draws them first, and redraw.py has a model on this PC
redraw them in the manner of the game's people); then the beasts the same, by beasts.py, and three who only stand. The flames on the hearths are in
the spare frames of the first people. Run by tools\\make-town.ps1. Needs Pillow.
"""
import math
import os
import random
import sys

from PIL import Image

import beasts
import folk as people
import steps

T = 32


def rgb(h):
    h = h.lstrip('#')
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


class Pic:
    """One picture of 32 by 32 dots."""

    def __init__(self, seed=0):
        self.im = Image.new('RGBA', (T, T), (0, 0, 0, 0))
        self.p = self.im.load()
        self.r = random.Random(seed)

    def dot(self, x, y, c):
        if 0 <= x < T and 0 <= y < T and c is not None:
            self.p[x, y] = rgb(c) if isinstance(c, str) else c

    def box(self, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.dot(x, y, c)

    def speck(self, x0, y0, x1, y1, c, share):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                if self.r.random() < share:
                    self.dot(x, y, c)

    def line(self, x0, y0, x1, y1, c):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1):
            self.dot(int(round(x0 + (x1 - x0) * i / n)), int(round(y0 + (y1 - y0) * i / n)), c)

    def disc(self, cx, cy, rx, ry, c):
        for y in range(T):
            for x in range(T):
                if ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1.0:
                    self.dot(x, y, c)

    def art(self, x, y, rows, key):
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch in key:
                    self.dot(x + i, y + j, key[ch])


# ---- the town's things, each colour a run from dark to light

WOOD = ['#2e212d', '#5a2f33', '#84503f', '#a9603f', '#c8804f']
OAK = ['#2b1b1c', '#46291f', '#5f3a24', '#7a4c2b', '#8f5f36']           # the houses' frames
STONE = ['#2b2331', '#463c50', '#625769', '#7f7484', '#a59aa2']
PLASTER = ['#9d9a80', '#b9b698', '#c9c8ab', '#d3d3b8', '#dedec6']
STRAW = ['#4d3521', '#80602c', '#a98439', '#c9a548', '#e4c766']
RED = ['#3a1520', '#6d2630', '#96403c', '#b45a48', '#cd7657']
SLATE = ['#1f2438', '#323a56', '#46547a', '#5f729a', '#8394b4']
MOSS = ['#20302b', '#33493a', '#4a6547', '#688556', '#8fa568']
LEAF = ['#16302a', '#1f5633', '#33753a', '#5c9a3c', '#a2c24a']


def plaster(seed, low=False, high=False):
    p = Pic(seed)
    p.box(0, 0, 31, 31, PLASTER[2])
    for _ in range(26):
        x, y, w = p.r.randrange(32), p.r.randrange(32), p.r.randrange(2, 7)
        c = PLASTER[p.r.choice([1, 3, 3])]
        for i in range(w):
            p.dot((x + i) % 32, y, c)
    p.speck(0, 0, 31, 31, PLASTER[3], 0.10)
    p.speck(0, 0, 31, 31, PLASTER[1], 0.06)
    p.speck(0, 0, 31, 31, PLASTER[4], 0.03)
    if low:   # splashed and worn above the stones
        for x in range(32):
            h = 3 + int(2.5 * p.r.random()) + (2 if (x // 5) % 3 == 0 else 0)
            for y in range(32 - h, 32):
                p.dot(x, y, PLASTER[1] if y < 30 else PLASTER[0])
    if high:   # the shadow of the eaves
        for x in range(32):
            for y in range(0, 4 + p.r.randrange(2)):
                p.dot(x, y, PLASTER[0] if y < 3 else PLASTER[1])
    return p


def boards(seed, tone=WOOD, wide=8, upright=True):
    p = Pic(seed)
    for a in range(32):
        k, e = a // wide, a % wide
        base = random.Random(seed * 77 + k).choice([2, 3, 3])
        for b in range(32):
            c = tone[base]
            if e == 0:
                c = tone[0]
            elif e == 1:
                c = tone[min(4, base + 1)]
            elif e == wide - 1:
                c = tone[1]
            x, y = (a, b) if upright else (b, a)
            p.dot(x, y, c)
        if e not in (0, 1, wide - 1):   # the grain
            b = p.r.randrange(32)
            for _ in range(5):
                n = p.r.randrange(4, 12)
                b = (b + p.r.randrange(3, 9)) % 32
                c = tone[max(1, base - 1)] if p.r.random() < 0.6 else tone[min(4, base + 1)]
                for i in range(n):
                    x, y = (a, (b + i) % 32) if upright else ((b + i) % 32, a)
                    p.dot(x, y, c)
    for k in range(32 // wide):   # an end and its nails
        b = random.Random(seed * 31 + k).randrange(4, 28)
        for e in range(1, wide):
            x, y = (k * wide + e, b) if upright else (b, k * wide + e)
            p.dot(x, y, tone[0])
        for s in (-2, 2):
            x, y = (k * wide + wide // 2, b + s) if upright else (b + s, k * wide + wide // 2)
            p.dot(x, y, tone[0])
    return p


def beam(seed):
    """The frames' timber: drawn from in strips, so plain all over, its grain along the picture's height."""
    p = Pic(seed)
    for x in range(32):
        base = [2, 3, 2, 2, 3, 4, 3, 2][x % 8]
        for y in range(32):
            p.dot(x, y, OAK[base])
        for _ in range(3):
            y, n = p.r.randrange(32), p.r.randrange(3, 11)
            for i in range(n):
                p.dot(x, (y + i) % 32, OAK[max(1, base - 1)])
    p.speck(0, 0, 31, 31, OAK[1], 0.03)
    return p


def stones(seed, tone=STONE, rows=(0, 7, 13, 20, 26), wide=(7, 12)):
    p = Pic(seed)
    p.box(0, 0, 31, 31, tone[0])
    ends = list(rows[1:]) + [32]
    for y0, y1 in zip(rows, ends):
        x = -p.r.randrange(0, 6)
        while x < 32:
            w = p.r.randrange(*wide)
            base = p.r.choice([2, 2, 3, 1])
            for yy in range(y0, y1 - 1):
                for xx in range(x, x + w - 1):
                    if yy in (y0, y1 - 2) and xx in (x, x + w - 2):
                        continue
                    c = tone[base]
                    if yy == y0 or xx == x:
                        c = tone[min(4, base + 1)]
                    elif yy == y1 - 2 or xx == x + w - 2:
                        c = tone[max(1, base - 1)]
                    elif p.r.random() < 0.10:
                        c = tone[max(1, base - 1)]
                    p.dot(xx, yy, c)
            x += w
    return p


def shingles(seed, tone):
    """Four courses of tiles to a picture, each course laid half a tile along."""
    p = Pic(seed)
    for row in range(4):
        for x in range(32):
            along = x + (4 if row % 2 else 0)
            k, e = along % 32 // 8, along % 8
            r = random.Random(seed * 100 + row * 10 + k)
            base = r.choice([2, 2, 3, 3, 1, 2])
            low = r.choice([0, 0, 1])   # some hang a dot lower
            for j in range(8):
                c = tone[base]
                if j == 0:
                    c = tone[0]                       # the shadow of the course above
                elif j == 1:
                    c = tone[max(1, base - 1)]
                elif j == 6 + low:
                    c = tone[min(4, base + 1)]        # the lit lip
                elif j == 7:
                    c = tone[1]
                if e == 0:
                    c = tone[0]
                elif e == 1 and 1 < j < 7:
                    c = tone[min(4, base + 1)]
                elif 1 < j < 6 and p.r.random() < 0.08:
                    c = tone[max(1, base - 1)]
                p.dot(x, row * 8 + j, c)
    return p


def thatch(seed):
    p = Pic(seed)
    for x in range(32):
        base = p.r.choice([1, 2, 2, 3])
        y = 0
        while y < 32:
            n = p.r.randrange(5, 13)
            c = max(1, min(4, base + p.r.choice([-1, 0, 0, 1])))
            for i in range(n):
                p.dot(x, y + i, STRAW[c])
            if p.r.random() < 0.5:
                p.dot(x, y + n - 1, STRAW[0])
            y += n
    for y0 in (0, 16):   # two courses, each with its ragged edge and its shadow
        for x in range(32):
            d = p.r.randrange(3)
            p.dot(x, y0 + d, STRAW[0])
            p.dot(x, y0 + d + 1, STRAW[1])
            if p.r.random() < 0.5:
                p.dot(x, (y0 + d - 1) % 32, STRAW[4])
    return p


def door(seed, tone):
    p = boards(seed, tone, 7)
    for y in (6, 24):
        p.box(0, y, 31, y + 1, '#3a3440')
        p.box(0, y, 31, y, '#6f6878')
        for x in (3, 10, 17, 24, 30):
            p.dot(x, y, '#a59aa2')
    p.box(22, 15, 24, 18, '#2b2331')
    p.box(22, 14, 24, 14, '#d8a04a')
    p.dot(23, 16, '#e7c766')
    return p


def window(seed):
    """Leaded panes with a lamp behind them; drawn at their full light."""
    p = Pic(seed)
    for y in range(32):
        for x in range(32):
            d = ((x - 16) ** 2 + (y - 19) ** 2) ** 0.5 / 20.0
            p.dot(x, y, mix(rgb('#fff2a0'), rgb('#e2963a'), min(1.0, d)))
            if (x + y) % 8 == 0 or (x - y) % 8 == 0:
                p.dot(x, y, '#7a4a22')
    p.box(15, 0, 16, 31, '#4a2a1c')
    p.box(0, 0, 31, 0, '#4a2a1c')
    p.box(0, 31, 31, 31, '#4a2a1c')
    p.box(0, 0, 0, 31, '#4a2a1c')
    p.box(31, 0, 31, 31, '#4a2a1c')
    return p


def glass(seed):
    """The hall's window: coloured glass."""
    p = Pic(seed)
    colours = ['#d8483e', '#e7a53a', '#f7e27a', '#3f8fb0', '#5aa556', '#a34fb0']
    for y in range(32):
        for x in range(32):
            k = (x // 5 * 7 + y // 5 * 3 + (x // 5) * (y // 5)) % 6
            p.dot(x, y, '#2b2331' if x % 5 == 0 or y % 5 == 0 else colours[k])
    p.disc(15.5, 12, 8.5, 8.5, '#2b2331')
    p.disc(15.5, 12, 7.5, 7.5, '#f7e27a')
    p.disc(15.5, 12, 4.5, 4.5, '#e7a53a')
    p.disc(15.5, 12, 2.5, 2.5, '#fff6c0')
    return p


def stripes(seed, a, b, edge=False):
    """An awning's cloth, or its scalloped edge (the top 12 dots of the picture)."""
    p = Pic(seed)
    for x in range(32):
        c = rgb(a) if (x // 4) % 2 else rgb(b)
        for y in range(32):
            t = 0.25 if x % 4 == 3 else 0.0
            if edge:
                depth = 9 + (2 if x % 8 in (2, 3, 4, 5) else 1 if x % 8 in (1, 6) else 0)
                if y > depth:
                    continue
                t += 0.35 if y == depth else 0.12 if y < 2 else 0
            elif p.r.random() < 0.06:
                t += 0.10
            p.dot(x, y, mix(c, rgb('#2e1d2c'), t))
    return p


def sign(seed, rows):
    """A hanging board with something painted on it."""
    p = Pic(seed)
    p.box(2, 3, 29, 28, WOOD[0])
    p.box(3, 4, 28, 27, WOOD[3])
    p.box(4, 5, 27, 26, '#e0cfa2')
    p.speck(4, 5, 27, 26, '#cbb685', 0.18)
    p.box(4, 25, 27, 26, '#b59c6c')
    w = max(len(r) for r in rows)
    p.art(16 - w // 2, 16 - len(rows) // 2, rows, KEY)
    return p


SWORD = ["..........oo", ".........oso", "........osso", ".......osso.", "......osso..", ".g...osso...", ".gg.osso....", "..ggsso.....",
         "..oggo......", ".ohogg......", "oho..gg.....", "oo.........."]
SHIELD = ["oooooooooooo", "orrrrwwbbbbo", "orrrrwwbbbbo", "orrrrwwbbbbo", "owwwwwwwwwwo", "owwwwwwwwwwo", "obbbbwwrrrro", "obbbbwwrrrro",
          ".obbbwwrrro.", "..obbwwrro..", "...obwwro...", "....oooo...."]
FLASK = ["....oooo....", "....ohho....", ".....oo.....", "....owwo....", "....owwo....", "...owwwwo...", "..owppppwo..", ".owpppLppwo.",
         ".opppLLpppo.", ".oppppppppo.", "..oppppppo..", "...oooooo..."]
SCROLL = ["..oooooooo..", ".owwwwwwwwo.", ".ohhowwwwwwo", "..oowkkkkwwo", "...owwwwwwo.", "...owkkkkwo.", "...owwwwwwo.", "...owkkkwwo.",
          "..oowwwwwwo.", ".ohwwwwwwwo.", ".ohhwwwwwo..", "..oooooooo.."]
MUG = ["..wwww......", ".wwwwwwwo...", ".wwwwwwwo...", ".oaaaaaaoooo", ".oaALaaao..o", ".oaALaaao..o", ".oaALaaao..o", ".oaALaaao.oo",
       ".oaALaaaooo.", ".oaALaaao...", ".oaaaaaao...", "..oooooo...."]
BELL = [".....oo.....", "....oyyo....", "...oyLyyo...", "...oyLyyo...", "...oyLyyo...", "..oyyLyyyo..", "..oyLyyyyo..", "..oyLyyyyo..",
        ".oyyyyyyyyo.", ".oooooooooo.", ".....yy.....", ".....oo....."]
KEY = {'o': '#2e1d2c', 's': '#b9cad6', 'g': '#d8a04a', 'h': '#84503f', 'r': '#b83a3c', 'b': '#33558c', 'w': '#f0ead2', 'p': '#a03fb4',
       'L': '#f2d8ff', 'k': '#6d5a4a', 'a': '#c9862f', 'A': '#e4b04a', 'y': '#d8a04a'}


def hay(seed):
    p = Pic(seed)
    p.box(0, 0, 31, 31, STRAW[2])
    for _ in range(170):
        x, y, n = p.r.randrange(32), p.r.randrange(32), p.r.randrange(3, 8)
        dx, dy = p.r.choice([(1, 0), (1, 1), (1, -1), (0, 1), (2, 1)])
        c = STRAW[p.r.choice([0, 1, 1, 3, 3, 4])]
        for i in range(n):
            p.dot((x + dx * i) % 32, (y + dy * i) % 32, c)
    return p


def plant(seed, kind):
    """Flat pictures with nothing behind them, stood up crossed: what grows in the gardens."""
    p = Pic(seed)
    if kind == 'cabbage':
        for cx, s in ((8, 1), (23, -1)):
            p.disc(cx, 26, 7, 5.5, LEAF[0])
            p.disc(cx, 25, 6, 4.8, LEAF[2])
            p.disc(cx - s, 24, 4.2, 3.6, LEAF[3])
            p.disc(cx, 24, 2.4, 2.2, LEAF[4])
            for k in range(5):
                p.dot(cx - 5 + k * 2 + p.r.randrange(2), 27, LEAF[1])
    elif kind == 'wheat':
        for x in range(2, 31, 3):
            top, lean = p.r.randrange(5, 12), p.r.choice([-1, 0, 1])
            for y in range(top, 32):
                p.dot(x + (lean if y < top + 7 else 0), y, STRAW[1] if y > 22 else STRAW[2])
            for k in range(7):
                p.dot(x + lean - (k % 2), top + k, STRAW[4])
                p.dot(x + lean + 1 - (k % 2), top + k, STRAW[3])
    elif kind == 'flowers':
        for x, h, c in ((3, 14, '#d8483e'), (8, 18, '#f0ead2'), (13, 12, '#e7c03a'), (18, 17, '#c86ad0'), (23, 13, '#d8483e'), (28, 16, '#f0ead2')):
            for y in range(h + 2, 32):
                p.dot(x, y, LEAF[2])
            p.box(x - 2, 25, x - 1, 26, LEAF[3])
            p.box(x + 1, 28, x + 2, 28, LEAF[3])
            p.box(x - 1, h - 1, x + 1, h + 1, c)
            for a, b in ((-2, 0), (2, 0), (0, -2), (0, 2)):
                p.dot(x + a, h + b, c)
            p.dot(x, h, '#e7a53a' if c != '#e7c03a' else '#84503f')
        for x in range(32):
            for y in range(28 + p.r.randrange(3), 32):
                p.dot(x, y, LEAF[p.r.choice([1, 2])])
    elif kind == 'sunflower':
        for x, h in ((9, 9), (22, 7)):
            for y in range(h, 32):
                p.dot(x, y, LEAF[2])
                p.dot(x + 1, y, LEAF[1])
            for y in (h + 10, h + 16):
                p.box(x - 4, y, x - 1, y + 1, LEAF[3])
                p.box(x + 2, y + 2, x + 5, y + 3, LEAF[2])
            p.disc(x + 0.5, h, 5.6, 5.6, '#c9862f')
            p.disc(x + 0.5, h, 4.8, 4.8, '#f2c53a')
            p.disc(x + 0.5, h, 2.6, 2.6, '#5a2f33')
    elif kind == 'ivy':
        for _ in range(20):
            x, y = p.r.randrange(32), 31
            while y > 0:
                p.dot(x, y, LEAF[1])
                if p.r.random() < 0.75:
                    s = p.r.choice([-1, 1])
                    p.box(min(x, x + s), y - 1, max(x, x + s), y, LEAF[p.r.choice([2, 2, 3])])
                    p.dot(x + s, y - 1, LEAF[3 if p.r.random() < 0.7 else 4])
                x += p.r.choice([-1, 0, 0, 1])
                y -= 1
                if p.r.random() < 0.035:
                    break
    return p


def goods(seed, colours, dark):
    """A crate of round things (apples, turnips, loaves), looked down into."""
    p = Pic(seed)
    p.box(0, 0, 31, 31, dark)
    for y in range(3, 32, 6):
        for x in range(2 + (y // 6 % 2) * 3, 34, 6):
            c = p.r.choice(colours)
            p.disc(x + p.r.random(), y + p.r.random(), 3.2, 3.2, mix(rgb(c), rgb('#1b1018'), 0.35))
            p.disc(x + 0.2, y - 0.2, 2.5, 2.5, c)
            p.dot(x - 1, y - 1, mix(rgb(c), rgb('#ffffff'), 0.45))
    p.box(0, 0, 31, 1, WOOD[3])
    p.box(0, 30, 31, 31, WOOD[2])
    p.box(0, 0, 1, 31, WOOD[2])
    p.box(30, 0, 31, 31, WOOD[2])
    return p


def shelf(seed, kind):
    """Three shelves of a trade's wares, for a wall."""
    p = Pic(seed)
    p.box(0, 0, 31, 31, WOOD[1])
    p.speck(0, 0, 31, 31, WOOD[0], 0.25)
    for y in (10, 21, 31):
        p.box(0, y - 1, 31, y - 1, WOOD[4])
        p.box(0, y, 31, y, WOOD[2])
    for y in (9, 20, 30):
        x = 1
        while x < 29:
            if kind == 'flasks':
                c = p.r.choice(['#d8483e', '#3f8fb0', '#5aa556', '#a03fb4', '#e7c03a', '#e07a30'])
                p.box(x + 1, y - 7, x + 2, y - 5, '#c4d2d0')
                p.box(x, y - 4, x + 3, y - 1, c)
                p.dot(x + 1, y - 3, '#ffffff')
                p.box(x + 1, y - 8, x + 2, y - 8, '#84503f')
                x += 5
            elif kind == 'books':
                w, h = p.r.choice([2, 2, 3]), p.r.randrange(5, 9)
                c = p.r.choice(['#8b292a', '#33558c', '#3f6e3c', '#b8862f', '#6b3f7a', '#d8c79a'])
                p.box(x, y - h, x + w - 1, y - 1, c)
                p.box(x + w - 1, y - h, x + w - 1, y - 1, mix(rgb(c), rgb('#1b1018'), 0.45))
                p.dot(x, y - h + 2, '#e7c766')
                x += w + (1 if p.r.random() < 0.15 else 0)
            else:   # loaves, jugs and cheeses
                k = p.r.randrange(3)
                if k == 0:
                    p.box(x, y - 4, x + 5, y - 1, '#b9743a')
                    p.box(x + 1, y - 5, x + 4, y - 5, '#d99a52')
                    p.dot(x + 1, y - 3, '#e4b98a')
                    p.dot(x + 3, y - 3, '#e4b98a')
                    x += 7
                elif k == 1:
                    p.box(x, y - 5, x + 3, y - 1, '#7f6a8c')
                    p.box(x + 1, y - 7, x + 2, y - 6, '#625769')
                    p.dot(x, y - 4, '#a59aa2')
                    x += 5
                else:
                    p.box(x, y - 4, x + 4, y - 1, '#e7c03a')
                    p.box(x, y - 4, x + 4, y - 4, '#f7e27a')
                    p.dot(x + 2, y - 2, '#a97a24')
                    x += 6
    return p


def rack(seed, kind):
    """Arms or armour hung on a wall of boards (nothing drawn behind them)."""
    p = Pic(seed)
    if kind == 'arms':
        p.box(0, 14, 31, 15, WOOD[1])
        p.box(0, 14, 31, 14, WOOD[3])
        for k, x in enumerate((4, 12, 20, 27)):
            if k % 2 == 0:   # a sword
                p.box(x - 1, 4, x + 1, 20, '#2b2331')
                p.box(x, 3, x, 20, '#b9cad6')
                p.box(x - 1, 5, x - 1, 19, '#7f93a4')
                p.box(x - 3, 21, x + 3, 21, '#d8a04a')
                p.box(x, 22, x, 26, '#84503f')
                p.dot(x, 27, '#d8a04a')
            else:            # an axe
                p.disc(x - 0.5, 8, 4, 4.4, '#2b2331')
                p.disc(x - 0.5, 8, 3.2, 3.6, '#8a9aa8')
                p.box(x - 4, 6, x - 3, 10, '#d6e2ea')
                p.box(x, 3, x, 28, '#84503f')
                p.box(x + 1, 3, x + 1, 28, '#46291f')
    else:
        for cx, c, d in ((8, '#8a9aa8', '#56616e'), (23, '#a9603f', '#6d3a2c')):
            p.disc(cx, 6, 4, 4.4, '#2b2331')
            p.disc(cx, 6, 3.2, 3.6, c)
            p.box(cx - 2, 6, cx + 2, 6, '#2b2331')
            p.box(cx - 7, 12, cx + 6, 24, '#2b2331')
            p.box(cx - 6, 12, cx + 5, 23, c)
            p.box(cx + 2, 13, cx + 5, 23, d)
            p.box(cx - 2, 12, cx + 1, 13, '#2b2331')
            p.box(cx - 6, 19, cx + 5, 19, d)
            p.dot(cx, 16, '#e7c766')
            p.box(cx - 4, 25, cx - 2, 29, d)
            p.box(cx + 1, 25, cx + 3, 29, d)
    return p


def wash(seed):
    """Shirts and a sheet on a line."""
    p = Pic(seed)
    p.box(0, 3, 31, 3, '#c9b48a')
    for x, w, h, c in ((1, 9, 13, '#dfe3dc'), (12, 7, 10, '#b84a48'), (21, 10, 15, '#6f93b8')):
        d = mix(rgb(c), rgb('#1b1018'), 0.25)
        p.box(x + 1, 4, x + w - 2, 3 + h, c)
        p.box(x, 4, x, 8, c)
        p.box(x + w - 1, 4, x + w - 1, 8, c)
        p.box(x + w // 2, 5, x + w // 2, 2 + h, d)
        p.box(x + 1, 3 + h, x + w - 2, 3 + h, d)
        p.dot(x + 1, 3, '#84503f')
        p.dot(x + w - 2, 3, '#84503f')
    return p


def pennants(seed):
    """A string of small flags; the string runs along the top."""
    p = Pic(seed)
    p.box(0, 1, 31, 1, '#5a4636')
    for k, c in enumerate(['#d8483e', '#e7c03a', '#3f8fb0', '#5aa556']):
        for j in range(9):
            w = 3 - j // 3
            for i in range(-w, w + 1):
                p.dot(k * 8 + 4 + i, 2 + j, c if i < w else mix(rgb(c), rgb('#1b1018'), 0.35))
    return p


def rug(seed, a, b, c):
    p = Pic(seed)
    for y in range(32):
        for x in range(32):
            e = min(x, y, 31 - x, 31 - y)
            d = abs(x - 15.5) + abs(y - 15.5)
            p.dot(x, y, a if e < 1 else b if e < 3 else c if e < 4 else a if d < 5 else b if d < 8 else c if d < 9 else a)
    p.speck(0, 0, 31, 31, '#2e1d2c', 0.05)
    return p


def lamp(seed):
    """A lantern's glass and its iron; drawn at its full light."""
    p = Pic(seed)
    for y in range(32):
        for x in range(32):
            d = ((x - 15.5) ** 2 + (y - 17) ** 2) ** 0.5 / 18
            p.dot(x, y, mix(rgb('#fffbd0'), rgb('#f0902c'), min(1, d)))
    for x in (0, 1, 2, 15, 16, 29, 30, 31):
        p.box(x, 0, x, 31, '#2b2331')
    p.box(0, 0, 31, 4, '#2b2331')
    p.box(0, 27, 31, 31, '#2b2331')
    return p


def coals(seed):
    p = Pic(seed)
    p.box(0, 0, 31, 31, '#2b1320')
    for _ in range(60):
        x, y = p.r.randrange(32), p.r.randrange(32)
        p.disc(x, y, 2.2, 1.9, p.r.choice(['#7a1f1c', '#c8421e', '#f08a24', '#ffd24a', '#3a1a24']))
    p.speck(0, 0, 31, 31, '#fff2a0', 0.04)
    return p


def plain(seed, c, light, dark, share=0.3):
    p = Pic(seed)
    p.box(0, 0, 31, 31, c)
    p.speck(0, 0, 31, 31, light, share)
    p.speck(0, 0, 31, 31, dark, share / 2)
    return p


def linen(seed, c):
    p = Pic(seed)
    for y in range(32):
        for x in range(32):
            t = 0.30 if y in (6, 7) else 0.18 if (x + y // 3) % 11 == 0 else 0.0
            p.dot(x, y, mix(rgb(c), rgb('#1b1018'), t))
    p.speck(0, 0, 31, 31, mix(rgb(c), rgb('#ffffff'), 0.2), 0.08)
    return p


def scarecrow(seed):
    p = Pic(seed)
    p.box(15, 4, 16, 31, WOOD[1])
    p.box(3, 13, 28, 14, WOOD[2])
    p.box(6, 12, 25, 16, '#7a4a3a')
    p.box(10, 12, 21, 24, '#8f5a40')
    p.box(18, 13, 21, 24, '#6d3a2c')
    p.box(11, 18, 14, 21, '#b84a48')
    for x in (3, 4, 5, 26, 27, 28):
        p.box(x, 12 + p.r.randrange(3), x, 17 + p.r.randrange(3), STRAW[3])
    for x in range(10, 22):
        p.box(x, 24, x, 26 + p.r.randrange(3), STRAW[p.r.choice([2, 3])])
    p.disc(15.5, 8, 4.6, 4.2, '#2e1d2c')
    p.disc(15.5, 8, 3.8, 3.4, '#d8b26a')
    p.dot(14, 8, '#2e1d2c')
    p.dot(17, 8, '#2e1d2c')
    p.box(14, 10, 17, 10, '#84503f')
    p.box(8, 4, 23, 5, STRAW[1])
    p.box(11, 0, 20, 4, STRAW[3])
    p.box(11, 3, 20, 3, '#8b292a')
    return p


def log_ends(seed):
    p = Pic(seed)
    p.box(0, 0, 31, 31, '#2b1b1c')
    for y in range(4, 34, 8):
        for x in range(4 + (y // 8 % 2) * 4, 36, 8):
            p.disc(x, y, 3.9, 3.9, WOOD[1])
            p.disc(x, y, 3.1, 3.1, '#c89a62')
            p.disc(x, y, 2.0, 2.0, '#a9753f')
            p.disc(x, y, 1.1, 1.1, '#d9b27a')
    return p


def warm(p):
    """A house washed with ochre in place of white."""
    for y in range(T):
        for x in range(T):
            c = p.p[x, y]
            p.p[x, y] = (min(255, int(c[0] * 1.02)), int(c[1] * 0.86), int(c[2] * 0.70), 255)
    return p


BLUE_BOARDS = ['#1c2438', '#2c3c5c', '#3c5480', '#5070a0', '#6f8fbc']
RED_BOARDS = ['#2a1018', '#5a1f28', '#7d2f34', '#9c4440', '#b86050']
GREEN_BOARDS = ['#16241f', '#23483a', '#2f6148', '#3f7a56', '#5a9468']
BARN = ['#2a1620', '#52242a', '#74343a', '#8f4440', '#a95a4c']
UNDER = ['#1c1218', '#33201f', '#452b24', '#553629', '#66432f']
HALL = ['#38303c', '#5d5360', '#7f7480', '#9c929a', '#bdb4b6']

# In the order they lie in the picture, 8 to a row: buildings.py asks for them by name.
TOWN = [
    ('plaster', lambda n: plaster(n)), ('plaster_low', lambda n: plaster(n, low=True)), ('plaster_high', lambda n: plaster(n, high=True)),
    ('beam', beam), ('boards', lambda n: boards(n)), ('floor', lambda n: boards(n, WOOD, 8, False)), ('footing', lambda n: stones(n)),
    ('chimney', lambda n: stones(n, STONE, (0, 5, 11, 16, 21, 27), (5, 10))),
    ('tiles_red', lambda n: shingles(n, RED)), ('tiles_slate', lambda n: shingles(n, SLATE)), ('tiles_moss', lambda n: shingles(n, MOSS)), ('thatch', thatch),
    ('door', lambda n: door(n, WOOD)), ('door_green', lambda n: door(n, GREEN_BOARDS)), ('window', window), ('glass', glass),
    ('cloth_red', lambda n: stripes(n, '#b83a3c', '#e8dcc0')), ('edge_red', lambda n: stripes(n, '#b83a3c', '#e8dcc0', True)),
    ('cloth_blue', lambda n: stripes(n, '#3a62a0', '#e8dcc0')), ('edge_blue', lambda n: stripes(n, '#3a62a0', '#e8dcc0', True)),
    ('cloth_green', lambda n: stripes(n, '#4a8048', '#ecd98a')), ('edge_green', lambda n: stripes(n, '#4a8048', '#ecd98a', True)),
    ('pennants', pennants), ('wash', wash),
    ('sign_sword', lambda n: sign(n, SWORD)), ('sign_shield', lambda n: sign(n, SHIELD)), ('sign_flask', lambda n: sign(n, FLASK)),
    ('sign_scroll', lambda n: sign(n, SCROLL)), ('sign_mug', lambda n: sign(n, MUG)), ('sign_bell', lambda n: sign(n, BELL)),
    ('shutter_blue', lambda n: boards(n, BLUE_BOARDS, 6)), ('shutter_red', lambda n: boards(n, RED_BOARDS, 6)),
    ('hay', hay), ('cabbage', lambda n: plant(n, 'cabbage')), ('wheat', lambda n: plant(n, 'wheat')), ('flowers', lambda n: plant(n, 'flowers')),
    ('sunflower', lambda n: plant(n, 'sunflower')), ('ivy', lambda n: plant(n, 'ivy')), ('scarecrow', scarecrow), ('barn', lambda n: boards(n, BARN, 8)),
    ('apples', lambda n: goods(n, ['#c8382e', '#d8582e', '#b02a34', '#a8b83a'], '#3a1520')),
    ('turnips', lambda n: goods(n, ['#e4d8d0', '#c890b8', '#d8b0c8'], '#2c2030')),
    ('loaves', lambda n: goods(n, ['#c8843e', '#d99a52', '#b06c30'], '#4d2c1c')),
    ('shelf_flasks', lambda n: shelf(n, 'flasks')), ('shelf_books', lambda n: shelf(n, 'books')), ('shelf_food', lambda n: shelf(n, 'food')),
    ('rack_arms', lambda n: rack(n, 'arms')), ('rack_armour', lambda n: rack(n, 'armour')),
    ('rug_red', lambda n: rug(n, '#8b292a', '#d8a04a', '#5a1f28')), ('rug_blue', lambda n: rug(n, '#33558c', '#d8c79a', '#1f2f50')),
    ('lamp', lamp), ('coals', coals), ('iron', lambda n: plain(n, '#3a3440', '#4d4656', '#2b2331')), ('linen', lambda n: linen(n, '#dcd6c4')),
    ('blanket_red', lambda n: linen(n, '#9c4440')), ('blanket_green', lambda n: linen(n, '#4a7a56')),
    ('hall_stone', lambda n: stones(n, HALL, (0, 8, 16, 24), (9, 15))), ('shutter_green', lambda n: boards(n, GREEN_BOARDS, 6)),
    ('roof_under', lambda n: boards(n, UNDER, 8)), ('log_ends', log_ends), ('gold', lambda n: plain(n, '#d8a04a', '#f2cf6a', '#a06a28')),
    ('plaster_warm', lambda n: warm(plaster(n))), ('plaster_warm_low', lambda n: warm(plaster(n, low=True))), ('plaster_warm_high', lambda n: warm(plaster(n, high=True))),
]


# ---- the people and beasts


def flame(k, of=8):
    """A fire on a hearth, one of its frames: tongues that rise and fall, yellow at the heart."""
    p = Pic(0)
    a = 2 * math.pi * k / of
    for x in range(6, 26):
        off = (x - 15.5) / 10.0
        tall = 13.5 * (1 - off * off) * (0.72 + 0.20 * math.sin(a + x * 0.9) + 0.16 * math.sin(2 * a - x * 0.55))
        for y in range(int(round(tall))):
            t = y / max(1.0, tall)
            heart = (1 - t) * (1 - abs(off) * 0.9)
            c = '#fff3b0' if heart > 0.72 else '#ffd34a' if heart > 0.48 else '#ff9a2a' if heart > 0.24 else '#e2512a'
            p.dot(x, 31 - y, c)
    for j in range(2):   # sparks over it
        b = (k + j * 4) % of
        p.dot(12 + j * 7 + b % 3, 17 - b, '#ffb84a' if b < 4 else '#c8442a')
    return p.im


def flip(im):
    return im.transpose(Image.FLIP_LEFT_RIGHT)


# The light on open ground under the Adventure's two skies (OverworldStory.CALM and TURNED; the game adds the sky's nine
# times an eighth, and Overworld.build the rest).
SKIES = {'evening': (1.00, 0.93, 0.96), 'night': (0.80, 0.84, 1.10)}


def main(out):
    assert len(TOWN) == 64
    town = Image.new('RGBA', (8 * T, 8 * T), (0, 0, 0, 0))
    for i, (_, make) in enumerate(TOWN):
        town.paste(make(i + 1).im, ((i % 8) * T, (i // 8) * T))
    town.save(out + '/dfo_town.png')
    # The same sheet four times over for each of the land's skies: as painted, and as that sky lights a roof's sunny side,
    # its other side and the underneath of things (shapes.py says why these are painted and not lit by the game).
    for name, sky in SKIES.items():
        sheet = Image.new('RGBA', (16 * T, 16 * T), (0, 0, 0, 0))
        sheet.paste(town, (0, 0))
        for x, y, k in ((1, 0, 1.0), (0, 1, 0.78), (1, 1, 0.38)):
            r, g, b, a = town.split()
            lit = Image.merge('RGBA', [c.point(lambda v, m=m: min(255, int(v * m * k))) for c, m in zip((r, g, b), sky)] + [a])
            sheet.paste(lit, (x * 8 * T, y * 8 * T))
        sheet.save(out + '/dfo_town_%s.png' % name)
    folk = Image.new('RGBA', (16 * T, 2 * len(people.FOLK) * T), (0, 0, 0, 0))
    rows = []
    art = Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'folk_art.png')).convert('RGBA')
    for row, who in enumerate(people.FOLK):      # in the order OverworldFolk has them
        def kept(k):
            return art.crop((k * T, row * T, (k + 1) * T, (row + 1) * T))
        # Either way 32 of them, two rows: eight from the front, from behind, to the left and to the right.
        frames = beasts.frames(who, [kept(k) for k in range(6)]) if 'beast' in who else steps.frames(who, *[kept(k) for k in range(3)])
        rows += [frames[:16], frames[16:]]
    for row, frames in enumerate(rows):
        for k, f in enumerate(frames):
            folk.paste(f, (k * T, row * T))
    for k in range(8):                           # the flames, each in the last of a person's eight, which nobody uses
        folk.paste(flame(k), ((k % 2 * 8 + 7) * T, k // 2 * T))
    folk.save(out + '/dfo_folk.png')


if __name__ == '__main__':
    main(sys.argv[1])
