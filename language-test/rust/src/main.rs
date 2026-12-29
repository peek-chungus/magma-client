//! Draws the saved land from the same places as the client did and writes down how long that takes.
//! small-rust --land <folder> --size 854x480 --glfw <library> --out <file> [--pictures <folder>] [--seconds 3] [--turn 10] [--warm-up 5] [--check]
//! With --jobs, it measures single jobs of the processor instead, without a window.

use std::error::Error;
use std::fs;
use std::path::PathBuf;
use std::time::Instant;

use small::camera::{self, Matrix};
use small::card::Card;
use small::draws::{self, Batch};
use small::files::{Land, Textures, Views};
use small::kept_view::{KeptView, Step};
use small::meter::{Meter, Part};
use small::search::Search;
use small::window::Window;

/// How long nothing gets measured after the view changed, in seconds, and how fast it turns, in degrees per second.
const SETTLE: f64 = 0.5;
const TURN: f64 = 36.0;

struct Options {
	land: PathBuf,
	size: String,
	glfw: String,
	out: PathBuf,
	pictures: Option<PathBuf>,
	seconds: f64,
	turn: f64,
	warm_up: f64,
	check: bool,
	jobs: bool,
}

struct Program {
	window: Window,
	card: Card,
	land: Land,
	views: Views,
	search: Search,
	kept: KeptView,
	batches: Vec<Vec<Batch>>,
	meter: Meter,
	start: Instant,
	last: Instant,
	frame: usize,
}

fn main() -> Result<(), Box<dyn Error>> {
	let options = options()?;
	if options.jobs {
		fs::write(&options.out, small::jobs::run(&options.land, &options.size)?)?;
		return Ok(());
	}
	let began = Instant::now();
	let land = Land::read(&options.land)?;
	let views = Views::read(&options.land, &options.size)?;
	let textures = Textures::read(&options.land)?;
	let window = Window::new(&options.glfw, "Small Rust program", views.width, views.height)?;
	let mut card = Card::new(&window, &land, &textures, &options.land, views.width, views.height, options.check)?;
	card.clear = views.views[0].clear;
	let now = Instant::now();
	let mut program = Program {
		window,
		card,
		search: Search::new(&land),
		kept: KeptView::default(),
		batches: vec![Vec::new(); land.layers.len()],
		meter: Meter::default(),
		start: now,
		last: now,
		frame: 0,
		land,
		views,
	};
	let ready = began.elapsed().as_secs_f64();
	let mut measured = Vec::new();
	let mut found = Vec::new();

	program.turn(options.warm_up, 1, None)?;
	for (times, picture) in [(1, "land"), (0, "nothing")] {
		for view in 0..program.views.views.len() {
			measured.push(program.stand(view, options.seconds, times, picture)?);
			if times == 1 {
				found.push(program.compare(view));
			}
		}
		measured.push(program.turn(options.turn, times, Some(picture))?);
	}
	if let Some(folder) = &options.pictures {
		program.pictures(folder)?;
	}

	let text = format!(
		"{{\n\t\"program\": \"Rust\",\n\t\"graphics\": \"{}\",\n\t\"size\": \"{}\",\n\t\"presentMode\": \"{:?}\",\n\t\"images\": {},\n\t\"readySeconds\": {},\n\t\"searches\": {:?},\n\t\"views\": [\n\t\t{}\n\t],\n\t\"measured\": [\n\t\t{}\n\t]\n}}\n",
		program.card.name,
		options.size,
		program.card.present_mode,
		program.card.images(),
		ready,
		program.kept.steps,
		found.join(",\n\t\t"),
		measured.join(",\n\t\t")
	);
	fs::write(&options.out, text)?;
	Ok(())
}

fn options() -> Result<Options, Box<dyn Error>> {
	let mut options = Options {
		land: PathBuf::new(),
		size: "854x480".into(),
		glfw: String::new(),
		out: "small-rust.json".into(),
		pictures: None,
		seconds: 3.0,
		turn: 10.0,
		warm_up: 5.0,
		check: false,
		jobs: false,
	};
	let mut arguments = std::env::args().skip(1);
	while let Some(name) = arguments.next() {
		match name.as_str() {
			"--check" => options.check = true,
			"--jobs" => options.jobs = true,
			_ => {}
		}
		if name == "--check" || name == "--jobs" {
			continue;
		}
		let value = arguments.next().ok_or_else(|| format!("{name} needs a value"))?;
		match name.as_str() {
			"--land" => options.land = value.into(),
			"--size" => options.size = value,
			"--glfw" => options.glfw = value,
			"--out" => options.out = value.into(),
			"--pictures" => options.pictures = Some(value.into()),
			"--seconds" => options.seconds = value.parse()?,
			"--turn" => options.turn = value.parse()?,
			"--warm-up" => options.warm_up = value.parse()?,
			_ => return Err(format!("unknown option {name}").into()),
		}
	}
	Ok(options)
}

