#!/usr/bin/env python3
"""Paints the XO-16 muzzle flash and tracer sprites. Usage: python tools/make_flash_textures.py (needs NumPy, Pillow)."""
import numpy as np
from PIL import Image

OUT = 'src/main/resources/assets/titans/textures/effect/'
rng = np.random.default_rng(7274)


def noise(h, w, cells):
    total = np.zeros((h, w))
    for k in range(5):
        c = cells * 2 ** k
        grid = np.asarray(Image.fromarray((rng.random((c, c)) * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)) / 255
        total += grid * 0.5 ** k
    return total / 1.94


def fire(heat, name):
    """heat 0..1 -> colour from deep orange through yellow to white, alpha follows the heat"""
    heat = np.clip(heat, 0, 1)
    stops = [0, .25, .5, .75, 1]
    rgb = [np.interp(heat, stops, c) for c in ([200, 255, 255, 255, 255], [60, 120, 190, 236, 255], [10, 24, 70, 170, 240])]
    alpha = np.clip(heat * 1.9, 0, 1) ** 1.25 * 255
    Image.fromarray(np.dstack(rgb + [alpha]).astype(np.uint8), 'RGBA').save(OUT + name)


# plume seen from the side: muzzle at the left edge, torn tongues of fire to the right
h, w = 128, 256
y, x = np.mgrid[0:h, 0:w]
u, v = x / (w - 1), (y / (h - 1) - 0.5) * 2
n = noise(h, w, 5)
width = 0.62 * np.sin(np.pi * np.clip(u * 0.93 + 0.07, 0, 1) ** 0.55) * (1 - u) ** 0.35 + 0.02
body = 1 - np.abs(v + (n - .5) * 0.35 * u) / (width * (0.65 + 0.7 * n))
fire(np.clip(body, 0, 1) * (1.25 - u * 0.85) * (0.75 + 0.6 * n) * np.clip(u / 0.05, 0, 1) * np.clip((1 - u) / 0.25, 0, 1), 'flash_plume.png')

# burst seen down the barrel: hot core, uneven rays like the vents of a muzzle brake
s = 128
y, x = np.mgrid[0:s, 0:s]
a, b = (x / (s - 1) - .5) * 2, (y / (s - 1) - .5) * 2
r, t = np.hypot(a, b), np.arctan2(b, a)
rays = 0.26 + 0.40 * np.abs(np.cos(2.5 * t + .4)) ** 5 + 0.24 * np.abs(np.cos(4 * t + 1.1)) ** 9
heat = np.clip(1 - r / (rays * (0.8 + 0.5 * noise(s, s, 6))), 0, 1) ** 0.8 + 0.9 * np.exp(-(r / 0.16) ** 2)
fire(heat * np.clip((1 - r) / 0.2, 0, 1), 'flash_burst.png')

# soft halo and the cross-section of a tracer
glow = np.clip(np.exp(-(r / 0.38) ** 2) - np.exp(-(1 / 0.38) ** 2), 0, 1) * np.clip((1 - r) / 0.15, 0, 1)
Image.fromarray(np.dstack([np.full_like(r, 255)] * 3 + [glow * 255]).astype(np.uint8), 'RGBA').save(OUT + 'glow.png')

# the vortex: a spiral of light drawn into a bright eye
s = 256
y, x = np.mgrid[0:s, 0:s]
a, b = (x / (s - 1) - .5) * 2, (y / (s - 1) - .5) * 2
r, t = np.hypot(a, b), np.arctan2(b, a)
swirl = t + 3.4 * np.log(np.maximum(r, 0.03))
arms = (0.5 + 0.5 * np.cos(5 * swirl)) ** 3 * 0.75 + (0.5 + 0.5 * np.cos(11 * swirl + 1.3)) ** 6 * 0.45
arms *= 0.65 + 0.7 * noise(s, s, 7)
body = arms * np.clip((1 - r) / 0.22, 0, 1) * np.clip(r / 0.16, 0, 1) ** 0.6
rim = np.exp(-((r - 0.86) / 0.035) ** 2) * 0.55
eye = np.exp(-(r / 0.17) ** 2) * 1.1
v = np.clip(body + rim + eye, 0, 1)
rgb = [np.interp(v, [0, .35, .7, 1], c) for c in ([20, 60, 150, 240], [90, 160, 226, 252], [210, 255, 255, 255])]
Image.fromarray(np.dstack(rgb + [np.clip(v * 1.25, 0, 1) * 255]).astype(np.uint8), 'RGBA').save(OUT + 'vortex.png')
