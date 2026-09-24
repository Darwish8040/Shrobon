use std::io::Cursor;
use std::sync::Arc;
use realfft::{RealFftPlanner, RealToComplex, ComplexToReal, num_complex::Complex32};
use tract_onnx::prelude::*;
use crate::controller::SuppressionController;
use crate::ShrobonDfMetadata;

const HOP: usize = 256;
const FFT: usize = 512;
pub const STREAM_HOP: usize = 768;

struct Resampler {
    taps: [f32; 63],
    memory: [f32; 63],
    index: usize,
}
impl Resampler {
    fn new() -> Self {
        let mut taps = [0.0; 63];
        for (i, tap) in taps.iter_mut().enumerate() {
            let t = i as f32 - 31.0;
            let sinc = if t == 0.0 { 0.30 } else { (std::f32::consts::PI * 0.30 * t).sin() / (std::f32::consts::PI * t) };
            *tap = sinc * (0.54 - 0.46 * (2.0 * std::f32::consts::PI * i as f32 / 62.0).cos());
        }
        let sum: f32 = taps.iter().sum();
        for tap in &mut taps { *tap /= sum; }
        Self { taps, memory: [0.0; 63], index: 0 }
    }
    fn push(&mut self, x: f32) -> f32 {
        self.memory[self.index] = x;
        let mut y = 0.0;
        for (i, tap) in self.taps.iter().enumerate() { y += tap * self.memory[(self.index + 63 - i) % 63]; }
        self.index = (self.index + 1) % 63;
        y
    }
}

