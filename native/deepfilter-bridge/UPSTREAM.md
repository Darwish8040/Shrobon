# Pinned runtime adaptation

`src/runtime.rs` is `libDF/src/tract.rs` from DeepFilterNet commit
`d375b2d8309e0935d165700c91da9de862a99c31` (MIT OR Apache-2.0).
The accompanying licenses apply to that file. The original dependency remains
pinned for its FFT, filterbank, and other shared primitives.

Changes: import primitives from `df` instead of `crate`; add `always_process`
(default false), and guard the upstream six-frame absolute-input-power shortcut
with it. The experimental DeepFilterNet candidate sets this flag true so quiet speech and long pauses continue
through inference and advance all model state. The offline baseline preserves
the original shortcut. No learned weights, thresholds, or tensor math changed.

Keep this small adaptation synchronized deliberately when upgrading upstream.
The existing Tract path allocates tensors during inference and synthesis; it is
not allocation-free. The new controller uses fixed storage and performs no I/O.

The final Android app uses GTCRN with ONNX Runtime in GtcrnProcessor.h.
This bridge and its GTCRN Tract prototype are evaluation-only and excluded from
the APK. They remain available to reproduce the baseline and runtime comparison.
