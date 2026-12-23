#!/usr/bin/env python3
"""Synthesises the missile, sword and thruster sounds (original, no samples). Run after make_xo16_sounds.py, from the project root."""
import json
import numpy as np
import make_xo16_sounds as base
from make_xo16_sounds import t_axis, noise, fft_filter, env_exp, ring, finish, SR

base.OUT = 'src/main/resources/assets/titans/sounds/arsenal'


def swell(t, rise, fall):
    return np.clip(t / rise, 0, 1) ** 1.5 * np.exp(-np.maximum(t - rise, 0) / fall)


def pod_open():
    t = t_axis(0.5)
    x = sum(ring(t, 1300 + 170 * k, 0.018, 0.035 * k, 0.5) for k in range(6))
    x += fft_filter(noise(len(t)), 400, 3000) * swell(t, 0.05, 0.10) * 0.4 + ring(t, 180, 0.08, 0, 0.6)
    return finish(x, 0.8, 1.3)


def rocket_launch(v):
    t = t_axis(1.3)
    n = len(t)
    pop = np.sin(2 * np.pi * np.cumsum(55 + 150 * np.exp(-t / 0.03)) / SR) * env_exp(t, 0.09) * 1.5
    hiss = fft_filter(noise(n), 700 + 60 * v, 6500) * swell(t, 0.03, 0.30) * 0.9
    roar = fft_filter(noise(n), 90, 800) * swell(t, 0.10, 0.42) * 1.2
    return finish(pop + hiss + roar * (1 + 0.3 * np.sin(2 * np.pi * 31 * t)), 0.92, 1.5)


def rocket_motor():
    t = t_axis(1.6)
    n = len(t)
    crackle = fft_filter(noise(n) * (rng_gate(n) * 2.2), 500, 5000) * 0.6
    x = (fft_filter(noise(n), 120, 1500) * 1.1 + crackle) * swell(t, 0.05, 0.55)
    return finish(x, 0.8, 1.3)


