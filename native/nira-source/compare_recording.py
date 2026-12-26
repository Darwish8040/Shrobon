import argparse
import json
from pathlib import Path

import numpy as np


def compare(reference_prefix, candidate_prefix, output):
    results = []
    for strength in (0, 85, 100):
        reference = np.fromfile(f"{reference_prefix}-{strength}.f32", dtype="<f4").astype(np.float64)
        candidate = np.fromfile(f"{candidate_prefix}-{strength}.f32", dtype="<f4").astype(np.float64)
        if not reference.size or reference.shape != candidate.shape:
            raise ValueError("Reference and candidate must have identical nonempty sample counts")
        if not np.isfinite(reference).all() or not np.isfinite(candidate).all():
            raise ValueError("Nonfinite recording output")
        error = candidate - reference
        reference_power = float(np.mean(reference ** 2))
        relative = float(np.sqrt(np.mean(error ** 2) / max(reference_power, 1e-30)))
        maximum = float(np.max(np.abs(error)))
        correlation = float(np.corrcoef(reference, candidate)[0, 1]) if reference_power > 0 else float(np.array_equal(reference, candidate))
        passed = relative <= 0.001 and maximum <= 0.002 and correlation >= 0.99999
        results.append({"strength_percent": strength, "samples": int(reference.size), "finite": True,
                        "relative_rms_error": relative, "maximum_absolute_error": maximum,
                        "correlation": correlation, "passed": passed})
    report = {"sample_rate": 48000, "alignment": "Original sample indices; no shift, gain matching, or trimming",
              "thresholds": {"relative_rms_error": 0.001, "maximum_absolute_error": 0.002, "minimum_correlation": 0.99999},
              "comparisons": results, "all_passed": all(item["passed"] for item in results),
              "scope": "File-output agreement only; no real-time, intelligibility, training, or physical-device claim"}
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2, allow_nan=False) + "\n", encoding="utf-8")
    print(json.dumps({"all_passed": report["all_passed"], "strengths": [item["strength_percent"] for item in results],
                      "worst_relative_rms_error": max(item["relative_rms_error"] for item in results)}))
    if not report["all_passed"]:
        raise AssertionError("Source output exceeds the recorded agreement thresholds")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--reference-prefix", type=Path, required=True)
    parser.add_argument("--candidate-prefix", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    compare(args.reference_prefix, args.candidate_prefix, args.output)


if __name__ == "__main__":
    main()
