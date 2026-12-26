#pragma once

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <cstring>

namespace shrobon {

class NiraSourceResampler {
public:
    explicit NiraSourceResampler(bool down)
        : mFactor(down ? 2.0 / 3.0 : 1.5), mInputCount(down ? 480 : 320),
          mOutputCount(down ? 320 : 480), mOffset(down ? 37 : 28) {
        uint64_t bits = 0x400921fb54442d16ULL;
        double pi;
        std::memcpy(&pi, &bits, sizeof(pi));
        const double norm = 1.0 / bessel(6.0);
        const double reciprocal = 1.0 / (Wing - 1);
        mImpulse[0] = 0.9F;
        for (int i = 1; i < Wing; ++i) {
            const double x = (static_cast<double>(i) * pi) / Grid;
            const double u = reciprocal * static_cast<double>(i);
            const double window = norm * bessel(std::sqrt(std::max(0.0, std::fma(-u, u, 1.0))) * 6.0);
            mImpulse[i] = static_cast<float>(window * std::sin((x + x) * 0.45) / x);
        }
        reset();
    }

    void reset() {
        mInput.fill(0.0F);
        mCarry.fill(0.0F);
        mRead = mOffset;
        mTime = static_cast<double>(mOffset);
        mCarryCount = 0;
        mFirst = true;
    }

    bool process(const float *input, float *output) {
        if (!input || !output || mRead + mInputCount > static_cast<int>(mInput.size())) return false;
        if (!std::all_of(input, input + mInputCount, [](float value) { return std::isfinite(value); })) return false;
        std::copy_n(input, mInputCount, mInput.data() + mRead);
        mRead += mInputCount;
        const int count = mRead - 2 * mOffset;
        if (count <= 0) return false;
        const double end = mTime + static_cast<double>(count);
        const double delta = 1.0 / mFactor;
        const float gain = mFactor < 1.0 ? static_cast<float>(mFactor) : 1.0F;
        int generated = 0;
        while (mTime < end) {
            if (generated >= static_cast<int>(mGenerated.size())) return false;
            const int position = static_cast<int>(mTime);
            const double phase = mTime - std::floor(mTime);
            const float left = wing(position, phase, -1);
            const float right = wing(position + 1, 1.0 - phase, 1);
            mGenerated[generated++] = (left + right) * gain;
            mTime += delta;
        }
        mTime -= static_cast<double>(count);
        int current = mOffset + count;
        const int creep = static_cast<int>(mTime) - mOffset;
        mTime -= static_cast<double>(creep);
        current += creep;
        const int start = current - mOffset;
        const int reuse = mRead - start;
        if (start < 0 || reuse < 0 || start + reuse > static_cast<int>(mInput.size())) return false;
        std::memmove(mInput.data(), mInput.data() + start, static_cast<size_t>(reuse) * sizeof(float));
        mRead = reuse;
        if (mCarryCount + generated > static_cast<int>(mPending.size())) return false;
        std::copy_n(mCarry.data(), mCarryCount, mPending.data());
        std::copy_n(mGenerated.data(), generated, mPending.data() + mCarryCount);
        int used = mOutputCount;
        const int pending = mCarryCount + generated;
        if (mFirst) {
            if (generated < 1 || generated > mOutputCount + 1) return false;
            const int zeros = mOutputCount - generated + 1;
            std::fill_n(output, zeros, 0.0F);
            std::copy_n(mPending.data(), generated - 1, output + zeros);
            used = generated - 1;
            mFirst = false;
        } else {
            if (pending < mOutputCount) return false;
            std::copy_n(mPending.data(), mOutputCount, output);
        }
        mCarryCount = pending - used;
        if (mCarryCount < 0 || mCarryCount > static_cast<int>(mCarry.size())) return false;
        std::copy_n(mPending.data() + used, mCarryCount, mCarry.data());
        return std::all_of(output, output + mOutputCount, [](float value) { return std::isfinite(value); });
    }

private:
    static constexpr int Grid = 4096;
    static constexpr int Wing = Grid * 17;

    static double bessel(double x) {
        const double half = x * 0.5;
        double term = 1.0, total = 1.0;
        int k = 1;
        while (true) {
            const double ratio = half / k;
            term *= ratio * ratio;
            total += term;
            if (term < total * 1.0e-21) return total;
            ++k;
        }
    }

    float wing(int position, double phase, int increment) const {
        const double step = std::min(mFactor * Grid, static_cast<double>(Grid));
        const int end = Wing - (increment == 1 ? 1 : 0);
        float total = 0.0F;
        if (mFactor >= 1.0) {
            int at = static_cast<int>(phase * Grid);
            if (increment == 1 && phase * Grid == 0.0) at += Grid;
            while (at < end) {
                const float product = mImpulse[at] * mInput[position];
                total += product;
                at += Grid;
                position += increment;
            }
        } else {
            double at = phase * step;
            if (increment == 1 && phase == 0.0) at += step;
            while (static_cast<int>(at) < end) {
                const float product = mImpulse[static_cast<int>(at)] * mInput[position];
                total += product;
                at += step;
                position += increment;
            }
        }
        return total;
    }

    double mFactor;
    int mInputCount, mOutputCount, mOffset;
    std::array<float, Wing> mImpulse{};
    std::array<float, 4133> mInput{};
    std::array<float, 1024> mGenerated{}, mPending{};
    std::array<float, 64> mCarry{};
    int mRead = 0, mCarryCount = 0;
    double mTime = 0.0;
    bool mFirst = true;
};

}
