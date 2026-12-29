//! Reads what the client saved. The formats are described in the README.

use std::fs;
use std::io;
use std::ops::Range;
use std::path::Path;

pub const SECTIONS: usize = 512;
pub const SIDES: usize = 7;
/// Glass, water and ice, which have to be drawn after everything else.
pub const SEE_THROUGH: i32 = 2;
/// Where an area says for each of its sections where it is.
pub const PLACES: usize = 4096;

struct Reader<'a> {
	bytes: &'a [u8],
	at: usize,
}

impl<'a> Reader<'a> {
	fn new(bytes: &'a [u8], kind: i32) -> Self {
		let mut reader = Reader { bytes, at: 0 };
		assert_eq!(reader.int(), kind, "this is another kind of file");
		assert_eq!(reader.int(), 1, "this file is from another version");
		reader
	}

	fn take<const N: usize>(&mut self) -> [u8; N] {
		let piece = self.piece(N);
		self.bytes[piece].try_into().unwrap()
	}

	/// Where the next bytes are. Skips them.
	fn piece(&mut self, length: usize) -> Range<usize> {
		self.at += length;
		self.at - length..self.at
	}

	fn short(&mut self) -> u16 {
		u16::from_le_bytes(self.take())
	}

	fn int(&mut self) -> i32 {
		i32::from_le_bytes(self.take())
	}

	fn long(&mut self) -> i64 {
		i64::from_le_bytes(self.take())
	}

	fn float(&mut self) -> f32 {
		f32::from_le_bytes(self.take())
	}

	fn floats<const N: usize>(&mut self) -> [f32; N] {
		std::array::from_fn(|_| self.float())
	}

	fn double(&mut self) -> f64 {
		f64::from_le_bytes(self.take())
	}
}

/// 8 x 8 x 8 sections that are drawn together.
pub struct Area {
	pub corner: [i32; 3],
	pub places: Range<usize>,
	/// For each layer, the corners of all faces.
	pub corners: Vec<Range<usize>>,
	/// In which order the corners of see-through faces are drawn.
	pub order: Range<usize>,
}

/// All land around the player. A section is 16 x 16 x 16 blocks.
pub struct Land {
	pub bytes: Vec<u8>,
	/// In sections. They go along y first, then x, then z.
	pub width: usize,
	pub height: usize,
	pub corner: [i32; 3],
	pub color_format: i32,
	pub depth_format: i32,
	pub images: u32,
	pub frames: usize,
	pub layers: Vec<i32>,
	/// For each side of a section, eight bits that say which other sides can be seen through it.
	pub visibility: Vec<u64>,
	/// The area of each section, or -1 if there is nothing in it, and the place of the section there.
	pub area: Vec<i32>,
	pub place: Vec<u16>,
	/// Whether there are any blocks in the section.
	pub filled: Vec<bool>,
	pub areas: Vec<Area>,
	/// For each layer, area, section and side four numbers: how many indices, the first index, the first corner, the place of the section.
	pub draws: Vec<i32>,
}

impl Land {
	pub fn read(folder: &Path) -> io::Result<Land> {
		let bytes = fs::read(folder.join("land.bin"))?;
		let mut file = Reader::new(&bytes, 0x444E414C);
		let (width, height) = (file.int() as usize, file.int() as usize);
		let corner = [file.int(), file.int(), file.int()];
		let (color_format, depth_format) = (file.int(), file.int());
		let (images, frames) = (file.int() as u32, file.int() as usize);
		let (area_count, layer_count) = (file.int() as usize, file.int() as usize);
		let layers: Vec<i32> = (0..layer_count).map(|_| file.int()).collect();
		let sections = width * width * height;
		let (mut visibility, mut area, mut place, mut filled) = (vec![0; sections], vec![0; sections], vec![0; sections], vec![false; sections]);
		for i in 0..sections {
			visibility[i] = file.long() as u64;
			area[i] = file.int();
			place[i] = file.short();
			filled[i] = file.short() != 0;
		}
		let numbers = SECTIONS * SIDES * 4;
		let mut draws = vec![0; layer_count * area_count * numbers];
		let mut areas = Vec::with_capacity(area_count);
		for a in 0..area_count {
			let corner = [file.int(), file.int(), file.int()];
			let places = file.piece(PLACES);
			let mut corners = Vec::with_capacity(layer_count);
			for layer in 0..layer_count {
				let from = (layer * area_count + a) * numbers;
				draws[from..from + numbers].fill_with(|| file.int());
				let length = file.long() as usize;
				corners.push(file.piece(length));
			}
			let length = file.long() as usize;
			areas.push(Area { corner, places, corners, order: file.piece(length) });
		}
		Ok(Land { width, height, corner, color_format, depth_format, images, frames, layers, visibility, area, place, filled, areas, draws, bytes })
	}
}

