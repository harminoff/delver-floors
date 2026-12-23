"""Has the art model on this PC redraw the townsfolk (folk.py) in the manner of the game's own people, and reads its
pictures back to 32 dots.

  <python with diffusers> redraw.py draw ATLAS OUT [--seeds 4] [--only Marta,Bram] [--from 0]
  <the same python> redraw.py front ATLAS OUT [...]    the same people from the front alone, once they are in folk_art.png
  <the same python> redraw.py beasts ATLAS OUT [...]   the hens, the dog and the cat (ATLAS made by atlas.py ... beasts)
  python redraw.py read OUT          every try read back, and OUT/tries-NAME.png to choose from
  python redraw.py keep OUT PICKS    the chosen tries into tools/town/folk_art.png, which pictures.py takes them from
  python redraw.py keep OUT PICKS beasts    the same for the beasts

ATLAS is a picture of the game's own people on grey, made by atlas.py; it, and all that is in OUT, stays out of the
repository. The model is FLUX.2 klein 4B (the one that drew the backs for Delver Multiplayer). It is given two pictures: our
own drawing of someone from three sides, in a row, and the atlas, for the manner alone. It keeps the layout, so each dot
of ours is a block of its picture 8 across, and is read back as the colour most of the block has, of the colours that person
was drawn in. PICKS (picks.json here, for the ones in the game) is a json file: {"Marta": [6, 1, 7], ...}, a try for each
side; -1 is our own drawing, and "3 turned" the third try the other way round. Asked for three sides at once the model turns
the first to the left like the second, so a front is asked for by itself ("front 10" is its tenth try): our drawing of it, the
atlas, and the person as they are from the side, to be the same one. steps.py makes the walk out of the three.
"""
import json
import os
import sys
import time

from PIL import Image

import folk

HERE = os.path.dirname(os.path.abspath(__file__))
SCALE, ART, PAD = 8, 40, 4
CELLS = {'dog': (32, 10), 'cat': (24, 14), 'hen': (20, 16)}      # a beast's square in dots, and a dot's block
WAYS = {'side': 'ls', 'front': 'fg', 'back': 'bc'}
GROUNDS = {'grey': (128, 128, 128), 'green': (40, 170, 80), 'blue': (60, 100, 210), 'magenta': (200, 60, 200)}

STYLE = ('chunky low resolution pixel art, hard square pixels, squat body with a very big head, heavy dark brow, tiny narrow eyes, small red ear, '
         'thick arms, short legs, bold warm shading from light skin to deep maroon shadow, dark maroon outline')
PROMPT = ('Redraw the three views of the character in image 1 as a new character of the same game as the characters in image 2, by the same artist. '
          'First: front view turned a little to the right, facing the viewer. Second: side view facing left, walking to the left. '
          'Third: back view, facing away, only the back of the head. The same character in all three: %s. '
          'Draw it afresh with the liveliness and detail of the characters in image 2: tousled hair with strands, folds and trim on the clothes, lively faces, strong hands. '
          'Same head size, brow, ear, arms, legs, shading and colours as the characters in image 2. '
          'Each view stays in its own place, whole body, same height as in image 1. Style: ' + STYLE + '. Plain solid flat GROUND background, no ground shadow.')
FRONT = ('Redraw the character in image 1 as a character of the same game as the characters in image 2, by the same artist. It is the same person as in image 3, seen from the front: %s. '
         'Straight front view: the face looks straight at the viewer, both eyes, both ears and both shoulders seen, body symmetrical, standing still, both arms hanging down at the '
         'sides, legs together. Not turned to the side, not in profile. Hair, clothes and colours of image 3, liveliness and detail of the characters in image 2. '
         'Same place, pose and size as in image 1, whole body. Style: ' + STYLE + '. Plain solid flat GROUND background, no ground shadow.')
