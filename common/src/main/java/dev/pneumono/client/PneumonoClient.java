package dev.pneumono.client;

import dev.pneumono.client.early.EarlyWorld;
import dev.pneumono.client.platform.Game;
import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.gui.ClientTitleScreen;
import dev.pneumono.client.gui.MenuScreen;
import dev.pneumono.client.hud.HudRenderer;
import dev.pneumono.client.hud.TextHuds;
import dev.pneumono.client.start.FullSpeed;
import dev.pneumono.client.start.KeptClasses;
import dev.pneumono.client.start.SupportedFaces;
import dev.pneumono.client.tune.AutoTune;
import dev.pneumono.core.Config;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;

public final class PneumonoClient implements ClientModInitializer {
	public static final String NAME = "Pneumonoultramicroscopicsilicovolcanoconiosis Client";
	public static final String MINECRAFT = "Minecraft " + version("minecraft");
	public static final Logger LOGGER = LoggerFactory.getLogger("pneumono");
	/** With -Dpneumono.baseline=true every feature is off and only the timers run, to measure the game without the client. */
	public static final boolean BASELINE = Boolean.getBoolean("pneumono.baseline");

	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("pneumono", "main"));
	public static final KeyMapping MENU_KEY = new KeyMapping("key.pneumono.menu", InputConstants.KEY_RSHIFT, CATEGORY);
	public static final KeyMapping ZOOM_KEY = new KeyMapping("key.pneumono.zoom", InputConstants.KEY_C, CATEGORY);

	private static final Config CONFIG = new Config(FabricLoader.getInstance().getConfigDir().resolve("pneumono.json"));

	@Override
	public void onInitializeClient() {
		SupportedFaces.stop(); // every mod has added its blocks by now
		if (BASELINE) {
			Modules.ALL.forEach(m -> m.enabled.set(false));
			LOGGER.info("Baseline mode: every client feature is off");
		} else {
			CONFIG.load(Modules.ALL).forEach(problem -> LOGGER.warn("Config: {}", problem));
		}
		AutoTune.load();
		Game.registerKey(MENU_KEY);
		Game.registerKey(ZOOM_KEY);
		Game.registerHud(Identifier.fromNamespaceAndPath("pneumono", "hud"), HudRenderer::draw);
		EarlyWorld.cleanUp();
		ClientLifecycleEvents.CLIENT_STOPPING.register(minecraft -> EarlyWorld.gameStops());
		Game.wrapSidebar(Modules.SIDEBAR_AND_CHAT::drawSidebar);
		Game.wrapChat(Modules.SIDEBAR_AND_CHAT::drawChat);
		ClientPlayConnectionEvents.JOIN.register((connection, sender, minecraft) -> TextHuds.joinedServer());
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> Modules.FOOD.describe(stack, lines));
		if (!BASELINE) ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> ClientTitleScreen.addSettingsButton(screen));
		ScreenEvents.BEFORE_INIT.register((minecraft, screen, width, height) -> {
			if (screen instanceof CreativeModeInventoryScreen) Modules.FEWER_FREEZES.creativeInventoryOpens(minecraft.player);
		});
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
			if (client) Modules.FEWER_FREEZES.tagsLoaded();
		});
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			TickCache.newTick();
			FullSpeed.tick(Game.loading() || Game.screen() instanceof LevelLoadingScreen);
			Benchmark.tick(minecraft);
			EarlyWorld.tick();
			Modules.FEWER_FREEZES.tick(minecraft);
			Modules.SERVER_LOCK.tick(minecraft);
			AutoTune.tick();
			Modules.SHADERS.tick();
			UpdateCheck.tick();
			while (MENU_KEY.consumeClick()) {
				if (Game.screen() == null) Game.setScreen(new MenuScreen(null));
			}
		});
		ClientLifecycleEvents.CLIENT_STARTED.register(minecraft -> Modules.SHADERS.gameStarted());
		if (!BASELINE && !Files.exists(FabricLoader.getInstance().getGameDir().resolve("options.txt"))) ClientLifecycleEvents.CLIENT_STARTED.register(PneumonoClient::firstStart);
		ClientLifecycleEvents.CLIENT_STOPPING.register(minecraft -> {
			Benchmark.stop(minecraft);
			Modules.SHADERS.gameStops();
			save();
			KeptClasses.stopping();
		});
	}

	/** A new player gets VSync and a limit of 120 FPS from the game, and that limit holds back a faster monitor. With VSync the monitor is the limit. */
	private static void firstStart(Minecraft minecraft) {
		if (!minecraft.options.enableVsync().get()) return;
		minecraft.options.framerateLimit().set(Options.UNLIMITED_FRAMERATE_CUTOFF);
		minecraft.options.save();
	}

	private static String version(String mod) {
		return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
	}

	public static void save() {
		if (BASELINE) return;
		try {
			CONFIG.save(Modules.ALL);
		} catch (IOException e) {
			LOGGER.error("Could not save config", e);
		}
	}
}
