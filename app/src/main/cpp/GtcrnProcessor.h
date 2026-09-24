#pragma once
#ifdef _WIN32
#ifndef NOMINMAX
#define NOMINMAX
#endif
#endif
#include "deepfilter_bridge.h"
#include "third_party/onnxruntime_c_api.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <complex>
#include <cstdint>
#ifdef _WIN32
#include <windows.h>
#else
#include <dlfcn.h>
#endif

namespace shrobon {
// Fixed storage around ONNX Runtime. Runtime-internal allocations are audited
// separately.
class GtcrnProcessor {
public:
  static constexpr int Hop = 768;
  ~GtcrnProcessor() { release(); }
  bool configure(const uint8_t *bytes, size_t length) {
    release();
#ifdef _WIN32
    mLibrary = LoadLibraryA("onnxruntime.dll");
    const auto entry =
        mLibrary ? reinterpret_cast<const OrtApiBase *(ORT_API_CALL *)()>(
                       GetProcAddress(mLibrary, "OrtGetApiBase"))
                 : nullptr;
#else
    mLibrary = dlopen("libonnxruntime.so", RTLD_NOW | RTLD_LOCAL);
    const auto entry =
        mLibrary ? reinterpret_cast<const OrtApiBase *(ORT_API_CALL *)()>(
                       dlsym(mLibrary, "OrtGetApiBase"))
                 : nullptr;
#endif
    if (!entry || !(mApi = entry()->GetApi(ORT_API_VERSION)))
      return false;
    if (!ok(mApi->CreateEnv(ORT_LOGGING_LEVEL_FATAL, "Shrobon", &mEnv)) ||
        !ok(mApi->CreateSessionOptions(&mOptions)) ||
        !ok(mApi->SetIntraOpNumThreads(mOptions, 1)) ||
        !ok(mApi->SetInterOpNumThreads(mOptions, 1)) ||
        !ok(mApi->SetSessionExecutionMode(mOptions, ORT_SEQUENTIAL)) ||
        !ok(mApi->SetSessionGraphOptimizationLevel(mOptions, ORT_ENABLE_ALL)) ||
        !ok(mApi->CreateSessionFromArray(mEnv, bytes, length, mOptions,
                                         &mSession)) ||
        !ok(mApi->CreateCpuMemoryInfo(OrtArenaAllocator, OrtMemTypeDefault,
                                      &mMemory)))
      return false;
    const int64_t specShape[]{1, 257, 1, 2}, convShape[]{2, 1, 16, 16, 33};
    const int64_t traShape[]{2, 3, 1, 1, 16}, interShape[]{2, 1, 33, 16};
    if (!tensor(mFeatures.data(), mFeatures.size(), specShape, 4,
                &mInputs[0]) ||
        !tensor(mEnhanced.data(), mEnhanced.size(), specShape, 4, &mOutputs[0]))
      return false;
    for (int side = 0; side < 2; ++side) {
      auto &values = side == 0 ? mInputs : mOutputs;
      if (!tensor(mConv[side].data(), mConv[side].size(), convShape, 5,
                  &values[1]) ||
          !tensor(mTra[side].data(), mTra[side].size(), traShape, 5,
                  &values[2]) ||
          !tensor(mInter[side].data(), mInter[side].size(), interShape, 4,
                  &values[3]))
        return false;
    }
    for (int i = 0; i < 512; ++i)
      mWindow[i] = std::sqrt(0.5F - 0.5F * std::cos(2 * Pi * i / 512));
    for (int i = 0; i < 256; ++i)
      mTwiddle[i] = std::polar(1.0F, -2 * Pi * i / 512);
    mReady = true;
    // Allocate runtime workspaces before audio starts, then clear recurrent
    // caches.
    for (int i = 0; i < 4; ++i)
      if (!infer())
        return false;
    for (auto &v : mConv)
      v.fill(0);
    for (auto &v : mTra)
      v.fill(0);
    for (auto &v : mInter)
      v.fill(0);
    return true;
  }
  void release() {
    mReady = false;
    if (mApi) {
      for (auto *v : mInputs)
        if (v)
          mApi->ReleaseValue(v);
      for (auto *v : mOutputs)
        if (v)
          mApi->ReleaseValue(v);
      if (mMemory)
        mApi->ReleaseMemoryInfo(mMemory);
      if (mSession)
        mApi->ReleaseSession(mSession);
      if (mOptions)
        mApi->ReleaseSessionOptions(mOptions);
      if (mEnv)
        mApi->ReleaseEnv(mEnv);
    }
    mInputs.fill(nullptr);
    mOutputs.fill(nullptr);
    mMemory = nullptr;
    mSession = nullptr;
    mOptions = nullptr;
    mEnv = nullptr;
    mApi = nullptr;
    if (mLibrary) {
#ifdef _WIN32
      FreeLibrary(mLibrary);
#else
      dlclose(mLibrary);
#endif
    }
    mLibrary = nullptr;
    resetStreamingState();
  }
  void resetStreamingState() {
    mAnalysis.fill(0);
    mOverlap.fill(0);
    mFeatures.fill(0);
    mEnhanced.fill(0);
    for (auto &v : mConv)
      v.fill(0);
    for (auto &v : mTra)
      v.fill(0);
    for (auto &v : mInter)
      v.fill(0);
    mDown.reset();
    mUp.reset();
    mNoisePower = mPreviousPower = 1e-6F;
    mCap = 24 + 12 * mPreference;
    mHold = 16;
  }
  void setSuppression(float value) {
    mPreference = std::isfinite(value) ? std::clamp(value, 0.0F, 1.0F) : 0.85F;
  }
  bool process(const float *input, float *output, ShrobonDfMetadata &metadata) {
    metadata = {};
    if (!mReady) {
      std::fill(output, output + Hop, 0);
      return false;
    }
    for (int i = 0; i < Hop; ++i)
      if (!std::isfinite(input[i]) || std::abs(input[i]) > 1)
        return fail(output);
    std::copy(mAnalysis.begin() + 256, mAnalysis.end(), mAnalysis.begin());
    for (int i = 0; i < 256; ++i)
      for (int j = 0; j < 3; ++j) {
        const float x = mDown.push(input[i * 3 + j]);
        if (j == 2)
          mAnalysis[256 + i] = x;
      }
    for (int i = 0; i < 512; ++i)
      mSpectrum[i] = {mAnalysis[i] * mWindow[i], 0};
    fft(false);
    for (int i = 0; i < 257; ++i) {
      mFeatures[2 * i] = mSpectrum[i].real();
      mFeatures[2 * i + 1] = mSpectrum[i].imag();
    }
    if (!infer())
      return fail(output);
    float speechPower = 0, noisePower = 0, inputPower = 0;
    const float appliedCap = mCap;
    const float residual = std::pow(10.0F, -appliedCap / 20);
    for (int i = 0; i < 257; ++i) {
      const std::complex<float> enhanced{mEnhanced[2 * i],
                                         mEnhanced[2 * i + 1]};
      if (!std::isfinite(enhanced.real()) || !std::isfinite(enhanced.imag()))
        return fail(output);
      speechPower += std::norm(enhanced);
      noisePower += std::norm(mSpectrum[i] - enhanced);
      mSpectrum[i] = enhanced * (1 - residual) + mSpectrum[i] * residual;
    }
    for (float x : mAnalysis)
      inputPower += x * x;
    inputPower /= 512;
    const float snr = 10 * std::log10(std::max(speechPower, 1e-12F) /
                                      std::max(noisePower, 1e-12F));
    const float confidence = std::clamp((snr + 5) / 20, 0.0F, 1.0F);
    const bool rising =
        inputPower > mPreviousPower * 1.8F && inputPower > mNoisePower * 2;
    if (confidence >= 0.2F || rising)
      mHold = 16;
    else
      mHold = std::max(0, mHold - 1);
    // Speech must not open a path for keyboard clicks or other removed noise.
    const float target = 24 + 12 * mPreference;
    mCap += (target - mCap) * 0.148F;
    const float rate = inputPower < mNoisePower
                           ? 0.125F
                           : (confidence < 0.2F ? 0.0318F : 0.0008F);
    mNoisePower += rate * (inputPower - mNoisePower);
    mPreviousPower = inputPower;
    mSpectrum[0].imag(0);
    mSpectrum[256].imag(0);
    for (int i = 1; i < 256; ++i)
      mSpectrum[512 - i] = std::conj(mSpectrum[i]);
    fft(true);
    for (int i = 0; i < 256; ++i) {
      const float y = mOverlap[i] + mSpectrum[i].real() * mWindow[i];
      mOverlap[i] = mSpectrum[i + 256].real() * mWindow[i + 256];
      for (int j = 0; j < 3; ++j)
        output[i * 3 + j] = mUp.push(j == 0 ? y * 3 : 0);
    }
    for (int i = 0; i < Hop; ++i)
      if (!std::isfinite(output[i]))
        return fail(output);
    metadata = {1, mHold > 0 ? std::max(confidence, 0.2F) : confidence, snr,
                appliedCap, 828};
    return true;
  }

private:
  static constexpr float Pi = 3.14159265358979323846F;
  struct Resampler {
    std::array<float, 63> taps{}, memory{};
    int index = 0;
    Resampler() {
      float sum = 0;
      for (int i = 0; i < 63; ++i) {
        const float t = i - 31.0F;
        taps[i] = (t == 0 ? 0.30F : std::sin(Pi * 0.30F * t) / (Pi * t)) *
                  (0.54F - 0.46F * std::cos(2 * Pi * i / 62));
        sum += taps[i];
      }
      for (auto &v : taps)
        v /= sum;
    }
    float push(float x) {
      memory[index] = x;
      float y = 0;
      for (int i = 0; i < 63; ++i)
        y += taps[i] * memory[(index + 63 - i) % 63];
      index = (index + 1) % 63;
      return y;
    }
    void reset() {
      memory.fill(0);
      index = 0;
    }
  };
  bool ok(OrtStatus *status) {
    if (!status)
      return true;
    mApi->ReleaseStatus(status);
    mReady = false;
    return false;
  }
  bool tensor(float *data, size_t count, const int64_t *shape,
              size_t dimensions, OrtValue **value) {
    return ok(mApi->CreateTensorWithDataAsOrtValue(
        mMemory, data, count * sizeof(float), shape, dimensions,
        ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT, value));
  }
  bool infer() {
    static const char *inputs[]{"mix", "conv_cache", "tra_cache",
                                "inter_cache"};
    static const char *outputs[]{"enh", "conv_cache_out", "tra_cache_out",
                                 "inter_cache_out"};
    if (!ok(mApi->Run(mSession, nullptr, inputs,
                      const_cast<const OrtValue *const *>(mInputs.data()), 4,
                      outputs, 4, mOutputs.data())))
      return false;
    for (int i = 1; i < 4; ++i)
      std::swap(mInputs[i], mOutputs[i]);
    return true;
  }
  bool fail(float *output) {
    mReady = false;
    std::fill(output, output + Hop, 0);
    return false;
  }
  void fft(bool inverse) {
    for (unsigned i = 1, j = 0; i < 512; ++i) {
      unsigned bit = 256;
      for (; j & bit; bit >>= 1)
        j ^= bit;
      j ^= bit;
      if (i < j)
        std::swap(mSpectrum[i], mSpectrum[j]);
    }
    for (int length = 2; length <= 512; length *= 2)
      for (int start = 0; start < 512; start += length)
        for (int i = 0; i < length / 2; ++i) {
          const auto w = inverse ? std::conj(mTwiddle[i * 512 / length])
                                 : mTwiddle[i * 512 / length];
          const auto a = mSpectrum[start + i],
                     b = mSpectrum[start + i + length / 2] * w;
          mSpectrum[start + i] = a + b;
          mSpectrum[start + i + length / 2] = a - b;
        }
    if (inverse)
      for (auto &x : mSpectrum)
        x /= 512.0F;
  }
#ifdef _WIN32
  HMODULE mLibrary = nullptr;
#else
  void *mLibrary = nullptr;
#endif
  const OrtApi *mApi = nullptr;
  OrtEnv *mEnv = nullptr;
  OrtSessionOptions *mOptions = nullptr;
  OrtSession *mSession = nullptr;
  OrtMemoryInfo *mMemory = nullptr;
  std::array<OrtValue *, 4> mInputs{}, mOutputs{};
  std::array<float, 514> mFeatures{}, mEnhanced{};
  std::array<std::array<float, 16896>, 2> mConv{};
  std::array<std::array<float, 96>, 2> mTra{};
  std::array<std::array<float, 1056>, 2> mInter{};
  std::array<float, 512> mAnalysis{}, mWindow{};
  std::array<float, 256> mOverlap{};
  std::array<std::complex<float>, 512> mSpectrum{};
  std::array<std::complex<float>, 256> mTwiddle{};
  Resampler mDown, mUp;
  float mNoisePower = 1e-6F, mPreviousPower = 1e-6F, mCap = 34.2F,
        mPreference = 0.85F;
  int mHold = 16;
  bool mReady = false;
};
} // namespace shrobon
