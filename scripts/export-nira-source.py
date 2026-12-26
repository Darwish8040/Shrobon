"""Export a custom-built, inspectable reconstruction of a decrypted ORT graph."""

import argparse
import hashlib
import heapq
import importlib
import io
import json
import math
import pprint
import re
import struct
import sys
import tempfile
import zipfile
from pathlib import Path

import numpy as np


QUALITY_SHA256 = "b2d59a791e44743efea469de84e3c183ad376a166eb1a80291626bea1b901854"
FBS_PACKAGE = "onnxruntime.tools.ort_format_model.ort_flatbuffers_py.fbs"
DTYPES = {
    1: ("FLOAT", "<f4"), 2: ("UINT8", "u1"), 3: ("INT8", "i1"),
    4: ("UINT16", "<u2"), 5: ("INT16", "<i2"), 6: ("INT32", "<i4"),
    7: ("INT64", "<i8"), 9: ("BOOL", "?"), 10: ("FLOAT16", "<f2"),
    11: ("DOUBLE", "<f8"), 12: ("UINT32", "<u4"), 13: ("UINT64", "<u8"),
    14: ("COMPLEX64", "<c8"), 15: ("COMPLEX128", "<c16"),
}
ATTRIBUTE_TYPES = {
    1: "FLOAT", 2: "INT", 3: "STRING", 4: "TENSOR", 5: "GRAPH",
    6: "FLOATS", 7: "INTS", 8: "STRINGS", 9: "TENSORS", 10: "GRAPHS",
}


class ExportError(ValueError):
    pass


def fbs(name):
    return getattr(importlib.import_module(f"{FBS_PACKAGE}.{name}"), name)


def text(value):
    return None if value is None else value.decode("utf-8", errors="surrogateescape")


def strings(table, field):
    return [text(getattr(table, field)(i)) for i in range(getattr(table, field + "Length")())]


def integers(table, field):
    return [int(getattr(table, field)(i)) for i in range(getattr(table, field + "Length")())]


def check_fields(table, count, forbidden=()):
    if table is None:
        raise ExportError("Missing required FlatBuffer table")
    tab = table._tab
    position = tab.Pos - struct.unpack_from("<i", tab.Bytes, tab.Pos)[0]
    size = struct.unpack_from("<H", tab.Bytes, position)[0]
    for slot in range(4, size, 2):
        if (slot >= 4 + 2 * count or slot in forbidden) and tab.Offset(slot):
            raise ExportError(f"Unsupported {type(table).__name__} schema field {slot}")


def dtype_info(code):
    if code not in DTYPES:
        raise ExportError(f"Unsupported tensor data type {code}")
    name, dtype = DTYPES[code]
    return {"dtype": np.dtype(dtype).name, "numpy_dtype": np.dtype(dtype).str,
            "data_type": code, "onnx_dtype": name}


def float_value(value, raw):
    return float(value) if math.isfinite(value) else {"float32_bits": raw.hex()}


def decode_type(info):
    if info is None:
        return None
    check_fields(info, 3)
    tag = info.ValueType()
    result = {"denotation": text(info.Denotation()), "value_type": tag}
    names = {1: "TensorTypeAndShape", 2: "SequenceType", 3: "MapType"}
    if tag not in names:
        raise ExportError(f"Unsupported value type {tag}")
    union = info.Value()
    if union is None:
        raise ExportError("Missing type union value")
    value = fbs(names[tag])()
    value.Init(union.Bytes, union.Pos)
    if tag == 1:
        check_fields(value, 2)
        result.update(dtype_info(value.ElemType()))
        shape = value.Shape()
        result["shape"] = None
        result["dimensions"] = None
        if shape is not None:
            check_fields(shape, 1)
            dims = []
            for i in range(shape.DimLength()):
                dim = shape.Dim(i)
                check_fields(dim, 2)
                dv = dim.Value()
                if dv is None:
                    dims.append({"denotation": text(dim.Denotation()), "value": None})
                    continue
                check_fields(dv, 3)
                if dv.DimType() not in (0, 1, 2):
                    raise ExportError(f"Unsupported dimension type {dv.DimType()}")
                dims.append({"denotation": text(dim.Denotation()), "value": {
                    "dim_type": dv.DimType(), "dim_value": int(dv.DimValue()),
                    "dim_param": text(dv.DimParam())}})
            result["dimensions"] = dims
            result["shape"] = [None if d["value"] is None or d["value"]["dim_type"] == 0
                               else d["value"]["dim_value"] if d["value"]["dim_type"] == 1
                               else d["value"]["dim_param"] for d in dims]
    elif tag == 2:
        check_fields(value, 1)
        result["element_type"] = decode_type(value.ElemType())
    else:
        check_fields(value, 2)
        result["key_type"] = dtype_info(value.KeyType())
        result["value"] = decode_type(value.ValueType())
    return result


