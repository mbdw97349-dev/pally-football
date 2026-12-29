#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Synthesizes all stadium sounds and menu music for Play Football 2026.

Pure numpy synthesis: no copyrighted recordings.
44.1 kHz, 16-bit WAV. The crowd layers are stereo for width, the one-shot
cues are mono. Written to app/src/main/res/raw/.
Run from the repo root:
    python3 tools/generate_sounds.py
"""
import os
import wave
import numpy as np

SR = 44100
OUT = os.path.join("app", "src", "main", "res", "raw")

# Vowel formant tables (F1, F2, F3 in Hz) for a human-ish voice.
VOWELS = [
    (730.0, 1090.0, 2440.0),  # a
    (530.0, 1840.0, 2480.0),  # e
    (570.0, 840.0, 2410.0),   # o
    (300.0, 870.0, 2240.0),   # u
    (660.0, 1720.0, 2410.0),  # ae
    (440.0, 1020.0, 2240.0),  # uh
]


def finalize(x, gain=0.9, rms_db=None):
    """Normalise to [rms_db] when given (soft-limiting the rare peaks above
    70% of the ceiling), else peak-normalise to [gain]."""
    if rms_db is None:
        return x / (np.max(np.abs(x)) + 1e-9) * gain
    cur = 20.0 * np.log10(rms(x) + 1e-9)
    x = x * (10.0 ** ((rms_db - cur) / 20.0))
    ceil = float(gain)
    knee = 0.7 * ceil
    a = np.abs(x)
    over = a > knee
    if np.any(over):
        x = np.where(over, np.sign(x) * (knee + (ceil - knee) * np.tanh((a - knee) / (ceil - knee))), x)
    return x


def write_wav(name, x, gain=0.9, rms_db=None):
    os.makedirs(OUT, exist_ok=True)
    x = np.asarray(x, dtype=np.float64)
    if x.ndim == 1:
        x = x[:, None]
    x = finalize(x, gain, rms_db)
    pcm = (np.clip(x, -1.0, 1.0) * 32767).astype(np.int16)
    path = os.path.join(OUT, name)
    with wave.open(path, "wb") as w:
        w.setnchannels(x.shape[1])
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    secs = x.shape[0] / SR
    level = 20 * np.log10(np.sqrt(np.mean(x ** 2)) + 1e-9)
    print(f"{name}: {secs:.2f}s, {os.path.getsize(path) // 1024} KB, rms {level:.1f} dB, ch {x.shape[1]}")


def noise(n, rng):
    return rng.standard_normal(n)


def rms(x):
    return float(np.sqrt(np.mean(np.square(x))) + 1e-12)


def norm_rms(x, level=1.0):
    return x / rms(x) * level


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


def shape(x, env_fn):
    n = len(x)
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(n, 1.0 / SR)
    return np.fft.irfft(spec * env_fn(f), n)


def smooth(x, sec):
    k = max(1, int(SR * sec))
    ker = np.ones(k) / k
    return np.convolve(x, ker, mode="same")


def sway(n, rng, hz=0.2, depth=0.35, smooth_sec=0.5):
    pts = max(4, int(n / SR * hz) + 2)
    ctrl = rng.uniform(0.0, 1.0, pts)
    env = np.interp(np.linspace(0, pts - 1, n), np.arange(pts), ctrl)
    env = smooth(env, smooth_sec)
    env = env - env.min()
    env = env / (env.max() + 1e-9)
    return (1.0 - depth) + depth * env


def pan_gains(pan):
    ang = (float(np.clip(pan, -1.0, 1.0)) + 1.0) * (np.pi / 4.0)
    return float(np.cos(ang)), float(np.sin(ang))


def formant_env(f, formants, tilt=0.55, floor=0.02):
    ff = np.maximum(f, 25.0)
    w = np.full_like(ff, floor, dtype=np.float64)
    for fc, g, bw in formants:
        w += g * np.exp(-0.5 * (np.log2(ff / fc) / bw) ** 2)
    w *= 1.0 / (1.0 + (ff / 700.0) ** tilt)
    w *= 1.0 / (1.0 + (ff / 9000.0) ** 4)
    return w


def make_formants(rng, female, bright=1.0):
    base = VOWELS[int(rng.integers(0, len(VOWELS)))]
    sc = (1.14 if female else 0.94) * rng.uniform(0.93, 1.07)
    return [
        (base[0] * sc, 1.0, 0.26),
        (base[1] * sc, 0.68 * bright, 0.20),
        (base[2] * sc, 0.30 * bright, 0.16),
    ]


def voice_line(n, rng, f0, formants, syll_hz=4.0, phrase=(0.35, 1.4),
               pause=(0.05, 0.6), breath=0.18, contour=None):
    """One anonymous crowd voice: saw-ish glottal source shaped by vowel
    formants and gated by a random syllable rhythm."""
    t = np.arange(n) / SR
    drift = np.zeros(n)
    for _ in range(3):
        drift += np.sin(2 * np.pi * rng.uniform(0.12, 0.5) * t + rng.uniform(0, 6.283)) * rng.uniform(0.008, 0.025)
    vib = np.sin(2 * np.pi * rng.uniform(4.2, 5.8) * t + rng.uniform(0, 6.283)) * 0.008
    f = f0 * (1.0 + drift + vib)
    if contour is not None:
        f = f * contour
    phase = np.cumsum(f) / SR
    saw = 2.0 * (phase - np.floor(phase + 0.5))
    src = saw + breath * noise(n, rng)

    env = np.zeros(n)
    pos = 0.0
    dur = n / SR
    while pos < dur:
        on = rng.uniform(*phrase)
        s = int(pos * SR)
        e = min(n, s + int(on * SR))
        if e > s:
            seg = e - s
            tt = np.arange(seg) / SR
            rate = syll_hz * rng.uniform(0.8, 1.25)
            syl = 0.5 + 0.5 * np.sin(2 * np.pi * rate * tt + rng.uniform(0, 6.283))
            syl = syl ** rng.uniform(0.8, 1.6)
            fe = min(int(0.025 * SR), seg // 3)
            if fe > 0:
                ramp = np.linspace(0.0, 1.0, fe)
                syl[:fe] *= ramp
                syl[-fe:] *= ramp[::-1]
            env[s:e] = syl * rng.uniform(0.55, 1.0)
        pos += on + rng.uniform(*pause)

    x = shape(src * env, lambda fq: formant_env(fq, formants))
    return norm_rms(x)


def crowd_voices(n, rng, count, f_lo, f_hi, gain=1.0, syll_hz=3.8,
                 female_frac=0.42, bright=1.0, shout=0.0):
    buf = np.zeros((n, 2))
    for _ in range(count):
        female = rng.random() < female_frac
        if female:
            f0 = rng.uniform(max(f_lo, 150.0), max(f_hi, 185.0) + 65.0)
        else:
            f0 = rng.uniform(f_lo, min(f_hi, 180.0))
        fm = make_formants(rng, female, bright)
        contour = None
        if shout > 0.0:
            tt = np.arange(n) / SR
            span = max(tt[-1], 1e-6)
            contour = 1.0 + shout * np.clip(tt / (span * 0.35), 0.0, 1.0)
        x = voice_line(n, rng, f0, fm, syll_hz=syll_hz * rng.uniform(0.8, 1.2),
                       phrase=(0.3, 1.5), pause=(0.04, 0.55), contour=contour)
        pan = rng.uniform(-0.95, 0.95)
        gl, gr = pan_gains(pan)
        itd = int(abs(pan) * 0.0005 * SR)
        if pan > 0.12:
            buf[itd:, 0] += x[:n - itd] * gl * gain
            buf[:, 1] += x * gr * gain
        elif pan < -0.12:
            buf[:, 0] += x * gl * gain
            buf[itd:, 1] += x[:n - itd] * gr * gain
        else:
            buf[:, 0] += x * gl * gain
            buf[:, 1] += x * gr * gain
    return buf


def wash(n, rng, lo=80.0, hi=4200.0, tilt=0.5):
    def env(f):
        ff = np.maximum(f, 20.0)
        w = (1.0 / (1.0 + (lo / ff) ** 2.0)) / (1.0 + (ff / hi) ** 2.0)
        w *= 1.0 / (1.0 + ff / 400.0) ** tilt
        return w
    l = shape(noise(n, rng), env)
    r = shape(noise(n, rng), env)
    m = shape(noise(n, rng), env) * 0.45
    return norm_rms(np.stack([l + m, r + m], axis=1))


def low_bed(n, rng, lo=30.0, hi=130.0):
    def env(f):
        ff = np.maximum(f, 5.0)
        return (1.0 / (1.0 + (lo / ff) ** 3.0)) / (1.0 + (ff / hi) ** 2.0)
    l = shape(noise(n, rng), env)
    r = shape(noise(n, rng), env)
    m = shape(noise(n, rng), env) * 0.6
    return norm_rms(np.stack([l + m, r + m], axis=1))


def place(buf, x, start_sec, gain=1.0, fade_sec=0.05):
    if x.ndim == 1:
        x = np.stack([x, x], axis=1)
    n = buf.shape[0]
    s = int(start_sec * SR)
    if s >= n or s < 0:
        return
    m = min(len(x), n - s)
    if m <= 0:
        return
    seg = x[:m].copy()
    f = min(int(fade_sec * SR), m // 2)
    if f > 0:
        ramp = np.linspace(0.0, 1.0, f)[:, None]
        seg[:f] *= ramp
        seg[-f:] *= ramp[::-1]
    buf[s:s + m] += seg * gain


def loopify(x, fade_sec=0.6):
    f = int(SR * fade_sec)
    if f * 2 >= len(x):
        return x
    ramp = np.linspace(0.0, 1.0, f)
    if x.ndim == 2:
        ramp = ramp[:, None]
    head = x[:f] * ramp + x[-f:] * (1.0 - ramp)
    return np.concatenate([head, x[f:-f]], axis=0)


def chant_phrase(rng, dur, f0_base, voices=6, bright=1.05):
    """Multi-voice terrace chant: wordless repeated syllable, rising last note."""
    n = int(dur * SR)
    out = np.zeros((n, 2))
    syllable = rng.uniform(0.26, 0.34)
    k = max(3, int(dur / syllable))
    t = np.arange(n) / SR
    last_start = max(0.0, dur - syllable * 1.8)
    rise = np.clip((t - last_start) / max(dur - last_start, 1e-6), 0.0, 1.0)
    for _ in range(voices):
        female = rng.random() < 0.35
        f0 = f0_base * (1.22 if female else 1.0) * rng.uniform(0.95, 1.06)
        fm = make_formants(rng, female, bright)
        contour = 1.0 + 0.11 * rise
        contour *= 1.0 + 0.012 * np.sin(2 * np.pi * rng.uniform(4.5, 5.5) * t + rng.uniform(0, 6.283))
        phase = np.cumsum(f0 * contour) / SR
        saw = 2.0 * (phase - np.floor(phase + 0.5))
        src = saw + 0.14 * noise(n, rng)
        env = np.zeros(n)
        pos = rng.uniform(-0.02, 0.03)
        for si in range(k):
            L = syllable * (1.9 if si == k - 1 else 1.0)
            s = max(0, int(pos * SR))
            e = min(n, int((pos + L * 0.86) * SR))
            if e > s:
                seg = e - s
                E = np.sin(np.linspace(0.0, np.pi, seg)) ** 0.8
                env[s:e] = np.maximum(env[s:e], E * rng.uniform(0.7, 1.0))
            pos += L
            if pos * SR > n:
                break
        x = norm_rms(shape(src * env, lambda fq: formant_env(fq, fm)))
        gl, gr = pan_gains(rng.uniform(-0.65, 0.65))
        out[:, 0] += x * gl
        out[:, 1] += x * gr
    return out / max(np.sqrt(voices), 1.0)


def claps(n, rng, bpm=104.0, gain=0.35, density=1.0):
    out = np.zeros((n, 2))
    beat = 60.0 / bpm
    dur = n / SR
    cl = int(0.045 * SR)
    burst_env = np.exp(-np.linspace(0.0, 9.0, cl))
    b = 0
    while b * beat < dur - 0.2:
        t0 = b * beat + rng.normal(0.0, 0.006)
        if 0 <= t0 < dur - 0.1:
            for _ in range(int(rng.integers(4, 10) * density)):
                tt = t0 + rng.normal(0.0, 0.028)
                s = int(tt * SR)
                e = min(n, s + cl)
                if s < 0 or e <= s:
                    continue
                burst = bp(noise(cl, rng), 950, 4300) * burst_env * rng.uniform(0.2, 1.0)
                gl, gr = pan_gains(rng.uniform(-0.9, 0.9))
                out[s:e, 0] += burst[:e - s] * gl * gain
                out[s:e, 1] += burst[:e - s] * gr * gain
        b += int(rng.choice([1, 2, 2, 2, 4]))
    return out


def fan_whistle(rng, dur=0.42, f_base=3000.0):
    n = int(dur * SR)
    t = np.arange(n) / SR
    glide = 1.0 - 0.10 * np.clip(t / dur, 0.0, 1.0)
    f = f_base * glide * (1.0 + 0.012 * np.sin(2 * np.pi * rng.uniform(22.0, 34.0) * t + rng.uniform(0, 6.28)))
    tone = np.sin(2 * np.pi * np.cumsum(f) / SR) + 0.35 * np.sin(2 * np.pi * np.cumsum(f * 1.5) / SR)
    breath = bp(noise(n, rng), 1800, 6500) * 0.35
    env = np.ones(n)
    a = int(0.02 * SR)
    r = int(0.12 * SR)
    env[:a] = np.linspace(0.0, 1.0, a)
    env[-r:] = np.linspace(1.0, 0.0, r) ** 1.5
    return norm_rms((tone * 0.6 + breath) * env)


def reverb_ir(rng, dur=1.2, decay=0.5):
    n = int(SR * dur)
    t = np.arange(n) / SR
    ir = np.zeros(n)
    for d_ms, g in ((19, 0.45), (37, 0.40), (61, 0.34), (89, 0.28), (127, 0.22), (173, 0.16)):
        d = int(SR * d_ms / 1000.0)
        if d < n:
            ir[d] += g
    tail = rng.standard_normal(n) * np.exp(-t / decay) * 0.20
    tail = bp(tail, 160, 3600, 2.0)
    ir += tail
    pre = int(SR * 0.004)
    ir[:pre] *= np.linspace(0.0, 1.0, pre)
    return ir


def convolve(x, ir):
    m = len(x) + len(ir) - 1
    n2 = 1 << (m - 1).bit_length()
    y = np.fft.irfft(np.fft.rfft(x, n2) * np.fft.rfft(ir, n2))[:m]
    return y


def add_reverb(x, rng, dur=1.2, decay=0.5, wet=0.3, out_len=None):
    if x.ndim == 1:
        x = np.stack([x, x], axis=1)
    dry = np.concatenate([x, np.zeros((int(SR * dur), 2))], axis=0)
    out = dry.copy()
    for ch in range(2):
        ir = reverb_ir(rng, dur, decay)
        wet_sig = convolve(x[:, ch], ir)
        m = min(len(wet_sig), len(out))
        out[:m, ch] += wet_sig[:m] * wet
    if out_len is not None:
        out = out[:out_len]
    return out


def crowd_loop(seed=11, duration=6.0, fade=0.7):
    """Calm stadium bed: many murmuring voices, distant wash, low rumble,
    two chant swells, a little rhythmic clapping and faint whistles."""
    rng = np.random.default_rng(seed)
    n = int(SR * (duration + fade))

    bed = norm_rms(crowd_voices(n, rng, 24, 85.0, 235.0, gain=1.0, syll_hz=3.8, female_frac=0.42))
    ambience = wash(n, rng, 80.0, 2600.0, 0.55) * 0.62 + low_bed(n, rng) * 0.42

    chants = np.zeros((n, 2))
    place(chants, chant_phrase(rng, 2.0, 165.0, voices=6), 0.6, gain=1.0, fade_sec=0.18)
    place(chants, chant_phrase(rng, 2.2, 175.0, voices=7), 3.4, gain=0.9, fade_sec=0.18)
    chants = norm_rms(chants)

    clap_buf = norm_rms(claps(n, rng, 102.0, 1.0, 0.8))

    whistles = np.zeros((n, 2))
    for st, fb in ((1.7, 2950.0), (4.6, 3150.0)):
        w = fan_whistle(rng, 0.36, fb)
        gl, gr = pan_gains(rng.uniform(-0.8, 0.8))
        place(whistles, np.stack([w * gl, w * gr], axis=1), st, gain=1.0, fade_sec=0.03)
    whistles = norm_rms(whistles)

    total = bed * 1.0 + ambience * 0.50 + chants * 0.26 + clap_buf * 0.16 + whistles * 0.045

    common = sway(n, rng, 0.11, 0.34, 0.6)
    for ch in range(2):
        total[:, ch] *= common * sway(n, rng, 0.32, 0.16, 0.35)

    # two brief crowd swells
    for st, ln, amt in ((rng.uniform(0.3, 1.6), 1.6, 0.28), (rng.uniform(2.9, 4.0), 1.8, 0.22)):
        s = int(st * SR)
        e = min(n, s + int(ln * SR))
        if e > s:
            E = np.sin(np.linspace(0.0, np.pi, e - s)) ** 1.6
            total[s:e] *= (1.0 + amt * E)[:, None]

    return loopify(total, fade)


def crowd_excited(seed=21, duration=6.0, fade=0.7):
    """Loud phase: denser, brighter voices, strong chant and rhythmic claps."""
    rng = np.random.default_rng(seed)
    n = int(SR * (duration + fade))

    bed = norm_rms(crowd_voices(n, rng, 30, 95.0, 250.0, gain=1.0, syll_hz=5.2,
                                female_frac=0.45, bright=1.15, shout=0.06))
    ambience = wash(n, rng, 110.0, 3600.0, 0.45) * 0.70 + low_bed(n, rng, 35.0, 150.0) * 0.45

    chants = np.zeros((n, 2))
    place(chants, chant_phrase(rng, 2.1, 172.0, voices=9), 0.3, gain=1.0, fade_sec=0.12)
    place(chants, chant_phrase(rng, 2.3, 185.0, voices=10), 2.9, gain=1.0, fade_sec=0.12)
    chants = norm_rms(chants)

    clap_buf = norm_rms(claps(n, rng, 112.0, 1.0, 1.6))

    whistles = np.zeros((n, 2))
    for st, fb in ((1.4, 3050.0), (4.0, 2900.0)):
        w = fan_whistle(rng, 0.4, fb)
        gl, gr = pan_gains(rng.uniform(-0.8, 0.8))
        place(whistles, np.stack([w * gl, w * gr], axis=1), st, gain=1.0, fade_sec=0.03)
    whistles = norm_rms(whistles)

    total = bed * 1.0 + ambience * 0.58 + chants * 0.40 + clap_buf * 0.38 + whistles * 0.05

    common = sway(n, rng, 0.2, 0.30, 0.4)
    for ch in range(2):
        total[:, ch] *= common * sway(n, rng, 0.7, 0.18, 0.25)

    for st, ln, amt in ((rng.uniform(0.4, 1.4), 1.3, 0.30), (rng.uniform(2.4, 3.4), 1.5, 0.34)):
        s = int(st * SR)
        e = min(n, s + int(ln * SR))
        if e > s:
            E = np.sin(np.linspace(0.0, np.pi, e - s)) ** 1.4
            total[s:e] *= (1.0 + amt * E)[:, None]

    return loopify(total, fade)


def roar(seed=31, duration=2.2):
    """Goal roar: crowd erupts, big wash, claps, whistles, stadium reverb tail."""
    rng = np.random.default_rng(seed)
    dry_n = int(SR * duration)
    voices = norm_rms(crowd_voices(dry_n, rng, 36, 105.0, 265.0, gain=1.0, syll_hz=6.4,
                                   female_frac=0.45, bright=1.25, shout=0.22))
    amb = wash(dry_n, rng, 140.0, 5200.0, 0.35) * 0.75 + low_bed(dry_n, rng, 40.0, 180.0) * 0.55
    clap_buf = np.zeros((dry_n, 2))
    for st in (0.05, 0.32, 0.60, 0.90):
        place(clap_buf, claps(int(SR * 0.5), rng, 128.0, 1.0, 2.2), st, gain=1.0, fade_sec=0.02)
    clap_buf = norm_rms(clap_buf) if rms(clap_buf) > 0 else clap_buf

    whistles = np.zeros((dry_n, 2))
    for st, fb in ((0.28, 3100.0), (0.85, 2850.0)):
        w = fan_whistle(rng, 0.45, fb)
        gl, gr = pan_gains(rng.uniform(-0.75, 0.75))
        place(whistles, np.stack([w * gl, w * gr], axis=1), st, gain=1.0, fade_sec=0.03)
    whistles = norm_rms(whistles)

    body = voices * 1.0 + amb * 0.62 + clap_buf * 0.42 + whistles * 0.07

    t = np.arange(dry_n) / SR
    env = np.ones(dry_n)
    a = int(SR * 0.12)
    env[:a] = np.linspace(0.0, 1.0, a) ** 1.4
    decay = np.where(t > 0.85, np.exp(-(t - 0.85) / 0.65), 1.0)
    env *= decay
    tail = int(SR * 0.2)
    env[-tail:] *= np.linspace(1.0, 0.0, tail)
    dry = body * env[:, None]

    out = add_reverb(dry, rng, dur=1.15, decay=0.5, wet=0.38, out_len=dry_n + int(SR * 1.0))
    end_fade = int(SR * 0.55)
    out[-end_fade:] *= np.linspace(1.0, 0.0, end_fade)[:, None] ** 1.4
    return out


def ooh(seed=41, duration=1.5):
    """Collective disappointed 'ohhh' after a near miss."""
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    t = np.arange(n) / SR
    out = np.zeros((n, 2))
    for _ in range(20):
        female = rng.random() < 0.4
        f0 = rng.uniform(150.0, 190.0) if female else rng.uniform(90.0, 130.0)
        fm = make_formants(rng, female, 0.9)
        # 'ooh' formant: lower F2
        fm = [(fm[0][0] * 0.92, 1.0, 0.24), (fm[1][0] * 0.62, 0.55, 0.2), (fm[2][0] * 0.85, 0.2, 0.18)]
        contour = 1.0 - 0.18 * np.clip(t / duration, 0.0, 1.0)
        contour *= 1.0 + 0.012 * np.sin(2 * np.pi * rng.uniform(4.0, 5.2) * t + rng.uniform(0, 6.28))
        phase = np.cumsum(f0 * contour) / SR
        saw = 2.0 * (phase - np.floor(phase + 0.5))
        src = saw + 0.15 * noise(n, rng)
        a = rng.uniform(0.04, 0.14)
        env = np.clip((t - a * rng.uniform(0.0, 0.4)) / 0.18, 0.0, 1.0) ** 1.2
        env *= np.where(t > 0.5, np.exp(-(t - 0.5) / rng.uniform(0.4, 0.7)), 1.0)
        x = norm_rms(shape(src * env, lambda fq: formant_env(fq, fm)))
        gl, gr = pan_gains(rng.uniform(-0.85, 0.85))
        out[:, 0] += x * gl
        out[:, 1] += x * gr
    out /= np.sqrt(20.0)
    out = add_reverb(out, rng, dur=0.8, decay=0.4, wet=0.22, out_len=n + int(SR * 0.6))
    f = int(SR * 0.4)
    out[-f:] *= np.linspace(1.0, 0.0, f)[:, None] ** 1.4
    return out


def boo(seed=51, duration=1.8):
    """Low collective boo from the stands."""
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    t = np.arange(n) / SR
    out = np.zeros((n, 2))
    for _ in range(22):
        f0 = rng.uniform(78.0, 125.0)
        fm = [(300.0 * rng.uniform(0.85, 1.1), 1.0, 0.24),
              (620.0 * rng.uniform(0.85, 1.15), 0.6, 0.2),
              (1900.0, 0.12, 0.18)]
        wob = 1.0 + 0.03 * np.sin(2 * np.pi * rng.uniform(2.0, 3.6) * t + rng.uniform(0, 6.28))
        phase = np.cumsum(f0 * wob) / SR
        saw = 2.0 * (phase - np.floor(phase + 0.5))
        src = saw + 0.12 * noise(n, rng)
        env = np.sin(np.pi * np.clip(t / duration, 0.0, 1.0)) ** 1.1
        env *= 0.85 + 0.15 * np.sin(2 * np.pi * rng.uniform(2.6, 3.6) * t + rng.uniform(0, 6.28))
        x = norm_rms(shape(src * env, lambda fq: formant_env(fq, fm)))
        gl, gr = pan_gains(rng.uniform(-0.8, 0.8))
        out[:, 0] += x * gl
        out[:, 1] += x * gr
    out /= np.sqrt(22.0)
    out = add_reverb(out, rng, dur=0.85, decay=0.45, wet=0.22, out_len=n + int(SR * 0.5))
    f = int(SR * 0.4)
    out[-f:] *= np.linspace(1.0, 0.0, f)[:, None] ** 1.4
    return out


def whistle(seed=61):
    """Referee's pea whistle: two close tones, breath, tiny start chirp."""
    rng = np.random.default_rng(seed)
    n = int(SR * 0.62)
    t = np.arange(n) / SR
    f1 = 2620.0 + 55.0 * np.sin(2 * np.pi * 27.0 * t) + 140.0 * np.exp(-t * 55.0)
    f2 = 2860.0 + 38.0 * np.sin(2 * np.pi * 31.0 * t + 0.6) + 120.0 * np.exp(-t * 55.0)
    tone = np.sin(2 * np.pi * np.cumsum(f1) / SR) + 0.75 * np.sin(2 * np.pi * np.cumsum(f2) / SR)
    tone += 0.25 * np.sin(2 * np.pi * np.cumsum(f1 * 2.0) / SR)
    breath = bp(noise(n, rng), 1800, 6000) * 0.22
    env = np.ones(n)
    a = int(SR * 0.015)
    r = int(SR * 0.07)
    env[:a] = np.linspace(0.0, 1.0, a)
    env[-r:] = np.linspace(1.0, 0.0, r)
    x = (tone * 0.55 + breath) * env
    return x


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
    write_wav("crowd_loop.wav", crowd_loop(), gain=0.9, rms_db=-20.0)
    write_wav("crowd_excited.wav", crowd_excited(), gain=0.9, rms_db=-18.0)
    write_wav("roar.wav", roar(), gain=0.97, rms_db=-13.0)
    write_wav("ooh.wav", ooh(), gain=0.9, rms_db=-16.0)
    write_wav("boo.wav", boo(), gain=0.9, rms_db=-17.0)
    write_wav("whistle.wav", whistle(), gain=0.78)
    write_wav("kick.wav", kick(), gain=0.86)
    write_wav("music_loop.wav", music_loop(), gain=0.72)


if __name__ == "__main__":
    main()
