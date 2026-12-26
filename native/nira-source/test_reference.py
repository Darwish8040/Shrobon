import unittest

import numpy as np

from nira_reference import GraphModel, execute


class ReferenceTests(unittest.TestCase):
    def test_transposed_convolution_preserves_negative_padding_extension(self):
        value = np.array([[[[1, 2]]]], dtype=np.float32)
        weight = np.array([[[[3, 4, 5]]]], dtype=np.float32)
        output = execute("ConvTranspose", [value, weight], {
            "strides": [1, 2], "pads": [0, 0, 0, -1],
        })[0]
        np.testing.assert_array_equal(output, [[[[3, 4, 11, 8, 10, 0]]]])

    def test_negative_padding_extension_receives_bias(self):
        value = np.array([[[[1, 2]]]], dtype=np.float32)
        weight = np.array([[[[3, 4, 5]]]], dtype=np.float32)
        output = execute("ConvTranspose", [value, weight, np.array([7], dtype=np.float32)], {
            "strides": [1, 2], "pads": [0, 0, 0, -1],
        })[0]
        np.testing.assert_array_equal(output, [[[[10, 11, 18, 15, 17, 7]]]])

    def test_depthwise_convolution_keeps_channel_groups_separate(self):
        value = np.array([[[[1, 2, 3]], [[4, 5, 6]]]], dtype=np.float32)
        weight = np.array([[[[1, 2]]], [[[3, 4]]]], dtype=np.float32)
        output = execute("Conv", [value, weight], {"group": 2})[0]
        np.testing.assert_array_equal(output, [[[[5, 8]], [[32, 39]]]])

    def test_dilated_convolution_uses_spaced_kernel_samples(self):
        value = np.array([[[[1, 2, 3, 4, 5]]]], dtype=np.float32)
        weight = np.array([[[[2, 3]]]], dtype=np.float32)
        output = execute("Conv", [value, weight], {"dilations": [1, 2]})[0]
        np.testing.assert_array_equal(output, [[[[11, 16, 21]]]])

    def test_fused_gemm_retains_bias_and_activation(self):
        left = np.array([[1, -1]], dtype=np.float32)
        right = np.array([[1, 2], [1, 1]], dtype=np.float32)
        bias = np.array([0, 1], dtype=np.float32)
        output = execute("FusedGemm", [left, right, bias], {"activation": "Sigmoid"})[0]
        np.testing.assert_allclose(output, [[0.5, 0.8807970779778823]], rtol=1e-6)

    def test_recurrent_graph_runs_without_serialized_model_or_runtime(self):
        specification = {
            "inputs": [{"name": "state", "shape": [1, 1], "dtype": "float32"}],
            "outputs": [{"name": "next_state"}],
            "nodes": [
                {"name": "activation", "op_type": "Tanh", "inputs": ["sum"],
                 "outputs": ["next_state"], "attributes": {}},
                {"name": "accumulation", "op_type": "Add", "inputs": ["state", "bias"],
                 "outputs": ["sum"], "attributes": {}},
            ],
        }
        model = GraphModel(specification, {"bias": np.array([[0.5]], dtype=np.float32)})
        state = np.zeros((1, 1), dtype=np.float32)
        first = model({"state": state})["next_state"]
        second = model({"state": first})["next_state"]
        np.testing.assert_allclose(first, [[0.46211715726000974]], rtol=1e-6)
        np.testing.assert_allclose(second, [[0.7452197423298184]], rtol=1e-6)

    def test_unknown_operators_and_invalid_inputs_fail_explicitly(self):
        with self.assertRaises(NotImplementedError):
            execute("UnknownCustomOperator", [], {})
        specification = {"inputs": [{"name": "x", "shape": [1], "dtype": "float32"}],
                         "outputs": [{"name": "x"}], "nodes": []}
        model = GraphModel(specification, {})
        with self.assertRaises(ValueError):
            model({"x": np.array([np.nan], dtype=np.float32)})
        with self.assertRaises(ValueError):
            model({"x": np.zeros((2,), dtype=np.float32)})


if __name__ == "__main__":
    unittest.main()
