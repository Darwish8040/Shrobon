"""Rebuild Nira Quality ONNX from the inspectable graph and exact NumPy weights."""

import argparse
import hashlib
import importlib.util
import io
import json
import os
import re
import sys
import tempfile
import zipfile
from pathlib import Path

import numpy as np
import onnx


ROOT = Path(__file__).resolve().parents[1]
CONVERTER = ROOT / "native/nira-source/compare_onnx.py"
QUALITY_ORT_SHA256 = "b2d59a791e44743efea469de84e3c183ad376a166eb1a80291626bea1b901854"
INPUTS = [
    ("feat_erb", [1, 1, 1, 481]), ("feat_spec", [1, 1, 1, 150, 2]),
    ("state_erb_conv0", [1, 2, 32, 1]), ("state_df_conv0", [1, 2, 150, 2]),
    ("emb_gru_state", [1, 512]), ("df_gru_state", [1, 512]),
    ("df_convp_state", [1, 4, 150, 32]),
]
OUTPUTS = [("Identity:0", [1, 1, 1, 481]), ("Identity_1:0", [1, 5, 1, 150, 2])]
OUTPUTS += [(f"Identity_{i}:0", shape) for i, (_, shape) in enumerate(INPUTS[2:], start=2)]


class ConversionError(ValueError):
    pass


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def reject_constant(value):
    raise ConversionError(f"Nonfinite JSON constant {value}")


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ConversionError(f"Duplicate JSON key {key!r}")
        result[key] = value
    return result


def validate_contract(spec):
    if spec.get("format") != "shrobon-source-graph-v1":
        raise ConversionError("Unsupported source graph format")
    if spec.get("provenance", {}).get("input_sha256") != QUALITY_ORT_SHA256:
        raise ConversionError("Source graph does not identify the pinned complete Quality ORT")
    if len(spec.get("nodes", [])) != 457 or len(spec.get("initializers", [])) != 247:
        raise ConversionError("Complete Quality graph requires 457 nodes and 247 initializers")
    for key, contract in [("inputs", INPUTS), ("outputs", OUTPUTS)]:
        actual = spec.get(key, [])
        if len(actual) != len(contract):
            raise ConversionError(f"Expected seven {key}")
        for item, (name, shape) in zip(actual, contract, strict=True):
            if item.get("name") != name or item.get("shape") != shape or item.get("dtype") != "float32":
                raise ConversionError(f"Quality {key} contract mismatch for {name}")


def load_weights(spec, path):
    weights = {}
    used = set()
    with np.load(path, allow_pickle=False) as archive:
        if len(archive.files) != len(set(archive.files)):
            raise ConversionError("Duplicate NPZ weight keys")
        for item in spec["initializers"]:
            name = item["name"]
            key = name if name in archive.files else item.get("weight_key", name)
            if name in weights or key in used or key not in archive.files:
                raise ConversionError(f"Missing, duplicate, or ambiguous initializer {name!r}")
            array = archive[key]
            raw = array.tobytes(order="C")
            if (array.dtype.str != item["numpy_dtype"] or array.dtype.name != item["dtype"] or
                    onnx.helper.np_dtype_to_tensor_dtype(array.dtype) != item["data_type"] or
                    onnx.TensorProto.DataType.Name(item["data_type"]) != item["onnx_dtype"] or
                    list(array.shape) != item["shape"] or len(raw) != item["nbytes"] or
                    sha256(raw) != item["sha256"]):
                raise ConversionError(f"Initializer type/shape/bytes/hash mismatch: {name}")
            weights[name] = array
            used.add(key)
        if used != set(archive.files):
            raise ConversionError("NPZ contains undeclared initializer arrays")
    return weights


