package small;

/** Where the player looks. Matrices go column by column. */
final class Camera {
	private Camera() {}

	/** Turns the world so that the player looks along the negative z axis. Yaw 0 is south and 90 is west, a pitch above 0 is down. */
	static float[] rotation(float yaw, float pitch) {
		float turn = (float) Math.toRadians(yaw), tilt = (float) Math.toRadians(pitch);
		float sinYaw = (float) Math.sin(turn), cosYaw = (float) Math.cos(turn), sinPitch = (float) Math.sin(tilt), cosPitch = (float) Math.cos(tilt);
		return new float[] {
				-cosYaw, -sinYaw * sinPitch, sinYaw * cosPitch, 0,
				0, cosPitch, sinPitch, 0,
				-sinYaw, cosYaw * sinPitch, -cosYaw * cosPitch, 0,
				0, 0, 0, 1};
	}

	static float[] times(float[] a, float[] b) {
		float[] result = new float[16];
		for (int column = 0; column < 4; column++) {
			for (int row = 0; row < 4; row++) {
				float sum = 0;
				for (int i = 0; i < 4; i++) sum += a[i * 4 + row] * b[column * 4 + i];
				result[column * 4 + row] = sum;
			}
		}
		return result;
	}
}
