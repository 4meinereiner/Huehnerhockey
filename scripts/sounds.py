"""Render original procedural sound effects. No audio samples are bundled."""
import math
import random
import struct
import sys
import wave
from pathlib import Path

RATE = 22050
TARGET = Path(sys.argv[1])
TARGET.mkdir(parents=True, exist_ok=True)
RNG = random.Random(72)


def voice(time, duration, start, end, noise=0, wobble=0):
    if time < 0 or time >= duration:
        return 0
    phase = 2 * math.pi * (start * time + (end - start) * time * time / (2 * duration))
    phase += wobble * math.sin(time * 120)
    attack = min(1, time * 150)
    tail = (1 - time / duration) ** 1.65
    harmonics = .53 * math.sin(phase) + .25 * math.sin(2 * phase) + .12 * math.sin(3 * phase)
    return attack * tail * (harmonics + noise * RNG.uniform(-1, 1))


def render(name, duration, parts):
    with wave.open(str(TARGET / (name + ".wav")), "wb") as file:
        file.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        frames = bytearray()
        for index in range(round(duration * RATE)):
            time = index / RATE
            sample = sum(voice(time - offset, *params) for offset, *params in parts)
            frames.extend(struct.pack("<h", round(23000 * max(-1, min(1, sample)))))
        file.writeframes(frames)


render("tap", .12, [(0, .10, 510, 155, .25, 0)])
render("cluck", .37, [(0, .13, 460, 110, .23, .6), (.1, .16, 720, 210, .21, .45)])
render("rooster", .77, [(0, .19, 490, 695, .1, .8), (.12, .29, 650, 540, .09, 1.0),
                        (.32, .43, 760, 420, .19, 1.1)])
render("goal", .79, [(0, .26, 523, 523), (.14, .26, 659, 659),
                      (.28, .24, 784, 784), (.42, .34, 1047, 1047)])
render("serve", .25, [(0, .19, 880, 660, .09, 0)])
