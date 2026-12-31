package dev.pneumono.client.shots;

import com.mojang.blaze3d.platform.NativeImage;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.PaintPage;
import dev.pneumono.client.platform.Quads;
import dev.pneumono.core.Shrink;
import org.lwjgl.system.MemoryUtil;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Screenshots in the sizes that the menus show them in. A large one takes a good part of a tenth of a second to read, so other threads do
 * that, and only for what is still on the screen when its turn comes. What was not shown for a while is thrown away.
 */
public final class ShotPictures {
	private static final long SECOND = 1_000_000_000L;
	/** Asked for again in every frame that shows it, so nobody wants one that was not asked for this long. */
	private static final long WANTED = SECOND / 2;
	/** The graphics card may still draw one that was shown just now. */
	private static final long KEPT = 8 * SECOND, LEAST_KEPT = 2 * SECOND;
	private static final long MOST_DOTS = 30_000_000;
	/** Reading more than this in one picture would need gigabytes. */
	private static final long LARGEST = 150_000_000;

	private record Key(Shot shot, int width, int height) {}

	private record Made(Picture picture, int width, int height, int[] dots) {}

	public static final class Picture {
		private final Shot shot;
		private final int mostWidth;
		private final int mostHeight;
		private volatile long asked;
		private boolean waits;
		private boolean broken;
		private PaintPage page;
		private int width;
		private int height;
		private float[] places = {};
		private int color;
		private Quads quads;

		private Picture(Key key) {
			shot = key.shot;
			mostWidth = key.width;
			mostHeight = key.height;
		}

		public boolean ready() {
			return page != null;
		}

		/** The file is damaged, or not a picture. */
		public boolean broken() {
			return broken;
		}

		public int width() {
			return width;
		}

		public int height() {
			return height;
		}

		/** Rectangles with parts of the picture, as {@link Quads} wants them, all in one color. Kept as long as they are the same. */
		public Quads quads(float[] places, int color) {
			if (quads == null || this.color != color || !Arrays.equals(this.places, places)) {
				int[] colors = new int[places.length / 4];
				Arrays.fill(colors, color);
				this.places = places;
				this.color = color;
				quads = new Quads(page, places, colors);
			}
			return quads;
		}
	}

	private static final Map<Key, Picture> PICTURES = new HashMap<>();
	private static final ConcurrentLinkedQueue<Made> MADE = new ConcurrentLinkedQueue<>();
	private static final ThreadPoolExecutor READERS = new ThreadPoolExecutor(2, 2, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
		Thread thread = new Thread(task, "Screenshot reader");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	static {
		READERS.allowCoreThreadTimeOut(true);
	}

	private ShotPictures() {}

	/** The picture in about this size, in dots of the monitor. It is not {@link Picture#ready} at first. Ask for it in every frame. */
	public static Picture get(Shot shot, int mostWidth, int mostHeight) {
		Picture picture = PICTURES.computeIfAbsent(new Key(shot, mostWidth, mostHeight), Picture::new);
		picture.asked = System.nanoTime();
		if (picture.page == null && !picture.broken && !picture.waits) {
			picture.waits = true;
			READERS.execute(() -> make(picture));
		}
		return picture;
	}

	private static void make(Picture picture) {
		if (System.nanoTime() - picture.asked > WANTED) {
			MADE.add(new Made(picture, 0, 0, null));
			return;
		}
		Made made;
		try {
			made = read(picture);
		} catch (IOException | RuntimeException | OutOfMemoryError e) {
			PneumonoClient.LOGGER.warn("Could not show the screenshot {}: {}", picture.shot.file(), e.toString());
			made = new Made(picture, -1, -1, null);
		}
		MADE.add(made);
	}

	private static Made read(Picture picture) throws IOException {
		try (NativeImage image = open(picture.shot.file())) {
			int width = image.getWidth(), height = image.getHeight();
			Shrink shrink = new Shrink(width, height, picture.mostWidth, picture.mostHeight);
			IntBuffer dots = MemoryUtil.memIntBuffer(image.getPointer(), width * height);
			int[] row = new int[width];
			for (int y = 0; y < height; y++) {
				dots.get(row);
				shrink.add(row);
			}
			return new Made(picture, shrink.width, shrink.height, shrink.result());
		}
	}

	/** Any program can have put a file there, so its size is looked at before anything is read. */
	static NativeImage open(Path file) throws IOException {
		try (DataInputStream start = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 32))) {
			start.skipNBytes(16);
			long width = start.readInt(), height = start.readInt();
			if (width < 1 || height < 1 || width * height > LARGEST) throw new IOException("a picture of " + width + " x " + height);
		}
		try (InputStream in = Files.newInputStream(file)) {
			return NativeImage.read(in);
		}
	}

	/** In every frame that shows some. Hands what is ready to the graphics card, one after the other so that no frame gets long. */
	public static void frame() {
		long dots = 0;
		for (Made made; dots < 500_000 && (made = MADE.poll()) != null; ) {
			Picture picture = made.picture;
			picture.waits = false;
			picture.broken = made.width < 0;
			if (made.dots == null) continue;
			picture.width = made.width;
			picture.height = made.height;
			picture.page = new PaintPage("pneumono:screenshot", made.width, made.height);
			picture.page.write(made.dots, 0, 0, made.width, made.height);
			dots += made.dots.length;
		}
	}

	/** Once per game tick. */
	public static void tick() {
		if (PICTURES.isEmpty()) return;
		// A menu that is closed while they are read shows no more frames.
		frame();
		long now = System.nanoTime(), dots = 0;
		for (Iterator<Picture> all = PICTURES.values().iterator(); all.hasNext(); ) {
			Picture picture = all.next();
			if (now - picture.asked > KEPT && !picture.waits) {
				close(picture);
				all.remove();
			} else {
				dots += (long) picture.width * picture.height;
			}
		}
		if (dots <= MOST_DOTS) return;
		for (Map.Entry<Key, Picture> old : PICTURES.entrySet().stream().sorted(Comparator.comparingLong(e -> e.getValue().asked)).toList()) {
			Picture picture = old.getValue();
			if (dots <= MOST_DOTS || now - picture.asked < LEAST_KEPT) break;
			if (picture.waits) continue;
			dots -= (long) picture.width * picture.height;
			close(picture);
			PICTURES.remove(old.getKey());
		}
	}

	private static void close(Picture picture) {
		if (picture.page != null) picture.page.close();
		picture.page = null;
		picture.quads = null;
	}

	/** How many are on the graphics card. Only the test reads it. */
	public static long ready() {
		return PICTURES.values().stream().filter(Picture::ready).count();
	}
}
