//! Writes the list of what the card has to draw.

use crate::files::{Land, SECTIONS, SEE_THROUGH, SIDES};
use crate::search::Search;

/// The size of a command, in numbers. The card only reads the first five.
pub const COMMAND: usize = 8;
/// The side of faces that don't look straight in one direction. They are always drawn.
const ANY: usize = 5;

/// What gets drawn with one call: some commands for one area.
#[derive(Clone, Copy)]
pub struct Batch {
	pub area: u32,
	pub first: u32,
	pub count: u32,
}

/// Leaves out faces that look away from the player. Gives back how many commands there are after this layer. `times` is how often to draw each.
///
/// # Safety
/// There must be room for seven commands per section behind `list`.
pub unsafe fn write(
	land: &Land,
	layer: usize,
	search: &Search,
	eyes: [f64; 3],
	times: i32,
	list: *mut i32,
	mut count: usize,
	batches: &mut Vec<Batch>,
) -> usize {
	batches.clear();
	let see_through = land.layers[layer] == SEE_THROUGH;
	for &area in &search.areas {
		let at = area as usize;
		let found = search.counts[at] as usize;
		if found == 0 || land.areas[at].corners[layer].is_empty() {
			continue;
		}
		let first = count;
		let numbers = SECTIONS * SIDES * 4;
		let from = (layer * land.areas.len() + at) * numbers;
		let draws = &land.draws[from..from + numbers];
		let corner = land.areas[at].corner;
		let near = [eyes[0] - corner[0] as f64, eyes[1] - corner[1] as f64, eyes[2] - corner[2] as f64];
		for &place in &search.places[at * SECTIONS..at * SECTIONS + found] {
			let draws = &draws[place as usize * SIDES * 4..][..SIDES * 4];
			if see_through {
				let draw = &draws[ANY * 4..][..4];
				if draw[0] > 0 {
					unsafe { put(list, count, draw[0], times, draw) };
					count += 1;
				}
				continue;
			}
			let sides = facing(near, place);
			// Sides that lie next to each other in memory become one command.
			let (mut indices, mut start) = (0, 0);
			for side in 0..SIDES {
				let draw = &draws[side * 4..][..4];
				if sides & 1 << side != 0 {
					if indices == 0 {
						start = side;
					}
					indices += draw[0];
				} else if indices > 0 {
					unsafe { put(list, count, indices, times, &draws[start * 4..][..4]) };
					count += 1;
					indices = 0;
				}
			}
			if indices > 0 {
				unsafe { put(list, count, indices, times, &draws[start * 4..][..4]) };
				count += 1;
			}
		}
		if count > first {
			batches.push(Batch { area, first: first as u32, count: (count - first) as u32 });
		}
	}
	count
}

unsafe fn put(list: *mut i32, at: usize, indices: i32, times: i32, draw: &[i32]) {
	unsafe {
		let command = list.add(at * COMMAND);
		command.write(indices);
		command.add(1).write(times);
		command.add(2).write(draw[1]);
		command.add(3).write(draw[2]);
		command.add(4).write(draw[3]);
	}
}

/// Which sides of a section can look at the player: east, up, south, west, north, any, down.
fn facing(near: [f64; 3], place: u16) -> u32 {
	let x = near[0] - ((place & 7) << 4) as f64;
	let y = near[1] - ((place >> 3 & 7) << 4) as f64;
	let z = near[2] - ((place >> 6) << 4) as f64;
	(x >= 0.0) as u32
		| ((y >= 0.0) as u32) << 1
		| ((z >= 0.0) as u32) << 2
		| ((x < 16.0) as u32) << 3
		| ((z < 16.0) as u32) << 4
		| 1 << ANY
		| ((y < 16.0) as u32) << 6
}
