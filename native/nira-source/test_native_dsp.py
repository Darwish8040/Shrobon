"""Host C++17/Python DSP comparisons; these do not establish ARM64 sample equivalence."""

import os
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import unittest

import numpy as np

from nira_audio import DF_BINS, DF_ORDER, HOP_SIZE, Postprocessor, Preprocessor


HERE = Path(__file__).resolve().parent
RESULT = np.dtype([("analyzed", "<u4"), ("synthesized", "<u4"), ("allocations", "<u4"),
                   ("erb", "<f4", 481), ("spec", "<f4", 300), ("audio", "<f4", 480)])


def current_tap():
    coefficients = np.zeros((DF_ORDER, DF_BINS, 2), dtype=np.float32)
    coefficients[-1, :, 0] = 1
    return coefficients


def record(hop, gains=None, coefficients=None, strength=100, flags=0):
    return {"hop": np.asarray(hop, dtype=np.float32), "strength": strength, "flags": flags,
            "gains": np.ones(481, dtype=np.float32) if gains is None else np.asarray(gains, dtype=np.float32),
            "coefficients": current_tap() if coefficients is None else np.asarray(coefficients, dtype=np.float32)}


class NativeDspTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temporary = tempfile.TemporaryDirectory(prefix="nira-dsp-host-")
        cls.directory = Path(cls.temporary.name).resolve()

        def cleanup():
            if not cls.directory.resolve().is_relative_to(Path(tempfile.gettempdir()).resolve()):
                raise RuntimeError("Host build directory left the temporary root")
            cls.temporary.cleanup()

        cls.addClassCleanup(cleanup)
        cls.executable = cls.directory / ("nira_dsp_harness.exe" if os.name == "nt" else "nira_dsp_harness")
        source = HERE / "nira_dsp_harness.cpp"
        if os.name == "nt":
            cmake = os.environ.get("CMAKE_EXECUTABLE") or shutil.which("cmake")
            if not cmake or not Path(cmake).is_file():
                raise RuntimeError("CMake/VS 2022 host toolchain unavailable")
            cmake_source = "\n".join([
                "cmake_minimum_required(VERSION 3.22)",
                "project(nira_dsp_host LANGUAGES CXX)",
                "set(CMAKE_CXX_STANDARD 17)",
                "set(CMAKE_CXX_STANDARD_REQUIRED ON)",
                f'add_executable(nira_dsp_harness "{source.as_posix()}")',
                "target_compile_options(nira_dsp_harness PRIVATE /W4 /WX /fp:strict)",
            ])
            (cls.directory / "CMakeLists.txt").write_text(cmake_source, encoding="utf-8")
            cls.run_build([cmake, "-S", str(cls.directory), "-B", str(cls.directory / "build"),
                           "-G", "Visual Studio 17 2022", "-A", "x64"])
            cls.run_build([cmake, "--build", str(cls.directory / "build"), "--config", "Release", "-j", "2"])
            cls.executable = cls.directory / "build/Release/nira_dsp_harness.exe"
        else:
            compiler = os.environ.get("CXX") or shutil.which("clang++") or shutil.which("g++")
            if compiler is None:
                raise RuntimeError("A host C++17 compiler is required")
            cls.run_build([compiler, "-std=c++17", "-O2", "-Wall", "-Wextra", "-Werror",
                           "-ffp-contract=off", str(source), "-o", str(cls.executable)])

    @classmethod
    def run_build(cls, command):
        result = subprocess.run(command, capture_output=True, text=True, timeout=60, check=False)
        if result.returncode:
            raise RuntimeError("Host DSP build failed:\n" + (result.stdout + result.stderr)[-12000:])

    def native(self, records):
        chunks = [struct.pack("<I", len(records))]
        for item in records:
            chunks.append(struct.pack("<If", item["flags"], item["strength"]))
            for name, size in [("hop", 480), ("gains", 481), ("coefficients", 1500)]:
                value = np.asarray(item[name], dtype="<f4")
                self.assertEqual(value.size, size)
                chunks.append(value.tobytes())
        result = subprocess.run([str(self.executable)], input=b"".join(chunks), capture_output=True,
                                timeout=60, check=False)
        self.assertEqual(result.returncode, 0, result.stderr.decode(errors="replace"))
        self.assertEqual(len(result.stdout), RESULT.itemsize * len(records))
        output = np.frombuffer(result.stdout, dtype=RESULT).copy()
        np.testing.assert_array_equal(output["allocations"], 0)
        for name in ["erb", "spec", "audio"]:
            self.assertTrue(np.isfinite(output[name]).all())
        return output

    def compare_reference(self, records, native=None):
        actual = self.native(records) if native is None else native
        pre, post = Preprocessor(), Postprocessor()
        for item, result in zip(records, actual, strict=True):
            if item["flags"] & 1:
                pre.reset()
                post.reset()
            self.assertEqual(result["analyzed"], 1)
            self.assertEqual(result["synthesized"], 1)
            spectrum, features, _ = pre.process(item["hop"])
            expected = post.process(spectrum, item["gains"], item["coefficients"], item["strength"])
            np.testing.assert_allclose(result["erb"], features["feat_erb"].reshape(-1), atol=0.002, rtol=2e-6)
            np.testing.assert_allclose(result["spec"], features["feat_spec"].reshape(-1), atol=0.02, rtol=2e-5)
            np.testing.assert_allclose(result["audio"], expected, atol=3e-7, rtol=3e-5)
        return actual

    def test_zero_and_known_windowed_impulse_features(self):
        impulse = np.zeros(HOP_SIZE, dtype=np.float32)
        impulse[0] = 0.125
        records = [record(np.zeros(HOP_SIZE, np.float32)), record(impulse, flags=1)]
        output = self.compare_reference(records)
        self.assertTrue(np.all(output[0]["spec"] == 0))
        energy = np.float32(np.float32(4096.0 ** 2 / 4000000.0) / np.float32(960))
        gain = np.float32(1 / np.sqrt(np.float32((np.float32(1) + energy) / np.float32(2))))
        expected = (np.float32(4096) * gain) * (-1.0) ** np.arange(150)
        np.testing.assert_allclose(output[1]["spec"].reshape(150, 2)[:, 0], expected, atol=0.002)
        np.testing.assert_allclose(output[1]["spec"].reshape(150, 2)[:, 1], 0, atol=1e-6)

    def test_identity_normalized_boundary_one_hop_delay_and_reset(self):
        signal = np.random.default_rng(31).uniform(-0.3, 0.3, (12, HOP_SIZE)).astype(np.float32)
        segment = [record(hop) for hop in signal] + [record(np.zeros(HOP_SIZE, np.float32))]
        segment[0]["flags"] = 1
        output = self.compare_reference(segment + segment)
        np.testing.assert_array_equal(output[:len(segment)], output[len(segment):])
        np.testing.assert_allclose(output[0]["audio"], 0, atol=1e-7)
        np.testing.assert_allclose(output[1:len(segment)]["audio"].reshape(-1), signal.reshape(-1),
                                   atol=1e-7, rtol=3e-6)

    def test_synthetic_complex_df_strength_zero_85_100(self):
        rng = np.random.default_rng(941)
        signal = rng.uniform(-0.15, 0.15, (10, HOP_SIZE)).astype(np.float32)
        coefficients = rng.normal(0, 0.06, (10, DF_ORDER, DF_BINS, 2)).astype(np.float32)
        coefficients[:, -1, :, 0] += np.float32(0.6)
        gains = rng.uniform(0.05, 1, (10, 481)).astype(np.float32)
        for strength in [0, 85, 100]:
            with self.subTest(strength=strength):
                records = [record(hop, mask, coeff, strength) for hop, mask, coeff
                           in zip(signal, gains, coefficients, strict=True)]
                self.compare_reference(records)

    def test_all_taps_use_changing_masked_history(self):
        rng = np.random.default_rng(15)
        signal = rng.normal(0, 0.04, (8, HOP_SIZE)).astype(np.float32)
        for tap in range(DF_ORDER):
            coefficients = np.zeros((DF_ORDER, DF_BINS, 2), dtype=np.float32)
            coefficients[tap, :, :] = [0.7, 0.2]
            records = [record(hop, np.full(481, (i + 1) / 10, np.float32), coefficients)
                       for i, hop in enumerate(signal)]
            with self.subTest(tap=tap):
                self.compare_reference(records)

    def test_energy_queue_refresh_eviction_and_no_frame_allocations(self):
        rng = np.random.default_rng(82)
        signal = rng.normal(0, 0.05, (225, HOP_SIZE)).astype(np.float32)
        signal[0].fill(0)
        signal[1].fill(np.float32(1 / 32768))
        signal[2:] *= np.linspace(0.1, 2, 223, dtype=np.float32)[:, None]
        self.compare_reference([record(hop) for hop in signal])

    def test_pcm_clipping_and_percentage_threshold(self):
        hop = np.random.default_rng(90).uniform(-1.5, 1.5, HOP_SIZE).astype(np.float32)
        threshold = np.array([0x42C7FFFF], np.uint32).view(np.float32)[0]
        strengths = [0, 85, np.nextafter(threshold, np.float32(0)), threshold, 100]
        records = [record(hop, np.full(481, 0.2, np.float32), strength=amount, flags=int(index == 0))
                   for amount in strengths for index in range(2)]
        records += [record(hop, np.full(481, 4, np.float32), flags=int(index == 0)) for index in range(2)]
        output = self.compare_reference(records)
        self.assertLessEqual(float(np.max(np.abs(output["audio"]))), 1)
        self.assertTrue(np.any(output[-1]["audio"] == 1) and np.any(output[-1]["audio"] == -1))

    def test_nonfinite_and_overflow_failures_zero_output_and_reset(self):
        hop = np.random.default_rng(4).normal(0, 0.04, HOP_SIZE).astype(np.float32)
        good = record(hop)
        bad_hop = hop.copy()
        bad_hop[18] = np.nan
        bad_gains = np.ones(481, np.float32)
        bad_gains[2] = np.inf
        bad_coefficients = current_tap()
        bad_coefficients[0, 1, 1] = np.nan
        bad = [record(bad_hop), record(hop, bad_gains), record(hop, coefficients=bad_coefficients),
               record(hop, strength=np.inf),
               record(hop, gains=np.full(481, np.finfo(np.float32).max, np.float32))]
        baseline = self.native([good])[0]
        for invalid in bad:
            output = self.native([good, invalid, good])
            self.assertEqual(output[1]["synthesized"], 0)
            np.testing.assert_array_equal(output[1]["audio"], 0)
            for name in ["erb", "spec", "audio"]:
                np.testing.assert_array_equal(output[2][name], baseline[name])

    def test_missing_analysis_nulls_and_double_analysis_fail_closed(self):
        hop = np.full(HOP_SIZE, 0.1, np.float32)
        good = record(hop)
        baseline = self.native([good])[0]
        for flags in [2, 4, 8, 16, 32, 64, 128, 256]:
            with self.subTest(flags=flags):
                output = self.native([good, record(hop, flags=flags), good])
                self.assertEqual(output[1]["synthesized"], 0)
                np.testing.assert_array_equal(output[1]["audio"], 0)
                for name in ["erb", "spec", "audio"]:
                    np.testing.assert_array_equal(output[2][name], baseline[name])


if __name__ == "__main__":
    unittest.main()
