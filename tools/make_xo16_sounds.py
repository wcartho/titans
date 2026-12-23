#!/usr/bin/env python3
"""Synthesises the XO-16 sound set (original, no samples) into src/main/resources/assets/titans/sounds/xo16/*.ogg.

Needs NumPy and ffmpeg. Run from the project root: python tools/make_xo16_sounds.py
"""
import json, os, subprocess, tempfile, wave
import numpy as np

SR = 44100
OUT = 'src/main/resources/assets/titans/sounds/xo16'
rng = np.random.default_rng(16)


def t_axis(seconds):
    return np.arange(int(SR * seconds)) / SR


def noise(n):
    return rng.standard_normal(n)


def fft_filter(x, lo=None, hi=None):
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    mask = np.ones_like(f)
    if lo:
        mask *= 1 / (1 + (lo / np.maximum(f, 1)) ** 4)
    if hi:
        mask *= 1 / (1 + (f / hi) ** 4)
    return np.fft.irfft(spec * mask, len(x))


def env_exp(t, tau, delay=0.0):
    e = np.exp(-np.maximum(t - delay, 0) / tau)
    e[t < delay] = 0
    return e


def ring(t, freq, tau, delay=0.0, amp=1.0):
    return amp * np.sin(2 * np.pi * freq * (t - delay)) * env_exp(t, tau, delay)


def finish(x, peak=0.92, drive=1.6):
    x = np.tanh(x * drive)
    x = x / (np.max(np.abs(x)) + 1e-9) * peak
    fade = int(SR * 0.004)
    x[-fade:] *= np.linspace(1, 0, fade)
    return x


def shot(variant):
    t = t_axis(0.75)
    n = len(t)
    f0 = 170 + variant * 12
    sweep = 38 + (f0 - 38) * np.exp(-t / 0.045)
    phase = 2 * np.pi * np.cumsum(sweep) / SR
    thump = np.sin(phase) * env_exp(t, 0.11) * 1.6
    crack = fft_filter(noise(n), lo=1600) * env_exp(t, 0.010) * 1.1
    body = fft_filter(noise(n), lo=180, hi=2200) * env_exp(t, 0.055) * 0.9
    tail = fft_filter(noise(n), lo=60, hi=700) * env_exp(t, 0.26, 0.01) * 0.55
    clank = sum(ring(t, f * (1 + 0.04 * variant), 0.022, 0.012, a) for f, a in ((1850, .25), (2700, .18), (3500, .12)))
    echo = fft_filter(noise(n), lo=100, hi=900) * env_exp(t, 0.18, 0.09) * 0.22
    return finish(thump + crack + body + tail + clank + echo)


def spin(up):
    t = t_axis(0.55 if up else 1.2)
    n = len(t)
    prog = t / t[-1]
    freq = (55 + 300 * prog ** 1.4) if up else (330 * (1 - prog) ** 1.5 + 40)
    phase = 2 * np.pi * np.cumsum(freq) / SR
    tone = (np.sin(phase) + 0.4 * np.sin(2 * phase) + 0.2 * np.sin(3 * phase))
    whir = fft_filter(noise(n), lo=300, hi=2600) * (0.25 + 0.5 * (prog if up else 1 - prog))
    gear = np.sin(2 * np.pi * np.cumsum(freq * 9) / SR) * 0.06
    amp = (prog ** 0.8) if up else (1 - prog) ** 0.7
    x = (tone * 0.7 + whir + gear) * amp * 0.9
    if up:
        x *= np.minimum(1, (1 - prog) * 14 + 0.25)
    return finish(x, 0.7, 1.1)


def clack(freqs, tau=0.03, thump=0.0, grit=0.5, length=0.35):
    t = t_axis(length)
    x = sum(ring(t, f, tau, 0.0, a) for f, a in freqs)
    x = x + fft_filter(noise(len(t)), lo=900) * env_exp(t, 0.006) * grit
    if thump:
        x = x + np.sin(2 * np.pi * (60 + 40 * np.exp(-t / 0.03)) * t) * env_exp(t, 0.06) * thump
    return finish(x, 0.85, 1.4)


def dry():
    return clack([(2100, 0.5), (3300, 0.3)], 0.012, 0.25, 0.6, 0.2)


def mag_release():
    return clack([(1500, 0.6), (2400, 0.4), (3100, 0.2)], 0.02, 0.2, 0.5, 0.25)