def decode_value(value):
    check_fields(value, 3)
    info = decode_type(value.Type())
    result = {"name": text(value.Name()), "doc_string": text(value.DocString()), "type": info}
    result["shape"] = None if info is None else info.get("shape")
    result["dtype"] = None if info is None else info.get("dtype")
    return result


def schedule(nodes, available):
    producers = {}
    for i, node in enumerate(nodes):
        for name in node["outputs"]:
            if name:
                if name in producers or name in available:
                    raise ExportError(f"Duplicate graph value producer {name!r}")
                producers[name] = i
    dependencies = []
    consumers = [[] for _ in nodes]
    for i, node in enumerate(nodes):
        deps = set()
        for name in node["inputs"] + node["implicit_inputs"]:
            if not name or name in available:
                continue
            if name not in producers:
                raise ExportError(f"Missing graph input/producer {name!r}")
            deps.add(producers[name])
        dependencies.append(len(deps))
        for dep in deps:
            consumers[dep].append(i)
    ready = [i for i, count in enumerate(dependencies) if not count]
    heapq.heapify(ready)
    ordered = []
    while ready:
        i = heapq.heappop(ready)
        ordered.append(nodes[i])
        for consumer in consumers[i]:
            dependencies[consumer] -= 1
            if not dependencies[consumer]:
                heapq.heappush(ready, consumer)
    if len(ordered) != len(nodes):
        raise ExportError("Graph contains a dependency cycle")
    return ordered


