#!/usr/bin/env python3
"""Synthesises the sounds that have no recording: the sword block, the Titanfall impact, a Titan footstep, the radio beep,
repair and battery sounds. Run from the project root; writes .ogg files into assets/titans/sounds/arsenal."""
import subprocess, sys, tempfile, os, wave
import numpy as np

SR = 44100
rng = np.random.default_rng(7)
OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'titans', 'sounds', 'arsenal')

def t(seconds):
    return np.arange(int(SR * seconds)) / SR

def env(n, attack=0.002, decay=0.2):
    x = np.arange(n) / SR
    a = np.minimum(1, x / max(attack, 1e-4))
    return a * np.exp(-x / decay)

def noise(seconds):
    return rng.standard_normal(int(SR * seconds))

def lowpass(x, cutoff):
    f = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1 / SR)
    f *= 1 / (1 + (freqs / cutoff) ** 4)
    return np.fft.irfft(f, len(x))

def highpass(x, cutoff):
    return x - lowpass(x, cutoff)

def tone(seconds, freq, decay, amp=1.0, attack=0.001):
    x = t(seconds)
    return amp * np.sin(2 * np.pi * freq * x) * env(len(x), attack, decay)

def sweep(seconds, f0, f1, decay, amp=1.0):
    x = t(seconds)
    f = f0 * (f1 / f0) ** (x / seconds)
    phase = 2 * np.pi * np.cumsum(f) / SR
    return amp * np.sin(phase) * env(len(x), 0.002, decay)

def mix(length, *parts):
    out = np.zeros(int(SR * length))
    for start, p in parts:
        i = int(SR * start)
        out[i:i + len(p)] += p[:len(out) - i]
    return out

def save(name, x, peak_db=-1.0, drive=2.6):
    x = x / (np.max(np.abs(x)) + 1e-9)
    # a soft clip lifts the average level to where the recorded sounds sit, without any hard clipping
    x = np.tanh(drive * x) / np.tanh(drive)
    x = x * 10 ** (peak_db / 20)
    fade = int(SR * 0.01)
    x[-fade:] *= np.linspace(1, 0, fade)
    with tempfile.TemporaryDirectory() as d:
        wav = os.path.join(d, name + '.wav')
        with wave.open(wav, 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes())
        dest = os.path.join(OUT, name + '.ogg')
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '5', dest], check=True)
    print('wrote', name)

# a heavy blade stopped by a blow: a hard strike, a ringing of the steel, a thump underneath
x = t(1.1)
ring = sum(tone(1.1, f, d, a) for f, d, a in [(331, 0.55, 0.8), (884, 0.38, 0.7), (1523, 0.26, 0.55), (2411, 0.18, 0.4), (3790, 0.10, 0.3)])
strike = highpass(noise(0.12), 1500) * env(int(SR * 0.12), 0.0005, 0.02)
thump = sweep(0.3, 130, 48, 0.07, 1.2)
save('sword_block', mix(1.1, (0, ring), (0, strike * 1.4), (0, thump)))

# Titanfall: a crack, a deep boom that falls away, the ground rolling, debris coming down
boom = sweep(2.6, 85, 24, 0.7, 1.3)
roll = lowpass(noise(3.4), 160) * env(int(SR * 3.4), 0.02, 0.9) * 9
crack = highpass(noise(0.25), 900) * env(int(SR * 0.25), 0.0005, 0.05) * 1.2
debris = highpass(noise(2.0), 1800) * env(int(SR * 2.0), 0.4, 0.5) * 0.18
save('titanfall_impact', mix(3.4, (0, boom), (0, roll), (0, crack), (0.15, debris)))

# a Titan foot: weight, a short clank of the plating
thud = sweep(0.55, 62, 28, 0.12, 1.3)
body = lowpass(noise(0.4), 220) * env(int(SR * 0.4), 0.001, 0.09) * 6
clank = sum(tone(0.3, f, d, a) for f, d, a in [(610, 0.05, 0.25), (1430, 0.035, 0.18)])
save('titan_step', mix(0.7, (0, thud), (0, body), (0.01, clank)))

# the pilot's radio: two clean chirps
chirp = np.concatenate([tone(0.07, 1180, 0.05, 0.8, 0.003), np.zeros(int(SR * 0.025)), tone(0.09, 1580, 0.06, 0.8, 0.003)])
save('radio_beep', chirp)

# plating being fixed: hammer blows and a weld hiss
blow = lambda f: tone(0.25, f, 0.05, 1.0, 0.0008) + highpass(noise(0.25), 2500) * env(int(SR * 0.25), 0.0005, 0.012) * 0.6
hiss = highpass(noise(0.5), 4000) * env(int(SR * 0.5), 0.05, 0.25) * 0.25
save('repair', mix(1.0, (0.0, blow(540)), (0.22, blow(620)), (0.46, blow(480)), (0.3, hiss)))

# a battery seated: a rising charge, a heavy latch
whine = sweep(0.6, 180, 1500, 0.55, 0.5) * np.linspace(0.2, 1, int(SR * 0.6))
latch = tone(0.2, 240, 0.05, 1.2, 0.0005) + highpass(noise(0.2), 2000) * env(int(SR * 0.2), 0.0005, 0.02)
pulse = tone(0.5, 880, 0.2, 0.4, 0.01)
save('battery', mix(1.0, (0, whine), (0.55, latch), (0.62, pulse)))
