package langtest;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.vulkanmod.render.chunk.ChunkArea;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.chunk.buffer.AreaBuffer;
import net.vulkanmod.render.chunk.buffer.DrawBuffers;
import net.vulkanmod.render.chunk.buffer.DrawParametersBuffer;
import net.vulkanmod.render.chunk.cull.QuadFacing;
import net.vulkanmod.render.chunk.graph.SectionGraph;
import net.vulkanmod.render.engine.VkGpuTexture;
import net.vulkanmod.render.vertex.TerrainRenderType;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.VRenderSystem;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.memory.MemoryTypes;
import net.vulkanmod.vulkan.memory.buffer.Buffer;
import net.vulkanmod.vulkan.queue.CommandPool;
import net.vulkanmod.vulkan.shader.Pipeline;
import net.vulkanmod.vulkan.shader.descriptor.UBO;
import net.vulkanmod.vulkan.texture.ImageUtil;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkMemoryBarrier;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes down what the client draws, exactly as it lies in the memory of the graphics card, so that another program can draw the same.
 * The files hold parts of the game. They stay on this computer and get deleted after the test. The formats are described in the README.
 */
public final class Saver {
	private static final int LAND = 0x444E414C, VIEWS = 0x57454956, TEXTURES = 0x54584554, VERSION = 1;
	/** As much as fits into the buffer for reading back from the graphics card. */
	private static final int PIECE = 32 << 20;
	private static final int SECTIONS = 512, CORNER = 16, DRAW = 16;
	/** The program for corners and the one for pixels. */
	private static final List<byte[]> SHADERS = new ArrayList<>();

	/** Where the parts of an area are, for the card. VulkanMod keeps that to itself, and the list of what is in view too. */
	public interface Places {
		long langtest$places();
	}

	public interface InView {
		SectionGraph langtest$inView();
	}

	private static final class Layer {
		TerrainRenderType type;
		/** The values for the programs on the card: the camera, and fog and textures. */
		byte[] camera, look;
		int areas, draws;
		long indices;
	}

	/** Everything about one frame. */
	private static final class View {
		float yaw, pitch;
		double x, y, z;
		final float[] rotation = new float[16], projection = new float[16], clear = new float[4];
		final List<Layer> layers = new ArrayList<>();
		/** Area and place in the area of each section that is drawn, in order. */
		final List<int[]> sections = new ArrayList<>();
	}

	private static View watched;
	private static final List<View> SAVED = new ArrayList<>();
	private static Path picture;

	private Saver() {}

	// While a frame is drawn

	public static boolean watching() {
		return watched != null;
	}

	/** The next frame gets written down. */
	static void watch(float yaw, float pitch) {
		watched = new View();
		watched.yaw = yaw;
		watched.pitch = pitch;
	}

	public static void layer(TerrainRenderType type, double x, double y, double z, Matrix4f rotation, Matrix4f projection) {
		Layer layer = new Layer();
		layer.type = type;
		watched.layers.add(layer);
		watched.x = x;
		watched.y = y;
		watched.z = z;
		rotation.get(watched.rotation);
		projection.get(watched.projection);
		VRenderSystem.clearColor.get(0, watched.clear);
	}

	public static void values(Pipeline pipeline) {
		Layer layer = watched.layers.getLast();
		layer.areas++;
		if (layer.camera != null) return;
		layer.camera = values(pipeline.getUBO(0));
		layer.look = values(pipeline.getUBO(1));
	}

	private static byte[] values(UBO values) {
		byte[] bytes = new byte[values.getSize()];
		MemoryUtil.memByteBuffer(values.getBufferSlice().getBuffer().getDataPtr() + values.getBufferSlice().getOffset(), bytes.length).get(bytes);
		return bytes;
	}

	public static void draws(long list, int count, int stride) {
		Layer layer = watched.layers.getLast();
		layer.draws += count;
		for (int i = 0; i < count; i++) layer.indices += MemoryUtil.memGetInt(list + (long) i * stride);
	}

