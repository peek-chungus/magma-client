//! Jobs that the processor has in Minecraft, written the same way in Java and in Rust. Everything they work on is made up from numbers,
//! or is the saved land, so that both get exactly the same work and have to come to the same result.

use std::f64::consts::PI;
use std::path::Path;
use std::time::Instant;
use std::{hint, io, ptr, slice};

use crate::camera;
use crate::draws::{self, Batch, COMMAND};
use crate::files::{Land, SECTIONS, SIDES, Views};
use crate::search::Search;

/// How many directions the search is measured for.
pub const DIRECTIONS: usize = 36;

const MOBS: usize = 200;
const PARTS: usize = 6;
const CORNERS: usize = 24;
/// The size of one corner of a mob, in bytes.
const CORNER: usize = 36;

/// A section and the blocks around it.
const EDGE: usize = 18;
const BLOCKS: usize = EDGE * EDGE * EDGE;
const PIECES: usize = 16;
/// The size of one corner of the land, in bytes.
const LAND_CORNER: usize = 16;

/// One chunk is worked out at 5 x 5 places with 49 heights each, and what is between them follows from those.
const WIDE: usize = 5;
const HIGH: usize = 49;
const POINTS: usize = WIDE * WIDE * HIGH;
const OCTAVES: usize = 8;

pub struct Jobs {
	land: Land,
	search: Search,
	eyes: [f64; 3],
	views: Vec<[f32; 16]>,
	batches: Vec<Batch>,
	sines: Vec<f32>,
	model: Model,
	mobs: Vec<[f32; 5]>,
	pieces: Vec<Piece>,
	around: Vec<[Around; 4]>,
	noises: Vec<Noise>,
}

impl Jobs {
	pub fn new(folder: &Path, size: &str) -> io::Result<Jobs> {
		let land = Land::read(folder)?;
		let views = Views::read(folder, size)?;
		let view = &views.views[0];
		let turn = |i| camera::times(&view.projection, &camera::rotation(i as f32 * 360.0 / DIRECTIONS as f32, view.pitch));
		let mut random = Random(1);
		Ok(Jobs {
			search: Search::new(&land),
			eyes: view.eyes,
			views: (0..DIRECTIONS).map(turn).collect(),
			batches: Vec::new(),
			sines: (0..65536).map(|i| sine(i as f64 * PI / 32768.0) as f32).collect(),
			model: Model::new(),
			mobs: (0..MOBS).map(|_| [random.part() * 32.0, random.part() * 4.0, random.part() * 32.0, random.part() * 6.0, random.part() * 6.0]).collect(),
			pieces: (0..PIECES as i32).map(|i| Piece::new((i & 3) * 16, 48 + (i >> 2 & 1) * 16, (i >> 3) * 16)).collect(),
			around: around(),
			noises: (0..OCTAVES).map(|_| Noise::new(&mut random)).collect(),
			land,
		})
	}

	/// Room for the result of every job, in bytes.
	pub fn room(&self) -> usize {
		(self.land.areas.len() * self.land.layers.len() * SECTIONS * SIDES * COMMAND * 4)
			.max(MOBS * PARTS * CORNERS * CORNER)
			.max(PIECES * 4096 * 6 * 4 * LAND_CORNER)
			.max(POINTS * 8)
	}

	/// Finds what is in view. Gives back how many sections that are.
	pub fn search(&mut self, direction: usize) -> i32 {
		self.search.run(&self.views[direction], self.eyes);
		self.search.found() as i32
	}

	/// Lists what the card has to draw for the last search. Gives back how many commands that are.
	///
	/// # Safety
	/// There must be `room()` behind `out`, as in all other jobs.
	pub unsafe fn list(&mut self, out: *mut u8) -> i32 {
		let mut count = 0;
		for layer in 0..self.land.layers.len() {
			count = unsafe { draws::write(&self.land, layer, &self.search, self.eyes, 1, out as *mut i32, count, &mut self.batches) };
		}
		count as i32
	}

