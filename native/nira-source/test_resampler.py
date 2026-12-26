import os
import subprocess
import tempfile
import unittest
from pathlib import Path

import numpy as np


class NativeResamplerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        configured = os.environ.get("NIRA_RESAMPLER_PROBE")
        if not configured or not Path(configured).is_file():
            raise unittest.SkipTest("Set NIRA_RESAMPLER_PROBE to the built native probe")
        cls.executable = Path(configured).resolve()

    def convert(self, values, mode):
        with tempfile.TemporaryDirectory(prefix="nira-resampler-") as temporary:
            source, output = Path(temporary) / "input.f32", Path(temporary) / "output.f32"
            np.asarray(values, dtype="<f4").tofile(source)
            subprocess.run([str(self.executable), str(source), str(output), mode], check=True,
                           capture_output=True)
            return np.fromfile(output, dtype="<f4")

    def test_zero_is_preserved_in_both_directions(self):
        for mode, count, produced in (("down", 48000, 32000), ("up", 32000, 48000)):
            result = self.convert(np.zeros(count), mode)
            self.assertEqual(result.size, produced)
            self.assertTrue(np.array_equal(result, np.zeros(produced)))

    def test_passband_gain_and_frequency_are_preserved(self):
        for mode, rate, output_rate in (("down", 48000, 32000), ("up", 32000, 48000)):
            time = np.arange(rate * 2) / rate
            result = self.convert(0.1 * np.sin(2 * np.pi * 1000 * time), mode)[output_rate // 10:]
            self.assertTrue(np.isfinite(result).all())
            self.assertAlmostEqual(float(np.sqrt(np.mean(result ** 2))), 0.1 / np.sqrt(2), delta=0.001)
            spectrum = np.abs(np.fft.rfft(result))
            frequency = int(np.argmax(spectrum)) * output_rate / result.size
            self.assertAlmostEqual(frequency, 1000, delta=1)

    def test_downsampling_rejects_aliasing_above_nyquist(self):
        time = np.arange(48000) / 48000
        result = self.convert(0.1 * np.sin(2 * np.pi * 20000 * time), "down")[3200:]
        self.assertLess(float(np.sqrt(np.mean(result ** 2))), 0.0001)

    def test_reset_removes_old_history(self):
        generator = np.random.default_rng(20261016)
        for mode, count, output_count in (("down-reset", 48000, 32000), ("up-reset", 32000, 48000)):
            first = generator.uniform(-0.1, 0.1, count).astype(np.float32)
            result = self.convert(np.concatenate((first, first)), mode)
            np.testing.assert_array_equal(result[:output_count], result[output_count:])


if __name__ == "__main__":
    unittest.main()