def convert(source_dir):
    source_dir = Path(source_dir)
    graph_data = (source_dir / "graph.json").read_bytes()
    weights_path = source_dir / "weights.npz"
    weights_data = weights_path.read_bytes()
    try:
        spec = json.loads(graph_data, object_pairs_hook=unique_object, parse_constant=reject_constant)
        validate_contract(spec)
        weights = load_weights(spec, io.BytesIO(weights_data))
        loader = importlib.util.spec_from_file_location("nira_standard_onnx_conversion", CONVERTER)
        converter = importlib.util.module_from_spec(loader)
        loader.loader.exec_module(converter)
        model = converter.independent_model(spec, weights)
        model.producer_name = "Shrobon source converter"
        model.producer_version = "1"
        model.graph.name = "Nira Quality source reconstruction"
        model.doc_string = "Custom-built inference graph reconstruction. Training provenance is unknown."
        source = {"graph_file": "graph.json", "graph_sha256": sha256(graph_data),
                  "weights_file": "weights.npz", "weights_sha256": sha256(weights_data),
                  "original_ort_sha256": spec["provenance"]["input_sha256"]}
        onnx.helper.set_model_props(model, {f"shrobon.{key}": value for key, value in source.items()})
        onnx.checker.check_model(model, full_check=True)
        data = model.SerializeToString(deterministic=True)
    except ConversionError:
        raise
    except (KeyError, TypeError, ValueError, OSError, zipfile.BadZipFile, onnx.checker.ValidationError) as exc:
        raise ConversionError(f"Invalid source graph or weights: {exc}") from exc
    manifest = {
        "format": "shrobon-nira-onnx-v1", "source": source,
        "conversion": {"script_sha256": sha256(Path(__file__).read_bytes()),
                       "expression_converter_sha256": sha256(CONVERTER.read_bytes()),
                       "onnx_version": onnx.__version__, "numpy_version": np.__version__,
                       "source_node_count": len(spec["nodes"]), "source_initializer_count": len(weights),
                       "onnx_node_count": len(model.graph.node),
                       "onnx_initializer_count": len(model.graph.initializer),
                       "ir_version": model.ir_version,
                       "opsets": [{"domain": op.domain, "version": op.version} for op in model.opset_import],
                       "normalizations": ["FusedConv/FusedGemm decomposed into standard operators and activations",
                                          "Negative trailing ConvTranspose pads represented as output_padding"]},
        "inputs": [{"name": n, "shape": shape, "dtype": "float32"} for n, shape in INPUTS],
        "outputs": [{"name": n, "shape": shape, "dtype": "float32"} for n, shape in OUTPUTS],
        "provenance": "Custom-built source reconstruction; training source and training data are unknown.",
        "output": {"sha256": sha256(data), "nbytes": len(data)},
    }
    return data, manifest


def atomic_write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = None
    try:
        with tempfile.NamedTemporaryFile(prefix=".nira-onnx-", dir=path.parent, delete=False) as stream:
            temporary = Path(stream.name)
            stream.write(data)
        os.replace(temporary, path)
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)


def build(source_dir, output, manifest_path=None, expected_sha256=None):
    source_dir, output = Path(source_dir), Path(output)
    manifest_path = Path(manifest_path) if manifest_path is not None else output.with_suffix(".manifest.json")
    protected = {p.resolve() for p in [source_dir / "graph.json", source_dir / "weights.npz",
                                     source_dir / "parameters.json", CONVERTER, Path(__file__)]}
    if output.resolve() == manifest_path.resolve() or output.resolve() in protected or manifest_path.resolve() in protected:
        raise ConversionError("Output paths must be distinct and must not overwrite source inputs")
    if expected_sha256 is not None and not re.fullmatch(r"[a-fA-F0-9]{64}", expected_sha256):
        raise ConversionError("Expected SHA-256 must contain 64 hexadecimal characters")
    data, manifest = convert(source_dir)
    digest = manifest["output"]["sha256"]
    if expected_sha256 is not None and digest != expected_sha256.lower():
        raise ConversionError(f"Output SHA-256 mismatch: expected {expected_sha256.lower()}, got {digest}")
    manifest["output"]["file"] = output.name
    manifest_data = (json.dumps(manifest, indent=2, sort_keys=True, allow_nan=False) + "\n").encode("utf-8")
    atomic_write(output, data)
    atomic_write(manifest_path, manifest_data)
    return manifest


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-dir", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--manifest", type=Path)
    parser.add_argument("--expected-sha256")
    args = parser.parse_args(argv)
    try:
        manifest = build(args.source_dir, args.output, args.manifest, args.expected_sha256)
    except (ConversionError, OSError) as exc:
        parser.exit(2, f"Nira ONNX conversion failed: {exc}\n")
    print(json.dumps(manifest["output"], sort_keys=True))
    return 0


if __name__ == "__main__":
    sys.exit(main())
