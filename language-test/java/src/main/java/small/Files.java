package small;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Reads what the client saved. The formats are described in the README. */
final class Files {
	static final int SECTIONS = 512, SIDES = 7;
	/** Glass, water and ice, which have to be drawn after everything else. */
	static final int SEE_THROUGH = 2;
	/** Where an area says for each of its sections where it is. */
	static final int PLACES = 4096;

	private Files() {}

	/** Some bytes of a file. */
	record Piece(int from, int length) {}

	/**
	 * 8 x 8 x 8 sections that are drawn together.
	 *
	 * @param corners for each layer, the corners of all faces
	 * @param order in which order the corners of see-through faces are drawn
	 */
	record Area(int[] corner, Piece places, Piece[] corners, Piece order) {}

	private static ByteBuffer open(Path path, int kind) throws IOException {
		ByteBuffer file;
		try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
			file = channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size()).order(ByteOrder.LITTLE_ENDIAN);
		}
		if (file.getInt() != kind) throw new IOException(path + " is another kind of file");
		if (file.getInt() != 1) throw new IOException(path + " is from another version");
		return file;
	}

	/** Where the next bytes are. Skips them. */
	private static Piece piece(ByteBuffer file, int length) {
		Piece piece = new Piece(file.position(), length);
		file.position(file.position() + length);
		return piece;
	}

	private static float[] floats(ByteBuffer file, int count) {
		float[] values = new float[count];
		for (int i = 0; i < count; i++) values[i] = file.getFloat();
		return values;
	}

	/** All land around the player. A section is 16 x 16 x 16 blocks. */
	static final class Land {
		final ByteBuffer bytes;
		/** In sections. They go along y first, then x, then z. */
		final int width, height;
		final int[] corner;
		final int colorFormat, depthFormat, images, frames;
		final int[] layers;
		/** For each side of a section, eight bits that say which other sides can be seen through it. */
		final long[] visibility;
		/** The area of each section, or -1 if there is nothing in it, and the place of the section there. */
		final int[] area;
		final short[] place;
		/** Whether there are any blocks in the section. */
		final boolean[] filled;
		final Area[] areas;
		/** For each layer, area, section and side four numbers: how many indices, the first index, the first corner, the place of the section. */
		final int[] draws;

		Land(Path folder) throws IOException {
			ByteBuffer file = bytes = open(folder.resolve("land.bin"), 0x444E414C);
			width = file.getInt();
			height = file.getInt();
			corner = new int[] {file.getInt(), file.getInt(), file.getInt()};
			colorFormat = file.getInt();
			depthFormat = file.getInt();
			images = file.getInt();
			frames = file.getInt();
			areas = new Area[file.getInt()];
			layers = new int[file.getInt()];
			for (int i = 0; i < layers.length; i++) layers[i] = file.getInt();
			int sections = width * width * height;
			visibility = new long[sections];
			area = new int[sections];
			place = new short[sections];
			filled = new boolean[sections];
			for (int i = 0; i < sections; i++) {
				visibility[i] = file.getLong();
				area[i] = file.getInt();
				place[i] = file.getShort();
				filled[i] = file.getShort() != 0;
			}
			int numbers = SECTIONS * SIDES * 4;
			draws = new int[layers.length * areas.length * numbers];
			for (int a = 0; a < areas.length; a++) {
				int[] corner = {file.getInt(), file.getInt(), file.getInt()};
				Piece places = piece(file, PLACES);
				Piece[] corners = new Piece[layers.length];
				for (int layer = 0; layer < layers.length; layer++) {
					int from = (layer * areas.length + a) * numbers;
					for (int i = 0; i < numbers; i++) draws[from + i] = file.getInt();
					corners[layer] = piece(file, Math.toIntExact(file.getLong()));
				}
				areas[a] = new Area(corner, places, corners, piece(file, Math.toIntExact(file.getLong())));
			}
		}
	}

	/**
	 * @param camera the values for the programs on the card, like {@code look}, which is fog and textures
	 */
	record Layer(int areas, int draws, long indices, byte[] camera, byte[] look) {}

	/**
	 * One frame of the client.
	 *
	 * @param sections area and place of each section that it drew, in that order
	 */
	record View(float yaw, float pitch, double[] eyes, float[] projection, float[] clear, Layer[] layers, int[][] sections) {
		/** The projection times the rotation, as the card got it from the client. */
		float[] camera() {
			return floats(ByteBuffer.wrap(layers[0].camera).order(ByteOrder.LITTLE_ENDIAN), 16);
		}
	}

	record Views(int width, int height, View[] views) {
		static Views read(Path folder, String size) throws IOException {
			ByteBuffer file = open(folder.resolve("views-" + size + ".bin"), 0x57454956);
			Views all = new Views(file.getInt(), file.getInt(), new View[file.getInt()]);
			for (int i = 0; i < all.views.length; i++) {
				float yaw = file.getFloat(), pitch = file.getFloat();
				double[] eyes = {file.getDouble(), file.getDouble(), file.getDouble()};
				floats(file, 16); // The rotation, for looking things up.
				float[] projection = floats(file, 16), clear = floats(file, 4);
				Layer[] layers = new Layer[file.getInt()];
				for (int layer = 0; layer < layers.length; layer++) {
					file.getInt();
					layers[layer] = new Layer(file.getInt(), file.getInt(), file.getLong(), values(file), values(file));
				}
				int[][] sections = new int[file.getInt()][];
				for (int section = 0; section < sections.length; section++) sections[section] = new int[] {file.getInt(), file.getInt()};
				all.views[i] = new View(yaw, pitch, eyes, projection, clear, layers, sections);
			}
			return all;
		}

		private static byte[] values(ByteBuffer file) {
			byte[] values = new byte[file.getInt()];
			file.get(values);
			return values;
		}
	}

	/** @param levels the full size first, then each time half of it */
	record Texture(int width, int height, int format, int pixel, Piece[] levels) {
		private static Texture read(ByteBuffer file) {
			int width = file.getInt(), height = file.getInt();
			Piece[] levels = new Piece[file.getInt()];
			int format = file.getInt(), pixel = file.getInt();
			for (int level = 0; level < levels.length; level++) levels[level] = piece(file, Math.max(1, width >> level) * Math.max(1, height >> level) * pixel);
			return new Texture(width, height, format, pixel, levels);
		}
	}

	/**
	 * @param anisotropy how far textures get sharpened when seen at a flat angle, or 0
	 * @param light the color of each brightness
	 */
	record Textures(ByteBuffer bytes, int anisotropy, Texture blocks, Texture light) {
		static Textures read(Path folder) throws IOException {
			ByteBuffer file = open(folder.resolve("textures.bin"), 0x54584554);
			return new Textures(file, file.getInt(), Texture.read(file), Texture.read(file));
		}
	}
}
