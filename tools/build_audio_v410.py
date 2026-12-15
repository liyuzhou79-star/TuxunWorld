#!/usr/bin/env python3
"""Original ambience + music synthesis (v4.1.0).

No samples and no third-party melodies: every track is
generated here from shaped noise, FM bird/insect calls,
drip pings, plucked-string tones and pad chords, so the
result is project-original material (see CREDITS.md).
Ambience loops are 48 s stereo, wrap-crossfaded seamless;
music tracks are ~100 s with fades. Encoded with ffmpeg
to Ogg Vorbis and loudness-normalised (ambience quieter
than music, both under the sound effects).

Usage: build_audio_v410.py [output assets/sounds dir]
"""
import os, subprocess, sys, tempfile
import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt, fftconvolve

SR = 44100
REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
    REPO, 'app/src/main/assets/sounds')
rng = np.random.default_rng(20261215)

def t_axis(dur):
    return np.arange(int(dur * SR)) / SR

def smooth_random(n, scale):
    """Slow random walk in 0..1, smoothed over ~scale s."""
    x = rng.standard_normal(max(2, int(n / SR / scale) + 2))
    x = np.cumsum(x)
    x = np.interp(np.linspace(0, len(x) - 1, n),
                  np.arange(len(x)), x)
    x -= x.min()
    return x / (x.max() + 1e-9)

def shaped_noise(dur, lo, hi, order=2):
    n = int(dur * SR)
    x = rng.standard_normal(n)
    sos = butter(order, [lo, hi], btype='band', fs=SR,
                 output='sos')
    return sosfilt(sos, x)

def low_noise(dur, cutoff):
    n = int(dur * SR)
    x = rng.standard_normal(n)
    sos = butter(2, cutoff, btype='low', fs=SR, output='sos')
    return sosfilt(sos, x)

def stereo(mono_l, mono_r=None):
    if mono_r is None:
        mono_r = mono_l
    n = min(len(mono_l), len(mono_r))
    return np.stack([mono_l[:n], mono_r[:n]], axis=1)

def pan(mono, p):
    """Constant-power pan, p in -1..1."""
    a = (p + 1) * np.pi / 4
    return np.stack([mono * np.cos(a), mono * np.sin(a)], axis=1)

def add_at(buf, clip, start_s):
    i = int(start_s * SR)
    if i < 0:
        clip = clip[-i:]
        i = 0
    if i >= len(buf):
        return
    j = min(len(buf), i + len(clip))
    if j > i:
        buf[i:j] += clip[:j - i]

def wrap_loop(buf, dur, fade=2.0):
    """Fold the tail past dur back over the head: seamless."""
    n = int(dur * SR)
    f = int(fade * SR)
    out = buf[:n].copy()
    tail = buf[n:n + f]
    ramp = np.linspace(0, 1, len(tail))[:, None]
    out[:len(tail)] = out[:len(tail)] * ramp + \
        tail * (1 - ramp)
    return out

def bird_phrase(base=None):
    """A few FM chirp syllables, like a small songbird."""
    base = base or rng.uniform(2600, 4200)
    syllables = rng.integers(2, 6)
    parts = []
    for _ in range(syllables):
        d = rng.uniform(0.07, 0.16)
        tt = t_axis(d)
        f0 = base * rng.uniform(0.9, 1.15)
        f1 = f0 * rng.uniform(0.72, 1.35)
        freq = np.linspace(f0, f1, len(tt))
        phase = 2 * np.pi * np.cumsum(freq) / SR
        env = np.sin(np.pi * tt / d) ** 1.5
        parts.append(np.sin(phase) * env)
        parts.append(np.zeros(int(rng.uniform(0.03, 0.09) * SR)))
    return np.concatenate(parts) * rng.uniform(0.10, 0.22)

def cricket_bed(dur, density=1.0, pitch=4200):
    n = int(dur * SR)
    out = np.zeros((n, 2))
    for _ in range(int(7 * density)):
        f = pitch * rng.uniform(0.88, 1.12)
        tt = t_axis(dur)
        pulse = (np.sin(2 * np.pi * rng.uniform(16, 24) * tt
                        + rng.uniform(0, 6)) > 0.25).astype(float)
        gate = smooth_random(n, 3.0)
        gate = np.clip((gate - 0.35) * 2.2, 0, 1)
        tone = np.sin(2 * np.pi * f * tt) * pulse * gate
        out += pan(tone, rng.uniform(-0.9, 0.9)) * 0.028
    return out

