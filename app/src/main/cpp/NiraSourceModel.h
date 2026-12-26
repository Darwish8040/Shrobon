#pragma once

#ifdef _WIN32
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#else
#include <dlfcn.h>
#endif
#ifdef __ANDROID__
#include <android/api-level.h>
#endif

#include "third_party/onnxruntime_c_api.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <utility>

namespace shrobon {

class NiraSourceModel {
public:
  static constexpr size_t ErbFeatures = 481;
  static constexpr size_t SpecFeatures = 300;
  static constexpr size_t Gains = 481;
  static constexpr size_t Coefficients = 1500;
  static constexpr size_t StateElements = 20888;

  NiraSourceModel() = default;
  NiraSourceModel(const NiraSourceModel &) = delete;
  NiraSourceModel &operator=(const NiraSourceModel &) = delete;
  NiraSourceModel(NiraSourceModel &&) = delete;
  NiraSourceModel &operator=(NiraSourceModel &&) = delete;
  ~NiraSourceModel() { release(); }

  bool configure(const uint8_t *bytes, size_t length) {
    release();
    mError.fill(0);
    if (!bytes || !length)
      return failConfiguration("Empty ONNX model");
#if defined(__ANDROID__)
#if !defined(__aarch64__)
    return failConfiguration("Nira source requires an ARM64 Android process");
#else
    if (android_get_device_api_level() < 29)
      return failConfiguration("Nira source requires Android API 29 or later");
#endif
#endif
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
    const OrtApiBase *base = entry ? entry() : nullptr;
    mApi = base ? base->GetApi(ORT_API_VERSION) : nullptr;
    if (!mApi)
      return failConfiguration("ONNX Runtime C API 20 is unavailable");
    if (!ok(mApi->CreateEnv(ORT_LOGGING_LEVEL_FATAL, "Shrobon Nira source", &mEnv)) ||
        !ok(mApi->CreateSessionOptions(&mOptions)) ||
        !ok(mApi->SetIntraOpNumThreads(mOptions, 1)) ||
        !ok(mApi->SetInterOpNumThreads(mOptions, 1)) ||
        !ok(mApi->SetSessionExecutionMode(mOptions, ORT_SEQUENTIAL)) ||
        !ok(mApi->SetSessionGraphOptimizationLevel(mOptions, ORT_ENABLE_ALL)) ||
        !ok(mApi->AddSessionConfigEntry(mOptions, "session.intra_op.allow_spinning", "0")) ||
        !ok(mApi->AddSessionConfigEntry(mOptions, "session.inter_op.allow_spinning", "0")) ||
        !ok(mApi->CreateSessionFromArray(mEnv, bytes, length, mOptions, &mSession)) ||
        !ok(mApi->CreateCpuMemoryInfo(OrtArenaAllocator, OrtMemTypeDefault, &mMemory)) ||
        !validateContract())
      return failConfiguration();
    if (!tensor(mErb.data(), ErbFeatures, InputShapes[0], Ranks[0], &mInputs[0]) ||
        !tensor(mSpec.data(), SpecFeatures, InputShapes[1], Ranks[1], &mInputs[1]) ||
        !tensor(mGains.data(), Gains, OutputShapes[0], Ranks[0], &mOutputs[0]) ||
        !tensor(mCoefficients.data(), Coefficients, OutputShapes[1], Ranks[1], &mOutputs[1]))
      return failConfiguration();
    for (size_t side = 0; side < 2; ++side) {
      auto &values = side == 0 ? mInputs : mOutputs;
      for (size_t i = 0; i < StateSizes.size(); ++i)
        if (!tensor(mStates[side].data() + StateOffsets[i], StateSizes[i],
                    InputShapes[i + 2], Ranks[i + 2], &values[i + 2]))
          return failConfiguration();
    }
    mReady = true;
    if (!infer())
      return failConfiguration();
    reset();
    return true;
  }

