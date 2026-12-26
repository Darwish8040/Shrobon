#include "NiraSourceEngine.h"
#include "NiraVoiceLeveler.h"
#include <chrono>
#include <fstream>
#include <iostream>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>

template<typename T>
std::vector<T> read(const char *path) {
    std::ifstream file(path, std::ios::binary | std::ios::ate);
    if (!file) throw std::runtime_error("Cannot read input");
    const auto size = file.tellg();
    if (size <= 0 || size % sizeof(T) != 0) throw std::runtime_error("Invalid input length");
    std::vector<T> result(static_cast<size_t>(size) / sizeof(T));
    file.seekg(0);
    if (!file.read(reinterpret_cast<char *>(result.data()), size)) throw std::runtime_error("Incomplete input");
    return result;
}

int main(int argc, char **argv) {
    try {
        if (argc < 5 || argc > 7) throw std::runtime_error("Usage: nira_source_runner model.onnx input.f32 output.f32 strength [trace.csv] [level]");
        auto bytes = read<uint8_t>(argv[1]);
        auto input = read<float>(argv[2]);
        const float strength = std::stof(argv[4]);
        const auto frames = (input.size() + shrobon::NiraSourceEngine::Hop - 1) / shrobon::NiraSourceEngine::Hop + 50;
        input.resize(frames * shrobon::NiraSourceEngine::Hop, 0.0F);
        std::vector<float> output(input.size());
        auto engine = std::make_unique<shrobon::NiraSourceEngine>();
        if (!engine->configure(bytes.data(), bytes.size())) throw std::runtime_error("Model configuration failed");
        std::array<float, shrobon::NiraSourceEngine::Hop> zero{}, warmup{};
        for (int i = 0; i < 4; ++i)
            if (!engine->process(zero.data(), warmup.data(), 100.0F)) throw std::runtime_error("Warmup failed");
        const auto started = std::chrono::steady_clock::now();
        std::ofstream trace;
        if (argc >= 6) trace.open(argv[5]);
        shrobon::NiraVoiceLeveler leveler;
        for (size_t offset = 0; offset < input.size(); offset += shrobon::NiraSourceEngine::Hop) {
            if (!engine->process(input.data() + offset, output.data() + offset, strength))
                throw std::runtime_error("Source enhancement failed");
            if (argc == 7) leveler.process(output.data() + offset, shrobon::NiraSourceEngine::Hop, engine->retainedVoiceBand());
            if (trace) trace << engine->retainedVoiceBand() << ',' << leveler.gain() << '\n';
        }
        const auto micros = std::chrono::duration_cast<std::chrono::microseconds>(std::chrono::steady_clock::now() - started).count();
        std::ofstream result(argv[3], std::ios::binary);
        if (!result.write(reinterpret_cast<const char *>(output.data()), static_cast<std::streamsize>(output.size() * sizeof(float))))
            throw std::runtime_error("Cannot write result");
        std::cout << "{\"samples\":" << output.size() << ",\"processing_us\":" << micros << "}\n";
        return 0;
    } catch (const std::exception &error) {
        std::cerr << error.what() << '\n';
        return 1;
    }
}
