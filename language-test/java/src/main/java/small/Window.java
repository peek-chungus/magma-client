package small;

import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.glfw.GLFWVulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkInstance;

import java.nio.IntBuffer;
import java.nio.LongBuffer;

/** A window, made by the same library and in the same way as the game's. */
final class Window implements AutoCloseable {
	private final long handle;

	Window(String title, int width, int height) {
		if (!GLFW.glfwInit()) throw new IllegalStateException("glfwInit failed");
		GLFW.glfwWindowHint(GLFW.GLFW_CLIENT_API, GLFW.GLFW_NO_API);
		handle = GLFW.glfwCreateWindow(width, height, title, 0, 0);
		if (handle == 0) throw new IllegalStateException("glfwCreateWindow failed");
		// In the middle of the screen, as the game does it.
		long monitor = GLFW.glfwGetPrimaryMonitor();
		GLFWVidMode screen = GLFW.glfwGetVideoMode(monitor);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer x = stack.callocInt(1), y = stack.callocInt(1);
			GLFW.glfwGetMonitorPos(monitor, x, y);
			GLFW.glfwSetWindowMonitor(handle, 0, x.get(0) + screen.width() / 2 - width / 2, y.get(0) + screen.height() / 2 - height / 2, width, height, GLFW.GLFW_DONT_CARE);
		}
	}

	void pollEvents() {
		GLFW.glfwPollEvents();
	}

	boolean shouldClose() {
		return GLFW.glfwWindowShouldClose(handle);
	}

	boolean active() {
		return GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) != 0;
	}

	/** What Vulkan needs to draw into a window. */
	PointerBuffer extensions() {
		return GLFWVulkan.glfwGetRequiredInstanceExtensions();
	}

	long surface(VkInstance instance) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			LongBuffer surface = stack.callocLong(1);
			int result = GLFWVulkan.glfwCreateWindowSurface(instance, handle, null, surface);
			if (result != VK10.VK_SUCCESS) throw new IllegalStateException("glfwCreateWindowSurface said " + result);
			return surface.get(0);
		}
	}

	@Override
	public void close() {
		GLFW.glfwTerminate();
	}
}
