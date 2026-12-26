import ast
import hashlib
import importlib.util
import json
import struct
import sys
import tempfile
import types
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

import flatbuffers
import numpy as np


ROOT = Path(__file__).resolve().parents[2]
MODEL = ROOT / "native/nira-artifacts/standalone/nira_quality.ort"
PARAMETERS = MODEL.with_name("nira_quality.original-config.json")
LOADER = importlib.util.spec_from_file_location("nira_source_exporter", ROOT / "scripts/export-nira-source.py")
EXPORT = importlib.util.module_from_spec(LOADER)
LOADER.loader.exec_module(EXPORT)


def module(name):
    return __import__(f"{EXPORT.FBS_PACKAGE}.{name}", fromlist=[name])


def finish(builder, name, offset):
    builder.Finish(offset)
    data = bytes(builder.Output())
    return getattr(module(name), name).GetRootAs(data, 0)


def make_tensor(name, dtype, shape, raw, external_offset=-1):
    builder = flatbuffers.Builder(128)
    name_offset = builder.CreateString(name)
    data_offset = builder.CreateByteVector(raw)
    mod = module("Tensor")
    mod.StartDimsVector(builder, len(shape))
    for dim in reversed(shape):
        builder.PrependInt64(dim)
    dims_offset = builder.EndVector()
    mod.Start(builder)
    mod.AddName(builder, name_offset)
    mod.AddDataType(builder, dtype)
    mod.AddDims(builder, dims_offset)
    mod.AddRawData(builder, data_offset)
    mod.AddExternalDataOffset(builder, external_offset)
    return finish(builder, "Tensor", mod.End(builder))


def make_attribute(kind, **fields):
    builder = flatbuffers.Builder(128)
    builder.ForceDefaults(True)
    name = builder.CreateString("attribute")
    mod = module("Attribute")
    offsets = {}
    for field in ("S",):
        if field in fields:
            offsets[field] = builder.CreateString(fields.pop(field))
    for field, item_type in [("Floats", "Float32"), ("Ints", "Int64")]:
        if field in fields:
            values = fields.pop(field)
            getattr(mod, "Start" + field + "Vector")(builder, len(values))
            for value in reversed(values):
                getattr(builder, "Prepend" + item_type)(value)
            offsets[field] = builder.EndVector()
    if "Strings" in fields:
        values = [builder.CreateString(v) for v in fields.pop("Strings")]
        mod.StartStringsVector(builder, len(values))
        for value in reversed(values):
            builder.PrependUOffsetTRelative(value)
        offsets["Strings"] = builder.EndVector()
    mod.Start(builder)
    mod.AddName(builder, name)
    mod.AddType(builder, kind)
    for field, value in {**fields, **offsets}.items():
        getattr(mod, "Add" + field)(builder, value)
    return finish(builder, "Attribute", mod.End(builder))


def make_tensor_type(dimensions):
    builder = flatbuffers.Builder(256)
    dimension_offsets = []
    if dimensions is not None:
        for value in dimensions:
            dim_value = module("DimensionValue")
            parameter = builder.CreateString(value) if isinstance(value, str) else None
            dim_value.Start(builder)
            dim_value.AddDimType(builder, 2 if isinstance(value, str) else 0 if value is None else 1)
            if parameter is not None:
                dim_value.AddDimParam(builder, parameter)
            elif value is not None:
                dim_value.AddDimValue(builder, value)
            offset = dim_value.End(builder)
            dim = module("Dimension")
            dim.Start(builder)
            dim.AddValue(builder, offset)
            dimension_offsets.append(dim.End(builder))
        shape = module("Shape")
        shape.StartDimVector(builder, len(dimension_offsets))
        for offset in reversed(dimension_offsets):
            builder.PrependUOffsetTRelative(offset)
        vector = builder.EndVector()
        shape.Start(builder)
        shape.AddDim(builder, vector)
        shape_offset = shape.End(builder)
    tensor = module("TensorTypeAndShape")
    tensor.Start(builder)
    tensor.AddElemType(builder, 1)
    if dimensions is not None:
        tensor.AddShape(builder, shape_offset)
    tensor_offset = tensor.End(builder)
    info = module("TypeInfo")
    info.Start(builder)
    info.AddValueType(builder, 1)
    info.AddValue(builder, tensor_offset)
    return finish(builder, "TypeInfo", info.End(builder))