	/// Moves the arms, legs and heads of 200 mobs, and writes down all corners the way the game has them. Gives back how many corners.
	///
	/// # Safety
	/// See `list`.
	pub unsafe fn mobs(&self, out: *mut u8) -> i32 {
		let mut to = out;
		for mob in &self.mobs {
			let [x, y, z, yaw, walk] = *mob;
			let (sin, cos) = (self.sin(yaw), self.cos(yaw));
			let swing = self.cos(walk) * 0.8;
			for part in 0..PARTS {
				let pivot = self.model.pivots[part];
				let (pitch, roll) = (self.model.swings[part] * swing, self.model.swings[part] * 0.1);
				let (sin_x, cos_x, sin_z, cos_z) = (self.sin(pitch), self.cos(pitch), self.sin(roll), self.cos(roll));
				// The part turns around its own middle first, and then together with the mob.
				let a = [cos_z, -sin_z, 0.0, cos_x * sin_z, cos_x * cos_z, -sin_x, sin_x * sin_z, sin_x * cos_z, cos_x];
				let turn = [
					cos * a[0] + sin * a[6],
					cos * a[1] + sin * a[7],
					cos * a[2] + sin * a[8],
					a[3],
					a[4],
					a[5],
					cos * a[6] - sin * a[0],
					cos * a[7] - sin * a[1],
					cos * a[8] - sin * a[2],
				];
				let (move_x, move_y, move_z) = (x + cos * pivot[0] + sin * pivot[2], y + pivot[1], z + cos * pivot[2] - sin * pivot[0]);
				for face in 0..6 {
					let normal = NORMALS[face];
					let normal_x = turn[0] * normal[0] + turn[1] * normal[1] + turn[2] * normal[2];
					let normal_y = turn[3] * normal[0] + turn[4] * normal[1] + turn[5] * normal[2];
					let normal_z = turn[6] * normal[0] + turn[7] * normal[1] + turn[8] * normal[2];
					let packed = byte(normal_x) | byte(normal_y) << 8 | byte(normal_z) << 16;
					for corner in &self.model.corners[(part * 6 + face) * 4..][..4] {
						let [px, py, pz, u, v] = *corner;
						unsafe {
							let floats = to as *mut f32;
							let ints = to as *mut i32;
							floats.write_unaligned(turn[0] * px + turn[1] * py + turn[2] * pz + move_x);
							floats.add(1).write_unaligned(turn[3] * px + turn[4] * py + turn[5] * pz + move_y);
							floats.add(2).write_unaligned(turn[6] * px + turn[7] * py + turn[8] * pz + move_z);
							ints.add(3).write_unaligned(-1);
							floats.add(4).write_unaligned(u);
							floats.add(5).write_unaligned(v);
							ints.add(6).write_unaligned(10 << 16);
							ints.add(7).write_unaligned(240 << 16 | 240);
							ints.add(8).write_unaligned(packed);
							to = to.add(CORNER);
						}
					}
				}
			}
		}
		unsafe { to.offset_from(out) as i32 / CORNER as i32 }
	}

	fn sin(&self, angle: f32) -> f32 {
		self.sines[(angle * 10430.378) as i32 as usize & 65535]
	}

	fn cos(&self, angle: f32) -> f32 {
		self.sines[(angle * 10430.378 + 16384.0) as i32 as usize & 65535]
	}

