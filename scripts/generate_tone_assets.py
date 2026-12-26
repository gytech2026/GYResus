#!/usr/bin/env python3
"""Generate original low-level tone assets used by the metronome and fallback alerts."""
from __future__ import annotations

import math
import struct
import wave
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RAW = ROOT / "core" / "audio" / "src" / "main" / "res" / "raw"
SAMPLE_RATE = 22050


def render(segments: list[tuple[float, float, float]]) -> bytes:
    """segments: (duration_seconds, frequency_hz, amplitude)."""
    frames = bytearray()
    for duration, frequency, amplitude in segments:
        count = int(SAMPLE_RATE * duration)
        for i in range(count):
            t = i / SAMPLE_RATE
            envelope = 1.0
            attack = int(SAMPLE_RATE * 0.004)
            release = int(SAMPLE_RATE * 0.020)
            if i < attack:
                envelope = i / max(attack, 1)
            if i > count - release:
                envelope = max(0.0, (count - i) / max(release, 1))
            sample = amplitude * envelope * math.sin(2.0 * math.pi * frequency * t)
            frames += struct.pack("<h", int(max(-1.0, min(1.0, sample)) * 32767))
    return bytes(frames)


def write(name: str, pcm: bytes) -> None:
    RAW.mkdir(parents=True, exist_ok=True)
    with wave.open(str(RAW / name), "wb") as handle:
        handle.setnchannels(1)
        handle.setsampwidth(2)
        handle.setframerate(SAMPLE_RATE)
        handle.writeframes(pcm)


def main() -> None:
    write("tick.wav", render([(0.075, 1180.0, 0.58)]))
    write("alert.wav", render([(0.11, 860.0, 0.55), (0.075, 0.0, 0.0), (0.11, 860.0, 0.55), (0.075, 0.0, 0.0), (0.15, 660.0, 0.55)]))
    write("confirm.wav", render([(0.09, 740.0, 0.45), (0.05, 0.0, 0.0), (0.14, 990.0, 0.45)]))
    print("Generated tick.wav, alert.wav, confirm.wav")


if __name__ == "__main__":
    main()