def rng_gate(n):
    g = (base.rng.random(n // 90 + 1) > 0.7).astype(float)
    return np.repeat(g, 90)[:n]


def sword_draw():
    t = t_axis(0.9)
    n = len(t)
    scrape = fft_filter(noise(n), 2200, 9000) * swell(t, 0.16, 0.07) * 0.55
    sing = sum(ring(t, f, 0.30, 0.17, a) for f, a in ((1240, .35), (2130, .30), (3370, .2), (4710, .12)))
    clamp = ring(t, 420, 0.04, 0, 0.8) + ring(t, 900, 0.03, 0, 0.4)
    return finish(scrape + sing + clamp, 0.8, 1.2)


def sword_swing():
    t = t_axis(0.75)
    n = len(t)
    env = np.exp(-((t - 0.20) / 0.085) ** 2)
    x = fft_filter(noise(n), 110, 900) * env * 1.6 + fft_filter(noise(n), 1200, 5000) * np.exp(-((t - 0.21) / 0.05) ** 2) * 0.4
    x += np.sin(2 * np.pi * np.cumsum(70 + 60 * env) / SR) * env * 0.7
    return finish(x, 0.9, 1.3)


def sword_hit():
    t = t_axis(1.1)
    x = sum(ring(t, f, d, 0, a) for f, d, a in ((310, .10, 1.0), (740, .16, .7), (1490, .22, .45), (2620, .18, .3), (4130, .1, .18)))
    x += np.sin(2 * np.pi * np.cumsum(48 + 110 * np.exp(-t / 0.04)) / SR) * env_exp(t, 0.13) * 1.6
    x += fft_filter(noise(len(t)), 900) * env_exp(t, 0.02) * 0.9
    return finish(x, 0.95, 1.7)


def thruster():
    t = t_axis(1.1)
    n = len(t)
    thump = np.sin(2 * np.pi * np.cumsum(42 + 90 * np.exp(-t / 0.05)) / SR) * env_exp(t, 0.14) * 1.5
    roar = fft_filter(noise(n), 70, 900) * swell(t, 0.03, 0.26) * 1.4
    jet = fft_filter(noise(n), 1500, 7000) * swell(t, 0.02, 0.18) * 0.55
    return finish(thump + roar + jet, 0.95, 1.6)


def alarm():
    t = t_axis(0.8)
    f = np.where(t % 0.4 < 0.2, 740, 560)
    x = np.sign(np.sin(2 * np.pi * np.cumsum(f) / SR)) * 0.35 + np.sin(2 * np.pi * np.cumsum(f * 2) / SR) * 0.3
    return finish(fft_filter(x, 300, 3200) * np.clip(np.minimum(t, t[-1] - t) / 0.02, 0, 1), 0.6, 1.0)


def vortex_start():
    t = t_axis(0.8)
    x = np.sin(2 * np.pi * np.cumsum(90 + 420 * (t / t[-1]) ** 0.6 + 18 * np.sin(2 * np.pi * 23 * t)) / SR) * swell(t, 0.25, 0.4)
    return finish(x + fft_filter(noise(len(t)), 900, 5000) * swell(t, 0.3, 0.25) * 0.35, 0.75, 1.2)


def vortex_catch():
    t = t_axis(0.32)
    x = np.sin(2 * np.pi * np.cumsum(1500 * np.exp(-t / 0.05) + 260) / SR) * env_exp(t, 0.07) + fft_filter(noise(len(t)), 2000) * env_exp(t, 0.02) * 0.5
    return finish(x, 0.75, 1.3)


def vortex_end():
    t = t_axis(0.7)
    x = np.sin(2 * np.pi * np.cumsum(520 * np.exp(-t / 0.16) + 45) / SR) * env_exp(t, 0.2) * 1.2
    return finish(x + fft_filter(noise(len(t)), 200, 2500) * swell(t, 0.02, 0.16) * 0.7, 0.85, 1.4)


def smoke():
    t = t_axis(1.5)
    n = len(t)
    zap = fft_filter(noise(n) * rng_gate(n) * 2, 1500, 8000) * np.exp(-t / 0.6) * 0.45
    return finish(fft_filter(noise(n), 500, 5200) * swell(t, 0.05, 0.5) + zap, 0.8, 1.2)


def core():
    t = t_axis(1.9)
    x = sum(np.sin(2 * np.pi * np.cumsum(f * (1 + 0.5 * np.clip(t / 1.1, 0, 1) ** 2)) / SR) * a for f, a in ((82, 1), (123, .7), (164, .6), (246, .4), (328, .25)))
    hit = np.sin(2 * np.pi * np.cumsum(45 + 120 * np.exp(-np.maximum(t - 1.1, 0) / 0.05)) / SR) * env_exp(t, 0.25, 1.1) * 2
    return finish(x * np.clip(t / 0.9, 0, 1) ** 1.4 * np.exp(-np.maximum(t - 1.1, 0) / 0.28) * 0.5 + hit, 0.92, 1.4)


def main():
    events = {}
    for name, make in (('pod_open', pod_open), ('rocket_motor', rocket_motor), ('sword_draw', sword_draw), ('sword_swing', sword_swing),
                       ('sword_hit', sword_hit), ('thruster', thruster), ('alarm', alarm), ('vortex_start', vortex_start), ('vortex_catch', vortex_catch),
                       ('vortex_end', vortex_end), ('smoke', smoke), ('core', core)):
        base.write(name, make())
        events[name] = [name]
    for v in range(3):
        base.write(f'rocket_launch{v}', rocket_launch(v))
    events['rocket_launch'] = [f'rocket_launch{v}' for v in range(3)]
    path = 'src/main/resources/assets/titans/sounds.json'
    sounds = json.load(open(path))
    for name, files in events.items():
        sounds[f'arsenal.{name}'] = {'sounds': [{'name': f'titans:arsenal/{f}', 'volume': 1.0, 'attenuation_distance': 48} for f in files]}
    json.dump(sounds, open(path, 'w'), indent=2)


if __name__ == '__main__':
    main()