pub struct Gtcrn {
    model: TypedSimpleState<TypedModel, TypedSimplePlan<TypedModel>>,
    conv: Tensor, tra: Tensor, inter: Tensor,
    analysis: [f32; FFT], overlap: [f32; HOP], window: [f32; FFT],
    fft: Arc<dyn RealToComplex<f32>>, ifft: Arc<dyn ComplexToReal<f32>>,
    fft_scratch: Vec<Complex32>, ifft_scratch: Vec<Complex32>,
    down: Resampler, up: Resampler,
    controller: SuppressionController,
    pub failed: bool,
}
impl Gtcrn {
    pub fn new(bytes: &[u8]) -> anyhow::Result<Self> {
        let model = tract_onnx::onnx().model_for_read(&mut Cursor::new(bytes))?
            .into_optimized()?.into_runnable()?;
        let model = SimpleState::new(model)?;
        let mut planner = RealFftPlanner::new();
        let fft = planner.plan_fft_forward(FFT);
        let ifft = planner.plan_fft_inverse(FFT);
        let mut window = [0.0; FFT];
        for (i,x) in window.iter_mut().enumerate() { *x = (0.5 - 0.5 * (2.0 * std::f32::consts::PI * i as f32 / FFT as f32).cos()).sqrt(); }
        let mut controller = SuppressionController::default();
        controller.frame_ms = 16.0;
        Ok(Self { model, conv: Tensor::zero::<f32>(&[2,1,16,16,33])?,
            tra: Tensor::zero::<f32>(&[2,3,1,1,16])?, inter: Tensor::zero::<f32>(&[2,1,33,16])?,
            analysis: [0.0; FFT], overlap: [0.0; HOP], window,
            fft_scratch: fft.make_scratch_vec(), ifft_scratch: ifft.make_scratch_vec(), fft, ifft,
            down: Resampler::new(), up: Resampler::new(), controller, failed: false })
    }
    pub fn preference(&mut self, value: f32) {
        self.controller.preference = if value.is_finite() { value.clamp(0.0, 1.0) } else { 0.85 };
    }
    pub fn process(&mut self, input: &[f32], output: &mut [f32]) -> anyhow::Result<ShrobonDfMetadata> {
        anyhow::ensure!(input.len()==STREAM_HOP && output.len()==STREAM_HOP);
        anyhow::ensure!(input.iter().all(|x| x.is_finite() && x.abs()<=1.0));
        self.analysis.copy_within(HOP..FFT,0);
        for i in 0..HOP {
            for j in 0..3 {
                let x = self.down.push(input[i*3+j]);
                if j==2 { self.analysis[HOP+i] = x; }
            }
        }
        let mut time = [0.0; FFT];
        for i in 0..FFT { time[i] = self.analysis[i] * self.window[i]; }
        let mut spectrum = [Complex32::new(0.0,0.0); FFT/2+1];
        self.fft.process_with_scratch(&mut time, &mut spectrum, &mut self.fft_scratch)?;
        let mut features = Tensor::zero::<f32>(&[1,257,1,2])?;
        for (i,c) in spectrum.iter().enumerate() {
            features.as_slice_mut::<f32>()?[2*i]=c.re;
            features.as_slice_mut::<f32>()?[2*i+1]=c.im;
        }
        let mut values = self.model.run(tvec!(features.into(), self.conv.clone().into(), self.tra.clone().into(), self.inter.clone().into()))?;
        self.inter = values.pop().unwrap().into_tensor();
        self.tra = values.pop().unwrap().into_tensor();
        self.conv = values.pop().unwrap().into_tensor();
        let enhanced = values.pop().unwrap().into_tensor();
        let data = enhanced.as_slice::<f32>()?;
        anyhow::ensure!(data.len()==514 && data.iter().all(|x|x.is_finite()));
        let mut speech_power = 0.0; let mut noise_power = 0.0;
        let cap = self.controller.cap_db;
        let residual = 10.0_f32.powf(-cap/20.0);
        for (i,c) in spectrum.iter_mut().enumerate() {
            let e = Complex32::new(data[2*i],data[2*i+1]);
            speech_power += e.norm_sqr(); noise_power += (*c-e).norm_sqr();
            *c = e * (1.0-residual) + *c * residual;
        }
        spectrum[0].im=0.0; spectrum[FFT/2].im=0.0;
        let snr = 10.0*(speech_power.max(1e-12)/noise_power.max(1e-12)).log10();
        let power = self.analysis.iter().map(|x|x*x).sum::<f32>()/FFT as f32;
        let activity = self.controller.observe(power,snr);
        self.ifft.process_with_scratch(&mut spectrum,&mut time,&mut self.ifft_scratch)?;
        for i in 0..HOP {
            let y = self.overlap[i]+time[i]*self.window[i]/FFT as f32;
            self.overlap[i]=time[i+HOP]*self.window[i+HOP]/FFT as f32;
            for j in 0..3 { output[i*3+j]=self.up.push(if j==0 { y*3.0 } else { 0.0 }); }
        }
        anyhow::ensure!(output.iter().all(|x| x.is_finite()));
        Ok(ShrobonDfMetadata { abi_version: 1, activity: activity.confidence, local_snr_db: snr,
            attenuation_limit_db: cap, delay_samples: 828 })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn gtcrn_streams_quiet_speech_and_resets() {
        let bytes=std::fs::read(std::path::PathBuf::from(env!("CARGO_MANIFEST_DIR"))
            .join("../../app/src/main/assets/gtcrn_502ebfab.onnx")).unwrap();
        let mut model=Gtcrn::new(&bytes).expect("GTCRN initializes in Tract");
        let mut input=[0.0;STREAM_HOP]; let mut output=[0.0;STREAM_HOP];
        for frame in 0..50 {
            for (i,x) in input.iter_mut().enumerate() { *x=((frame*STREAM_HOP+i) as f32 *0.08).sin()*0.0001; }
            let meta=model.process(&input,&mut output).unwrap();
            assert_eq!(meta.delay_samples,828);
            assert!(output.iter().all(|x|x.is_finite()));
        }
        assert!(output.iter().any(|x|x.abs()>1e-9));
        let mut reset=Gtcrn::new(&bytes).unwrap();input.fill(0.0);
        for _ in 0..20 {reset.process(&input,&mut output).unwrap();assert!(output.iter().all(|x|x.abs()<1e-8));}
        input[0]=f32::NAN;assert!(reset.process(&input,&mut output).is_err());
    }
}
