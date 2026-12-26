#pragma once

// Each normalized 480-sample hop requires one analyze then one synthesize.
// Failure resets streaming state and silences output. Keep fast-math and FP contraction off.

#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>

namespace shrobon {

class NiraSourceDsp {
public:
    static constexpr std::size_t Hop = 480;
    static constexpr std::size_t Bins = 481;
    static constexpr std::size_t DfBins = 150;

    NiraSourceDsp() noexcept {
        constexpr double pi = 3.141592653589793238462643383279502884;
        for (std::size_t n = 0; n < Frame; ++n) {
            const double inner = std::sin(static_cast<double>(n) * (pi / Frame));
            window_[n] = static_cast<float>(std::sin((pi / 2.0) * (inner * inner)));
            const double angle = (2.0 * pi * static_cast<double>(n)) / Frame;
            twiddles_[n] = {std::cos(angle), std::sin(angle)};
        }
        reset();
    }

    void reset() noexcept {
        previousHop_.fill(0.0F);
        pcmFrame_.fill(0.0F);
        energies_.fill(0.0F);
        energies_[0] = 1.0F;
        energyHead_ = 0;
        energyCount_ = 1;
        energyCounter_ = 1;
        energyTotal_ = 1.0F;
        spectrum_.fill({0.0F, 0.0F});
        masked_.fill({0.0F, 0.0F});
        filtered_.fill({0.0F, 0.0F});
        history_.fill({0.0F, 0.0F});
        fftInput_.fill({0.0, 0.0});
        fftOutput_.fill({0.0, 0.0});
        erb_.fill(0.0F);
        spec_.fill(0.0F);
        synthesis_.fill(0.0F);
        tail_.fill(0.0F);
        pending_ = false;
    }

    bool analyze(const float* normalizedHop, float* featErb481, float* featSpec300) noexcept {
        if (pending_ || normalizedHop == nullptr || featErb481 == nullptr || featSpec300 == nullptr) {
            return failAnalyze(featErb481, featSpec300);
        }
        for (std::size_t n = 0; n < Hop; ++n) {
            if (!std::isfinite(normalizedHop[n])) {
                return failAnalyze(featErb481, featSpec300);
            }
            pcmFrame_[n] = previousHop_[n];
            pcmFrame_[Hop + n] = std::clamp(normalizedHop[n], -1.0F, 32767.0F / PcmScale) * PcmScale;
        }
        float squaredSum = 0.0F;
        for (std::size_t n = 0; n < Frame; ++n) {
            const float squared = pcmFrame_[n] * pcmFrame_[n];
            squaredSum = squaredSum + squared;
            const float windowed = pcmFrame_[n] * window_[n];
            fftInput_[n] = {static_cast<double>(windowed), 0.0};
        }
        const float scaledSum = static_cast<float>(static_cast<double>(squaredSum) / 4000000.0);
        const float energy = scaledSum / static_cast<float>(Frame);
        if (energy >= 2.5e-5F) {
            pushEnergy(energy);
        }
        const float mean = energyTotal_ / static_cast<float>(energyCount_);
        const float gain = 1.0F / std::sqrt(mean);
        if (!std::isfinite(gain)) {
            return failAnalyze(featErb481, featSpec300);
        }
        fft(fftOutput_.data(), fftInput_.data(), 1, Frame, false);
        for (std::size_t k = 0; k < Bins; ++k) {
            spectrum_[k] = {static_cast<float>(fftOutput_[k].real),
                            k == 0 || k == Hop ? 0.0F : static_cast<float>(fftOutput_[k].imag)};
            const float real = spectrum_[k].real * gain;
            const float imag = spectrum_[k].imag * gain;
            const double magnitude = static_cast<double>(std::hypot(real, imag));
            const double power = magnitude * magnitude;
            erb_[k] = static_cast<float>(10.0 * std::log(power + static_cast<double>(1.0e-9F)));
            if (!finite(spectrum_[k]) || !std::isfinite(erb_[k])) {
                return failAnalyze(featErb481, featSpec300);
            }
            if (k < DfBins) {
                spec_[2 * k] = real;
                spec_[2 * k + 1] = imag;
                if (!std::isfinite(real) || !std::isfinite(imag)) {
                    return failAnalyze(featErb481, featSpec300);
                }
            }
        }
        std::copy_n(pcmFrame_.data() + Hop, Hop, previousHop_.data());
        std::copy(erb_.begin(), erb_.end(), featErb481);
        std::copy(spec_.begin(), spec_.end(), featSpec300);
        pending_ = true;
        return true;
    }

