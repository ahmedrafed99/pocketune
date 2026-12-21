"""The demo video's soundtrack: a soft loop synthesised here, so it is nobody else's music.

Not run by itself; used by demo_edit.py.
"""
import array
import math
import random
import wave

RATE = 44100
BEAT = 60 / 76
#: Dmaj7, Bm7, Gmaj7, A7: MIDI notes, one chord a bar.
CHORDS = ((50, 57, 61, 66), (47, 54, 57, 62), (43, 50, 54, 59), (45, 52, 55, 61))
#: What the app's "slowed + reverb" preset does to a song.
SLOW = 0.85


def _tone(mix, start, seconds, note, volume, decay):
    frequency = 440 * 2 ** ((note - 69) / 12)
    first = int(start * RATE)
    for i in range(min(int(seconds * RATE), len(mix) - first)):
        t = i / RATE
        envelope = min(1.0, t / 0.02) * math.exp(-t / decay) * min(1.0, (seconds - t) / 0.05)
        angle = 2 * math.pi * frequency * t
        mix[first + i] += volume * envelope * (math.sin(angle) + 0.25 * math.sin(2 * angle))


def _loop():
    """Four bars."""
    bar = 4 * BEAT
    mix = [0.0] * int(len(CHORDS) * bar * RATE)
    dice = random.Random(7)
    for number, chord in enumerate(CHORDS):
        start = number * bar
        for i, note in enumerate(chord):
            _tone(mix, start + i * 0.03, bar, note, 0.09, 2.5)
        _tone(mix, start, bar, chord[0] - 12, 0.16, 1.8)
        for step in range(8):
            _tone(mix, start + step * BEAT / 2, 0.5, dice.choice(chord) + 12, 0.035, 0.25)
        for beat in range(4):
            if beat % 2 == 0:
                _tone(mix, start + beat * BEAT, 0.18, 33, 0.3, 0.06)  # kick
            else:
                first = int((start + beat * BEAT) * RATE)
                for i in range(int(0.09 * RATE)):
                    mix[first + i] += dice.uniform(-1, 1) * 0.07 * math.exp(-i / (0.02 * RATE))
    return mix


def soundtrack(path, seconds, slow_from=None):
    """Writes [seconds] of music, slowed and echoing from [slow_from] on."""
    loop = _loop()
    total = int(seconds * RATE)
    change = total if slow_from is None else min(total, int(slow_from * RATE))
    samples = [loop[i % len(loop)] for i in range(change)]
    position = float(change)
    while len(samples) < total:
        samples.append(loop[int(position) % len(loop)])
        position += SLOW
    for delay, gain in ((0.11, 0.35), (0.23, 0.25), (0.41, 0.18)):
        gap = int(delay * RATE)
        for i in range(change + gap, total):
            samples[i] += gain * samples[i - gap]
    fade_in, fade_out = RATE // 2, RATE * 2
    peak = max(map(abs, samples))
    out = array.array("h", (
        int(value / peak * 0.8 * min(1.0, i / fade_in, (total - i) / fade_out) * 32767)
        for i, value in enumerate(samples)
    ))
    with wave.open(str(path), "wb") as file:
        file.setnchannels(1)
        file.setsampwidth(2)
        file.setframerate(RATE)
        file.writeframes(out.tobytes())
