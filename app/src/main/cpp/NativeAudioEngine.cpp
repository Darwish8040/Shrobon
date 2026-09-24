#include <jni.h>
#include <android/log.h>

#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <oboe/Oboe.h>
#include <deepfilter_bridge.h>
#include "HearingDsp.h"
#include "SpeechClaritySwitch.h"
#include "DspMailbox.h"
#include "GtcrnProcessor.h"
#include <chrono>

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace {

using namespace shrobon;
constexpr int32_t kFadeDurationMillis = 120;
constexpr jint kStartActive = 0;
constexpr jint kStartRouteFallback = 2;
constexpr jint kStartOutputError = -1;
constexpr jint kStartInputError = -2;
constexpr jint kStartStreamError = -3;
constexpr jint kStartEnhancementError = -4;
constexpr jint kNativeDisconnected = 1;
constexpr jint kNativeFatalError = 2;
constexpr int32_t kFeedbackDetectionMillis = 200;
constexpr int32_t kFeedbackMuteMillis = 1500;
constexpr float kFeedbackInputRmsThreshold = 0.18F;
constexpr float kFeedbackOutputThreshold = 1.05F;
constexpr float kFeedbackMaximumCrestFactor = 2.2F;
constexpr char kSpeechEnhancementAsset[] =
    "gtcrn_502ebfab.onnx";
constexpr int32_t kSpeechEnhancementSampleRate = 48000;
constexpr int32_t kSpeechEnhancementFrameSize = 768;
constexpr int64_t kMaximumModelBytes = 16LL * 1024LL * 1024LL;

JavaVM *gJavaVm = nullptr;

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
        if (!mModel.configure(mModelBytes.data(), mModelBytes.size())) {
            release();
            return false;
        }
        mAvailable = true;
        resetStreamingState();
        return true;
    }

    void release() {
        mModel.release();
        mModelBytes.clear();
        mModelBytes.shrink_to_fit();
        mAvailable = false;
        mFailureActivated = false;
        resetStreamingState();
    }

    float process(float input) {
        const float safeInput = std::isfinite(input) ? input : 0.0F;
        if (!mAvailable) {
            return 0.0F;
        }

        mInputFrame[static_cast<size_t>(mInputCount++)] =
            std::clamp(safeInput, -1.0F, 1.0F);
        if (mInputCount == kSpeechEnhancementFrameSize) {
            const auto started = std::chrono::steady_clock::now();
            const bool processed = mModel.process(mInputFrame.data(), mOutputFrame.data(), mMetadata);
            const auto micros = std::chrono::duration_cast<std::chrono::microseconds>(
                std::chrono::steady_clock::now() - started).count();
            mFrameMicros = static_cast<uint32_t>(std::min<int64_t>(micros, UINT32_MAX));
            if (micros > 16000) ++mDeadlineOverruns;
            mInputCount = 0;
            mOutputIndex = 0;
            if (!processed || mMetadata.abi_version != 1) {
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

    bool available() const { return mAvailable; }
    void resetForSwitch() {
        mModel.resetStreamingState();
        resetStreamingState();
    }

    float activity() const { return mMetadata.activity; }
    void setSuppression(float preference) { mModel.setSuppression(preference); }
    uint32_t takeDeadlineOverruns() { const auto v = mDeadlineOverruns; mDeadlineOverruns = 0; return v; }
    uint32_t frameMicros() const { return mFrameMicros; }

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
        mMetadata = {};
        mFrameMicros = mDeadlineOverruns = 0;
    }

    ShrobonDfMetadata mMetadata{};
    uint32_t mFrameMicros = 0, mDeadlineOverruns = 0;
    std::vector<unsigned char> mModelBytes;
    GtcrnProcessor mModel;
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
        bool speechEqualizerEnabled,
        float boosterGain,
        float leftGain,
        float rightGain,
        float balance,
        float noiseSuppressionLevel,
        float distantVoiceBoost,
        float speechClarityBoost,
        float presenceGainDb,
        float presenceFrequencyHz,
        float lowMidCutDb,
        float lowMidFrequencyHz,
        float outputGainDb,
        int32_t defaultSampleRate,
        int32_t defaultFramesPerBurst,
        int32_t inputDeviceId,
        int32_t outputDeviceId,
        bool communicationRoute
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
            speechEqualizerEnabled,
            boosterGain,
            leftGain,
            rightGain,
            balance,
            noiseSuppressionLevel,
            distantVoiceBoost,
            speechClarityBoost,
            presenceGainDb,
            presenceFrequencyHz,
            lowMidCutDb,
            lowMidFrequencyHz,
            outputGainDb
        );
        mInputLevel.store(0.0F, std::memory_order_relaxed);
        mFeedbackDetected.store(false, std::memory_order_relaxed);
        mEnhancementFailureDetected.store(false, std::memory_order_relaxed);
        mExpectedClose.store(false, std::memory_order_release);
        mMissingInputFrames = mModelFailures = mFeedbackMutes = 0;
        mInferenceOverruns = mCallbackOverruns = mLastInferenceMicros = mLastCallbackMicros = 0;
        mRequestedInputDeviceId = inputDeviceId;
        mRequestedOutputDeviceId = outputDeviceId;
        mCommunicationRoute = communicationRoute;

        const bool hasRequestedRoute = inputDeviceId > 0 || outputDeviceId > 0;
        oboe::Result result = openStreamsLocked(mCommunicationRoute, true);
        bool routeFallback = false;
        if (result != oboe::Result::OK) {
            closeStreamsLocked();
            // A prepared communication route can reject explicit device IDs.
            // The service verifies the actual headset IDs before enabling gain.
            result = openStreamsLocked(true, !mCommunicationRoute);
        }
        if (result != oboe::Result::OK && hasRequestedRoute && !mCommunicationRoute) {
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
        mDspProcessor.setTuning(distantVoiceBoost, speechClarityBoost);
        mDspProcessor.setSpeechTuning(presenceGainDb, presenceFrequencyHz, lowMidCutDb, lowMidFrequencyHz, outputGainDb);
        const bool enhancementAvailable = mSpeechEnhancer.configure(
            mAssetManager,
            mSampleRate
        );
        mClaritySwitch.reset(speechEqualizerEnabled, mSampleRate);
        if (!enhancementAvailable && speechEqualizerEnabled) {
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
        bool speechEqualizerEnabled,
        float boosterGain,
        float leftGain,
        float rightGain,
        float balance,
        float noiseSuppressionLevel,
        float distantVoiceBoost,
        float speechClarityBoost,
        float presenceGainDb,
        float presenceFrequencyHz,
        float lowMidCutDb,
        float lowMidFrequencyHz,
        float outputGainDb
    ) {
        mSettingsMailbox.publish({sanitizeUnitGain(hearingGain), speechEqualizerEnabled ? 1.0F : 0.0F,
            sanitizeBoosterGain(boosterGain), sanitizeUnitGain(leftGain), sanitizeUnitGain(rightGain),
            sanitizeBalance(balance), noiseSuppressionLevel, distantVoiceBoost, speechClarityBoost,
            presenceGainDb, presenceFrequencyHz, lowMidCutDb, lowMidFrequencyHz, outputGainDb});
    }

    int32_t sampleRate() const {
        return mSampleRate;
    }

    int32_t inputDeviceId() const {
        return mActualInputDeviceId;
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

    std::array<jlong, 9> diagnostics() {
        std::lock_guard<std::mutex> lock(mStreamMutex);
        const auto xruns = [](const std::shared_ptr<oboe::AudioStream>& stream) -> jlong {
            if (!stream) return -1;
            const auto result = stream->getXRunCount();
            return result ? result.value() : -1;
        };
        return {mMissingInputFrames.load(), xruns(mInputStream), xruns(mOutputStream),
                mModelFailures.load(), mFeedbackMutes.load(), mInferenceOverruns.load(),
                mCallbackOverruns.load(), mLastInferenceMicros.load(), mLastCallbackMicros.load()};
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
            : std::clamp(numInputFrames, 0, numOutputFrames);
        const auto callbackStarted = std::chrono::steady_clock::now();
        mSettingsMailbox.consume(mActiveSettings);
        mDspProcessor.setTuning(mActiveSettings.maximumVoiceGain, mActiveSettings.voiceTarget);
        mDspProcessor.setSpeechTuning(mActiveSettings.presenceGainDb, mActiveSettings.presenceFrequencyHz, mActiveSettings.lowMidCutDb, mActiveSettings.lowMidFrequencyHz, mActiveSettings.outputGainDb);
        mSpeechEnhancer.setSuppression(mActiveSettings.suppression);
        const float hearingGain = mActiveSettings.hearingGain;
        const float leftVolume = mActiveSettings.left;
        const float rightVolume = mActiveSettings.right;
        const float balance = mActiveSettings.balance;
        const bool speechEqualizerEnabled = mActiveSettings.enabled > 0.5F;
        const float boosterGain = mActiveSettings.booster;
        mMissingInputFrames.fetch_add(static_cast<uint32_t>(numOutputFrames - framesToProcess),
                                     std::memory_order_relaxed);
        const float leftBalanceGain = balance > 0.0F ? 1.0F - balance : 1.0F;
        const float rightBalanceGain = balance < 0.0F ? 1.0F + balance : 1.0F;
        double inputEnergy = 0.0;
        float inputPeak = 0.0F;
        float maximumUnboundedOutput = 0.0F;
        const bool feedbackMuted = mFeedbackMuteFramesRemaining > 0;
        bool modelFailed = mModelFailures.load(std::memory_order_relaxed) > 0;

        for (int32_t frame = 0; frame < numOutputFrames; ++frame) {
            const bool missingInput = frame >= framesToProcess;
            const float inputSample = !missingInput && std::isfinite(input[frame]) ? input[frame] : 0.0F;
            inputEnergy += static_cast<double>(inputSample) * inputSample;
            inputPeak = std::max(inputPeak, std::abs(inputSample));
            const float enhanced = mClaritySwitch.process(
                inputSample, speechEqualizerEnabled,
                [this](float sample) {
                    return mSpeechEnhancer.process(mDspProcessor.conditionInput(sample));
                },
                [this]() {
                    mSpeechEnhancer.resetForSwitch();
                    mDspProcessor.reset();
                }
            );
            const bool enhancementFailed = mSpeechEnhancer.consumeFailureActivated();
            if (mClaritySwitch.enabled() && !modelFailed &&
                (enhancementFailed || !mSpeechEnhancer.available())) {
                modelFailed = true;
                mModelFailures.fetch_add(1, std::memory_order_relaxed);
                mEnhancementFailureDetected.store(true, std::memory_order_release);
                mFadeFrame = 0;
            }
            const float processed = mDspProcessor.processAfterEnhancement(
                enhanced,
                mClaritySwitch.enabled(),
                boosterGain,
                mClaritySwitch.enabled() ? mSpeechEnhancer.activity() : 0.0F,
                hearingGain * std::max(leftVolume * leftBalanceGain, rightVolume * rightBalanceGain)
            );
            const float fade = std::min(
                1.0F,
                static_cast<float>(mFadeFrame + 1) / static_cast<float>(mFadeFrameCount)
            );
            const float leftAdjusted = processed * leftVolume * leftBalanceGain;
            const float rightAdjusted = processed * rightVolume * rightBalanceGain;
            const float leftOutput = leftAdjusted * hearingGain * fade * mClaritySwitch.gain();
            const float rightOutput = rightAdjusted * hearingGain * fade * mClaritySwitch.gain();
            maximumUnboundedOutput = std::max(
                maximumUnboundedOutput,
                std::max(std::abs(leftOutput), std::abs(rightOutput))
            );
            if (mOutputChannelCount >= 2) {
                const int32_t outputIndex = frame * mOutputChannelCount;
                output[outputIndex] = (feedbackMuted || (modelFailed && mClaritySwitch.enabled()) || missingInput) ? 0.0F : limitSample(leftOutput);
                output[outputIndex + 1] = (feedbackMuted || (modelFailed && mClaritySwitch.enabled()) || missingInput) ? 0.0F : limitSample(rightOutput);
                std::fill(
                    output + outputIndex + 2,
                    output + outputIndex + mOutputChannelCount,
                    0.0F
                );
            } else {
                const float monoOutput = (leftOutput + rightOutput) * 0.5F;
                output[frame] = (feedbackMuted || (modelFailed && mClaritySwitch.enabled()) || missingInput) ? 0.0F : limitSample(monoOutput);
            }
            if (!feedbackMuted && !missingInput && mFadeFrame < mFadeFrameCount) ++mFadeFrame;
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
        if (meterLevel < 0.0001F) {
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
        mInferenceOverruns.fetch_add(mSpeechEnhancer.takeDeadlineOverruns(), std::memory_order_relaxed);
        mLastInferenceMicros.store(mSpeechEnhancer.frameMicros(), std::memory_order_relaxed);
        const auto callbackMicros = std::chrono::duration_cast<std::chrono::microseconds>(
            std::chrono::steady_clock::now() - callbackStarted).count();
        mLastCallbackMicros.store(static_cast<uint32_t>(callbackMicros), std::memory_order_relaxed);
        if (callbackMicros > static_cast<int64_t>(numOutputFrames) * 1000000 / std::max(mSampleRate, 1))
            mCallbackOverruns.fetch_add(1, std::memory_order_relaxed);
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
        mFeedbackMutes.fetch_add(1, std::memory_order_relaxed);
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
            ->setUsage(mCommunicationRoute ? oboe::Usage::VoiceCommunication
                                          : oboe::Usage::AssistanceAccessibility)
            ->setContentType(oboe::ContentType::Speech)
            ->setDataCallback(this)
            ->setErrorCallback(this);
        outputBuilder.setChannelConversionAllowed(true);
        if (useRequestedDevices && mRequestedOutputDeviceId > 0) {
            outputBuilder.setDeviceId(mRequestedOutputDeviceId);
        }

        oboe::Result result = outputBuilder.openStream(mOutputStream);
        if (result != oboe::Result::OK) {
            __android_log_print(ANDROID_LOG_WARN, "Shrobon-native-route",
                "output open failed result=%s communication=%d device=%d",
                oboe::convertToText(result), mCommunicationRoute, mRequestedOutputDeviceId);
            return result;
        }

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
            ->setBufferCapacityInFrames(mOutputStream->getBufferCapacityInFrames() * 2);
        if (useRequestedDevices && mRequestedInputDeviceId > 0) {
            inputBuilder.setDeviceId(mRequestedInputDeviceId);
        }

        result = inputBuilder.openStream(mInputStream);
        if (result != oboe::Result::OK) {
            mLastOpenFailureWasInput = true;
            __android_log_print(ANDROID_LOG_WARN, "Shrobon-native-route",
                "input open failed result=%s communication=%d device=%d rate=%d",
                oboe::convertToText(result), mCommunicationRoute, mRequestedInputDeviceId, mSampleRate);
            return result;
        }
        mActualInputDeviceId = mInputStream->getDeviceId();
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
    SpeechClaritySwitch mClaritySwitch;
    SpeechEnhancer mSpeechEnhancer;
    DspMailbox mSettingsMailbox;
    DspSettings mActiveSettings;
    std::atomic<uint32_t> mMissingInputFrames{0}, mModelFailures{0}, mFeedbackMutes{0};
    std::atomic<uint32_t> mInferenceOverruns{0}, mCallbackOverruns{0};
    std::atomic<uint32_t> mLastInferenceMicros{0}, mLastCallbackMicros{0};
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
    bool mCommunicationRoute = false;
    int32_t mActualInputDeviceId = 0;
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
    jboolean speechEqualizerEnabled,
    jfloat boosterGain,
    jfloat leftGain,
    jfloat rightGain,
    jfloat balance,
    jfloat noiseSuppressionLevel,
    jfloat distantVoiceBoost,
    jfloat speechClarityBoost,
    jfloat presenceGainDb,
    jfloat presenceFrequencyHz,
    jfloat lowMidCutDb,
    jfloat lowMidFrequencyHz,
    jfloat outputGainDb,
    jint defaultSampleRate,
    jint defaultFramesPerBurst,
    jint inputDeviceId,
    jint outputDeviceId,
    jboolean communicationRoute
) {
    auto *engine = engineFromHandle(handle);
    return engine == nullptr
        ? kStartStreamError
        : engine->startEngine(
            hearingGain,
            speechEqualizerEnabled == JNI_TRUE,
            boosterGain,
            leftGain,
            rightGain,
            balance,
            noiseSuppressionLevel,
            distantVoiceBoost,
            speechClarityBoost,
            presenceGainDb,
            presenceFrequencyHz,
            lowMidCutDb,
            lowMidFrequencyHz,
            outputGainDb,
            defaultSampleRate,
            defaultFramesPerBurst,
            inputDeviceId,
            outputDeviceId,
            communicationRoute == JNI_TRUE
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
    jboolean speechEqualizerEnabled,
    jfloat boosterGain,
    jfloat leftGain,
    jfloat rightGain,
    jfloat balance,
    jfloat noiseSuppressionLevel,
    jfloat distantVoiceBoost,
    jfloat speechClarityBoost,
    jfloat presenceGainDb,
    jfloat presenceFrequencyHz,
    jfloat lowMidCutDb,
    jfloat lowMidFrequencyHz,
    jfloat outputGainDb
) {
    auto *engine = engineFromHandle(handle);
    if (engine != nullptr) {
        engine->setDspConfiguration(
            hearingGain,
            speechEqualizerEnabled == JNI_TRUE,
            boosterGain,
            leftGain,
            rightGain,
            balance,
            noiseSuppressionLevel,
            distantVoiceBoost,
            speechClarityBoost,
            presenceGainDb,
            presenceFrequencyHz,
            lowMidCutDb,
            lowMidFrequencyHz,
            outputGainDb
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

extern "C" JNIEXPORT jlongArray JNICALL
Java_com_shrobon_audio_NativeAudioEngine_nativeGetDiagnostics(JNIEnv *env, jobject, jlong handle) {
    auto *engine = engineFromHandle(handle);
    if (engine == nullptr) return nullptr;
    const auto values = engine->diagnostics();
    auto result = env->NewLongArray(static_cast<jsize>(values.size()));
    if (result != nullptr) env->SetLongArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}
