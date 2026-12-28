#!/usr/bin/env python3
"""Sonidos propios de PokéVault, sintetizados (assets/sfx/*.ogg). Necesita numpy y ffmpeg."""
import os
import subprocess

import numpy as np

SR = 44100
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, 'android', 'app', 'src', 'main', 'assets', 'sfx')


def t(d):
    return np.arange(int(SR * d)) / SR


def bell(f, d, v=1.0):
    """Campanita: suena a juguete, sin aristas."""
    x = t(d)
    y = np.sin(2 * np.pi * f * x) + .35 * np.sin(4 * np.pi * f * x) * np.exp(-x * 9) + .16 * np.sin(2 * np.pi * f * 5.4 * x) * np.exp(-x * 26)
    return v * y * np.exp(-x * 5.5 / d) * np.minimum(1, x / .004)


def sweep(f0, f1, d, v=1.0):
    x = t(d)
    f = f0 * (f1 / f0) ** (x / d)
    return v * np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-x * 4 / d) * np.minimum(1, x / .003)


def mix(*parts):
    n = max(int(at * SR) + len(y) for at, y in parts)
    out = np.zeros(n)
    for at, y in parts:
        i = int(at * SR)
        out[i:i + len(y)] += y
    return out


def shaker(d, v):
    rng = np.random.default_rng(5)
    x = t(d)
    noise = np.convolve(rng.standard_normal(len(x)), np.ones(9) / 9, 'same')
    return v * noise * np.exp(-x * 18)


C, D, E, G, A = 523.25, 587.33, 659.25, 783.99, 880.0
SOUNDS = {
    'pop': mix((0, sweep(420, 980, .09, .8))),
    'star': mix((0, bell(E * 2, .3, .5)), (.07, bell(A * 2, .45, .5))),
    'shake': mix((0, sweep(190, 120, .12, .9)), (0, shaker(.12, 1.2)), (.09, sweep(230, 150, .12, .7)), (.09, shaker(.1, .9))),
    'open': mix((0, sweep(160, 900, .32, .5)), *[(.22 + i * .075, bell(f, .6, .42)) for i, f in enumerate((C, E, G, C * 2, E * 2, G * 2))],
                (.72, bell(C * 2, 1.1, .4)), (.72, bell(E * 2, 1.1, .3)), (.72, bell(G * 2, 1.1, .25))),
    'saved': mix((0, bell(G, .35, .5)), (.1, bell(C * 2, .35, .5)), (.2, bell(E * 2, .8, .5))),
}

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for name, y in SOUNDS.items():
        y = np.tanh(y * 1.1)
        y = y / np.abs(y).max() * .8
        pcm = (y * 32767).astype('<i2').tobytes()
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '4',
                        os.path.join(OUT, name + '.ogg')], input=pcm, check=True)
        print(name, f'{len(y) / SR:.2f} s')