class Reader:
    def __init__(self):
        self.weights = {}

    def tensor(self, tensor, key=None):
        check_fields(tensor, 7)
        info = dtype_info(tensor.DataType())
        name = text(tensor.Name())
        if tensor.ExternalDataOffset() != -1:
            raise ExportError(f"External tensor data is unsupported: {name!r}")
        if tensor.StringDataLength():
            raise ExportError(f"Unexpected string tensor payload: {name!r}")
        shape = integers(tensor, "Dims")
        if any(d < 0 for d in shape):
            raise ExportError(f"Negative initializer dimension: {name!r}")
        raw = tensor.RawDataAsNumpy().tobytes() if tensor.RawDataLength() else b""
        expected = math.prod(shape) * np.dtype(info["numpy_dtype"]).itemsize
        if len(raw) != expected:
            raise ExportError(f"Tensor byte count mismatch for {name!r}: {len(raw)} != {expected}")
        key = name if key is None else key
        if not key or "\x00" in key or key in self.weights:
            raise ExportError(f"Invalid or duplicate initializer name {key!r}")
        if key + ".npy" in self.weights or (key.endswith(".npy") and key[:-4] in self.weights):
            raise ExportError(f"Ambiguous NPZ initializer name {key!r}")
        self.weights[key] = np.frombuffer(raw, dtype=info["numpy_dtype"]).reshape(tuple(shape)).copy()
        return {"name": name, **info, "shape": shape, "weight_key": key,
                "nbytes": len(raw), "sha256": hashlib.sha256(raw).hexdigest(),
                "doc_string": text(tensor.DocString()), "external_data_offset": -1}

    def attribute(self, attr, location):
        check_fields(attr, 13)
        kind = attr.Type()
        if kind not in ATTRIBUTE_TYPES:
            raise ExportError(f"Unsupported attribute type {kind} at {location}")
        payload_fields = {1: 10, 2: 12, 3: 14, 4: 16, 5: 18,
                          6: 20, 7: 22, 8: 24, 9: 26, 10: 28}
        check_fields(attr, 13, set(payload_fields.values()) - {payload_fields[kind]})
        details = {"name": text(attr.Name()), "type": kind,
                   "type_name": ATTRIBUTE_TYPES[kind], "doc_string": text(attr.DocString())}
        if kind == 1:
            offset = attr._tab.Offset(10)
            raw = bytes(attr._tab.Bytes[attr._tab.Pos + offset:attr._tab.Pos + offset + 4]) if offset else bytes(4)
            details["raw_float32_hex"] = raw.hex()
            value = float_value(attr.F(), raw)
        elif kind == 2:
            value = int(attr.I())
        elif kind == 3:
            raw = attr.S()
            if raw is None:
                raise ExportError(f"Missing STRING attribute at {location}")
            details["raw_string_hex"] = raw.hex()
            value = text(raw)
        elif kind == 4:
            value = self.tensor(attr.T(), f"__attributes__/{location}/tensor")
        elif kind == 5:
            value = self.graph(attr.G(), location)
        elif kind == 6:
            raw = attr.FloatsAsNumpy().tobytes() if attr.FloatsLength() else b""
            details["raw_float32_hex"] = raw.hex()
            value = [float_value(attr.Floats(i), raw[i * 4:i * 4 + 4]) for i in range(attr.FloatsLength())]
        elif kind == 7:
            value = integers(attr, "Ints")
        elif kind == 8:
            raw = [attr.Strings(i) for i in range(attr.StringsLength())]
            details["raw_strings_hex"] = [s.hex() for s in raw]
            value = [text(s) for s in raw]
        elif kind == 9:
            value = [self.tensor(attr.Tensors(i), f"__attributes__/{location}/tensor/{i}")
                     for i in range(attr.TensorsLength())]
        else:
            value = [self.graph(attr.Graphs(i), f"{location}/graph/{i}")
                     for i in range(attr.GraphsLength())]
        details["value"] = value
        return details

    def graph(self, graph, location="graph"):
        check_fields(graph, 9)
        if graph.SparseInitializersLength():
            raise ExportError("Sparse initializers are unsupported")
        runtime = graph.RuntimeOptimizations()
        if runtime is not None:
            check_fields(runtime, 1)
            if runtime.RecordsLength():
                raise ExportError("Runtime optimization records are unsupported")
        initializers = [self.tensor(graph.Initializers(i), None if location == "graph"
                                   else f"__subgraphs__/{location}/{text(graph.Initializers(i).Name())}")
                        for i in range(graph.InitializersLength())]
        values = [decode_value(graph.NodeArgs(i)) for i in range(graph.NodeArgsLength())]
        by_name = {}
        for value in values:
            if value["name"] in by_name:
                raise ExportError(f"Duplicate valueInfo {value['name']!r}")
            by_name[value["name"]] = value
        input_names, output_names = strings(graph, "Inputs"), strings(graph, "Outputs")
        if any(name not in by_name for name in input_names + output_names):
            raise ExportError("Graph input/output is missing its valueInfo")
        nodes = []
        for i in range(graph.NodesLength()):
            node = graph.Nodes(i)
            check_fields(node, 13)
            attrs = [self.attribute(node.Attributes(j), f"{location}/node/{i}/attribute/{j}")
                     for j in range(node.AttributesLength())]
            if len({a["name"] for a in attrs}) != len(attrs):
                raise ExportError(f"Duplicate attribute at node {i}")
            if any(not a["name"] for a in attrs):
                raise ExportError(f"Unnamed attribute at node {i}")
            nodes.append({"name": text(node.Name()), "op_type": text(node.OpType()),
                          "domain": text(node.Domain()) or "", "inputs": strings(node, "Inputs"),
                          "outputs": strings(node, "Outputs"), "since_version": node.SinceVersion(),
                          "attributes": {a["name"]: a["value"] for a in attrs},
                          "attribute_details": attrs, "source_order": i, "index": node.Index(),
                          "node_type": node.Type(), "doc_string": text(node.DocString()),
                          "execution_provider": text(node.ExecutionProviderType()),
                          "input_arg_counts": integers(node, "InputArgCounts"),
                          "implicit_inputs": strings(node, "ImplicitInputs")})
        edges = []
        for i in range(graph.NodeEdgesLength()):
            edge = graph.NodeEdges(i)
            check_fields(edge, 3)
            record = {"node_index": edge.NodeIndex()}
            for field, key in [("InputEdges", "inputs"), ("OutputEdges", "outputs")]:
                record[key] = [{"node_index": getattr(edge, field)(j).NodeIndex(),
                                "src_arg_index": getattr(edge, field)(j).SrcArgIndex(),
                                "dst_arg_index": getattr(edge, field)(j).DstArgIndex()}
                               for j in range(getattr(edge, field + "Length")())]
            edges.append(record)
        available = set(input_names) | {t["name"] for t in initializers}
        nodes = schedule(nodes, available)
        produced = available | {name for n in nodes for name in n["outputs"] if name}
        if any(name not in produced for name in output_names):
            raise ExportError("Graph output has no producer")
        return {"nodes": nodes, "inputs": [by_name[n] for n in input_names],
                "outputs": [by_name[n] for n in output_names], "initializers": initializers,
                "value_info": values, "node_edges": edges, "max_node_index": graph.MaxNodeIndex(),
                "runtime_optimizations": None if runtime is None else {"records": []}}


