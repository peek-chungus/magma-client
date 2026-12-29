package dev.pneumono.client.platform;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** What a drawing program in VulkanMod has to know about the picture it draws on. VulkanMod is optional, so this can't name its classes. */
public final class VulkanModFormats {
	private static final MethodHandle PICTURE = find("RenderPass", "getFramebuffer", Object.class);
	private static final MethodHandle COLOR = find("Framebuffer", "getFormat", int.class);
	private static final MethodHandle DEPTH = find("Framebuffer", "getDepthFormat", int.class);

	/** The color and depth format of the picture that a render pass draws on, or 0 if there is no way to tell. */
	public static long of(Object renderPass) {
		if (renderPass == null || PICTURE == null || COLOR == null || DEPTH == null) return 0;
		try {
			Object picture = (Object) PICTURE.invokeExact(renderPass);
			return picture == null ? 0 : (long) (int) COLOR.invokeExact(picture) << 32 | (int) DEPTH.invokeExact(picture) & 0xffffffffL;
		} catch (Throwable e) {
			throw new IllegalStateException("could not read the picture formats of VulkanMod", e);
		}
	}

	private static MethodHandle find(String type, String method, Class<?> result) {
		try {
			return MethodHandles.publicLookup().unreflect(Class.forName("net.vulkanmod.vulkan.framebuffer." + type).getMethod(method)).asType(MethodType.methodType(result, Object.class));
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	private VulkanModFormats() {
	}
}
