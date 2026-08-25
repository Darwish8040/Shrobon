#include <jni.h>

#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <oboe/Oboe.h>
#include <deepfilter_bridge.h>

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace {

constexpr float kLimiterCeiling = 0.85F;
constexpr int32_t kFadeDurationMillis = 120;
constexpr jint kStartActive = 0;
constexpr jint kStartRouteFallback = 2;
constexpr jint kStartOutputError = -1;
constexpr jint kStartInputError = -2;
constexpr jint kStartStreamError = -3;
constexpr jint kStartEnhancementError = -4;
constexpr jint kNativeDisconnected = 1;
constexpr jint kNativeFatalError = 2;
constexpr float kPi = 3.14159265358979323846F;
constexpr float kSpeechHighPassHz = 100.0F;
constexpr float kSpeechPresenceHz = 2400.0F;
constexpr float kSpeechPresenceDb = 3.5F;
constexpr float kLowLevelSpeechBoostMax = 2.0F;
constexpr float kCompressionThreshold = 0.10F;
constexpr float kCompressionRatio = 3.2F;
constexpr float kCompressionMakeupGain = 1.15F;
constexpr float kMaximumBoosterGain = 2.0F;
constexpr int32_t kFeedbackDetectionMillis = 200;
constexpr int32_t kFeedbackMuteMillis = 1500;
constexpr float kFeedbackInputRmsThreshold = 0.18F;
constexpr float kFeedbackOutputThreshold = 1.05F;
constexpr float kFeedbackMaximumCrestFactor = 2.2F;
constexpr char kSpeechEnhancementAsset[] =
    "deepfilternet3_onnx_d375b2d8.dfmodel";
constexpr int32_t kSpeechEnhancementSampleRate = 48000;
constexpr int32_t kSpeechEnhancementFrameSize = 480;
constexpr int64_t kMaximumModelBytes = 16LL * 1024LL * 1024LL;

JavaVM *gJavaVm = nullptr;

float sanitizeUnitGain(float gain) {
    if (!std::isfinite(gain)) return 0.0F;
    return std::clamp(gain, 0.0F, 1.0F);
}

float sanitizeBalance(float balance) {
    if (!std::isfinite(balance)) return 0.0F;
    return std::clamp(balance, -1.0F, 1.0F);
}

float sanitizeBoosterGain(float gain) {
    if (!std::isfinite(gain)) return 1.0F;
    return std::clamp(gain, 1.0F, kMaximumBoosterGain);
}

float limitSample(float sample) {
    if (!std::isfinite(sample)) return 0.0F;
    return std::clamp(sample, -kLimiterCeiling, kLimiterCeiling);
}

class Biquad {
public:
    void configureHighPass(float sampleRate, float frequency, float q) {
        const float omega = 2.0F * kPi * frequency / sampleRate;
        const float cosine = std::cos(omega);
        const float alpha = std::sin(omega) / (2.0F * q);
        setCoefficients(
            (1.0F + cosine) * 0.5F,
            -(1.0F + cosine),
            (1.0F + cosine) * 0.5F,
            1.0F + alpha,
            -2.0F * cosine,
            1.0F - alpha
        );
    }

    void configurePeak(
        float sampleRate,
        float frequency,
        float q,
        float gainDb
    ) {
        const float amplitude = std::pow(10.0F, gainDb / 40.0F);
        const float omega = 2.0F * kPi * frequency / sampleRate;
        const float cosine = std::cos(omega);
        const float alpha = std::sin(omega) / (2.0F * q);
        setCoefficients(
            1.0F + alpha * amplitude,
            -2.0F * cosine,
            1.0F - alpha * amplitude,
            1.0F + alpha / amplitude,
            -2.0F * cosine,
            1.0F - alpha / amplitude
        );
    }

    float process(float input) {
        const float output = mB0 * input + mState1;
        mState1 = mB1 * input - mA1 * output + mState2;
        mState2 = mB2 * input - mA2 * output;
        if (std::isfinite(output) && std::isfinite(mState1) && std::isfinite(mState2)) {
            return output;
        }
        reset();
        return 0.0F;
    }

    void reset() {
        mState1 = 0.0F;
        mState2 = 0.0F;
    }

private:
    void setCoefficients(
        float b0,
        float b1,
        float b2,
        float a0,
        float a1,
        float a2
    ) {
        if (!std::isfinite(a0) || std::abs(a0) < 0.000001F) return;
        mB0 = b0 / a0;
        mB1 = b1 / a0;
        mB2 = b2 / a0;
        mA1 = a1 / a0;
        mA2 = a2 / a0;
        reset();
    }

    float mB0 = 1.0F;
    float mB1 = 0.0F;
    float mB2 = 0.0F;
    float mA1 = 0.0F;
    float mA2 = 0.0F;
    float mState1 = 0.0F;
    float mState2 = 0.0F;
};

class HearingDspProcessor {
public:
    void configure(int32_t sampleRate) {
        mSampleRate = std::max(sampleRate, 8000);
        mHighPass.configureHighPass(mSampleRate, kSpeechHighPassHz, 0.707F);
        mPresence.configurePeak(
            mSampleRate,
            kSpeechPresenceHz,
            0.9F,
            kSpeechPresenceDb
        );
        configureManualEqualizer();
        mPreGainAttack = timeCoefficient(0.015F);
        mPreGainRelease = timeCoefficient(0.35F);
        mNoiseGateAttack = timeCoefficient(0.005F);
        mNoiseGateRelease = timeCoefficient(0.080F);
        mCompressorAttack = timeCoefficient(0.008F);
        mCompressorRelease = timeCoefficient(0.22F);
        reset();
    }

    void setTuning(
        float noiseSuppressionLevel,
        float distantVoiceBoost,
        float noiseGateThreshold,
        float speechClarityBoost,
        float manualEqBassDb,
        float manualEqVoiceClarityDb,
        float manualEqTrebleDb
    ) {
        mNoiseSuppressionLevel = std::clamp(noiseSuppressionLevel, 0.0F, 1.0F);
        mDistantVoiceBoost = std::clamp(distantVoiceBoost, 1.0F, 3.0F);
        mNoiseGateThreshold = std::clamp(noiseGateThreshold, 0.0F, 0.05F);
        mSpeechClarityBoost = std::clamp(speechClarityBoost, 1.0F, 8.0F);
        const float safeBassDb = std::clamp(manualEqBassDb, -6.0F, 6.0F);
        const float safeVoiceClarityDb = std::clamp(
            manualEqVoiceClarityDb,
            -6.0F,
            6.0F
        );
        const float safeTrebleDb = std::clamp(manualEqTrebleDb, -6.0F, 6.0F);
        const bool equalizerChanged = safeBassDb != mManualEqBassDb ||
            safeVoiceClarityDb != mManualEqVoiceClarityDb ||
            safeTrebleDb != mManualEqTrebleDb;
        mManualEqBassDb = safeBassDb;
        mManualEqVoiceClarityDb = safeVoiceClarityDb;
        mManualEqTrebleDb = safeTrebleDb;
        if (equalizerChanged) configureManualEqualizer();
    }

    float conditionInput(float input, bool speechEnhancementEnabled) {
        const float safeInput = std::isfinite(input) ? input : 0.0F;
        if (speechEnhancementEnabled != mSpeechEnhancementWasEnabled) {
            mHighPass.reset();
            mPresence.reset();
            mInputRmsEnvelope = 0.0F;
            mSpeechEnhancementWasEnabled = speechEnhancementEnabled;
        }
        if (!speechEnhancementEnabled) return safeInput;

        const float highPassed = mHighPass.process(safeInput);
        mInputRmsEnvelope = followEnvelope(
            mInputRmsEnvelope,
            std::abs(highPassed),
            mPreGainAttack,
            mPreGainRelease
        );

        // Adaptive pre-gain for distant / quiet speech
        float preGain = 1.0F;
        if (mInputRmsEnvelope < 0.15F && mDistantVoiceBoost > 1.0F) {
            const float quietRatio = 1.0F - (mInputRmsEnvelope / 0.15F);
            preGain = 1.0F + (mDistantVoiceBoost - 1.0F) * quietRatio;
        }
        return std::clamp(highPassed * preGain, -1.0F, 1.0F);
    }

    float applyNoiseReduction(float conditioned, float enhanced, bool enabled) const {
        if (!enabled) return conditioned;
        return conditioned + (enhanced - conditioned) * mNoiseSuppressionLevel;
    }

    float processAfterEnhancement(
        float input,
        bool noiseReductionEnabled,
        bool automaticSpeechEqEnabled,
        float boosterGain
    ) {
        const float safeInput = std::isfinite(input) ? input : 0.0F;

        // 1. Noise gate & background noise floor suppression
        mNoiseGateEnvelope = followEnvelope(
            mNoiseGateEnvelope,
            std::abs(safeInput),
            mNoiseGateAttack,
            mNoiseGateRelease
        );
        float gateGain = 1.0F;
        if (noiseReductionEnabled && mNoiseGateThreshold > 0.0001F) {
            if (mNoiseGateEnvelope < mNoiseGateThreshold) {
                const float ratio = mNoiseGateEnvelope / mNoiseGateThreshold;
                const float minGain = std::clamp(1.0F - mNoiseSuppressionLevel, 0.0F, 1.0F);
                gateGain = minGain + (1.0F - minGain) * (ratio * ratio);
            }
        }
        const float gatedInput = safeInput * gateGain;

        float equalized = gatedInput;
        if (automaticSpeechEqEnabled) {
            equalized = mPresence.process(equalized);
        } else {
            equalized = mManualBass.process(equalized);
            equalized = mManualVoiceClarity.process(equalized);
            equalized = mManualTreble.process(equalized);
        }

        // 2. Vocal boost and gentle low-level dynamic makeup
        float speechGain = mSpeechClarityBoost;
        if (mCompressorEnvelope < kCompressionThreshold) {
            const float quietRatio = 1.0F - (mCompressorEnvelope / kCompressionThreshold);
            speechGain += (kLowLevelSpeechBoostMax * quietRatio);
        }

        const float gainControlled = equalized * speechGain;

        mCompressorEnvelope = followEnvelope(
            mCompressorEnvelope,
            std::abs(gainControlled),
            mCompressorAttack,
            mCompressorRelease
        );
        float compressorGain = 1.0F;
        if (mCompressorEnvelope > kCompressionThreshold) {
            const float exponent = (1.0F / kCompressionRatio) - 1.0F;
            compressorGain = std::pow(
                mCompressorEnvelope / kCompressionThreshold,
                exponent
            );
        }
        const float output = gainControlled * compressorGain *
            kCompressionMakeupGain * sanitizeBoosterGain(boosterGain);
        return std::isfinite(output) ? output : 0.0F;
    }

    void reset() {
        mHighPass.reset();
        mPresence.reset();
        mManualBass.reset();
        mManualVoiceClarity.reset();
        mManualTreble.reset();
        mInputRmsEnvelope = 0.0F;
        mNoiseGateEnvelope = 0.0F;
        mCompressorEnvelope = 0.0F;
        mSpeechEnhancementWasEnabled = false;
    }

private:
    void configureManualEqualizer() {
        mManualBass.configurePeak(mSampleRate, 250.0F, 0.7F, mManualEqBassDb);
        mManualVoiceClarity.configurePeak(
            mSampleRate,
            kSpeechPresenceHz,
            0.9F,
            mManualEqVoiceClarityDb
        );
        mManualTreble.configurePeak(mSampleRate, 6000.0F, 0.7F, mManualEqTrebleDb);
    }

    float timeCoefficient(float seconds) const {
        return std::exp(-1.0F / (seconds * static_cast<float>(mSampleRate)));
    }

    static float followEnvelope(
        float current,
        float target,
        float attack,
        float release
    ) {
        const float coefficient = target > current ? attack : release;
        return coefficient * current + (1.0F - coefficient) * target;
    }

    Biquad mHighPass;
    Biquad mPresence;
    Biquad mManualBass;
    Biquad mManualVoiceClarity;
    Biquad mManualTreble;
    int32_t mSampleRate = 48000;
    float mPreGainAttack = 0.0F;
    float mPreGainRelease = 0.0F;
    float mNoiseGateAttack = 0.0F;
    float mNoiseGateRelease = 0.0F;
    float mInputRmsEnvelope = 0.0F;
    float mNoiseGateEnvelope = 0.0F;
    float mCompressorAttack = 0.0F;
    float mCompressorRelease = 0.0F;
    float mCompressorEnvelope = 0.0F;
    float mNoiseSuppressionLevel = 0.85F;
    float mDistantVoiceBoost = 1.5F;
    float mNoiseGateThreshold = 0.008F;
    float mSpeechClarityBoost = 4.5F;
    float mManualEqBassDb = 0.0F;
    float mManualEqVoiceClarityDb = 4.0F;
    float mManualEqTrebleDb = 0.0F;
    bool mSpeechEnhancementWasEnabled = false;
};

class SpeechEnhancer {
public:
    ~SpeechEnhancer() {
        release();
    }

    bool configure(AAssetManager *assetManager, int32_t sampleRate) {
        release();
        if (assetManager == nullptr || sampleRate != kSpeechEnhancementSampleRate) {
            return false;
        }
        AAsset *asset = AAssetManager_open(
            assetManager,
            kSpeechEnhancementAsset,
            AASSET_MODE_BUFFER
        );
        if (asset == nullptr) return false;
        const int64_t length = AAsset_getLength64(asset);
        if (length <= 0 || length > kMaximumModelBytes) {
            AAsset_close(asset);
            return false;
        }
        mModelBytes.resize(static_cast<size_t>(length));
        int64_t bytesRead = 0;
        while (bytesRead < length) {
            const int readResult = AAsset_read(
                asset,
                mModelBytes.data() + bytesRead,
                static_cast<size_t>(length - bytesRead)
            );
            if (readResult <= 0) break;
            bytesRead += readResult;
        }
        AAsset_close(asset);
        if (bytesRead != length) {
            release();
            return false;
        }
        mState = shrobon_df_create(
            mModelBytes.data(),
            mModelBytes.size()
        );
        if (mState == nullptr ||
            shrobon_df_frame_length(mState) != kSpeechEnhancementFrameSize) {
            release();
            return false;
        }
        mAvailable = true;
        resetStreamingState();
        return true;
    }

    void release() {
        if (mState != nullptr) {
            shrobon_df_free(mState);
            mState = nullptr;
        }
        mModelBytes.clear();
        mModelBytes.shrink_to_fit();
        mAvailable = false;
        mFailureActivated = false;
        resetStreamingState();
    }

    float process(float input) {
        const float safeInput = std::isfinite(input) ? input : 0.0F;
        if (!mAvailable || mState == nullptr) {
            return 0.0F;
        }

        mInputFrame[static_cast<size_t>(mInputCount++)] =
            std::clamp(safeInput, -1.0F, 1.0F);
        if (mInputCount == kSpeechEnhancementFrameSize) {
            const bool processed = shrobon_df_process_frame(
                mState,
                mInputFrame.data(),
                mOutputFrame.data()
            );
            mInputCount = 0;
            mOutputIndex = 0;
            if (!processed) {
                mAvailable = false;
                mFailureActivated = true;
                resetStreamingState();
                return 0.0F;
            }
        }
        if (mOutputIndex >= kSpeechEnhancementFrameSize) return 0.0F;
        const float enhanced = mOutputFrame[static_cast<size_t>(mOutputIndex++)];
        return std::isfinite(enhanced) ? enhanced : 0.0F;
    }

    bool consumeFailureActivated() {
        const bool activated = mFailureActivated;
        mFailureActivated = false;
        return activated;
    }

private:
    void resetStreamingState() {
        mInputFrame.fill(0.0F);
        mOutputFrame.fill(0.0F);
        mInputCount = 0;
        mOutputIndex = kSpeechEnhancementFrameSize;
    }

    std::vector<unsigned char> mModelBytes;
    ShrobonDeepFilter *mState = nullptr;
    std::array<float, kSpeechEnhancementFrameSize> mInputFrame{};
    std::array<float, kSpeechEnhancementFrameSize> mOutputFrame{};
    int32_t mInputCount = 0;
    int32_t mOutputIndex = kSpeechEnhancementFrameSize;
    bool mAvailable = false;
    bool mFailureActivated = false;
};

class ShrobonAudioEngine final : public oboe::FullDuplexStream,
                                 public oboe::AudioStreamErrorCallback {
public:
    ShrobonAudioEngine(JNIEnv *env, jobject callback, jobject assetManager)
        : mAssetManagerReference(env->NewGlobalRef(assetManager)),
          mAssetManager(AAssetManager_fromJava(env, assetManager)),
          mCallback(env->NewGlobalRef(callback)) {
        jclass callbackClass = env->GetObjectClass(callback);
        mErrorMethod = env->GetMethodID(callbackClass, "onNativeAudioError", "(I)V");
        env->DeleteLocalRef(callbackClass);
    }

    ~ShrobonAudioEngine() override {
        stopEngine();
        JNIEnv *env = getEnvironment();
        if (env != nullptr && mCallback != nullptr) {
            env->DeleteGlobalRef(mCallback);
            mCallback = nullptr;
        }
        if (env != nullptr && mAssetManagerReference != nullptr) {
            env->DeleteGlobalRef(mAssetManagerReference);
            mAssetManagerReference = nullptr;
            mAssetManager = nullptr;
        }
        detachEnvironmentIfNeeded();
    }

    jint startEngine(
        float hearingGain,
        bool noiseReductionEnabled,
        bool automaticSpeechEqEnabled,
        float boosterGain,
        float leftGain,
        float rightGain,
        float balance,
        float noiseSuppressionLevel,
        float distantVoiceBoost,
        float noiseGateThreshold,
        float speechClarityBoost,
        float manualEqBassDb,
        float manualEqVoiceClarityDb,
        float manualEqTrebleDb,
        int32_t defaultSampleRate,
        int32_t defaultFramesPerBurst,
        int32_t inputDeviceId,
        int32_t outputDeviceId
    ) {
        std::lock_guard<std::mutex> lock(mStreamMutex);
        closeStreamsLocked();

        if (defaultSampleRate > 0) {
            oboe::DefaultStreamValues::SampleRate = defaultSampleRate;
        }
        if (defaultFramesPerBurst > 0) {
            oboe::DefaultStreamValues::FramesPerBurst = defaultFramesPerBurst;
        }

        setDspConfiguration(
            hearingGain,
            noiseReductionEnabled,
            automaticSpeechEqEnabled,
            boosterGain,
            leftGain,
            rightGain,
            balance,
            noiseSuppressionLevel,
            distantVoiceBoost,
            noiseGateThreshold,
            speechClarityBoost,
            manualEqBassDb,
            manualEqVoiceClarityDb,
            manualEqTrebleDb
        );
        mInputLevel.store(0.0F, std::memory_order_relaxed);
        mFeedbackDetected.store(false, std::memory_order_relaxed);
        mEnhancementFailureDetected.store(false, std::memory_order_relaxed);
        mExpectedClose.store(false, std::memory_order_release);
        mRequestedInputDeviceId = inputDeviceId;
        mRequestedOutputDeviceId = outputDeviceId;

        const bool hasRequestedRoute = inputDeviceId > 0 || outputDeviceId > 0;
        oboe::Result result = openStreamsLocked(false, true);
        bool routeFallback = false;
        if (result != oboe::Result::OK) {
            closeStreamsLocked();
            result = openStreamsLocked(true, true);
        }
        if (result != oboe::Result::OK && hasRequestedRoute) {
            closeStreamsLocked();
            result = openStreamsLocked(false, false);
            routeFallback = true;
            if (result != oboe::Result::OK) {
                closeStreamsLocked();
                result = openStreamsLocked(true, false);
            }
        }
        if (result != oboe::Result::OK) {
            closeStreamsLocked();
            return mLastOpenFailureWasInput ? kStartInputError : kStartOutputError;
        }

        routeFallback = routeFallback ||
            (inputDeviceId > 0 && mActualInputDeviceId != inputDeviceId) ||
            (outputDeviceId > 0 && mActualOutputDeviceId != outputDeviceId);

        setSharedInputStream(mInputStream);
        setSharedOutputStream(mOutputStream);
        setNumInputBurstsCushion(1);

        mFadeFrame = 0;
        mFadeFrameCount = std::max<int64_t>(
            1,
            static_cast<int64_t>(mSampleRate) * kFadeDurationMillis / 1000
        );
        mDspProcessor.configure(mSampleRate);
        mDspProcessor.setTuning(
            noiseSuppressionLevel,
            distantVoiceBoost,
            noiseGateThreshold,
            speechClarityBoost,
            manualEqBassDb,
            manualEqVoiceClarityDb,
            manualEqTrebleDb
        );
        const bool enhancementAvailable = mSpeechEnhancer.configure(
            mAssetManager,
            mSampleRate
        );
        if (!enhancementAvailable) {
            closeStreamsLocked();
            return kStartEnhancementError;
        }

        result = oboe::FullDuplexStream::start();
        if (result != oboe::Result::OK) {
            closeStreamsLocked();
            return kStartStreamError;
        }

        mRunning = true;
        if (routeFallback) return kStartRouteFallback;
        return kStartActive;
    }

    void stopEngine() {
        std::lock_guard<std::mutex> lock(mStreamMutex);
        closeStreamsLocked();
    }

    void setDspConfiguration(
        float hearingGain,
        bool noiseReductionEnabled,
        bool automaticSpeechEqEnabled,
        float boosterGain,
        float leftGain,
        float rightGain,
        float balance,
        float noiseSuppressionLevel,
        float distantVoiceBoost,
        float noiseGateThreshold,
        float speechClarityBoost,
        float manualEqBassDb,
        float manualEqVoiceClarityDb,
        float manualEqTrebleDb
    ) {
        mHearingGain.store(sanitizeUnitGain(hearingGain), std::memory_order_relaxed);
        mNoiseReductionEnabled.store(noiseReductionEnabled, std::memory_order_relaxed);
        mAutomaticSpeechEqEnabled.store(automaticSpeechEqEnabled, std::memory_order_relaxed);
        mBoosterGain.store(sanitizeBoosterGain(boosterGain), std::memory_order_relaxed);
        mLeftGain.store(sanitizeUnitGain(leftGain), std::memory_order_relaxed);
        mRightGain.store(sanitizeUnitGain(rightGain), std::memory_order_relaxed);
        mBalance.store(sanitizeBalance(balance), std::memory_order_relaxed);
        mDspProcessor.setTuning(
            noiseSuppressionLevel,
            distantVoiceBoost,
            noiseGateThreshold,
            speechClarityBoost,
            manualEqBassDb,
            manualEqVoiceClarityDb,
            manualEqTrebleDb
        );
    }

    int32_t sampleRate() const {
        return mSampleRate;
    }

    int32_t inputDeviceId() const {
        return mActualInputDeviceId;
    }

    int32_t inputSessionId() const {
        return mInputSessionId;
    }

    int32_t outputDeviceId() const {
        return mActualOutputDeviceId;
    }

    float inputLevel() const {
        return mInputLevel.load(std::memory_order_relaxed);
    }

    bool consumeFeedbackDetected() {
        return mFeedbackDetected.exchange(false, std::memory_order_acq_rel);
    }

    bool consumeEnhancementFailureDetected() {
        return mEnhancementFailureDetected.exchange(false, std::memory_order_acq_rel);
    }

    oboe::DataCallbackResult onBothStreamsReady(
        const void *inputData,
        int32_t numInputFrames,
        void *outputData,
        int32_t numOutputFrames
    ) override {
        auto *output = static_cast<float *>(outputData);
        if (output == nullptr || numOutputFrames <= 0) {
            return oboe::DataCallbackResult::Continue;
        }

        const auto *input = static_cast<const float *>(inputData);
        const int32_t framesToProcess = input == nullptr
            ? 0
            : std::min(numInputFrames, numOutputFrames);
        const float hearingGain = mHearingGain.load(std::memory_order_relaxed);
        const float leftVolume = mLeftGain.load(std::memory_order_relaxed);
        const float rightVolume = mRightGain.load(std::memory_order_relaxed);
        const float balance = mBalance.load(std::memory_order_relaxed);
        const bool noiseReductionEnabled =
            mNoiseReductionEnabled.load(std::memory_order_relaxed);
        const bool automaticSpeechEqEnabled =
            mAutomaticSpeechEqEnabled.load(std::memory_order_relaxed);
        const float boosterGain = mBoosterGain.load(std::memory_order_relaxed);
        const float leftBalanceGain = balance > 0.0F ? 1.0F - balance : 1.0F;
        const float rightBalanceGain = balance < 0.0F ? 1.0F + balance : 1.0F;
        double inputEnergy = 0.0;
        float inputPeak = 0.0F;
        float maximumUnboundedOutput = 0.0F;
        const bool feedbackMuted = mFeedbackMuteFramesRemaining > 0;

        for (int32_t frame = 0; frame < framesToProcess; ++frame) {
            const float inputSample = std::isfinite(input[frame]) ? input[frame] : 0.0F;
            inputEnergy += static_cast<double>(inputSample) * inputSample;
            inputPeak = std::max(inputPeak, std::abs(inputSample));
            const float conditioned = mDspProcessor.conditionInput(
                inputSample,
                true
            );
            const float enhanced = noiseReductionEnabled
                ? mSpeechEnhancer.process(conditioned)
                : conditioned;
            if (noiseReductionEnabled && mSpeechEnhancer.consumeFailureActivated()) {
                mEnhancementFailureDetected.store(true, std::memory_order_release);
                mFadeFrame = 0;
            }
            const float noiseReduced = mDspProcessor.applyNoiseReduction(
                conditioned,
                enhanced,
                noiseReductionEnabled
            );
            const float processed = mDspProcessor.processAfterEnhancement(
                noiseReduced,
                noiseReductionEnabled,
                automaticSpeechEqEnabled,
                boosterGain
            );
            const float fade = std::min(
                1.0F,
                static_cast<float>(mFadeFrame + 1) / static_cast<float>(mFadeFrameCount)
            );
            const float leftAdjusted = processed * leftVolume * leftBalanceGain;
            const float rightAdjusted = processed * rightVolume * rightBalanceGain;
            const float leftOutput = leftAdjusted * hearingGain * fade;
            const float rightOutput = rightAdjusted * hearingGain * fade;
            maximumUnboundedOutput = std::max(
                maximumUnboundedOutput,
                std::max(std::abs(leftOutput), std::abs(rightOutput))
            );
            if (mOutputChannelCount >= 2) {
                const int32_t outputIndex = frame * mOutputChannelCount;
                output[outputIndex] = feedbackMuted ? 0.0F : limitSample(leftOutput);
                output[outputIndex + 1] = feedbackMuted ? 0.0F : limitSample(rightOutput);
                std::fill(
                    output + outputIndex + 2,
                    output + outputIndex + mOutputChannelCount,
                    0.0F
                );
            } else {
                const float monoOutput = (leftOutput + rightOutput) * 0.5F;
                output[frame] = feedbackMuted ? 0.0F : limitSample(monoOutput);
            }
            if (!feedbackMuted && mFadeFrame < mFadeFrameCount) ++mFadeFrame;
        }
        const float rms = framesToProcess > 0
            ? static_cast<float>(std::sqrt(inputEnergy / framesToProcess))
            : 0.0F;
        const float previousLevel = mInputLevel.load(std::memory_order_relaxed);
        const float safeRms = std::clamp(rms, 0.0F, 1.0F);
        float meterLevel = safeRms >= previousLevel
            ? safeRms
            : safeRms + (previousLevel - safeRms) * std::exp(
                -static_cast<float>(framesToProcess) /
                    (0.09F * static_cast<float>(std::max(mSampleRate, 1)))
            );
        if (meterLevel < 0.002F) {
            meterLevel = 0.0F;
        }
        mInputLevel.store(meterLevel, std::memory_order_relaxed);
        updateFeedbackProtection(
            framesToProcess,
            rms,
            inputPeak,
            maximumUnboundedOutput,
            feedbackMuted
        );
        std::fill(
            output + framesToProcess * mOutputChannelCount,
            output + numOutputFrames * mOutputChannelCount,
            0.0F
        );
        return oboe::DataCallbackResult::Continue;
    }

    void onErrorBeforeClose(oboe::AudioStream *, oboe::Result) override {}

    void onErrorAfterClose(oboe::AudioStream *, oboe::Result error) override {
        if (mExpectedClose.load(std::memory_order_acquire)) return;
        notifyError(error == oboe::Result::ErrorDisconnected
            ? kNativeDisconnected
            : kNativeFatalError);
    }

private:
    void updateFeedbackProtection(
        int32_t frames,
        float inputRms,
        float inputPeak,
        float maximumUnboundedOutput,
        bool wasMuted
    ) {
        if (frames <= 0 || mSampleRate <= 0) return;
        if (wasMuted) {
            mFeedbackMuteFramesRemaining = std::max<int64_t>(
                0,
                mFeedbackMuteFramesRemaining - frames
            );
            mFeedbackRiskFrames = 0;
            if (mFeedbackMuteFramesRemaining == 0) mFadeFrame = 0;
            return;
        }
        const float crestFactor = inputRms > 0.000001F
            ? inputPeak / inputRms
            : kFeedbackMaximumCrestFactor + 1.0F;
        const bool feedbackRisk = inputRms >= kFeedbackInputRmsThreshold &&
            maximumUnboundedOutput >= kFeedbackOutputThreshold &&
            crestFactor <= kFeedbackMaximumCrestFactor;
        if (feedbackRisk) {
            mFeedbackRiskFrames += frames;
        } else {
            mFeedbackRiskFrames = std::max<int64_t>(0, mFeedbackRiskFrames - frames * 2LL);
        }
        const int64_t detectionFrames = static_cast<int64_t>(mSampleRate) *
            kFeedbackDetectionMillis / 1000;
        if (mFeedbackRiskFrames < detectionFrames) return;
        mFeedbackRiskFrames = 0;
        mFeedbackMuteFramesRemaining = std::max<int64_t>(
            1,
            static_cast<int64_t>(mSampleRate) * kFeedbackMuteMillis / 1000
        );
        mFeedbackDetected.store(true, std::memory_order_release);
        mFadeFrame = 0;
    }

    oboe::Result openStreamsLocked(bool compatibilityMode, bool useRequestedDevices) {
        mLastOpenFailureWasInput = false;
        mExpectedClose.store(false, std::memory_order_release);
        oboe::AudioStreamBuilder outputBuilder;
        configureCommonBuilder(outputBuilder, compatibilityMode);
        outputBuilder
            .setDirection(oboe::Direction::Output)
            ->setChannelCount(oboe::ChannelCount::Stereo)
            ->setSampleRate(kSpeechEnhancementSampleRate)
            ->setUsage(oboe::Usage::AssistanceAccessibility)
            ->setContentType(oboe::ContentType::Speech)
            ->setDataCallback(this)
            ->setErrorCallback(this);
        outputBuilder.setChannelConversionAllowed(true);
        if (useRequestedDevices && mRequestedOutputDeviceId > 0) {
            outputBuilder.setDeviceId(mRequestedOutputDeviceId);
        }

        oboe::Result result = outputBuilder.openStream(mOutputStream);
        if (result != oboe::Result::OK) return result;

        mSampleRate = mOutputStream->getSampleRate();
        mOutputChannelCount = std::max(mOutputStream->getChannelCount(), 1);
        const int32_t outputBurst = mOutputStream->getFramesPerBurst();
        if (outputBurst > 0) {
            mOutputStream->setBufferSizeInFrames(outputBurst * 2);
        }

        oboe::AudioStreamBuilder inputBuilder;
        configureCommonBuilder(inputBuilder, compatibilityMode);
        inputBuilder
            .setDirection(oboe::Direction::Input)
            ->setChannelCount(oboe::ChannelCount::Mono)
            ->setSampleRate(mSampleRate)
            ->setInputPreset(oboe::InputPreset::VoiceRecognition)
            ->setSessionId(oboe::SessionId::Allocate)
            ->setBufferCapacityInFrames(mOutputStream->getBufferCapacityInFrames() * 2);
        if (useRequestedDevices && mRequestedInputDeviceId > 0) {
            inputBuilder.setDeviceId(mRequestedInputDeviceId);
        }

        result = inputBuilder.openStream(mInputStream);
        if (result != oboe::Result::OK) {
            mLastOpenFailureWasInput = true;
            return result;
        }
        mActualInputDeviceId = mInputStream->getDeviceId();
        mInputSessionId = static_cast<int32_t>(mInputStream->getSessionId());
        mActualOutputDeviceId = mOutputStream->getDeviceId();
        return oboe::Result::OK;
    }

    static void configureCommonBuilder(
        oboe::AudioStreamBuilder &builder,
        bool compatibilityMode
    ) {
        builder
            .setFormat(oboe::AudioFormat::Float)
            ->setFormatConversionAllowed(true)
            ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
            ->setSharingMode(compatibilityMode
                ? oboe::SharingMode::Shared
                : oboe::SharingMode::Exclusive)
            ->setPerformanceMode(compatibilityMode
                ? oboe::PerformanceMode::None
                : oboe::PerformanceMode::LowLatency);
    }

    void closeStreamsLocked() {
        mExpectedClose.store(true, std::memory_order_release);
        if (mRunning) {
            oboe::FullDuplexStream::stop();
            mRunning = false;
        }
        if (mOutputStream) {
            mOutputStream->stop();
            mOutputStream->close();
            mOutputStream.reset();
        }
        if (mInputStream) {
            mInputStream->stop();
            mInputStream->close();
            mInputStream.reset();
        }
        mSampleRate = 0;
        mActualInputDeviceId = 0;
        mInputSessionId = 0;
        mActualOutputDeviceId = 0;
        mOutputChannelCount = 1;
        mInputLevel.store(0.0F, std::memory_order_relaxed);
        mFeedbackDetected.store(false, std::memory_order_relaxed);
        mEnhancementFailureDetected.store(false, std::memory_order_relaxed);
        mFeedbackRiskFrames = 0;
        mFeedbackMuteFramesRemaining = 0;
        mSpeechEnhancer.release();
        mDspProcessor.reset();
    }

    void notifyError(jint errorCode) {
        std::lock_guard<std::mutex> lock(mCallbackMutex);
        if (mCallback == nullptr || mErrorMethod == nullptr || gJavaVm == nullptr) return;

        JNIEnv *env = getEnvironment();
        if (env != nullptr) {
            env->CallVoidMethod(mCallback, mErrorMethod, errorCode);
            if (env->ExceptionCheck()) env->ExceptionClear();
        }
        detachEnvironmentIfNeeded();
    }

    static JNIEnv *getEnvironment() {
        if (gJavaVm == nullptr) return nullptr;
        JNIEnv *env = nullptr;
        if (gJavaVm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) == JNI_OK) {
            sAttachedForCallback = false;
            return env;
        }
        if (gJavaVm->AttachCurrentThread(&env, nullptr) != JNI_OK) return nullptr;
        sAttachedForCallback = true;
        return env;
    }

    static void detachEnvironmentIfNeeded() {
        if (sAttachedForCallback && gJavaVm != nullptr) {
            gJavaVm->DetachCurrentThread();
            sAttachedForCallback = false;
        }
    }

    std::mutex mStreamMutex;
    std::mutex mCallbackMutex;
    std::shared_ptr<oboe::AudioStream> mInputStream;
    std::shared_ptr<oboe::AudioStream> mOutputStream;
    HearingDspProcessor mDspProcessor;
    SpeechEnhancer mSpeechEnhancer;
    std::atomic<float> mHearingGain{0.0F};
    std::atomic<float> mLeftGain{1.0F};
    std::atomic<float> mRightGain{1.0F};
    std::atomic<float> mBalance{0.0F};
    std::atomic<bool> mNoiseReductionEnabled{true};
    std::atomic<bool> mAutomaticSpeechEqEnabled{true};
    std::atomic<float> mBoosterGain{1.0F};
    std::atomic<float> mInputLevel{0.0F};
    std::atomic<bool> mFeedbackDetected{false};
    std::atomic<bool> mEnhancementFailureDetected{false};
    std::atomic<bool> mExpectedClose{true};
    int64_t mFadeFrame = 0;
    int64_t mFadeFrameCount = 1;
    int64_t mFeedbackRiskFrames = 0;
    int64_t mFeedbackMuteFramesRemaining = 0;
    int32_t mSampleRate = 0;
    int32_t mOutputChannelCount = 1;
    int32_t mRequestedInputDeviceId = 0;
    int32_t mRequestedOutputDeviceId = 0;
    int32_t mActualInputDeviceId = 0;
    int32_t mInputSessionId = 0;
    int32_t mActualOutputDeviceId = 0;
    bool mRunning = false;
    bool mLastOpenFailureWasInput = false;
    jobject mAssetManagerReference = nullptr;
    AAssetManager *mAssetManager = nullptr;
    jobject mCallback = nullptr;
    jmethodID mErrorMethod = nullptr;
    static thread_local bool sAttachedForCallback;
};