def kernel_schema(resolver):
    if resolver is None:
        return None
    check_fields(resolver, 1)
    records = []
    for i in range(resolver.OpKernelTypeStrArgsLength()):
        entry = resolver.OpKernelTypeStrArgs(i)
        check_fields(entry, 2)
        args = []
        for j in range(entry.KernelTypeStrArgsLength()):
            item = entry.KernelTypeStrArgs(j)
            check_fields(item, 2)
            values = []
            for k in range(item.ArgsLength()):
                arg = item.Args(k)
                check_fields(arg, 2)
                values.append({"arg_type": arg.ArgType(), "index": arg.Index()})
            args.append({"kernel_type_str": text(item.KernelTypeStr()), "args": values})
        records.append({"op_id": text(entry.OpId()), "kernel_type_str_args": args})
    return records


def read_model(model_path, expected_sha256=QUALITY_SHA256):
    if not isinstance(expected_sha256, str) or not re.fullmatch(r"[0-9a-fA-F]{64}", expected_sha256):
        raise ExportError("Expected SHA-256 must contain exactly 64 hexadecimal characters")
    model_path = Path(model_path)
    data = model_path.read_bytes()
    actual = hashlib.sha256(data).hexdigest()
    if actual != expected_sha256.lower():
        raise ExportError(f"Model SHA-256 mismatch: expected {expected_sha256.lower()}, got {actual}")
    if len(data) < 8 or data[4:8] != b"ORTM":
        raise ExportError("Invalid ORT format: missing ORTM identifier")
    try:
        session = fbs("InferenceSession").GetRootAsInferenceSession(data, 0)
        check_fields(session, 4, (8,))
        version = text(session.OrtVersion())
        if version not in ("5", "6"):
            raise ExportError(f"Unsupported ORT format version {version!r}")
        model = session.Model()
        check_fields(model, 10)
        reader = Reader()
        spec = reader.graph(model.Graph())
        opsets = []
        for i in range(model.OpsetImportLength()):
            item = model.OpsetImport(i)
            check_fields(item, 2)
            opsets.append({"domain": text(item.Domain()) or "", "version": item.Version()})
        metadata = []
        for i in range(model.MetadataPropsLength()):
            item = model.MetadataProps(i)
            check_fields(item, 2)
            metadata.append({"key": text(item.Key()), "value": text(item.Value())})
        spec.update({"format": "shrobon-source-graph-v1", "opsets": opsets,
                     "model_metadata": {"ir_version": model.IrVersion(), "domain": text(model.Domain()),
                                        "model_version": model.ModelVersion(),
                                        "producer_name": text(model.ProducerName()),
                                        "producer_version": text(model.ProducerVersion()),
                                        "doc_string": text(model.DocString()),
                                        "graph_doc_string": text(model.GraphDocString()),
                                        "metadata_props": metadata},
                     "ort_schema": {"namespace": FBS_PACKAGE, "format_version": version,
                                    "kernel_type_str_resolver": kernel_schema(session.KernelTypeStrResolver())},
                     "provenance": {"description": "Custom-built source reconstruction of the supplied inference graph and parameters.",
                                    "training_provenance": "Unknown; training source and training data were not supplied.",
                                    "input_file": model_path.name, "input_sha256": actual,
                                    "input_nbytes": len(data)}})
        return spec, reader.weights
    except ExportError:
        raise
    except (IndexError, KeyError, TypeError, ValueError, OverflowError, struct.error, UnicodeError) as exc:
        raise ExportError(f"Invalid ORT FlatBuffer: {exc}") from exc


def json_bytes(value):
    return (json.dumps(value, ensure_ascii=True, indent=2, sort_keys=True, allow_nan=False) + "\n").encode("utf-8")


