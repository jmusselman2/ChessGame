"""Generates ChessGame's seven feedback sounds (M23.7, D109 as amended 2026-12-17).

Every sound is synthesised here from fixed numbers, so running this again writes the same
files. This script and the files it writes are committed together: that is each sound's
recorded provenance. Nothing is downloaded and no recording is used.

    python -I scripts/sounds/generate_sounds.py chess-app/app/src/main/res/raw

Needs Python 3.11+ and NumPy. Writes 16-bit mono 44.1 kHz WAV files:

    feedback_move.wav      a soft wooden tap: a piece set down
    feedback_capture.wav   two taps close together: one piece knocked, one set down
    feedback_check.wav     a firmer tap with a short bright ring
    feedback_win.wav       three gentle rising notes
    feedback_loss.wav      three gentle falling notes
    feedback_draw.wav      two gentle level notes
    feedback_request.wav   two light knocks, as at a door
"""

import sys
import wave
from pathlib import Path

import numpy as np

RATE = 44100


def silence(seconds):
    return np.zeros(int(RATE * seconds))


def tap(pitch, length=0.11, body=0.9, click=0.35, seed=1, decay=38.0):
    """A wooden tap: a few damped resonances of the board, and a brief filtered click."""
    t = np.arange(int(RATE * length)) / RATE
    envelope = np.exp(-decay * t)
    tone = (
        np.sin(2 * np.pi * pitch * t)
        + 0.45 * np.sin(2 * np.pi * pitch * 2.32 * t) * np.exp(-60 * t)
        + 0.25 * np.sin(2 * np.pi * pitch * 3.9 * t) * np.exp(-90 * t)
    )
    rng = np.random.default_rng(seed)
    noise = rng.standard_normal(len(t))
    kernel = np.ones(6) / 6  # a gentle low-pass, so the click is a knock, not a hiss
    noise = np.convolve(noise, kernel, mode="same") * np.exp(-400 * t)
    out = body * tone * envelope + click * noise
    attack = np.minimum(1, t / 0.002)
    return out * attack


def note(pitch, length=0.32, level=0.6):
    """A soft bell-like note: a sine with a little of its octave, gently rising and fading."""
    t = np.arange(int(RATE * length)) / RATE
    envelope = np.minimum(1, t / 0.012) * np.exp(-6.5 * t)
    return level * envelope * (np.sin(2 * np.pi * pitch * t) + 0.18 * np.sin(2 * np.pi * pitch * 2 * t))


def join(*parts):
    return np.concatenate(parts)


def overlay(base, extra, at):
    start = int(RATE * at)
    end = min(len(base), start + len(extra))
    out = base.copy()
    out[start:end] += extra[: end - start]
    return out


def sounds():
    move = tap(420, seed=1)
    capture = join(tap(520, length=0.07, seed=2, decay=55), silence(0.035), tap(400, seed=3))
    check = overlay(tap(460, length=0.16, body=1.0, seed=4), note(1318.5, 0.14, 0.22), 0.01)
    # C5, E5, G5 rising; A4, F4, D4 falling; two level D5s.
    win = join(note(523.25, 0.22), note(659.25, 0.22), note(783.99, 0.42))
    loss = join(note(440.0, 0.24), note(349.23, 0.24), note(293.66, 0.46))
    draw = join(note(587.33, 0.26), silence(0.04), note(587.33, 0.34))
    request = join(tap(760, length=0.06, body=0.7, click=0.2, seed=5, decay=70), silence(0.09), tap(760, length=0.08, body=0.7, click=0.2, seed=6, decay=70))
    return {
        "move": move,
        "capture": capture,
        "check": check,
        "win": win,
        "loss": loss,
        "draw": draw,
        "request": request,
    }


def write(path, signal, peak=0.55):
    """[signal] normalised to [peak] of full scale, with a short fade out, as 16-bit PCM."""
    signal = signal / np.max(np.abs(signal)) * peak
    fade = min(len(signal), int(RATE * 0.01))
    signal[-fade:] *= np.linspace(1, 0, fade)
    data = (signal * 32767).astype("<i2").tobytes()
    with wave.open(str(path), "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(RATE)
        out.writeframes(data)


def main(out):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    for name, signal in sounds().items():
        write(out / f"feedback_{name}.wav", signal)


if __name__ == "__main__":
    main(sys.argv[1])