BEAST = ('Redraw the two pictures of the animal in image 1 as an animal of the same game as the creatures in image 2, by the same artist. %s The same animal in both: %s. '
         'Draw it afresh with the fur and the shading of the creatures in image 2: %s in chunky clumps with dark gaps between them, few colours, dark shadow under the body, a small lively eye. '
         'It is a plain farm animal, not a monster. Each picture stays in its own place, whole body, same pose, same outline and same size as in image 1. Style: chunky low resolution pixel art, '
         'big hard square pixels, dark maroon outline. Plain solid flat GROUND background, no ground shadow.')
POSES = {'side': 'Seen from the side, facing left. First: standing. Second: %s.', 'front': 'Seen from the front, facing the viewer. First: standing. Second: %s.',
         'back': 'Seen from behind, facing away, no face. First: standing. Second: %s.'}


def words_for(who, front=False, way=None):
    if way:
        hen = who['beast'] == 'hen'
        return BEAST.replace('GROUND', ground(who)) % (POSES[way] % ('pecking at the ground, head down' if hen else 'sitting'), who['say'], 'feathers' if hen else 'fur')
    if front:
        return FRONT.replace('GROUND', ground(who)) % who['say']
    return PROMPT.replace('GROUND', ground(who)) % who['say']


def ground(who):
    """The ground they are drawn on: the one farthest from every colour they are drawn in."""
    import numpy as np
    c = lab(np.array(colours(who)))
    return max(GROUNDS, key=lambda g: np.linalg.norm(c - lab(GROUNDS[g]), axis=1).min())


