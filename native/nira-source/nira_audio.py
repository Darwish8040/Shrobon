"""Inspectable NumPy reconstruction of Nira's controlled 32 kHz DSP branch.

Process normalized mono float hops of 480 samples; the analysis frame is 960
samples with 480 leading zeros after reset. SDK input conversion is x * 32768
(ARM64 1.26.0: 0x4ab588..0x4ab5f0), with PCM clipping before preprocessing
(0x4acd70..0x4acddc). Output conversion divides by 32768 and clips to [-1, 1]
(0x4ab63c..0x4ab6fc). No integer quantization is introduced.

DfPreprocessor::process 0x4c1ed4 / computeRescaledCoeff 0x4c15b8 use an
accepted-energy queue seeded with 1, maximum 200 entries, trainVolume 2000,
threshold float32(2.5e-5), and a sum refreshed every 100 pushes, seed included
(RescaledCoeffBuffer::push/getMean 0x4c0f14/0x4c126c). Vorbis window generation
0x4c7714 is sin(pi/2 * sin(pi*n/960)**2), without a half-sample offset.
Unnormalized RFFT 0x4c3b74 produces X. calcFeatures 0x4c16a8 scales a copy by
a=1/sqrt(mean accepted energy); 0x4c18c4..0x4c18e8 computes 10*natural_log
of squared float32 hypot plus double(float32(1e-9)). feat_erb is [1,1,1,481];
feat_spec is [1,1,1,150,2], real then imaginary. The graph owns normalization
and ERB projection; raw X, rather than a*X, goes to postprocessing.

DfPostprocessor::process/applyDfOperation 0x4c7d48/0x4c830c interpolate gains
below float32 bits 0x42c7ffff, then store four gain-masked spectra. Coefficients
are [tap,150,real/imag], oldest to current, ordinary complex multiplication:
D[t,k]=sum(C[t,j,k]*B[t-4+j,k], j=0..4). Higher bins retain B. Both gain
interpolation and final B/D blending use strength/100, without a strength
clamp. Bypass freezes DF history. Inverse 0x4c5428 explicitly scales by 1/960
after raw inverse 0x4c5568; synthesis window 0x4c8170..0x4c8198 and caller OLA
0x4ad198..0x4ad214 produce 480 samples per hop. Caller gain arrays are copied.

Only the controlled audio branch is implemented; secondary full-strength
statistics, SDK calcDelay output padding, and resampling are omitted. This
reference has one hop of analysis/OLA delay and four additional past DF taps,
not future lookahead. NumPy FFT/libm rounding is not ARM64 sample equivalence.
NiraAudioPipeline accepts the existing nira_reference.GraphModel interface;
process(hop, strength=1.0) takes normalized float32[480] at 32 kHz and returns
normalized float32[480]. Its public strength range [0,1] maps to native percent
once; Postprocessor retains the native percentage interface. reset() clears
analysis, DF, OLA, and recurrent states, including on inference/output failure.
"""

from collections import deque

import numpy as np


SAMPLE_RATE = 32000
HOP_SIZE = 480
FRAME_SIZE = 960
SPECTRUM_BINS = 481
DF_BINS = 150
DF_ORDER = 5
PCM_SCALE = np.float32(32768)
GAIN_THRESHOLD = np.array([0x42C7FFFF], dtype=np.uint32).view(np.float32)[0]
LOG_EPSILON = float(np.float32(1e-9))


def vorbis_window():
    index = np.arange(FRAME_SIZE, dtype=np.float64)
    return np.sin((np.pi / 2) * np.sin(index * (np.pi / FRAME_SIZE)) ** 2).astype(np.float32)


def _finite_array(value, dtype, shape, name):
    array = np.asarray(value, dtype=dtype)
    if array.shape != shape or not np.isfinite(array).all():
        raise ValueError(f"{name} must contain finite values with shape {shape}")
    return array


