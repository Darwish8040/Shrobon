#[derive(Clone, Copy, Debug)]
pub struct Activity {
    pub confidence: f32,
    pub snr_db: f32,
}

pub struct SuppressionController {
    noise_power: f32,
    previous_power: f32,
    hold_frames: u32,
    pub cap_db: f32,
    pub preference: f32,
    pub frame_ms: f32,
}

impl Default for SuppressionController {
    fn default() -> Self {
        Self { noise_power: 1e-6, previous_power: 1e-6, hold_frames: 25,
               cap_db: 18.0, preference: 0.85, frame_ms: 10.0 }
    }
}

impl SuppressionController {
    pub fn observe(&mut self, power: f32, snr_db: f32) -> Activity {
        let power = if power.is_finite() { power.max(0.0) } else { 0.0 };
        let snr_db = if snr_db.is_finite() { snr_db.clamp(-15.0, 35.0) } else { -15.0 };
        let relative = 10.0 * (power.max(1e-12) / self.noise_power.max(1e-12)).log10();
        let rising = power > self.previous_power * 1.8 && relative > 3.0;
        // SNR is evidence, not a calibrated probability; low level alone never gates audio.
        let confidence = ((snr_db + 5.0) / 20.0).clamp(0.0, 1.0);
        let active = confidence >= 0.2 || rising;
        if active { self.hold_frames = (250.0 / self.frame_ms).ceil() as u32; }
        else { self.hold_frames = self.hold_frames.saturating_sub(1); }
        let protected = self.hold_frames > 0 || snr_db > -10.0 || rising;
        let target = if protected { 18.0 + 2.0 * self.preference }
                     else { 24.0 + 6.0 * self.preference };
        // Next-frame causal limit: restore protection quickly, deepen suppression slowly.
        let cap_rate: f32 = if target < self.cap_db { 0.65 } else { 0.02 };
        self.cap_db += (target - self.cap_db) * (1.0 - (1.0 - cap_rate).powf(self.frame_ms / 10.0));
        let rate: f32 = if power < self.noise_power { 0.08 }
                   else if confidence < 0.2 { 0.02 } else { 0.0005 };
        self.noise_power += (1.0 - (1.0 - rate).powf(self.frame_ms / 10.0)) * (power - self.noise_power);
        self.previous_power = power;
        Activity { confidence: if self.hold_frames > 0 { confidence.max(0.2) } else { confidence }, snr_db }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn protects_onsets_holds_endings_and_bounds_suppression() {
        let mut c = SuppressionController::default();
        for _ in 0..400 { c.observe(1e-6, -15.0); }
        assert!(c.cap_db > 24.0 && c.cap_db <= 36.0);
        c.observe(4e-6, 5.0);
        assert!(c.cap_db < 30.0);
        for _ in 0..24 { assert!(c.observe(1e-6, -15.0).confidence >= 0.2); }
        assert!(c.observe(1e-6, -15.0).confidence < 0.2);
        for i in 0..1000 { c.observe(if i % 2 == 0 { 1e-8 } else { 0.5 }, 20.0); }
        assert!((18.0..=24.0).contains(&c.cap_db));
    }
    #[test]
    fn quiet_speech_is_not_classified_by_amplitude_and_reset_is_conservative() {
        let mut c = SuppressionController::default();
        assert_eq!(c.cap_db, 18.0);
        for _ in 0..100 { assert!(c.observe(1e-10, 8.0).confidence > 0.2); }
        assert!(c.cap_db <= 24.0);
        c.observe(f32::NAN, f32::NAN);
        assert!(c.cap_db.is_finite());
    }
}
