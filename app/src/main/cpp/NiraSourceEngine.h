#pragma once

#include "NiraSourceDsp.h"
#include "NiraSourceModel.h"
#include "NiraSourceResampler.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>

namespace shrobon {

class NiraSourceEngine {
public:
    static constexpr int Hop = 480;

    bool configure(const uint8_t *bytes, size_t length) {
        mReady = mModel.configure(bytes, length);
        reset();
        return mReady;
    }

    void release() {
        mReady = false;
        mModel.release();
        reset();
    }

    void reset() {
        mModel.reset();
        mDsp.reset();
        mDown.reset();
        mUp.reset();
        mInput.fill(0.0F);
        mPending.fill(0.0F);
        mPendingInputPower.fill(0.0F);
        mPendingRetainedPower.fill(0.0F);
        mInputCount = 0;
        mPendingCount = 320;
        mRetainedVoiceBand = 0.0F;
    }

    float retainedVoiceBand() const { return mRetainedVoiceBand; }

    bool process(const float *input, float *output, float strengthPercent) {
        if (!input || !output) return false;
        std::fill_n(output, Hop, 0.0F);
        if (!mReady || !std::isfinite(strengthPercent) || strengthPercent < 0.0F || strengthPercent > 100.0F) return false;
        std::array<float, Hop> safe{};
        for (int i = 0; i < Hop; ++i) {
            if (!std::isfinite(input[i])) return fail();
            safe[i] = input[i];
        }
        std::array<float, 320> down{};
        if (!mDown.process(safe.data(), down.data())) return fail();
        int consumed = 0;
        while (consumed < 320) {
            const int count = std::min(320 - consumed, static_cast<int>(NiraSourceDsp::Hop) - mInputCount);
            std::copy_n(down.data() + consumed, count, mInput.data() + mInputCount);
            consumed += count;
            mInputCount += count;
            if (mInputCount != NiraSourceDsp::Hop) continue;
            if (!mDsp.analyze(mInput.data(), mFeatures.data(), mSpectralFeatures.data()) ||
                !mModel.run(mFeatures.data(), mSpectralFeatures.data(), mGains.data(), mCoefficients.data()) ||
                !mDsp.synthesize(mGains.data(), mCoefficients.data(), strengthPercent, mEnhanced.data())) return fail();
            double inputPower = 0.0, retainedPower = 0.0;
            for (int bin = 6; bin <= 120; ++bin) {
                const double real = mSpectralFeatures[bin * 2];
                const double imaginary = mSpectralFeatures[bin * 2 + 1];
                const double power = real * real + imaginary * imaginary;
                const double gain = std::clamp(mGains[bin], 0.0F, 1.0F);
                inputPower += power;
                retainedPower += power * gain * gain;
            }
            if (mPendingCount + static_cast<int>(NiraSourceDsp::Hop) > static_cast<int>(mPending.size())) return fail();
            std::copy(mEnhanced.begin(), mEnhanced.end(), mPending.data() + mPendingCount);
            std::fill_n(mPendingInputPower.data() + mPendingCount, NiraSourceDsp::Hop, static_cast<float>(inputPower));
            std::fill_n(mPendingRetainedPower.data() + mPendingCount, NiraSourceDsp::Hop, static_cast<float>(retainedPower));
            mPendingCount += NiraSourceDsp::Hop;
            mInputCount = 0;
        }
        if (mPendingCount < 320) return fail();
        std::array<float, 320> upInput{};
        std::copy_n(mPending.data(), 320, upInput.data());
        double retained = 0.0, original = 0.0;
        for (int i = 0; i < 320; ++i) {
            retained += mPendingRetainedPower[i];
            original += mPendingInputPower[i];
        }
        mRetainedVoiceBand = original > 1e-12 ? static_cast<float>(retained / original) : 0.0F;
        mPendingCount -= 320;
        std::move(mPending.begin() + 320, mPending.begin() + 320 + mPendingCount, mPending.begin());
        std::move(mPendingInputPower.begin() + 320, mPendingInputPower.begin() + 320 + mPendingCount, mPendingInputPower.begin());
        std::move(mPendingRetainedPower.begin() + 320, mPendingRetainedPower.begin() + 320 + mPendingCount, mPendingRetainedPower.begin());
        if (!mUp.process(upInput.data(), output)) {
            std::fill_n(output, Hop, 0.0F);
            return fail();
        }
        for (int i = 0; i < Hop; ++i) output[i] = std::clamp(output[i], -1.0F, 1.0F);
        return true;
    }

private:
    bool fail() {
        mReady = false;
        return false;
    }

    NiraSourceModel mModel;
    NiraSourceDsp mDsp;
    NiraSourceResampler mDown{true}, mUp{false};
    std::array<float, NiraSourceDsp::Hop> mInput{}, mEnhanced{};
    std::array<float, 2048> mPending{};
    std::array<float, 2048> mPendingInputPower{}, mPendingRetainedPower{};
    std::array<float, NiraSourceDsp::Bins> mFeatures{}, mGains{};
    std::array<float, NiraSourceDsp::DfBins * 2> mSpectralFeatures{};
    std::array<float, NiraSourceDsp::DfBins * 5 * 2> mCoefficients{};
    int mInputCount = 0, mPendingCount = 320;
    bool mReady = false;
    float mRetainedVoiceBand = 0.0F;
};

}