def _complex_product(left, right):
    result = np.empty(np.broadcast_shapes(left.shape, right.shape), dtype=np.complex64)
    result.real = np.float32(np.float32(left.real * right.real) - np.float32(left.imag * right.imag))
    result.imag = np.float32(np.float32(left.real * right.imag) + np.float32(left.imag * right.real))
    return result


class _EnergyScaler:
    def __init__(self):
        self.values = deque()
        self.total = np.float32(0)
        self.counter = 0
        self.push(np.float32(1))

    def push(self, value):
        if self.counter == 0:
            self.total = np.float32(0)
            for energy in self.values:
                self.total = np.float32(self.total + energy)
        if len(self.values) == 200:
            self.total = np.float32(self.total - self.values.popleft())
        self.total = np.float32(self.total + value)
        self.values.append(value)
        self.counter = (self.counter + 1) % 100

    def gain(self, frame):
        total = np.float32(0)
        for sample in frame:
            total = np.float32(total + np.float32(sample * sample))
        energy = np.float32(np.float32(float(total) / 4000000.0) / np.float32(FRAME_SIZE))
        if energy >= np.float32(2.5e-5):
            self.push(energy)
        mean = np.float32(self.total / np.float32(len(self.values)))
        return np.float32(np.float32(1) / np.sqrt(mean))


class Preprocessor:
    def __init__(self):
        self.window = vorbis_window()
        self.reset()

    def reset(self):
        self.previous_hop = np.zeros(HOP_SIZE, dtype=np.float32)
        self.scaler = _EnergyScaler()

    def process(self, normalized_hop):
        hop = _finite_array(normalized_hop, np.float32, (HOP_SIZE,), "Input hop")
        pcm = np.float32(np.clip(hop, -1, np.float32(32767 / 32768)) * PCM_SCALE)
        frame = np.concatenate((self.previous_hop, pcm))
        gain = self.scaler.gain(frame)
        spectrum = np.fft.rfft(np.float32(frame * self.window)).astype(np.complex64)
        real = np.float32(spectrum.real * gain)
        imag = np.float32(spectrum.imag * gain)
        magnitude = np.hypot(real, imag).astype(np.float64)
        logarithm = (10.0 * np.log(magnitude * magnitude + LOG_EPSILON)).astype(np.float32)
        features = {"feat_erb": logarithm.reshape(1, 1, 1, SPECTRUM_BINS),
                    "feat_spec": np.stack((real[:DF_BINS], imag[:DF_BINS]), axis=-1)
                    .reshape(1, 1, 1, DF_BINS, 2)}
        self.previous_hop = pcm.copy()
        return spectrum, features, gain