	/// Turns 16 sections of blocks into faces, with smooth shadows in the corners. Gives back how many corners.
	///
	/// # Safety
	/// See `list`.
	pub unsafe fn faces(&self, out: *mut u8) -> i32 {
		let mut to = out as *mut i32;
		for piece in &self.pieces {
			for y in 1..17 {
				for z in 1..17 {
					for x in 1..17 {
						let at = (y * EDGE + z) * EDGE + x;
						let block = piece.blocks[at];
						if block == 0 {
							continue;
						}
						for side in 0..6 {
							let front = at.wrapping_add_signed(FRONT[side]);
							if piece.blocks[front] != 0 {
								continue;
							}
							let texture = (block as i32 * 6 + side as i32) * 16;
							for (corner, about) in self.around[side].iter().enumerate() {
								let (one, two) = (at.wrapping_add_signed(about.one), at.wrapping_add_signed(about.two));
								let both = at.wrapping_add_signed(about.both);
								let (one_full, two_full) = (piece.blocks[one] != 0, piece.blocks[two] != 0);
								// Behind two full blocks nobody can see the third.
								let both_full = one_full && two_full || piece.blocks[both] != 0;
								let own = piece.light[front] as i32;
								let light = own
									+ if one_full { own } else { piece.light[one] as i32 }
									+ if two_full { own } else { piece.light[two] as i32 }
									+ if both_full { own } else { piece.light[both] as i32 };
								let shade = SHADES[side] * DARK[one_full as usize + two_full as usize + both_full as usize];
								let gray = (shade * 255.0) as i32;
								let [px, py, pz] = about.place.map(|part| part as i32);
								unsafe {
									to.write((x as i32 + px) * 2048 & 0xFFFF | ((y as i32 + py) * 2048 & 0xFFFF) << 16);
									to.add(1).write((z as i32 + pz) * 2048 & 0xFFFF | light << 18);
									to.add(2)
										.write((texture & 1023) * 32 + (corner as i32 & 1) * 511 | ((texture >> 10) * 32 + (corner as i32 >> 1) * 511) << 16);
									to.add(3).write(gray | gray << 8 | gray << 16 | 255 << 24);
									to = to.add(4);
								}
							}
						}
					}
				}
			}
		}
		unsafe { (to as *mut u8).offset_from(out) as i32 / LAND_CORNER as i32 }
	}

	/// Works out where one new chunk has stone and where it has air. Gives back how many places.
	///
	/// # Safety
	/// See `list`.
	pub unsafe fn noise(&self, out: *mut u8) -> i32 {
		let out = out as *mut f64;
		let mut count = 0;
		for x in 0..WIDE {
			for z in 0..WIDE {
				for y in 0..HIGH {
					let mut sum = 0.0;
					let (mut scale, mut weight) = (1.0 / 128.0, 1.0);
					for noise in &self.noises {
						sum += noise.at(x as f64 * 4.0 * scale, y as f64 * 8.0 * scale, z as f64 * 4.0 * scale) * weight;
						scale *= 2.0;
						weight *= 0.5;
					}
					unsafe { out.add(count).write(sum) };
					count += 1;
				}
			}
		}
		count as i32
	}

	/// The same as `noise`, but the processor works on four heights at once. Java has no finished way to ask for that.
	///
	/// # Safety
	/// See `list`.
	#[cfg(target_feature = "avx2")]
	pub unsafe fn noise_wide(&self, out: *mut u8) -> i32 {
		use std::arch::x86_64::*;
		let out = out as *mut f64;
		let mut count = 0;
		for x in 0..WIDE {
			for z in 0..WIDE {
				let mut y = 0;
				while y < HIGH {
					unsafe {
						let heights = _mm256_setr_pd(y as f64, (y + 1) as f64, (y + 2) as f64, (y + 3) as f64);
						let mut sum = _mm256_setzero_pd();
						let (mut scale, mut weight) = (1.0 / 128.0, 1.0);
						for noise in &self.noises {
							let up = _mm256_mul_pd(_mm256_mul_pd(heights, _mm256_set1_pd(8.0)), _mm256_set1_pd(scale));
							sum = _mm256_add_pd(sum, _mm256_mul_pd(noise.four(x as f64 * 4.0 * scale, up, z as f64 * 4.0 * scale), _mm256_set1_pd(weight)));
							scale *= 2.0;
							weight *= 0.5;
						}
						let mut four = [0.0; 4];
						_mm256_storeu_pd(four.as_mut_ptr(), sum);
						let some = (HIGH - y).min(4);
						ptr::copy_nonoverlapping(four.as_ptr(), out.add(count), some);
						count += some;
						y += 4;
					}
				}
			}
		}
		count as i32
	}
}

/// Random numbers that are the same in every language.
struct Random(u32);

