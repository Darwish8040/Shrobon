#include "NiraVoiceLeveler.h"
#include "HearingDsp.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cmath>
#include <cstddef>
#include <iostream>
#include <limits>
#include <string>

#ifdef NDEBUG
#error Nira voice leveler tests require assertions
#endif

namespace {

constexpr std::size_t Hop = 480;
constexpr float Pi = 3.14159265358979323846F;
using Frame = std::array<float, Hop>;
using shrobon::NiraVoiceLeveler;

Frame tone(float amplitude) {
    Frame frame{};
    for (std::size_t i = 0; i < frame.size(); ++i)
        frame[i] = amplitude * std::sin(2.0F * Pi * 200.0F * static_cast<float>(i) / 48000.0F);
    return frame;
}

float rms(const Frame &frame) {
    double power = 0.0;
    for (float sample : frame) power += static_cast<double>(sample) * sample;
    return static_cast<float>(std::sqrt(power / frame.size()));
}

void settle(NiraVoiceLeveler &leveler, float amplitude, float retained, int frames = 50) {
    const auto input = tone(amplitude);
    for (int frame = 0; frame < frames; ++frame) {
        auto output = input;
        leveler.process(output.data(), output.size(), retained);
        assert(std::all_of(output.begin(), output.end(), [](float value) { return std::isfinite(value); }));
        assert(leveler.gain() >= 1.0F && leveler.gain() <= 2.0F);
    }
}

void quietVoiceReachesBoundedGainAfterHalfASecond() {
    NiraVoiceLeveler leveler;
    const auto input = tone(0.005F * std::sqrt(2.0F));
    assert(std::abs(rms(input) - 0.005F) < 1.0e-6F);
    settle(leveler, 0.005F * std::sqrt(2.0F), 0.9F);
    assert(leveler.gain() > 1.99F && leveler.gain() <= 2.0F);
    auto output = input;
    leveler.process(output.data(), output.size(), 0.9F);
    assert(rms(output) > 1.99F * rms(input));
    assert(rms(output) <= 2.0001F * rms(input));
    leveler.reset();
    assert(leveler.gain() == 1.0F);
}

void retentionMappingAndRmsTarget() {
    NiraVoiceLeveler belowThreshold, midpoint, fullEvidence, targetLimited;
    settle(belowThreshold, 0.005F * std::sqrt(2.0F), 0.15F);
    settle(midpoint, 0.005F * std::sqrt(2.0F), 0.375F);
    settle(fullEvidence, 0.005F * std::sqrt(2.0F), 0.6F);
    settle(targetLimited, 0.04F * std::sqrt(2.0F), 0.9F);
    assert(belowThreshold.gain() == 1.0F);
    assert(std::abs(midpoint.gain() - 1.5F) < 0.001F);
    assert(fullEvidence.gain() > 1.99F);
    auto output = tone(0.04F * std::sqrt(2.0F));
    targetLimited.process(output.data(), output.size(), 0.9F);
    assert(std::abs(rms(output) - 0.05F) < 0.0001F);
}

void unretainedNoiseAndLowSuppressionStayAtUnity() {
    Frame noise{};
    for (std::size_t i = 0; i < noise.size(); ++i)
        noise[i] = 0.005F * static_cast<float>(static_cast<int>((i * 73 + 19) % 101) - 50) / 50.0F;
    for (float retained : {0.0F, 0.1F, 0.15F}) {
        NiraVoiceLeveler leveler;
        for (int frame = 0; frame < 100; ++frame) {
            auto output = noise;
            leveler.process(output.data(), output.size(), retained);
            assert(leveler.gain() == 1.0F);
            assert(output == noise);
        }
    }
    NiraVoiceLeveler nearSilence;
    const auto quiet = tone(0.00001F * std::sqrt(2.0F));
    assert(rms(quiet) > 0.0F && rms(quiet) < 0.000015F);
    for (int frame = 0; frame < 100; ++frame) {
        auto output = quiet;
        nearSilence.process(output.data(), output.size(), 0.9F);
        assert(nearSilence.gain() == 1.0F);
        assert(output == quiet);
    }
}

void unretainedSilenceRemainsExactZero() {
    NiraVoiceLeveler leveler;
    Frame silence{};
    for (int frame = 0; frame < 100; ++frame) {
        leveler.process(silence.data(), silence.size(), 0.0F);
        assert(leveler.gain() == 1.0F);
        for (float sample : silence) assert(sample == 0.0F);
    }
    settle(leveler, 0.005F * std::sqrt(2.0F), 0.9F);
    for (int frame = 0; frame < 20; ++frame) {
        leveler.process(silence.data(), silence.size(), 0.0F);
        for (float sample : silence) assert(sample == 0.0F);
    }
    assert(std::abs(leveler.gain() - 1.0F) < 0.001F);
}

void loudVoiceHasNoAdditionalGain() {
    NiraVoiceLeveler leveler;
    const auto input = tone(0.3F);
    for (int frame = 0; frame < 50; ++frame) {
        auto output = input;
        leveler.process(output.data(), output.size(), 0.9F);
        assert(leveler.gain() == 1.0F);
        assert(output == input);
    }
}

void headroomProtectsTheThreeTimesSliderAndExistingLimiter() {
    NiraVoiceLeveler leveler;
    settle(leveler, 0.005F * std::sqrt(2.0F), 0.9F);
    for (float amplitude : {0.2F, 0.3F, 0.4F}) {
        const auto input = tone(amplitude);
        auto output = input;
        leveler.process(output.data(), output.size(), 0.9F);
        int baselineClipped = 0, leveledClipped = 0;
        for (std::size_t i = 0; i < output.size(); ++i) {
            const float baseline = input[i] * 3.0F;
            const float boosted = output[i] * 3.0F;
            if (std::abs(baseline) > shrobon::kLimiterCeiling) ++baselineClipped;
            if (std::abs(boosted) > shrobon::kLimiterCeiling) ++leveledClipped;
            if (amplitude == 0.2F) assert(std::abs(boosted) <= 0.75001F);
            const float limited = shrobon::limitSample(boosted);
            assert(std::isfinite(limited));
            assert(std::abs(limited) <= 0.85F);
        }
        assert(leveledClipped <= baselineClipped);
        if (amplitude == 0.2F) assert(leveler.gain() <= 1.25001F);
        if (amplitude >= 0.3F) assert(leveler.gain() == 1.0F);
    }
}

void tinyConsonantSamplesAreNotGated() {
    NiraVoiceLeveler leveler;
    Frame input{};
    for (std::size_t i = 0; i < input.size(); ++i)
        input[i] = (i % 2 == 0 ? 1.0F : -1.0F) * (1.0e-9F + static_cast<float>(i % 17) * 1.0e-10F);
    for (int frame = 0; frame < 50; ++frame) {
        auto output = input;
        leveler.process(output.data(), output.size(), 0.9F);
        for (std::size_t i = 0; i < output.size(); ++i) {
            assert(std::isfinite(output[i]) && output[i] != 0.0F);
            assert(std::signbit(output[i]) == std::signbit(input[i]));
            assert(std::abs(output[i]) >= std::abs(input[i]));
            assert(std::abs(output[i]) <= 2.0001F * std::abs(input[i]));
        }
    }
}

void malformedSamplesProduceFiniteOutputAndResetGain() {
    for (float malformed : {std::numeric_limits<float>::quiet_NaN(),
                            std::numeric_limits<float>::infinity(),
                            -std::numeric_limits<float>::infinity()}) {
        NiraVoiceLeveler leveler;
        settle(leveler, 0.005F * std::sqrt(2.0F), 0.9F);
        auto output = tone(0.005F * std::sqrt(2.0F));
        output[123] = malformed;
        leveler.process(output.data(), output.size(), 0.9F);
        assert(std::all_of(output.begin(), output.end(), [](float value) { return std::isfinite(value); }));
        assert(output[123] == 0.0F);
        assert(leveler.gain() == 1.0F);
    }
}

void malformedRetentionResetsGain() {
    for (float malformed : {std::numeric_limits<float>::quiet_NaN(),
                            std::numeric_limits<float>::infinity(),
                            -std::numeric_limits<float>::infinity()}) {
        NiraVoiceLeveler leveler;
        settle(leveler, 0.005F * std::sqrt(2.0F), 0.9F);
        auto output = tone(0.005F * std::sqrt(2.0F));
        leveler.process(output.data(), output.size(), malformed);
        assert(std::all_of(output.begin(), output.end(), [](float value) { return std::isfinite(value); }));
        assert(leveler.gain() == 1.0F);
    }
}

void lostEvidenceReleasesWithinTwoHundredMillisecondsWithoutGainSteps() {
    NiraVoiceLeveler leveler;
    const auto input = tone(0.005F * std::sqrt(2.0F));
    float previousGain = 1.0F;
    float previousInput = input.back();
    float previousOutput = previousInput;
    for (int frame = 0; frame < 70; ++frame) {
        auto output = input;
        leveler.process(output.data(), output.size(), frame < 50 ? 0.9F : 0.0F);
        for (std::size_t i = 0; i < output.size(); ++i) {
            if (std::abs(input[i]) > 0.0001F) {
                const float gain = output[i] / input[i];
                assert(gain >= 0.99999F && gain <= 2.00001F);
                assert(std::abs(gain - previousGain) <= 0.0021F);
                previousGain = gain;
            }
            const float changeLimit = 2.0F * std::abs(input[i] - previousInput) + 0.00001F;
            assert(std::abs(output[i] - previousOutput) <= changeLimit);
            previousInput = input[i];
            previousOutput = output[i];
        }
        if (frame == 49) assert(leveler.gain() > 1.99F);
        if (frame >= 50) assert(leveler.gain() <= 2.0F);
    }
    assert(std::abs(leveler.gain() - 1.0F) < 0.001F);
    assert(std::abs(previousGain - 1.0F) < 0.001F);
}

struct Test {
    const char *name;
    void (*run)();
};

constexpr Test Tests[] = {
    {"quiet_voice", quietVoiceReachesBoundedGainAfterHalfASecond},
    {"retention_and_target", retentionMappingAndRmsTarget},
    {"unretained_noise", unretainedNoiseAndLowSuppressionStayAtUnity},
    {"silence", unretainedSilenceRemainsExactZero},
    {"loud_voice", loudVoiceHasNoAdditionalGain},
    {"headroom", headroomProtectsTheThreeTimesSliderAndExistingLimiter},
    {"tiny_consonants", tinyConsonantSamplesAreNotGated},
    {"malformed_samples", malformedSamplesProduceFiniteOutputAndResetGain},
    {"malformed_retention", malformedRetentionResetsGain},
    {"evidence_release", lostEvidenceReleasesWithinTwoHundredMillisecondsWithoutGainSteps},
};

}

int main(int argc, char **argv) {
    bool selected = false;
    for (const auto &test : Tests) {
        if (argc > 1 && std::string(argv[1]) != test.name) continue;
        selected = true;
        test.run();
        std::cout << test.name << " passed\n";
    }
    if (!selected) {
        std::cerr << "Unknown Nira voice leveler test\n";
        return 1;
    }
    return 0;
}