	public static void shader(ByteBuffer code) {
		byte[] bytes = new byte[code.remaining()];
		code.duplicate().get(bytes);
		// Made again with every reload, so the last two count.
		if (SHADERS.size() == 2) SHADERS.clear();
		SHADERS.add(bytes);
	}

	/** Saves the next frame as a picture. */
	static void picture(Path file) {
		picture = file;
	}

	static boolean pictureTaken() {
		return picture == null;
	}

	public static void takePicture() {
		if (picture == null) return;
		Path file = picture;
		picture = null;
		Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget(), image -> {
			try (image) {
				image.writeToFile(file);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}

	// Between two frames

	/** Adds the frame that was just watched to the ones that get saved. */
	static JsonObject keep() {
		View view = watched;
		watched = null;
		view.layers.removeIf(layer -> layer.areas == 0);
		Map<ChunkArea, Integer> areas = areas();
		for (ChunkArea area : ((InView) WorldRenderer.getInstance()).langtest$inView().getChunkAreaQueue().queue()) {
			Integer number = areas.get(area);
			if (number == null) continue;
			for (RenderSection section : area.sectionQueue) view.sections.add(new int[]{number, section.inAreaIndex});
		}
		SAVED.add(view);
		JsonObject json = new JsonObject();
		json.addProperty("yaw", view.yaw);
		json.addProperty("sections", view.sections.size());
		json.addProperty("areas", view.layers.stream().mapToInt(layer -> layer.areas).sum());
		json.addProperty("draws", view.layers.stream().mapToInt(layer -> layer.draws).sum());
		json.addProperty("indices", view.layers.stream().mapToLong(layer -> layer.indices).sum());
		return json;
	}

	/** The areas that have anything to draw, with their numbers in the file. */
	private static Map<ChunkArea, Integer> areas() {
		Map<ChunkArea, Integer> areas = new IdentityHashMap<>();
		for (RenderSection section : inOrder()) {
			ChunkArea area = section.getChunkArea();
			if (area.getDrawBuffers().isAllocated()) areas.putIfAbsent(area, areas.size());
		}
		return areas;
	}

	private static int height() {
		return WorldRenderer.getLevel().getSectionsCount();
	}

	/** All sections: along y, then x, then z. */
	private static RenderSection[] inOrder() {
		RenderSection[] all = WorldRenderer.getInstance().getSectionGrid().sections, sorted = new RenderSection[all.length];
		int height = height(), width = (int) Math.round(Math.sqrt((double) all.length / height));
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		for (RenderSection section : all) {
			minX = Math.min(minX, section.xOffset);
			minY = Math.min(minY, section.yOffset);
			minZ = Math.min(minZ, section.zOffset);
		}
		for (RenderSection section : all) sorted[((section.zOffset - minZ >> 4) * width + (section.xOffset - minX >> 4)) * height + (section.yOffset - minY >> 4)] = section;
		return sorted;
	}

	static void views(Path folder) throws IOException {
		Minecraft minecraft = Minecraft.getInstance();
		int width = minecraft.getWindow().getWidth(), height = minecraft.getWindow().getHeight();
		try (Out out = new Out(folder.resolve("views-" + width + "x" + height + ".bin"))) {
			out.putInt(VIEWS).putInt(VERSION).putInt(width).putInt(height).putInt(SAVED.size());
			for (View view : SAVED) {
				out.putFloat(view.yaw).putFloat(view.pitch).putDouble(view.x).putDouble(view.y).putDouble(view.z);
				out.floats(view.rotation).floats(view.projection).floats(view.clear);
				out.putInt(view.layers.size());
				for (Layer layer : view.layers) {
					out.putInt(layer.type.ordinal()).putInt(layer.areas).putInt(layer.draws).putLong(layer.indices);
					out.putInt(layer.camera.length).bytes(layer.camera);
					out.putInt(layer.look.length).bytes(layer.look);
				}
				out.putInt(view.sections.size());
				for (int[] section : view.sections) out.putInt(section[0]).putInt(section[1]);
			}
		}
	}

	static JsonObject land(Path folder) throws IOException {
		Vulkan.waitIdle();
		RenderSection[] sections = inOrder();
		Map<ChunkArea, Integer> numbers = areas();
		ChunkArea[] areas = new ChunkArea[numbers.size()];
		numbers.forEach((area, number) -> areas[number] = area);
		List<TerrainRenderType> layers = new ArrayList<>();
		for (TerrainRenderType type : TerrainRenderType.VALUES) {
			for (ChunkArea area : areas) {
				if (area.getDrawBuffers().getAreaBuffer(type) == null) continue;
				layers.add(type);
				break;
			}
		}
		int height = height(), width = (int) Math.round(Math.sqrt((double) sections.length / height));
		long corners = 0;
		Buffer back = new Buffer("Language test", VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT, MemoryTypes.HOST_MEM);
		back.createBuffer(PIECE);
		try (Out out = new Out(folder.resolve("land.bin"))) {
			Renderer renderer = Renderer.getInstance();
			out.putInt(LAND).putInt(VERSION).putInt(width).putInt(height);
			out.putInt(sections[0].xOffset).putInt(sections[0].yOffset).putInt(sections[0].zOffset);
			out.putInt(renderer.getSwapChain().getFormat()).putInt(renderer.getSwapChain().getDepthFormat());
			out.putInt(renderer.getSwapChain().getImagesNum()).putInt(Renderer.getFramesNum());
			out.putInt(areas.length).putInt(layers.size());
			for (TerrainRenderType type : layers) out.putInt(type.ordinal());
			for (RenderSection section : sections) {
				out.putLong(section.visibility).putInt(numbers.getOrDefault(section.getChunkArea(), -1));
				out.putShort(section.inAreaIndex).putShort((short) (section.isCompletelyEmpty() ? 0 : 1));
			}
			for (ChunkArea area : areas) {
				DrawBuffers buffers = area.getDrawBuffers();
				out.putInt(area.getPosition().x).putInt(area.getPosition().y).putInt(area.getPosition().z);
				out.memory(((Places) (Object) buffers).langtest$places(), SECTIONS * 8);
				long indexEnd = 0;
				for (TerrainRenderType type : layers) {
					long draws = DrawParametersBuffer.getParamsPtr(buffers.getDrawParamsPtr(), 0, type.ordinal(), 0), cornerEnd = 0;
					out.memory(draws, SECTIONS * QuadFacing.COUNT * DRAW);
					for (int i = 0; i < SECTIONS * QuadFacing.COUNT; i++) {
						long draw = draws + i * (long) DRAW;
						int count = DrawParametersBuffer.getIndexCount(draw);
						if (count <= 0) continue;
						corners += count / 6 * 4;
						cornerEnd = Math.max(cornerEnd, DrawParametersBuffer.getVertexOffset(draw) + count / 6 * 4L);
						if (type == TerrainRenderType.TRANSLUCENT) indexEnd = Math.max(indexEnd, DrawParametersBuffer.getFirstIndex(draw) + (long) count);
					}
					out.putLong(cornerEnd * CORNER);
					if (cornerEnd > 0) out.fromCard(back, buffers.getAreaBuffer(type), cornerEnd * CORNER);
				}
				AreaBuffer indices = buffers.getIndexBuffer();
				if (indices == null) indexEnd = 0;
				// Two bytes each, and Vulkan copies in steps of four.
				long indexBytes = Math.min(indexEnd * 2 + 3 & ~3L, indices == null ? 0 : indices.getSize());
				out.putLong(indexBytes);
				if (indexBytes > 0) out.fromCard(back, indices, indexBytes);
			}
		}
		textures(folder, back);
		back.scheduleFree();
		Files.write(folder.resolve("terrain.vert.spv"), SHADERS.get(0));
		Files.write(folder.resolve("terrain.frag.spv"), SHADERS.get(1));
		JsonObject json = new JsonObject();
		json.addProperty("sections", sections.length);
		json.addProperty("areas", areas.length);
		json.addProperty("layers", layers.toString());
		json.addProperty("corners", corners);
		json.addProperty("bytes", Files.size(folder.resolve("land.bin")));
		return json;
	}

	private static void textures(Path folder, Buffer back) throws IOException {
		Minecraft minecraft = Minecraft.getInstance();
		try (Out out = new Out(folder.resolve("textures.bin"))) {
			out.putInt(TEXTURES).putInt(VERSION);
			boolean sharper = minecraft.options.textureFiltering().get() == TextureFilteringMethod.ANISOTROPIC;
			out.putInt(sharper ? minecraft.options.maxAnisotropyValue() : 0);
			texture(out, back, minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView());
			texture(out, back, minecraft.gameRenderer.lightTexture().getTextureView());
		}
	}

	private static void texture(Out out, Buffer back, GpuTextureView view) throws IOException {
		VulkanImage image = ((VkGpuTexture) view.texture()).getVulkanImage();
		out.putInt(image.width).putInt(image.height).putInt(image.mipLevels).putInt(image.format).putInt(image.formatSize);
		for (int level = 0; level < image.mipLevels; level++) {
			int width = Math.max(1, image.width >> level), height = Math.max(1, image.height >> level);
			if ((long) width * height * image.formatSize > PIECE) throw new IOException("The texture with all blocks is too big: " + width + "x" + height);
			ImageUtil.copyImageToBuffer(image, back, level, width, height, 0, 0, 0, 0, 0);
			out.memory(back.getDataPtr(), (long) width * height * image.formatSize);
		}
	}

	/** Writes numbers the way that processors have them, lowest byte first. */
	private static final class Out implements AutoCloseable {
		private final FileChannel file;
		private final ByteBuffer buffer = MemoryUtil.memAlloc(1 << 20).order(ByteOrder.LITTLE_ENDIAN);

		Out(Path path) throws IOException {
			file = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
		}

		private ByteBuffer room(int bytes) throws IOException {
			if (buffer.remaining() < bytes) flush();
			return buffer;
		}

		private void flush() throws IOException {
			buffer.flip();
			while (buffer.hasRemaining()) file.write(buffer);
			buffer.clear();
		}

		Out putShort(short value) throws IOException {
			room(2).putShort(value);
			return this;
		}

		Out putInt(int value) throws IOException {
			room(4).putInt(value);
			return this;
		}

		Out putLong(long value) throws IOException {
			room(8).putLong(value);
			return this;
		}

		Out putFloat(float value) throws IOException {
			room(4).putFloat(value);
			return this;
		}

		Out putDouble(double value) throws IOException {
			room(8).putDouble(value);
			return this;
		}

		Out floats(float[] values) throws IOException {
			for (float value : values) putFloat(value);
			return this;
		}

		Out bytes(byte[] values) throws IOException {
			room(values.length).put(values);
			return this;
		}

		void memory(long from, long size) throws IOException {
			for (long done = 0; done < size; ) {
				int now = (int) Math.min(size - done, buffer.capacity());
				room(now).put(MemoryUtil.memByteBuffer(from + done, now));
				done += now;
			}
		}

		void fromCard(Buffer back, AreaBuffer from, long size) throws IOException {
			for (long done = 0; done < size; ) {
				long now = Math.min(size - done, PIECE);
				CommandPool.CommandBuffer commands = DeviceManager.getGraphicsQueue().beginCommands();
				try (MemoryStack stack = MemoryStack.stackPush()) {
					VK10.vkCmdCopyBuffer(commands.getHandle(), from.getId(), back.getId(), VkBufferCopy.calloc(1, stack).srcOffset(done).size(now));
					VK10.vkCmdPipelineBarrier(commands.getHandle(), VK10.VK_PIPELINE_STAGE_TRANSFER_BIT, VK10.VK_PIPELINE_STAGE_HOST_BIT, 0, VkMemoryBarrier.calloc(1, stack)
							.sType$Default().srcAccessMask(VK10.VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK10.VK_ACCESS_HOST_READ_BIT), null, null);
				}
				VK10.vkWaitForFences(Vulkan.getVkDevice(), DeviceManager.getGraphicsQueue().submitCommands(commands), true, -1L);
				memory(back.getDataPtr(), now);
				done += now;
			}
		}

		@Override
		public void close() throws IOException {
			flush();
			MemoryUtil.memFree(buffer);
			file.close();
		}
	}
}