impl Random {
	fn next(&mut self) -> u32 {
		self.0 ^= self.0 << 13;
		self.0 ^= self.0 >> 17;
		self.0 ^= self.0 << 5;
		self.0
	}

	/// From 0 to just below 1.
	fn part(&mut self) -> f32 {
		(self.next() >> 8) as f32 / 16777216.0
	}
}

/// The language's own sine can differ in the last digit. This one only adds and multiplies.
fn sine(angle: f64) -> f64 {
	let turned = if angle > PI * 1.5 {
		angle - PI * 2.0
	} else if angle > PI * 0.5 {
		PI - angle
	} else {
		angle
	};
	let square = turned * turned;
	let (mut sum, mut term) = (turned, turned);
	for i in 1..12 {
		term *= -square / ((2 * i) * (2 * i + 1)) as f64;
		sum += term;
	}
	sum
}

/// Whole numbers in a byte, as the game packs directions.
fn byte(value: f32) -> i32 {
	(value.clamp(-1.0, 1.0) * 127.0) as i32 & 255
}

/// West, east, down, up, north, south.
const NORMALS: [[f32; 3]; 6] = [[-1.0, 0.0, 0.0], [1.0, 0.0, 0.0], [0.0, -1.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, -1.0], [0.0, 0.0, 1.0]];

/// Something with a head, a body, two arms and two legs.
struct Model {
	pivots: [[f32; 3]; PARTS],
	/// How far and in which direction each part swings while walking.
	swings: [f32; PARTS],
	/// For each part and face four corners: the place, and the place on the texture.
	corners: Vec<[f32; 5]>,
}

impl Model {
	fn new() -> Model {
		let sizes = [[4.0, 8.0, 4.0], [4.0, 12.0, 2.0], [2.0, 12.0, 2.0], [2.0, 12.0, 2.0], [2.0, 12.0, 2.0], [2.0, 12.0, 2.0]];
		let mut corners = Vec::new();
		for size in sizes {
			let size: [f32; 3] = size;
			for normal in NORMALS {
				let axis = normal.iter().position(|&part| part != 0.0).unwrap();
				for corner in 0..4 {
					let (right, up) = ((corner == 1 || corner == 2) as i32 as f32, (corner >> 1) as f32);
					let mut place = [0.0; 3];
					place[axis] = normal[axis] * size[axis] / 16.0;
					place[(axis + 1) % 3] = (right * 2.0 - 1.0) * size[(axis + 1) % 3] / 16.0;
					place[(axis + 2) % 3] = (up * 2.0 - 1.0) * size[(axis + 2) % 3] / 16.0;
					corners.push([place[0], place[1], place[2], right * 0.125, up * 0.25]);
				}
			}
		}
		Model {
			pivots: [[0.0, 1.5, 0.0], [0.0, 1.125, 0.0], [-0.375, 1.125, 0.0], [0.375, 1.125, 0.0], [-0.125, 0.375, 0.0], [0.125, 0.375, 0.0]],
			swings: [0.1, 0.0, 1.0, -1.0, -1.4, 1.4],
			corners,
		}
	}
}

const FRONT: [isize; 6] = [-1, 1, -((EDGE * EDGE) as isize), (EDGE * EDGE) as isize, -(EDGE as isize), EDGE as isize];
const SHADES: [f32; 6] = [0.6, 0.6, 0.5, 1.0, 0.8, 0.8];
const DARK: [f32; 4] = [1.0, 0.8, 0.6, 0.4];

/// The blocks that throw their shadow on one corner of a face, and where the corner is.
#[derive(Clone, Copy)]
struct Around {
	one: isize,
	two: isize,
	both: isize,
	place: [i8; 3],
}

