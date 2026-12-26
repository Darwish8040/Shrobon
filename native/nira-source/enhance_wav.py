import argparse
import json
import wave
from pathlib import Path

import numpy as np

from nira_audio import HOP_SIZE, SAMPLE_RATE, NiraAudioPipeline
from nira_reference import GraphModel


def enhance(source_directory, input_path, output_path, strength):
    if input_path.resolve() == output_path.resolve() or output_path.exists():
        raise ValueError("Use a new output path")
    with wave.open(str(input_path), "rb") as recording:
        if (recording.getnchannels(), recording.getsampwidth(), recording.getframerate()) != (1, 2, SAMPLE_RATE):
            raise ValueError("Expected mono 16-bit PCM WAV at 32000 Hz")
        if not 0 < recording.getnframes() <= SAMPLE_RATE * 180:
            raise ValueError("Expected between one sample and 180 seconds")
        samples = np.frombuffer(recording.readframes(recording.getnframes()), dtype="<i2").astype(np.float32) / np.float32(32768)
    specification = json.loads((source_directory / "graph.json").read_text(encoding="utf-8"))
    pipeline = NiraAudioPipeline(GraphModel(specification, source_directory / "weights.npz"))
    padded_size = ((samples.size + HOP_SIZE - 1) // HOP_SIZE + 1) * HOP_SIZE
    padded = np.zeros(padded_size, dtype=np.float32)
    padded[:samples.size] = samples
    result = np.zeros_like(padded)
    for offset in range(0, padded_size, HOP_SIZE):
        result[offset:offset + HOP_SIZE] = pipeline.process(padded[offset:offset + HOP_SIZE], strength / 100)
    result = result[HOP_SIZE:HOP_SIZE + samples.size]
    if result.size != samples.size or not np.isfinite(result).all():
        raise ValueError("Invalid source pipeline output")
    limited = (np.clip(result, -0.85, 0.85) * np.float32(32768)).astype("<i2")
    with wave.open(str(output_path), "wb") as recording:
        recording.setnchannels(1)
        recording.setsampwidth(2)
        recording.setframerate(SAMPLE_RATE)
        recording.writeframes(limited.tobytes())
    print(json.dumps({"samples": int(samples.size), "sample_rate": SAMPLE_RATE, "strength": strength,
                      "finite": True, "output_peak_before_limiting": float(np.max(np.abs(result))),
                      "runtime": "NumPy source; native waveform equivalence unverified"}))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--source-dir", type=Path, required=True)
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--strength", type=int, choices=range(101), default=100, metavar="0..100")
    args = parser.parse_args()
    enhance(args.source_dir, args.input, args.output, args.strength)


if __name__ == "__main__":
    main()
