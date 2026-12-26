from pathlib import Path

import numpy as np


def _activation(value, name):
    if not name:
        return value
    if name == "Relu":
        return np.maximum(value, 0)
    if name == "Tanh":
        return np.tanh(value)
    if name == "Sigmoid":
        result = np.empty_like(value)
        positive = value >= 0
        result[positive] = 1 / (1 + np.exp(-value[positive]))
        exponential = np.exp(value[~positive])
        result[~positive] = exponential / (1 + exponential)
        return result
    raise NotImplementedError(f"Unsupported activation: {name}")


def _spatial_attributes(attributes):
    auto_pad = attributes.get("auto_pad", "NOTSET")
    if auto_pad not in ("NOTSET", "VALID"):
        raise NotImplementedError(f"Unsupported automatic padding: {auto_pad}")
    strides = tuple(attributes.get("strides", (1, 1)))
    dilations = tuple(attributes.get("dilations", (1, 1)))
    pads = tuple(attributes.get("pads", (0, 0, 0, 0)))
    if len(strides) != 2 or len(dilations) != 2 or len(pads) != 4:
        raise NotImplementedError("Only two-dimensional convolution is supported")
    if min(*strides, *dilations) <= 0:
        raise ValueError("Convolution strides and dilations must be positive")
    return strides, dilations, pads, int(attributes.get("group", 1))


