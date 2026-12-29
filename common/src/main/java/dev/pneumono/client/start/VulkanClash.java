package dev.pneumono.client.start;

import dev.pneumono.core.Digits;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.impl.FormattedException;
import net.fabricmc.loader.impl.gui.FabricGuiEntry;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Some mods can't run next to VulkanMod, mostly because they draw with OpenGL themselves. The game crashed at the start or when a world
 * opened, with a report that few players understand or with none at all. This says what to do instead, before anything of the game is loaded.
 */
public final class VulkanClash implements PreLaunchEntrypoint {
	/** Each one was tried next to VulkanMod 0.6.8 and crashed the game, and each one works in the pack with Sodium. */
	private static final List<Clash> CLASHING = List.of(new Clash("xaerominimap", "Xaero's Minimap"), new Clash("xaeroworldmap", "Xaero's World Map"),
			new Clash("physicsmod", "Physics Mod"), new Clash("cwb", "Cubes Without Borders"), new Clash("flashback", "Flashback"),
			new Clash("distanthorizons", "Distant Horizons"), new Clash("essential-container", "Essential"));

	private record Clash(String id, String name) {}

	@Override
	public void onPreLaunch() {
		FabricLoader loader = FabricLoader.getInstance();
		if (!loader.isModLoaded("vulkanmod")) return;
		Digits.useLatin();
		// For trying out a newer version of one of them.
		if (Boolean.getBoolean("pneumono.allowClashes")) return;
		// There is an add-on that makes Distant Horizons draw with VulkanMod. Whether it fits the version is up to the player who added it.
		List<String> names = CLASHING.stream().filter(mod -> loader.isModLoaded(mod.id)).filter(mod -> !mod.id.equals("distanthorizons") || !loader.isModLoaded("dh-vulkanmod")).map(Clash::name).toList();
		if (names.isEmpty()) return;
		boolean one = names.size() == 1;
		String title = one ? names.getFirst() + " can't run with VulkanMod" : "Some mods can't run with VulkanMod";
		String help = "Take " + (one ? "it" : "these") + " out of the mods folder and start again: " + String.join(", ", names) + ".\n"
				+ (one ? "It does" : "They do") + " not work with VulkanMod, which draws the game in this pack. The 1.21.11-sodium pack can run " + (one ? "it." : "them.");
		if (names.toString().contains("Xaero")) help += "\nJourneyMap is a map that works in this pack.";
		// Not the client's own logger, because its class would load the game too early.
		LoggerFactory.getLogger("pneumono").error("{}\n{}", title, help);
		try {
			Window.show(title, help);
		} catch (LinkageError e) {
			throw new IllegalStateException(title + ". " + help);
		}
	}

	/** On its own, because this comes from inside the mod loader and may change. Then only this must fail, and not every start. */
	private static final class Window {
		static void show(String title, String help) {
			FabricGuiEntry.displayError(title, new FormattedException(title, help), true);
		}
	}
}
