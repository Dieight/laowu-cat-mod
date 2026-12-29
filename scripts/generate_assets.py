#!/usr/bin/env python3
"""Generate pixel-art textures and physically modeled OGG Vorbis cat sounds for Laowu Cat Mod."""

from __future__ import annotations

import math
import os
from pathlib import Path
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "laowu"
SR = 44100


# =============================================================================
# Audio DSP helpers (numpy only + soundfile OGG Vorbis output)
# =============================================================================

def _biquad_bandpass(x: np.ndarray, freq: float, q: float, sr: int = SR) -> np.ndarray:
    """Apply a standard RBJ biquad bandpass filter via FFT transfer function (exact, fast, zero-phase safe)."""
    n = len(x)
    freqs = np.fft.rfftfreq(n, 1.0 / sr)
    w = 2.0 * np.pi * freqs / sr
    w0 = 2.0 * np.pi * freq / sr
    alpha = math.sin(w0) / (2.0 * q)
    b0 = alpha
    b1 = 0.0
    b2 = -alpha
    a0 = 1.0 + alpha
    a1 = -2.0 * math.cos(w0)
    a2 = 1.0 - alpha

    z1 = np.exp(-1j * w)
    z2 = z1 * z1
    h = (b0 + b1 * z1 + b2 * z2) / (a0 + a1 * z1 + a2 * z2)
    y = np.fft.irfft(np.fft.rfft(x) * h, n=n)
    return y


def _biquad_lowpass(x: np.ndarray, freq: float, q: float = 0.707, sr: int = SR) -> np.ndarray:
    n = len(x)
    freqs = np.fft.rfftfreq(n, 1.0 / sr)
    w = 2.0 * np.pi * freqs / sr
    w0 = 2.0 * np.pi * freq / sr
    c = math.cos(w0)
    alpha = math.sin(w0) / (2.0 * q)
    b0 = (1.0 - c) / 2.0
    b1 = 1.0 - c
    b2 = (1.0 - c) / 2.0
    a0 = 1.0 + alpha
    a1 = -2.0 * c
    a2 = 1.0 - alpha
    z1 = np.exp(-1j * w)
    z2 = z1 * z1
    h = (b0 + b1 * z1 + b2 * z2) / (a0 + a1 * z1 + a2 * z2)
    return np.fft.irfft(np.fft.rfft(x) * h, n=n)


def _biquad_highpass(x: np.ndarray, freq: float, q: float = 0.707, sr: int = SR) -> np.ndarray:
    n = len(x)
    freqs = np.fft.rfftfreq(n, 1.0 / sr)
    w = 2.0 * np.pi * freqs / sr
    w0 = 2.0 * np.pi * freq / sr
    c = math.cos(w0)
    alpha = math.sin(w0) / (2.0 * q)
    b0 = (1.0 + c) / 2.0
    b1 = -(1.0 + c)
    b2 = (1.0 + c) / 2.0
    a0 = 1.0 + alpha
    a1 = -2.0 * c
    a2 = 1.0 - alpha
    z1 = np.exp(-1j * w)
    z2 = z1 * z1
    h = (b0 + b1 * z1 + b2 * z2) / (a0 + a1 * z1 + a2 * z2)
    return np.fft.irfft(np.fft.rfft(x) * h, n=n)


