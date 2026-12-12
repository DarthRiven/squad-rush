"""Synthesises Squad Rush's sound effects and music loop into app/src/main/res/raw (OGG)."""
import os
import subprocess
import wave

import numpy as np
from scipy.signal import butter, lfilter

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")
TMP = "/tmp/squad_sounds"
os.makedirs(OUT, exist_ok=True)
os.makedirs(TMP, exist_ok=True)
rng = np.random.default_rng(7)


def t(sec):
    return np.arange(int(SR * sec)) / SR


def env(n, a=0.005, d=0.2, curve=4.0):
    x = np.arange(n) / SR
    return np.minimum(1.0, x / max(a, 1e-4)) * np.exp(-curve * np.maximum(0, x - a) / max(d, 1e-4))


def lowpass(x, hz, order=2):
    b, a = butter(order, min(0.99, hz / (SR / 2)), btype="low")
    return lfilter(b, a, x)


def highpass(x, hz, order=2):
    b, a = butter(order, hz / (SR / 2), btype="high")
    return lfilter(b, a, x)


def bandpass(x, lo, hi, order=2):
    b, a = butter(order, [lo / (SR / 2), hi / (SR / 2)], btype="band")
    return lfilter(b, a, x)


def note(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def tone(freq, dur, kind="sine", a=0.005, d=0.25, curve=4.0):
    x = t(dur)
    ph = 2 * np.pi * np.cumsum(np.full(len(x), freq)) / SR if np.isscalar(freq) else 2 * np.pi * np.cumsum(freq) / SR
    if kind == "sine":
        s = np.sin(ph)
    elif kind == "square":
        s = np.sign(np.sin(ph)) * 0.6
    elif kind == "saw":
        s = 2 * ((ph / (2 * np.pi)) % 1.0) - 1
    else:
        s = 2 * np.abs(2 * ((ph / (2 * np.pi)) % 1.0) - 1) - 1
    return s * env(len(x), a, d, curve)


def noise(dur):
    return rng.uniform(-1, 1, int(SR * dur))


def mix(*parts):
    n = max(len(p) for p in parts)
    out = np.zeros(n)
    for p in parts:
        out[: len(p)] += p
    return out


def at(sig, start, total):
    out = np.zeros(int(SR * total))
    i = int(SR * start)
    end = min(len(out), i + len(sig))
    out[i:end] += sig[: end - i]
    return out


def save(name, x, gain=0.9):
    x = np.asarray(x, dtype=np.float64)
    peak = np.max(np.abs(x)) or 1.0
    x = x / peak * gain
    pcm = (x * 32767).astype(np.int16)
    wav = os.path.join(TMP, name + ".wav")
    with wave.open(wav, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    ogg = os.path.join(OUT, name + ".ogg")
    q = "3" if name.startswith("music") else "4"
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", q, ogg], check=True)
    print(name, os.path.getsize(ogg), "bytes")


# ---------------------------------------------------------------- effects

def fx_shot():
    x = t(0.07)
    f = 1800 * np.exp(-x * 60) + 500
    s = tone(f, 0.07, "square", 0.001, 0.03, 3) * 0.5
    return mix(s, highpass(noise(0.05), 2500) * env(int(SR * 0.05), 0.001, 0.015, 4) * 0.6)


def fx_hit():
    return bandpass(noise(0.05), 1500, 5000) * env(int(SR * 0.05), 0.001, 0.02, 4)


def fx_pop():
    x = t(0.14)
    f = 700 * np.exp(-x * 14) + 220
    s = tone(f, 0.14, "sine", 0.002, 0.07, 3)
    return mix(s, lowpass(noise(0.08), 1800) * env(int(SR * 0.08), 0.001, 0.03, 4) * 0.5)


def fx_boom():
    n = noise(0.7)
    s = lowpass(n, 900) * env(len(n), 0.003, 0.35, 3)
    x = t(0.5)
    thump = np.sin(2 * np.pi * np.cumsum(90 * np.exp(-x * 6) + 35) / SR) * env(len(x), 0.002, 0.25, 3)
    return mix(s, thump * 1.2)


def fx_crate():
    clank = bandpass(noise(0.12), 900, 4000) * env(int(SR * 0.12), 0.001, 0.05, 4)
    chime = mix(at(tone(note(84), 0.3, "tri", 0.003, 0.2), 0.04, 0.5), at(tone(note(88), 0.3, "tri", 0.003, 0.2), 0.1, 0.5),
                at(tone(note(91), 0.4, "tri", 0.003, 0.3), 0.16, 0.6))
    return mix(clank, chime * 0.7)


def fx_gate_good():
    notes = [72, 76, 79, 84]
    return mix(*[at(mix(tone(note(m), 0.25, "square", 0.003, 0.15) * 0.5, tone(note(m + 12), 0.25, "sine", 0.003, 0.15) * 0.3), i * 0.055, 0.5)
                 for i, m in enumerate(notes)])


def fx_gate_bad():
    x = t(0.45)
    f = 330 * np.exp(-x * 2.2) + 80
    s = tone(f, 0.45, "saw", 0.005, 0.3, 2.5)
    return lowpass(s, 2200)


def fx_launch():
    x = t(0.35)
    f = 120 + 500 * (1 - np.exp(-x * 9))
    s = tone(f, 0.35, "sine", 0.004, 0.2, 3)
    w = bandpass(noise(0.35), 600, 3000) * env(int(SR * 0.35), 0.03, 0.12, 3) * 0.5
    return mix(s, w)


def fx_clash():
    parts = []
    for i in range(4):
        parts.append(at(bandpass(noise(0.06), 1200 + i * 400, 4500) * env(int(SR * 0.06), 0.001, 0.025, 4), i * 0.035 + rng.uniform(0, 0.01), 0.3))
    return mix(*parts)


def fx_base_hit():
    x = t(0.6)
    thump = np.sin(2 * np.pi * np.cumsum(70 * np.exp(-x * 4) + 40) / SR) * env(len(x), 0.002, 0.3, 3)
    rumble = lowpass(noise(0.6), 400) * env(int(SR * 0.6), 0.01, 0.3, 3)
    return mix(thump, rumble * 0.8)


def fx_champion():
    out = mix(at(tone(note(55), 0.5, "saw", 0.02, 0.4, 2), 0, 1.2), at(tone(note(60), 0.7, "saw", 0.02, 0.5, 2), 0.18, 1.2),
              at(tone(note(67), 0.9, "saw", 0.02, 0.6, 2), 0.36, 1.4))
    return lowpass(out, 2600)


def fx_win():
    seq = [(60, 0.0), (64, 0.12), (67, 0.24), (72, 0.36), (67, 0.52), (72, 0.64)]
    parts = [at(mix(tone(note(m), 0.35 if i < 5 else 0.9, "square", 0.004, 0.25 if i < 5 else 0.6) * 0.5, tone(note(m - 12), 0.35, "tri", 0.004, 0.25) * 0.4), s, 1.8)
             for i, (m, s) in enumerate(seq)]
    return lowpass(mix(*parts), 5000)


def fx_lose():
    seq = [(67, 0.0), (63, 0.22), (60, 0.44), (55, 0.7)]
    parts = [at(tone(note(m), 0.5 if i < 3 else 1.0, "tri", 0.01, 0.35 if i < 3 else 0.7, 2), s, 1.9) for i, (m, s) in enumerate(seq)]
    return lowpass(mix(*parts), 3000)


def fx_click():
    return mix(tone(1400, 0.04, "sine", 0.001, 0.015, 4) * 0.7, tone(2800, 0.03, "sine", 0.001, 0.01, 4) * 0.2)


def fx_coin():
    return mix(tone(note(88), 0.08, "square", 0.001, 0.05) * 0.4, at(tone(note(95), 0.35, "square", 0.001, 0.2) * 0.4, 0.06, 0.45))


def fx_upgrade():
    x = t(0.5)
    f = 300 * 2 ** (x * 4)
    s = tone(f, 0.5, "square", 0.01, 0.4, 2) * 0.4
    return lowpass(mix(s, at(tone(note(84), 0.4, "tri", 0.003, 0.3), 0.3, 0.8)), 6000)


# ---------------------------------------------------------------- music

def music_loop():
    bpm = 132
    beat = 60 / bpm
    bars = 16
    total = bars * 4 * beat
    out = np.zeros(int(SR * total))

    def place(sig, when, gain=1.0):
        i = int(SR * when)
        end = min(len(out), i + len(sig))
        out[i:end] += sig[: end - i] * gain

    kick = lambda: np.sin(2 * np.pi * np.cumsum(110 * np.exp(-t(0.25) * 18) + 45) / SR) * env(int(SR * 0.25), 0.001, 0.12, 3)
    snare = lambda: mix(bandpass(noise(0.18), 900, 6000) * env(int(SR * 0.18), 0.001, 0.07, 3) * 0.7,
                        tone(190, 0.12, "tri", 0.001, 0.05) * 0.4)
    hat = lambda: highpass(noise(0.05), 7000) * env(int(SR * 0.05), 0.001, 0.015, 4)

    # chord roots (A minor -> F -> C -> G), march feel
    prog = [57, 53, 60, 55]
    lead_pattern = [0, 3, 7, 10, 7, 3, 12, 10]
    for bar in range(bars):
        root = prog[bar % 4]
        for b in range(4):
            tb = (bar * 4 + b) * beat
            place(kick(), tb, 0.9 if b % 2 == 0 else 0.6)
            if b % 2 == 1:
                place(snare(), tb, 0.55)
            for h in range(2):
                place(hat(), tb + h * beat / 2, 0.18)
            # bass: root on beats, octave bounce
            m = root - 24 + (12 if b % 2 == 1 else 0)
            place(lowpass(tone(note(m), beat * 0.9, "saw", 0.005, beat * 0.6, 2), 900), tb, 0.38)
        # lead line on second half of the loop
        if bar >= 8:
            for k in range(8):
                m = root + 12 + lead_pattern[(k + bar) % 8] - (12 if lead_pattern[(k + bar) % 8] > 7 else 0)
                place(lowpass(tone(note(m), beat * 0.45, "square", 0.004, beat * 0.3, 3), 3500), bar * 4 * beat + k * beat / 2, 0.16)
        # pad chord
        for iv in (0, 3, 7):
            place(lowpass(tone(note(root + iv), 4 * beat, "saw", 0.3, 3 * beat, 1.5), 1200), bar * 4 * beat, 0.07)
    return out


if __name__ == "__main__":
    save("sfx_shot", fx_shot(), 0.5)
    save("sfx_hit", fx_hit(), 0.45)
    save("sfx_pop", fx_pop(), 0.7)
    save("sfx_boom", fx_boom(), 0.9)
    save("sfx_crate", fx_crate(), 0.85)
    save("sfx_gate_good", fx_gate_good(), 0.8)
    save("sfx_gate_bad", fx_gate_bad(), 0.8)
    save("sfx_launch", fx_launch(), 0.8)
    save("sfx_clash", fx_clash(), 0.7)
    save("sfx_base_hit", fx_base_hit(), 0.95)
    save("sfx_champion", fx_champion(), 0.9)
    save("sfx_win", fx_win(), 0.9)
    save("sfx_lose", fx_lose(), 0.85)
    save("sfx_click", fx_click(), 0.6)
    save("sfx_coin", fx_coin(), 0.7)
    save("sfx_upgrade", fx_upgrade(), 0.8)
    save("music_loop", music_loop(), 0.75)
