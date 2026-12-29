package dev.pneumono.client.shaders;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

/** What the client needs from a shader mod. Everything is looked up by name, because the client also runs without one. */
interface ShaderMod {
	/** What the player reads about it in the menu. */
	String description();

	/** Whether shaders really run. They do not when they are switched on without a shader pack that works. */
	boolean on() throws ReflectiveOperationException;

	void set(boolean on) throws ReflectiveOperationException;

	/** Called when the game closes, for a mod that does not remember by itself. */
	default void save() throws ReflectiveOperationException {}

	/** The mod's own screen for choosing how shaders look. */
	Screen screen(Screen parent) throws ReflectiveOperationException;

	/** The one that was loaded with the game, or null. */
	static ShaderMod find() {
		FabricLoader loader = FabricLoader.getInstance();
		return loader.isModLoaded("iris") ? new Iris() : loader.isModLoaded("beryl") ? new Beryl() : null;
	}

	/** Runs shader packs, next to Sodium. */
	final class Iris implements ShaderMod {
		private static Object api() throws ReflectiveOperationException {
			return Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
		}

		private static Object ask(String question) throws ReflectiveOperationException {
			return Class.forName("net.irisshaders.iris.Iris").getMethod(question).invoke(null);
		}

		@Override
		public String description() {
			return "Light, shadows and water from a shader pack, for less FPS. Right-click to choose the pack";
		}

		@Override
		public boolean on() throws ReflectiveOperationException {
			return ((Optional<?>) ask("getCurrentPack")).isPresent() && !(boolean) ask("isFallback");
		}

		@Override
		public void set(boolean on) throws ReflectiveOperationException {
			Object api = api();
			Object config = api.getClass().getMethod("getConfig").invoke(api);
			config.getClass().getMethod("setShadersEnabledAndApply", boolean.class).invoke(config, on);
		}

		@Override
		public Screen screen(Screen parent) throws ReflectiveOperationException {
			Object api = api();
			return (Screen) api.getClass().getMethod("openMainIrisScreenObj", Object.class).invoke(api, parent);
		}
	}

	/** Gives VulkanMod one look of its own. It cannot run shader packs. */
	final class Beryl implements ShaderMod {
		private static Object config() throws ReflectiveOperationException {
			return Class.forName("net.beryl.BerylMod").getField("CONFIG").get(null);
		}

		@Override
		public String description() {
			return "Shadows, reflections and waving water, for less FPS. An early version, so expect rough edges";
		}

		@Override
		public boolean on() throws ReflectiveOperationException {
			Object config = config();
			return config.getClass().getField("shadersOn").getBoolean(config);
		}

		@Override
		public void set(boolean on) throws ReflectiveOperationException {
			if (on() != on) Class.forName("net.beryl.render.RenderingPipeline").getMethod("toggleShaderPipeline").invoke(null);
		}

		@Override
		public void save() throws ReflectiveOperationException {
			Object config = config();
			config.getClass().getMethod("write").invoke(config);
		}

		/** VulkanMod's settings, opened at the page that Beryl adds to them. */
		@Override
		public Screen screen(Screen parent) throws ReflectiveOperationException {
			Class<?> settings = Class.forName("net.vulkanmod.config.gui.VOptionScreen");
			Screen screen = (Screen) settings.getConstructor(Component.class, Screen.class).newInstance(Component.literal("Video Settings"), parent);
			Field page = settings.getDeclaredField("currentListIdx");
			page.setAccessible(true);
			page.setInt(screen, firstPage());
			return screen;
		}

		private static int firstPage() throws ReflectiveOperationException {
			Object registry = Class.forName("net.vulkanmod.config.gui.ModSettingsRegistry").getField("INSTANCE").get(null);
			int page = 0;
			for (Object mod : (Iterable<?>) registry.getClass().getMethod("getModEntries").invoke(registry)) {
				if (mod.getClass().getField("modName").get(mod) instanceof Component name && name.getString().equals("Beryl")) return page;
				page += ((List<?>) mod.getClass().getMethod("initPages").invoke(mod)).size();
			}
			return 0;
		}
	}
}