class Postprocessor:
    def __init__(self):
        self.window = vorbis_window()
        self.reset()

    def reset(self):
        self.history = np.zeros((DF_ORDER - 1, DF_BINS), dtype=np.complex64)
        self.tail = np.zeros(HOP_SIZE, dtype=np.float32)

    def filter_spectrum(self, spectrum, gains, coefficients, strength=100.0, bypass=False):
        spectrum = _finite_array(spectrum, np.complex64, (SPECTRUM_BINS,), "Spectrum")
        if bypass:
            return spectrum.copy()
        gains = _finite_array(np.asarray(gains).reshape(-1), np.float32,
                              (SPECTRUM_BINS,), "Gains").copy()
        values = np.asarray(coefficients)
        if np.iscomplexobj(values):
            coefficients = _finite_array(values, np.complex64, (DF_ORDER, DF_BINS), "Coefficients")
        else:
            values = _finite_array(values.reshape(-1), np.float32,
                                   (DF_ORDER * DF_BINS * 2,), "Coefficients")
            coefficients = np.ascontiguousarray(values).view(np.complex64).reshape(DF_ORDER, DF_BINS)
        amount = np.float32(strength)
        if amount.ndim != 0 or not np.isfinite(amount):
            raise ValueError("Strength must be a finite scalar percentage")
        alpha = np.float32(amount / np.float32(100))
        dry = np.float32(np.float32(np.float32(100) - amount) / np.float32(100))
        if amount < GAIN_THRESHOLD:
            gains = (gains.astype(np.float64) * np.float64(alpha) + np.float64(dry)).astype(np.float32)
        masked = np.empty_like(spectrum)
        masked.real = np.float32(spectrum.real * gains)
        masked.imag = np.float32(spectrum.imag * gains)
        frames = np.concatenate((self.history, masked[None, :DF_BINS]), axis=0)
        products = _complex_product(frames, coefficients)
        candidate = masked.copy()
        candidate[:DF_BINS] = 0
        for tap in range(DF_ORDER):
            candidate[:DF_BINS] = np.add(candidate[:DF_BINS], products[tap], dtype=np.complex64)
        output = np.add(_complex_product(masked, np.complex64(dry)),
                        _complex_product(candidate, np.complex64(alpha)), dtype=np.complex64)
        if not np.isfinite(output).all():
            raise ValueError("Nonfinite postfilter output")
        self.history[:] = frames[1:]
        return output

    def process(self, spectrum, gains=None, coefficients=None, strength=100.0, bypass=False):
        filtered = self.filter_spectrum(spectrum, gains, coefficients, strength, bypass)
        raw = np.fft.irfft(filtered, n=FRAME_SIZE, norm="forward").astype(np.float32)
        normalized = np.float32(raw * np.float32(1 / FRAME_SIZE))
        frame = np.float32(normalized * self.window)
        output = np.float32(np.add(self.tail, frame[:HOP_SIZE], dtype=np.float32) / PCM_SCALE)
        if not np.isfinite(output).all() or not np.isfinite(frame).all():
            self.reset()
            raise ValueError("Nonfinite synthesis output")
        self.tail = frame[HOP_SIZE:].copy()
        return np.clip(output, -1, 1)


class NiraAudioPipeline:
    def __init__(self, model):
        self.model = model
        inputs = model.specification["inputs"]
        outputs = model.specification["outputs"]
        if [item["name"] for item in inputs[:2]] != ["feat_erb", "feat_spec"]:
            raise ValueError("Expected the Nira feature inputs in graph order")
        if len(inputs) != 7 or len(outputs) != 7:
            raise ValueError("Expected two feature inputs, five recurrent states, and seven outputs")
        self.state_shapes = {item["name"]: tuple(item["shape"]) for item in inputs[2:]}
        if any(not all(isinstance(size, int) and size > 0 for size in shape)
               for shape in self.state_shapes.values()):
            raise ValueError("Recurrent states must have concrete positive dimensions")
        self.output_names = [item["name"] for item in outputs]
        self.preprocessor = Preprocessor()
        self.postprocessor = Postprocessor()
        self.reset()

    def reset(self):
        self.preprocessor.reset()
        self.postprocessor.reset()
        self.states = {name: np.zeros(shape, dtype=np.float32) for name, shape in self.state_shapes.items()}

    def process(self, hop, strength=1.0, bypass=False):
        try:
            amount = np.asarray(strength, dtype=np.float32)
            if amount.ndim != 0 or not np.isfinite(amount) or not 0 <= amount <= 1:
                raise ValueError("Pipeline strength must be a finite scalar in [0,1]")
            percent = np.float32(amount * np.float32(100))
            spectrum, features, _ = self.preprocessor.process(hop)
            result = self.model.run({**features, **self.states})
            outputs = [result[name] for name in self.output_names]
            states = {name: _finite_array(value, np.float32, shape, name).copy()
                      for (name, shape), value in zip(self.state_shapes.items(), outputs[2:], strict=True)}
            output = self.postprocessor.process(spectrum, outputs[0], outputs[1], percent, bypass)
            self.states = states
            return output
        except Exception:
            self.reset()
            raise
