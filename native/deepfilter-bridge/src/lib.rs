use std::panic::{catch_unwind, AssertUnwindSafe};
use std::slice;

use df::tract::{DfParams, DfTract, ReduceMask, RuntimeParams};
use ndarray::{ArrayView2, ArrayViewMut2};

const MIN_SPEECH_SNR_DB: f32 = -30.0;

pub struct ShrobonDeepFilter {
    model: DfTract,
    failed: bool,
}

#[no_mangle]
pub unsafe extern "C" fn shrobon_df_create(
    model_bytes: *const u8,
    model_length: usize,
) -> *mut ShrobonDeepFilter {
    if model_bytes.is_null() || model_length == 0 {
        return std::ptr::null_mut();
    }
    catch_unwind(AssertUnwindSafe(|| {
        let bytes = slice::from_raw_parts(model_bytes, model_length);
        let model_params = DfParams::from_bytes(bytes).ok()?;
        let runtime_params = RuntimeParams::default_with_ch(1)
            .with_atten_lim(100.0)
            .with_thresholds(MIN_SPEECH_SNR_DB, 35.0, 35.0)
            .with_post_filter(0.0)
            .with_mask_reduce(ReduceMask::MAX);
        let model = DfTract::new(model_params, &runtime_params).ok()?;
        Some(Box::into_raw(Box::new(ShrobonDeepFilter {
            model,
            failed: false,
        })))
    }))
    .ok()
    .flatten()
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub unsafe extern "C" fn shrobon_df_frame_length(state: *const ShrobonDeepFilter) -> usize {
    state.as_ref().map_or(0, |state| state.model.hop_size)
}

#[no_mangle]
pub unsafe extern "C" fn shrobon_df_process_frame(
    state: *mut ShrobonDeepFilter,
    input: *const f32,
    output: *mut f32,
) -> bool {
    let Some(state) = state.as_mut() else {
        return false;
    };
    if state.failed || input.is_null() || output.is_null() {
        return false;
    }
    let result = catch_unwind(AssertUnwindSafe(|| {
        let frame_length = state.model.hop_size;
        let input = ArrayView2::from_shape_ptr((1, frame_length), input);
        let output = ArrayViewMut2::from_shape_ptr((1, frame_length), output);
        state.model.process(input, output)
    }));
    match result {
        Ok(Ok(_)) => true,
        _ => {
            state.failed = true;
            false
        }
    }
}

#[no_mangle]
pub unsafe extern "C" fn shrobon_df_free(state: *mut ShrobonDeepFilter) {
    if !state.is_null() {
        drop(Box::from_raw(state));
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;

    #[test]
    fn official_model_initializes_and_processes_finite_audio() {
        let model_path = PathBuf::from(env!("CARGO_MANIFEST_DIR"))
            .join("../../app/src/main/assets/deepfilternet3_onnx_d375b2d8.dfmodel");
        let model_bytes = std::fs::read(model_path).expect("model asset");
        unsafe {
            let state = shrobon_df_create(model_bytes.as_ptr(), model_bytes.len());
            assert!(!state.is_null());
            assert_eq!((true, false, true), (*state).model.apply_stages(-20.0));
            assert_eq!((false, true, false), (*state).model.apply_stages(-31.0));
            let frame_length = shrobon_df_frame_length(state);
            assert_eq!(480, frame_length);
            let input = vec![0.01_f32; frame_length];
            let mut output = vec![0.0_f32; frame_length];
            for _ in 0..4 {
                assert!(shrobon_df_process_frame(
                    state,
                    input.as_ptr(),
                    output.as_mut_ptr(),
                ));
                assert!(output.iter().all(|sample| sample.is_finite()));
            }
            shrobon_df_free(state);
        }
    }
}