    bool synthesize(const float* gains481, const float* coefficients1500,
                    float strengthPercent, float* outputHop480) noexcept {
        if (!pending_ || gains481 == nullptr || coefficients1500 == nullptr || outputHop480 == nullptr
            || !std::isfinite(strengthPercent)) {
            return failSynthesize(outputHop480);
        }
        for (std::size_t k = 0; k < Bins; ++k) {
            if (!std::isfinite(gains481[k])) {
                return failSynthesize(outputHop480);
            }
        }
        for (std::size_t n = 0; n < Order * DfBins * 2; ++n) {
            if (!std::isfinite(coefficients1500[n])) {
                return failSynthesize(outputHop480);
            }
        }
        const float alpha = strengthPercent / 100.0F;
        const float dry = (100.0F - strengthPercent) / 100.0F;
        for (std::size_t k = 0; k < Bins; ++k) {
            float gain = gains481[k];
            if (strengthPercent < 99.99999237060546875F) {
                const double product = static_cast<double>(gain) * static_cast<double>(alpha);
                gain = static_cast<float>(product + static_cast<double>(dry));
            }
            masked_[k] = {spectrum_[k].real * gain, spectrum_[k].imag * gain};
            if (!finite(masked_[k])) {
                return failSynthesize(outputHop480);
            }
        }
        for (std::size_t k = 0; k < Bins; ++k) {
            Complex candidate = masked_[k];
            if (k < DfBins) {
                candidate = {0.0F, 0.0F};
                for (std::size_t j = 0; j < Order; ++j) {
                    const Complex value = j + 1 < Order ? history_[j * DfBins + k] : masked_[k];
                    const std::size_t offset = 2 * (j * DfBins + k);
                    const Complex coefficient = {coefficients1500[offset], coefficients1500[offset + 1]};
                    const Complex product = multiply(value, coefficient);
                    candidate.real = candidate.real + product.real;
                    candidate.imag = candidate.imag + product.imag;
                }
            }
            const Complex original = multiply(masked_[k], {dry, 0.0F});
            const Complex enhanced = multiply(candidate, {alpha, 0.0F});
            filtered_[k] = {original.real + enhanced.real, original.imag + enhanced.imag};
            if (!finite(filtered_[k])) {
                return failSynthesize(outputHop480);
            }
        }
        fftInput_[0] = {static_cast<double>(filtered_[0].real), 0.0};
        fftInput_[Hop] = {static_cast<double>(filtered_[Hop].real), 0.0};
        for (std::size_t k = 1; k < Hop; ++k) {
            fftInput_[k] = {static_cast<double>(filtered_[k].real), static_cast<double>(filtered_[k].imag)};
            fftInput_[Frame - k] = {static_cast<double>(filtered_[k].real), -static_cast<double>(filtered_[k].imag)};
        }
        fft(fftOutput_.data(), fftInput_.data(), 1, Frame, true);
        for (std::size_t n = 0; n < Frame; ++n) {
            const float raw = static_cast<float>(fftOutput_[n].real);
            const float normalized = raw * (1.0F / static_cast<float>(Frame));
            synthesis_[n] = normalized * window_[n];
            if (!std::isfinite(synthesis_[n])) {
                return failSynthesize(outputHop480);
            }
        }
        for (std::size_t n = 0; n < Hop; ++n) {
            const float combined = tail_[n] + synthesis_[n];
            const float normalized = combined / PcmScale;
            if (!std::isfinite(normalized)) {
                return failSynthesize(outputHop480);
            }
            outputHop480[n] = std::clamp(normalized, -1.0F, 1.0F);
        }
        for (std::size_t j = 0; j + 2 < Order; ++j) {
            for (std::size_t k = 0; k < DfBins; ++k) {
                history_[j * DfBins + k] = history_[(j + 1) * DfBins + k];
            }
        }
        std::copy_n(masked_.data(), DfBins, history_.data() + (Order - 2) * DfBins);
        std::copy_n(synthesis_.data() + Hop, Hop, tail_.data());
        pending_ = false;
        return true;
    }

private:
    static constexpr std::size_t Frame = 2 * Hop;
    static constexpr std::size_t Order = 5;
    static constexpr std::size_t EnergyCapacity = 200;
    static constexpr float PcmScale = 32768.0F;

