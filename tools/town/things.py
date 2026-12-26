"""Draws the things of ours that can be carried (mod/DelverFloors/dfo_things.png), every dot of them ours: a column of
pictures of 32 dots, the size of the game's items. 0: the stone tablet of the elder's last first job. Run by
tools\\make-town.ps1. Needs Pillow.
"""
import random
import sys

from PIL import Image

T = 32


def tablet():
    im = Image.new('RGBA', (T, T), (0, 0, 0, 0))
    p = im.load()
    r = random.Random(7)
    dark, edge, stone, light, moss, cut = (38, 38, 46, 255), (74, 75, 86, 255), (118, 120, 130, 255), (158, 160, 166, 255), (78, 104, 62, 255), (52, 52, 62, 255)
    top = {8: 6, 9: 5, 10: 4, 11: 4, 12: 3, 13: 3, 14: 3, 15: 3, 16: 3, 17: 3, 18: 3, 19: 4, 20: 4, 21: 5, 22: 7, 23: 9}
    for x in range(8, 24):
        for y in range(top[x], 29):
            c = stone
            if r.random() < 0.16:
                c = light
            elif r.random() < 0.16:
                c = edge
            if x == 8 or y == top[x]:
                c = light
            if x >= 22 or y >= 27:
                c = edge
            p[x, y] = c
    # A corner gone, rows of letters cut in it, moss in the lowest.
    for x, y in ((8, 28), (8, 27), (9, 28), (23, 28), (23, 9), (22, 8)):
        p[x, y] = (0, 0, 0, 0)
    for row, marks in ((8, '1101101011'), (9, '1001010010'), (12, '1011011010'), (13, '0110101101'), (16, '1101011011'), (17, '1010010110'), (20, '0110110111'), (21, '1100101001'), (24, '1011010110')):
        for k, on in enumerate(marks):
            if on == '1':
                p[10 + k, row] = moss if row > 18 and r.random() < 0.5 else cut
    for x, y in ((9, 24), (9, 25), (10, 26), (11, 26), (9, 26), (19, 26), (20, 26), (20, 25), (21, 26)):
        p[x, y] = moss
    # A dark line round it, as the game's items have.
    out = im.copy()
    o = out.load()
    for y in range(T):
        for x in range(T):
            if p[x, y][3] == 0 and any(0 <= x + a < T and 0 <= y + b < T and p[x + a, y + b][3] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                o[x, y] = dark
    return out


if __name__ == '__main__':
    tablet().save(sys.argv[1] + '/dfo_things.png')
