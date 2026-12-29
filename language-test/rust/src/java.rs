//! What Java can call. Only numbers and places in memory go back and forth, so nothing gets copied.

use std::ffi::c_void;
use std::path::Path;
use std::slice;

use crate::jobs::Jobs;

/// Does nothing, to see what a call costs.
#[unsafe(no_mangle)]
pub extern "system" fn Java_small_Jobs_00024Rust_nothing(_env: *mut c_void, _class: *mut c_void, number: i32) -> i32 {
	number
}

/// The text is the folder of the land, a zero, and the size of the window.
///
/// # Safety
/// The text must be there.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_small_Jobs_00024Rust_open(_env: *mut c_void, _class: *mut c_void, text: i64, length: i32) -> i64 {
	let text = String::from_utf8_lossy(unsafe { slice::from_raw_parts(text as *const u8, length as usize) });
	let (folder, size) = text.split_once('\0').expect("no size");
	Box::into_raw(Box::new(Jobs::new(Path::new(folder), size).expect("could not read the land"))) as i64
}

/// # Safety
/// `jobs` must come from `open`, here and below.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn Java_small_Jobs_00024Rust_search(_env: *mut c_void, _class: *mut c_void, jobs: i64, direction: i32) -> i32 {
	unsafe { &mut *(jobs as *mut Jobs) }.search(direction as usize)
}

macro_rules! job {
	($name:ident, $job:ident) => {
		/// # Safety
		/// There must be enough room behind `out`.
		#[unsafe(no_mangle)]
		pub unsafe extern "system" fn $name(_env: *mut c_void, _class: *mut c_void, jobs: i64, out: i64) -> i32 {
			unsafe { (*(jobs as *mut Jobs)).$job(out as *mut u8) }
		}
	};
}

job!(Java_small_Jobs_00024Rust_list, list);
job!(Java_small_Jobs_00024Rust_mobs, mobs);
job!(Java_small_Jobs_00024Rust_faces, faces);
job!(Java_small_Jobs_00024Rust_noise, noise);
#[cfg(target_feature = "avx2")]
job!(Java_small_Jobs_00024Rust_noiseWide, noise_wide);