  void release() noexcept {
    mReady = false;
    if (mApi) {
      for (OrtValue *value : mInputs)
        if (value)
          mApi->ReleaseValue(value);
      for (OrtValue *value : mOutputs)
        if (value)
          mApi->ReleaseValue(value);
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
    mInputStateSide = 0;
    reset();
  }

  void reset() noexcept {
    mErb.fill(0);
    mSpec.fill(0);
    mGains.fill(0);
    mCoefficients.fill(0);
    for (auto &state : mStates)
      state.fill(0);
  }

  bool run(const float *featErb481, const float *featSpec300,
           float *gains481, float *coeffs1500) {
    if (!mReady || !featErb481 || !featSpec300 || !gains481 || !coeffs1500)
      return failRun(gains481, coeffs1500, "Model is not ready or a tensor pointer is null");
    if (!finite(featErb481, ErbFeatures) || !finite(featSpec300, SpecFeatures))
      return failRun(gains481, coeffs1500, "Nonfinite Nira feature input");
    std::copy_n(featErb481, ErbFeatures, mErb.begin());
    std::copy_n(featSpec300, SpecFeatures, mSpec.begin());
    if (!infer())
      return failRun(gains481, coeffs1500);
    std::copy(mGains.begin(), mGains.end(), gains481);
    std::copy(mCoefficients.begin(), mCoefficients.end(), coeffs1500);
    mError.fill(0);
    return true;
  }

  const char *error() const noexcept { return mError.data(); }

private:
  inline static constexpr std::array<const char *, 7> InputNames{
      "feat_erb", "feat_spec", "state_erb_conv0", "state_df_conv0",
      "emb_gru_state", "df_gru_state", "df_convp_state"};
  inline static constexpr std::array<const char *, 7> OutputNames{
      "Identity:0", "Identity_1:0", "Identity_2:0", "Identity_3:0",
      "Identity_4:0", "Identity_5:0", "Identity_6:0"};
  inline static constexpr std::array<size_t, 7> Ranks{4, 5, 4, 4, 2, 2, 4};
  inline static constexpr std::array<std::array<int64_t, 5>, 7> InputShapes{{
      {1, 1, 1, 481, 0}, {1, 1, 1, 150, 2}, {1, 2, 32, 1, 0},
      {1, 2, 150, 2, 0}, {1, 512, 0, 0, 0}, {1, 512, 0, 0, 0},
      {1, 4, 150, 32, 0}}};
  inline static constexpr std::array<std::array<int64_t, 5>, 7> OutputShapes{{
      {1, 1, 1, 481, 0}, {1, 5, 1, 150, 2}, {1, 2, 32, 1, 0},
      {1, 2, 150, 2, 0}, {1, 512, 0, 0, 0}, {1, 512, 0, 0, 0},
      {1, 4, 150, 32, 0}}};
  inline static constexpr std::array<size_t, 5> StateSizes{64, 600, 512, 512, 19200};
  inline static constexpr std::array<size_t, 5> StateOffsets{0, 64, 664, 1176, 1688};

  void setError(const char *message) noexcept {
    std::snprintf(mError.data(), mError.size(), "%s", message ? message : "Unknown ONNX Runtime failure");
  }

  bool ok(OrtStatus *status) {
    if (!status)
      return true;
    setError(mApi->GetErrorMessage(status));
    mApi->ReleaseStatus(status);
    return false;
  }

  bool failConfiguration(const char *message = nullptr) {
    if (message)
      setError(message);
    release();
    return false;
  }

  bool failRun(float *gains, float *coefficients, const char *message = nullptr) {
    if (message)
      setError(message);
    if (gains)
      std::fill_n(gains, Gains, 0.0F);
    if (coefficients)
      std::fill_n(coefficients, Coefficients, 0.0F);
    reset();
    return false;
  }

  static bool finite(const float *data, size_t count) {
    return std::all_of(data, data + count, [](float value) { return std::isfinite(value); });
  }

  bool tensor(float *data, size_t count, const std::array<int64_t, 5> &shape,
              size_t rank, OrtValue **value) {
    return ok(mApi->CreateTensorWithDataAsOrtValue(
        mMemory, data, count * sizeof(float), shape.data(), rank,
        ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT, value));
  }

  bool validateType(OrtTypeInfo *info, const std::array<int64_t, 5> &shape, size_t rank) {
    const OrtTensorTypeAndShapeInfo *tensorInfo = nullptr;
    ONNXTensorElementDataType type = ONNX_TENSOR_ELEMENT_DATA_TYPE_UNDEFINED;
    size_t actualRank = 0;
    std::array<int64_t, 5> dimensions{};
    if (!ok(mApi->CastTypeInfoToTensorInfo(info, &tensorInfo)))
      return false;
    if (!tensorInfo) {
      setError("Nira graph input/output is not a tensor");
      return false;
    }
    if (!ok(mApi->GetTensorElementType(tensorInfo, &type)) ||
        !ok(mApi->GetDimensionsCount(tensorInfo, &actualRank)))
      return false;
    if (type != ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT || actualRank != rank) {
      setError("Nira graph input/output type or rank mismatch");
      return false;
    }
    if (!ok(mApi->GetDimensions(tensorInfo, dimensions.data(), rank)))
      return false;
    if (!std::equal(shape.begin(), shape.begin() + rank, dimensions.begin())) {
      setError("Nira graph input/output shape mismatch");
      return false;
    }
    return true;
  }

  bool validateContract() {
    size_t inputCount = 0, outputCount = 0;
    OrtAllocator *allocator = nullptr;
    if (!ok(mApi->SessionGetInputCount(mSession, &inputCount)) ||
        !ok(mApi->SessionGetOutputCount(mSession, &outputCount)) ||
        !ok(mApi->GetAllocatorWithDefaultOptions(&allocator)))
      return false;
    if (inputCount != InputNames.size() || outputCount != OutputNames.size()) {
      setError("Nira graph must have exactly seven inputs and seven outputs");
      return false;
    }
    for (size_t side = 0; side < 2; ++side) {
      const auto &names = side == 0 ? InputNames : OutputNames;
      const auto &shapes = side == 0 ? InputShapes : OutputShapes;
      for (size_t i = 0; i < names.size(); ++i) {
        char *name = nullptr;
        const bool named = ok(side == 0 ? mApi->SessionGetInputName(mSession, i, allocator, &name)
                                        : mApi->SessionGetOutputName(mSession, i, allocator, &name));
        const bool matches = named && name && std::strcmp(name, names[i]) == 0;
        if (name)
          allocator->Free(allocator, name);
        if (!named)
          return false;
        if (!matches) {
          setError("Nira graph input/output name mismatch");
          return false;
        }
        OrtTypeInfo *info = nullptr;
        const bool queried = ok(side == 0 ? mApi->SessionGetInputTypeInfo(mSession, i, &info)
                                          : mApi->SessionGetOutputTypeInfo(mSession, i, &info));
        const bool valid = queried && validateType(info, shapes[i], Ranks[i]);
        if (info)
          mApi->ReleaseTypeInfo(info);
        if (!valid)
          return false;
      }
    }
    return true;
  }

  bool infer() {
    std::array<const OrtValue *, 7> inputs{};
    std::copy(mInputs.begin(), mInputs.end(), inputs.begin());
    if (!ok(mApi->Run(mSession, nullptr, InputNames.data(), inputs.data(), inputs.size(),
                      OutputNames.data(), mOutputs.size(), mOutputs.data())))
      return false;
    if (!finite(mGains.data(), mGains.size()) ||
        !finite(mCoefficients.data(), mCoefficients.size()) ||
        !finite(mStates[1 - mInputStateSide].data(), StateElements)) {
      setError("Nonfinite Nira graph output");
      return false;
    }
    for (size_t i = 2; i < mInputs.size(); ++i)
      std::swap(mInputs[i], mOutputs[i]);
    mInputStateSide = 1 - mInputStateSide;
    return true;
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
  std::array<OrtValue *, 7> mInputs{}, mOutputs{};
  std::array<float, ErbFeatures> mErb{};
  std::array<float, SpecFeatures> mSpec{};
  std::array<float, Gains> mGains{};
  std::array<float, Coefficients> mCoefficients{};
  std::array<std::array<float, StateElements>, 2> mStates{};
  std::array<char, 256> mError{};
  size_t mInputStateSide = 0;
  bool mReady = false;
};

}