def model_source(spec):
    literal = pprint.pformat(spec, width=110, sort_dicts=True, compact=False)
    lines = [
        '"""Custom-built source reconstruction of the supplied inference graph.',
        '',
        'Training source, training data, and training provenance are unknown.',
        'execute_graph(call_node, values) exposes the scheduled graph as explicit calls.',
        'The adapter call_node(node, values) reads and writes the named value mapping.',
        '"""', '', 'from pathlib import Path', '', 'import numpy as np',
        'from nira_reference import GraphModel', '', '', f'MODEL_SPEC = {literal}', '',
        'SPEC = MODEL_SPEC', '', '', 'def load_weights(path=None):',
        '    path = Path(path) if path is not None else Path(__file__).with_name("weights.npz")',
        '    with np.load(path, allow_pickle=False) as archive:',
        '        return {name: archive[name] for name in archive.files}', '', '',
        'def build_model(weights=None):',
        '    if weights is None or isinstance(weights, (str, Path)):',
        '        weights = load_weights(weights)',
        '    return GraphModel(MODEL_SPEC, weights)', '', '',
        'def run(feeds, weights=None):', '    return build_model(weights).run(feeds)', '', '',
        'def execute_graph(call_node, values):',
    ]
    for i, node in enumerate(spec["nodes"]):
        lines.append(f'    call_node(MODEL_SPEC["nodes"][{i}], values)')
    lines.append('    return {item["name"]: values[item["name"]] for item in MODEL_SPEC["outputs"]}')
    return ("\n".join(lines) + "\n").encode("utf-8")


def write_weights(path, weights):
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_STORED, allowZip64=True) as archive:
        for name, array in weights.items():
            buffer = io.BytesIO()
            np.lib.format.write_array(buffer, array, allow_pickle=False)
            entry = zipfile.ZipInfo(name + ".npy", date_time=(1980, 1, 1, 0, 0, 0))
            entry.create_system = 3
            entry.external_attr = 0o600 << 16
            archive.writestr(entry, buffer.getvalue())


def export_model(model_path, output_dir, parameters=None, expected_sha256=QUALITY_SHA256):
    spec, weights = read_model(model_path, expected_sha256)
    parameters_data = None
    if parameters is not None:
        parameters = Path(parameters)
        parameters_data = parameters.read_bytes()
        try:
            original = json.loads(parameters_data, parse_constant=lambda v: (_ for _ in ()).throw(ValueError(v)))
        except (ValueError, UnicodeError) as exc:
            raise ExportError(f"Invalid parameters JSON: {exc}") from exc
        spec["parameters"] = original
        spec["provenance"]["parameters"] = {"input_file": parameters.name,
                                             "sha256": hashlib.sha256(parameters_data).hexdigest(),
                                             "nbytes": len(parameters_data), "export_file": "parameters.json"}
    spec["operator_types"] = sorted({(n["domain"], n["op_type"], n["since_version"])
                                     for n in spec["nodes"]})
    spec["operator_types"] = [{"domain": d, "op_type": op, "since_version": v}
                              for d, op, v in spec["operator_types"]]
    source = model_source(spec)
    compile(source, "model.py", "exec")
    manifest = json_bytes(spec)
    output_dir = Path(output_dir)
    names = ["model.py", "weights.npz", "graph.json", "parameters.json"]
    inputs = [Path(model_path).resolve()] + ([] if parameters is None else [parameters.resolve()])
    if any((output_dir / name).resolve() in inputs for name in names):
        raise ExportError("Output would overwrite an input file")
    output_dir.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix=".nira-export-", dir=output_dir) as temp:
        staging = Path(temp)
        (staging / "model.py").write_bytes(source)
        (staging / "graph.json").write_bytes(manifest)
        write_weights(staging / "weights.npz", weights)
        if parameters_data is not None:
            (staging / "parameters.json").write_bytes(parameters_data)
        for name in names:
            if (staging / name).exists():
                (staging / name).replace(output_dir / name)
        if parameters_data is None:
            (output_dir / "parameters.json").unlink(missing_ok=True)
    return spec


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--parameters", type=Path)
    parser.add_argument("--expected-sha256", default=QUALITY_SHA256,
                        help="Expected input digest; defaults to the verified Quality ORT digest. Required for another model.")
    args = parser.parse_args(argv)
    try:
        spec = export_model(args.model, args.output_dir, args.parameters, args.expected_sha256)
    except (ExportError, OSError) as exc:
        parser.exit(2, f"Export failed: {exc}\n")
    print(f"Exported {len(spec['nodes'])} nodes, {len(spec['initializers'])} initializers to {args.output_dir}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
