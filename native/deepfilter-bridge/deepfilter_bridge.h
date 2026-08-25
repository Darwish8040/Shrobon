#pragma once

#include <cstddef>
#include <cstdint>

struct ShrobonDeepFilter;

extern "C" {
ShrobonDeepFilter *shrobon_df_create(const uint8_t *modelBytes, size_t modelLength);
size_t shrobon_df_frame_length(const ShrobonDeepFilter *state);
bool shrobon_df_process_frame(
    ShrobonDeepFilter *state,
    const float *input,
    float *output
);
void shrobon_df_free(ShrobonDeepFilter *state);
}
