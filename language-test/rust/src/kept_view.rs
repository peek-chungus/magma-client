//! The same as KeptView.java in the client, line by line: how long a list of everything in view stays good.

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Step {
	/// The last list still has everything in view.
	Keep,
	/// A new list is needed, for `wide`.
	Wide,
	/// A new list is needed, for just what is in view.
	Exact,
}

const MOVE: f32 = 0.5;
const TURN: f32 = 0.01745506;
const REST: u64 = 100_000_000;
const SIDES: usize = 6;

#[derive(Default)]
pub struct KeptView {
	/// The wider view. Valid after a step said so.
	pub wide: [f32; 16],
	/// How often each step was taken so far.
	pub steps: [u32; 3],
	sides: [f32; SIDES * 4],
	last: [f32; 16],
	next: [f32; 16],
	last_eyes: [f64; 3],
	made_eyes: [f64; 3],
	made_place: i64,
	moved_at: u64,
	made: Option<Step>,
}

impl KeptView {
	/// What to do in this frame. `now` is in nanoseconds.
	pub fn step(&mut self, view: &[f32; 16], eyes: [f64; 3], place: i64, now: u64) -> Step {
		let still = eyes == self.last_eyes && *view == self.last;
		if !still {
			self.moved_at = now;
		}
		let resting = now - self.moved_at >= REST;
		let good = place == self.made_place
			&& match self.made {
				None => false,
				Some(Step::Exact) => still,
				Some(_) => !resting && self.holds(view, minus(eyes, self.made_eyes)),
			};
		let step = if good {
			Step::Keep
		} else if resting || !self.lasts(view, eyes) {
			Step::Exact
		} else {
			Step::Wide
		};
		if !good {
			self.made = Some(step);
			self.made_place = place;
			self.made_eyes = eyes;
		}
		self.last = *view;
		self.last_eyes = eyes;
		self.steps[step as usize] += 1;
		step
	}

	/// Prepares the wider view. False if a list for it would be of no use, because the next frame leaves it already.
	fn lasts(&mut self, view: &[f32; 16], eyes: [f64; 3]) -> bool {
		if !self.widen(view) {
			return false;
		}
		for i in 0..16 {
			self.next[i] = 2.0 * view[i] - self.last[i]; // If the player goes on like this.
		}
		self.holds(&self.next, minus(eyes, self.last_eyes))
	}

	fn widen(&mut self, view: &[f32; 16]) -> bool {
		let (across, up) = (wider(view, 0), wider(view, 1));
		if !only_turned(view) || !(across > 0.0 && up > 0.0) {
			return false;
		}
		for i in (0..16).step_by(4) {
			self.wide[i] = view[i] * across;
			self.wide[i + 1] = view[i + 1] * up;
			self.wide[i + 2] = view[i + 2] * 0.5; // Moves the near side closer and the far side away.
			self.wide[i + 3] = view[i + 3];
		}
		let mut back = 0f32;
		for side in 0..SIDES {
			let (row, at) = (side >> 1, side * 4);
			let sign = if side & 1 == 0 { 1.0 } else { -1.0 };
			for i in 0..4 {
				self.sides[at + i] = self.wide[i * 4 + 3] + sign * self.wide[i * 4 + row];
			}
			back = back.max(MOVE * length(self.sides[at], self.sides[at + 1], self.sides[at + 2]) - self.sides[at + 3]);
		}
		// Moves all sides outwards, by at least that many blocks.
		self.wide[15] += back;
		for side in 0..SIDES {
			self.sides[side * 4 + 3] += back;
		}
		true
	}

	/// Whether everything in this view is also in the wide one. The eyes have moved that far since then.
	fn holds(&self, view: &[f32; 16], [x, y, z]: [f32; 3]) -> bool {
		if !(length(x, y, z) <= MOVE) || !only_turned(view) {
			return false;
		}
		let (ax, ay, az, ux, uy, uz, fx, fy, fz) = (view[0], view[4], view[8], view[1], view[5], view[9], view[3], view[7], view[11]);
		// The four edges of the view point to front + across + up, with any of the last two turned around.
		let (front_x, front_y, front_z) = (ay * uz - az * uy, az * ux - ax * uz, ax * uy - ay * ux);
		let (across_x, across_y, across_z) = (uy * fz - uz * fy, uz * fx - ux * fz, ux * fy - uy * fx);
		let (up_x, up_y, up_z) = (fy * az - fz * ay, fz * ax - fx * az, fx * ay - fy * ax);
		let facing = fx * front_x + fy * front_y + fz * front_z;
		if facing == 0.0 {
			return false;
		}
		let mirrored = facing.signum();
		for side in self.sides.chunks_exact(4) {
			let (a, b, c) = (side[0], side[1], side[2]);
			if !(a * x + b * y + c * z + side[3] >= 0.0) {
				return false;
			}
			let front = mirrored * (a * front_x + b * front_y + c * front_z);
			if !(front >= (a * across_x + b * across_y + c * across_z).abs() + (a * up_x + b * up_y + c * up_z).abs()) {
				return false;
			}
		}
		true
	}
}

/// How much smaller a row has to get for a view that is a degree wider on both sides. Not above 0 if that can't be.
fn wider(view: &[f32; 16], row: usize) -> f32 {
	let slope = length(view[3], view[7], view[11]) / length(view[row], view[row + 4], view[row + 8]);
	slope * (1.0 - slope * TURN) / (slope + TURN)
}

/// Whether the eyes are where the view starts.
fn only_turned(view: &[f32; 16]) -> bool {
	view[12] == 0.0 && view[13] == 0.0 && view[15] == 0.0
}

fn minus(a: [f64; 3], b: [f64; 3]) -> [f32; 3] {
	std::array::from_fn(|i| (a[i] - b[i]) as f32)
}

fn length(x: f32, y: f32, z: f32) -> f32 {
	(x * x + y * y + z * z).sqrt()
}
