import unittest

import numpy as np

from nira_audio import (
    NiraAudioPipeline, DF_BINS, DF_ORDER, FRAME_SIZE, GAIN_THRESHOLD, HOP_SIZE,
    LOG_EPSILON, PCM_SCALE, Postprocessor, Preprocessor, SPECTRUM_BINS, vorbis_window,
)
from nira_reference import GraphModel


def current_tap():
    coefficients = np.zeros((1, DF_ORDER, 1, DF_BINS, 2), dtype=np.float32)
    coefficients[0, -1, 0, :, 0] = 1
    return coefficients


def unity_graph():
    inputs = [{"name": "feat_erb", "shape": [1, 1, 1, 481], "dtype": "float32"},
              {"name": "feat_spec", "shape": [1, 1, 1, 150, 2], "dtype": "float32"}]
    inputs += [{"name": f"state{i}", "shape": [1, 2], "dtype": "float32"} for i in range(5)]
    nodes = [{"name": f"advance{i}", "op_type": "Add", "inputs": [f"state{i}", "one"],
              "outputs": [f"next{i}"], "attributes": {}} for i in range(5)]
    specification = {"inputs": inputs,
                     "outputs": [{"name": name} for name in ["gains", "coefficients",
                                                             *[f"next{i}" for i in range(5)]]],
                     "nodes": nodes}
    return GraphModel(specification, {"one": np.ones((1, 2), dtype=np.float32),
                                      "gains": np.ones((1, 1, 1, 481), dtype=np.float32),
                                      "coefficients": current_tap()})