fn around() -> Vec<[Around; 4]> {
	let step = [1, (EDGE * EDGE) as isize, EDGE as isize];
	(0..6)
		.map(|side| {
			let (axis, front) = (side >> 1, side & 1);
			std::array::from_fn(|corner| {
				let (right, up) = ((corner == 1 || corner == 2) as usize, corner >> 1);
				let (first, second) = ((axis + 1) % 3, (axis + 2) % 3);
				let out = step[axis] * (front as isize * 2 - 1);
				let (one, two) = (step[first] * (right as isize * 2 - 1), step[second] * (up as isize * 2 - 1));
				let mut place = [0; 3];
				place[axis] = front as i8;
				place[first] = right as i8;
				place[second] = up as i8;
				Around { one: out + one, two: out + two, both: out + one + two, place }
			})
		})
		.collect()
}

struct Piece {
	/// 0 is air. Along x first, then z, then y.
	blocks: Vec<u8>,
	light: Vec<u8>,
}

impl Piece {
	/// Hills with grass, dirt, stone and caves.
	fn new(from_x: i32, from_y: i32, from_z: i32) -> Piece {
		let (mut blocks, mut light) = (vec![0; BLOCKS], vec![0; BLOCKS]);
		let mut at = 0;
		for y in from_y - 1..from_y + 17 {
			for z in from_z - 1..from_z + 17 {
				for x in from_x - 1..from_x + 17 {
					let top = 56 + (smooth(x, 0, z) * 24 >> 8);
					let cave = smooth(x, y + 1000, z) > 150;
					blocks[at] = if y > top || cave {
						0
					} else if y == top {
						1
					} else if y > top - 4 {
						2
					} else {
						3
					};
					light[at] = (15 - (top - y).clamp(0, 12)) as u8;
					at += 1;
				}
			}
		}
		Piece { blocks, light }
	}
}

/// A random number from 0 to 255 for each place, which changes little by little.
fn smooth(x: i32, y: i32, z: i32) -> i32 {
	let (cell_x, cell_y, cell_z) = (x >> 3, y >> 3, z >> 3);
	let (x, y, z) = (x & 7, y & 7, z & 7);
	let mut sum = 0;
	for i in 0..8 {
		let (right, up, back) = (i & 1, i >> 1 & 1, i >> 2);
		let weight = (if right == 1 { x } else { 8 - x }) * (if up == 1 { y } else { 8 - y }) * (if back == 1 { z } else { 8 - z });
		let mut number =
			(cell_x + right).wrapping_mul(374761393).wrapping_add((cell_y + up).wrapping_mul(668265263)).wrapping_add((cell_z + back).wrapping_mul(1274126177));
		number = (number ^ ((number as u32) >> 13) as i32).wrapping_mul(1274126177);
		sum += (((number as u32) >> 16) & 255) as i32 * weight;
	}
	sum >> 9
}

/// Ken Perlin's noise. The game makes its land from many of these.
struct Noise {
	/// All numbers from 0 to 255 in a random order, twice.
	order: [i32; 512],
	/// A direction for each number.
	slopes: [[f64; 256]; 3],
}

impl Noise {
	fn new(random: &mut Random) -> Noise {
		let mut order = [0; 512];
		for i in 0..256 {
			order[i] = i as i32;
		}
		for i in 0..256 {
			order.swap(i, i + (random.next() as usize) % (256 - i));
		}
		order.copy_within(0..256, 256);
		let slopes = std::array::from_fn(|axis| std::array::from_fn(|i| SLOPES[i & 15][axis]));
		Noise { order, slopes }
	}

	fn at(&self, x: f64, y: f64, z: f64) -> f64 {
		let (cell_x, cell_y, cell_z) = (x.floor(), y.floor(), z.floor());
		let (x, y, z) = (x - cell_x, y - cell_y, z - cell_z);
		let (i, j, k) = (cell_x as i32 & 255, cell_y as i32 & 255, cell_z as i32 & 255);
		let order = |i: i32| self.order[(i & 511) as usize];
		let (left, right) = (order(i), order(i + 1));
		let (a, b, c, d) = (order(left + j), order(left + j + 1), order(right + j), order(right + j + 1));
		let slope = |number: i32, x: f64, y: f64, z: f64| {
			let number = number as usize & 255;
			self.slopes[0][number] * x + self.slopes[1][number] * y + self.slopes[2][number] * z
		};
		let (across, up, back) = (ease(x), ease(y), ease(z));
		mix(
			back,
			mix(
				up,
				mix(across, slope(order(a + k), x, y, z), slope(order(c + k), x - 1.0, y, z)),
				mix(across, slope(order(b + k), x, y - 1.0, z), slope(order(d + k), x - 1.0, y - 1.0, z)),
			),
			mix(
				up,
				mix(across, slope(order(a + k + 1), x, y, z - 1.0), slope(order(c + k + 1), x - 1.0, y, z - 1.0)),
				mix(across, slope(order(b + k + 1), x, y - 1.0, z - 1.0), slope(order(d + k + 1), x - 1.0, y - 1.0, z - 1.0)),
			),
		)
	}

