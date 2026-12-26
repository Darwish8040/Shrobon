#include "NiraSourceResampler.h"
#include <fstream>
#include <iostream>
#include <memory>
#include <string>
#include <vector>

int main(int argc, char **argv) {
    if (argc != 4) return 1;
    const std::string mode = argv[3];
    const bool down = mode == "down" || mode == "down-reset";
    const bool reset = mode == "down-reset" || mode == "up-reset";
    const int inputHop = down ? 480 : 320;
    const int outputHop = down ? 320 : 480;
    std::ifstream file(argv[1], std::ios::binary | std::ios::ate);
    if (!file) return 2;
    const auto size = file.tellg();
    if (size <= 0 || size % (inputHop * sizeof(float)) != 0) return 3;
    std::vector<float> input(static_cast<size_t>(size) / sizeof(float));
    file.seekg(0);
    if (!file.read(reinterpret_cast<char *>(input.data()), size)) return 4;
    const auto frames = input.size() / inputHop;
    std::vector<float> output(frames * outputHop);
    auto resampler = std::make_unique<shrobon::NiraSourceResampler>(down);
    for (size_t frame = 0; frame < frames; ++frame) {
        if (reset && frame == frames / 2) resampler->reset();
        if (!resampler->process(input.data() + frame * inputHop, output.data() + frame * outputHop)) return 5;
    }
    std::ofstream result(argv[2], std::ios::binary);
    if (!result.write(reinterpret_cast<const char *>(output.data()), static_cast<std::streamsize>(output.size() * sizeof(float)))) return 6;
    return 0;
}