def _normalize_save(path: Path, samples: np.ndarray, peak: float = 0.76) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    # Soft saturation for natural warmth + avoid harsh digital clipping
    samples = np.tanh(samples * 1.15)
    m = float(np.max(np.abs(samples)))
    if m > 1e-6:
        samples = samples * (peak / m)
    # Short fade-in / fade-out to avoid clicks
    fade = min(int(SR * 0.008), len(samples) // 8)
    if fade > 1:
        ramp = np.linspace(0.0, 1.0, fade)
        samples[:fade] *= ramp
        samples[-fade:] *= ramp[::-1]
    sf.write(str(path), samples.astype(np.float32), SR, format="OGG", subtype="VORBIS")


def synth_cat_hiss(seed: int, duration: float, pre_growl: bool = False, brightness: float = 1.0) -> np.ndarray:
    """Physically inspired cat hiss: glottal burst 'Kh!' + dual oral/dental turbulent formants + throat rasp."""
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)

    # White noise turbulent airflow source
    noise = rng.standard_normal(n)

    # 1) Opening palatal burst ("Kh-!" / "哈-!") in the first 70ms
    burst_start = 0.18 if pre_growl else 0.012
    burst_env = np.exp(-((t - (burst_start + 0.025)) / 0.022) ** 2)
    burst = _biquad_bandpass(noise, 1750.0 * brightness, 2.2) * burst_env * 2.1

    # 2) Main turbulent hiss envelope
    hiss_t = np.clip((t - burst_start) / max(0.15, duration - burst_start), 0.0, 1.0)
    mask = (t >= burst_start).astype(np.float64)
    attack = np.clip((t - burst_start) / 0.032, 0.0, 1.0)
    decay = np.power(np.clip(1.0 - hiss_t, 0.0, 1.0), 0.62)
    # Slight mid-hiss aggressive surge
    surge = 1.0 + 0.25 * np.sin(np.pi * np.clip(hiss_t * 1.4, 0.0, 1.0))
    # Subtle feline throat flutter (38-48 Hz)
    flutter = 1.0 + 0.14 * np.sin(2.0 * np.pi * (41.0 + (seed % 7)) * t)
    hiss_env = mask * attack * decay * surge * flutter

    # Three realistic feline oral-tract formants for hissing
    f_throat = _biquad_bandpass(noise, 1150.0 * brightness, 2.4) * 0.55
    f_oral = _biquad_bandpass(noise, 2950.0 * brightness, 2.6) * 1.35
    f_dental = _biquad_bandpass(noise, 6400.0 * brightness, 1.9) * 1.05
    f_air = _biquad_highpass(noise, 8200.0) * 0.22

    # Subtle downward pitch-like spectral shift via crossfading higher to lower oral formant
    f_oral_late = _biquad_bandpass(noise, 2350.0 * brightness, 2.3) * 1.15
    oral_mix = f_oral * (1.0 - 0.55 * hiss_t) + f_oral_late * (0.55 * hiss_t)

    hiss = (f_throat + oral_mix + f_dental + f_air) * hiss_env + burst

    # 3) Optional short angry pre-growl before exploding into hiss (for high-XM Laowu!)
    if pre_growl:
        g_mask = np.clip(1.0 - (t - 0.16) / 0.06, 0.0, 1.0) * np.clip(t / 0.025, 0.0, 1.0)
        f0 = 165.0 + 25.0 * np.sin(2.0 * np.pi * 3.5 * t)
        phase = 2.0 * np.pi * np.cumsum(f0) / SR
        glottal = np.zeros(n)
        for k in range(1, 10):
            glottal += (1.0 / (k ** 0.85)) * np.sin(k * phase)
        trill = 0.65 + 0.35 * np.sin(2.0 * np.pi * 32.0 * t)
        growl_formant = _biquad_bandpass(glottal, 460.0, 2.2) * 0.9 + _biquad_bandpass(glottal, 1280.0, 2.8) * 0.55
        hiss = hiss + growl_formant * trill * g_mask * 1.25

    return _biquad_highpass(hiss, 120.0)


def synth_cat_growl(seed: int, duration: float, base_f0: float = 152.0) -> np.ndarray:
    """Low warning feline growl ('Mrrr-grrr...') with strong 30 Hz vocal trill."""
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)

    # Slow ominous pitch contour
    f0 = base_f0 * (1.05 - 0.16 * (t / duration) + 0.03 * np.sin(2.0 * np.pi * 2.2 * t))
    phase = 2.0 * np.pi * np.cumsum(f0) / SR
    glottal = np.zeros(n)
    for k in range(1, 14):
        glottal += (1.0 / (k ** 0.82)) * np.sin(k * phase + 0.2 * k)

    trill_rate = 29.0 + (seed % 5) * 1.5
    trill = 0.55 + 0.45 * np.sin(2.0 * np.pi * trill_rate * t)
    breath = _biquad_bandpass(rng.standard_normal(n), 1450.0, 2.0) * 0.18

    body = (
        _biquad_bandpass(glottal, 370.0, 2.1) * 1.15
        + _biquad_bandpass(glottal, 940.0, 2.6) * 0.75
        + _biquad_bandpass(glottal, 2050.0, 3.0) * 0.35
        + breath
    )
    env = np.clip(t / 0.07, 0.0, 1.0) * np.clip((duration - t) / 0.14, 0.0, 1.0)
    return _biquad_lowpass(body * trill * env, 4800.0)


