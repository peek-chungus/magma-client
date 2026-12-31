"""Makes the camera sound of the screenshot popup out of noise and tones, so it is entirely our own. Needs numpy, scipy and ffmpeg.
python3 tools/shutter_sound.py common/src/main/resources/assets/pneumono/sounds/screenshot.ogg"""
import subprocess, sys
import numpy as np
from scipy.signal import butter, sosfilt

RATE = 44100
rng = np.random.default_rng(7)
sound = np.zeros(int(RATE * 0.42))


def add(at, part):
    i = int(at * RATE)
    sound[i:i + len(part)] += part[:len(sound) - i]


def fades(seconds, rise, fall):
    t = np.arange(int(seconds * RATE)) / RATE
    return t, np.minimum(1, t / rise) * np.exp(-t / fall)


def noise(at, loud, low, high, fall, rise=0.0004):
    """A knock or a hiss."""
    t, shape = fades(fall * 7, rise, fall)
    part = sosfilt(butter(2, [low, high], "bandpass", fs=RATE, output="sos"), rng.standard_normal(len(t))) * shape
    add(at, loud * part / np.abs(part).max())


def ring(at, loud, pitch, fall, rise=0.0004):
    """Small metal parts that go on ringing. A few tones that do not fit together, or it would be a note."""
    t, shape = fades(fall * 7, rise, fall)
    add(at, loud * shape * sum(np.sin(2 * np.pi * pitch * k * t + p) / (1 + i) for i, (k, p) in enumerate([(1, 0), (1.53, 1), (2.27, 2)])) / 1.8)


# The mirror goes up: a few small knocks close together.
for at, loud, pitch in (0.002, 0.42, 2300), (0.013, 0.36, 2100), (0.031, 0.34, 3500), (0.043, 0.36, 2700):
    noise(at, loud, 1400, 12000, 0.0035)
    ring(at, loud * 0.35, pitch, 0.006)
    noise(at, loud * 0.35, 350, 900, 0.004)
# The shutter opens, the loudest knock but one.
noise(0.081, 0.80, 1200, 14000, 0.0055)
noise(0.081, 0.34, 320, 1000, 0.007)
ring(0.081, 0.26, 3900, 0.008)
noise(0.092, 0.36, 4000, 15000, 0.012)
# The parts swing out.
noise(0.108, 0.10, 1300, 12000, 0.030)
noise(0.122, 0.13, 2500, 11000, 0.004)
# A small motor winds up, and the shutter closes.
t = np.arange(int(0.085 * RATE)) / RATE
wind = (t / t[-1]) ** 2.2 * np.minimum(1, (t[-1] - t) / 0.004)
add(0.172, 0.17 * wind * (np.sin(2 * np.pi * 1890 * t) + 0.4 * np.sin(2 * np.pi * 3810 * t + 1) + 0.25 * rng.standard_normal(len(t))))
noise(0.247, 0.82, 1100, 14000, 0.0060)
noise(0.247, 0.40, 500, 1500, 0.006)
ring(0.247, 0.34, 1900, 0.012)
noise(0.259, 0.24, 1500, 12000, 0.011)

# Louder without distortion: the peaks are rounded off, not cut.
sound = np.tanh(sound / np.abs(sound).max() * 2.2)
sound *= 0.82 / np.abs(sound).max() * np.minimum(1, (len(sound) - np.arange(len(sound))) / (0.02 * RATE))
subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "5", sys.argv[1]], input=sound.astype("<f4").tobytes(), check=True)
