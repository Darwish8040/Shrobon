import copy
import hashlib
import importlib.util
import json
import tempfile
import unittest
from pathlib import Path

import numpy as np
import onnx
import onnxruntime as ort


ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "native/nira-artifacts/source/quality"
LOADER = importlib.util.spec_from_file_location("build_nira_onnx", ROOT / "scripts/build-nira-onnx.py")
BUILD = importlib.util.module_from_spec(LOADER)
LOADER.loader.exec_module(BUILD)


class CompleteQualityConversionTests(unittest.TestCase):
    maxDiff = 1500

    @classmethod
    def setUpClass(cls):
        cls.workspace = tempfile.TemporaryDirectory(prefix="nira-onnx-conversion-")
        cls.addClassCleanup(cls.workspace.cleanup)
        cls.first = Path(cls.workspace.name) / "first/nira_quality.onnx"
        cls.second = Path(cls.workspace.name) / "second/nira_quality.onnx"
        cls.manifest = BUILD.build(SOURCE, cls.first)
        BUILD.build(SOURCE, cls.second, expected_sha256=cls.manifest["output"]["sha256"])
        cls.spec = json.loads((SOURCE / "graph.json").read_bytes())
        cls.model = onnx.load(cls.first)

    def test_model_and_hash_manifest_are_deterministic(self):
        self.assertEqual(self.first.read_bytes(), self.second.read_bytes())
        self.assertEqual(self.first.with_suffix(".manifest.json").read_bytes(),
                         self.second.with_suffix(".manifest.json").read_bytes())
        manifest = json.loads(self.first.with_suffix(".manifest.json").read_bytes())
        self.assertEqual(manifest["output"]["sha256"], hashlib.sha256(self.first.read_bytes()).hexdigest())
        self.assertEqual(manifest["output"]["nbytes"], self.first.stat().st_size)
        self.assertEqual(manifest["source"]["graph_sha256"], hashlib.sha256((SOURCE / "graph.json").read_bytes()).hexdigest())
        self.assertEqual(manifest["source"]["weights_sha256"], hashlib.sha256((SOURCE / "weights.npz").read_bytes()).hexdigest())

    def test_all_initializers_keep_exact_name_dtype_shape_and_bytes(self):
        expected = BUILD.load_weights(self.spec, SOURCE / "weights.npz")
        actual = {value.name: onnx.numpy_helper.to_array(value) for value in self.model.graph.initializer}
        self.assertEqual(set(actual), set(expected))
        self.assertEqual(len(actual), 247)
        for name, array in expected.items():
            with self.subTest(name=name):
                self.assertEqual(actual[name].dtype, array.dtype)
                self.assertEqual(actual[name].shape, array.shape)
                self.assertEqual(actual[name].tobytes(), array.tobytes())

    def test_complete_normalization_and_native_input_output_contract(self):
        onnx.checker.check_model(self.model, full_check=True)
        self.assertEqual(self.model.ir_version, 10)
        self.assertEqual([(v.domain, v.version) for v in self.model.opset_import], [("", 17)])
        self.assertEqual(len(self.model.graph.node), 478)
        self.assertTrue(all(n.domain in ("", "ai.onnx") for n in self.model.graph.node))
        self.assertTrue(all(n.op_type not in ("FusedConv", "FusedGemm") for n in self.model.graph.node))
        transposes = [n for n in self.model.graph.node if n.op_type == "ConvTranspose"]
        self.assertEqual(len(transposes), 64)
        for node in transposes:
            attrs = {a.name: onnx.helper.get_attribute_value(a) for a in node.attribute}
            self.assertEqual(attrs["pads"], [0, 0, 0, 0])
            self.assertEqual(attrs["output_padding"], [0, 1])
        for actual, expected in [(self.model.graph.input, BUILD.INPUTS), (self.model.graph.output, BUILD.OUTPUTS)]:
            self.assertEqual([v.name for v in actual], [n for n, _ in expected])
            for value, (_, shape) in zip(actual, expected, strict=True):
                self.assertEqual(value.type.tensor_type.elem_type, onnx.TensorProto.FLOAT)
                self.assertEqual([d.dim_value for d in value.type.tensor_type.shape.dim], shape)

    def test_recurrent_onnx_execution_returns_all_finite_outputs(self):
        options = ort.SessionOptions()
        options.intra_op_num_threads = options.inter_op_num_threads = 1
        session = ort.InferenceSession(str(self.first), sess_options=options, providers=["CPUExecutionProvider"])
        feeds = {name: np.zeros(shape, dtype=np.float32) for name, shape in BUILD.INPUTS}
        generator = np.random.default_rng(20261016)
        for _ in range(3):
            for name in ("feat_erb", "feat_spec"):
                feeds[name] = generator.normal(0, 0.1, feeds[name].shape).astype(np.float32)
            outputs = session.run(None, feeds)
            self.assertEqual(len(outputs), 7)
            for array, (_, shape) in zip(outputs, BUILD.OUTPUTS, strict=True):
                self.assertEqual(list(array.shape), shape)
                self.assertTrue(np.isfinite(array).all())
            for (name, _), value in zip(BUILD.INPUTS[2:], outputs[2:], strict=True):
                feeds[name] = value

    def test_wrong_expected_hash_leaves_existing_output_untouched(self):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "nira_quality.onnx"
            output.write_bytes(b"existing artifact")
            with self.assertRaisesRegex(BUILD.ConversionError, "Output SHA-256 mismatch"):
                BUILD.build(SOURCE, output, expected_sha256="0" * 64)
            self.assertEqual(output.read_bytes(), b"existing artifact")
            self.assertFalse(output.with_suffix(".manifest.json").exists())


