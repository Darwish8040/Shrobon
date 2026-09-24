mod gtcrn;
mod controller;
use controller::{Activity, SuppressionController};
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::slice;

mod runtime;
use runtime::{DfParams, DfTract, ReduceMask, RuntimeParams};
use ndarray::{ArrayView2, ArrayViewMut2};

const MIN_SPEECH_SNR_DB: f32 = -30.0;

pub struct ShrobonDeepFilter {
    model: DfTract,
    failed: bool,
    controller: SuppressionController,
    activity_delay: [Activity; 16],
    delay_frames: usize,
    delay_index: usize,
    automatic: bool,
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
            .with_atten_lim(18.0)
            .with_thresholds(MIN_SPEECH_SNR_DB, 35.0, 35.0)
            .with_post_filter(0.0)
            .with_mask_reduce(ReduceMask::MAX);
        let mut model = DfTract::new(model_params, &runtime_params).ok()?;
        model.always_process = true;
        let delay_frames = model.lookahead + model.fft_size / model.hop_size - 1;
        if delay_frames >= 16 { return None; }
        Some(Box::into_raw(Box::new(ShrobonDeepFilter {
            model, failed: false, controller: SuppressionController::default(),
            activity_delay: [Activity { confidence: 0.0, snr_db: -15.0 }; 16],
            delay_frames, delay_index: 0, automatic: true,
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

#[repr(C)]
#[derive(Default, Copy, Clone)]
pub struct ShrobonDfMetadata {
    pub abi_version: u32,
    pub activity: f32,
    pub local_snr_db: f32,
    pub attenuation_limit_db: f32,
    pub delay_samples: u32,
}

#[no_mangle]
pub unsafe extern "C" fn shrobon_df_set_suppression(state: *mut ShrobonDeepFilter, preference: f32) {
    if let Some(state) = state.as_mut() {
        state.controller.preference = if preference.is_finite() { preference.clamp(0.0, 1.0) } else { 0.85 };
    }
}

// Evaluation-only opt-in; Android never calls this entry point.
#[no_mangle]
pub unsafe extern "C" fn shrobon_df_set_baseline(state: *mut ShrobonDeepFilter) {
    if let Some(state) = state.as_mut() { state.automatic = false; state.model.always_process = false; state.model.set_atten_lim(100.0); }
}

#[no_mangle]
pub unsafe extern "C" fn shrobon_df_process_frame(
    state: *mut ShrobonDeepFilter,
    input: *const f32,
    output: *mut f32,
    metadata: *mut ShrobonDfMetadata,
) -> bool {
    let Some(state) = state.as_mut() else { return false; };
    if state.failed || input.is_null() || output.is_null() || metadata.is_null() { return false; }
    *metadata = ShrobonDfMetadata::default();
    let frame_length = state.model.hop_size;
    let result = catch_unwind(AssertUnwindSafe(|| {
        let samples = slice::from_raw_parts(input, frame_length);
        if !samples.iter().all(|x| x.is_finite() && x.abs() <= 1.0) { return None; }
        let power = samples.iter().map(|x| x * x).sum::<f32>() / frame_length as f32;
        let input = ArrayView2::from_shape_ptr((1, frame_length), input);
        let mut output_view = ArrayViewMut2::from_shape_ptr((1, frame_length), output);
        let cap = if state.automatic { state.controller.cap_db } else { 100.0 };
        state.model.set_atten_lim(cap);
        let snr = state.model.process(input, output_view.view_mut()).ok()?;
        if !snr.is_finite() || !output_view.iter().all(|x| x.is_finite()) { return None; }
        let current = state.controller.observe(power, snr);
        let aligned = state.activity_delay[state.delay_index];
        state.activity_delay[state.delay_index] = current;
        state.delay_index = (state.delay_index + 1) % state.delay_frames.max(1);
        *metadata = ShrobonDfMetadata {
            abi_version: 1, activity: aligned.confidence, local_snr_db: aligned.snr_db,
            attenuation_limit_db: cap, delay_samples: (state.delay_frames * frame_length) as u32,
        };
        Some(())
    }));
    if matches!(result, Ok(Some(()))) { true } else {
        slice::from_raw_parts_mut(output, frame_length).fill(0.0);
        state.failed = true;
        false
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
                    &mut ShrobonDfMetadata::default(),
                ));
                assert!(output.iter().all(|sample| sample.is_finite()));
            }
            shrobon_df_free(state);
        }
    }
    #[test]
    fn quiet_frames_advance_state_and_failure_latches_silence() {
        let bytes = std::fs::read(PathBuf::from(env!("CARGO_MANIFEST_DIR"))
            .join("../../app/src/main/assets/deepfilternet3_onnx_d375b2d8.dfmodel")).unwrap();
        unsafe {
            let state = shrobon_df_create(bytes.as_ptr(), bytes.len());
            assert!(!state.is_null());
            let mut input = [0.0; 480];
            let mut output = [0.0; 480];
            let mut metadata = ShrobonDfMetadata::default();
            for frame in 0..80 {
                for (i, sample) in input.iter_mut().enumerate() {
                    *sample = ((frame * 480 + i) as f32 * 0.07).sin() * 0.0001;
                }
                assert!(shrobon_df_process_frame(state, input.as_ptr(), output.as_mut_ptr(), &mut metadata));
                assert_eq!(metadata.abi_version, 1);
                assert_eq!(metadata.delay_samples as usize, (*state).delay_frames * 480);
                assert!((18.0..=36.0).contains(&metadata.attenuation_limit_db));
                assert!(output.iter().all(|x| x.is_finite()));
            }
            // The former upstream shortcut returned exact zeros after six low-power frames.
            assert!(output.iter().any(|x| x.abs() > 1e-10));
            input.fill(0.0);
            for _ in 0..100 {
                assert!(shrobon_df_process_frame(state, input.as_ptr(), output.as_mut_ptr(), &mut metadata));
            }
            assert!(output.iter().all(|x| x.abs() < 1e-8));
            input[0] = f32::NAN;
            assert!(!shrobon_df_process_frame(state, input.as_ptr(), output.as_mut_ptr(), &mut metadata));
            assert!(output.iter().all(|x| *x == 0.0));
            input[0] = 0.0;
            assert!(!shrobon_df_process_frame(state, input.as_ptr(), output.as_mut_ptr(), &mut metadata));
            shrobon_df_free(state);
        }
    }

}

#[no_mangle]
pub unsafe extern "C" fn shrobon_gtcrn_create(bytes: *const u8, length: usize) -> *mut gtcrn::Gtcrn {
    if bytes.is_null() || length == 0 {return std::ptr::null_mut();}
    catch_unwind(AssertUnwindSafe(|| gtcrn::Gtcrn::new(slice::from_raw_parts(bytes,length))
        .ok().map(|s|Box::into_raw(Box::new(s))))).ok().flatten().unwrap_or(std::ptr::null_mut())
}
#[no_mangle]
pub unsafe extern "C" fn shrobon_gtcrn_process_frame(state: *mut gtcrn::Gtcrn, input: *const f32,
    output: *mut f32, metadata: *mut ShrobonDfMetadata) -> bool {
    let Some(s)=state.as_mut() else {return false;};
    if input.is_null() || output.is_null() || metadata.is_null() {return false;}
    let output=slice::from_raw_parts_mut(output,gtcrn::STREAM_HOP);
    *metadata=ShrobonDfMetadata::default();
    if s.failed {output.fill(0.0);return false;}
    match catch_unwind(AssertUnwindSafe(|| s.process(slice::from_raw_parts(input,gtcrn::STREAM_HOP),output))) {
        Ok(Ok(meta))=>{*metadata=meta;true},
        _=>{s.failed=true;output.fill(0.0);false}
    }
}
#[no_mangle]
pub unsafe extern "C" fn shrobon_gtcrn_set_suppression(state: *mut gtcrn::Gtcrn, value: f32) {
    if let Some(s)=state.as_mut() {s.preference(value);}
}
#[no_mangle]
pub unsafe extern "C" fn shrobon_gtcrn_free(state: *mut gtcrn::Gtcrn) {
    if !state.is_null() {drop(Box::from_raw(state));}
}
