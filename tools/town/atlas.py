"""Makes the picture of the game's own people that redraw.py shows the art model for their manner.

  python atlas.py JAR OUT.png            JAR is the game's delver.jar.original, only read
  python atlas.py JAR OUT.png beasts     the game's creatures that are nearest to a beast of the town

What it makes is the game's art: keep it out of the repository (test\\art, say). Needs Pillow.
"""
import sys
import zipfile

from PIL import Image

# Sheet and frame of twelve of the game's people, stood still.
PEOPLE = [('entities_dungeon', 48), ('entities_dungeon', 64), ('entities_dungeon', 80), ('entities_dungeon', 96), ('entities_dungeon', 132), ('npcs', 0),
          ('npcs', 35), ('npcs', 53), ('npcs', 16), ('entities_dungeon', 58), ('entities_dungeon', 68), ('entities_dungeon', 102)]
# Its spider and its worm, the shaggy sleeper by the fire (lying, and with his head up).
BEASTS = [('entities_cave', 32), ('npcs', 147), ('entities_cave', 1), ('entities_cave', 34), ('npcs', 128), ('entities_cave', 11)]


def main(jar, out, which='people', scale=4, art=40):
    drawn, across = (BEASTS, 3) if which == 'beasts' else (PEOPLE, 4)
    z = zipfile.ZipFile(jar)
    names = {n.rsplit('/', 1)[-1][:-4]: n for n in z.namelist() if n.endswith('.png')}
    b = Image.new('RGB', (across * art, (len(drawn) + across - 1) // across * art), (128, 128, 128))
    for i, (sheet, f) in enumerate(drawn):
        c = Image.open(z.open(names[sheet])).convert('RGBA').crop((f % 16 * 32, f // 16 * 32, f % 16 * 32 + 32, f // 16 * 32 + 32))
        b.paste(c, (i % across * art + 4, i // across * art + 4), c)
    b.resize((b.width * scale, b.height * scale), 0).save(out)


if __name__ == '__main__':
    main(*sys.argv[1:])