class AudioTests(unittest.TestCase):
    def test_silence_features_are_finite_and_have_graph_shapes(self):
        pre = Preprocessor()
        spectrum, features, gain = pre.process(np.zeros(HOP_SIZE, dtype=np.float32))
        self.assertEqual(spectrum.shape, (SPECTRUM_BINS,))
        self.assertEqual(features["feat_erb"].shape, (1, 1, 1, 481))
        self.assertEqual(features["feat_spec"].shape, (1, 1, 1, 150, 2))
        self.assertEqual(gain, 1)
        np.testing.assert_array_equal(spectrum, 0)
        np.testing.assert_allclose(features["feat_erb"], np.float32(10 * np.log(LOG_EPSILON)))
        for value in features.values():
            self.assertEqual(value.dtype, np.float32)
            self.assertTrue(np.isfinite(value).all())

    def test_pcm_scaling_window_fft_and_feature_values(self):
        hop = np.zeros(HOP_SIZE, dtype=np.float32)
        hop[0] = np.float32(0.125)
        spectrum, features, gain = Preprocessor().process(hop)
        expected = np.float32(4096) * (-1.0) ** np.arange(SPECTRUM_BINS)
        np.testing.assert_allclose(spectrum.real, expected, atol=0.001, rtol=1e-7)
        np.testing.assert_allclose(spectrum.imag, 0, atol=0.001)
        expected_log = np.float32(10 * np.log(float(np.float32(4096 * gain)) ** 2 + LOG_EPSILON))
        np.testing.assert_allclose(features["feat_erb"], expected_log, atol=2e-5)
        np.testing.assert_allclose(features["feat_spec"].reshape(150, 2)[:, 0],
                                   expected[:150] * gain, atol=0.001, rtol=1e-7)
        np.testing.assert_allclose(features["feat_spec"].reshape(150, 2)[:, 1], 0, atol=1e-7)
        n = np.arange(FRAME_SIZE, dtype=np.float64)
        expected_window = np.sin(np.pi / 2 * np.sin(np.pi * n / FRAME_SIZE) ** 2).astype(np.float32)
        np.testing.assert_allclose(vorbis_window(), expected_window, atol=1e-7, rtol=0)
        np.testing.assert_allclose(expected_window[:HOP_SIZE] ** 2 + expected_window[HOP_SIZE:] ** 2,
                                   1, atol=2e-7, rtol=0)

    def test_energy_queue_acceptance_eviction_and_reset(self):
        pre = Preprocessor()
        tiny = np.full(HOP_SIZE, np.float32(1 / 32768), dtype=np.float32)
        for _ in range(3):
            self.assertEqual(pre.process(tiny)[2], 1)
        self.assertEqual(len(pre.scaler.values), 1)
        loud = np.full(HOP_SIZE, np.float32(2000 / 32768), dtype=np.float32)
        pre.reset()
        self.assertAlmostEqual(float(pre.process(loud)[2]), float(1 / np.sqrt(0.75)), places=6)
        for _ in range(202):
            pre.process(loud)
        self.assertEqual(len(pre.scaler.values), 200)
        self.assertEqual(pre.scaler.total, 200)
        self.assertEqual(pre.process(loud)[2], 1)
        pre.reset()
        self.assertEqual(pre.process(np.zeros(HOP_SIZE, dtype=np.float32))[2], 1)

    def test_identity_overlap_add_has_one_hop_delay_and_no_scaler_gain(self):
        rng = np.random.default_rng(18)
        signal = rng.uniform(-0.25, 0.25, HOP_SIZE * 6).astype(np.float32)
        pre, post = Preprocessor(), Postprocessor()
        outputs = []
        gains = []
        for hop in [*signal.reshape(-1, HOP_SIZE), np.zeros(HOP_SIZE, dtype=np.float32)]:
            spectrum, _, gain = pre.process(hop)
            gains.append(gain)
            outputs.append(post.process(spectrum, np.ones(481, np.float32), current_tap()))
        self.assertTrue(any(abs(float(gain) - 1) > 0.1 for gain in gains))
        np.testing.assert_allclose(outputs[0], 0, atol=1e-7)
        np.testing.assert_allclose(np.concatenate(outputs[1:]), signal, atol=1e-7, rtol=2e-6)

    def test_all_five_taps_use_past_masked_spectra_and_real_imaginary_order(self):
        for tap in range(DF_ORDER):
            post = Postprocessor()
            coefficients = np.zeros((1, DF_ORDER, 1, DF_BINS, 2), dtype=np.float32)
            coefficients[0, tap, 0, :, :] = [3, 4]
            masked_frames = []
            for frame in range(7):
                spectrum = np.full(481, np.complex64((frame + 1) * (1 + 2j)), dtype=np.complex64)
                mask = np.full(481, (frame + 1) / 10, dtype=np.float32)
                masked_frames.append(spectrum[0] * mask[0])
                output = post.filter_spectrum(spectrum, mask, coefficients)
                source = frame - 4 + tap
                expected = 0 if source < 0 else masked_frames[source] * (3 + 4j)
                np.testing.assert_allclose(output[:150], expected, rtol=2e-6, atol=2e-6)
                np.testing.assert_allclose(output[150:], masked_frames[-1], rtol=1e-6)

    def test_strength_interpolates_gain_and_df_and_preserves_caller_mask(self):
        post = Postprocessor()
        coefficients = current_tap()
        coefficients[0, -1, 0, :, 0] = 2
        gains = np.full(481, 0.2, dtype=np.float32)
        output = post.filter_spectrum(np.ones(481, np.complex64), gains, coefficients, strength=25)
        np.testing.assert_allclose(output[:150], 1, atol=2e-7)
        np.testing.assert_allclose(output[150:], 0.8, atol=2e-7)
        np.testing.assert_allclose(post.history[-1], 0.8, atol=2e-7)
        np.testing.assert_array_equal(gains, np.full(481, 0.2, dtype=np.float32))
        post.reset()
        zero = post.filter_spectrum(np.ones(481, np.complex64), np.zeros(481, np.float32),
                                    coefficients, strength=0)
        np.testing.assert_array_equal(zero, 1)
        post.reset()
        edge = post.filter_spectrum(np.ones(481, np.complex64), np.zeros(481, np.float32),
                                    current_tap(), strength=GAIN_THRESHOLD)
        np.testing.assert_array_equal(edge, 0)

    def test_changing_mask_retains_previous_synthesis_tail(self):
        pre, post = Preprocessor(), Postprocessor()
        hop = np.full(HOP_SIZE, 0.1, dtype=np.float32)
        spectrum, _, _ = pre.process(hop)
        post.process(spectrum, np.full(481, 0.25, np.float32), current_tap())
        spectrum, _, _ = pre.process(np.zeros_like(hop))
        actual = post.process(spectrum, np.full(481, 0.75, np.float32), current_tap())
        window = vorbis_window()
        expected = hop * (0.25 * window[HOP_SIZE:] ** 2 + 0.75 * window[:HOP_SIZE] ** 2)
        np.testing.assert_allclose(actual, expected, rtol=2e-6, atol=1e-7)

    def test_normalized_boundary_preserves_native_clipping(self):
        pre, post = Preprocessor(), Postprocessor()
        hop = np.tile(np.array([2, -2], dtype=np.float32), HOP_SIZE // 2)
        for _ in range(2):
            spectrum, _, _ = pre.process(hop)
            output = post.process(spectrum, np.ones(481, np.float32), current_tap())
        expected = np.tile(np.array([32767 / 32768, -1], np.float32), HOP_SIZE // 2)
        np.testing.assert_allclose(output, expected, atol=3e-7, rtol=0)
        post.reset()
        for _ in range(2):
            output = post.process(spectrum, np.full(481, 4, np.float32), current_tap())
        self.assertTrue(np.isfinite(output).all())
        self.assertLessEqual(float(np.max(np.abs(output))), 1)
        self.assertTrue(np.any(output == 1) and np.any(output == -1))

    def test_bypass_freezes_df_history_but_advances_synthesis(self):
        post = Postprocessor()
        spectrum = np.full(481, 1 + 2j, dtype=np.complex64)
        post.filter_spectrum(spectrum, np.ones(481, np.float32), current_tap())
        history = post.history.copy()
        output = post.process(spectrum, bypass=True)
        self.assertTrue(np.isfinite(output).all())
        np.testing.assert_array_equal(post.history, history)
        self.assertTrue(np.any(post.tail != 0))

    def test_invalid_inputs_do_not_poison_reusable_dsp(self):
        pre, post = Preprocessor(), Postprocessor()
        for invalid in [np.zeros(479), np.full(480, np.nan), np.full(480, np.inf)]:
            with self.assertRaises(ValueError):
                pre.process(invalid)
        self.assertEqual(len(pre.scaler.values), 1)
        np.testing.assert_array_equal(pre.previous_hop, 0)
        for gains, coeff, strength in [(np.full(481, np.nan), current_tap(), 100),
                                       (np.ones(481), np.zeros(1499), 100),
                                       (np.ones(481), current_tap(), np.nan)]:
            with self.assertRaises(ValueError):
                post.process(np.ones(481, np.complex64), gains, coeff, strength)
        np.testing.assert_array_equal(post.history, 0)
        np.testing.assert_array_equal(post.tail, 0)
        signal = np.full(HOP_SIZE, 0.125, dtype=np.float32)
        spectrum, _, _ = pre.process(signal)
        self.assertTrue(np.isfinite(post.process(spectrum, np.ones(481), current_tap())).all())

    def test_graph_wrapper_reset_is_deterministic_and_recycles_states(self):
        pipeline = NiraAudioPipeline(unity_graph())
        signal = np.random.default_rng(9).uniform(-0.2, 0.2, (5, HOP_SIZE)).astype(np.float32)
        first = np.concatenate([pipeline.process(hop) for hop in signal])
        for state in pipeline.states.values():
            np.testing.assert_array_equal(state, 5)
        pipeline.reset()
        second = np.concatenate([pipeline.process(hop) for hop in signal])
        np.testing.assert_array_equal(first, second)
        np.testing.assert_allclose(second[HOP_SIZE:], signal[:-1].reshape(-1), atol=1e-7, rtol=2e-6)

    def test_inference_or_nonfinite_output_failure_resets_entire_pipeline(self):
        for failure in ["exception", "mask", "state"]:
            pipeline = NiraAudioPipeline(unity_graph())
            hop = np.full(HOP_SIZE, 0.2, dtype=np.float32)
            pipeline.process(hop)
            original_run = pipeline.model.run

            def broken_run(feeds):
                if failure == "exception":
                    raise RuntimeError("Injected inference failure")
                output = original_run(feeds)
                name = "gains" if failure == "mask" else "next3"
                output[name] = output[name].copy()
                output[name].flat[0] = np.nan
                return output

            pipeline.model.run = broken_run
            with self.assertRaises((ValueError, RuntimeError)):
                pipeline.process(hop)
            np.testing.assert_array_equal(pipeline.preprocessor.previous_hop, 0)
            np.testing.assert_array_equal(pipeline.postprocessor.history, 0)
            np.testing.assert_array_equal(pipeline.postprocessor.tail, 0)
            for state in pipeline.states.values():
                np.testing.assert_array_equal(state, 0)
            pipeline.model.run = original_run
            np.testing.assert_array_equal(pipeline.process(hop), NiraAudioPipeline(unity_graph()).process(hop))

    def test_public_strength_fraction_maps_once_to_native_percentage(self):
        hop = np.full(HOP_SIZE, 0.1, dtype=np.float32)
        outputs = {}
        for amount in [0, 0.85, 1]:
            model = unity_graph()
            model.weights["gains"].fill(0.2)
            pipeline = NiraAudioPipeline(model)
            pre, post = Preprocessor(), Postprocessor()
            for _ in range(3):
                actual = pipeline.process(hop, strength=amount)
                spectrum, _, _ = pre.process(hop)
                expected = post.process(spectrum, np.full(481, 0.2, np.float32), current_tap(),
                                        strength=np.float32(amount) * np.float32(100))
                np.testing.assert_array_equal(actual, expected)
            self.assertEqual(actual.shape, (HOP_SIZE,))
            self.assertEqual(actual.dtype, np.float32)
            outputs[amount] = actual
        np.testing.assert_allclose(outputs[0], hop, atol=1e-7)
        np.testing.assert_allclose(outputs[0.85], 0.32 * hop, atol=1e-7)
        np.testing.assert_allclose(outputs[1], 0.2 * hop, atol=1e-7)
        for invalid in [-0.01, 1.01, 85, np.nan, np.inf]:
            with self.assertRaises(ValueError):
                pipeline.process(hop, strength=invalid)


if __name__ == "__main__":
    unittest.main()
