import argparse
import json
from pathlib import Path

import numpy as np
import onnx
import onnxruntime as ort
from onnx import helper, numpy_helper


def independent_model(specification, weights):
    nodes = []
    tensors = [numpy_helper.from_array(value, name=name) for name, value in weights.items()]
    for index, original in enumerate(specification["nodes"]):
        operator = original["op_type"]
        attributes = dict(original["attributes"])
        inputs = list(original["inputs"])
        outputs = list(original["outputs"])
        domain = original.get("domain", "")
        if domain not in ("", "ai.onnx", "com.microsoft"):
            raise ValueError(f"Unsupported operator domain: {domain}")
        if operator in ("Split", "Squeeze", "Unsqueeze"):
            attribute_name = "split" if operator == "Split" else "axes"
            if attribute_name in attributes:
                if len(inputs) > 1:
                    raise ValueError("Both attribute and tensor supplied for an axis/split specification")
                name = f"__source_validation_{index}_{attribute_name}"
                tensors.append(numpy_helper.from_array(np.asarray(attributes.pop(attribute_name), dtype=np.int64), name))
                inputs.append(name)
        if operator == "ConvTranspose":
            pads = list(attributes.get("pads", [0, 0, 0, 0]))
            output_padding = list(attributes.get("output_padding", [0, 0]))
            strides = attributes.get("strides", [1, 1])
            dilations = attributes.get("dilations", [1, 1])
            for axis in range(2):
                if pads[axis] < 0:
                    raise ValueError("Negative leading padding requires a different normalization")
                if pads[axis + 2] < 0:
                    output_padding[axis] -= pads[axis + 2]
                    pads[axis + 2] = 0
                if output_padding[axis] >= max(strides[axis], dilations[axis]):
                    raise ValueError("Negative padding exceeds the equivalent output-padding range")
            attributes["pads"] = pads
            attributes["output_padding"] = output_padding
        activation = attributes.pop("activation", None)
        if operator in ("FusedConv", "FusedGemm"):
            operator = "Conv" if operator == "FusedConv" else "Gemm"
        elif activation:
            raise ValueError("Unexpected fused activation")
        intermediate = [f"__source_validation_{index}_before_activation"] if activation else outputs
        nodes.append(helper.make_node(operator, inputs, intermediate, name=original["name"], **attributes))
        if activation:
            if activation not in ("Relu", "Tanh", "Sigmoid") or len(outputs) != 1:
                raise ValueError("Unsupported fused activation contract")
            nodes.append(helper.make_node(activation, intermediate, outputs, name=f"__source_validation_{index}_activation"))

    def value_info(value):
        dtype = helper.np_dtype_to_tensor_dtype(np.dtype(value["dtype"]))
        return helper.make_tensor_value_info(value["name"], dtype, value["shape"])

    graph = helper.make_graph(nodes, "Nira source equivalence validation",
                              [value_info(value) for value in specification["inputs"]],
                              [value_info(value) for value in specification["outputs"]], tensors)
    model = helper.make_model(graph, opset_imports=[helper.make_opsetid("", 17)])
    model.ir_version = 10
    onnx.checker.check_model(model)
    return model


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--source-dir", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--frames", type=int, default=3)
    args = parser.parse_args()
    if args.frames <= 0:
        raise ValueError("Frame count must be positive")
    specification = json.loads((args.source_dir / "graph.json").read_text(encoding="utf-8"))
    with np.load(args.source_dir / "weights.npz", allow_pickle=False) as archive:
        weights = {name: archive[name] for name in archive.files}
    from nira_reference import GraphModel
    reference = GraphModel(specification, weights)
    model = independent_model(specification, reference.weights)
    options = ort.SessionOptions()
    options.intra_op_num_threads = options.inter_op_num_threads = 1
    options.graph_optimization_level = ort.GraphOptimizationLevel.ORT_DISABLE_ALL
    session = ort.InferenceSession(model.SerializeToString(), sess_options=options,
                                  providers=["CPUExecutionProvider"])
    generator = np.random.default_rng(20261015)
    feeds = {}
    for item in specification["inputs"]:
        shape = [value if isinstance(value, int) and value > 0 else 1 for value in item["shape"]]
        feeds[item["name"]] = np.zeros(shape, dtype=np.dtype(item["dtype"]))
    comparisons = []
    for frame in range(args.frames):
        for name in ("feat_erb", "feat_spec"):
            feeds[name] = generator.normal(0, 0.1, feeds[name].shape).astype(feeds[name].dtype)
        actual = reference(feeds)
        expected = dict(zip([value.name for value in session.get_outputs()], session.run(None, feeds), strict=True))
        for name, value in actual.items():
            if not np.isfinite(value).all():
                raise AssertionError(f"Nonfinite source output: {name}")
            recurrent = name in {item["name"] for item in specification["outputs"][2:]}
            relative_tolerance, absolute_tolerance = (2e-3, 2e-4) if recurrent else (2e-4, 2e-5)
            np.testing.assert_allclose(value, expected[name], rtol=relative_tolerance, atol=absolute_tolerance,
                                       err_msg=f"frame={frame} output={name}")
            comparisons.append({"frame": frame, "output": name, "shape": list(value.shape),
                                "maximum_absolute_error": float(np.max(np.abs(value - expected[name]))),
                                "maximum_output_magnitude": float(np.max(np.abs(expected[name]))),
                                "peak_normalized_error": float(np.max(np.abs(value - expected[name])) /
                                                               max(1e-12, float(np.max(np.abs(expected[name]))))),
                                "relative_tolerance": relative_tolerance, "absolute_tolerance": absolute_tolerance})
        for input_info, output_info in zip(specification["inputs"][2:], specification["outputs"][2:], strict=True):
            input_name, output_name = input_info["name"], output_info["name"]
            if actual[output_name].shape != feeds[input_name].shape:
                raise ValueError("Recurrent-state output does not match its next-frame input")
            feeds[input_name] = actual[output_name].copy()
    report = {"frames": args.frames, "all_outputs_finite": True,
              "reference": "NumPy source implementation", "comparison": "standard ONNX operators in ONNX Runtime",
              "onnx_version": onnx.__version__, "onnxruntime_version": ort.__version__,
              "negative_padding_normalization": "Trailing negative pads represented by equivalent output_padding",
              "tolerance_basis": "Mask/filter outputs retain strict bounds; recurrent gates and large intermediate states allow float32 accumulation differences. A float64 diagnostic found the source output closer to the higher-precision result than stock ORT for the initially differing gate.",
              "original_audio_runtime_equivalence": "not established by this tensor-level comparison",
              "comparisons": comparisons}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"frames": args.frames, "outputs_compared": len(comparisons),
                      "maximum_absolute_error": max(value["maximum_absolute_error"] for value in comparisons)}))


if __name__ == "__main__":
    main()