    struct Complex {
        float real;
        float imag;
    };

    struct FftComplex {
        double real;
        double imag;
    };

    static bool finite(Complex value) noexcept {
        return std::isfinite(value.real) && std::isfinite(value.imag);
    }

    static Complex multiply(Complex left, Complex right) noexcept {
        const float rr = left.real * right.real;
        const float ii = left.imag * right.imag;
        const float ri = left.real * right.imag;
        const float ir = left.imag * right.real;
        return {rr - ii, ri + ir};
    }

    void fft(FftComplex* output, const FftComplex* input, std::size_t stride,
             std::size_t size, bool inverse) const noexcept {
        if (size == 1) {
            output[0] = input[0];
            return;
        }
        const std::size_t radix = size % 2 == 0 ? 2 : (size % 3 == 0 ? 3 : 5);
        const std::size_t width = size / radix;
        for (std::size_t branch = 0; branch < radix; ++branch) {
            fft(output + branch * width, input + branch * stride, stride * radix, width, inverse);
        }
        std::array<FftComplex, 5> values{};
        for (std::size_t k = 0; k < width; ++k) {
            for (std::size_t branch = 0; branch < radix; ++branch) {
                values[branch] = output[branch * width + k];
            }
            for (std::size_t group = 0; group < radix; ++group) {
                const std::size_t frequency = k + group * width;
                FftComplex sum{0.0, 0.0};
                for (std::size_t branch = 0; branch < radix; ++branch) {
                    const FftComplex twiddle = twiddles_[(branch * frequency * (Frame / size)) % Frame];
                    const double imag = inverse ? twiddle.imag : -twiddle.imag;
                    const double realProduct = values[branch].real * twiddle.real - values[branch].imag * imag;
                    const double imagProduct = values[branch].real * imag + values[branch].imag * twiddle.real;
                    sum.real += realProduct;
                    sum.imag += imagProduct;
                }
                output[frequency] = sum;
            }
        }
    }

    void pushEnergy(float energy) noexcept {
        if (energyCounter_ == 0) {
            energyTotal_ = 0.0F;
            for (std::size_t n = 0; n < energyCount_; ++n) {
                energyTotal_ = energyTotal_ + energies_[(energyHead_ + n) % EnergyCapacity];
            }
        }
        if (energyCount_ == EnergyCapacity) {
            energyTotal_ = energyTotal_ - energies_[energyHead_];
            energies_[energyHead_] = energy;
            energyHead_ = (energyHead_ + 1) % EnergyCapacity;
        } else {
            energies_[(energyHead_ + energyCount_) % EnergyCapacity] = energy;
            ++energyCount_;
        }
        energyTotal_ = energyTotal_ + energy;
        energyCounter_ = (energyCounter_ + 1) % 100;
    }

    bool failAnalyze(float* erb, float* spec) noexcept {
        reset();
        if (erb != nullptr) {
            std::fill_n(erb, Bins, 0.0F);
        }
        if (spec != nullptr) {
            std::fill_n(spec, DfBins * 2, 0.0F);
        }
        return false;
    }

    bool failSynthesize(float* output) noexcept {
        reset();
        if (output != nullptr) {
            std::fill_n(output, Hop, 0.0F);
        }
        return false;
    }

    std::array<float, Frame> window_{};
    std::array<FftComplex, Frame> twiddles_{};
    std::array<FftComplex, Frame> fftInput_{};
    std::array<FftComplex, Frame> fftOutput_{};
    std::array<float, Hop> previousHop_{};
    std::array<float, Frame> pcmFrame_{};
    std::array<float, EnergyCapacity> energies_{};
    std::array<Complex, Bins> spectrum_{};
    std::array<Complex, Bins> masked_{};
    std::array<Complex, Bins> filtered_{};
    std::array<Complex, (Order - 1) * DfBins> history_{};
    std::array<float, Bins> erb_{};
    std::array<float, DfBins * 2> spec_{};
    std::array<float, Frame> synthesis_{};
    std::array<float, Hop> tail_{};
    std::size_t energyHead_ = 0;
    std::size_t energyCount_ = 1;
    std::size_t energyCounter_ = 1;
    float energyTotal_ = 1.0F;
    bool pending_ = false;
};

}
