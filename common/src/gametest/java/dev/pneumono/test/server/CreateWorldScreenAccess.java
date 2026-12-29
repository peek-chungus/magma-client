package dev.pneumono.test.server;

import com.mojang.datafixers.util.Pair;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.nio.file.Path;
import java.util.function.Consumer;

@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenAccess {
	/** What the Create button does. */
	@Invoker("onCreate")
	void pneumono$create();

	/** The folder that data packs are dropped into, and what the game found there. */
	@Invoker("getDataPackSelectionSettings")
	Pair<Path, PackRepository> pneumono$packs(WorldDataConfiguration current);

	/** What the button "Done" does on the screen with the data packs. */
	@Invoker("tryApplyNewDataPacks")
	void pneumono$usePacks(PackRepository packs, boolean dataPackScreen, Consumer<WorldDataConfiguration> aborted);
}
