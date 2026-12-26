import argparse
import hashlib
import json
from pathlib import Path
import subprocess

import numpy as np


def power(values):
    return float(np.mean(np.square(values, dtype=np.float64))) if values.size else 0.0


def delta(before, after):
    return float(10 * np.log10(max(power(after), 1e-24) / max(power(before), 1e-24)))


def evaluate(args):
    args.output_dir.mkdir(parents=True, exist_ok=True)
    source = np.fromfile(args.input, dtype="<f4") * args.input_scale
    if args.reference.suffix == ".f32":
        reference = np.fromfile(args.reference, dtype="<f4")
    else:
        decoded = subprocess.check_output([
            str(args.ffmpeg), "-v", "error", "-i", str(args.reference),
            "-f", "f32le", "-ar", "48000", "-ac", "1", "pipe:1",
        ])
        reference = np.frombuffer(decoded, dtype="<f4")
    reference = reference * args.input_scale
    source.tofile(args.output_dir / "input.f32")
    results = {}
    for mode in ["baseline", "leveled"]:
        output = args.output_dir / f"{mode}.f32"
        command = [str(args.runner), str(args.model), str(args.output_dir / "input.f32"),
                   str(output), str(args.strength), str(args.output_dir / f"{mode}.csv")]
        if mode == "leveled":
            command.append("level")
        subprocess.run(command, check=True, capture_output=True, text=True)
        raw = np.fromfile(output, dtype="<f4")[1280:1280 + source.size]
        if raw.size != source.size or not np.isfinite(raw).all():
            raise ValueError("Invalid candidate output")
        results[mode] = np.clip(raw * 3, -0.85, 0.85)
    count = min(reference.size, source.size) // 480
    reference = reference[:count * 480].reshape(count, 480)
    reference_db = 10 * np.log10(np.maximum(np.mean(reference.astype(float) ** 2, axis=1), 1e-24))
    anchor = float(reference_db.max())
    masks = {
        "foreground": reference_db > anchor - 20,
        "quiet_fragments": (reference_db > anchor - 40) & (reference_db <= anchor - 20),
        "background": reference_db < anchor - 55,
    }
    report = {
        "input_sha256": hashlib.sha256(args.input.read_bytes()).hexdigest(),
        "reference_sha256": hashlib.sha256(args.reference.read_bytes()).hexdigest(),
        "input_scale": args.input_scale, "strength_percent": args.strength,
        "playback_volume_percent": 300, "offset_samples": 1280,
        "reference_peak_frame_dbfs": anchor,
        "reference_thresholds_relative_db": {"foreground": -20, "quiet_floor": -40, "background_ceiling": -55},
        "note": "Reference-selected energy intervals, not an intelligibility or distance score. Scaled input does not simulate worse SNR or reverberation.",
        "intervals": {},
    }
    baseline = results["baseline"][:count * 480].reshape(count, 480)
    leveled = results["leveled"][:count * 480].reshape(count, 480)
    for name, mask in masks.items():
        report["intervals"][name] = {
            "frames": int(mask.sum()),
            "rms_change_db": delta(baseline[mask], leveled[mask]) if mask.any() else None,
        }
    for mode, values in results.items():
        report[mode] = {
            "peak": float(np.max(abs(values))),
            "limited_percent": float(100 * np.mean(abs(values) >= 0.85)),
            "finite": bool(np.isfinite(values).all()),
        }
    (args.output_dir / "report.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--runner", type=Path, required=True)
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--reference", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--input-scale", type=float, default=1.0)
    parser.add_argument("--strength", type=float, default=90.0)
    parser.add_argument("--ffmpeg", type=Path, default=Path("C:/ffmpeg/bin/ffmpeg.exe"))
    evaluate(parser.parse_args())
