#pragma once

#include <algorithm>
#include <cmath>
#include <cstddef>

namespace shrobon {

class NiraVoiceLeveler {
public:
    void reset() { mGain = 1.0F; }

    void process(float *samples, std::size_t count, float retainedVoiceBand) {
        if (!samples || count == 0) return;
        double power = 0.0;
        float peak = 0.0F;
        bool valid = std::isfinite(retainedVoiceBand);
        for (std::size_t i = 0; i < count; ++i) {
            if (!std::isfinite(samples[i])) {
                samples[i] = 0.0F;
                valid = false;
            }
            power += static_cast<double>(samples[i]) * samples[i];
            peak = std::max(peak, std::abs(samples[i]));
        }
        if (!valid) {
            reset();
            return;
        }
        const float rms = static_cast<float>(std::sqrt(power / count));
        const float levelEvidence = std::clamp((rms - 0.000015F) / 0.000135F, 0.0F, 1.0F);
        const float evidence = std::clamp((retainedVoiceBand - 0.15F) / 0.45F, 0.0F, 1.0F) * levelEvidence;
        const float desired = std::clamp(0.05F / std::max(rms, 0.0001F), 1.0F, 2.0F);
        const float headroom = std::max(1.0F, 0.75F / std::max(peak * 3.0F, 0.0001F));
        const float target = std::min(1.0F + evidence * (desired - 1.0F), headroom);
        const float rate = target > mGain ? 0.153518F : 0.393469F;
        const float next = mGain + rate * (target - mGain);
        const float previous = std::min(mGain, headroom);
        for (std::size_t i = 0; i < count; ++i) {
            const float fraction = static_cast<float>(i + 1) / static_cast<float>(count);
            samples[i] *= previous + fraction * (std::min(next, headroom) - previous);
        }
        mGain = std::min(next, headroom);
    }

    float gain() const { return mGain; }

private:
    float mGain = 1.0F;
};

}