pub struct Layer {
	pub areas: u32,
	pub draws: u32,
	pub indices: u64,
	/// The values for the programs on the card: the camera, and fog and textures.
	pub camera: Vec<u8>,
	pub look: Vec<u8>,
}

/// One frame of the client.
pub struct View {
	pub yaw: f32,
	pub pitch: f32,
	pub eyes: [f64; 3],
	pub rotation: [f32; 16],
	pub projection: [f32; 16],
	pub clear: [f32; 4],
	pub layers: Vec<Layer>,
	/// Area and place of each section that it drew, in that order.
	pub sections: Vec<[i32; 2]>,
}

impl View {
	/// The projection times the rotation, as the card got it from the client.
	pub fn camera(&self) -> [f32; 16] {
		std::array::from_fn(|i| f32::from_le_bytes(self.layers[0].camera[i * 4..][..4].try_into().unwrap()))
	}
}

pub struct Views {
	pub width: u32,
	pub height: u32,
	pub views: Vec<View>,
}

impl Views {
	pub fn read(folder: &Path, size: &str) -> io::Result<Views> {
		let bytes = fs::read(folder.join(format!("views-{size}.bin")))?;
		let mut file = Reader::new(&bytes, 0x57454956);
		let (width, height, count) = (file.int() as u32, file.int() as u32, file.int());
		let views = (0..count)
			.map(|_| View {
				yaw: file.float(),
				pitch: file.float(),
				eyes: [file.double(), file.double(), file.double()],
				rotation: file.floats(),
				projection: file.floats(),
				clear: file.floats(),
				layers: (0..file.int())
					.map(|_| {
						file.int();
						let (areas, draws, indices) = (file.int() as u32, file.int() as u32, file.long() as u64);
						let mut values = || {
							let length = file.int() as usize;
							bytes[file.piece(length)].to_vec()
						};
						Layer { areas, draws, indices, camera: values(), look: values() }
					})
					.collect(),
				sections: (0..file.int()).map(|_| [file.int(), file.int()]).collect(),
			})
			.collect();
		Ok(Views { width, height, views })
	}
}

pub struct Texture {
	pub width: u32,
	pub height: u32,
	pub format: i32,
	pub pixel: u32,
	/// The full size first, then each time half of it.
	pub levels: Vec<Range<usize>>,
}

pub struct Textures {
	pub bytes: Vec<u8>,
	/// How far textures get sharpened when seen at a flat angle, or 0.
	pub anisotropy: i32,
	pub blocks: Texture,
	/// The color of each brightness.
	pub light: Texture,
}

impl Textures {
	pub fn read(folder: &Path) -> io::Result<Textures> {
		let bytes = fs::read(folder.join("textures.bin"))?;
		let mut file = Reader::new(&bytes, 0x54584554);
		let anisotropy = file.int();
		let mut texture = || {
			let (width, height, levels, format, pixel) = (file.int() as u32, file.int() as u32, file.int(), file.int(), file.int() as u32);
			let levels = (0..levels).map(|level| file.piece(((width >> level).max(1) * (height >> level).max(1) * pixel) as usize)).collect();
			Texture { width, height, format, pixel, levels }
		};
		let (blocks, light) = (texture(), texture());
		Ok(Textures { anisotropy, blocks, light, bytes })
	}
}
