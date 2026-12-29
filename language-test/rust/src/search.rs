//! Finds the sections that are in view. Starts where the player is and goes on through every side that can be seen through.

use crate::files::{Land, SECTIONS};

const ALL_SIDES: u8 = 63;

pub struct Search {
	width: usize,
	height: usize,
	corner: [i32; 3],
	/// Down, up, north, south, west, east. The opposite side is always the number with the last bit turned around.
	steps: [isize; 6],

	// What is known about each section.
	corners: Vec<[i32; 3]>,
	visibility: Vec<u64>,
	area: Vec<i32>,
	place: Vec<u16>,
	filled: Vec<bool>,
	/// The sides that have another section behind them.
	neighbors: Vec<u8>,

	// How the search got there. Only valid if it is the number of this search.
	number: u32,
	seen: Vec<u32>,
	came: Vec<u8>,
	ways: Vec<u8>,
	turns: Vec<u8>,
	far: Vec<u8>,
	queue: Vec<u32>,

	// What it found.
	/// The areas, the nearest first.
	pub areas: Vec<u32>,
	area_seen: Vec<u32>,
	/// For each area, how many of its sections are in view, and their places there.
	pub counts: Vec<u32>,
	pub places: Vec<u16>,
}

impl Search {
	pub fn new(land: &Land) -> Search {
		let (width, height) = (land.width, land.height);
		let sections = width * width * height;
		let mut corners = Vec::with_capacity(sections);
		let mut neighbors = Vec::with_capacity(sections);
		for z in 0..width {
			for x in 0..width {
				for y in 0..height {
					corners.push([land.corner[0] + x as i32 * 16, land.corner[1] + y as i32 * 16, land.corner[2] + z as i32 * 16]);
					let mut sides = 0;
					for (side, inside) in [y > 0, y + 1 < height, z > 0, z + 1 < width, x > 0, x + 1 < width].into_iter().enumerate() {
						sides |= (inside as u8) << side;
					}
					neighbors.push(sides);
				}
			}
		}
		let (row, layer) = (height as isize, (width * height) as isize);
		Search {
			width,
			height,
			corner: land.corner,
			steps: [-1, 1, -layer, layer, -row, row],
			corners,
			visibility: land.visibility.clone(),
			area: land.area.clone(),
			place: land.place.clone(),
			filled: land.filled.clone(),
			neighbors,
			number: 0,
			seen: vec![0; sections],
			came: vec![0; sections],
			ways: vec![0; sections],
			turns: vec![0; sections],
			far: vec![0; sections],
			queue: Vec::with_capacity(sections),
			areas: Vec::with_capacity(land.areas.len()),
			area_seen: vec![0; land.areas.len()],
			counts: vec![0; land.areas.len()],
			places: vec![0; land.areas.len() * SECTIONS],
		}
	}

	/// The number of the section that the eyes are in.
	pub fn section(&self, eyes: [f64; 3]) -> usize {
		let [x, y, z] = std::array::from_fn(|i| ((eyes[i].floor() as i32 - self.corner[i]) >> 4) as usize);
		(z * self.width + x) * self.height + y
	}