class QualityExportTests(unittest.TestCase):
    maxDiff = 1500

    @classmethod
    def setUpClass(cls):
        if not MODEL.exists():
            raise RuntimeError(f"Complete Quality ORT required for these tests: {MODEL}")
        cls.workspace = tempfile.TemporaryDirectory(prefix="nira-export-test-")
        cls.addClassCleanup(cls.workspace.cleanup)
        cls.output = Path(cls.workspace.name) / "first"
        cls.second = Path(cls.workspace.name) / "second"
        cls.spec = EXPORT.export_model(MODEL, cls.output, PARAMETERS)
        EXPORT.export_model(MODEL, cls.second, PARAMETERS)
        cls.data = MODEL.read_bytes()
        cls.session = EXPORT.fbs("InferenceSession").GetRootAsInferenceSession(cls.data, 0)
        cls.model = cls.session.Model()
        cls.graph = cls.model.Graph()

    def test_input_digest_and_complete_graph(self):
        self.assertEqual(hashlib.sha256(self.data).hexdigest(), EXPORT.QUALITY_SHA256)
        self.assertEqual(len(self.spec["nodes"]), 457)
        self.assertEqual(len(self.spec["initializers"]), 247)
        self.assertEqual(len(self.spec["value_info"]), self.graph.NodeArgsLength())
        self.assertEqual(len(self.spec["operator_types"]), 17)
        expected_shapes = [[1, 1, 1, 481], [1, 1, 1, 150, 2], [1, 2, 32, 1],
                           [1, 2, 150, 2], [1, 512], [1, 512], [1, 4, 150, 32]]
        self.assertEqual([v["shape"] for v in self.spec["inputs"]], expected_shapes)
        self.assertEqual([v["dtype"] for v in self.spec["inputs"] + self.spec["outputs"]], ["float32"] * 14)

    def test_every_initializer_roundtrips_exact_name_type_shape_bytes_and_hash(self):
        metadata = {v["name"]: v for v in self.spec["initializers"]}
        with np.load(self.output / "weights.npz", allow_pickle=False) as archive:
            self.assertEqual(set(archive.files), set(metadata))
            for i in range(self.graph.InitializersLength()):
                tensor = self.graph.Initializers(i)
                name = tensor.Name().decode("utf-8")
                with self.subTest(name=name):
                    original = tensor.RawDataAsNumpy().tobytes()
                    array = archive[name]
                    shape = tuple(tensor.Dims(j) for j in range(tensor.DimsLength()))
                    expected_dtype = {1: np.dtype("<f4"), 7: np.dtype("<i8")}[tensor.DataType()]
                    self.assertEqual(array.dtype, expected_dtype)
                    self.assertEqual(array.shape, shape)
                    self.assertEqual(array.tobytes(), original)
                    digest = hashlib.sha256(original).hexdigest()
                    self.assertEqual(metadata[name]["sha256"], digest)
                    self.assertEqual(hashlib.sha256(array.tobytes()).hexdigest(), digest)
                    self.assertEqual(metadata[name]["data_type"], tensor.DataType())
                    self.assertEqual(metadata[name]["shape"], list(shape))
                    self.assertEqual(metadata[name]["nbytes"], len(original))
                    self.assertEqual(metadata[name]["weight_key"], name)
                    self.assertEqual(metadata[name]["doc_string"], EXPORT.text(tensor.DocString()))

    def test_all_nodes_and_attributes_match_independent_flatbuffer_reads(self):
        nodes = sorted(self.spec["nodes"], key=lambda n: n["source_order"])
        for i, actual in enumerate(nodes):
            original = self.graph.Nodes(i)
            with self.subTest(node=i):
                expected = {
                    "name": EXPORT.text(original.Name()), "domain": EXPORT.text(original.Domain()) or "",
                    "op_type": EXPORT.text(original.OpType()), "since_version": original.SinceVersion(),
                    "inputs": [EXPORT.text(original.Inputs(j)) for j in range(original.InputsLength())],
                    "outputs": [EXPORT.text(original.Outputs(j)) for j in range(original.OutputsLength())],
                    "implicit_inputs": [EXPORT.text(original.ImplicitInputs(j)) for j in range(original.ImplicitInputsLength())],
                    "input_arg_counts": [original.InputArgCounts(j) for j in range(original.InputArgCountsLength())],
                    "index": original.Index(), "source_order": i, "node_type": original.Type(),
                    "doc_string": EXPORT.text(original.DocString()),
                    "execution_provider": EXPORT.text(original.ExecutionProviderType()),
                }
                for key, value in expected.items():
                    self.assertEqual(actual[key], value, key)
                self.assertEqual(len(actual["attributes"]), original.AttributesLength())
                self.assertEqual(len(actual["attribute_details"]), original.AttributesLength())
                for j in range(original.AttributesLength()):
                    attr = original.Attributes(j)
                    detail = actual["attribute_details"][j]
                    name = attr.Name().decode("utf-8")
                    kind = attr.Type()
                    self.assertEqual(detail["name"], name)
                    self.assertEqual(detail["type"], kind)
                    self.assertEqual(detail["doc_string"], EXPORT.text(attr.DocString()))
                    if kind == 1:
                        value = attr.F()
                        self.assertEqual(detail["raw_float32_hex"], struct.pack("<f", value).hex())
                    elif kind == 2:
                        value = attr.I()
                    elif kind == 3:
                        value = attr.S().decode("utf-8")
                        self.assertEqual(detail["raw_string_hex"], attr.S().hex())
                    elif kind == 7:
                        value = [attr.Ints(k) for k in range(attr.IntsLength())]
                    else:
                        self.fail(f"Independent test must handle real attribute type {kind}")
                    self.assertEqual(actual["attributes"][name], value)
                    self.assertEqual(detail["value"], value)

    def test_value_info_opsets_and_schema_are_preserved(self):
        for i, actual in enumerate(self.spec["value_info"]):
            original = self.graph.NodeArgs(i)
            self.assertEqual(actual["name"], EXPORT.text(original.Name()))
            self.assertEqual(actual["doc_string"], EXPORT.text(original.DocString()))
            info = original.Type()
            if info is None:
                self.assertIsNone(actual["type"])
                self.assertIsNone(actual["shape"])
                continue
            self.assertEqual(actual["type"]["value_type"], info.ValueType())
            tensor = EXPORT.fbs("TensorTypeAndShape")()
            value = info.Value()
            tensor.Init(value.Bytes, value.Pos)
            self.assertEqual(actual["type"]["data_type"], tensor.ElemType())
            shape = tensor.Shape()
            self.assertEqual(actual["shape"], None if shape is None else [shape.Dim(j).Value().DimValue()
                                                                         for j in range(shape.DimLength())])
        self.assertEqual(self.spec["opsets"], [{"domain": EXPORT.text(self.model.OpsetImport(i).Domain()) or "",
                                                "version": self.model.OpsetImport(i).Version()}
                                               for i in range(self.model.OpsetImportLength())])
        self.assertEqual(self.spec["ort_schema"]["format_version"], "6")
        self.assertEqual(len(self.spec["ort_schema"]["kernel_type_str_resolver"]), 17)
        self.assertEqual(self.spec["model_metadata"]["ir_version"], self.model.IrVersion())
        self.assertEqual(self.spec["max_node_index"], self.graph.MaxNodeIndex())
        self.assertEqual(len(self.spec["node_edges"]), self.graph.NodeEdgesLength())
        for i, actual in enumerate(self.spec["node_edges"]):
            original = self.graph.NodeEdges(i)
            self.assertEqual(actual["node_index"], original.NodeIndex())
            for field, key in [("InputEdges", "inputs"), ("OutputEdges", "outputs")]:
                expected = [{"node_index": getattr(original, field)(j).NodeIndex(),
                             "src_arg_index": getattr(original, field)(j).SrcArgIndex(),
                             "dst_arg_index": getattr(original, field)(j).DstArgIndex()}
                            for j in range(getattr(original, field + "Length")())]
                self.assertEqual(actual[key], expected)

    def test_scheduled_nodes_have_no_forward_references(self):
        available = {v["name"] for v in self.spec["inputs"] + self.spec["initializers"]}
        source_order = []
        for node in self.spec["nodes"]:
            self.assertTrue(all(not n or n in available for n in node["inputs"] + node["implicit_inputs"]))
            available.update(node["outputs"])
            source_order.append(node["source_order"])
        self.assertEqual(sorted(source_order), list(range(457)))
        self.assertNotEqual(source_order, list(range(457)))
        self.assertTrue(all(v["name"] in available for v in self.spec["outputs"]))

    def test_manifest_and_model_are_graph_literals_without_a_runtime_blob(self):
        manifest = json.loads((self.output / "graph.json").read_text("utf-8"))
        self.assertEqual(manifest, self.spec)
        source = (self.output / "model.py").read_text("utf-8")
        tree = ast.parse(source)
        assignment = next(n for n in tree.body if isinstance(n, ast.Assign)
                          and any(isinstance(t, ast.Name) and t.id == "MODEL_SPEC" for t in n.targets))
        self.assertEqual(ast.literal_eval(assignment.value), manifest)
        calls = [n for n in ast.walk(tree) if isinstance(n, ast.Call)
                 and isinstance(n.func, ast.Name) and n.func.id == "call_node"]
        self.assertEqual(len(calls), self.graph.NodesLength())
        imports = [n.module for n in ast.walk(tree) if isinstance(n, ast.ImportFrom)]
        self.assertIn("nira_reference", imports)
        imports += [a.name for n in ast.walk(tree) if isinstance(n, ast.Import) for a in n.names]
        self.assertFalse(any(n.split(".")[0] in {"onnxruntime", "base64", "torch"} for n in imports))
        self.assertFalse(any(isinstance(n, ast.Constant) and isinstance(n.value, bytes) for n in ast.walk(tree)))

    def test_generated_python_api_and_explicit_operations(self):
        fake_reference = types.ModuleType("nira_reference")

        class Reference:
            def __init__(self, spec, weights):
                self.spec = spec
                self.weights = weights

            def run(self, feeds):
                return feeds

        fake_reference.GraphModel = Reference
        loader = importlib.util.spec_from_file_location("reconstructed_quality", self.output / "model.py")
        generated = importlib.util.module_from_spec(loader)
        with patch.dict(sys.modules, {"nira_reference": fake_reference}):
            loader.loader.exec_module(generated)
        self.assertEqual(generated.MODEL_SPEC, self.spec)
        model = generated.build_model()
        self.assertEqual(len(model.weights), 247)
        feeds = {"sentinel": np.array([1], dtype=np.float32)}
        self.assertIs(generated.run(feeds, {}), feeds)
        values = {v["name"]: object() for v in self.spec["inputs"] + self.spec["initializers"]}
        called = []

        def call_node(node, mapping):
            self.assertTrue(all(not n or n in mapping for n in node["inputs"]))
            called.append(node["source_order"])
            mapping.update({name: object() for name in node["outputs"]})

        outputs = generated.execute_graph(call_node, values)
        self.assertEqual(called, [n["source_order"] for n in self.spec["nodes"]])
        self.assertEqual(set(outputs), {v["name"] for v in self.spec["outputs"]})

    def test_regeneration_is_byte_for_byte_deterministic(self):
        first_files = sorted(p.name for p in self.output.iterdir() if p.is_file())
        self.assertEqual(first_files, sorted(p.name for p in self.second.iterdir() if p.is_file()))
        for name in first_files:
            with self.subTest(artifact=name):
                self.assertEqual((self.output / name).read_bytes(), (self.second / name).read_bytes())
        with zipfile.ZipFile(self.output / "weights.npz") as archive:
            self.assertTrue(all(i.date_time == (1980, 1, 1, 0, 0, 0) for i in archive.infolist()))

    def test_original_parameters_and_provenance_are_exact(self):
        original = PARAMETERS.read_bytes()
        self.assertEqual((self.output / "parameters.json").read_bytes(), original)
        self.assertEqual(self.spec["parameters"], json.loads(original))
        provenance = self.spec["provenance"]
        self.assertEqual(provenance["input_sha256"], EXPORT.QUALITY_SHA256)
        self.assertEqual(provenance["input_nbytes"], len(self.data))
        self.assertEqual(provenance["parameters"]["sha256"], hashlib.sha256(original).hexdigest())
        self.assertEqual(provenance["training_provenance"], "Unknown; training source and training data were not supplied.")