def _conv(inputs, attributes):
    value, weight = inputs[:2]
    strides, dilations, pads, groups = _spatial_attributes(attributes)
    if value.ndim != 4 or weight.ndim != 4:
        raise ValueError("Convolution requires NCHW input and OIHW weights")
    if min(pads) < 0:
        raise NotImplementedError("Negative forward-convolution padding is unsupported")
    batches, channels, _, _ = value.shape
    outputs, channels_per_group, kernel_h, kernel_w = weight.shape
    if groups < 1 or channels != channels_per_group * groups or outputs % groups:
        raise ValueError("Invalid grouped convolution channel layout")
    padded = np.pad(value, ((0, 0), (0, 0), (pads[0], pads[2]), (pads[1], pads[3])))
    effective_h = (kernel_h - 1) * dilations[0] + 1
    effective_w = (kernel_w - 1) * dilations[1] + 1
    windows = np.lib.stride_tricks.sliding_window_view(padded, (effective_h, effective_w), axis=(2, 3))
    windows = windows[:, :, ::strides[0], ::strides[1], ::dilations[0], ::dilations[1]]
    height, width = windows.shape[2:4]
    grouped = windows.reshape(batches, groups, channels_per_group, height, width, kernel_h, kernel_w)
    kernels = weight.reshape(groups, outputs // groups, channels_per_group, kernel_h, kernel_w)
    result = np.einsum("ngchwij,gocij->ngohw", grouped, kernels, optimize=True)
    result = result.reshape(batches, outputs, height, width)
    if len(inputs) > 2 and inputs[2] is not None:
        result = result + inputs[2].reshape(1, outputs, 1, 1)
    if len(inputs) > 3 and inputs[3] is not None:
        result = result + inputs[3]
    return _activation(result, attributes.get("activation"))


def _conv_transpose(inputs, attributes):
    value, weight = inputs[:2]
    strides, dilations, pads, groups = _spatial_attributes(attributes)
    if value.ndim != 4 or weight.ndim != 4:
        raise ValueError("Transposed convolution requires NCHW input and IOHW weights")
    batches, channels, height, width = value.shape
    weight_channels, outputs_per_group, kernel_h, kernel_w = weight.shape
    if groups < 1 or channels != weight_channels or channels % groups:
        raise ValueError("Invalid transposed convolution channel layout")
    output_padding = tuple(attributes.get("output_padding", (0, 0)))
    if len(output_padding) != 2 or min(output_padding) < 0:
        raise ValueError("Invalid transposed convolution output padding")
    if "output_shape" in attributes:
        raise NotImplementedError("Explicit transposed-convolution output shape is unsupported")
    full_h = (height - 1) * strides[0] + (kernel_h - 1) * dilations[0] + 1 + output_padding[0]
    full_w = (width - 1) * strides[1] + (kernel_w - 1) * dilations[1] + 1 + output_padding[1]
    full = np.zeros((batches, outputs_per_group * groups, full_h, full_w), dtype=value.dtype)
    inputs_per_group = channels // groups
    for group in range(groups):
        start = group * inputs_per_group
        stop = start + inputs_per_group
        output_start = group * outputs_per_group
        output_stop = output_start + outputs_per_group
        for y in range(kernel_h):
            for x in range(kernel_w):
                products = np.einsum("nchw,co->nohw", value[:, start:stop], weight[start:stop, :, y, x], optimize=True)
                ys, xs = y * dilations[0], x * dilations[1]
                full[:, output_start:output_stop, ys:ys + height * strides[0]:strides[0],
                     xs:xs + width * strides[1]:strides[1]] += products
    cropped = full[:, :, max(0, pads[0]):full_h - max(0, pads[2]),
                   max(0, pads[1]):full_w - max(0, pads[3])]
    result = np.pad(cropped, ((0, 0), (0, 0), (max(0, -pads[0]), max(0, -pads[2])),
                             (max(0, -pads[1]), max(0, -pads[3]))))
    if len(inputs) > 2 and inputs[2] is not None:
        result = result + inputs[2].reshape(1, outputs_per_group * groups, 1, 1)
    return result


def execute(operator, inputs, attributes, output_count=1):
    allowed = {
        "Add": set(), "Sub": set(), "Mul": set(), "MatMul": set(),
        "Relu": set(), "Tanh": set(), "Sigmoid": set(), "Slice": set(),
        "Conv": {"auto_pad", "strides", "dilations", "pads", "group", "kernel_shape"},
        "FusedConv": {"auto_pad", "strides", "dilations", "pads", "group", "kernel_shape", "activation"},
        "ConvTranspose": {"auto_pad", "strides", "dilations", "pads", "group", "kernel_shape", "output_padding", "output_shape"},
        "Gemm": {"alpha", "beta", "transA", "transB"},
        "FusedGemm": {"alpha", "beta", "transA", "transB", "activation"},
        "Reshape": {"allowzero"}, "Transpose": {"perm"}, "Concat": {"axis"},
        "Squeeze": {"axes"}, "Unsqueeze": {"axes"}, "Split": {"axis", "split", "num_outputs"},
    }
    if operator not in allowed:
        raise NotImplementedError(f"Unsupported operator: {operator}")
    if set(attributes) - allowed[operator]:
        raise NotImplementedError(f"Unsupported attributes for {operator}: {sorted(set(attributes) - allowed[operator])}")
    if operator == "Add":
        return [inputs[0] + inputs[1]]
    if operator == "Sub":
        return [inputs[0] - inputs[1]]
    if operator == "Mul":
        return [inputs[0] * inputs[1]]
    if operator == "MatMul":
        return [np.matmul(inputs[0], inputs[1])]
    if operator in ("Relu", "Tanh", "Sigmoid"):
        return [_activation(inputs[0], operator)]
    if operator in ("Conv", "FusedConv"):
        return [_conv(inputs, attributes)]
    if operator == "ConvTranspose":
        return [_conv_transpose(inputs, attributes)]
    if operator in ("Gemm", "FusedGemm"):
        left = inputs[0].T if attributes.get("transA", 0) else inputs[0]
        right = inputs[1].T if attributes.get("transB", 0) else inputs[1]
        value = attributes.get("alpha", 1.0) * np.matmul(left, right)
        if len(inputs) > 2 and inputs[2] is not None:
            value = value + attributes.get("beta", 1.0) * inputs[2]
        return [_activation(value, attributes.get("activation"))]
    if operator == "Reshape":
        shape = [int(item) for item in inputs[1].reshape(-1)]
        if not attributes.get("allowzero", 0):
            shape = [inputs[0].shape[i] if dimension == 0 else dimension for i, dimension in enumerate(shape)]
        return [inputs[0].reshape(shape)]
    if operator == "Transpose":
        return [np.transpose(inputs[0], axes=attributes.get("perm"))]
    if operator == "Concat":
        return [np.concatenate(inputs, axis=int(attributes["axis"]))]
    if operator in ("Squeeze", "Unsqueeze"):
        axes = inputs[1].reshape(-1).tolist() if len(inputs) > 1 and inputs[1] is not None else attributes.get("axes")
        if operator == "Squeeze":
            return [np.squeeze(inputs[0], axis=None if axes is None else tuple(axes))]
        if axes is None:
            raise ValueError("Unsqueeze requires axes")
        return [np.expand_dims(inputs[0], axis=tuple(axes))]
    if operator == "Slice":
        starts, ends = inputs[1].reshape(-1), inputs[2].reshape(-1)
        axes = inputs[3].reshape(-1) if len(inputs) > 3 and inputs[3] is not None else range(len(starts))
        steps = inputs[4].reshape(-1) if len(inputs) > 4 and inputs[4] is not None else [1] * len(starts)
        slices = [slice(None)] * inputs[0].ndim
        for start, end, axis, step in zip(starts, ends, axes, steps, strict=True):
            if int(step) == 0:
                raise ValueError("Slice step cannot be zero")
            end_value = int(end)
            if step < 0 and end_value <= np.iinfo(np.int64).min + 1:
                end_value = None
            slices[int(axis)] = slice(int(start), end_value, int(step))
        return [inputs[0][tuple(slices)]]
    if operator == "Split":
        axis = int(attributes.get("axis", 0))
        sizes = inputs[1].reshape(-1).tolist() if len(inputs) > 1 and inputs[1] is not None else attributes.get("split")
        if sizes is None:
            if inputs[0].shape[axis] % output_count:
                raise ValueError("Unequal Split needs explicit split sizes")
            sizes = [inputs[0].shape[axis] // output_count] * output_count
        if len(sizes) != output_count or sum(sizes) != inputs[0].shape[axis]:
            raise ValueError("Split sizes do not match the output contract")
        return list(np.split(inputs[0], np.cumsum(sizes[:-1]), axis=axis))
    raise NotImplementedError(f"Unsupported operator: {operator}")


class GraphModel:
    def __init__(self, specification, weights):
        self.specification = specification
        if isinstance(weights, (str, Path)):
            with np.load(weights, allow_pickle=False) as archive:
                self.weights = {name: archive[name] for name in archive.files}
        else:
            self.weights = dict(weights)
        if "initializers" in specification:
            self.weights = {item["name"]: self.weights[item["name"] if item["name"] in self.weights
                           else item.get("weight_key", item["name"])] for item in specification["initializers"]}

    def run(self, feeds):
        values = dict(self.weights)
        expected = {item["name"] for item in self.specification["inputs"]}
        if set(feeds) != expected:
            raise ValueError(f"Expected inputs {sorted(expected)}, received {sorted(feeds)}")
        for item in self.specification["inputs"]:
            value = np.asarray(feeds[item["name"]])
            shape = item["shape"]
            if value.ndim != len(shape) or any(isinstance(size, int) and size >= 0 and actual != size
                                             for actual, size in zip(value.shape, shape, strict=True)):
                raise ValueError(f"Input shape mismatch for {item['name']}: {value.shape} versus {shape}")
            if "dtype" in item and value.dtype != np.dtype(item["dtype"]):
                raise ValueError(f"Input dtype mismatch for {item['name']}")
            if not np.isfinite(value).all():
                raise ValueError(f"Nonfinite model input: {item['name']}")
            values[item["name"]] = value
        pending = list(self.specification["nodes"])
        while pending:
            remaining = []
            for node in pending:
                if not all(not name or name in values for name in node["inputs"]):
                    remaining.append(node)
                    continue
                if node.get("domain", "") not in ("", "ai.onnx", "com.microsoft"):
                    raise NotImplementedError(f"Unsupported operator domain: {node['domain']}")
                inputs = [values[name] if name else None for name in node["inputs"]]
                try:
                    result = execute(node["op_type"], inputs, node["attributes"], len(node["outputs"]))
                except Exception as error:
                    raise RuntimeError(f"Node {node['name']} ({node['op_type']}): {error}") from error
                if len(result) != len(node["outputs"]):
                    raise ValueError(f"Output count mismatch for {node['name']}")
                values.update(zip(node["outputs"], result, strict=True))
            if len(remaining) == len(pending):
                raise ValueError("Unresolved graph dependencies or graph cycle")
            pending = remaining
        return {item["name"]: values[item["name"]] for item in self.specification["outputs"]}

    __call__ = run
