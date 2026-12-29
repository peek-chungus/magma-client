package dev.pneumono.client.vulkan;

import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.mixin.vulkan.PipelineManagerAccessor;
import dev.pneumono.client.start.CompiledShaders;
import net.minecraft.resources.Identifier;
import net.vulkanmod.render.shader.PipelineManager;
import net.vulkanmod.vulkan.shader.GraphicsPipeline;
import net.vulkanmod.vulkan.shader.SPIRVUtils;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * VulkanMod draws blocks and clouds with shaders of its own and never looks at those in resource packs. So a pack that takes the fog
 * away, or makes lava and water clear, did that for mobs and items, but not for the land. This puts the fog of the packs into
 * VulkanMod's shaders.
 */
public final class PackFog {
	private static final Identifier FILE = Identifier.withDefaultNamespace("shaders/include/fog.glsl");
	private static final Pattern COMMENT = Pattern.compile("/\\*[\\s\\S]*?\\*/|//[^\\n]*");
	private static final Pattern VERSION = Pattern.compile("#\\s*version\\b[^\\n]*");
	/** How far away the fog is and its color. VulkanMod's shaders have the same names, only in another place. */
	private static final Pattern VALUES = Pattern.compile("\\blayout\\s*\\(\\s*std140\\s*\\)\\s*uniform\\s+Fog\\s*\\{[^}]*}\\s*;");
	private static final Pattern OTHER_VALUES = Pattern.compile("\\buniform\\b");
	private static final String INCLUDE = "#include \"fog.glsl\"", MAIN = "void main()";

	/** What the packs make of the fog, or null if they leave it as it is. */
	private static String fog;

	private PackFog() {}

	/** Called each time the game has loaded its shaders. */
	public static void load() {
		String before = fog;
		fog = find();
		if (Objects.equals(fog, before)) return;
		List<GraphicsPipeline> old = List.of(PipelineManager.getTerrainDirectShader(null), PipelineManager.getTerrainIndirectShader(null),
				PipelineManager.getFastBlitPipeline(), PipelineManager.getCloudsPipeline());
		PipelineManagerAccessor.pneumono$createAll();
		// VulkanMod waits until no frame uses them any more
		old.forEach(GraphicsPipeline::scheduleCleanUp);
	}

	private static String find() {
		try {
			String packs = PackShaders.read(FILE, true);
			if (packs == null || packs.equals(PackShaders.read(FILE, false))) return null;
			String functions = functions(packs);
			if (!OTHER_VALUES.matcher(functions).find()) return functions;
			PneumonoClient.LOGGER.warn("The fog of a resource pack needs something that VulkanMod does not have for blocks and clouds, so those keep the normal fog");
		} catch (RuntimeException e) {
			PneumonoClient.LOGGER.warn("The fog of a resource pack cannot be read, so blocks and clouds keep the normal fog: {}", e.toString());
		}
		return null;
	}

	private static String functions(String fog) {
		return VALUES.matcher(VERSION.matcher(COMMENT.matcher(fog).replaceAll("")).replaceAll("")).replaceAll("");
	}

	/** Called for each of VulkanMod's own shaders. */
	public static String into(String shader, String name) {
		if (fog == null || !shader.contains(INCLUDE)) return shader;
		String changed = shader.replace(INCLUDE, "").replace(MAIN, fog + "\n" + MAIN);
		SPIRVUtils.ShaderKind kind = name.endsWith(".vsh") ? SPIRVUtils.ShaderKind.VERTEX_SHADER : SPIRVUtils.ShaderKind.FRAGMENT_SHADER;
		try {
			CompiledShaders.get(name, changed, kind, () -> SPIRVUtils.compileShader(name, changed, kind));
			return changed;
		} catch (RuntimeException e) {
			PneumonoClient.LOGGER.warn("VulkanMod cannot use the fog of a resource pack in {}, so it is left out there: {}", name, String.valueOf(e.getMessage()).strip().replaceAll("\\s+", " "));
			return shader;
		}
	}
}