def wind_bed(dur, lo=300, hi=1400, gain=0.16, gust=0.7):
    n = int(dur * SR)
    cols = []
    for _ in range(2):
        x = shaped_noise(dur, lo, hi)
        env = 0.35 + gust * smooth_random(n, 4.0)
        cols.append(x * env)
    out = stereo(cols[0], cols[1])
    return out / (np.abs(out).max() + 1e-9) * gain

def leaves_bed(dur, gain=0.10):
    n = int(dur * SR)
    cols = []
    for _ in range(2):
        x = shaped_noise(dur, 1800, 7500, order=1)
        env = 0.25 + 0.75 * smooth_random(n, 2.5)
        cols.append(x * env)
    out = stereo(cols[0], cols[1])
    return out / (np.abs(out).max() + 1e-9) * gain

def owl_hoot():
    parts = []
    for d in (0.32, 0.5):
        tt = t_axis(d)
        f = 372 * (1 + 0.01 * np.sin(2 * np.pi * 9 * tt))
        tone = np.sin(2 * np.pi * np.cumsum(f) / SR)
        tone += 0.25 * np.sin(4 * np.pi * np.cumsum(f) / SR)
        env = np.sin(np.pi * tt / d) ** 1.2
        parts.append(tone * env * 0.16)
        parts.append(np.zeros(int(0.28 * SR)))
    return np.concatenate(parts)

def frog_croak():
    parts = []
    for _ in range(rng.integers(3, 7)):
        d = 0.14
        tt = t_axis(d)
        f = rng.uniform(280, 460)
        tone = np.sin(2 * np.pi * f * tt) + \
            0.5 * np.sin(2 * np.pi * f * 2.02 * tt)
        am = 0.5 + 0.5 * np.sin(2 * np.pi * 32 * tt)
        env = np.sin(np.pi * tt / d)
        parts.append(tone * am * env * 0.13)
        parts.append(np.zeros(int(rng.uniform(0.08, 0.2) * SR)))
    return np.concatenate(parts)

def drip():
    d = 0.5
    tt = t_axis(d)
    freq = 1500 * np.exp(-tt * 6) + 620
    tone = np.sin(2 * np.pi * np.cumsum(freq) / SR)
    return tone * np.exp(-tt * 14) * 0.30

def amb_forest_day(dur):
    buf = wind_bed(dur + 2, 250, 1100, 0.07) + \
        leaves_bed(dur + 2, 0.085)
    t = 0.5
    while t < dur:
        add_at(buf, pan(bird_phrase(), rng.uniform(-0.85, 0.85)), t)
        t += rng.uniform(1.2, 4.2)
    return wrap_loop(buf, dur)

def amb_forest_night(dur):
    buf = wind_bed(dur + 2, 200, 800, 0.055) + \
        cricket_bed(dur + 2, 1.0)
    for t in (7.0, 29.0):
        add_at(buf, pan(owl_hoot(), rng.uniform(-0.6, 0.6)), t)
    return wrap_loop(buf, dur)

def amb_jungle(dur):
    buf = leaves_bed(dur + 2, 0.11) + \
        cricket_bed(dur + 2, 1.5, pitch=5200)
    t = 0.3
    while t < dur:
        add_at(buf, pan(bird_phrase(rng.uniform(1800, 3400)),
                        rng.uniform(-0.9, 0.9)), t)
        t += rng.uniform(0.7, 2.4)
    return wrap_loop(buf, dur)

def amb_desert(dur):
    buf = wind_bed(dur + 2, 350, 2200, 0.20, gust=1.0)
    n = len(buf)
    whistle = shaped_noise(dur + 2, 900, 1300, order=4)
    env = np.clip(smooth_random(n, 5.0) - 0.45, 0, 1) ** 2
    buf += stereo(whistle * env, whistle * env) * 0.5
    return wrap_loop(buf, dur)

