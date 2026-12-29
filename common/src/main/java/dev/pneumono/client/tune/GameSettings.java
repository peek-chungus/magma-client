package dev.pneumono.client.tune;

import com.mojang.serialization.JsonOps;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.Pc;
import dev.pneumono.core.tune.SettingStore;
import dev.pneumono.core.tune.Tuner;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.TextureFilteringMethod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** Minecraft's own video settings, reachable by id. Sodium and VulkanMod use these same settings. */
final class GameSettings implements SettingStore {
	private record Entry<T>(String name, OptionInstance<T> option, Function<String, T> parse, Function<String, String> show) {
		String get() {
			return option.get() instanceof Enum<?> e ? e.name() : option.get().toString();
		}

		void set(String value) {
			option.set(parse.apply(value));
		}

		/** The game would swap a value outside the allowed range for its default. */
		boolean accepts(String value) {
			try {
				return option.codec().encodeStart(JsonOps.INSTANCE, parse.apply(value)).isSuccess();
			} catch (IllegalArgumentException e) {
				return false;
			}
		}
	}

	private final Map<String, Entry<?>> entries = new LinkedHashMap<>();

	GameSettings() {
		Options o = Minecraft.getInstance().options;
		number(Tuner.RENDER_DISTANCE, "Render distance", o.renderDistance(), " chunks");
		number(Tuner.SIMULATION_DISTANCE, "Simulation distance", o.simulationDistance(), " chunks");
		entries.put(Tuner.ENTITY_DISTANCE, new Entry<>("Player and mob distance", o.entityDistanceScaling(), Double::valueOf,
				v -> Math.round(Double.parseDouble(v) * 100) + "%"));
		choice(Tuner.CLOUDS, "Clouds", o.cloudStatus());
		choice(Tuner.PARTICLES, "Particles", o.particles());
		toggle(Tuner.SMOOTH_LIGHTING, "Smooth lighting", o.ambientOcclusion());
		toggle(Tuner.ENTITY_SHADOWS, "Entity shadows", o.entityShadows());
		toggle(Tuner.SEE_THROUGH_LEAVES, "See-through leaves", o.cutoutLeaves());
		if (Pc.improvedFog() != null) toggle(Tuner.IMPROVED_FOG, "Improved fog", Pc.improvedFog());
		toggle(Tuner.IMPROVED_TRANSPARENCY, "Improved transparency", o.improvedTransparency());
		number(Tuner.BIOME_BLEND, "Biome blend", o.biomeBlendRadius(), "");
		number(Tuner.WEATHER_DISTANCE, "Rain and snow distance", o.weatherRadius(), " blocks");
		toggle(Tuner.VIGNETTE, "Vignette", o.vignette());
		number(Tuner.MENU_BLUR, "Menu background blur", o.menuBackgroundBlurriness(), "");
		choice(Tuner.TEXTURE_FILTERING, "Texture filtering", o.textureFiltering());
		choice(PRESET, "Graphics preset", o.graphicsPreset());
	}

	private void number(String id, String name, OptionInstance<Integer> option, String unit) {
		entries.put(id, new Entry<>(name, option, Integer::valueOf, v -> v + unit));
	}

	private void toggle(String id, String name, OptionInstance<Boolean> option) {
		entries.put(id, new Entry<>(name, option, GameSettings::parseToggle, v -> v.equals("true") ? "On" : "Off"));
	}

	private static Boolean parseToggle(String value) {
		return switch (value) {
			case "true" -> true;
			case "false" -> false;
			default -> throw new IllegalArgumentException(value);
		};
	}

	private <E extends Enum<E>> void choice(String id, String name, OptionInstance<E> option) {
		entries.put(id, new Entry<>(name, option, v -> Enum.valueOf(option.get().getDeclaringClass(), v),
				v -> v.equals("RGSS") ? v : v.charAt(0) + v.substring(1).toLowerCase(Locale.ROOT)));
	}

	@Override
	public String get(String id) {
		Entry<?> entry = entries.get(id);
		return entry == null ? null : entry.get();
	}

	@Override
	public boolean accepts(String id, String value) {
		Entry<?> entry = entries.get(id);
		if (entry == null) return false;
		if (entry.accepts(value)) return true;
		PneumonoClient.LOGGER.warn("Auto-tune: skipping the saved value \"{}\" for {}", value, id);
		return false;
	}

	@Override
	public void set(String id, String value) {
		if (id.equals(PRESET)) {
			setPreset(value);
			return;
		}
		String before = get(id);
		entries.get(id).set(value);
		if (id.equals(Tuner.TEXTURE_FILTERING) && !before.equals(get(id))) filteringChanged();
	}

	/** Anisotropic filtering needs block textures packed with a wider edge. The game's own settings screen loads them again too. */
	private static void filteringChanged() {
		Minecraft minecraft = Minecraft.getInstance();
		if (FabricLoader.getInstance().isModLoaded("vulkanmod")) {
			resetVulkanModSampler();
			// Loading textures again in a world can crash VulkanMod. The next start loads them the right way.
			if (minecraft.level != null) return;
		}
		if (minecraft.options.textureFiltering().get() == TextureFilteringMethod.ANISOTROPIC) minecraft.delayTextureReload();
	}

	/** VulkanMod keeps filtering block textures the old way until this is called, which only its own settings screen does. */
	private static void resetVulkanModSampler() {
		try {
			Class<?> renderer = Class.forName("net.vulkanmod.render.chunk.WorldRenderer");
			renderer.getMethod("resetSampler").invoke(renderer.getMethod("getInstance").invoke(null));
		} catch (ReflectiveOperationException | LinkageError e) {
			PneumonoClient.LOGGER.warn("Texture filtering changes after a restart, because this VulkanMod version works differently", e);
		}
	}

	/**
	 * Choosing a preset makes the game set everything the preset covers. If that changes anything, the player has their own
	 * values, so those go back, which also returns the preset to Custom.
	 */
	private void setPreset(String value) {
		Options o = Minecraft.getInstance().options;
		List<Runnable> restore = new ArrayList<>();
		for (OptionInstance<?> option : Arrays.asList(o.biomeBlendRadius(), o.renderDistance(), o.prioritizeChunkUpdates(), o.simulationDistance(),
				o.ambientOcclusion(), o.cloudStatus(), o.particles(), o.mipmapLevels(), o.entityShadows(), o.entityDistanceScaling(),
				o.menuBackgroundBlurriness(), o.cloudRange(), o.cutoutLeaves(), Pc.improvedFog(), o.improvedTransparency(), o.weatherRadius(),
				o.maxAnisotropyBit(), o.textureFiltering())) {
			if (option != null) restore.add(keep(option));
		}
		entries.get(PRESET).set(value);
		restore.forEach(Runnable::run);
	}

	private static <T> Runnable keep(OptionInstance<T> option) {
		T value = option.get();
		return () -> option.set(value);
	}

	String name(String id) {
		return entries.get(id).name;
	}

	String show(String id, String value) {
		return entries.get(id).show.apply(value);
	}
}