impl Program {
	/// One frame, start to end. `times` is how often everything is drawn: 1, or 0 to see how fast it would go with an endlessly fast card.
	fn frame(&mut self, view: usize, camera: &Matrix, times: i32) -> Result<(), Box<dyn Error>> {
		let time = Instant::now();
		self.window.poll_events();
		if self.window.should_close() {
			return Err("somebody closed the window".into());
		}
		let time = self.meter.add(Part::Events, time);

		let frame = self.frame;
		self.frame = (frame + 1) % self.land.frames;
		self.card.wait(frame)?;
		if let Some((works, waits)) = self.card.times(frame) {
			self.meter.card(works as f64 * self.card.nanos_per_step, waits as f64 * self.card.nanos_per_step);
		}
		let time = self.meter.add(Part::Wait, time);
		let picture = self.card.acquire(frame)?;
		let time = self.meter.add(Part::Acquire, time);

		let about = &self.views.views[view];
		let now = (time - self.start).as_nanos() as u64;
		match self.kept.step(camera, about.eyes, self.search.section(about.eyes) as i64, now) {
			Step::Keep => {}
			Step::Wide => self.search.run(&self.kept.wide, about.eyes),
			Step::Exact => self.search.run(camera, about.eyes),
		}
		let time = self.meter.add(Part::Search, time);

		let list = self.card.list(frame);
		let mut count = 0;
		for layer in 0..self.land.layers.len() {
			count = unsafe { draws::write(&self.land, layer, &self.search, about.eyes, times, list, count, &mut self.batches[layer]) };
		}
		self.card.values(frame, about, camera);
		let time = self.meter.add(Part::List, time);

		self.card.record(frame, picture, about.eyes, &self.batches)?;
		let time = self.meter.add(Part::Record, time);
		self.card.submit(frame, picture)?;
		let time = self.meter.add(Part::Submit, time);
		self.card.present(picture)?;
		let time = self.meter.add(Part::Present, time);
		self.meter.frame((time - self.last).as_nanos() as u64, self.window.active());
		self.last = time;
		Ok(())
	}

	/// Looks from one of the four saved places, until the list of what is in view is for exactly this view.
	fn settle(&mut self, view: usize, times: i32) -> Result<Matrix, Box<dyn Error>> {
		let camera = self.views.views[view].camera();
		let began = Instant::now();
		while began.elapsed().as_secs_f64() < SETTLE {
			self.frame(view, &camera, times)?;
		}
		Ok(camera)
	}

	fn stand(&mut self, view: usize, seconds: f64, times: i32, picture: &str) -> Result<String, Box<dyn Error>> {
		let camera = self.settle(view, times)?;
		self.meter.start();
		while self.meter.seconds() < seconds {
			self.frame(view, &camera, times)?;
		}
		Ok(format!("{{{}\"name\": \"yaw {}\", \"picture\": \"{picture}\"}}", self.meter.stop(), self.views.views[view].yaw))
	}

	/// Looks around. Nothing gets measured without a name for the picture.
	fn turn(&mut self, seconds: f64, times: i32, picture: Option<&str>) -> Result<String, Box<dyn Error>> {
		self.settle(0, times)?;
		let about = &self.views.views[0];
		let (projection, pitch) = (about.projection, about.pitch);
		self.meter.start();
		while self.meter.seconds() < seconds {
			let yaw = self.meter.seconds() * TURN % 360.0;
			self.frame(0, &camera::times(&projection, &camera::rotation(yaw as f32, pitch)), times)?;
		}
		Ok(format!("{{{}\"name\": \"turning\", \"picture\": \"{}\"}}", self.meter.stop(), picture.unwrap_or("")))
	}

	/// Whether the list of what is in view is the same as the client's.
	fn compare(&self, view: usize) -> String {
		let about = &self.views.views[view];
		let mut mine = Vec::new();
		for &area in &self.search.areas {
			let from = area as usize * small::files::SECTIONS;
			mine.extend(self.search.places[from..from + self.search.counts[area as usize] as usize].iter().map(|&place| [area as i32, place as i32]));
		}
		let missing = about.sections.iter().filter(|section| !mine.contains(section)).count();
		let extra = mine.iter().filter(|section| !about.sections.contains(section)).count();
		let commands: u32 = self.batches.iter().flatten().map(|batch| batch.count).sum();
		let list = self.card.list((self.frame + self.land.frames - 1) % self.land.frames);
		let indices: u64 = (0..commands as usize).map(|i| unsafe { list.add(i * draws::COMMAND).read() } as u64).sum();
		let (their_draws, their_indices) = about.layers.iter().fold((0, 0), |sum, layer| (sum.0 + layer.draws, sum.1 + layer.indices));
		format!(
			"{{\"yaw\": {}, \"sections\": {}, \"missing\": {missing}, \"extra\": {extra}, \"sameOrder\": {}, \"areas\": {}, \"draws\": {commands}, \"clientDraws\": {their_draws}, \"indices\": {indices}, \"clientIndices\": {their_indices}}}",
			about.yaw,
			mine.len(),
			mine == about.sections,
			self.batches.iter().map(Vec::len).sum::<usize>(),
		)
	}

	fn pictures(&mut self, folder: &std::path::Path) -> Result<(), Box<dyn Error>> {
		for view in 0..self.views.views.len() {
			self.settle(view, 1)?;
			let frame = (self.frame + self.land.frames - 1) % self.land.frames;
			let colors = self.card.picture(frame, self.views.views[view].eyes, &self.batches)?;
			let mut file = format!("P6\n{} {}\n255\n", self.card.width, self.card.height).into_bytes();
			file.extend(colors);
			fs::write(folder.join(format!("rust-{}x{}-view{view}.ppm", self.card.width, self.card.height)), file)?;
		}
		Ok(())
	}
}