	/// The same for four heights at once.
	#[cfg(target_feature = "avx2")]
	unsafe fn four(&self, x: f64, y: std::arch::x86_64::__m256d, z: f64) -> std::arch::x86_64::__m256d {
		use std::arch::x86_64::*;
		unsafe {
			let (cell_x, cell_z) = (x.floor(), z.floor());
			let cell_y = _mm256_floor_pd(y);
			let (x, y, z) = (x - cell_x, _mm256_sub_pd(y, cell_y), z - cell_z);
			let (i, k) = (cell_x as i32 & 255, cell_z as i32 & 255);
			let j = _mm_and_si128(_mm256_cvtpd_epi32(cell_y), _mm_set1_epi32(255));
			let order = |at: __m128i| _mm_i32gather_epi32::<4>(self.order.as_ptr(), _mm_and_si128(at, _mm_set1_epi32(511)));
			let plus = |at: __m128i, more: i32| _mm_add_epi32(at, _mm_set1_epi32(more));
			let left = _mm_add_epi32(j, _mm_set1_epi32(self.order[i as usize]));
			let right = _mm_add_epi32(j, _mm_set1_epi32(self.order[i as usize + 1]));
			let (a, b, c, d) = (order(left), order(plus(left, 1)), order(right), order(plus(right, 1)));
			let slope = |number: __m128i, x: f64, y: __m256d, z: f64| {
				let number = _mm_and_si128(number, _mm_set1_epi32(255));
				let part = |axis: usize| _mm256_i32gather_pd::<8>(self.slopes[axis].as_ptr(), number);
				_mm256_add_pd(_mm256_add_pd(_mm256_mul_pd(part(0), _mm256_set1_pd(x)), _mm256_mul_pd(part(1), y)), _mm256_mul_pd(part(2), _mm256_set1_pd(z)))
			};
			let mix = |part: __m256d, a: __m256d, b: __m256d| _mm256_add_pd(a, _mm256_mul_pd(part, _mm256_sub_pd(b, a)));
			let below = _mm256_sub_pd(y, _mm256_set1_pd(1.0));
			let (across, back) = (_mm256_set1_pd(ease(x)), _mm256_set1_pd(ease(z)));
			// y * y * y * (y * (y * 6 - 15) + 10)
			let inner = _mm256_add_pd(_mm256_mul_pd(y, _mm256_sub_pd(_mm256_mul_pd(y, _mm256_set1_pd(6.0)), _mm256_set1_pd(15.0))), _mm256_set1_pd(10.0));
			let up = _mm256_mul_pd(_mm256_mul_pd(_mm256_mul_pd(y, y), y), inner);
			mix(
				back,
				mix(
					up,
					mix(across, slope(order(plus(a, k)), x, y, z), slope(order(plus(c, k)), x - 1.0, y, z)),
					mix(across, slope(order(plus(b, k)), x, below, z), slope(order(plus(d, k)), x - 1.0, below, z)),
				),
				mix(
					up,
					mix(across, slope(order(plus(a, k + 1)), x, y, z - 1.0), slope(order(plus(c, k + 1)), x - 1.0, y, z - 1.0)),
					mix(across, slope(order(plus(b, k + 1)), x, below, z - 1.0), slope(order(plus(d, k + 1)), x - 1.0, below, z - 1.0)),
				),
			)
		}
	}
}

