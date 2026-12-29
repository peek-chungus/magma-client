//! Where the player looks. Matrices go column by column.

pub type Matrix = [f32; 16];

/// Turns the world so that the player looks along the negative z axis. Yaw 0 is south and 90 is west, a pitch above 0 is down.
pub fn rotation(yaw: f32, pitch: f32) -> Matrix {
	let (sin_yaw, cos_yaw) = yaw.to_radians().sin_cos();
	let (sin_pitch, cos_pitch) = pitch.to_radians().sin_cos();
	let right = [-cos_yaw, 0.0, -sin_yaw];
	let up = [-sin_yaw * sin_pitch, cos_pitch, cos_yaw * sin_pitch];
	let back = [sin_yaw * cos_pitch, sin_pitch, -cos_yaw * cos_pitch];
	[right[0], up[0], back[0], 0.0, right[1], up[1], back[1], 0.0, right[2], up[2], back[2], 0.0, 0.0, 0.0, 0.0, 1.0]
}

pub fn times(a: &Matrix, b: &Matrix) -> Matrix {
	let mut result = [0.0; 16];
	for column in 0..4 {
		for row in 0..4 {
			let mut sum = 0.0;
			for i in 0..4 {
				sum += a[i * 4 + row] * b[column * 4 + i];
			}
			result[column * 4 + row] = sum;
		}
	}
	result
}