def synth_cat_swipe(seed: int, sharpness: float = 1.0) -> np.ndarray:
    """Fast paw whoosh + crisp paw/claw slap impact ('Shhh-PAK!')."""
    rng = np.random.default_rng(seed)
    duration = 0.28
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)
    noise = rng.standard_normal(n)

    # Paw air whoosh (0.00 - 0.09s)
    whoosh_env = np.exp(-((t - 0.042) / 0.026) ** 2)
    whoosh = (_biquad_bandpass(noise, 2600.0 * sharpness, 1.7) * 0.9
              + _biquad_bandpass(noise, 1200.0, 1.5) * 0.5) * whoosh_env

    # Crisp slap impact at 0.075s
    hit_t = np.maximum(0.0, t - 0.075)
    hit_mask = (t >= 0.075).astype(np.float64)
    thump = np.sin(2.0 * np.pi * (195.0 * np.exp(-hit_t * 14.0) + 65.0) * hit_t) * np.exp(-hit_t * 36.0) * hit_mask
    crack = _biquad_bandpass(noise, 2100.0 * sharpness, 1.6) * np.exp(-hit_t * 58.0) * hit_mask
    claw_zip = _biquad_bandpass(noise, 5600.0, 2.2) * np.exp(-hit_t * 42.0) * hit_mask * 0.55

    return whoosh * 0.7 + thump * 1.15 + crack * 1.35 + claw_zip


def synth_cat_pounce(seed: int) -> np.ndarray:
    """Fierce short feline battle yowl + spring-off thud for pounce attack."""
    rng = np.random.default_rng(seed)
    duration = 0.44
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)

    # Rising-falling fierce yowl ("MRROW-AAH!")
    norm_t = t / duration
    f0 = 420.0 + 340.0 * np.sin(np.pi * np.power(norm_t, 0.75)) - 90.0 * norm_t
    if seed % 2 == 1:
        f0 *= 1.09
    phase = 2.0 * np.pi * np.cumsum(f0) / SR
    voice = np.zeros(n)
    for k in range(1, 10):
        voice += (1.0 / (k ** 0.9)) * np.sin(k * phase)
    rasp = 0.8 + 0.2 * np.sin(2.0 * np.pi * 44.0 * t)
    formant = (
        _biquad_bandpass(voice, 1050.0, 2.4) * 1.1
        + _biquad_bandpass(voice, 2450.0, 2.8) * 0.85
    )
    hiss_edge = _biquad_bandpass(rng.standard_normal(n), 4100.0, 1.8) * 0.42
    env = np.clip(t / 0.028, 0.0, 1.0) * np.power(np.clip(1.0 - norm_t, 0.0, 1.0), 0.75)

    # Spring thud at start
    thud = np.sin(2.0 * np.pi * 115.0 * t) * np.exp(-t * 32.0) * 0.75
    return (formant * rasp + hiss_edge) * env + thud


def synth_pack_rustle() -> np.ndarray:
    """Cloth bundle rustle + tiny warm travel bell chime when Laowu equips expedition pack."""
    rng = np.random.default_rng(701)
    duration = 0.62
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)
    noise = rng.standard_normal(n)

    rustle_env = np.exp(-((t - 0.11) / 0.06) ** 2) + 0.75 * np.exp(-((t - 0.25) / 0.07) ** 2)
    cloth = _biquad_bandpass(noise, 1800.0, 1.2) * rustle_env * 0.55

    # Two gentle little collar/pack chimes
    bell = np.zeros(n)
    for onset, freq in [(0.18, 1760.0), (0.31, 2217.46)]:
        bt = np.maximum(0.0, t - onset)
        bm = (t >= onset).astype(np.float64)
        bell += (
            0.55 * np.sin(2.0 * np.pi * freq * bt) * np.exp(-bt * 12.0)
            + 0.25 * np.sin(2.0 * np.pi * (freq * 2.01) * bt) * np.exp(-bt * 20.0)
        ) * bm

    return cloth + bell * 0.75