class ValidationTests(unittest.TestCase):
    def test_reject_invalid_hash_before_creating_outputs(self):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "output"
            with self.assertRaisesRegex(EXPORT.ExportError, "SHA-256 mismatch"):
                EXPORT.export_model(MODEL, output, expected_sha256="0" * 64)
            self.assertFalse(output.exists())
        for digest in ["", "bad", "g" * 64, None]:
            with self.subTest(digest=digest), self.assertRaisesRegex(EXPORT.ExportError, "64 hexadecimal"):
                EXPORT.read_model(MODEL, digest)

    def test_reject_mutated_complete_input_hash(self):
        with tempfile.TemporaryDirectory() as temp:
            data = bytearray(MODEL.read_bytes())
            data[-1] ^= 1
            path = Path(temp) / "mutated.ort"
            path.write_bytes(data)
            with self.assertRaisesRegex(EXPORT.ExportError, "SHA-256 mismatch"):
                EXPORT.read_model(path)

    def test_reject_invalid_and_truncated_format_even_with_matching_hash(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "invalid.ort"
            for data in [b"", b"not a model", b"\xff\xff\xff\xffORTM", b"\x08\0\0\0ORTM\0\0"]:
                path.write_bytes(data)
                with self.subTest(data=data), self.assertRaises(EXPORT.ExportError):
                    EXPORT.read_model(path, hashlib.sha256(data).hexdigest())

    def test_reject_unsupported_attribute_and_tensor_types(self):
        for kind in [0, 11, 12, 99]:
            with self.subTest(kind=kind), self.assertRaisesRegex(EXPORT.ExportError, "Unsupported attribute type"):
                EXPORT.Reader().attribute(make_attribute(kind), "fixture")
        for dtype in [0, 8, 16, 17, 99]:
            with self.subTest(dtype=dtype), self.assertRaisesRegex(EXPORT.ExportError, "Unsupported tensor data type"):
                EXPORT.Reader().tensor(make_tensor("bad", dtype, [1], b"1234"))

    def test_attribute_lists_and_binary_strings_are_preserved(self):
        for kind, fields, expected in [
            (1, {"F": -0.0}, -0.0), (2, {"I": -(2 ** 63)}, -(2 ** 63)),
            (3, {"S": b"\xff\0\x80"}, b"\xff\0\x80".decode("utf-8", "surrogateescape")),
            (6, {"Floats": [0.25, -1.5]}, [0.25, -1.5]),
            (7, {"Ints": [-(2 ** 63), 2 ** 63 - 1]}, [-(2 ** 63), 2 ** 63 - 1]),
            (8, {"Strings": [b"a\0b", b"\xff"]}, ["a\0b", "\udcff"]),
        ]:
            with self.subTest(kind=kind):
                attr = make_attribute(kind, **fields)
                result = EXPORT.Reader().attribute(attr, "fixture")
                self.assertEqual(result["value"], expected)
                self.assertEqual(json.loads(EXPORT.json_bytes(result)), result)

    def test_nonfinite_float_attribute_preserves_raw_bits(self):
        attr = make_attribute(1, F=float("inf"))
        result = EXPORT.Reader().attribute(attr, "fixture")
        self.assertEqual(result["raw_float32_hex"], "0000807f")
        self.assertEqual(result["value"], {"float32_bits": "0000807f"})

    def test_nan_payload_and_signed_zero_attribute_bits_are_preserved(self):
        attr = make_attribute(1, F=1.0)
        data = bytearray(attr._tab.Bytes)
        position = attr._tab.Pos + attr._tab.Offset(10)
        data[position:position + 4] = bytes.fromhex("3412c07f")
        attr.Init(data, attr._tab.Pos)
        result = EXPORT.Reader().attribute(attr, "fixture")
        self.assertEqual(result["value"], {"float32_bits": "3412c07f"})
        zero = EXPORT.Reader().attribute(make_attribute(1, F=-0.0), "fixture")
        self.assertEqual(zero["raw_float32_hex"], "00000080")

    def test_unknown_rank_scalar_symbolic_and_unknown_dimensions(self):
        for dimensions in [None, [], [1, "frames", None, 0]]:
            with self.subTest(dimensions=dimensions):
                result = EXPORT.decode_type(make_tensor_type(dimensions))
                self.assertEqual(result["shape"], dimensions)
                self.assertEqual(result["dtype"], "float32")
        result = EXPORT.decode_type(make_tensor_type([1, "frames", None, 0]))
        self.assertEqual(result["dimensions"][1]["value"]["dim_type"], 2)
        self.assertEqual(result["dimensions"][1]["value"]["dim_param"], "frames")
        self.assertEqual(result["dimensions"][2]["value"]["dim_type"], 0)

    def test_unknown_schema_fields_are_rejected(self):
        builder = flatbuffers.Builder(64)
        builder.StartObject(14)
        builder.PrependInt32Slot(13, 1, 0)
        attr = finish(builder, "Attribute", builder.EndObject())
        with self.assertRaisesRegex(EXPORT.ExportError, "Unsupported Attribute schema field"):
            EXPORT.Reader().attribute(attr, "future schema")

    def test_reject_attribute_fields_not_matching_declared_type(self):
        with self.assertRaisesRegex(EXPORT.ExportError, "Unsupported Attribute schema field"):
            EXPORT.Reader().attribute(make_attribute(2, I=5, S=b"hidden"), "fixture")

    def test_scalar_empty_and_raw_float_initializers_roundtrip(self):
        reader = EXPORT.Reader()
        fixtures = [("scalar:0", 7, [], struct.pack("<q", -123)),
                    ("empty/values", 1, [0, 3], b""),
                    ("float_bits", 1, [3], bytes.fromhex("000000800100c07f0000807f"))]
        for name, dtype, shape, raw in fixtures:
            reader.tensor(make_tensor(name, dtype, shape, raw))
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "weights.npz"
            EXPORT.write_weights(path, reader.weights)
            with np.load(path, allow_pickle=False) as archive:
                for name, dtype, shape, raw in fixtures:
                    self.assertEqual(archive[name].shape, tuple(shape))
                    self.assertEqual(archive[name].tobytes(), raw)

    def test_tensor_length_names_and_shape_fail_closed(self):
        for tensor in [make_tensor("short", 1, [2], bytes(4)),
                       make_tensor("negative", 1, [-1], bytes(4)),
                       make_tensor("", 1, [1], bytes(4))]:
            with self.assertRaises(EXPORT.ExportError):
                EXPORT.Reader().tensor(tensor)
        reader = EXPORT.Reader()
        reader.tensor(make_tensor("duplicate", 1, [1], bytes(4)))
        with self.assertRaisesRegex(EXPORT.ExportError, "duplicate"):
            reader.tensor(make_tensor("duplicate", 1, [1], bytes(4)))
        with self.assertRaisesRegex(EXPORT.ExportError, "Ambiguous NPZ"):
            reader.tensor(make_tensor("duplicate.npy", 1, [1], bytes(4)))
        with self.assertRaisesRegex(EXPORT.ExportError, "External tensor data"):
            EXPORT.Reader().tensor(make_tensor("external", 1, [1], bytes(4), external_offset=0))

    def test_every_supported_numpy_storage_dtype_roundtrips(self):
        reader = EXPORT.Reader()
        for code, (_, dtype) in EXPORT.DTYPES.items():
            original = np.array([0, 1], dtype=dtype)
            name = f"type/{code}:0"
            record = reader.tensor(make_tensor(name, code, [2], original.tobytes()))
            self.assertEqual(record["data_type"], code)
            self.assertEqual(reader.weights[name].dtype, original.dtype)
            self.assertEqual(reader.weights[name].tobytes(), original.tobytes())

    def test_schedule_rejects_missing_values_cycles_and_duplicate_producers(self):
        def node(inputs, outputs):
            return {"inputs": inputs, "outputs": outputs, "implicit_inputs": []}

        for nodes in [[node(["absent"], ["out"])],
                      [node(["b"], ["a"]), node(["a"], ["b"])],
                      [node([], ["out"]), node([], ["out"])]]:
            with self.assertRaises(EXPORT.ExportError):
                EXPORT.schedule(nodes, set())


if __name__ == "__main__":
    unittest.main()