thread_local bool ShrobonAudioEngine::sAttachedForCallback = false;

ShrobonAudioEngine *engineFromHandle(jlong handle) {
    return reinterpret_cast<ShrobonAudioEngine *>(handle);
}

}  // namespace

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    gJavaVm = vm;
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeCreate(
    JNIEnv *env,
    jobject,
    jobject callback,
    jobject assetManager
) {
    return reinterpret_cast<jlong>(new ShrobonAudioEngine(env, callback, assetManager));
}

extern "C" JNIEXPORT void JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeDestroy(JNIEnv *, jobject, jlong handle) {
    delete engineFromHandle(handle);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeStart(
    JNIEnv *,
    jobject,
    jlong handle,
    jfloat hearingGain,
    jboolean noiseReductionEnabled,
    jboolean automaticSpeechEqEnabled,
    jfloat boosterGain,
    jfloat leftGain,
    jfloat rightGain,
    jfloat balance,
    jfloat noiseSuppressionLevel,
    jfloat distantVoiceBoost,
    jfloat noiseGateThreshold,
    jfloat speechClarityBoost,
    jfloat manualEqBassDb,
    jfloat manualEqVoiceClarityDb,
    jfloat manualEqTrebleDb,
    jint defaultSampleRate,
    jint defaultFramesPerBurst,
    jint inputDeviceId,
    jint outputDeviceId
) {
    auto *engine = engineFromHandle(handle);
    return engine == nullptr
        ? kStartStreamError
        : engine->startEngine(
            hearingGain,
            noiseReductionEnabled == JNI_TRUE,
            automaticSpeechEqEnabled == JNI_TRUE,
            boosterGain,
            leftGain,
            rightGain,
            balance,
            noiseSuppressionLevel,
            distantVoiceBoost,
            noiseGateThreshold,
            speechClarityBoost,
            manualEqBassDb,
            manualEqVoiceClarityDb,
            manualEqTrebleDb,
            defaultSampleRate,
            defaultFramesPerBurst,
            inputDeviceId,
            outputDeviceId
        );
}

extern "C" JNIEXPORT void JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeStop(JNIEnv *, jobject, jlong handle) {
    auto *engine = engineFromHandle(handle);
    if (engine != nullptr) engine->stopEngine();
}

extern "C" JNIEXPORT void JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeSetDspConfiguration(
    JNIEnv *,
    jobject,
    jlong handle,
    jfloat hearingGain,
    jboolean noiseReductionEnabled,
    jboolean automaticSpeechEqEnabled,
    jfloat boosterGain,
    jfloat leftGain,
    jfloat rightGain,
    jfloat balance,
    jfloat noiseSuppressionLevel,
    jfloat distantVoiceBoost,
    jfloat noiseGateThreshold,
    jfloat speechClarityBoost,
    jfloat manualEqBassDb,
    jfloat manualEqVoiceClarityDb,
    jfloat manualEqTrebleDb
) {
    auto *engine = engineFromHandle(handle);
    if (engine != nullptr) {
        engine->setDspConfiguration(
            hearingGain,
            noiseReductionEnabled == JNI_TRUE,
            automaticSpeechEqEnabled == JNI_TRUE,
            boosterGain,
            leftGain,
            rightGain,
            balance,
            noiseSuppressionLevel,
            distantVoiceBoost,
            noiseGateThreshold,
            speechClarityBoost,
            manualEqBassDb,
            manualEqVoiceClarityDb,
            manualEqTrebleDb
        );
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeGetSampleRate(
    JNIEnv *,
    jobject,
    jlong handle
) {
    auto *engine = engineFromHandle(handle);
    return engine == nullptr ? 0 : engine->sampleRate();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeGetInputDeviceId(
    JNIEnv *,
    jobject,
    jlong handle
) {
    auto *engine = engineFromHandle(handle);
    return engine == nullptr ? 0 : engine->inputDeviceId();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeGetInputSessionId(
    JNIEnv *,
    jobject,
    jlong handle
) {
    auto *engine = engineFromHandle(handle);
    return engine == nullptr ? 0 : engine->inputSessionId();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeGetOutputDeviceId(
    JNIEnv *,
    jobject,
    jlong handle
) {
    auto *engine = engineFromHandle(handle);
    return engine == nullptr ? 0 : engine->outputDeviceId();
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeGetInputLevel(
    JNIEnv *,
    jobject,
    jlong handle
) {
    auto *engine = engineFromHandle(handle);
    return engine == nullptr ? 0.0F : engine->inputLevel();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeConsumeFeedbackDetected(
    JNIEnv *,
    jobject,
    jlong handle
) {
    auto *engine = engineFromHandle(handle);
    return engine != nullptr && engine->consumeFeedbackDetected() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeConsumeEnhancementFailureDetected(
    JNIEnv *,
    jobject,
    jlong handle
) {
    auto *engine = engineFromHandle(handle);
    return engine != nullptr && engine->consumeEnhancementFailureDetected()
        ? JNI_TRUE
        : JNI_FALSE;
}