	/// A view is a projection times a rotation.
	pub fn run(&mut self, view: &[f32; 16], eyes: [f64; 3]) {
		let planes = Planes::new(view, eyes);
		self.number += 1;
		self.areas.clear();
		self.queue.clear();
		let start = self.section(eyes);
		self.seen[start] = self.number;
		self.came[start] = 0;
		self.ways[start] = ALL_SIDES;
		self.turns[start] = 0;
		self.far[start] = 0;
		self.queue.push(start as u32);
		let mut next = 0;
		while next < self.queue.len() {
			let at = self.queue[next] as usize;
			next += 1;
			if self.turns[at] > 1 || !planes.touch(self.corners[at]) {
				continue;
			}
			let (filled, area) = (self.filled[at], self.area[at]);
			if area >= 0 {
				let area = area as usize;
				if self.area_seen[area] != self.number {
					self.area_seen[area] = self.number;
					self.counts[area] = 0;
					self.areas.push(area as u32);
				}
				if filled {
					self.places[area * SECTIONS + self.counts[area] as usize] = self.place[at];
					self.counts[area] += 1;
				}
			}
			let (came, ways, turns, far) = (self.came[at], self.ways[at], self.turns[at], self.far[at] + 1);
			let mut out = if at == start { ALL_SIDES } else { through(self.visibility[at], came) } & ways & self.neighbors[at];
			while out != 0 {
				let side = out.trailing_zeros() as usize;
				out &= out - 1;
				let to = at.wrapping_add_signed(self.steps[side]);
				if self.seen[to] != self.number {
					self.seen[to] = self.number;
					self.came[to] = 0;
					self.ways[to] = ways & !(1 << (side ^ 1));
					self.turns[to] = if far < 10 { 0 } else { 127 };
					self.far[to] = far;
					self.queue.push(to as u32);
				}
				self.came[to] |= 1 << side;
				// Whoever has to turn around too many corners to look at something can't see it.
				let turned = turns + (filled && came & 1 << side == 0) as u8;
				if turned < self.turns[to] {
					self.turns[to] = turned;
				}
			}
		}
	}

	pub fn found(&self) -> u32 {
		self.areas.iter().map(|&area| self.counts[area as usize]).sum()
	}
}

/// The sides that can be seen from any of the sides that the search came in through.
fn through(visibility: u64, came: u8) -> u8 {
	let (mut out, mut from) = (0, came);
	while from != 0 {
		out |= (visibility >> ((from.trailing_zeros() ^ 1) * 8)) as u8;
		from &= from - 1;
	}
	out
}

/// The six sides of the view.
struct Planes {
	eyes: [f64; 3],
	/// For each side, four numbers a to d. A place is on the inner side if a * x + b * y + c * z + d >= 0.
	sides: [[f32; 4]; 6],
}

impl Planes {
	fn new(view: &[f32; 16], eyes: [f64; 3]) -> Planes {
		let sides = std::array::from_fn(|side| {
			let sign = if side & 1 == 0 { 1.0 } else { -1.0 };
			std::array::from_fn(|i| view[i * 4 + 3] + sign * view[i * 4 + (side >> 1)])
		});
		let mut planes = Planes { eyes, sides };
		// The client moves the view back until it has some of the 8 x 8 x 8 blocks around the eyes in it.
		let low = eyes.map(|at| (at / 8.0).floor() * 8.0);
		let high = eyes.map(|at| (at / 8.0).ceil() * 8.0);
		while !planes.touch_box(low, high) {
			for i in 0..3 {
				planes.eyes[i] -= (view[i * 4 + 2] * 4.0) as f64;
			}
		}
		// From here on, only for boxes with a size of 16: d is for the corner of the box that is the farthest inside.
		for side in &mut planes.sides {
			side[3] += (side[0].max(0.0) + side[1].max(0.0) + side[2].max(0.0)) * 16.0;
		}
		planes
	}

	fn touch_box(&self, low: [f64; 3], high: [f64; 3]) -> bool {
		self.sides.iter().all(|side| {
			let at = |i: usize| side[i] * ((if side[i] < 0.0 { low[i] } else { high[i] }) - self.eyes[i]) as f32;
			at(0) + at(1) + at(2) >= -side[3]
		})
	}

	/// Whether any of a section is in view, or nearly.
	fn touch(&self, corner: [i32; 3]) -> bool {
		let x = (corner[0] as f64 - self.eyes[0]) as f32;
		let y = (corner[1] as f64 - self.eyes[1]) as f32;
		let z = (corner[2] as f64 - self.eyes[2]) as f32;
		for side in &self.sides {
			if side[0] * x + side[1] * y + side[2] * z + side[3] < 0.0 {
				return false;
			}
		}
		true
	}
}
