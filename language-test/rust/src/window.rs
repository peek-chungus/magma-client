//! A window, made by the same library and in the same way as the game's.

use std::error::Error;
use std::ffi::{CStr, CString, c_char, c_int, c_void};
use std::ptr;

use ash::vk;
use libloading::Library;

const CLIENT_API: c_int = 0x00022001;
const NO_API: c_int = 0;
const FOCUSED: c_int = 0x00020001;
const DONT_CARE: c_int = -1;

#[repr(C)]
struct VideoMode {
	width: c_int,
	height: c_int,
	red: c_int,
	green: c_int,
	blue: c_int,
	rate: c_int,
}

type CreateSurface = unsafe extern "C" fn(vk::Instance, *mut c_void, *const c_void, *mut vk::SurfaceKHR) -> vk::Result;

pub struct Window {
	handle: *mut c_void,
	poll_events: unsafe extern "C" fn(),
	should_close: unsafe extern "C" fn(*mut c_void) -> c_int,
	attribute: unsafe extern "C" fn(*mut c_void, c_int) -> c_int,
	extensions: unsafe extern "C" fn(*mut u32) -> *const *const c_char,
	create_surface: CreateSurface,
	terminate: unsafe extern "C" fn(),
	_library: Library,
}

impl Window {
	/// `library` is the file of GLFW.
	pub fn new(library: &str, title: &str, width: u32, height: u32) -> Result<Window, Box<dyn Error>> {
		let (width, height) = (width as c_int, height as c_int);
		let title = CString::new(title)?;
		unsafe {
			let glfw = Library::new(library)?;
			let init: unsafe extern "C" fn() -> c_int = *glfw.get(b"glfwInit")?;
			let hint: unsafe extern "C" fn(c_int, c_int) = *glfw.get(b"glfwWindowHint")?;
			let create: unsafe extern "C" fn(c_int, c_int, *const c_char, *mut c_void, *mut c_void) -> *mut c_void = *glfw.get(b"glfwCreateWindow")?;
			let monitor: unsafe extern "C" fn() -> *mut c_void = *glfw.get(b"glfwGetPrimaryMonitor")?;
			let mode: unsafe extern "C" fn(*mut c_void) -> *const VideoMode = *glfw.get(b"glfwGetVideoMode")?;
			let monitor_place: unsafe extern "C" fn(*mut c_void, *mut c_int, *mut c_int) = *glfw.get(b"glfwGetMonitorPos")?;
			let place: unsafe extern "C" fn(*mut c_void, *mut c_void, c_int, c_int, c_int, c_int, c_int) = *glfw.get(b"glfwSetWindowMonitor")?;
			if init() == 0 {
				return Err("glfwInit failed".into());
			}
			hint(CLIENT_API, NO_API);
			let handle = create(width, height, title.as_ptr(), ptr::null_mut(), ptr::null_mut());
			if handle.is_null() {
				return Err("glfwCreateWindow failed".into());
			}
			// In the middle of the screen, as the game does it.
			let (monitor, mut x, mut y) = (monitor(), 0, 0);
			let screen = &*mode(monitor);
			monitor_place(monitor, &mut x, &mut y);
			place(handle, ptr::null_mut(), x + screen.width / 2 - width / 2, y + screen.height / 2 - height / 2, width, height, DONT_CARE);
			Ok(Window {
				handle,
				poll_events: *glfw.get(b"glfwPollEvents")?,
				should_close: *glfw.get(b"glfwWindowShouldClose")?,
				attribute: *glfw.get(b"glfwGetWindowAttrib")?,
				extensions: *glfw.get(b"glfwGetRequiredInstanceExtensions")?,
				create_surface: *glfw.get(b"glfwCreateWindowSurface")?,
				terminate: *glfw.get(b"glfwTerminate")?,
				_library: glfw,
			})
		}
	}

	pub fn poll_events(&self) {
		unsafe { (self.poll_events)() }
	}

	pub fn should_close(&self) -> bool {
		unsafe { (self.should_close)(self.handle) != 0 }
	}

	pub fn active(&self) -> bool {
		unsafe { (self.attribute)(self.handle, FOCUSED) != 0 }
	}

	/// What Vulkan needs to draw into a window.
	pub fn extensions(&self) -> Vec<&'static CStr> {
		unsafe {
			let mut count = 0;
			let names = (self.extensions)(&mut count);
			(0..count as usize).map(|i| CStr::from_ptr(*names.add(i))).collect()
		}
	}

	pub fn surface(&self, instance: vk::Instance) -> Result<vk::SurfaceKHR, vk::Result> {
		let mut surface = vk::SurfaceKHR::null();
		unsafe { (self.create_surface)(instance, self.handle, ptr::null(), &mut surface).result_with_success(surface) }
	}
}

impl Drop for Window {
	fn drop(&mut self) {
		unsafe { (self.terminate)() }
	}
}
