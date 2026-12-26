#include "../../app/src/main/cpp/NiraSourceDsp.h"

#include <array>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <new>

#if defined(_WIN32)
#include <fcntl.h>
#include <io.h>
#endif

namespace {
bool watching = false;
std::uint32_t allocations = 0;

bool readBytes(void* data, std::size_t bytes) {
    return std::fread(data, 1, bytes, stdin) == bytes;
}

bool writeBytes(const void* data, std::size_t bytes) {
    return std::fwrite(data, 1, bytes, stdout) == bytes;
}
}

void* operator new(std::size_t size) {
    if (watching) {
        ++allocations;
    }
    void* memory = std::malloc(size == 0 ? 1 : size);
    if (memory == nullptr) {
        throw std::bad_alloc();
    }
    return memory;
}

void* operator new[](std::size_t size) {
    return ::operator new(size);
}

void operator delete(void* memory) noexcept {
    std::free(memory);
}

void operator delete[](void* memory) noexcept {
    std::free(memory);
}

void operator delete(void* memory, std::size_t) noexcept {
    std::free(memory);
}

void operator delete[](void* memory, std::size_t) noexcept {
    std::free(memory);
}

int main() {
#if defined(_WIN32)
    if (_setmode(_fileno(stdin), _O_BINARY) == -1 || _setmode(_fileno(stdout), _O_BINARY) == -1) {
        return 2;
    }
#endif
    using Dsp = shrobon::NiraSourceDsp;
    static_assert(sizeof(float) == 4);
    static_assert(Dsp::Hop == 480 && Dsp::Bins == 481 && Dsp::DfBins == 150);
    Dsp dsp;
    std::uint32_t count = 0;
    if (!readBytes(&count, sizeof(count))) {
        return 3;
    }
    for (std::uint32_t record = 0; record < count; ++record) {
        std::uint32_t flags = 0;
        float strength = 0.0F;
        std::array<float, Dsp::Hop> input{};
        std::array<float, Dsp::Bins> gains{};
        std::array<float, 1500> coefficients{};
        std::array<float, Dsp::Bins> erb{};
        std::array<float, 300> spec{};
        std::array<float, Dsp::Hop> output{};
        if (!readBytes(&flags, sizeof(flags)) || !readBytes(&strength, sizeof(strength))
            || !readBytes(input.data(), sizeof(input)) || !readBytes(gains.data(), sizeof(gains))
            || !readBytes(coefficients.data(), sizeof(coefficients))) {
            return 4;
        }
        allocations = 0;
        watching = true;
        if ((flags & 1U) != 0) {
            dsp.reset();
        }
        bool analyzed = false;
        if ((flags & 2U) == 0) {
            analyzed = dsp.analyze((flags & 8U) != 0 ? nullptr : input.data(),
                                   (flags & 128U) != 0 ? nullptr : erb.data(),
                                   (flags & 256U) != 0 ? nullptr : spec.data());
            if ((flags & 4U) != 0) {
                analyzed = dsp.analyze(input.data(), erb.data(), spec.data());
            }
        }
        const bool synthesized = dsp.synthesize((flags & 16U) != 0 ? nullptr : gains.data(),
                                                (flags & 32U) != 0 ? nullptr : coefficients.data(),
                                                strength, (flags & 64U) != 0 ? nullptr : output.data());
        watching = false;
        const std::array<std::uint32_t, 3> status{analyzed ? 1U : 0U, synthesized ? 1U : 0U, allocations};
        if (!writeBytes(status.data(), sizeof(status)) || !writeBytes(erb.data(), sizeof(erb))
            || !writeBytes(spec.data(), sizeof(spec)) || !writeBytes(output.data(), sizeof(output))) {
            return 5;
        }
    }
    return std::fflush(stdout) == 0 ? 0 : 6;
}
