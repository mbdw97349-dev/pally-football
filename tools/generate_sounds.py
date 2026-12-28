#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Synthesizes all stadium sounds and menu music for Play Football 2026.

Pure numpy synthesis: no copyrighted recordings.
44.1 kHz, 16-bit mono WAV, written to app/src/main/res/raw/.
Run from the repo root:
    python3 tools/generate_sounds.py
"""
import os
import wave
import numpy as np

SR = 44100
OUT = os.path.join("app", "src", "main", "res", "raw")


def write_wav(name, x, gain=0.9):
    os.makedirs(OUT, exist_ok=True)
    x = np.asarray(x, dtype=np.float64)
    peak = np.max(np.abs(x)) + 1e-9
    x = x / peak * gain
    pcm = (np.clip(x, -1.0, 1.0) * 32767).astype(np.int16)
    path = os.path.join(OUT, name)
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    secs = len(pcm) / SR
    print(f"{name}: {secs:.2f}s, {os.path.getsize(path) // 1024} KB")


def noise(n, rng):
    return rng.standard_normal(n)


def fft_filter(x, kind, freq, order=6.0):
    n = len(x)
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(n, 1.0 / SR)
    f = np.maximum(f, 1e-6)
    if kind == "lp":
        w = 1.0 / (1.0 + (f / freq) ** order)
    elif kind == "hp":
        w = 1.0 / (1.0 + (freq / f) ** order)
    else:
        lo, hi = freq
        w = (1.0 / (1.0 + (lo / f) ** order)) / (1.0 + (f / hi) ** order)
    return np.fft.irfft(spec * w, n)


def bp(x, lo, hi, order=6.0):
    return fft_filter(x, "band", (lo, hi), order)


def smooth(x, sec):
    k = max(1, int(SR * sec))
    ker = np.ones(k) / k
    return np.convolve(x, ker, mode="same")


def undulation(n, rng, hz, depth=0.4, smooth_sec=0.4):
    pts = max(4, int(n / SR * hz) + 2)
    ctrl = rng.uniform(0.0, 1.0, pts)
    env = np.interp(np.linspace(0, pts - 1, n), np.arange(pts), ctrl)
    env = smooth(env, smooth_sec)
    env = env - env.min()
    env = env / (env.max() + 1e-9)
    return (1.0 - depth) + depth * env


def babble(n, rng, bands, syl_hz=4.5):
    out = np.zeros(n)
    for lo, hi in bands:
        comp = bp(noise(n, rng), lo, hi)
        m = bp(noise(n, rng), syl_hz * 0.5, syl_hz * 2.2, 4.0)
        m = (m - m.min()) / (m.max() - m.min() + 1e-9)
        out += comp * (0.35 + 0.65 * m)
    return out


def loopify(x, fade_sec=0.15):
    f = int(SR * fade_sec)
    if f * 2 >= len(x):
        return x
    ramp = np.linspace(0.0, 1.0, f)
    head = x[:f] * ramp + x[-f:] * (1.0 - ramp)
    return np.concatenate([head, x[f:-f]])


def claps(n, rng, bpm=112, gain=0.5):
    out = np.zeros(n)
    period = int(SR * 60.0 / bpm / 2)
    cl = int(SR * 0.03)
    env = np.exp(-np.linspace(0, 6, cl))
    for start in range(0, n - cl, period):
        burst = bp(noise(cl, rng), 900, 3800) * env * rng.uniform(0.5, 1.0)
        s = int(max(0, start + int(rng.integers(-160, 160))))
        e = min(n, s + cl)
        if s < n:
            out[s:e] += burst[:e - s] * gain
    return out


def crowd_loop(seed=11, duration=3.4):
    rng = np.random.default_rng(seed)
    n = int(SR * duration) + int(SR * 0.15)
    rumble = bp(noise(n, rng), 55, 280, 4.0) * 0.9
    voices = babble(n, rng, [(260, 720), (720, 1650), (1650, 3300)], 4.3) * 0.75
    air = bp(noise(n, rng), 3200, 7500) * 0.16
    base = rumble + voices + air
    base *= undulation(n, rng, 0.45, 0.45)
    base *= undulation(n, rng, 1.7, 0.22)
    cheer = np.zeros(n)
    t = float(rng.uniform(0.25, 0.8))
    while t < duration - 0.9:
        cl_n = int(SR * rng.uniform(0.5, 0.9))
        i0 = int(t * SR)
        if i0 + cl_n < n:
            w = np.sin(np.linspace(0, np.pi, cl_n)) ** 2
            cheer[i0:i0 + cl_n] += bp(noise(cl_n, rng), 450, 2600) * w * rng.uniform(0.22, 0.45)
        t += float(rng.uniform(1.2, 2.1))
    return loopify(base + cheer)


def crowd_excited(seed=21, duration=3.4):
    rng = np.random.default_rng(seed)
    n = int(SR * duration) + int(SR * 0.15)
    rumble = bp(noise(n, rng), 55, 330) * 0.9
    voices = babble(n, rng, [(300, 780), (780, 1800), (1800, 3600)], 5.6)
    air = bp(noise(n, rng), 3000, 8000) * 0.24
    t = np.arange(n) / SR
    chant = (np.sin(2 * np.pi * 165 * t) + 0.5 * np.sin(2 * np.pi * 220 * t) + 0.3 * np.sin(2 * np.pi * 330 * t))
    chant *= (0.45 + 0.55 * np.abs(np.sin(np.pi * (112 / 60 / 2) * t)))
    chant = bp(chant + 0.3 * noise(n, rng), 120, 900) * 0.35
    clap = claps(n, rng, 112, 0.45)
    base = rumble + voices + air
    base *= undulation(n, rng, 0.65, 0.35)
    return loopify(base * 0.8 + chant + clap)


def roar(seed=31, duration=2.6):
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    env = np.ones(n)
    a = int(SR * 0.16)
    r = int(SR * 0.95)
    env[:a] = np.linspace(0, 1, a) ** 1.5
    env[-r:] = np.linspace(1, 0, r) ** 1.7
    voices = babble(n, rng, [(250, 700), (700, 1800), (1800, 4200)], 6.2)
    hi = bp(noise(n, rng), 500, 5200)
    body = (voices * 0.95 + hi * 0.5) * env
    cheer = bp(noise(n, rng), 1500, 7500) * (env ** 0.7) * 0.45
    dry = body + cheer
    out = dry.copy()
    for ms, g in ((90, 0.45), (210, 0.30), (390, 0.20), (620, 0.12)):
        d = int(SR * ms / 1000.0)
        if d < n:
            echo = bp(np.concatenate([np.zeros(d), dry])[:n], 150, 2600) * g
            out += echo
    tail = int(SR * 0.25)
    out[-tail:] *= np.linspace(1, 0, tail)
    return out


def ooh(seed=41):
    rng = np.random.default_rng(seed)
    n = int(SR * 0.95)
    t = np.arange(n) / SR
    env = np.sin(np.pi * np.clip(t / 0.95, 0, 1)) ** 1.3
    v = bp(noise(n, rng), 250, 850) + bp(noise(n, rng), 850, 2200) * 0.5
    return v * env


def boo(seed=51):
    rng = np.random.default_rng(seed)
    n = int(SR * 1.25)
    t = np.arange(n) / SR
    env = np.sin(np.pi * np.clip(t / 1.25, 0, 1)) ** 1.1
    low = bp(noise(n, rng), 70, 260)
    mid = bp(noise(n, rng), 260, 750) * 0.7
    wob = 0.75 + 0.25 * np.sin(2 * np.pi * 3.2 * t + rng.uniform(0, 6.28))
    return (low + mid) * wob * env


def whistle(seed=61):
    rng = np.random.default_rng(seed)
    n = int(SR * 0.55)
    t = np.arange(n) / SR
    f1 = 2750 + 60 * np.sin(2 * np.pi * 26 * t)
    f2 = 2990 + 40 * np.sin(2 * np.pi * 31 * t)
    tone = np.sin(2 * np.pi * np.cumsum(f1) / SR) + 0.7 * np.sin(2 * np.pi * np.cumsum(f2) / SR)
    breath = bp(noise(n, rng), 1800, 5200) * 0.15
    env = np.ones(n)
    a = int(SR * 0.015)
    r = int(SR * 0.06)
    env[:a] = np.linspace(0, 1, a)
    env[-r:] = np.linspace(1, 0, r)
    return (tone * 0.6 + breath) * env


def kick(seed=71):
    rng = np.random.default_rng(seed)
    n = int(SR * 0.13)
    t = np.arange(n) / SR
    freq = 150 * np.exp(-t * 28) + 48
    thump = np.sin(2 * np.pi * np.cumsum(freq) / SR) * np.exp(-t * 26)
    click = noise(n, rng) * np.exp(-t * 220) * 0.6
    x = thump + click
    a = int(SR * 0.003)
    x[:a] *= np.linspace(0, 1, a)
    return x


def music_loop(seed=81, duration=8.0):
    """Upbeat sports theme loop in C major: pad chords, arpeggio, bass, drums."""
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    bpm = 120.0
    beat = 60.0 / bpm
    bar = beat * 4
    chords = [
        (261.63, 329.63, 392.00),
        (220.00, 261.63, 329.63),
        (174.61, 220.00, 261.63),
        (196.00, 246.94, 293.66),
    ]
    t = np.arange(n) / SR
    bar_idx = (t // bar).astype(int) % 4
    out = np.zeros(n)
    for ci, c in enumerate(chords):
        mask = bar_idx == ci
        for f in c:
            out[mask] += np.sin(2 * np.pi * f * t[mask]) * 0.16
            out[mask] += np.sin(2 * np.pi * f * 2 * t[mask]) * 0.05
            out[mask] += np.sin(2 * np.pi * (f / 2) * t[mask]) * 0.20 * np.exp(-((t[mask] % beat) / beat) * 3.0)
        note_idx = (t[mask] / (beat / 2)).astype(int) % 3
        arp_f = np.where(note_idx == 0, c[0] * 2, np.where(note_idx == 1, c[2] * 2, c[1] * 2))
        arp_env = np.exp(-((t[mask] % (beat / 2)) / (beat / 2)) * 4.0)
        out[mask] += np.sin(2 * np.pi * arp_f * t[mask]) * 0.14 * arp_env
    for b in range(int(duration / beat)):
        start = int(b * beat * SR)
        if b % 2 == 0:
            k = int(SR * 0.12)
            tt = np.arange(k) / SR
            freq = 120 * np.exp(-tt * 30) + 45
            kick_s = np.sin(2 * np.pi * np.cumsum(freq) / SR) * np.exp(-tt * 18) * 0.5
            e = min(n, start + k)
            out[start:e] += kick_s[:e - start]
        else:
            k = int(SR * 0.10)
            tt = np.arange(k) / SR
            sn = bp(noise(k, rng) * np.exp(-tt * 45) * 0.22, 900, 6000)
            e = min(n, start + k)
            out[start:e] += sn[:e - start]
        h = int(SR * 0.03)
        ht = np.arange(h) / SR
        hat = bp(noise(h, rng) * np.exp(-ht * 120) * 0.10, 6000, 11000)
        e = min(n, start + h)
        out[start:e] += hat[:e - start]
    out = bp(out, 40, 12000)
    return loopify(out, 0.01)


def main():
    write_wav("crowd_loop.wav", crowd_loop(), gain=0.5)
    write_wav("crowd_excited.wav", crowd_excited(), gain=0.62)
    write_wav("roar.wav", roar(), gain=0.95)
    write_wav("ooh.wav", ooh(), gain=0.62)
    write_wav("boo.wav", boo(), gain=0.58)
    write_wav("whistle.wav", whistle(), gain=0.78)
    write_wav("kick.wav", kick(), gain=0.86)
    write_wav("music_loop.wav", music_loop(), gain=0.72)


if __name__ == "__main__":
    main()