def amb_snow(dur):
    buf = wind_bed(dur + 2, 250, 1600, 0.22, gust=1.1)
    n = len(buf)
    howl = shaped_noise(dur + 2, 550, 850, order=4)
    env = np.clip(smooth_random(n, 6.0) - 0.4, 0, 1) ** 2
    buf += stereo(howl * env, howl * env) * 0.7
    return wrap_loop(buf, dur)

def amb_ocean(dur):
    n = int((dur + 2) * SR)
    tt = t_axis(dur + 2)
    swell = 0.45 + 0.55 * (0.5 + 0.5 * np.sin(
        2 * np.pi * tt / 9.5 + 1.3 * np.sin(2 * np.pi * tt / 23)))
    cols = []
    for phase in (0.0, 0.7):
        deep = low_noise(dur + 2, 480)
        foam = shaped_noise(dur + 2, 1400, 5200, order=1)
        env = np.roll(swell, int(phase * SR))
        cols.append(deep * env * 1.4 + foam * env ** 3 * 0.5)
    buf = stereo(cols[0], cols[1])
    buf = buf / (np.abs(buf).max() + 1e-9) * 0.30
    return wrap_loop(buf, dur)

def amb_cave(dur):
    buf = wind_bed(dur + 2, 90, 420, 0.10, gust=0.5)
    t = 1.0
    while t < dur:
        clip = drip()
        p = rng.uniform(-0.8, 0.8)
        for k, (delay, g) in enumerate(
                [(0, 1.0), (0.31, 0.45), (0.67, 0.22),
                 (1.13, 0.10)]):
            add_at(buf, pan(clip * g, p * (1 - k * 0.2)),
                   t + delay)
        t += rng.uniform(1.6, 5.0)
    return wrap_loop(buf, dur)

def amb_swamp(dur):
    buf = leaves_bed(dur + 2, 0.05) + \
        cricket_bed(dur + 2, 0.8, pitch=3800)
    n = len(buf)
    lap = low_noise(dur + 2, 700)
    env = 0.4 + 0.6 * smooth_random(n, 3.5)
    buf += stereo(lap * env, lap * env) * 0.35
    t = 0.8
    while t < dur:
        add_at(buf, pan(frog_croak(), rng.uniform(-0.85, 0.85)), t)
        t += rng.uniform(1.8, 4.6)
    return wrap_loop(buf, dur)

# ---- music -------------------------------------------------

def note_freq(midi):
    return 440.0 * 2 ** ((midi - 69) / 12)

def pluck(midi, dur=2.2, gain=0.20):
    tt = t_axis(dur)
    f = note_freq(midi)
    tone = np.zeros(len(tt))
    for harm, amp in [(1, 1.0), (2, 0.45), (3, 0.20),
                      (4, 0.09), (5, 0.04)]:
        tone += amp * np.sin(2 * np.pi * f * harm * tt) * \
            np.exp(-tt * (2.2 + harm * 0.9))
    attack = np.minimum(1, tt / 0.006)
    return tone * attack * gain

def pad_chord(midis, dur, gain=0.05):
    tt = t_axis(dur)
    env = np.minimum(1, tt / 1.4) * \
        np.minimum(1, (dur - tt) / 1.6)
    out = np.zeros((len(tt), 2))
    for midi in midis:
        for detune, p in [(-4, -0.5), (4, 0.5)]:
            f = note_freq(midi) * 2 ** (detune / 1200)
            tone = np.sin(2 * np.pi * f * tt) + \
                0.35 * np.sin(2 * np.pi * f * 2 * tt) + \
                0.12 * np.sin(2 * np.pi * f * 3 * tt)
            out += pan(tone, p)
    return out * env[:, None] * gain

def reverb(buf, seconds=2.6, wet=0.32):
    n = int(seconds * SR)
    tt = t_axis(seconds)
    out = buf.copy()
    for ch in range(2):
        ir = rng.standard_normal(n) * np.exp(-tt * 2.4)
        ir = sosfilt(butter(2, 3800, btype='low', fs=SR,
                            output='sos'), ir)
        conv = fftconvolve(buf[:, ch], ir)[:len(buf)]
        conv /= (np.abs(conv).max() + 1e-9)
        peak = np.abs(buf[:, ch]).max() + 1e-9
        out[:, ch] += conv * peak * wet
    return out

