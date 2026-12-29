//! What a frame costs. The client and the Java program measure themselves the same way.

use std::fmt::Write;
use std::time::Instant;

/// Where the time of the main thread goes.
#[derive(Clone, Copy)]
pub enum Part {
	Events,
	/// Until the card is done with an older frame.
	Wait,
	/// Asking the screen for a picture to draw into.
	Acquire,
	/// Finding what is in view.
	Search,
	/// Listing what the card has to draw.
	List,
	/// Telling the driver what to do.
	Record,
	Submit,
	Present,
}

const NAMES: [&str; 8] = ["events", "wait", "acquire", "search", "list", "record", "submit", "present"];

pub struct Meter {
	frames: Vec<u64>,
	active: u32,
	spent: [u64; NAMES.len()],
	card: f64,
	card_waits: f64,
	card_frames: u32,
	began: Instant,
	main_cpu: u64,
	all_cpu: u64,
}

impl Default for Meter {
	fn default() -> Self {
		Meter {
			frames: Vec::with_capacity(1 << 16),
			active: 0,
			spent: [0; NAMES.len()],
			card: 0.0,
			card_waits: 0.0,
			card_frames: 0,
			began: Instant::now(),
			main_cpu: 0,
			all_cpu: 0,
		}
	}
}

impl Meter {
	pub fn start(&mut self) {
		self.frames.clear();
		self.active = 0;
		self.spent = [0; NAMES.len()];
		(self.card, self.card_waits, self.card_frames) = (0.0, 0.0, 0);
		self.main_cpu = cpu::thread();
		self.all_cpu = cpu::process();
		self.began = Instant::now();
	}

	/// Adds the time since then, and gives back the time now.
	pub fn add(&mut self, part: Part, since: Instant) -> Instant {
		let now = Instant::now();
		self.spent[part as usize] += (now - since).as_nanos() as u64;
		now
	}

	pub fn card(&mut self, works: f64, waits: f64) {
		self.card += works;
		self.card_waits += waits;
		self.card_frames += 1;
	}

	pub fn frame(&mut self, nanos: u64, active: bool) {
		self.frames.push(nanos);
		self.active += active as u32;
	}

	pub fn seconds(&self) -> f64 {
		self.began.elapsed().as_secs_f64()
	}

	/// All times are in millionths of a second per frame.
	pub fn stop(&mut self) -> String {
		let all = self.began.elapsed().as_nanos() as f64;
		let (main, process) = (cpu::thread() - self.main_cpu, cpu::process() - self.all_cpu);
		let count = self.frames.len();
		let mut sorted = self.frames.clone();
		sorted.sort_unstable();
		let slowest = (count / 100).max(1);
		let slow: u64 = sorted[count - slowest..].iter().sum();
		let each = |nanos: f64| nanos / 1e3 / count as f64;
		let mut json = String::new();
		let mut put = |name: &str, value: f64| write!(json, "\"{name}\": {value}, ").unwrap();
		put("frames", count as f64);
		put("fps", count as f64 / (all / 1e9));
		put("onePercentLowFps", slowest as f64 / (slow as f64 / 1e9));
		put("frame", each(all));
		put("work", each(all - (self.spent[Part::Wait as usize] + self.spent[Part::Acquire as usize]) as f64));
		for (name, spent) in NAMES.iter().zip(self.spent) {
			put(name, each(spent as f64));
		}
		put("mainCpu", each(main as f64));
		put("allCpu", each(process as f64));
		if self.card_frames > 0 {
			put("card", self.card / 1e3 / self.card_frames as f64);
			put("cardWaits", self.card_waits / 1e3 / self.card_frames as f64);
		}
		put("windowActivePercent", 100.0 * self.active as f64 / count as f64);
		json
	}
}

/// How long the processor really worked for this thread or program, in nanoseconds.
#[cfg(windows)]
mod cpu {
	use std::ffi::c_void;

	type Times = unsafe extern "system" fn(*mut c_void, *mut u64, *mut u64, *mut u64, *mut u64) -> i32;

	#[link(name = "kernel32")]
	unsafe extern "system" {
		fn GetCurrentThread() -> *mut c_void;
		fn GetCurrentProcess() -> *mut c_void;
		fn GetThreadTimes(thread: *mut c_void, created: *mut u64, ended: *mut u64, kernel: *mut u64, user: *mut u64) -> i32;
		fn GetProcessTimes(process: *mut c_void, created: *mut u64, ended: *mut u64, kernel: *mut u64, user: *mut u64) -> i32;
	}

	fn sum(times: Times, handle: *mut c_void) -> u64 {
		let (mut created, mut ended, mut kernel, mut user) = (0, 0, 0, 0);
		unsafe { times(handle, &mut created, &mut ended, &mut kernel, &mut user) };
		(kernel + user) * 100
	}

	pub fn thread() -> u64 {
		sum(GetThreadTimes, unsafe { GetCurrentThread() })
	}

	pub fn process() -> u64 {
		sum(GetProcessTimes, unsafe { GetCurrentProcess() })
	}
}

#[cfg(not(windows))]
mod cpu {
	unsafe extern "C" {
		fn clock_gettime(clock: i32, time: *mut [i64; 2]) -> i32;
	}

	fn time(clock: i32) -> u64 {
		let mut time = [0; 2];
		unsafe { clock_gettime(clock, &mut time) };
		(time[0] * 1_000_000_000 + time[1]) as u64
	}

	pub fn thread() -> u64 {
		time(3)
	}

	pub fn process() -> u64 {
		time(2)
	}
}
