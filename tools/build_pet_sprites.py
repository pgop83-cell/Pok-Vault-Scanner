#!/usr/bin/env python3
"""Genera los sprites animados de la mascota (modo TamaPoke) para PokéVault.

Descarga los originales de PMD SpriteCollab (CC BY-NC 4.0,
https://github.com/PMDCollab/SpriteCollab) y crea, para cada Pokémon 1-151 y su
versión shiny, un atlas PNG con una fila por animación, sin perder color
(TamaPoke los reduce a RGB565 para su placa; aquí se guardan en RGBA).

  pet/mons/001.png, pet/mons/001s.png, ...
  pet/mons/index.json   metadatos: por especie y acción -> y, w, h, n, ms[]

Uso:
  python3 tools/build_pet_sprites.py            # los 151 + shinies
  python3 tools/build_pet_sprites.py 1 4 25     # dex concretos
"""
import io
import json
import os
import sys
import time
import urllib.request
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, 'pet', 'mons')
BASE = 'https://raw.githubusercontent.com/PMDCollab/SpriteCollab/master/sprite'
SLOW = 1.4   # mismo ritmo que TamaPoke
MIN_MS = 70

# (clave, animación PMD, fila del sheet: 0 abajo, 2 derecha, 6 izquierda)
ACTIONS = [
    ('idle', 'Idle', 0),
    ('walkR', 'Walk', 2),
    ('walkL', 'Walk', 6),
    ('sleep', 'Sleep', 0),
    ('eat', 'Eat', 0),
    ('hurt', 'Hurt', 0),
    ('attack', 'Attack', 0),
    ('pose', 'Pose', 0),
    ('hop', 'Hop', 0),
    ('nod', 'Nod', 0),
]


def fetch(url, tries=4):
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers={'User-Agent': 'pokevault-sprite-builder'})
            return urllib.request.urlopen(req, timeout=40).read()
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return None
        except Exception:
            pass
        time.sleep(1.5 * (i + 1))
    return None


def load_animdata(xml_bytes):
    anims = {}
    for a in ET.fromstring(xml_bytes).find('Anims'):
        name = a.find('Name').text
        if a.find('FrameWidth') is None:
            copy = a.find('CopyOf')
            anims[name] = ('copy', copy.text if copy is not None else None)
            continue
        anims[name] = (int(a.find('FrameWidth').text), int(a.find('FrameHeight').text),
                       [int(d.text) for d in a.find('Durations')], name)
    for k, v in list(anims.items()):
        if v and v[0] == 'copy':
            anims[k] = anims.get(v[1])
    return anims


def build(dexnum, shiny):
    sub = '/0000/0001' if shiny else ''
    base = f'{BASE}/{dexnum:04d}{sub}'
    xml = fetch(f'{base}/AnimData.xml')
    if not xml:
        return None
    anims = load_animdata(xml)
    sheets = {}
    rows = []
    for key, name, row in ACTIONS:
        a = anims.get(name)
        if not a or not isinstance(a[0], int):
            continue
        fw, fh, durs, src = a
        if src not in sheets:
            data = fetch(f'{base}/{src}-Anim.png')
            sheets[src] = Image.open(io.BytesIO(data)).convert('RGBA') if data else None
        im = sheets[src]
        if im is None:
            continue
        nrows = im.size[1] // fh
        r = row if nrows > row else 0
        nf = min(len(durs), im.size[0] // fw, 24)
        strip = im.crop((0, r * fh, nf * fw, (r + 1) * fh))
        ms = [max(MIN_MS, round(d * 1000 / 60 * SLOW)) for d in durs[:nf]]
        rows.append((key, fw, fh, nf, ms, strip))
    if not any(r[0] == 'idle' for r in rows):
        return None

    W = max(r[3] * r[1] for r in rows)
    H = sum(r[2] for r in rows)
    atlas = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    meta = {}
    y = 0
    for key, fw, fh, nf, ms, strip in rows:
        atlas.paste(strip, (0, y))
        meta[key] = {'y': y, 'w': fw, 'h': fh, 'n': nf, 'ms': ms}
        y += fh
    os.makedirs(OUT, exist_ok=True)
    fname = f'{dexnum:03d}{"s" if shiny else ""}.png'
    # PNG con paleta (sin pérdida en pixel-art PMD, que usa pocos colores)
    atlas.save(os.path.join(OUT, fname), optimize=True)
    return fname, meta


def main():
    nums = [int(a) for a in sys.argv[1:] if a.isdigit()] or list(range(1, 152))
    index_path = os.path.join(OUT, 'index.json')
    index = json.load(open(index_path)) if os.path.exists(index_path) else {}
    jobs = [(n, s) for n in nums for s in (False, True)]
    failed = []
    with ThreadPoolExecutor(max_workers=8) as ex:
        for (n, s), res in zip(jobs, ex.map(lambda j: build(*j), jobs)):
            key = f'{n}{"s" if s else ""}'
            if res:
                index[key] = res[1]
            else:
                failed.append(key)
    json.dump(index, open(index_path, 'w'), separators=(',', ':'), sort_keys=True)
    print(f'OK {len(jobs) - len(failed)} / {len(jobs)}; fallos: {failed}')


if __name__ == '__main__':
    main()
