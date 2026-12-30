#!/usr/bin/env python3
"""Dibujos propios de PokéVault (iconos, baúl de premios y mundos de fondo).

Son dibujos vectoriales originales escritos aquí mismo en SVG. Este script los convierte en WebP:
  android/app/src/main/assets/art/*.webp

  python3 tools/art/build_art.py            # todos
  python3 tools/art/build_art.py chest star # solo algunos

Necesita Playwright con Chromium (usa `node` y `require('playwright')`) y Pillow.
"""
import json
import math
import os
import random
import subprocess
import sys
import tempfile

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, 'android', 'app', 'src', 'main', 'assets', 'art')

INK = '#4A2370'


# ---------- piezas ----------

class Svg:
    """Acumula formas y degradados."""

    def __init__(self, w, h):
        self.w, self.h, self.defs, self.body, self.n = w, h, [], [], 0

    def grad(self, *stops, x1=0, y1=0, x2=0, y2=1):
        self.n += 1
        s = ''.join(f'<stop offset="{o}" stop-color="{c}" stop-opacity="{a}"/>' for o, c, a in
                    [(t + (1,))[:3] if len(t) == 2 else t for t in stops])
        self.defs.append(f'<linearGradient id="g{self.n}" x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}">{s}</linearGradient>')
        return f'url(#g{self.n})'

    def radial(self, *stops, cx=.5, cy=.5, r=.5, fx=None, fy=None):
        self.n += 1
        s = ''.join(f'<stop offset="{o}" stop-color="{c}" stop-opacity="{a}"/>' for o, c, a in
                    [(t + (1,))[:3] if len(t) == 2 else t for t in stops])
        self.defs.append(f'<radialGradient id="g{self.n}" cx="{cx}" cy="{cy}" r="{r}" fx="{fx or cx}" fy="{fy or cy}">{s}</radialGradient>')
        return f'url(#g{self.n})'

    def blur(self, d):
        self.n += 1
        self.defs.append(f'<filter id="f{self.n}" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="{d}"/></filter>')
        return f'filter="url(#f{self.n})"'

    def add(self, s):
        self.body.append(s)

    def path(self, d, fill, stroke=None, sw=0, extra=''):
        st = f'stroke="{stroke}" stroke-width="{sw}" stroke-linejoin="round" stroke-linecap="round"' if stroke else ''
        self.add(f'<path d="{d}" fill="{fill}" {st} {extra}/>')

    def rect(self, x, y, w, h, r, fill, stroke=None, sw=0, extra=''):
        st = f'stroke="{stroke}" stroke-width="{sw}"' if stroke else ''
        self.add(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="{fill}" {st} {extra}/>')

    def circle(self, x, y, r, fill, stroke=None, sw=0, extra=''):
        self.ellipse(x, y, r, r, fill, stroke, sw, extra)

    def ellipse(self, x, y, rx, ry, fill, stroke=None, sw=0, extra=''):
        st = f'stroke="{stroke}" stroke-width="{sw}"' if stroke else ''
        self.add(f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" fill="{fill}" {st} {extra}/>')

    def text(self):
        return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{self.w}" height="{self.h}" viewBox="0 0 {self.w} {self.h}">'
                f'<defs>{"".join(self.defs)}</defs>{"".join(self.body)}</svg>')


def star_path(cx, cy, r, inner=.52, rot=-90, n=5):
    pts = []
    for i in range(n * 2):
        a = math.radians(rot + i * 180 / n)
        rr = r if i % 2 == 0 else r * inner
        pts.append(f'{cx + rr * math.cos(a):.1f},{cy + rr * math.sin(a):.1f}')
    return 'M' + ' L'.join(pts) + ' Z'


def sparkle(s, x, y, r, color='#fff', op=1):
    k = r * .16
    s.path(f'M{x},{y - r} Q{x + k},{y - k} {x + r},{y} Q{x + k},{y + k} {x},{y + r} Q{x - k},{y + k} {x - r},{y} Q{x - k},{y - k} {x},{y - r}Z',
           color, extra=f'opacity="{op}"')


def draw_star(s, cx, cy, r, top='#FFF27A', mid='#FFC91F', low='#FF9A0A', edge='#C65A00'):
    d = star_path(cx, cy, r * .86)
    s.path(d, edge, edge, r * .36)
    s.path(d, s.grad((0, top), (.55, mid), (1, low)), s.grad((0, top), (.55, mid), (1, low)), r * .2)
    s.path(star_path(cx, cy - r * .02, r * .56), s.grad((0, '#FFFBD0', .95), (1, '#FFE04D', .1)))
    s.ellipse(cx - r * .26, cy - r * .2, r * .17, r * .1, '#fff', extra=f'opacity=".9" transform="rotate(-30 {cx - r * .26} {cy - r * .2})"')


# ---------- iconos de 256 ----------

def icon_home():
    s = Svg(256, 256)
    s.rect(58, 112, 140, 116, 20, s.grad((0, '#FFF6E0'), (1, '#FFD9A0')), INK, 10)
    s.rect(172, 40, 28, 60, 8, s.grad((0, '#FFB27A'), (1, '#E8653A')), INK, 9)
    s.path('M128,26 L236,122 Q240,138 222,138 H34 Q16,138 20,122Z', s.grad((0, '#FF9DB0'), (.5, '#FF4F78'), (1, '#D92A5E')), INK, 11)
    s.path('M122,50 L58,108', 'none', '#fff', 11, 'opacity=".5"')
    s.path('M104,226 V176 Q104,152 128,152 Q152,152 152,176 V226Z', s.grad((0, '#8FE3FF'), (1, '#1F8FE8')), INK, 9)
    s.circle(141, 192, 5, '#FFF27A')
    draw_star(s, 128, 104, 25)
    return s


def icon_scan():
    s = Svg(256, 256)
    s.rect(86, 34, 84, 50, 18, s.grad((0, '#FF9DB0'), (1, '#F0466F')), INK, 9)
    s.rect(24, 62, 208, 154, 38, s.grad((0, '#FF8CA3'), (.5, '#FF4F78'), (1, '#D92A5E')), INK, 10)
    s.rect(38, 74, 180, 34, 17, '#fff', extra='opacity=".28"')
    s.circle(128, 142, 60, '#fff', INK, 9)
    s.circle(128, 142, 43, s.radial((0, '#8FE9FF'), (.55, '#2C9BF0'), (1, '#1B4FB8'), cy=.35), INK, 7)
    s.circle(128, 142, 17, '#173A86')
    s.ellipse(110, 122, 15, 11, '#fff', extra='opacity=".95" transform="rotate(-30 110 122)"')
    s.circle(145, 160, 6, '#fff', extra='opacity=".7"')
    s.circle(200, 92, 11, s.radial((0, '#FFF6B0'), (1, '#FFC21A')), INK, 5)
    return s


def chest_body(s, x, y, k, opened=False):
    """Parte de abajo del baúl; (x, y) es la esquina superior izquierda de una caja de 400 x 200."""
    g = f'transform="translate({x} {y}) scale({k})"'
    s.add(f'<g {g}>')
    wood = s.grad((0, '#C86BFF'), (.5, '#9A3DF0'), (1, '#6A1FC4'))
    gold = s.grad((0, '#FFF08A'), (.45, '#FFC721'), (1, '#F08A00'))
    s.path('M10,0 H390 L372,160 Q368,200 326,200 H74 Q32,200 28,160 Z', wood, INK, 14)
    s.path('M40,46 H360 L358,62 H42Z', '#fff', extra='opacity=".14"')
    s.path('M52,108 H348 L346,122 H54Z', '#4B0F99', extra='opacity=".28"')
    s.path('M56,2 H112 L118,198 H84 Q74,198 70,180Z', gold, INK, 9)
    s.path('M344,2 H288 L282,198 H316 Q326,198 330,180Z', gold, INK, 9)
    for cx in (87, 313):
        for cy in (36, 156):
            s.circle(cx, cy, 9, '#FFF7C2', '#B45F00', 4)
    s.path('M4,-14 H396 Q406,-14 404,0 L400,24 H0 L-4,0 Q-6,-14 4,-14Z', gold, INK, 10)
    s.path('M18,-6 H382 V3 H18Z', '#fff', extra='opacity=".6"')
    s.add('</g>')


def lock(s, cx, cy, k):
    s.add(f'<g transform="translate({cx} {cy}) scale({k})">')
    s.path(star_path(0, 0, 58), INK, INK, 34)
    draw_star(s, 0, 0, 62)
    s.circle(0, -2, 11, INK)
    s.path('M-7,0 L7,0 L11,24 H-11Z', INK)
    s.add('</g>')


def chest_lid(s, x, y, k, tilt=0):
    """Tapa cerrada: caja de 400 x 150 apoyada en (x, y + 150)."""
    s.add(f'<g transform="translate({x} {y}) scale({k}) rotate({tilt} 200 150)">')
    wood = s.grad((0, '#E39BFF'), (.45, '#B455FA'), (1, '#8230DA'))
    gold = s.grad((0, '#FFF6A8'), (.45, '#FFCF33'), (1, '#F59A0A'))
    s.path('M8,150 Q4,10 120,4 H280 Q396,10 392,150Z', wood, INK, 14)
    s.path('M44,104 Q48,34 124,26 H190 Q90,38 78,112Z', '#fff', extra='opacity=".34"')
    s.path('M54,148 Q50,28 128,6 H168 Q104,34 110,148Z', gold, INK, 9)
    s.path('M346,148 Q350,28 272,6 H232 Q296,34 290,148Z', gold, INK, 9)
    s.path('M0,122 H400 L402,150 Q402,158 392,158 H8 Q-2,158 -2,150Z', gold, INK, 10)
    s.path('M16,130 H384 V138 H16Z', '#fff', extra='opacity=".6"')
    s.add('</g>')


def icon_vault():
    s = Svg(256, 256)
    chest_body(s, 22, 122, .53)
    chest_lid(s, 22, 34, .53)
    lock(s, 128, 126, .52)
    return s


def icon_sets():
    s = Svg(256, 256)
    for ang, c in ((-20, ('#8FE3FF', '#2FA8F5', '#1766C9')), (0, ('#FFE79A', '#FFC02E', '#F28A0A')), (20, ('#9CF5B0', '#36CE6C', '#128A45'))):
        s.add(f'<g transform="rotate({ang} 128 236)">')
        s.rect(76, 32, 104, 152, 16, '#fff', INK, 9)
        s.rect(86, 42, 84, 132, 10, s.grad((0, c[0]), (.5, c[1]), (1, c[2])))
        s.add('</g>')
    s.path('M96,120 L160,48 V58 L96,132Z', '#fff', extra='opacity=".5"')
    draw_star(s, 128, 112, 32)
    s.rect(38, 160, 180, 64, 24, s.grad((0, '#FF9A6B'), (1, '#F0503A')), INK, 10)
    s.rect(52, 170, 152, 14, 7, '#fff', extra='opacity=".4"')
    return s


def icon_pet():
    s = Svg(256, 256)
    s.path('M128,18 C190,18 222,104 222,152 C222,206 182,238 128,238 C74,238 34,206 34,152 C34,104 66,18 128,18Z',
           s.grad((0, '#FFFDF0'), (.55, '#FFF0C4'), (1, '#F5C98A')), INK, 10)
    for x, y, rx, ry, c in ((90, 88, 20, 24, '#58D68A'), (166, 74, 14, 17, '#FF8CB4'), (186, 150, 21, 26, '#58D68A'), (76, 172, 17, 20, '#FF8CB4'), (132, 200, 24, 17, '#5CC8FF')):
        s.ellipse(x, y, rx, ry, c)
    s.circle(104, 138, 11, INK); s.circle(152, 138, 11, INK)
    s.circle(108, 134, 4, '#fff'); s.circle(156, 134, 4, '#fff')
    s.path('M112,156 Q128,174 144,156', 'none', INK, 8)
    s.ellipse(84, 154, 11, 7, '#FF9DB0', extra='opacity=".9"'); s.ellipse(172, 154, 11, 7, '#FF9DB0', extra='opacity=".9"')
    s.ellipse(94, 54, 11, 22, '#fff', extra='opacity=".85" transform="rotate(32 94 54)"')
    return s


def icon_settings():
    s = Svg(256, 256)
    pts = []
    for i in range(8):
        a = i * 45
        for da, r in ((-15, 84), (-10, 108), (10, 108), (15, 84)):
            t = math.radians(a + da)
            pts.append(f'{128 + r * math.cos(t):.1f},{128 + r * math.sin(t):.1f}')
    d = 'M' + ' L'.join(pts) + 'Z'
    s.path(d, INK, INK, 26)
    fill = s.grad((0, '#A5EEFF'), (.5, '#3DB6F5'), (1, '#1C6FD0'))
    s.path(d, fill, fill, 9)
    s.path('M62,98 A74,74 0 0 1 150,56', 'none', '#fff', 14, 'opacity=".55"')
    s.circle(128, 128, 38, '#fff', INK, 10)
    draw_star(s, 128, 129, 21)
    return s


def icon_star():
    s = Svg(256, 256)
    draw_star(s, 128, 136, 104)
    return s


def icon_duel():
    s = Svg(256, 256)
    s.path(star_path(128, 128, 104, .74, n=10), INK, INK, 26)
    b = s.grad((0, '#FFF07A'), (1, '#FF8A1E'))
    s.path(star_path(128, 128, 104, .74, n=10), b, b, 8)
    for ang, c in ((-24, ('#FF9DB0', '#F0355F')), (24, ('#8FE3FF', '#1F7FE0'))):
        x = 88 if ang < 0 else 168
        s.add(f'<g transform="rotate({ang} {x} 130)">')
        s.rect(x - 36, 78, 72, 102, 13, '#fff', INK, 9)
        s.rect(x - 26, 88, 52, 82, 8, s.grad((0, c[0]), (1, c[1])))
        s.add('</g>')
    s.path('M140,44 L100,132 H126 L112,214 L164,112 H134 L160,44Z', s.grad((0, '#fff'), (1, '#FFE24A')), INK, 10)
    return s


def icon_towers():
    """Torre de Guerra de Torres, con su bandera y dos ventanas que hacen de ojos."""
    s = Svg(256, 256)
    wall = s.grad((0, '#BFA6FF'), (.5, '#8E6CEF'), (1, '#5B35B8'))
    s.path('M130,16 V64', 'none', INK, 12)
    s.path('M132,18 Q160,8 196,26 Q170,34 186,54 Q156,42 132,52Z', s.grad((0, '#FF9DB0'), (1, '#F0355F')), INK, 8)
    s.path('M66,112 H190 L202,226 Q202,238 190,238 H66 Q54,238 54,226Z', wall, INK, 11)
    s.path('M44,64 H78 V84 H111 V64 H145 V84 H178 V64 H212 V108 Q212,122 198,122 H58 Q44,122 44,108Z', s.grad((0, '#E3D6FF'), (1, '#9F7DF5')), INK, 11)
    s.path('M72,132 H84 L78,224 H66Z', '#fff', extra='opacity=".35"')
    for x in (100, 156):
        s.ellipse(x, 158, 13, 17, '#fff', INK, 6)
        s.circle(x + 2, 161, 6, INK)
    s.path('M98,238 V212 Q98,188 128,188 Q158,188 158,212 V238Z', s.grad((0, '#FFE04D'), (1, '#F08A00')), INK, 9)
    return s


def icon_gift():
    s = Svg(256, 256)
    s.rect(44, 116, 168, 116, 20, s.grad((0, '#6FE8FF'), (1, '#1C8FE0')), INK, 10)
    s.rect(28, 82, 200, 50, 18, s.grad((0, '#A6F3FF'), (1, '#36B4F2')), INK, 10)
    r = s.grad((0, '#FF9DC4'), (1, '#F0357A'))
    s.path('M108,86 H148 V228 H108Z', r, INK, 8)
    s.path('M126,80 C96,10 30,30 56,66 C70,84 104,82 126,80Z', r, INK, 9)
    s.path('M130,80 C160,10 226,30 200,66 C186,84 152,82 130,80Z', r, INK, 9)
    s.circle(128, 78, 19, s.radial((0, '#FFC2DA'), (1, '#F0357A')), INK, 8)
    s.rect(44, 90, 56, 10, 5, '#fff', extra='opacity=".7"')
    s.path('M70,52 Q80,42 94,54', 'none', '#fff', 7, 'opacity=".7"')
    return s


def balloon():
    """Globo con regalo que cruza la pantalla (300 x 460)."""
    s = Svg(300, 460)
    s.path('M150,246 Q138,290 152,330', 'none', INK, 6)
    s.path('M150,14 C232,14 270,76 270,130 C270,196 206,246 150,250 C94,246 30,196 30,130 C30,76 68,14 150,14Z',
           s.radial((0, '#FFB3D0'), (.45, '#FF5C98'), (1, '#D91E6B'), cx=.38, cy=.3, r=.75), INK, 10)
    s.path('M132,248 H168 L178,268 H122Z', '#D91E6B', INK, 8)
    s.ellipse(96, 86, 22, 38, '#fff', extra='opacity=".75" transform="rotate(32 96 86)"')
    draw_star(s, 160, 140, 46)
    s.add('<g transform="translate(66 292) scale(.66)">')
    g = icon_gift()
    s.defs += [d.replace('id="g', 'id="k') for d in g.defs]
    s.body += [b.replace('url(#g', 'url(#k') for b in g.body]
    s.add('</g>')
    return s


def chest_closed():
    s = Svg(720, 640)
    s.ellipse(360, 596, 290, 30, '#2B0F55', extra=f'opacity=".35" {s.blur(12)}')
    chest_body(s, 80, 330, 1.4)
    chest_lid(s, 80, 104, 1.4)
    lock(s, 360, 338, 1.12)
    return s


def chest_open():
    s = Svg(720, 640)
    s.ellipse(360, 596, 290, 30, '#2B0F55', extra=f'opacity=".35" {s.blur(12)}')
    # tapa abierta hacia atrás, vista por dentro
    s.path('M96,316 Q84,96 210,62 H510 Q636,96 624,316Z', s.grad((0, '#FFCF33'), (1, '#F08A00')), INK, 18)
    s.path('M134,312 Q128,128 232,98 H488 Q592,128 586,312Z', s.grad((0, '#5A1BA6'), (1, '#8B3CE6')), INK, 12)
    glow = s.radial((0, '#FFFBD6'), (.35, '#FFE667', .95), (1, '#FFC021', 0))
    s.ellipse(360, 306, 268, 190, glow)
    s.ellipse(360, 330, 262, 44, '#FFF7B8', INK, 12)
    for x, y, r in ((190, 316, 34), (268, 298, 40), (356, 288, 46), (446, 298, 40), (528, 316, 34)):
        draw_star(s, x, y, r)
    chest_body(s, 80, 348, 1.4)
    lock(s, 360, 358, .9)
    return s


# ---------- mundos de fondo ----------

W, H = 1080, 2340


def cloud(s, x, y, k, color='#fff', shade='#CFE9FF', op=1):
    s.add(f'<g transform="translate({x} {y}) scale({k})" opacity="{op}">')
    parts = ((-120, 10, 62), (-55, -34, 82), (40, -46, 96), (122, 4, 66), (0, 22, 84))
    for cx, cy, r in parts:
        s.circle(cx, cy + 12, r, shade)
    s.rect(-176, 26, 358, 64, 32, shade)
    for cx, cy, r in parts:
        s.circle(cx, cy, r * .97, color)
    s.rect(-170, 14, 346, 62, 31, color)
    s.add('</g>')


def hill(s, y, amp, phase, c1, c2, rim='#fff', waves=1.4):
    pts = [(x, y + amp * math.sin(phase + x / W * math.pi * 2 * waves)) for x in range(-20, W + 41, 20)]
    top = 'M' + ' L'.join(f'{x},{yy:.1f}' for x, yy in pts)
    s.path(top + f' L{W + 20},{H} L-20,{H}Z', s.grad((0, c1), (1, c2)))
    s.path(top, 'none', rim, 12, 'opacity=".45"')
    return lambda x: y + amp * math.sin(phase + x / W * math.pi * 2 * waves)


def rays(s, cx, cy, color, n=14, op=.16):
    for i in range(n):
        a, b = math.radians(i * 360 / n), math.radians((i + .5) * 360 / n)
        r = 2600
        s.path(f'M{cx},{cy} L{cx + r * math.cos(a):.0f},{cy + r * math.sin(a):.0f} L{cx + r * math.cos(b):.0f},{cy + r * math.sin(b):.0f}Z', color, extra=f'opacity="{op}"')


def tree(s, x, y, k, c=('#A6F56A', '#3CC45A', '#168A48')):
    s.add(f'<g transform="translate({x} {y}) scale({k})">')
    s.path('M-20,0 Q-12,-70 -16,-130 H16 Q12,-70 20,0Z', s.grad((0, '#A8653A'), (1, '#7A4325')))
    g = s.radial((0, c[0]), (.6, c[1]), (1, c[2]), cx=.38, cy=.3, r=.75)
    for cx, cy, r in ((-58, -160, 66), (58, -160, 66), (0, -224, 84), (0, -150, 72)):
        s.circle(cx, cy, r, g)
    s.ellipse(-30, -262, 26, 16, '#fff', extra='opacity=".5" transform="rotate(-28 -30 -262)"')
    for cx, cy in ((-60, -150), (44, -190), (16, -138), (66, -140)):
        s.circle(cx, cy, 11, '#FF5C7A'); s.circle(cx - 3, cy - 4, 3.5, '#fff')
    s.add('</g>')


def flower(s, x, y, k, c):
    s.add(f'<g transform="translate({x} {y}) scale({k})">')
    s.path('M0,0 Q6,30 0,60', 'none', '#1E9A4C', 8)
    for i in range(6):
        a = math.radians(i * 60)
        s.circle(20 * math.cos(a), 20 * math.sin(a), 14, c)
    s.circle(0, 0, 13, '#FFE14A')
    s.add('</g>')


def lollipop(s, x, y, k, c1, c2):
    s.add(f'<g transform="translate({x} {y}) scale({k})">')
    s.rect(-11, -210, 22, 220, 11, s.grad((0, '#fff'), (1, '#FFD3E6'), x2=1, y2=0))
    s.circle(0, -270, 96, c1)
    for i in range(6):
        a = math.radians(i * 60)
        b = math.radians(i * 60 + 62)
        s.path(f'M0,-270 Q{60 * math.cos(a + .55):.0f},{-270 + 60 * math.sin(a + .55):.0f} {96 * math.cos(a + .5):.0f},{-270 + 96 * math.sin(a + .5):.0f} '
               f'A96,96 0 0 0 {96 * math.cos(a):.0f},{-270 + 96 * math.sin(a):.0f} Q{34 * math.cos(a - .1):.0f},{-270 + 34 * math.sin(a - .1):.0f} 0,-270Z', c2)
    s.circle(0, -270, 96, 'none', '#fff', 9, 'stroke-opacity=".55"')
    s.ellipse(-36, -314, 28, 15, '#fff', extra='opacity=".75" transform="rotate(-35 -36 -314)"')
    s.add('</g>')


def palm(s, x, y, k, flip=1):
    s.add(f'<g transform="translate({x} {y}) scale({k * flip} {k})">')
    s.path('M-24,0 Q-6,-170 54,-320 L82,-310 Q30,-150 26,0Z', s.grad((0, '#D9995A'), (1, '#9C5B2E')))
    for i in range(6):
        yy = -36 - i * 46
        s.path(f'M{-16 + i * 9},{yy} q22,10 42,2', 'none', '#8A4C24', 6, 'opacity=".6"')
    for a, c in ((-170, '#1FA35C'), (-10, '#1FA35C'), (-140, '#2FC46A'), (-40, '#2FC46A'), (-95, '#5BE07A')):
        s.add(f'<g transform="translate(68 -318) rotate({a})">')
        s.path('M0,0 Q80,-60 200,6 Q90,26 0,0Z', c)
        s.path('M10,-2 Q90,-26 180,4', 'none', '#fff', 5, 'opacity=".35"')
        s.add('</g>')
    s.circle(52, -304, 20, '#8A4C24'); s.circle(86, -298, 20, '#A35E2E')
    s.add('</g>')


def crystal(s, x, y, k, c, rot=0):
    s.add(f'<g transform="translate({x} {y}) rotate({rot}) scale({k})">')
    s.path('M-44,0 L-56,-150 L0,-250 L56,-150 L44,0Z', s.grad((0, c[0]), (1, c[2])))
    s.path('M-44,0 L-56,-150 L0,-250 L-6,-140 L-4,0Z', c[1], extra='opacity=".75"')
    s.path('M-40,-150 L-4,-216 L-10,-140Z', '#fff', extra='opacity=".6"')
    s.add('</g>')


def world_pradera():
    s = Svg(W, H)
    s.rect(0, 0, W, H, 0, s.grad((0, '#2E9BF7'), (.4, '#7FD6FF'), (.72, '#D9F7FF')))
    rays(s, 860, 250, '#fff', op=.13)
    s.circle(860, 250, 260, s.radial((0, '#FFF6A8', .95), (1, '#FFF6A8', 0)))
    s.circle(860, 250, 112, s.radial((0, '#FFF9B8'), (1, '#FFCB2E'), cy=.35))
    cloud(s, 250, 330, 1.15); cloud(s, 800, 640, .85); cloud(s, 120, 860, .7, op=.85); cloud(s, 900, 1050, 1, op=.8)
    hill(s, 1500, 70, .6, '#9BE8C0', '#6BD6A4')
    f = hill(s, 1650, 60, 2.4, '#8FE86A', '#4CC85A')
    for x, k in ((130, .75), (330, .55), (930, .8)):
        tree(s, x, f(x) + 14, k)
    f2 = hill(s, 1880, 54, 4.4, '#6FDD52', '#2FAE4C')
    tree(s, 780, f2(780) + 16, 1.1)
    f3 = hill(s, 2130, 44, 1.1, '#57CC46', '#1F9440')
    rnd = random.Random(4)
    for i in range(16):
        x = rnd.randint(20, W - 20)
        flower(s, x, f3(x) + rnd.randint(20, 150), rnd.uniform(.6, 1), rnd.choice(['#FF7FB0', '#fff', '#FF9F43', '#B98CFF']))
    return s


def world_playa():
    s = Svg(W, H)
    s.rect(0, 0, W, H, 0, s.grad((0, '#FF8FA0'), (.28, '#FFC08A'), (.6, '#FFF0B8')))
    rays(s, 540, 1330, '#fff', op=.17, n=18)
    s.circle(540, 1330, 430, s.radial((0, '#FFF6C0', .95), (1, '#FFF6C0', 0)))
    s.circle(540, 1330, 210, s.radial((0, '#FFFBD0'), (1, '#FFC93C'), cy=.3))
    cloud(s, 230, 300, 1.1, shade='#FFD9CF'); cloud(s, 860, 540, .95, shade='#FFD9CF'); cloud(s, 180, 860, .75, shade='#FFE3CF', op=.9)
    s.rect(0, 1400, W, H - 1400, 0, s.grad((0, '#35D3E8'), (.35, '#1AA8DC'), (1, '#1684C8')))
    rnd = random.Random(7)
    for i in range(34):
        y = rnd.randint(1430, 1800); w = rnd.randint(50, 170)
        s.rect(rnd.randint(-20, W), y, w, 9, 4, '#fff', extra=f'opacity="{rnd.uniform(.25, .6):.2f}"')
    s.path(f'M-20,1930 Q200,1840 480,1900 T1100,1860 V{H} H-20Z', '#fff', extra='opacity=".75"')
    f = hill(s, 1970, 34, 3.2, '#FFE9A6', '#F7C36A', waves=1)
    palm(s, 120, 2060, 1.35); palm(s, 985, 2010, 1.1, -1)
    for x, y, c in ((420, 2110, '#FF7FA0'), (690, 2190, '#B98CFF'), (280, 2240, '#FF9F43')):
        s.path(star_path(x, y, 34, .5, rot=-70), c, c, 20)
        s.circle(x - 8, y - 8, 6, '#fff', extra='opacity=".7"')
    s.circle(800, 2130, 62, '#fff'); s.path('M800,2068 A62,62 0 0 1 862,2130 L800,2130Z', '#FF5A6F'); s.path('M800,2192 A62,62 0 0 1 738,2130 L800,2130Z', '#36B4F2')
    s.ellipse(778, 2100, 14, 9, '#fff', extra='opacity=".8"')
    return s


def world_dulce():
    s = Svg(W, H)
    s.rect(0, 0, W, H, 0, s.grad((0, '#A05BF0'), (.3, '#FF8FD0'), (.68, '#FFE0EF')))
    rays(s, 540, 1500, '#fff', op=.13, n=16)
    cloud(s, 240, 280, 1.15, shade='#FFC4E4'); cloud(s, 850, 520, 1, shade='#FFC4E4'); cloud(s, 160, 830, .8, shade='#FFC4E4', op=.9); cloud(s, 900, 1090, .9, shade='#FFD3EA', op=.85)
    hill(s, 1490, 74, 3.8, '#FFC3E4', '#FF9FD0')
    f = hill(s, 1660, 58, .4, '#C9A6FF', '#9A74F0')
    lollipop(s, 150, f(150) + 10, .95, '#FF5C98', '#fff'); lollipop(s, 930, f(930) + 10, 1.1, '#36C5F2', '#fff'); lollipop(s, 700, f(700) + 10, .62, '#FFB52E', '#fff')
    f2 = hill(s, 1880, 50, 2.2, '#8DF0D2', '#3CC9A8')
    lollipop(s, 340, f2(340) + 10, 1.05, '#7ED957', '#fff')
    f3 = hill(s, 2110, 46, 5, '#FF9CC8', '#F0579C')
    rnd = random.Random(11)
    for i in range(26):
        x, dy = rnd.randint(20, W - 20), rnd.randint(40, 210)
        c = rnd.choice(['#FFE14A', '#6FE8FF', '#fff', '#8DF0A2', '#C9A6FF'])
        s.add(f'<g transform="translate({x} {f3(x) + dy:.0f}) rotate({rnd.randint(0, 180)})">')
        s.rect(-22, -9, 44, 18, 9, c); s.rect(-14, -5, 18, 5, 2.5, '#fff', extra='opacity=".7"')
        s.add('</g>')
    return s


def world_cristal():
    s = Svg(W, H)
    s.rect(0, 0, W, H, 0, s.grad((0, '#12306E'), (.35, '#1F74B8'), (.7, '#4FD6D8')))
    s.circle(540, 1450, 900, s.radial((0, '#C8FFF4', .75), (1, '#4FD6D8', 0)))
    rnd = random.Random(3)
    cs = (('#C9FFF6', '#4FE3E0', '#1590B8'), ('#F3D0FF', '#C47BFF', '#7A35D6'), ('#FFD0E6', '#FF7FB8', '#D13A86'), ('#D6F0FF', '#78BEFF', '#2C6FE0'))
    for i, x in enumerate(range(-10, W + 100, 150)):
        s.add(f'<g transform="translate(0 0)">')
        crystal(s, x, -30, rnd.uniform(.8, 1.35), cs[i % 4], 180 + rnd.randint(-14, 14))
        s.add('</g>')
    for i in range(46):
        sparkle(s, rnd.randint(0, W), rnd.randint(300, 1500), rnd.randint(8, 26), '#fff', round(rnd.uniform(.35, .95), 2))
    hill(s, 1560, 60, 1.2, '#3AA0D8', '#2478BC', rim='#BFF6FF')
    f = hill(s, 1720, 56, 3.4, '#5B6FE8', '#3F46B8', rim='#D0D6FF')
    for i, (x, k, r) in enumerate(((110, 1.2, -10), (220, .8, 12), (850, 1, -8), (965, 1.45, 8))):
        crystal(s, x, f(x) + 24, k, cs[i % 4], r)
    f2 = hill(s, 1970, 44, .2, '#7A4FE0', '#4B2BA6', rim='#E6D6FF')
    for i, (x, k, r) in enumerate(((420, .8, -14), (500, 1.15, 4), (590, .7, 16))):
        crystal(s, x, f2(x) + 24, k, cs[(i + 1) % 4], r)
    hill(s, 2180, 34, 2.6, '#3B2390', '#25145F', rim='#C9B4FF')
    return s


def world_espacio():
    s = Svg(W, H)
    s.rect(0, 0, W, H, 0, s.grad((0, '#1B0F4F'), (.45, '#5B2BB0'), (.8, '#D65BC8')))
    for x, y, r, c in ((200, 560, 520, '#7F4BFF'), (900, 900, 560, '#FF6FC8'), (300, 1350, 500, '#3FB8FF')):
        s.circle(x, y, r, s.radial((0, c, .45), (1, c, 0)))
    rnd = random.Random(9)
    for i in range(150):
        s.circle(rnd.randint(0, W), rnd.randint(0, 1700), rnd.uniform(1.5, 5), '#fff', extra=f'opacity="{rnd.uniform(.4, 1):.2f}"')
    for i in range(16):
        sparkle(s, rnd.randint(0, W), rnd.randint(60, 1550), rnd.randint(14, 34), rnd.choice(['#fff', '#FFF0A0', '#BFF0FF']), .9)
    s.circle(850, 330, 150, s.radial((0, '#FFE7A8'), (.6, '#FFA64A'), (1, '#E0603A'), cx=.35, cy=.3, r=.8))
    s.path('M640,392 Q850,470 1066,262 Q1050,330 960,392 Q800,480 640,392Z', '#FFE9C0', extra='opacity=".9"')
    s.circle(190, 860, 92, s.radial((0, '#C4FFE4'), (.6, '#46D6B0'), (1, '#1C8FA0'), cx=.35, cy=.3, r=.8))
    s.circle(160, 850, 16, '#2FB59A'); s.circle(220, 900, 22, '#2FB59A'); s.circle(206, 818, 11, '#2FB59A')
    s.circle(900, 1180, 58, s.radial((0, '#FFC9E6'), (1, '#D64BA0'), cx=.35, cy=.3, r=.8))
    # cohete
    s.add('<g transform="translate(330 1330) rotate(28) scale(1.15)">')
    s.path('M-34,120 Q0,240 34,120Z', s.grad((0, '#FFF27A'), (1, '#FF6A2E')))
    s.path('M-58,60 L-104,140 L-40,116Z', '#F0355F'); s.path('M58,60 L104,140 L40,116Z', '#F0355F')
    s.path('M0,-160 C70,-90 70,40 44,120 H-44 C-70,40 -70,-90 0,-160Z', s.grad((0, '#fff'), (1, '#C9D6FF'), x2=1, y2=0))
    s.path('M0,-160 C32,-128 50,-92 56,-52 H-56 C-50,-92 -32,-128 0,-160Z', '#FF5C7A')
    s.circle(0, 0, 32, '#36B4F2', '#7A8CD6', 10); s.ellipse(-10, -10, 9, 6, '#fff')
    s.add('</g>')
    f = hill(s, 1760, 50, 2, '#9A5BE8', '#6A34BC', rim='#F0D0FF')
    f2 = hill(s, 2010, 44, 4.6, '#6E3BC8', '#3E1C86', rim='#E6C8FF')
    for ff, xs in ((f, ((160, 60), (520, 38), (900, 74))), (f2, ((300, 70), (640, 46), (930, 58)))):
        for x, r in xs:
            s.ellipse(x, ff(x) + 90, r * 1.3, r * .5, '#2B1266', extra='opacity=".45"')
            s.path(f'M{x - r * 1.3},{ff(x) + 90} a{r * 1.3},{r * .5} 0 0 0 {r * 2.6},0', 'none', '#fff', 6, 'opacity=".35"')
    return s


ART = {
    'nav_home': icon_home,
    'nav_scan': icon_scan, 'nav_vault': icon_vault, 'nav_sets': icon_sets, 'nav_pet': icon_pet, 'nav_settings': icon_settings,
    'star': icon_star, 'duel': icon_duel, 'towers': icon_towers, 'gift': icon_gift, 'balloon': balloon,
    'chest': chest_closed, 'chest_open': chest_open,
    'world_pradera': world_pradera, 'world_playa': world_playa, 'world_dulce': world_dulce,
    'world_cristal': world_cristal, 'world_espacio': world_espacio,
}

JS = """
const { chromium } = require('playwright');
const fs = require('fs');
(async () => {
  const jobs = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
  const b = await chromium.launch();
  const p = await b.newPage();
  for (const j of jobs) {
    await p.setViewportSize({ width: j.w, height: j.h });
    await p.setContent('<style>*{margin:0}svg{display:block}</style>' + fs.readFileSync(j.svg, 'utf8'));
    await p.screenshot({ path: j.png, omitBackground: true });
  }
  await b.close();
})();
"""


def main():
    names = sys.argv[1:] or list(ART)
    os.makedirs(OUT, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        jobs = []
        for n in names:
            s = ART[n]()
            base = os.path.join(tmp, n)
            with open(base + '.svg', 'w') as f:
                f.write(s.text())
            jobs.append({'svg': base + '.svg', 'png': base + '.png', 'w': s.w, 'h': s.h})
        with open(os.path.join(tmp, 'jobs.json'), 'w') as f:
            json.dump(jobs, f)
        with open(os.path.join(tmp, 'render.js'), 'w') as f:
            f.write(JS)
        subprocess.run(['node', os.path.join(tmp, 'render.js'), os.path.join(tmp, 'jobs.json')], check=True)
        for n, j in zip(names, jobs):
            im = Image.open(j['png'])
            world = n.startswith('world_')
            im = im.convert('RGB' if world else 'RGBA')
            im.save(os.path.join(OUT, n + '.webp'), 'WEBP', quality=84 if world else 92, method=6)
            print(n, im.size, os.path.getsize(os.path.join(OUT, n + '.webp')) // 1024, 'KB')


if __name__ == '__main__':
    main()