def synth_return_purr() -> np.ndarray:
    """Happy feline chirp-trill ('Mrrp~!') + warm purr when returning from expedition."""
    rng = np.random.default_rng(808)
    duration = 0.78
    n = int(SR * duration)
    t = np.linspace(0.0, duration, n, endpoint=False)

    # Happy upward chirp (0.04s - 0.36s)
    chirp_t = np.clip((t - 0.04) / 0.30, 0.0, 1.0)
    chirp_mask = ((t >= 0.04) & (t <= 0.36)).astype(np.float64)
    f0 = 310.0 + 290.0 * np.power(chirp_t, 1.2)
    phase = 2.0 * np.pi * np.cumsum(f0) / SR
    voice = sum((1.0 / (k ** 1.15)) * np.sin(k * phase) for k in range(1, 7))
    chirp_trill = 0.72 + 0.28 * np.sin(2.0 * np.pi * 27.0 * t)
    chirp_env = np.sin(np.pi * chirp_t) ** 0.7 * chirp_mask
    chirp = (_biquad_bandpass(voice, 920.0, 2.2) * 0.9 + _biquad_bandpass(voice, 1950.0, 2.6) * 0.45) * chirp_trill * chirp_env

    # Warm purr tail (0.20s - 0.75s)
    purr_env = np.clip((t - 0.18) / 0.08, 0.0, 1.0) * np.clip((0.76 - t) / 0.18, 0.0, 1.0)
    purr_pulse = 0.5 + 0.5 * np.sin(2.0 * np.pi * 26.0 * t)
    purr_carrier = _biquad_bandpass(rng.standard_normal(n), 210.0, 1.6) * 1.4 + np.sin(2.0 * np.pi * 88.0 * t) * 0.35
    purr = purr_carrier * purr_pulse * purr_env * 0.55

    return chirp * 1.1 + purr


def generate_sounds() -> None:
    snd = ASSETS / "sounds" / "entity" / "laowu"
    _normalize_save(snd / "cat_hiss_1.ogg", synth_cat_hiss(101, 0.52, pre_growl=False, brightness=1.06))
    _normalize_save(snd / "cat_hiss_2.ogg", synth_cat_hiss(202, 0.78, pre_growl=False, brightness=0.96))
    _normalize_save(snd / "cat_hiss_3.ogg", synth_cat_hiss(303, 0.94, pre_growl=True, brightness=1.00))
    _normalize_save(snd / "cat_growl_1.ogg", synth_cat_growl(401, 0.72, 148.0))
    _normalize_save(snd / "cat_growl_2.ogg", synth_cat_growl(402, 0.85, 134.0))
    _normalize_save(snd / "cat_swipe_1.ogg", synth_cat_swipe(501, 1.04))
    _normalize_save(snd / "cat_swipe_2.ogg", synth_cat_swipe(502, 0.93))
    _normalize_save(snd / "cat_pounce_1.ogg", synth_cat_pounce(601))
    _normalize_save(snd / "cat_pounce_2.ogg", synth_cat_pounce(602))
    _normalize_save(snd / "cat_pack_rustle.ogg", synth_pack_rustle())
    _normalize_save(snd / "cat_return_purr.ogg", synth_return_purr())
    print("Generated 11 realistic OGG Vorbis sound files in", snd)


# =============================================================================
# Pixel-art texture generators (Minecraft crisp pixel aesthetic)
# =============================================================================

def _px(img: Image.Image, x: int, y: int, rgba: tuple[int, int, int, int]) -> None:
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), rgba)


def _rect(img: Image.Image, x0: int, y0: int, x1: int, y1: int, rgba: tuple[int, int, int, int]) -> None:
    for y in range(y0, y1):
        for x in range(x0, x1):
            _px(img, x, y, rgba)


