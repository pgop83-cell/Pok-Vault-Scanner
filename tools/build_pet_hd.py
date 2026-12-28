#!/usr/bin/env python3
"""Imágenes en alta resolución de la mascota (renders 3D de Pokémon HOME vía PokéAPI sprites).

Descarga https://github.com/PokeAPI/sprites (sprites/pokemon/other/home[/shiny]/N.png, 512x512),
recorta el margen transparente y guarda WebP a su tamaño original (hasta 512 px, sin ampliar):
  pet/hd/025.webp, pet/hd/025s.webp ...
Las imágenes son © Nintendo / Game Freak / The Pokémon Company (uso personal, no comercial).

  python3 tools/build_pet_hd.py          # 1-151, normal y shiny
  python3 tools/build_pet_hd.py 25 133
"""
import io
import os
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, 'pet', 'hd')
BASE = 'https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/home'
SIZE = 512
# Pokémon que acompañan en la app Android y no son de los 151 (van en assets/buddies)
BUDDIES = [158, 172, 175, 258, 393, 906, 909, 912]
BUDDIES_OUT = os.path.join(ROOT, 'android', 'app', 'src', 'main', 'assets', 'buddies')


def fetch(url):
    for i in range(4):
        try:
            req = urllib.request.Request(url, headers={'User-Agent': 'pokevault-pet-builder'})
            return urllib.request.urlopen(req, timeout=40).read()
        except Exception:
            time.sleep(1.5 * (i + 1))
    return None


def build(n, shiny):
    data = fetch(f'{BASE}/{"shiny/" if shiny else ""}{n}.png')
    if not data:
        return f'{n}{"s" if shiny else ""}'
    im = Image.open(io.BytesIO(data)).convert('RGBA')
    bbox = im.getchannel('A').point(lambda a: 255 if a > 8 else 0).getbbox()
    if bbox:
        im = im.crop(bbox)
    s = min(1, SIZE / max(im.size))
    if s < 1:
        im = im.resize((max(1, round(im.width * s)), max(1, round(im.height * s))), Image.LANCZOS)
    out = OUT if n <= 151 else BUDDIES_OUT
    os.makedirs(out, exist_ok=True)
    im.save(os.path.join(out, f'{n:03d}{"s" if shiny else ""}.webp'), 'WEBP', quality=88, method=6)
    return None


if __name__ == '__main__':
    nums = [int(a) for a in sys.argv[1:] if a.isdigit()] or list(range(1, 152))
    jobs = [(n, s) for n in nums for s in (False, True)]
    if len(nums) == 151:
        jobs += [(n, False) for n in BUDDIES]
    with ThreadPoolExecutor(max_workers=8) as ex:
        failed = [r for r in ex.map(lambda j: build(*j), jobs) if r]
    print(f'OK {len(jobs) - len(failed)}/{len(jobs)} fallos: {failed}')