def mag_drop():
    t = t_axis(0.7)
    x = sum(ring(t, f, 0.04, d, a) for f, a, d in ((420, .8, 0), (900, .5, 0.0), (1300, .35, 0.0), (700, .5, 0.17), (1700, .3, 0.17), (500, .35, 0.3)))
    x = x + fft_filter(noise(len(t)), lo=300, hi=3000) * (env_exp(t, 0.03) + 0.5 * env_exp(t, 0.03, 0.17) + 0.3 * env_exp(t, 0.03, 0.3)) * 0.6
    x = x + np.sin(2 * np.pi * 70 * t) * env_exp(t, 0.1) * 0.6
    return finish(x, 0.85, 1.5)


def mag_in():
    t = t_axis(0.5)
    whoosh = fft_filter(noise(len(t)), lo=200, hi=1800) * np.sin(np.pi * np.clip(t / 0.18, 0, 1)) ** 2 * (t < 0.18) * 0.5
    hit = sum(ring(t, f, 0.05, 0.18, a) for f, a in ((380, .9), (820, .6), (1500, .35), (2300, .2)))
    thud = np.sin(2 * np.pi * (80 + 60 * np.exp(-(t - 0.18) / 0.03)) * t) * env_exp(t, 0.09, 0.18) * 1.2
    latch = ring(t, 2600, 0.015, 0.25, 0.5) + ring(t, 3400, 0.01, 0.25, 0.3)
    return finish(whoosh + hit + thud + latch, 0.9, 1.5)


def charge_pull():
    t = t_axis(0.5)
    x = np.zeros_like(t)
    for k in range(7):
        d = 0.03 + k * 0.045
        x += ring(t, 1700 + 120 * k, 0.012, d, 0.4)
    x += fft_filter(noise(len(t)), lo=500, hi=4000) * np.clip(t / 0.35, 0, 1) * (t < 0.35) * 0.18
    x += ring(t, 220, 0.12, 0.0, 0.3)
    return finish(x, 0.8, 1.3)


def charge_release():
    t = t_axis(0.45)
    x = ring(t, 900, 0.035, 0.0, 0.9) + ring(t, 1800, 0.025, 0.0, 0.5) + ring(t, 2900, 0.02, 0.0, 0.3)
    x += ring(t, 140, 0.12, 0.0, 0.9) + fft_filter(noise(len(t)), lo=800) * env_exp(t, 0.008) * 0.6
    x += ring(t, 3300, 0.01, 0.07, 0.25) + ring(t, 2100, 0.02, 0.12, 0.2)
    return finish(x, 0.9, 1.5)


def servo():
    t = t_axis(0.9)
    lfo = 1 + 0.25 * np.sin(2 * np.pi * 7 * t)
    x = fft_filter(noise(len(t)), lo=350, hi=1500) * np.sin(np.pi * np.clip(t / t[-1], 0, 1)) * 0.8 * lfo
    x += np.sin(2 * np.pi * np.cumsum(110 + 90 * np.sin(np.pi * t / t[-1])) / SR) * np.sin(np.pi * t / t[-1]) * 0.25
    return finish(x, 0.6, 1.1)


def write(name, x):
    os.makedirs(OUT, exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        path = f.name
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', path, '-c:a', 'libvorbis', '-q:a', '5', f'{OUT}/{name}.ogg'], check=True)
    os.unlink(path)


def main():
    events = {}
    for i in range(4):
        write(f'shot{i}', shot(i))
    events['shot'] = [f'titans:xo16/shot{i}' for i in range(4)]
    write('spin_up', spin(True)); events['spin_up'] = ['titans:xo16/spin_up']
    write('spin_down', spin(False)); events['spin_down'] = ['titans:xo16/spin_down']
    write('dry', dry()); events['dry'] = ['titans:xo16/dry']
    write('mag_release', mag_release()); events['mag_release'] = ['titans:xo16/mag_release']
    write('mag_drop', mag_drop()); events['mag_drop'] = ['titans:xo16/mag_drop']
    write('mag_in', mag_in()); events['mag_in'] = ['titans:xo16/mag_in']
    write('charge_pull', charge_pull()); events['charge_pull'] = ['titans:xo16/charge_pull']
    write('charge_release', charge_release()); events['charge_release'] = ['titans:xo16/charge_release']
    write('servo', servo()); events['servo'] = ['titans:xo16/servo']
    sounds = {f'xo16.{k}': {'sounds': [{'name': n, 'volume': 1.0, 'attenuation_distance': 48 if k in ('shot',) else 24} for n in v]}
              for k, v in events.items()}
    json.dump(sounds, open('src/main/resources/assets/titans/sounds.json', 'w'), indent=2)
    print('wrote', len(events), 'events')


if __name__ == '__main__':
    main()