def generate_cat_nest_textures() -> None:
    blk = ASSETS / "textures" / "block"
    blk.mkdir(parents=True, exist_ok=True)

    # Warm oak/spruce wood palette
    wood_dark = (104, 71, 41, 255)
    wood_mid = (139, 98, 59, 255)
    wood_light = (168, 125, 79, 255)
    wood_hi = (191, 149, 100, 255)
    cushion_edge = (198, 145, 92, 255)
    cushion_mid = (224, 182, 130, 255)
    cushion_hi = (242, 211, 168, 255)
    cushion_shadow = (176, 123, 74, 255)

    def make_wood_wall() -> Image.Image:
        img = Image.new("RGBA", (16, 16), wood_mid)
        for y in range(16):
            for x in range(16):
                c = wood_mid
                if y in (0, 15) or x in (0, 15):
                    c = wood_dark
                elif y in (1, 8):
                    c = wood_light
                elif y in (7, 14):
                    c = wood_dark
                elif (x + y * 3) % 5 == 0:
                    c = wood_light
                elif (x * 2 + y) % 7 == 0:
                    c = (124, 86, 51, 255)
                _px(img, x, y, c)
        # Corner wooden pegs
        for cx, cy in [(1, 1), (14, 1), (1, 14), (14, 14)]:
            _px(img, cx, cy, wood_hi)
        return img

    # 1) cat_nest_bottom.png
    bottom = make_wood_wall()
    bottom.save(blk / "cat_nest_bottom.png")

    # 2) cat_nest_side.png (wooden frame + carved paw badge in center)
    side = make_wood_wall()
    # Soft cushion peeking at top 2 rows
    for x in range(2, 14):
        _px(side, x, 1, cushion_hi if x % 2 == 0 else cushion_mid)
        _px(side, x, 2, cushion_edge)
    # Carved paw icon
    paw = (86, 55, 31, 255)
    for px, py in [(7, 9), (8, 9), (6, 10), (7, 10), (8, 10), (9, 10), (7, 11), (8, 11),
                   (5, 7), (7, 6), (9, 6), (10, 7)]:
        _px(side, px, py, paw)
    side.save(blk / "cat_nest_side.png")

    # 3) cat_nest_front.png (low cutout + cute ceramic food bowl + mini signpost)
    front = make_wood_wall()
    # Low curved entrance cutout showing warm cushion
    for x in range(3, 13):
        _px(front, x, 1, cushion_hi if x % 2 == 0 else cushion_mid)
        _px(front, x, 2, cushion_mid)
        _px(front, x, 3, cushion_edge)
        _px(front, x, 4, wood_dark)
    # Ceramic cyan-white cat bowl on left front
    bowl_rim = (225, 236, 240, 255)
    bowl_body = (93, 165, 184, 255)
    bowl_dark = (62, 121, 139, 255)
    fish_orange = (232, 138, 66, 255)
    for x in range(2, 7):
        _px(front, x, 10, bowl_rim)
        _px(front, x, 11, bowl_body)
        _px(front, x, 12, bowl_dark)
    _px(front, 3, 9, fish_orange)
    _px(front, 4, 9, (248, 178, 98, 255))
    _px(front, 5, 9, fish_orange)
    # Mini wooden dispatch notice tag on right front
    _rect(front, 9, 7, 14, 13, (226, 206, 166, 255))
    for x in range(9, 14):
        _px(front, x, 7, wood_dark)
        _px(front, x, 12, wood_dark)
    _px(front, 10, 9, (120, 78, 46, 255))
    _px(front, 11, 9, (120, 78, 46, 255))
    _px(front, 12, 9, (120, 78, 46, 255))
    _px(front, 10, 10, (194, 82, 62, 255))
    _px(front, 11, 10, (194, 82, 62, 255))
    front.save(blk / "cat_nest_front.png")

    # Helper for top cushion base
    def make_top_base() -> Image.Image:
        img = Image.new("RGBA", (16, 16), wood_mid)
        for y in range(16):
            for x in range(16):
                if x in (0, 15) or y in (0, 15):
                    _px(img, x, y, wood_dark)
                elif x in (1, 14) or y in (1, 14):
                    _px(img, x, y, wood_light if (x + y) % 2 == 0 else wood_mid)
                else:
                    # Woven cushion interior
                    dist = math.hypot(x - 7.5, y - 7.5)
                    if dist < 2.8:
                        c = cushion_shadow if (x + y) % 2 == 0 else cushion_edge
                    elif dist < 5.5:
                        c = cushion_mid if (x + y) % 2 == 0 else cushion_hi
                    else:
                        c = cushion_edge if (x + y) % 2 == 0 else cushion_mid
                    _px(img, x, y, c)
        return img

    # 4) cat_nest_top_idle.png
    top_idle = make_top_base()
    # Little red blanket tassel in corner
    for x, y in [(3, 3), (4, 3), (3, 4)]:
        _px(top_idle, x, y, (196, 76, 62, 255))
    top_idle.save(blk / "cat_nest_top_idle.png")

    # 5) cat_nest_top_away.png (subtle paw print + orange travel pennant)
    top_away = make_top_base()
    # Paw indentation in cushion
    for x, y in [(7, 8), (8, 8), (7, 9), (8, 9), (6, 6), (8, 6), (9, 7)]:
        _px(top_away, x, y, (152, 102, 58, 255))
    # Little expedition pennant flag pinned in upper-right corner
    for y in range(3, 9):
        _px(top_away, 12, y, (92, 62, 34, 255))
    for x, y in [(9, 3), (10, 3), (11, 3), (10, 4), (11, 4), (11, 5)]:
        _px(top_away, x, y, (230, 102, 46, 255))
    _px(top_away, 10, 3, (252, 178, 72, 255))
    top_away.save(blk / "cat_nest_top_away.png")

    # 6) cat_nest_top_ready.png (loot bundle + tied scroll + golden sparkle!)
    top_ready = make_top_base()
    # Blue-white plaid loot bundle in center-left
    for y in range(5, 11):
        for x in range(4, 10):
            if (x == 4 and y in (5, 10)) or (x == 9 and y in (5, 10)):
                continue
            plaid = (62, 112, 168, 255) if (x + y) % 2 == 0 else (232, 240, 248, 255)
            _px(top_ready, x, y, plaid)
    # Knot on top of bundle
    _px(top_ready, 6, 4, (224, 92, 62, 255))
    _px(top_ready, 7, 4, (224, 92, 62, 255))
    # Diary scroll on right
    for y in range(6, 12):
        _px(top_ready, 11, y, (238, 222, 182, 255))
        _px(top_ready, 12, y, (214, 194, 148, 255))
    _px(top_ready, 11, 9, (198, 56, 56, 255))
    _px(top_ready, 12, 9, (198, 56, 56, 255))
    # Golden sparkle pixels
    for x, y in [(4, 3), (12, 4), (9, 12)]:
        _px(top_ready, x, y, (255, 228, 102, 255))
    top_ready.save(blk / "cat_nest_top_ready.png")