class ConverterValidationTests(unittest.TestCase):
    def test_reject_bad_source_identity_format_counts_and_contracts(self):
        original = json.loads((SOURCE / "graph.json").read_bytes())
        for key, value in [("format", "unknown"), ("nodes", []), ("initializers", []),
                           ("provenance", {"input_sha256": "0" * 64}), ("inputs", []), ("outputs", [])]:
            spec = dict(original)
            spec[key] = value
            with self.subTest(key=key), self.assertRaises(BUILD.ConversionError):
                BUILD.validate_contract(spec)
        spec = copy.deepcopy(original)
        spec["inputs"][0]["shape"] = [1, 1, 1, 32]
        with self.assertRaisesRegex(BUILD.ConversionError, "contract mismatch"):
            BUILD.validate_contract(spec)

    def test_remaps_storage_keys_to_exact_initializer_names(self):
        array = np.arange(6, dtype=np.float32).reshape(2, 3)
        entry = {"name": "original/name:0", "weight_key": "storage/0", "numpy_dtype": array.dtype.str,
                 "dtype": "float32", "data_type": 1, "onnx_dtype": "FLOAT", "shape": [2, 3], "nbytes": array.nbytes,
                 "sha256": hashlib.sha256(array.tobytes()).hexdigest()}
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "weights.npz"
            np.savez(path, **{"storage/0": array})
            actual = BUILD.load_weights({"initializers": [entry]}, path)
            self.assertEqual(set(actual), {"original/name:0"})
            self.assertEqual(actual[entry["name"]].tobytes(), array.tobytes())
            for field, value in [("shape", [6]), ("dtype", "float64"), ("sha256", "0" * 64),
                                 ("nbytes", 4), ("numpy_dtype", "<i4"), ("data_type", 7), ("onnx_dtype", "INT64")]:
                broken = {**entry, field: value}
                with self.subTest(field=field), self.assertRaisesRegex(BUILD.ConversionError, "mismatch"):
                    BUILD.load_weights({"initializers": [broken]}, path)
            np.savez(path, **{"storage/0": array, "undeclared": array})
            with self.assertRaisesRegex(BUILD.ConversionError, "undeclared"):
                BUILD.load_weights({"initializers": [entry]}, path)

    def test_reject_output_input_collisions_and_malformed_expected_hash(self):
        for path in [SOURCE / "graph.json", SOURCE / "weights.npz"]:
            with self.subTest(path=path), self.assertRaisesRegex(BUILD.ConversionError, "overwrite"):
                BUILD.build(SOURCE, path)
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "output.onnx"
            with self.assertRaisesRegex(BUILD.ConversionError, "distinct"):
                BUILD.build(SOURCE, output, manifest_path=output)
            with self.assertRaisesRegex(BUILD.ConversionError, "64 hexadecimal"):
                BUILD.build(SOURCE, output, expected_sha256="bad")
            self.assertFalse(output.exists())

    def test_reject_ambiguous_and_nonfinite_json(self):
        with self.assertRaisesRegex(BUILD.ConversionError, "Duplicate JSON key"):
            json.loads('{"name":1,"name":2}', object_pairs_hook=BUILD.unique_object)
        with self.assertRaisesRegex(BUILD.ConversionError, "Nonfinite JSON"):
            json.loads('{"value":NaN}', parse_constant=BUILD.reject_constant)


if __name__ == "__main__":
    unittest.main()