def compose(progression, scale, bars, bar_s=4.8,
            melody_density=0.62, arp=False, seed_note=72):
    """Chord pads + bass + pentatonic pluck melody."""
    total = bars * bar_s + 4
    buf = np.zeros((int(total * SR), 2))
    note = seed_note
    for bar in range(bars):
        chord = progression[bar % len(progression)]
        t0 = bar * bar_s
        add_at(buf, pad_chord(chord, bar_s + 1.6), t0)
        add_at(buf, pan(pluck(chord[0] - 12, 3.4, 0.16), 0), t0)
        steps = 8 if arp else 4
        for step in range(steps):
            ts = t0 + step * bar_s / steps + \
                rng.uniform(-0.03, 0.03)
            if arp:
                midi = chord[step % len(chord)] + 12
                add_at(buf, pan(pluck(midi, 1.8, 0.11),
                                rng.uniform(-0.5, 0.5)), ts)
            elif rng.random() < melody_density:
                move = rng.choice([-4, -2, -1, 0, 1, 2, 4],
                                  p=[0.06, 0.2, 0.24, 0.1,
                                     0.24, 0.1, 0.06])
                idx = min(range(len(scale)),
                          key=lambda i: abs(scale[i] - note))
                idx = int(np.clip(idx + move, 0, len(scale) - 1))
                note = scale[idx]
                add_at(buf, pan(pluck(note, 2.6, 0.17),
                                rng.uniform(-0.45, 0.45)), ts)
    buf = reverb(buf)
    fade = int(2.0 * SR)
    buf[:fade] *= np.linspace(0, 1, fade)[:, None]
    buf[-fade:] *= np.linspace(1, 0, fade)[:, None]
    return buf

def music_day():
    prog = [[60, 64, 67], [57, 60, 64], [53, 57, 60],
            [55, 59, 62]]
    scale = [72, 74, 76, 79, 81, 84, 86, 88]
    return compose(prog, scale, bars=20)

def music_night():
    prog = [[57, 60, 64], [53, 57, 60], [48, 52, 55],
            [55, 59, 62]]
    scale = [69, 72, 74, 76, 79, 81, 84]
    return compose(prog, scale, bars=20, bar_s=5.6,
                   melody_density=0.42, seed_note=76)

def music_menu():
    prog = [[55, 59, 62], [52, 55, 59], [48, 52, 55],
            [50, 54, 57]]
    scale = [71, 74, 76, 79, 81, 83, 86]
    return compose(prog, scale, bars=18, bar_s=4.4,
                   arp=True, seed_note=79)

TRACKS = [
    ('amb_forest_day', lambda: amb_forest_day(48), -27, 2),
    ('amb_forest_night', lambda: amb_forest_night(48), -27, 2),
    ('amb_jungle', lambda: amb_jungle(48), -27, 2),
    ('amb_desert', lambda: amb_desert(48), -27, 2),
    ('amb_snow', lambda: amb_snow(48), -27, 2),
    ('amb_ocean', lambda: amb_ocean(48), -26, 2),
    ('amb_cave', lambda: amb_cave(48), -28, 2),
    ('amb_swamp', lambda: amb_swamp(48), -27, 2),
    ('music_day', music_day, -20, 4),
    ('music_night', music_night, -21, 4),
    ('music_menu', music_menu, -20, 4),
]

def main():
    os.makedirs(OUT, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        only = os.environ.get('TRACKS_ONLY', '')
        for name, fn, lufs, q in TRACKS:
            if only and name not in only.split(','):
                continue
            buf = fn()
            peak = np.abs(buf).max()
            buf = buf / peak * 0.89
            wav = os.path.join(tmp, name + '.wav')
            wavfile.write(wav, SR,
                          (buf * 32767).astype(np.int16))
            ogg = os.path.join(OUT, name + '.ogg')
            subprocess.run(
                ['ffmpeg', '-y', '-v', 'error', '-i', wav,
                 '-af', f'loudnorm=I={lufs}:TP=-2:LRA=11',
                 '-ar', '44100',
                 '-c:a', 'libvorbis', '-q:a', str(q), ogg],
                check=True)
            print(name, f'{len(buf) / SR:.1f}s',
                  os.path.getsize(ogg), 'bytes')

if __name__ == '__main__':
    main()