def generate_pack_and_item_textures() -> None:
    ent_dir = ASSETS / "textures" / "entity"
    item_dir = ASSETS / "textures" / "item"
    ent_dir.mkdir(parents=True, exist_ok=True)
    item_dir.mkdir(parents=True, exist_ok=True)

    # 1) 32x32 UV texture for 3D cat expedition backpack (blue-white furoshiki cloth + leather strap + fish charm)
    pack = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    # Main cloth region (0..24, 0..16): crisp blue/indigo & cream furoshiki plaid
    for y in range(16):
        for x in range(24):
            if x % 4 == 0 or y % 4 == 0:
                c = (44, 82, 134, 255)
            elif (x // 2 + y // 2) % 2 == 0:
                c = (72, 124, 184, 255)
            else:
                c = (234, 240, 246, 255)
            _px(pack, x, y, c)
    # Leather strap region (0..24, 16..24)
    for y in range(16, 24):
        for x in range(24):
            c = (118, 74, 42, 255) if y % 2 == 0 else (96, 58, 32, 255)
            if x in (5, 6, 17, 18):
                c = (230, 188, 76, 255)  # brass buckle
            _px(pack, x, y, c)
    # Red tie knot & bamboo stick & dried fish charm (0..24, 24..32)
    for y in range(24, 32):
        for x in range(12):
            c = (204, 68, 54, 255) if (x + y) % 2 == 0 else (172, 48, 38, 255)
            _px(pack, x, y, c)
        for x in range(12, 24):
            c = (164, 122, 66, 255) if x % 3 != 0 else (130, 92, 46, 255)
            _px(pack, x, y, c)
    # Dried fish charm (24..32, 0..16)
    for y in range(16):
        for x in range(24, 32):
            c = (224, 148, 78, 255) if (x + y) % 2 == 0 else (196, 118, 56, 255)
            _px(pack, x, y, c)
    pack.save(ent_dir / "cat_expedition_pack.png")
    # Block atlas copy for the 3D loot bundle inside cat_nest_ready.json
    blk_dir = ASSETS / "textures" / "block"
    blk_dir.mkdir(parents=True, exist_ok=True)
    pack.save(blk_dir / "cat_nest_bundle.png")

    # 2) 16x16 Expedition Diary item texture (parchment scroll + red ribbon + pink cat paw stamp)
    diary = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    border = (114, 78, 46, 255)
    paper = (242, 226, 188, 255)
    paper_sh = (218, 198, 154, 255)
    ribbon = (206, 58, 52, 255)
    paw_pink = (228, 122, 132, 255)

    for y in range(2, 14):
        for x in range(3, 13):
            if y in (2, 13) or x in (3, 12):
                _px(diary, x, y, border)
            else:
                _px(diary, x, y, paper if x < 10 else paper_sh)
    # Rolled edges top & bottom
    for x in range(2, 14):
        _px(diary, x, 3, (186, 156, 108, 255))
        _px(diary, x, 12, (166, 134, 88, 255))
    # Red ribbon & seal
    for x in range(3, 13):
        _px(diary, x, 10, ribbon)
    _px(diary, 7, 11, (238, 92, 76, 255))
    _px(diary, 8, 11, ribbon)
    # Cute pink paw print on scroll
    for px, py in [(7, 7), (8, 7), (7, 8), (8, 8), (6, 5), (8, 5), (9, 6)]:
        _px(diary, px, py, paw_pink)
    diary.save(item_dir / "expedition_diary.png")


def generate_gui_texture() -> None:
    """Create crisp 256x256 vanilla-harmonized GUI sprite sheet for the Cat Nest Expedition screen."""
    gui_dir = ASSETS / "textures" / "gui"
    gui_dir.mkdir(parents=True, exist_ok=True)
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # Panel dimensions: 248 x 216
    W, H = 248, 216
    bg = (212, 200, 182, 255)       # warm parchment-wood neutral
    hi = (244, 236, 224, 255)       # top-left bevel
    sh = (118, 102, 86, 255)        # bottom-right bevel
    outline = (42, 34, 28, 255)     # crisp dark border
    inner_card = (194, 180, 160, 255)
    slot_bg = (139, 131, 121, 255)
    slot_dark = (72, 65, 58, 255)
    slot_light = (242, 236, 226, 255)

    # Outer frame
    d.rectangle([0, 0, W - 1, H - 1], fill=outline)
    d.rectangle([1, 1, W - 2, H - 2], fill=bg)
    # Bevels
    d.line([(1, 1), (W - 3, 1)], fill=hi)
    d.line([(1, 1), (1, H - 3)], fill=hi)
    d.line([(2, 2), (W - 4, 2)], fill=hi)
    d.line([(2, 2), (2, H - 4)], fill=hi)
    d.line([(W - 2, 2), (W - 2, H - 2)], fill=sh)
    d.line([(2, H - 2), (W - 2, H - 2)], fill=sh)
    d.line([(W - 3, 3), (W - 3, H - 3)], fill=sh)
    d.line([(3, H - 3), (W - 3, H - 3)], fill=sh)

    # Header bar accent
    d.rectangle([6, 6, W - 7, 19], fill=(178, 158, 132, 255))

    # Left cat info & terrain card
    d.rectangle([7, 23, 138, 124], fill=inner_card, outline=sh)

    # Right dispatch input & loot card
    d.rectangle([143, 23, 240, 124], fill=inner_card, outline=sh)

    def draw_slot(x: int, y: int, tint: tuple[int, int, int, int] | None = None) -> None:
        d.rectangle([x, y, x + 17, y + 17], fill=slot_bg)
        d.line([(x, y), (x + 16, y)], fill=slot_dark)
        d.line([(x, y), (x, y + 16)], fill=slot_dark)
        d.line([(x + 17, y + 1), (x + 17, y + 17)], fill=slot_light)
        d.line([(x + 1, y + 17), (x + 17, y + 17)], fill=slot_light)
        if tint:
            d.rectangle([x + 1, y + 1, x + 16, y + 16], fill=tint)

    # Food slot (152, 36) & Catalyst/Keepsake slot (176, 36)
    draw_slot(152, 36, (152, 138, 122, 255))
    draw_slot(176, 36, (132, 138, 148, 255))

    # 3x3 Loot output slots: top-left at (152, 62) -> 18px pitch
    for row in range(3):
        for col in range(3):
            draw_slot(152 + col * 18, 62 + row * 18)

    # Player inventory (9x3 at x=43, y=132) + hotbar (9x1 at x=43, y=190)
    for row in range(3):
        for col in range(9):
            draw_slot(43 + col * 18, 132 + row * 18)
    for col in range(9):
        draw_slot(43 + col * 18, 190)

    # Tiny paw icon inside food slot watermark
    for px, py in [(160, 46), (161, 46), (160, 47), (161, 47), (158, 43), (160, 42), (162, 43)]:
        _px(img, px, py, (124, 108, 92, 255))
    # Tiny diamond star watermark inside catalyst slot
    for px, py in [(184, 43), (184, 44), (184, 45), (183, 44), (185, 44)]:
        _px(img, px, py, (104, 114, 128, 255))

    img.save(gui_dir / "cat_nest.png")


def generate_mod_icon() -> None:
    """Create a 64x64 pixel-art Laowu orange grumpy airplane-eared cat icon."""
    base = Image.new("RGBA", (16, 16), (34, 46, 62, 255))
    # Soft warm sunset background
    for y in range(16):
        for x in range(16):
            if y < 6:
                c = (56, 76, 108, 255)
            elif y < 11:
                c = (84, 104, 132, 255)
            else:
                c = (118, 92, 66, 255)
            _px(base, x, y, c)
    # Round orange-white cat head
    orange = (228, 142, 58, 255)
    orange_dark = (184, 104, 38, 255)
    cream = (248, 238, 220, 255)
    pink = (232, 132, 136, 255)
    eye = (34, 30, 26, 255)

    # Flattened airplane ears sticking sideways!
    for x, y in [(2, 6), (3, 5), (3, 6), (4, 5), (13, 6), (12, 5), (12, 6), (11, 5)]:
        _px(base, x, y, orange_dark)
    _px(base, 3, 6, pink)
    _px(base, 12, 6, pink)

    # Round head body
    _rect(base, 4, 5, 12, 12, orange)
    _rect(base, 5, 4, 11, 5, orange)
    # Tabby forehead stripes
    for x in (6, 8, 9):
        _px(base, x, 5, orange_dark)
    # Cream muzzle & chin
    _rect(base, 5, 9, 11, 12, cream)
    # Fierce squinted XM eyes
    _px(base, 5, 7, (242, 214, 72, 255))
    _px(base, 6, 8, eye)
    _px(base, 10, 7, (242, 214, 72, 255))
    _px(base, 9, 8, eye)
    # Angry open hissing mouth + tiny fangs
    _px(base, 7, 9, pink)
    _px(base, 8, 9, pink)
    _px(base, 7, 10, (168, 42, 54, 255))
    _px(base, 8, 10, (168, 42, 54, 255))
    _px(base, 6, 10, (255, 255, 255, 255))
    _px(base, 9, 10, (255, 255, 255, 255))
    # Little hiss anger puffs!
    for x, y in [(12, 2), (13, 3), (14, 2), (13, 1)]:
        _px(base, x, y, (255, 232, 112, 255))

    icon = base.resize((64, 64), Image.Resampling.NEAREST)
    icon.save(ASSETS / "icon.png")


if __name__ == "__main__":
    generate_sounds()
    generate_cat_nest_textures()
    generate_pack_and_item_textures()
    generate_gui_texture()
    generate_mod_icon()
    print("All Laowu textures & sounds generated successfully!")
