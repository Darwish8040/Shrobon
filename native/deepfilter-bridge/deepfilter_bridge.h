#pragma once

#include <cstddef>
#include <cstdint>

struct ShrobonDeepFilter;
struct ShrobonGtcrn;
struct ShrobonDfMetadata {
    uint32_t abi_version;
    float activity;
    float local_snr_db;
    float attenuation_limit_db;
    uint32_t delay_samples;
};

extern "C" {
ShrobonGtcrn *shrobon_gtcrn_create(const uint8_t *modelBytes, size_t modelLength);
bool shrobon_gtcrn_process_frame(ShrobonGtcrn *state, const float *input, float *output, ShrobonDfMetadata *metadata);
void shrobon_gtcrn_set_suppression(ShrobonGtcrn *state, float preference);
void shrobon_gtcrn_free(ShrobonGtcrn *state);
ShrobonDeepFilter *shrobon_df_create(const uint8_t *modelBytes, size_t modelLength);
size_t shrobon_df_frame_length(const ShrobonDeepFilter *state);
bool shrobon_df_process_frame(
    ShrobonDeepFilter *state,
    const float *input,
    float *output,
    ShrobonDfMetadata *metadata
);
void shrobon_df_set_suppression(ShrobonDeepFilter *state, float preference);
void shrobon_df_set_baseline(ShrobonDeepFilter *state);
void shrobon_df_free(ShrobonDeepFilter *state);
}