def sheet(who, pictures=None):
    if 'beast' in who:       # drawn smaller, so each dot is a bigger block
        n, k = CELLS[who['beast']]
        b = Image.new('RGB', (len(pictures) * n, n), GROUNDS[ground(who)])
        for i, c in enumerate(pictures):
            c = c.crop(((32 - n) // 2, 32 - n + 1, (32 + n) // 2, 33))
            b.paste(c, (i * n, 0), c)
        return b.resize((b.width * k, b.height * k), 0)
    pictures = pictures or [folk.draw(who, v) for v in folk.VIEWS]
    b = Image.new('RGB', (len(pictures) * ART, ART), GROUNDS[ground(who)])
    for i, c in enumerate(pictures):
        b.paste(c, (i * ART + PAD, PAD), c)
    return b.resize((b.width * SCALE, b.height * SCALE), 0)


def chosen(only, beasts=False):
    return [w for w in folk.FOLK if ('beast' in w) == beasts and (only is None or w['name'] in only)]


def draw(atlas, out, seeds, only, first, front=False, beasts=False):
    import gc
    os.environ['HF_HUB_OFFLINE'] = '1'
    import torch
    from diffusers import Flux2KleinPipeline
    os.makedirs(out, exist_ok=True)
    pipe = Flux2KleinPipeline.from_pretrained('black-forest-labs/FLUX.2-klein-4B', torch_dtype=torch.bfloat16)
    pipe.set_progress_bar_config(disable=True)
    pipe.text_encoder.to('cuda')
    words = {}
    with torch.no_grad():
        for w in chosen(only, beasts):
            for way in WAYS if beasts else [None]:
                e = pipe.encode_prompt(words_for(w, front, way), device='cuda')
                words[w['name'], way] = (e[0] if isinstance(e, tuple) else e).to('cpu')
    pipe.text_encoder.to('cpu')
    pipe.text_encoder = None
    gc.collect()
    torch.cuda.empty_cache()
    pipe.transformer.to('cuda')
    pipe.vae.to('cuda')
    pipe.vae.enable_tiling()
    manner = Image.open(atlas).convert('RGB')
    jobs = []
    for w in chosen(only, beasts):
        if beasts:
            jobs += [(w, way, [sheet(w, [folk.draw(w, v) for v in WAYS[way]]), manner]) for way in WAYS]
        elif front:
            row = folk.FOLK.index(w) * 32
            jobs.append((w, None, [sheet(w, [folk.draw(w, 'f')]), manner, sheet(w, [Image.open(HERE + '/folk_art.png').convert('RGBA').crop((32, row, 64, row + 32))])]))
        else:
            jobs.append((w, None, [sheet(w), manner]))
    for w, way, ours in jobs:
        for seed in range(first, first + seeds):
            began = time.time()
            im = pipe(image=ours, prompt_embeds=words[w['name'], way].to('cuda'), height=ours[0].height, width=ours[0].width, guidance_scale=1.0,
                      num_inference_steps=4, generator=torch.Generator(device='cuda').manual_seed(seed)).images[0]
            im.save('%s/%s%s-%d.png' % (out, w['name'], '-front' if front else '-' + way if way else '', seed))
            torch.cuda.empty_cache()
            print(w['name'], way or '', seed, '%.1f s' % (time.time() - began), flush=True)


def views(who):
    return folk.beasts.VIEWS if 'beast' in who else folk.VIEWS


def lab(c):
    import numpy as np
    c = np.asarray(c, float) / 255
    c = np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)
    m = np.array([[.4122214708, .5363325363, .0514459929], [.2119034982, .6806995451, .1073969566], [.0883024619, .2817188376, .6299787005]])
    n = np.array([[.2104542553, .793617785, -.0040720468], [1.9779984951, -2.428592205, .4505937099], [.0259040371, .7827717662, -.808675766]])
    return np.cbrt(c @ m.T) @ n.T


def colours(who):
    """What someone was drawn in, and the shades of their skin."""
    c = {q[:3] for v in views(who) for q in folk.draw(who, v).getdata() if q[3]}
    return sorted(c | {folk.rgb(h)[:3] for h in who.get('skin', [] if 'beast' in who else folk.FAIR)})


def back(im, who):
    """The model's picture as frames of 32 dots, one for each side in it."""
    import numpy as np
    a = np.asarray(im.convert('RGB')).astype(float)
    pal = colours(who)
    seen = lab(a)
    under = np.median(np.concatenate([seen[:6].reshape(-1, 3), seen[-6:].reshape(-1, 3)]), axis=0)
    far = np.linalg.norm(seen[:, :, None] - lab(np.array(pal))[None, None], axis=3)
    if 'beast' not in who and folk.EAR not in who['cloth'] + who.get('skirt', []) + who.get('hatc', []) + who.get('basket', []):
        # The ear's red, or every shadow on a cheek is read as an ear, and dark skin wherever the light is on it.
        far[:, :, pal.index(folk.rgb(folk.EAR)[:3])] += .06 if who.get('skin', folk.FAIR) != folk.DARK else 9
    near = far.argmin(2)
    near[np.linalg.norm(seen - under, axis=2) < .075] = len(pal)
    n, size = CELLS[who['beast']] if 'beast' in who else (ART, SCALE)
    weight = np.ones((size, size))
    weight[2:-2, 2:-2] = 4
    out = []
    for i in range(im.width // (n * size)):
        f = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
        for y in range(32):
            for x in range(32):
                x0, y0 = (x - (32 - n) // 2, y - (33 - n)) if 'beast' in who else (PAD + x, PAD + y)
                if not (0 <= x0 < n and 0 <= y0 < n):
                    continue
                x0, y0 = (i * n + x0) * size, y0 * size
                t = np.bincount(near[y0:y0 + size, x0:x0 + size].ravel(), weight.ravel(), len(pal) + 1).argmax()
                if t < len(pal):
                    f.putpixel((x, y), pal[t] + (255,))
        out.append(tidy(f))
    return out


def tidy(f):
    """What isn't joined to the body is not there: a stray dot, a line of shadow under the feet."""
    p = f.load()
    left = {(x, y) for y in range(32) for x in range(32) if p[x, y][3]}
    parts = []
    while left:
        part, todo = set(), [left.pop()]
        while todo:
            x, y = todo.pop()
            part.add((x, y))
            for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if (x + a, y + b) in left:
                    left.remove((x + a, y + b))
                    todo.append((x + a, y + b))
        parts.append(part)
    for part in parts:
        if part is not max(parts, key=len) and len(part) < 20:
            for q in part:
                p[q] = (0, 0, 0, 0)
    for x in range(32):
        if p[x, 31][3] and not p[x, 30][3]:
            p[x, 31] = (0, 0, 0, 0)
    return f


def tries(out, name):
    n = [f[len(name) + 1:-4] for f in os.listdir(out) if f.startswith(name + '-') and f.endswith('.png')]
    return sorted(int(k) for k in n if k.isdigit())


def read(out):
    s = 5 * 32
    for w in chosen(None, True):          # a beast's tries side by side: the first drawing, then each, from its three sides
        ways = [(way, tries(out, w['name'] + '-' + way)) for way in WAYS]
        rows = [[folk.draw(w, v) for way in WAYS for v in WAYS[way]]]
        for k in sorted({k for _, t in ways for k in t}):
            rows.append([f for way, t in ways for f in (back(Image.open('%s/%s-%s-%d.png' % (out, w['name'], way, k)), w) if k in t else [Image.new('RGBA', (32, 32))] * 2)])
        contact(rows, s, '%s/tries-%s.png' % (out, w['name']))
    for w in chosen(None):
        rows = [[folk.draw(w, v) for v in folk.VIEWS]]
        for k in tries(out, w['name']):
            rows.append(back(Image.open('%s/%s-%d.png' % (out, w['name'], k)), w))
        contact(rows, s, '%s/tries-%s.png' % (out, w['name']))


def contact(rows, s, to):
    b = Image.new('RGB', (len(rows[0]) * s, len(rows) * s), (90, 92, 104))
    for y, r in enumerate(rows):
        for x, f in enumerate(r):
            g = f.resize((s, s), 0)
            b.paste(g, (x * s, y * s), g)
    b.save(to)


def keep(out, picks, beasts=False):
    picks = json.load(open(picks))
    b = Image.new('RGBA', (6 * 32, len(folk.FOLK) * 32), (0, 0, 0, 0))
    was = Image.open(HERE + '/folk_art.png').convert('RGBA')
    for y, w in enumerate(folk.FOLK):
        if ('beast' in w) != beasts:       # only the ones that were asked for: the others' tries may be long gone
            b.paste(was.crop((0, y * 32, 192, y * 32 + 32)), (0, y * 32))
            continue
        if beasts:                         # a try for each of the six: "3" the model's third, "own" our own drawing
            for x, k in enumerate(picks[w['name']]):
                way = list(WAYS)[x // 2]
                f = folk.draw(w, folk.beasts.VIEWS[x]) if k == 'own' else back(Image.open('%s/%s-%s-%s.png' % (out, w['name'], way, k)), w)[x % 2]
                b.paste(f, (x * 32, y * 32 + 32 - f.getbbox()[3]))          # stood on the ground
            continue
        for x, k in enumerate(picks[w['name']]):
            told = str(k).split()
            if told[0] == 'front':
                f = back(Image.open('%s/%s-front-%s.png' % (out, w['name'], told[1])), w)[0]
            else:
                f = folk.draw(w, folk.VIEWS[x]) if told[0] == '-1' else back(Image.open('%s/%s-%s.png' % (out, w['name'], told[0])), w)[x]
            b.paste(f.transpose(Image.FLIP_LEFT_RIGHT) if told[-1] == 'turned' else f, (x * 32, y * 32))
    b.save(HERE + '/folk_art.png')


if __name__ == '__main__':
    a = sys.argv[1:]
    given = {}
    for name in ('--seeds', '--only', '--from'):
        if name in a:
            i = a.index(name)
            given[name] = a[i + 1]
            del a[i:i + 2]
    if a[0] in ('draw', 'front', 'beasts'):
        draw(a[1], a[2], int(given.get('--seeds', 4)), given['--only'].split(',') if '--only' in given else None, int(given.get('--from', 0)), a[0] == 'front', a[0] == 'beasts')
    elif a[0] == 'read':
        read(a[1])
    else:
        keep(a[1], a[2], a[3:] == ['beasts'])
