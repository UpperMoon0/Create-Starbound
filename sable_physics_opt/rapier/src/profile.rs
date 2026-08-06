use std::fs::File;
use std::io::Write;
use std::sync::Mutex;
use std::time::Instant;

static PROFILE_DATA: Mutex<ProfileData> = Mutex::new(ProfileData::new());

pub struct ProfileData {
    pub tick_count: u64,
    pub samples_us: [u128; 20],
    pub sample_idx: usize,
    pub last_save: Option<Instant>,
}

impl ProfileData {
    pub const fn new() -> Self {
        Self {
            tick_count: 0,
            samples_us: [0; 20],
            sample_idx: 0,
            last_save: None,
        }
    }

    pub fn record_step(&mut self, duration_us: u128, active_bodies: usize, colliders: usize, manifolds: usize) {
        self.tick_count += 1;
        self.samples_us[self.sample_idx] = duration_us;
        self.sample_idx = (self.sample_idx + 1) % 20;

        let should_save = match self.last_save {
            Some(last) => last.elapsed().as_secs() >= 1,
            None => true,
        };

        if should_save {
            self.last_save = Some(Instant::now());

            let sum: u128 = self.samples_us.iter().sum();
            let avg_us = sum / 20;
            let max_us = *self.samples_us.iter().max().unwrap_or(&0);

            let json = format!(
                "{{\n  \"tick_count\": {},\n  \"last_step_us\": {},\n  \"avg_step_us_20_ticks\": {},\n  \"max_step_us_20_ticks\": {},\n  \"active_bodies\": {},\n  \"colliders\": {},\n  \"manifolds\": {}\n}}\n",
                self.tick_count, duration_us, avg_us, max_us, active_bodies, colliders, manifolds
            );

            // Write to a telemetry file in the game runtime directory
            if let Ok(mut file) = File::create("sable_physics_profile.json") {
                let _ = file.write_all(json.as_bytes());
            }
        }
    }
}

pub fn record_physics_step(duration_us: u128, active_bodies: usize, colliders: usize, manifolds: usize) {
    if let Ok(mut data) = PROFILE_DATA.lock() {
        data.record_step(duration_us, active_bodies, colliders, manifolds);
    }
}