/// The twelve ways to the edges of a cube, four of them twice.
const SLOPES: [[f64; 3]; 16] = [
	[1.0, 1.0, 0.0],
	[-1.0, 1.0, 0.0],
	[1.0, -1.0, 0.0],
	[-1.0, -1.0, 0.0],
	[1.0, 0.0, 1.0],
	[-1.0, 0.0, 1.0],
	[1.0, 0.0, -1.0],
	[-1.0, 0.0, -1.0],
	[0.0, 1.0, 1.0],
	[0.0, -1.0, 1.0],
	[0.0, 1.0, -1.0],
	[0.0, -1.0, -1.0],
	[1.0, 1.0, 0.0],
	[0.0, -1.0, 1.0],
	[-1.0, 1.0, 0.0],
	[0.0, -1.0, -1.0],
];

fn ease(part: f64) -> f64 {
	part * part * part * (part * (part * 6.0 - 15.0) + 10.0)
}

fn mix(part: f64, a: f64, b: f64) -> f64 {
	a + part * (b - a)
}

/// How long to get warm, and how long each try is at least, in nanoseconds.
const WARM_UP: u64 = 1_000_000_000;
const TRY: u64 = 10_000_000;
const TRIES: usize = 31;

/// How long something takes in nanoseconds, the middle of all tries.
fn measure(job: &mut dyn FnMut() -> i32) -> f64 {
	let mut time = |times: u64| {
		let began = Instant::now();
		for _ in 0..times {
			hint::black_box(job());
		}
		began.elapsed().as_nanos() as u64
	};
	let (mut spent, mut times) = (0, 1);
	while spent < WARM_UP {
		let took = time(times);
		if took < TRY {
			times *= 2;
		}
		spent += took;
	}
	let mut tries: Vec<f64> = (0..TRIES).map(|_| time(times) as f64 / times as f64).collect();
	tries.sort_by(f64::total_cmp);
	tries[TRIES / 2]
}

/// Measures one job. It gives back how much of `out` it filled, in things of `size` bytes, or its result if that is 0.
fn line(name: &str, times: usize, out: *const u8, size: usize, mut job: impl FnMut() -> i32) -> String {
	let began = Instant::now();
	let count = job();
	let first = began.elapsed().as_nanos() as f64 / 1e3 / times as f64;
	let micros = measure(&mut job) / 1e3 / times as f64;
	let result = if size > 0 { sum(unsafe { slice::from_raw_parts(out, count as usize * size) }) } else { count };
	format!("\"{name}\": {{\"micros\": {micros:.4}, \"firstMicros\": {first:.4}, \"result\": {result}}}")
}

/// One number for everything that a job wrote down.
fn sum(out: &[u8]) -> i32 {
	out.chunks_exact(4).fold(0i32, |sum, part| sum.wrapping_mul(31).wrapping_add(i32::from_le_bytes(part.try_into().unwrap())))
}

/// Measures all jobs and gives back the results, to be compared with the Java program's.
pub fn run(folder: &Path, size: &str) -> io::Result<String> {
	let mut jobs = Jobs::new(folder, size)?;
	let mut out = vec![0u8; jobs.room()];
	let to = out.as_mut_ptr();
	let mut lines = vec![line("search", DIRECTIONS, to, 0, || (0..DIRECTIONS).map(|direction| jobs.search(direction)).sum())];
	lines.push(line("list", 1, to, 0, || unsafe { jobs.list(to) }));
	lines.push(line("mobs", 1, to, CORNER, || unsafe { jobs.mobs(to) }));
	lines.push(line("faces", 1, to, LAND_CORNER, || unsafe { jobs.faces(to) }));
	lines.push(line("noise", 1, to, 8, || unsafe { jobs.noise(to) }));
	#[cfg(target_feature = "avx2")]
	lines.push(line("noiseWide", 1, to, 8, || unsafe { jobs.noise_wide(to) }));
	Ok(format!("{{\n\t\"program\": \"Rust\",\n\t\"jobs\": {{\n\t\t{}\n\t}}\n}}\n", lines.join(",\n\t\t")))
}
